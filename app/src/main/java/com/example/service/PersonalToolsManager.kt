package com.example.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat

data class ContactMatch(
    val displayName: String,
    val phoneNumber: String
)

/**
 * Real Android personal tool integrations: Contacts lookup (READ_CONTACTS),
 * direct calls (CALL_PHONE with DIAL fallback), and SMS (SEND_SMS with SENDTO fallback).
 */
object PersonalToolsManager {
    private const val TAG = "PersonalTools"

    fun hasContactsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun hasCallPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

    fun hasSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED

    private val SPOKEN_CONTACT_ALIASES: Map<String, List<String>> = mapOf(
        "అమ్మ" to listOf("amma", "mom", "mother", "mummy"),
        "amma" to listOf("అమ్మ", "mom", "mother", "mummy"),
        "mom" to listOf("amma", "అమ్మ", "mother", "mummy"),
        "నాన్న" to listOf("nanna", "dad", "father", "papa", "baba"),
        "nanna" to listOf("నాన్న", "dad", "father", "papa"),
        "dad" to listOf("nanna", "నాన్న", "father", "papa"),
        "అన్న" to listOf("anna", "brother", "bro"),
        "anna" to listOf("అన్న", "brother", "bro"),
        "తమ్ముడు" to listOf("thammudu", "tammudu", "brother", "bro"),
        "అక్క" to listOf("akka", "sister", "sis"),
        "akka" to listOf("అక్క", "sister", "sis"),
        "చెల్లి" to listOf("chelli", "sister", "sis"),
        "మామ" to listOf("mama", "uncle"),
        "తాత" to listOf("tata", "thatha", "grandpa"),
        "నానమ్మ" to listOf("nanamma", "grandma")
    )

    fun deniedContactsMessageTelugu(): String =
        "దయచేసి సెట్టింగ్స్‌లో కాంటాక్ట్స్ అనుమతిని ఆన్ చేయండి."

    fun lookupContactNumber(context: Context, nameOrDigits: String): ContactMatch? {
        val rawQuery = nameOrDigits.trim().replace(Regex("\\s+"), " ")
        if (rawQuery.isBlank()) return null

        val digitsOnly = rawQuery.filter { it.isDigit() || it == '+' }
        if (digitsOnly.length >= 7 && rawQuery.count { it.isLetter() } <= 1) {
            return ContactMatch(displayName = rawQuery, phoneNumber = digitsOnly)
        }

        if (!hasContactsPermission(context)) {
            Log.w(TAG, "READ_CONTACTS permission not granted")
            return null
        }

        val queryVariants = buildQueryVariants(rawQuery)
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        val candidates = mutableListOf<ContactMatch>()
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (nameIdx < 0 || numIdx < 0) return null

                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx).orEmpty().trim().replace(Regex("\\s+"), " ")
                    val num = cursor.getString(numIdx).orEmpty().replace(Regex("[\\s\\-()]"), "")
                    if (name.isBlank() || num.length < 3) continue
                    candidates.add(ContactMatch(displayName = name, phoneNumber = num))
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Contact lookup failed for $rawQuery", e)
            return null
        }

        if (candidates.isEmpty()) return null

        // Score candidates: exact > startsWith > token match > substring contains > reverse contains
        var bestMatch: ContactMatch? = null
        var bestScore = 0
        for (entry in candidates) {
            val score = scoreContactMatch(entry.displayName, queryVariants)
            if (score > bestScore) {
                bestScore = score
                bestMatch = entry
            }
        }
        return if (bestScore > 0) bestMatch else null
    }

    private fun buildQueryVariants(rawQuery: String): List<String> {
        val cleaned = rawQuery.trim()
            .lowercase()
            .replace(Regex("[,.;:!?\"'`]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        val variants = LinkedHashSet<String>()
        if (cleaned.isNotBlank()) variants.add(cleaned)

        // Strip trailing Telugu/English honorifics/postpositions that speech recognition sometimes keeps
        val trimmedSuffix = cleaned.replace(
            Regex("\\s*(?:కి|కు|ని|కో|గారికి|garu|ji|ki|ku|ko)$", RegexOption.IGNORE_CASE),
            ""
        ).trim()
        if (trimmedSuffix.length >= 2) variants.add(trimmedSuffix)

        val snapshot = variants.toList()
        for (v in snapshot) {
            SPOKEN_CONTACT_ALIASES[v]?.forEach { variants.add(it.lowercase()) }
        }
        return variants.toList()
    }

    private fun scoreContactMatch(displayName: String, queryVariants: List<String>): Int {
        val nameNorm = displayName.lowercase().replace(Regex("\\s+"), " ").trim()
        val nameCompact = nameNorm.replace(" ", "")
        val nameTokens = nameNorm.split(' ').filter { it.isNotBlank() }

        var maxScore = 0
        for (q in queryVariants) {
            val qCompact = q.replace(" ", "")
            val score = when {
                nameNorm == q || nameCompact == qCompact -> 100
                nameNorm.startsWith(q) || nameCompact.startsWith(qCompact) -> 85
                nameTokens.any { it == q } -> 80
                nameTokens.any { it.startsWith(q) && q.length >= 2 } -> 70
                nameNorm.contains(q) && q.length >= 2 -> 60
                nameCompact.contains(qCompact) && qCompact.length >= 3 -> 55
                q.contains(nameNorm) && nameNorm.length >= 3 -> 45
                else -> 0
            }
            if (score > maxScore) maxScore = score
        }
        return maxScore
    }

    fun callContact(context: Context, target: String): AppLauncher.LaunchResult {
        val cleaned = target.trim()
        if (cleaned.isBlank()) {
            return AppLauncher.LaunchResult(false, "No contact name or phone number provided.")
        }

        val digitsOnly = cleaned.filter { it.isDigit() || it == '+' }
        val isPhoneDigits = digitsOnly.length >= 3 && cleaned.count { it.isLetter() } <= 1
        if (!isPhoneDigits && !hasContactsPermission(context)) {
            return AppLauncher.LaunchResult(false, deniedContactsMessageTelugu())
        }

        val contact = lookupContactNumber(context, cleaned)
        val digits = contact?.phoneNumber ?: digitsOnly
        if (digits.length < 3) {
            return if (!hasContactsPermission(context)) {
                AppLauncher.LaunchResult(false, deniedContactsMessageTelugu())
            } else {
                AppLauncher.LaunchResult(false, "\"$cleaned\" కాంటాక్ట్ దొరకలేదు.")
            }
        }

        val label = contact?.displayName ?: digits
        val useDirectCall = hasCallPermission(context)
        val action = if (useDirectCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
        return try {
            val intent = Intent(action, Uri.parse("tel:${Uri.encode(digits)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val msg = if (useDirectCall) "Calling $label" else "Opened dialer for $label"
            AppLauncher.LaunchResult(true, msg)
        } catch (e: Exception) {
            Log.w(TAG, "Call intent failed", e)
            AppLauncher.LaunchResult(false, "Unable to place call to $label.")
        }
    }

    /**
     * Parses recipient and message separated by "|" or ":" (e.g., "Naresh|Hi" or "9876543210: Hello").
     */
    fun sendSms(context: Context, rawTarget: String): AppLauncher.LaunchResult {
        val cleaned = rawTarget.trim()
        if (cleaned.isBlank()) {
            return AppLauncher.LaunchResult(false, "Missing SMS recipient and message.")
        }

        val separator = when {
            cleaned.contains("|") -> "|"
            cleaned.contains(":") -> ":"
            else -> null
        }

        val recipientRaw = if (separator != null) cleaned.substringBefore(separator).trim() else cleaned
        val messageBody = if (separator != null) cleaned.substringAfter(separator).trim() else ""

        val digitsOnly = recipientRaw.filter { it.isDigit() || it == '+' }
        val isPhoneDigits = digitsOnly.length >= 3 && recipientRaw.count { it.isLetter() } <= 1
        if (!isPhoneDigits && !hasContactsPermission(context)) {
            return AppLauncher.LaunchResult(false, deniedContactsMessageTelugu())
        }

        val contact = lookupContactNumber(context, recipientRaw)
        val phoneNumber = contact?.phoneNumber ?: digitsOnly
        val displayLabel = contact?.displayName ?: recipientRaw

        if (phoneNumber.length < 3) {
            return if (!hasContactsPermission(context)) {
                AppLauncher.LaunchResult(false, deniedContactsMessageTelugu())
            } else {
                AppLauncher.LaunchResult(false, "\"$recipientRaw\" నంబర్ కాంటాక్ట్స్‌లో దొరకలేదు.")
            }
        }

        if (messageBody.isBlank()) {
            return openSmsComposer(context, phoneNumber, "", displayLabel)
        }

        if (hasSmsPermission(context)) {
            return try {
                val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
                if (smsManager == null) {
                    openSmsComposer(context, phoneNumber, messageBody, displayLabel)
                } else {
                    val parts = smsManager.divideMessage(messageBody)
                    if (parts.size > 1) {
                        smsManager.sendMultipartTextMessage(phoneNumber, null, parts, null, null)
                    } else {
                        smsManager.sendTextMessage(phoneNumber, null, messageBody, null, null)
                    }
                    AppLauncher.LaunchResult(true, "SMS sent to $displayLabel")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Direct SMS send failed; opening composer fallback", e)
                openSmsComposer(context, phoneNumber, messageBody, displayLabel)
            }
        }

        return openSmsComposer(context, phoneNumber, messageBody, displayLabel)
    }

    private fun openSmsComposer(
        context: Context,
        phoneNumber: String,
        body: String,
        label: String
    ): AppLauncher.LaunchResult {
        return try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phoneNumber)}")).apply {
                if (body.isNotBlank()) putExtra("sms_body", body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AppLauncher.LaunchResult(true, "Opened SMS draft for $label")
        } catch (e: Exception) {
            Log.w(TAG, "SMS composer fallback failed", e)
            AppLauncher.LaunchResult(false, "Could not open SMS app for $label.")
        }
    }
}
