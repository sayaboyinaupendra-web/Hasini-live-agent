package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.ai.GeminiApiException
import com.example.ai.GeminiCommandParser
import com.example.ai.VoiceCommandExecutor
import com.example.data.GeminiDiagnosticsLog
import com.example.model.AiEnginePreference
import com.example.model.VoiceLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class SharedSummaryOutcome(
    val title: String,
    val summary: String,
    val succeeded: Boolean
)

/**
 * Lazy, memory-safe Share-to-Summarize processor for Android ACTION_SEND intents
 * (text, images, and PDFs). All stream reading, PDF rendering, JPEG compression,
 * and network calls run strictly off the main thread on [Dispatchers.IO].
 */
object ShareToSummarizeProcessor {
    private const val TAG = "ShareSummarize"
    private const val MAX_IMAGE_SIDE = 1024
    private const val MAX_PDF_PAGES = 2
    private const val MAX_TEXT_CHARS = 4000

    suspend fun summarizeSharedText(
        rawText: String,
        commandExecutor: VoiceCommandExecutor,
        preferredLanguage: VoiceLanguage,
        preferredEngine: AiEnginePreference
    ): SharedSummaryOutcome = withContext(Dispatchers.IO) {
        val clipped = rawText.trim().take(MAX_TEXT_CHARS)
        if (clipped.isBlank()) {
            return@withContext SharedSummaryOutcome(
                title = "Shared Text",
                summary = emptyContentMessage(preferredLanguage),
                succeeded = false
            )
        }
        val langName = languageName(preferredLanguage)
        val prompt = """
            Summarize the shared text below into exactly 3 short, clear spoken points in $langName.
            Keep each point brief and skip links/formatting noise.
            Text:
            $clipped
        """.trimIndent()

        try {
            val (reply, _, _) = commandExecutor.answerQuestionWithRouting(
                question = prompt,
                preferredLanguage = preferredLanguage,
                preferredEngine = preferredEngine,
                recentTurns = emptyList(),
                allowWebSearch = false
            )
            SharedSummaryOutcome("Shared Text Summary", reply.trim(), reply.isNotBlank())
        } catch (e: GeminiApiException) {
            GeminiDiagnosticsLog.recordFailure("Share Text Summary", e.httpCode, e.technicalDetail)
            SharedSummaryOutcome(
                "Shared Text Summary",
                e.message ?: GeminiCommandParser.friendlyUnavailableMessage(preferredLanguage, e.httpCode),
                false
            )
        } catch (e: Exception) {
            val detail = e.localizedMessage ?: "Share text summary failed"
            GeminiDiagnosticsLog.recordFailure("Share Text Summary", null, detail)
            SharedSummaryOutcome(
                "Shared Text Summary",
                GeminiCommandParser.friendlyUnavailableMessage(preferredLanguage, null),
                false
            )
        }
    }

    suspend fun summarizeSharedImage(
        context: Context,
        uri: Uri,
        geminiApiKey: String,
        geminiParser: GeminiCommandParser,
        preferredLanguage: VoiceLanguage
    ): SharedSummaryOutcome = withContext(Dispatchers.IO) {
        if (geminiApiKey.isBlank()) {
            return@withContext SharedSummaryOutcome(
                "Shared Image Summary",
                GeminiCommandParser.missingKeyMessage(preferredLanguage),
                false
            )
        }
        val tempFile = copyUriToTempFile(context, uri, "shared_img", ".jpg")
            ?: return@withContext SharedSummaryOutcome(
                "Shared Image Summary",
                emptyContentMessage(preferredLanguage),
                false
            )

        try {
            val base64 = SkyDiveToolsManager.compressFileToBase64MaxSide(
                file = tempFile,
                maxSide = MAX_IMAGE_SIDE,
                jpegQuality = 72
            ) ?: return@withContext SharedSummaryOutcome(
                "Shared Image Summary",
                emptyContentMessage(preferredLanguage),
                false
            )

            val summary = geminiParser.describeImageWithVision(
                apiKey = geminiApiKey,
                imageBase64 = base64,
                userPrompt = "Summarize this shared image, screenshot, or document into exactly 3 short spoken points.",
                preferredLanguage = preferredLanguage,
                diagnosticSource = "Share Image Summary",
                maxSentencesHint = "3 short bullet-like spoken points"
            )
            SharedSummaryOutcome("Shared Image Summary", summary, summary.isNotBlank())
        } catch (e: GeminiApiException) {
            GeminiDiagnosticsLog.recordFailure("Share Image Summary", e.httpCode, e.technicalDetail)
            SharedSummaryOutcome(
                "Shared Image Summary",
                e.message ?: GeminiCommandParser.friendlyUnavailableMessage(preferredLanguage, e.httpCode),
                false
            )
        } catch (e: Exception) {
            val detail = e.localizedMessage ?: "Failed to summarize shared image"
            Log.w(TAG, detail, e)
            GeminiDiagnosticsLog.recordFailure("Share Image Summary", null, detail)
            SharedSummaryOutcome(
                "Shared Image Summary",
                GeminiCommandParser.friendlyUnavailableMessage(preferredLanguage, null),
                false
            )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    suspend fun summarizeSharedPdf(
        context: Context,
        uri: Uri,
        geminiApiKey: String,
        geminiParser: GeminiCommandParser,
        preferredLanguage: VoiceLanguage
    ): SharedSummaryOutcome = withContext(Dispatchers.IO) {
        if (geminiApiKey.isBlank()) {
            return@withContext SharedSummaryOutcome(
                "Shared PDF Summary",
                GeminiCommandParser.missingKeyMessage(preferredLanguage),
                false
            )
        }
        val tempPdf = copyUriToTempFile(context, uri, "shared_pdf", ".pdf")
            ?: return@withContext SharedSummaryOutcome(
                "Shared PDF Summary",
                emptyContentMessage(preferredLanguage),
                false
            )

        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var stitched: Bitmap? = null
        try {
            pfd = ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            val pageCount = renderer.pageCount
            if (pageCount <= 0) {
                return@withContext SharedSummaryOutcome(
                    "Shared PDF Summary",
                    emptyContentMessage(preferredLanguage),
                    false
                )
            }

            // Lazily render up to the first 2 pages into a single compact bitmap (max 1024px wide).
            val pagesToRender = minOf(pageCount, MAX_PDF_PAGES)
            val renderedPages = mutableListOf<Bitmap>()
            try {
                for (i in 0 until pagesToRender) {
                    renderer.openPage(i).use { page ->
                        val scale = (MAX_IMAGE_SIDE.toFloat() / page.width.coerceAtLeast(1).toFloat())
                            .coerceAtMost(2.0f)
                        val targetW = (page.width * scale).toInt().coerceIn(320, MAX_IMAGE_SIDE)
                        val targetH = (page.height * scale).toInt().coerceIn(320, MAX_IMAGE_SIDE)
                        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        renderedPages.add(bmp)
                    }
                }

                val combined = if (renderedPages.size == 1) {
                    renderedPages[0]
                } else {
                    val width = renderedPages.maxOf { it.width }
                    val totalH = renderedPages.sumOf { it.height }
                    val merged = Bitmap.createBitmap(width, totalH, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(merged)
                    canvas.drawColor(Color.WHITE)
                    var y = 0f
                    for (pageBmp in renderedPages) {
                        canvas.drawBitmap(pageBmp, 0f, y, null)
                        y += pageBmp.height
                    }
                    stitched = merged
                    merged
                }

                val base64 = SkyDiveToolsManager.compressBitmapMaxSideToBase64(
                    bitmap = combined,
                    maxSide = MAX_IMAGE_SIDE,
                    jpegQuality = 72
                )
                val summary = geminiParser.describeImageWithVision(
                    apiKey = geminiApiKey,
                    imageBase64 = base64,
                    userPrompt = "This is a PDF document (${pageCount} page(s)). Summarize the key information into exactly 3 short spoken points.",
                    preferredLanguage = preferredLanguage,
                    diagnosticSource = "Share PDF Summary",
                    maxSentencesHint = "3 short bullet-like spoken points"
                )
                SharedSummaryOutcome("Shared PDF Summary", summary, summary.isNotBlank())
            } finally {
                renderedPages.forEach { if (!it.isRecycled) it.recycle() }
                stitched?.let { if (!it.isRecycled) it.recycle() }
            }
        } catch (e: GeminiApiException) {
            GeminiDiagnosticsLog.recordFailure("Share PDF Summary", e.httpCode, e.technicalDetail)
            SharedSummaryOutcome(
                "Shared PDF Summary",
                e.message ?: GeminiCommandParser.friendlyUnavailableMessage(preferredLanguage, e.httpCode),
                false
            )
        } catch (e: Exception) {
            val detail = e.localizedMessage ?: "Failed to read shared PDF"
            Log.w(TAG, detail, e)
            GeminiDiagnosticsLog.recordFailure("Share PDF Summary", null, detail)
            val msg = when (preferredLanguage) {
                VoiceLanguage.TELUGU -> "ఈ PDF ఫైల్‌ను ఇప్పుడు చదవలేకపోయాను. దయచేసి మళ్ళీ ప్రయత్నించండి."
                VoiceLanguage.ENGLISH -> "Couldn't read that PDF right now. Please try sharing it again."
            }
            SharedSummaryOutcome("Shared PDF Summary", msg, false)
        } finally {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            runCatching { tempPdf.delete() }
        }
    }

    private fun copyUriToTempFile(context: Context, uri: Uri, prefix: String, ext: String): File? {
        return try {
            val dir = File(context.cacheDir, "shared_tmp").apply { mkdirs() }
            val file = File(dir, "${prefix}_${System.currentTimeMillis()}$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            file.takeIf { it.exists() && it.length() > 0L }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to copy shared URI", e)
            null
        }
    }

    private fun languageName(lang: VoiceLanguage): String = when (lang) {
        VoiceLanguage.TELUGU -> "natural Telugu (Telugu script)"
        VoiceLanguage.ENGLISH -> "simple English"
    }

    private fun emptyContentMessage(lang: VoiceLanguage): String = when (lang) {
        VoiceLanguage.TELUGU -> "షేర్ చేసిన ఫైల్‌లో చదవగలిగే సమాచారం దొరకలేదు."
        VoiceLanguage.ENGLISH -> "No readable content was found in the shared item."
    }
}
