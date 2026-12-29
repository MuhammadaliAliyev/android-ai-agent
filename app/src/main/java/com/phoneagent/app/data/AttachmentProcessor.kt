package com.phoneagent.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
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
}
