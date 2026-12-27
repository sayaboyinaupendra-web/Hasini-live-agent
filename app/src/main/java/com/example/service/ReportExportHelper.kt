package com.example.service

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LatestReportSnapshot(
    val title: String,
    val content: String,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Zero-dependency A4 PDF, Excel-compatible CSV (UTF-8 BOM), and FileProvider Share helper
 * for Hasini's generated complaints, timelines, Annexure indexes, reports, and daily ledgers.
 *
 * - Renders full Unicode Telugu + English A4 pages (595x842 pt) using Android's built-in
 *   [PdfDocument] and [StaticLayout] with automatic multi-page wrapping, header title,
 *   date stamp, and "Page X of Y" footers.
 * - Saves files to `getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)/HasiniReports/`
 *   (falling back to `filesDir/HasiniReports/`) and mirrors a copy to `MediaStore.Downloads`
 *   on Android 10+ so users can find them easily without storage permissions.
 * - Shares files cleanly via `FileProvider` (`${packageName}.fileprovider`).
 */
object ReportExportHelper {
    private const val TAG = "ReportExportHelper"
    private const val EXPORT_DIR = "exports"
    private const val REPORTS_SUBDIR = "HasiniReports"
    private const val UTF8_BOM = "\uFEFF"

    // Standard A4 dimensions in PostScript points (72 DPI)
    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842
    private const val MARGIN_HORIZONTAL = 40f
    private const val MARGIN_TOP = 72f
    private const val MARGIN_BOTTOM = 52f
    private const val CONTENT_WIDTH = (A4_WIDTH - MARGIN_HORIZONTAL * 2).toInt()
    private const val CONTENT_HEIGHT = (A4_HEIGHT - MARGIN_TOP - MARGIN_BOTTOM).toInt()

    private val _latestReport = MutableStateFlow<LatestReportSnapshot?>(null)
    val latestReport: StateFlow<LatestReportSnapshot?> = _latestReport.asStateFlow()

    fun recordLatestReport(title: String, content: String) {
        val cleanContent = content.trim()
        if (cleanContent.isBlank()) return
        val cleanTitle = title.trim().ifBlank { "Hasini Report" }
        _latestReport.value = LatestReportSnapshot(title = cleanTitle, content = cleanContent)
    }

    /**
     * Renders [body] onto clean multi-page A4 PDF sheets (595x842) with header title,
     * date stamp, full Unicode Telugu/English wrapping via [StaticLayout], and "Page X of Y" footer.
     */
    suspend fun exportToPdf(
        context: Context,
        title: String,
        body: String,
        fileName: String = title
    ): File? = withContext(Dispatchers.IO) {
        val cleanBody = body.trim()
        if (cleanBody.isBlank()) return@withContext null

        val cleanTitle = title.trim().ifBlank { "Hasini Report" }
        val safeName = sanitizeFileName(fileName, defaultBase = "hasini_report")
        val stampFile = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val stampDisplay = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date())
        val finalFileName = "${safeName}_$stampFile.pdf"

        val pdfDocument = PdfDocument()
        try {
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 35, 45)
                textSize = 10.5f
            }
            val headerTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(12, 74, 110)
                textSize = 13.5f
                isFakeBoldText = true
            }
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 116, 139)
                textSize = 8.5f
            }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(203, 213, 225)
                strokeWidth = 0.8f
            }

            // Build one StaticLayout covering the whole document (handles Telugu shaping cleanly).
            val fullLayout = buildStaticLayout(cleanBody, bodyPaint, CONTENT_WIDTH)
            val totalLines = fullLayout.lineCount.coerceAtLeast(1)

            // First pass: paginate by line bottom so no line is ever sliced across pages.
            val pageLineRanges = mutableListOf<IntRange>()
            var startLine = 0
            while (startLine < totalLines) {
                val pageStartY = fullLayout.getLineTop(startLine)
                var endLine = startLine
                while (endLine < totalLines) {
                    val lineBottom = fullLayout.getLineBottom(endLine)
                    if (endLine > startLine && (lineBottom - pageStartY) > CONTENT_HEIGHT) {
                        break
                    }
                    endLine++
                }
                pageLineRanges.add(startLine until endLine)
                startLine = endLine
            }

            val totalPages = pageLineRanges.size.coerceAtLeast(1)

            // Second pass: render each A4 page with header, clipped line slice, and "Page X of Y".
            pageLineRanges.forEachIndexed { pageIndex, lineRange ->
                val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageIndex + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                // Header
                val truncatedTitle = if (cleanTitle.length > 52) cleanTitle.take(49) + "…" else cleanTitle
                canvas.drawText(truncatedTitle, MARGIN_HORIZONTAL, 34f, headerTitlePaint)
                canvas.drawText("Generated by Hasini  •  $stampDisplay", MARGIN_HORIZONTAL, 48f, metaPaint)
                canvas.drawLine(MARGIN_HORIZONTAL, 56f, A4_WIDTH - MARGIN_HORIZONTAL, 56f, linePaint)

                // Body slice for this page
                val sliceTop = fullLayout.getLineTop(lineRange.first).toFloat()
                val sliceBottom = fullLayout.getLineBottom(lineRange.last).toFloat()
                canvas.save()
                canvas.translate(MARGIN_HORIZONTAL, MARGIN_TOP - sliceTop)
                canvas.clipRect(0f, sliceTop, CONTENT_WIDTH.toFloat(), sliceBottom)
                fullLayout.draw(canvas)
                canvas.restore()

                // Footer
                val footerY = A4_HEIGHT - 24f
                canvas.drawLine(MARGIN_HORIZONTAL, footerY - 14f, A4_WIDTH - MARGIN_HORIZONTAL, footerY - 14f, linePaint)
                val footerLeft = "Hasini Report"
                val footerRight = "Page ${pageIndex + 1} of $totalPages"
                canvas.drawText(footerLeft, MARGIN_HORIZONTAL, footerY, metaPaint)
                val rightWidth = metaPaint.measureText(footerRight)
                canvas.drawText(footerRight, A4_WIDTH - MARGIN_HORIZONTAL - rightWidth, footerY, metaPaint)

                pdfDocument.finishPage(page)
            }

            val targetFile = createReportFile(context, finalFileName)
            targetFile.outputStream().use { out ->
                pdfDocument.writeTo(out)
            }
            mirrorToDownloads(context, targetFile, finalFileName, "application/pdf")
            targetFile
        } catch (e: Exception) {
            Log.e(TAG, "Failed to export A4 PDF", e)
            null
        } finally {
            runCatching { pdfDocument.close() }
        }
    }

    /**
     * Saves CSV/Excel-compatible ledger or table content with UTF-8 BOM (`\uFEFF`)
     * so Telugu script renders properly in Microsoft Excel and Google Sheets.
     */
    suspend fun exportToCsv(
        context: Context,
        fileName: String,
        csvContent: String
    ): File? = withContext(Dispatchers.IO) {
        val extracted = extractCsvContent(csvContent)
        if (extracted.isBlank()) return@withContext null

        return@withContext runCatching {
            val safeName = sanitizeFileName(fileName, defaultBase = "hasini_ledger")
            val stampFile = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val finalFileName = "${safeName}_$stampFile.csv"
            val targetFile = createReportFile(context, finalFileName)
            val payload = if (extracted.startsWith(UTF8_BOM)) extracted else UTF8_BOM + extracted
            targetFile.writeText(payload, Charsets.UTF_8)
            mirrorToDownloads(context, targetFile, finalFileName, "text/csv")
            targetFile
        }.onFailure { e ->
            Log.e(TAG, "Failed to export CSV", e)
        }.getOrNull()
    }

    /**
     * Shares any generated PDF, CSV, or TXT file via Android's [FileProvider] Share Sheet
     * (WhatsApp, Gmail, Google Drive, Print, etc.) without `FileUriExposedException`.
     */
    fun shareFile(context: Context, file: File, mimeType: String): Boolean {
        if (!file.exists()) return false
        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension.take(80))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(sendIntent, "Share ${file.name}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.onFailure { e ->
            Log.w(TAG, "FileProvider share failed for ${file.absolutePath}", e)
        }.getOrDefault(false)
    }

    fun sharePlainText(context: Context, title: String, content: String): Boolean {
        if (content.isBlank()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title.take(80))
                putExtra(Intent.EXTRA_TEXT, content)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Share $title").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.onFailure { e ->
            Log.w(TAG, "Plain-text share failed", e)
        }.getOrDefault(false)
    }

    suspend fun exportAndShareFile(
        context: Context,
        title: String,
        content: String,
        extension: String
    ): Boolean {
        val cleanExt = extension.lowercase(Locale.ROOT).trimStart('.')
        return when (cleanExt) {
            "pdf" -> {
                val pdf = exportToPdf(context, title, content, title)
                if (pdf != null) shareFile(context, pdf, "application/pdf")
                else sharePlainText(context, title, content)
            }
            "csv" -> {
                val csv = exportToCsv(context, title, content)
                if (csv != null) shareFile(context, csv, "text/csv")
                else sharePlainText(context, title, extractCsvContent(content))
            }
            else -> {
                val savedFile = withContext(Dispatchers.IO) {
                    saveToCacheFile(context, title, content, "txt")
                }
                if (savedFile != null) shareFile(context, savedFile, "text/plain")
                else sharePlainText(context, title, content)
            }
        }
    }

    fun saveToCacheFile(
        context: Context,
        baseName: String,
        content: String,
        extension: String
    ): File? {
        return runCatching {
            val dir = File(context.cacheDir, EXPORT_DIR).apply { mkdirs() }
            val safeBase = sanitizeFileName(baseName, defaultBase = "hasini_report")
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = File(dir, "${safeBase}_$stamp.$extension")
            val finalContent = if (extension.equals("csv", ignoreCase = true) && !content.startsWith(UTF8_BOM)) {
                UTF8_BOM + content
            } else {
                content
            }
            file.writeText(finalContent, Charsets.UTF_8)
            file
        }.onFailure { e ->
            Log.w(TAG, "Failed to write export file", e)
        }.getOrNull()
    }

    /**
     * Extracts clean CSV rows from a reply (supports raw CSV blocks, fenced ```csv blocks,
     * and converts Markdown pipe tables into RFC-safe CSV).
     */
    fun extractCsvContent(rawText: String): String {
        val text = rawText.trim()
        if (text.isBlank()) return ""

        // 1. Prefer fenced ```csv block if present
        Regex("```(?:csv)?\\s*\\n([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.contains(',') }?.let {
                return it
            }

        // 2. Convert Markdown pipe table lines (`| col | col |`) into RFC-safe CSV
        val lines = text.lines()
        val pipeLines = lines
            .map { it.trim() }
            .filter { it.startsWith("|") && it.endsWith("|") && it.count { ch -> ch == '|' } >= 2 }
            .filterNot { line -> line.replace(Regex("[|\\s:\\-]+"), "").isEmpty() }
        if (pipeLines.size >= 2) {
            return pipeLines.joinToString("\n") { line ->
                line.trim('|')
                    .split('|')
                    .joinToString(",") { cell -> escapeCsvCell(cell.trim()) }
            }
        }

        // 3. Keep comma-separated lines directly if present
        val csvLines = lines.filter { it.count { ch -> ch == ',' } >= 2 }
        if (csvLines.size >= 2) {
            return csvLines.joinToString("\n")
        }

        // 4. Fallback: wrap lines cleanly as a single-column CSV
        val header = "Line,Content"
        val rows = lines.filter { it.isNotBlank() }.mapIndexed { idx, line ->
            "${idx + 1},${escapeCsvCell(line.trim())}"
        }
        return (listOf(header) + rows).joinToString("\n")
    }

    fun looksExportable(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.length >= 60 ||
            (trimmed.contains("\n") && (trimmed.contains("|") || trimmed.count { it == ',' } >= 2)) ||
            trimmed.contains("Subject:", ignoreCase = true) ||
            trimmed.contains("RTI Act", ignoreCase = true) ||
            trimmed.contains("Annexure", ignoreCase = true) ||
            trimmed.contains("Cybercrime", ignoreCase = true) ||
            trimmed.contains("Date,Description", ignoreCase = true)
    }

    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(100))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2.5f, 1.15f)
            .setIncludePad(true)
            .build()

    private fun createReportFile(context: Context, fileName: String): File {
        val extDocs = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
        val dir = if (extDocs != null) {
            File(extDocs, REPORTS_SUBDIR)
        } else {
            File(context.filesDir, REPORTS_SUBDIR)
        }
        dir.mkdirs()
        return File(dir, fileName)
    }

    private fun mirrorToDownloads(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$REPORTS_SUBDIR")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }.onFailure { e ->
            Log.w(TAG, "MediaStore.Downloads mirror skipped: ${e.message}")
        }
    }

    private fun sanitizeFileName(raw: String, defaultBase: String): String =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { defaultBase }
            .take(36)

    private fun escapeCsvCell(raw: String): String {
        val needsQuote = raw.contains(',') || raw.contains('"') || raw.contains('\n')
        val escaped = raw.replace("\"", "\"\"")
        return if (needsQuote) "\"$escaped\"" else escaped
    }
}
