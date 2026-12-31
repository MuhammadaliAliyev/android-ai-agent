package com.phoneagent.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.phoneagent.app.safety.SensitiveDataRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

enum class AttachmentKind { IMAGE, PDF, TEXT }

data class ChatAttachment(
    val displayName: String,
    val mimeType: String,
    val kind: AttachmentKind,
    val imageBase64Jpeg: String? = null,
    val extractedText: String? = null,
    val pageInfo: String? = null
)

/**
 * Processes user-selected or shared images, PDFs (via native Android PdfRenderer — zero extra APK size),
 * and text/JSON/CSV/Markdown files into compact LLM-ready payloads (v4.3).
 */
object AttachmentProcessor {

    const val MAX_IMAGE_DIM_PX = 1280
    const val JPEG_QUALITY = 82
    const val MAX_TEXT_CHARS = 12_000

    suspend fun loadFromUri(
        context: Context,
        uri: Uri,
        redactSensitiveData: Boolean = true
    ): Result<ChatAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val name = resolveDisplayName(context, uri)
            val lowerName = name.lowercase()

            when {
                mime.startsWith("image/") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
                    lowerName.endsWith(".png") || lowerName.endsWith(".webp") -> {
                    val b64 = loadAndEncodeImage(context, uri)
                        ?: error("Could not decode image: $name")
                    ChatAttachment(
                        displayName = name,
                        mimeType = mime.ifBlank { "image/jpeg" },
                        kind = AttachmentKind.IMAGE,
                        imageBase64Jpeg = b64
                    )
                }

                mime == "application/pdf" || lowerName.endsWith(".pdf") -> {
                    val (b64, pageCount) = renderPdfFirstPageToJpeg(context, uri)
                        ?: error("Could not render PDF: $name")
                    ChatAttachment(
                        displayName = name,
                        mimeType = "application/pdf",
                        kind = AttachmentKind.PDF,
                        imageBase64Jpeg = b64,
                        pageInfo = if (pageCount > 1) "Page 1/$pageCount" else "1 page"
                    )
                }

                else -> {
                    val rawText = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: error("Could not read file: $name")
                    val prepared = prepareDocumentText(rawText, redactSensitiveData)
                    require(prepared.isNotBlank()) { "File is empty: $name" }
                    ChatAttachment(
                        displayName = name,
                        mimeType = mime.ifBlank { "text/plain" },
                        kind = AttachmentKind.TEXT,
                        extractedText = prepared
                    )
                }
            }
        }
    }

    fun prepareDocumentText(rawText: String, redactSensitiveData: Boolean = true): String {
        val trimmed = rawText.trim().take(MAX_TEXT_CHARS)
        return if (redactSensitiveData) {
            SensitiveDataRedactor.redact(trimmed).orEmpty()
        } else {
            trimmed
        }
    }

    fun encodeBitmapToBase64Jpeg(
        bitmap: Bitmap,
        maxDimensionPx: Int = MAX_IMAGE_DIM_PX,
        quality: Int = JPEG_QUALITY
    ): String {
        val longest = max(bitmap.width, bitmap.height)
        val scaled = if (longest > maxDimensionPx && longest > 0) {
            val scale = maxDimensionPx.toFloat() / longest.toFloat()
            val w = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
            val h = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, w, h, true)
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== bitmap) scaled.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun loadAndEncodeImage(context: Context, uri: Uri): String? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        val maxSide = max(opts.outWidth, opts.outHeight)
        var sampleSize = 1
        while (maxSide > 0 && (maxSide / sampleSize) > MAX_IMAGE_DIM_PX * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null
        return try {
            encodeBitmapToBase64Jpeg(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private fun renderPdfFirstPageToJpeg(context: Context, uri: Uri): Pair<String, Int>? {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
        return pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val count = renderer.pageCount
                if (count <= 0) return null
                renderer.openPage(0).use { page ->
                    val scale = (MAX_IMAGE_DIM_PX.toFloat() / max(page.width, page.height).coerceAtLeast(1))
                        .coerceIn(0.5f, 2.5f)
                    val w = (page.width * scale).roundToInt().coerceAtLeast(1)
                    val h = (page.height * scale).roundToInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    try {
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        encodeBitmapToBase64Jpeg(bmp) to count
                    } finally {
                        bmp.recycle()
                    }
                }
            }
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.take(48) ?: "attachment"
    }

    const val MAX_BATCH_ATTACHMENTS = 3

    /**
     * Combines 1..3 user attachments (images, PDFs, or text files) into a single
     * multimodal payload (v5.9). Multiple images are stitched side-by-side with
     * `#1`, `#2`, `#3` banners so any Vision LLM can compare them in one request.
     */
    fun combineAttachments(attachments: List<ChatAttachment>): ChatAttachment? {
        val bounded = attachments.take(MAX_BATCH_ATTACHMENTS)
        if (bounded.isEmpty()) return null
        if (bounded.size == 1) return bounded.first()

        val imageItems = bounded.filter { !it.imageBase64Jpeg.isNullOrBlank() }
        val compositeImage = when (imageItems.size) {
            0 -> null
            1 -> imageItems.first().imageBase64Jpeg
            else -> stitchBase64Images(imageItems) ?: imageItems.first().imageBase64Jpeg
        }

        val combinedText = buildString {
            val textItems = bounded.filter { !it.extractedText.isNullOrBlank() }
            if (imageItems.size > 1) {
                appendLine("Composite image contains ${imageItems.size} side-by-side panels:")
                imageItems.forEachIndexed { idx, att ->
                    appendLine("- Panel #${idx + 1}: ${att.displayName}${att.pageInfo?.let { " ($it)" }.orEmpty()}")
                }
                if (textItems.isNotEmpty()) appendLine()
            }
            textItems.forEachIndexed { idx, att ->
                appendLine("--- [${idx + 1}] ${att.displayName} ---")
                appendLine(att.extractedText?.trim().orEmpty())
                if (idx < textItems.lastIndex) appendLine()
            }
        }.trim().take(MAX_TEXT_CHARS).ifBlank { null }

        val joinedNames = bounded.joinToString(", ") { it.displayName }.take(80)
        val primaryKind = if (compositeImage != null) AttachmentKind.IMAGE else AttachmentKind.TEXT
        return ChatAttachment(
            displayName = "${bounded.size} files: $joinedNames",
            mimeType = if (compositeImage != null) "image/jpeg" else "text/plain",
            kind = primaryKind,
            imageBase64Jpeg = compositeImage,
            extractedText = combinedText,
            pageInfo = "${bounded.size} items"
        )
    }

    private fun stitchBase64Images(items: List<ChatAttachment>): String? {
        val decoded = mutableListOf<Pair<String, Bitmap>>()
        return try {
            for (item in items) {
                val b64 = item.imageBase64Jpeg ?: continue
                val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: continue
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
                decoded.add(item.displayName to bmp)
            }
            if (decoded.isEmpty()) return null
            if (decoded.size == 1) return encodeBitmapToBase64Jpeg(decoded.first().second)

            val targetH = decoded.maxOf { it.second.height }.coerceIn(240, 900)
            val headerH = 44
            val gap = 12
            val scaledList = decoded.map { (name, bmp) ->
                val ratio = targetH.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                val w = (bmp.width * ratio).roundToInt().coerceIn(120, 760)
                name to Bitmap.createScaledBitmap(bmp, w, targetH, true)
            }
            val totalW = scaledList.sumOf { it.second.width } + gap * (scaledList.size - 1)
            val totalH = targetH + headerH
            val outBmp = Bitmap.createBitmap(totalW.coerceAtLeast(1), totalH.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            outBmp.eraseColor(Color.rgb(241, 245, 249))
            val canvas = Canvas(outBmp)
            val headerPaint = Paint().apply { color = Color.rgb(30, 41, 59) }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 24f
                isFakeBoldText = true
            }
            var x = 0
            scaledList.forEachIndexed { idx, (name, bmp) ->
                canvas.drawRect(x.toFloat(), 0f, (x + bmp.width).toFloat(), headerH.toFloat(), headerPaint)
                canvas.drawText("#${idx + 1} ${name.take(20)}", x + 10f, 30f, textPaint)
                canvas.drawBitmap(bmp, x.toFloat(), headerH.toFloat(), null)
                x += bmp.width + gap
                bmp.recycle()
            }
            try {
                encodeBitmapToBase64Jpeg(outBmp, maxDimensionPx = 1600, quality = 80)
            } finally {
                outBmp.recycle()
            }
        } catch (_: Throwable) {
            null
        } finally {
            decoded.forEach { runCatching { it.second.recycle() } }
        }
    }
}
