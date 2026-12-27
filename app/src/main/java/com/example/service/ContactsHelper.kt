package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.model.VoiceLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Handles reading contacts (English + Telugu/phonetic matching), reading phone numbers aloud,
 * calling contacts, and rejecting/ending active or ringing calls via TelecomManager.
 * All ContentResolver lookups run safely on Dispatchers.IO.
 */
object ContactsHelper {
    private const val TAG = "ContactsHelper"

    private val FAMILY_ALIASES: Map<String, List<String>> = mapOf(
        "amma" to listOf("amma", "mom", "mother", "mummy", "ammi", "అమ్మ", "మామ్"),
        "nanna" to listOf("nanna", "nana", "dad", "father", "papa", "daddy", "నాన్న", "డాడ్"),
        "anna" to listOf("anna", "brother", "bro", "annaya", "అన్న", "అన్నయ్య"),
        "akka" to listOf("akka", "sister", "sis", "akkaya", "అక్క", "అక్కయ్య"),
        "thammudu" to listOf("thammudu", "tammudu", "brother", "bro", "తమ్ముడు"),
        "chelli" to listOf("chelli", "sister", "sis", "చెల్లి"),
        "bava" to listOf("bava", "బావ"),
        "mama" to listOf("mama", "mamayya", "uncle", "మామ", "మామయ్య"),
        "pinni" to listOf("pinni", "aunt", "పిన్ని"),
        "babai" to listOf("babai", "uncle", "బాబాయి"),
        "nazeer" to listOf("nazeer", "nazir", "nasir", "నజీర్", "నజిర్"),
        "suresh" to listOf("suresh", "సురేష్"),
        "ramesh" to listOf("ramesh", "రమేష్"),
        "raju" to listOf("raju", "రాజు"),
        "ravi" to listOf("ravi", "రవి"),
        "kiran" to listOf("kiran", "కిరణ్"),
        "sai" to listOf("sai", "సాయి"),
        "naresh" to listOf("naresh", "నరేష్")
    )

    suspend fun findContact(context: Context, query: String): ContactMatch? =
        withContext(Dispatchers.IO) {
            findContactBlocking(context, query)
        }

    fun findContactBlocking(context: Context, rawQuery: String): ContactMatch? {
        val cleaned = rawQuery.trim()
            .removeSuffix("'s number")
            .removeSuffix(" number")
            .removeSuffix(" నంబర్")
            .removeSuffix(" ఫోన్ నంబర్")
            .trim()
        if (cleaned.isBlank()) return null

        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return null

        val candidateTokens = buildSearchVariants(cleaned)
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        var exactMatch: ContactMatch? = null
        var partialMatch: ContactMatch? = null

        runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val displayName = cursor.getString(nameIdx)?.trim().orEmpty()
                    val number = cursor.getString(numIdx)?.trim().orEmpty()
                    if (displayName.isBlank() || number.isBlank()) continue

                    val lowerName = displayName.lowercase(Locale.ROOT)
                    val translitName = transliterateTeluguToLatin(lowerName)
                    val normName = normalizePhonetic(translitName)

                    for (token in candidateTokens) {
                        val normToken = normalizePhonetic(transliterateTeluguToLatin(token))
                        if (lowerName == token || (normToken.isNotBlank() && normName == normToken)) {
                            exactMatch = ContactMatch(displayName, number)
                            break
                        }
                        if (partialMatch == null && (
                                lowerName.contains(token) ||
                                    token.contains(lowerName) ||
                                    (normToken.length >= 3 && (normName.contains(normToken) || normToken.contains(normName)))
                                )
                        ) {
                            partialMatch = ContactMatch(displayName, number)
                        }
                    }
                    if (exactMatch != null) break
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "Contact query failed for \"$rawQuery\"", e)
        }

        return exactMatch ?: partialMatch
    }

    fun findCallerNameByNumber(context: Context, phoneNumber: String): String? {
        val cleanDigits = phoneNumber.filter { it.isDigit() }
        if (cleanDigits.length < 4) return null
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return null

        val lookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        return runCatching {
            context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.trim() else null
            }
        }.getOrNull()
    }

    suspend fun readContactNumber(
        context: Context,
        rawName: String,
        language: VoiceLanguage
    ): AppLauncher.LaunchResult = withContext(Dispatchers.IO) {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            val msg = when (language) {
                VoiceLanguage.TELUGU -> "కాంటాక్ట్ నంబర్ చదవడానికి Contacts permission ఇవ్వండి."
                VoiceLanguage.ENGLISH -> "Please grant Contacts permission in Settings to read phone numbers."
            }
            return@withContext AppLauncher.LaunchResult(false, msg)
        }

        val match = findContactBlocking(context, rawName)
            ?: return@withContext AppLauncher.LaunchResult(
                false,
                when (language) {
                    VoiceLanguage.TELUGU -> "\"$rawName\" అనే కాంటాక్ట్ దొరకలేదు."
                    VoiceLanguage.ENGLISH -> "I couldn't find a contact named \"$rawName\"."
                }
            )

        val readableDigits = match.phoneNumber.filter { it.isDigit() || it == '+' }
            .chunked(1).joinToString(" ")
        val msg = when (language) {
            VoiceLanguage.TELUGU -> "${match.displayName} నంబర్: $readableDigits"
            VoiceLanguage.ENGLISH -> "${match.displayName}'s number is ${match.phoneNumber}."
        }
        AppLauncher.LaunchResult(true, msg)
    }

    suspend fun callContactAsync(context: Context, rawTarget: String): AppLauncher.LaunchResult =
        withContext(Dispatchers.IO) {
            val target = rawTarget.trim()
            val digitsOnly = target.filter { it.isDigit() || it == '+' }
            if (digitsOnly.length >= 3 && digitsOnly.length == target.replace(" ", "").length) {
                return@withContext placeCallOrDial(context, digitsOnly, digitsOnly)
            }
            val match = findContactBlocking(context, target)
                ?: return@withContext PersonalToolsManager.callContact(context, target)
            placeCallOrDial(context, match.phoneNumber, match.displayName)
        }

    private fun placeCallOrDial(
        context: Context,
        phoneNumber: String,
        label: String
    ): AppLauncher.LaunchResult {
        val cleanNum = phoneNumber.filter { it.isDigit() || it == '+' }
        val hasCallPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        return try {
            val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
            val intent = Intent(action, Uri.parse("tel:$cleanNum")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val msg = if (hasCallPerm) "Calling $label" else "Opened dialer for $label ($cleanNum)"
            AppLauncher.LaunchResult(true, msg)
        } catch (e: Exception) {
            Log.w(TAG, "Call intent failed for $label", e)
            AppLauncher.LaunchResult(false, "Could not place call to $label.")
        }
    }

    @SuppressLint("MissingPermission")
    fun endCurrentCall(context: Context, language: VoiceLanguage = VoiceLanguage.ENGLISH): AppLauncher.LaunchResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return AppLauncher.LaunchResult(
                false,
                when (language) {
                    VoiceLanguage.TELUGU -> "కాల్ కట్ చేయడానికి Android 9 లేదా అంతకంటే కొత్త వెర్షన్ కావాలి."
                    VoiceLanguage.ENGLISH -> "Ending calls requires Android 9 or newer."
                }
            )
        }
        val hasAnswerPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ANSWER_PHONE_CALLS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasAnswerPerm) {
            return AppLauncher.LaunchResult(
                false,
                when (language) {
                    VoiceLanguage.TELUGU -> "కాల్ కట్ చేయడానికి Settings లో Phone / Answer Calls permission ఇవ్వండి."
                    VoiceLanguage.ENGLISH -> "Please grant Answer Phone Calls permission in Settings to cut calls."
                }
            )
        }
        return runCatching {
            val tm = context.getSystemService(TelecomManager::class.java)
            @Suppress("DEPRECATION")
            val ended = tm?.endCall() == true
            if (ended) {
                AppLauncher.LaunchResult(
                    true,
                    when (language) {
                        VoiceLanguage.TELUGU -> "కాల్ కట్ చేశాను."
                        VoiceLanguage.ENGLISH -> "Call ended."
                    }
                )
            } else {
                AppLauncher.LaunchResult(
                    false,
                    when (language) {
                        VoiceLanguage.TELUGU -> "ప్రస్తుతం యాక్టివ్ కాల్ ఏదీ కనిపించలేదు."
                        VoiceLanguage.ENGLISH -> "No active or ringing call to end right now."
                    }
                )
            }
        }.getOrElse { e ->
            Log.w(TAG, "endCall() failed", e)
            AppLauncher.LaunchResult(false, "Could not end the call: ${e.localizedMessage ?: "error"}")
        }
    }

    private fun buildSearchVariants(raw: String): List<String> {
        val lower = raw.lowercase(Locale.ROOT).trim()
        val variants = LinkedHashSet<String>()
        variants.add(lower)
        val translit = transliterateTeluguToLatin(lower)
        if (translit.isNotBlank()) variants.add(translit)

        for ((canonical, aliases) in FAMILY_ALIASES) {
            if (aliases.any { lower == it || lower.contains(it) || translit == it }) {
                variants.add(canonical)
                variants.addAll(aliases)
            }
        }
        return variants.toList()
    }

    private fun normalizePhonetic(input: String): String =
        input.lowercase(Locale.ROOT)
            .replace("ee", "i")
            .replace("oo", "u")
            .replace("aa", "a")
            .replace("ph", "f")
            .replace("zh", "z")
            .replace("sh", "s")
            .replace(Regex("[^a-z0-9]"), "")

    /**
     * Lightweight Telugu-to-Latin phonetic transliteration for contact lookup
     * (e.g. "నజీర్" -> "nazir", "అమ్మ" -> "amma", "రవి" -> "ravi").
     */
    private fun transliterateTeluguToLatin(text: String): String {
        if (text.none { it in '\u0C00'..'\u0C7F' }) return text
        val map = mapOf(
            'అ' to "a", 'ఆ' to "aa", 'ఇ' to "i", 'ఈ' to "ee", 'ఉ' to "u", 'ఊ' to "oo",
            'ఎ' to "e", 'ఏ' to "e", 'ఐ' to "ai", 'ఒ' to "o", 'ఓ' to "o", 'ఔ' to "au",
            'క' to "k", 'ఖ' to "kh", 'గ' to "g", 'ఘ' to "gh",
            'చ' to "ch", 'ఛ' to "ch", 'జ' to "j", 'ఝ' to "jh",
            'ట' to "t", 'ఠ' to "th", 'డ' to "d", 'ఢ' to "dh", 'ణ' to "n",
            'త' to "t", 'థ' to "th", 'ద' to "d", 'ధ' to "dh", 'న' to "n",
            'ప' to "p", 'ఫ' to "f", 'బ' to "b", 'భ' to "bh", 'మ' to "m",
            'య' to "y", 'ర' to "r", 'ల' to "l", 'ళ' to "l", 'వ' to "v",
            'శ' to "sh", 'ష' to "sh", 'స' to "s", 'హ' to "h",
            'ా' to "a", 'ి' to "i", 'ీ' to "ee", 'ు' to "u", 'ూ' to "oo",
            'ె' to "e", 'ే' to "e", 'ై' to "ai", 'ొ' to "o", 'ో' to "o", 'ౌ' to "au",
            'ం' to "m", 'ః' to "h", '్' to ""
        )
        return buildString(text.length * 2) {
            for (ch in text) {
                append(map[ch] ?: ch)
            }
        }
    }
}
