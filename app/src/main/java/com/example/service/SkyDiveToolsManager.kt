package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.CalendarContract
import android.util.Base64
import android.util.Log
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * SkyDive-style Android tool integrations:
 * - Calendar events via Intent.ACTION_INSERT (CalendarContract.Events.CONTENT_URI)
 * - Email composition via Intent.ACTION_SENDTO (mailto:)
 * - Notes saving via Google Keep / system Intent.ACTION_SEND
 * - Zero-permission camera capture URI + lightweight ~720px JPEG 60% Base64 compression
 */
object SkyDiveToolsManager {
    private const val TAG = "SkyDiveTools"
    private const val OCR_SUBDIR = "ocr_captures"
    const val DEFAULT_VISION_WIDTH = 720
    const val DEFAULT_JPEG_QUALITY = 60

    /**
     * Parses a calendar spec in the format:
     * "Title|startDateOrTime|durationOrEnd|location"
     * Handles ISO dates ("2026-12-25 10:00"), relative words ("today", "tomorrow", "repu", "రేపు", "कल"),
     * and durations ("30m", "1h", "90").
     */
    fun createCalendarEvent(context: Context, rawSpec: String): AppLauncher.LaunchResult {
        val parts = rawSpec.split("|").map { it.trim() }
        val title = parts.getOrNull(0)?.ifBlank { "VoiceAgent Event" } ?: "VoiceAgent Event"
        val startRaw = parts.getOrNull(1).orEmpty()
        val durationOrEndRaw = parts.getOrNull(2).orEmpty()
        val location = parts.getOrNull(3).orEmpty()

        val startMillis = parseStartTimeMillis(startRaw)
        val endMillis = parseEndTimeMillis(startMillis, durationOrEndRaw)

        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            if (location.isNotBlank()) {
                putExtra(CalendarContract.Events.EVENT_LOCATION, location)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            val display = SimpleDateFormat("MMM d, h:mm a", Locale.US).format(startMillis)
            AppLauncher.LaunchResult(true, "Opened Calendar for \"$title\" ($display)")
        } catch (e: Exception) {
            Log.w(TAG, "Calendar intent failed", e)
            AppLauncher.LaunchResult(false, "No Calendar app available to add \"$title\".")
        }
    }

    /**
     * Parses an email spec in the format:
     * "recipient@example.com|Subject|Body" (also accepts 2-part "recipient@example.com|Body").
     */
    fun composeEmail(context: Context, rawSpec: String): AppLauncher.LaunchResult {
        val parts = rawSpec.split("|").map { it.trim() }
        val recipient = parts.getOrNull(0).orEmpty()
        val subject: String
        val body: String

        when {
            parts.size >= 3 -> {
                subject = parts[1]
                body = parts.drop(2).joinToString(" | ")
            }
            parts.size == 2 -> {
                if (recipient.contains("@")) {
                    subject = ""
                    body = parts[1]
                } else {
                    subject = parts[0]
                    body = parts[1]
                }
            }
            else -> {
                subject = ""
                body = recipient
            }
        }

        val emailAddress = recipient.takeIf { it.contains("@") && !it.contains(" ") }
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            if (emailAddress != null) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(emailAddress))
            }
            if (subject.isNotBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, subject)
            }
            if (body.isNotBlank()) {
                putExtra(Intent.EXTRA_TEXT, body)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            val label = emailAddress ?: "new email"
            AppLauncher.LaunchResult(true, "Opened email composer for $label")
        } catch (e: Exception) {
            Log.w(TAG, "mailto intent failed", e)
            AppLauncher.LaunchResult(false, "No email app found on this device.")
        }
    }

    /**
     * Saves extracted OCR text or dictated notes directly into Google Keep (if installed)
     * or via the system Notes/Share sheet (Intent.ACTION_SEND).
     */
    fun saveTextToNotes(
        context: Context,
        rawText: String,
        title: String = "VoiceAgent Note"
    ): AppLauncher.LaunchResult {
        val cleanText = rawText.trim()
        if (cleanText.isBlank()) {
            return AppLauncher.LaunchResult(false, "No note text to save.")
        }

        val parts = cleanText.split("|", limit = 2)
        val noteTitle = if (parts.size == 2 && parts[0].trim().length in 1..60) {
            parts[0].trim()
        } else {
            title
        }
        val noteBody = if (parts.size == 2 && parts[0].trim().length in 1..60) {
            parts[1].trim()
        } else {
            cleanText
        }

        // Prefer Google Keep directly if installed for a single-tap SkyDive flow.
        val keepIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage("com.google.android.keep")
            putExtra(Intent.EXTRA_SUBJECT, noteTitle)
            putExtra(Intent.EXTRA_TEXT, noteBody)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val keepLaunched = runCatching {
            context.startActivity(keepIntent)
            true
        }.getOrDefault(false)

        if (keepLaunched) {
            return AppLauncher.LaunchResult(true, "Saved note to Google Keep")
        }

        // Fallback: open generic Notes / Share chooser.
        return try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, noteTitle)
                putExtra(Intent.EXTRA_TEXT, noteBody)
            }
            val chooser = Intent.createChooser(sendIntent, "Save to Notes").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            AppLauncher.LaunchResult(true, "Opened Notes share sheet to save text")
        } catch (e: Exception) {
            Log.w(TAG, "Save note intent failed", e)
            AppLauncher.LaunchResult(false, "Could not open a Notes app on this device.")
        }
    }

    /**
     * Creates a temporary FileProvider Uri inside app cache for zero-permission camera capture.
     */
    fun createTempCaptureUri(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, OCR_SUBDIR).apply { mkdirs() }
        // Clean stale captures older than 1 hour.
        val cutoff = System.currentTimeMillis() - 3_600_000L
        dir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) file.delete()
        }
        val file = File(dir, "note_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return file to uri
    }

    /**
     * Scales a Bitmap down to ~[targetWidth]px width and compresses as JPEG [jpegQuality]% Base64.
     */
    fun compressBitmapToBase64(
        bitmap: Bitmap,
        targetWidth: Int = DEFAULT_VISION_WIDTH,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY
    ): String {
        val safeWidth = bitmap.width.coerceAtLeast(1)
        val safeHeight = bitmap.height.coerceAtLeast(1)
        val scaled = if (safeWidth > targetWidth) {
            val ratio = targetWidth.toFloat() / safeWidth.toFloat()
            val newHeight = (safeHeight * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, targetWidth, newHeight, true)
        } else {
            bitmap
        }

        val out = ByteArrayOutputStream()
        try {
            scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(30, 90), out)
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            if (scaled !== bitmap) {
                scaled.recycle()
            }
            out.close()
        }
    }

    /**
     * Reads a captured camera image file, applies EXIF rotation, resizes to ~[targetWidth]px,
     * and encodes it as lightweight JPEG [jpegQuality]% Base64 for Gemini Vision OCR.
     */
    fun compressFileToBase64(
        file: File,
        targetWidth: Int = DEFAULT_VISION_WIDTH,
        jpegQuality: Int = DEFAULT_JPEG_QUALITY
    ): String? {
        if (!file.exists() || file.length() == 0L) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sampleSize = 1
            while (bounds.outWidth / (sampleSize * 2) >= targetWidth) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null

            val rotated = applyExifRotation(decoded, file.absolutePath)
            try {
                compressBitmapToBase64(rotated, targetWidth = targetWidth, jpegQuality = jpegQuality)
            } finally {
                if (rotated !== decoded) rotated.recycle()
                decoded.recycle()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to compress captured photo", e)
            null
        }
    }

    /**
     * Scales a Bitmap so its longest edge is at most [maxSide]px (default 1024px)
     * and encodes as JPEG [jpegQuality]% Base64. Recycles temporary scaled bitmaps immediately.
     */
    fun compressBitmapMaxSideToBase64(
        bitmap: Bitmap,
        maxSide: Int = 1024,
        jpegQuality: Int = 72
    ): String {
        val safeW = bitmap.width.coerceAtLeast(1)
        val safeH = bitmap.height.coerceAtLeast(1)
        val longest = maxOf(safeW, safeH)
        val scaled = if (longest > maxSide) {
            val ratio = maxSide.toFloat() / longest.toFloat()
            val newW = (safeW * ratio).toInt().coerceAtLeast(1)
            val newH = (safeH * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, newW, newH, true)
        } else {
            bitmap
        }

        val out = ByteArrayOutputStream()
        try {
            scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(30, 88), out)
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            if (scaled !== bitmap) {
                scaled.recycle()
            }
            out.close()
        }
    }

    /**
     * Memory-safe file decode + EXIF rotation + max-side [maxSide]px JPEG Base64 compression.
     */
    fun compressFileToBase64MaxSide(
        file: File,
        maxSide: Int = 1024,
        jpegQuality: Int = 72
    ): String? {
        if (!file.exists() || file.length() == 0L) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val longestRaw = maxOf(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (longestRaw / (sampleSize * 2) >= maxSide) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
            val rotated = applyExifRotation(decoded, file.absolutePath)
            try {
                compressBitmapMaxSideToBase64(rotated, maxSide = maxSide, jpegQuality = jpegQuality)
            } finally {
                if (rotated !== decoded) rotated.recycle()
                decoded.recycle()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to compress image (maxSide=$maxSide)", e)
            null
        }
    }

    private fun applyExifRotation(bitmap: Bitmap, path: String): Bitmap {
        val orientation = runCatching {
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun parseStartTimeMillis(raw: String): Long {
        val cal = Calendar.getInstance()
        val lower = raw.lowercase(Locale.ROOT)
        if (lower.isBlank()) {
            cal.add(Calendar.HOUR_OF_DAY, 1)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            return cal.timeInMillis
        }

        // Exact ISO patterns first
        val isoFormats = listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd")
        for (pattern in isoFormats) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(raw.trim())
            }.getOrNull()
            if (parsed != null) return parsed.time
        }

        // Relative day offset
        when {
            lower.contains("day after") || lower.contains("ellundi") || lower.contains("ఎల్లుండి") || lower.contains("परसों") ->
                cal.add(Calendar.DAY_OF_YEAR, 2)
            lower.contains("tomorrow") || lower.contains("repu") || lower.contains("రేపు") || lower.contains("कल") ->
                cal.add(Calendar.DAY_OF_YEAR, 1)
        }

        // Optional time inside string
        val timeMatch = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?", RegexOption.IGNORE_CASE).find(lower)
        if (timeMatch != null) {
            var hour = timeMatch.groupValues[1].toIntOrNull() ?: 9
            val min = (timeMatch.groupValues.getOrNull(2)?.toIntOrNull() ?: 0).coerceIn(0, 59)
            val amPm = timeMatch.groupValues.getOrNull(3).orEmpty().lowercase(Locale.ROOT)
            if (amPm == "pm" && hour in 1..11) hour += 12
            if (amPm == "am" && hour == 12) hour = 0
            cal.set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            cal.set(Calendar.MINUTE, min)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
        } else {
            cal.set(Calendar.HOUR_OF_DAY, 10)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun parseEndTimeMillis(startMillis: Long, raw: String): Long {
        val cleaned = raw.trim().lowercase(Locale.ROOT)
        if (cleaned.isBlank()) return startMillis + 3_600_000L

        val isoFormats = listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm")
        for (pattern in isoFormats) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(raw.trim())
            }.getOrNull()
            if (parsed != null && parsed.time > startMillis) return parsed.time
        }

        val num = Regex("(\\d+)").find(cleaned)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 60L
        val durationMs = when {
            cleaned.contains("h") || cleaned.contains("hour") || cleaned.contains("గంట") || cleaned.contains("घंट") ->
                num.coerceIn(1, 24) * 3_600_000L
            else ->
                num.coerceIn(5, 1440) * 60_000L
        }
        return startMillis + durationMs
    }
}
