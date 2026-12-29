package com.phoneagent.app.control

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class AnnotatedVisionFrame(
    val base64Jpeg: String,
    val scaledWidth: Int,
    val scaledHeight: Int,
    val originalWidth: Int,
    val originalHeight: Int,
    val markedNodesCount: Int,
    val redactedBoxesCount: Int
)

/**
 * Set-of-Mark (SoM) Visual Grounding Annotator (v2.5).
 *
 * - Downscales raw device screenshots to a token-efficient resolution (max 1024px) while keeping
 *   exact aspect ratio.
 * - Blacks out sensitive password fields (`password == true`) directly on the image before encoding
 *   when [redactPasswords] is enabled so visual secrets never leave the device.
 * - Overlays high-contrast numbered bounding boxes (`1`, `2`, `3`...) matching [CompactUiNode.id]
 *   so multimodal LLMs (Gemini 2.5 Flash/Pro, GPT-4o, etc.) can visually identify icon-only buttons,
 *   WebViews, Flutter/Canvas elements, and layouts with pinpoint precision.
 */
object SetOfMarkAnnotator {

    private const val DEFAULT_MAX_DIMENSION = 1024
    private const val DEFAULT_JPEG_QUALITY = 72

    fun annotateToJpegBase64(
        source: Bitmap,
        nodes: List<CompactUiNode>,
        redactPasswords: Boolean = true,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY
    ): AnnotatedVisionFrame {
        val origW = source.width.coerceAtLeast(1)
        val origH = source.height.coerceAtLeast(1)
        val longest = max(origW, origH)
        val scale = if (longest > maxDimension) {
            maxDimension.toFloat() / longest.toFloat()
        } else {
            1.0f
        }

        val targetW = (origW * scale).roundToInt().coerceAtLeast(1)
        val targetH = (origH * scale).roundToInt().coerceAtLeast(1)

        val workingBitmap = if (scale < 0.999f) {
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
                .let { scaled ->
                    if (scaled.isMutable && scaled.config == Bitmap.Config.ARGB_8888) scaled
                    else scaled.copy(Bitmap.Config.ARGB_8888, true)
                }
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val canvas = Canvas(workingBitmap)

        val redactPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.BLACK
        }

        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }

        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = Color.WHITE
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        var markedCount = 0
        var redactedCount = 0

        for (node in nodes) {
            if (node.bounds.size < 4) continue
            val left = (node.bounds[0] * scale).coerceIn(0f, targetW.toFloat())
            val top = (node.bounds[1] * scale).coerceIn(0f, targetH.toFloat())
            val right = (node.bounds[2] * scale).coerceIn(0f, targetW.toFloat())
            val bottom = (node.bounds[3] * scale).coerceIn(0f, targetH.toFloat())
            if (right - left < 6f || bottom - top < 6f) continue

            val rect = RectF(left, top, right, bottom)

            // 1. Privacy Guard: solid blackout over password inputs on screenshot
            if (redactPasswords && node.password) {
                canvas.drawRect(rect, redactPaint)
                redactedCount++
            }

            // 2. Draw Set-of-Mark box & [id] badge on interactive elements (up to 65 marks to avoid clutter)
            val isInteractive = node.clickable || node.editable || node.scrollable
            if (!isInteractive || markedCount >= 65) continue

            val accentColor = when {
                node.editable -> Color.rgb(37, 99, 235)   // Royal Blue for text inputs
                node.clickable -> Color.rgb(225, 29, 72)  // Vivid Crimson for tappable buttons/icons
                else -> Color.rgb(5, 150, 105)            // Emerald for scrollable containers
            }

            boxPaint.color = accentColor
            canvas.drawRoundRect(rect, 4f, 4f, boxPaint)

            val label = node.id.toString()
            val textWidth = textPaint.measureText(label)
            val padX = 5f
            val badgeH = 18f
            val badgeW = (textWidth + padX * 2).coerceAtLeast(18f)
            val badgeLeft = left.coerceIn(0f, (targetW - badgeW).coerceAtLeast(0f))
            val badgeTop = (top - badgeH * 0.45f).coerceIn(0f, (targetH - badgeH).coerceAtLeast(0f))
            val badgeRect = RectF(badgeLeft, badgeTop, badgeLeft + badgeW, badgeTop + badgeH)

            badgeBgPaint.color = accentColor
            canvas.drawRoundRect(badgeRect, 5f, 5f, badgeBgPaint)
            canvas.drawRoundRect(badgeRect, 5f, 5f, badgeBorderPaint)

            val textX = badgeRect.centerX() - textWidth / 2f
            val fontMetrics = textPaint.fontMetrics
            val textY = badgeRect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f
            canvas.drawText(label, textX, textY, textPaint)
            markedCount++
        }

        val outStream = ByteArrayOutputStream(64 * 1024)
        workingBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(40, 95), outStream)
        if (workingBitmap !== source) {
            workingBitmap.recycle()
        }

        val encoded = Base64.encodeToString(outStream.toByteArray(), Base64.NO_WRAP)
        return AnnotatedVisionFrame(
            base64Jpeg = encoded,
            scaledWidth = targetW,
            scaledHeight = targetH,
            originalWidth = origW,
            originalHeight = origH,
            markedNodesCount = markedCount,
            redactedBoxesCount = redactedCount
        )
    }

    /**
     * Heuristic deciding whether Smart Auto Vision (`AUTO_FALLBACK`) should capture a screenshot
     * for the current step.
     */
    fun shouldTriggerAutoVision(
        userGoal: String,
        nodes: List<CompactUiNode>,
        sameUiCount: Int
    ): Boolean {
        // 1. Stuck / screen didn't change -> look visually to recover!
        if (sameUiCount >= 1) return true

        // 2. User explicitly asked about visual screen contents
        val goalLower = userGoal.lowercase()
        val visualKeywords = listOf(
            "ekranda", "ekranga", "rasm", "surat", "ko'rin", "skrinshot", "screenshot",
            "on screen", "look at", "what do you see", "describe screen", "image", "photo", "icon"
        )
        if (visualKeywords.any { goalLower.contains(it) }) return true

        // 3. WebView, Canvas, SurfaceView, or visually sparse/unlabeled icon UI
        if (nodes.isEmpty()) return true
        val hasCanvasOrWeb = nodes.any { n ->
            val cls = n.cls.lowercase()
            cls.contains("webview") || cls.contains("surfaceview") || cls.contains("canvas")
        }
        if (hasCanvasOrWeb) return true

        val interactiveNodes = nodes.filter { it.clickable || it.editable }
        if (interactiveNodes.isEmpty()) return true
        val unlabeledInteractive = interactiveNodes.count { it.text.isNullOrBlank() && it.desc.isNullOrBlank() }
        // If >= 40% of interactive buttons have no text/contentDescription, Vision is essential!
        if (unlabeledInteractive.toFloat() / interactiveNodes.size.toFloat() >= 0.40f) return true

        return false
    }
}
