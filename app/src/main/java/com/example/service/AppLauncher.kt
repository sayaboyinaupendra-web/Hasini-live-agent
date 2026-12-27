package com.example.service

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import java.util.Locale

object AppLauncher {
    private const val TAG = "AppLauncher"

    data class LaunchResult(val succeeded: Boolean, val message: String)

    private val SITE_ALIASES: Map<String, String> = mapOf(
        "irctc" to "https://www.irctc.co.in",
        "ఐఆర్‌సిటిసి" to "https://www.irctc.co.in",
        "ఐఆర్సిటిసి" to "https://www.irctc.co.in",
        "amazon" to "https://www.amazon.in",
        "అమెజాన్" to "https://www.amazon.in",
        "flipkart" to "https://www.flipkart.com",
        "ఫ్లిప్‌కార్ట్" to "https://www.flipkart.com",
        "google" to "https://www.google.com",
        "గూగుల్" to "https://www.google.com",
        "youtube" to "https://www.youtube.com",
        "yt" to "https://www.youtube.com",
        "యూట్యూబ్" to "https://www.youtube.com",
        "gmail" to "https://mail.google.com",
        "maps" to "https://maps.google.com",
        "swiggy" to "https://www.swiggy.com",
        "స్విగ్గీ" to "https://www.swiggy.com",
        "zomato" to "https://www.zomato.com",
        "జొమాటో" to "https://www.zomato.com",
        "redbus" to "https://www.redbus.in",
        "makemytrip" to "https://www.makemytrip.com",
        "bookmyshow" to "https://in.bookmyshow.com",
        "cricbuzz" to "https://www.cricbuzz.com",
        "wikipedia" to "https://www.wikipedia.org",
        "wiki" to "https://www.wikipedia.org",
        "twitter" to "https://x.com",
        "x" to "https://x.com",
        "instagram" to "https://www.instagram.com",
        "insta" to "https://www.instagram.com",
        "facebook" to "https://www.facebook.com",
        "fb" to "https://www.facebook.com",
        "linkedin" to "https://www.linkedin.com",
        "github" to "https://github.com",
        "chatgpt" to "https://chatgpt.com",
        "netflix" to "https://www.netflix.com",
        "hotstar" to "https://www.hotstar.com",
        "myntra" to "https://www.myntra.com",
        "meesho" to "https://www.meesho.com",
        "paytm" to "https://paytm.com",
        "phonepe" to "https://www.phonepe.com",
        "gpay" to "https://pay.google.com",
        "google news" to "https://news.google.com",
        "news" to "https://news.google.com",
        "eenadu" to "https://www.eenadu.net",
        "sakshi" to "https://www.sakshi.com",
        "andhrajyothy" to "https://www.andhrajyothy.com",
        "tv9" to "https://tv9telugu.com",
        // Travel & Transit
        "abhibus" to "https://www.abhibus.com",
        "అభిబస్" to "https://www.abhibus.com",
        "రెడ్‌బస్" to "https://www.redbus.in",
        "apsrtc" to "https://www.apsrtconline.in",
        "tsrtc" to "https://www.tgsrtcbus.in",
        "tgsrtc" to "https://www.tgsrtcbus.in",
        "goibibo" to "https://www.goibibo.com",
        "easemytrip" to "https://www.easemytrip.com",
        "cleartrip" to "https://www.cleartrip.com",
        "ixigo" to "https://www.ixigo.com",
        "uber" to "https://m.uber.com",
        "ఉబర్" to "https://m.uber.com",
        "ola" to "https://www.olacabs.com",
        "ఓలా" to "https://www.olacabs.com",
        "rapido" to "https://www.rapido.bike",
        "రాపిడో" to "https://www.rapido.bike",
        "nammayatri" to "https://nammayatri.in",
        "namma yatri" to "https://nammayatri.in",
        "నమ్మ యాత్రి" to "https://nammayatri.in",
        // Food Delivery, Quick Commerce & FSSAI
        "instamart" to "https://www.swiggy.com/instamart",
        "swiggy instamart" to "https://www.swiggy.com/instamart",
        "ఇన్‌స్టామార్ట్" to "https://www.swiggy.com/instamart",
        "blinkit" to "https://blinkit.com",
        "బ్లింకిట్" to "https://blinkit.com",
        "zepto" to "https://www.zeptonow.com",
        "జెప్టో" to "https://www.zeptonow.com",
        "bigbasket" to "https://www.bigbasket.com",
        "బిగ్‌బాస్కెట్" to "https://www.bigbasket.com",
        "jiomart" to "https://www.jiomart.com",
        "జియోమార్ట్" to "https://www.jiomart.com",
        "dominos" to "https://www.dominos.co.in",
        "domino's" to "https://www.dominos.co.in",
        "డొమినోస్" to "https://www.dominos.co.in",
        "kfc" to "https://online.kfc.co.in",
        "mcdonalds" to "https://www.mcdonaldsindia.com",
        "mcdonald's" to "https://www.mcdonaldsindia.com",
        "magicpin" to "https://magicpin.in",
        "fssai" to "https://foscos.fssai.gov.in",
        "foscos" to "https://foscos.fssai.gov.in"
    )

    private val TRAVEL_FOOD_WEB_FALLBACK_KEYS: Set<String> = setOf(
        "irctc", "ఐఆర్‌సిటిసి", "ఐఆర్సిటిసి",
        "redbus", "రెడ్‌బస్", "abhibus", "అభిబస్",
        "apsrtc", "tsrtc", "tgsrtc",
        "makemytrip", "goibibo", "easemytrip", "cleartrip", "ixigo",
        "uber", "ఉబర్", "ola", "ఓలా", "rapido", "రాపిడో",
        "nammayatri", "namma yatri", "నమ్మ యాత్రి",
        "swiggy", "స్విగ్గీ", "zomato", "జొమాటో",
        "instamart", "swiggy instamart", "ఇన్‌స్టామార్ట్",
        "blinkit", "బ్లింకిట్", "zepto", "జెప్టో",
        "bigbasket", "బిగ్‌బాస్కెట్", "jiomart", "జియోమార్ట్",
        "dominos", "domino's", "డొమినోస్", "kfc",
        "mcdonalds", "mcdonald's", "magicpin",
        "fssai", "foscos"
    )

    private val DOMAIN_REGEX = Regex(
        "^(?:https?://)?([a-z0-9-]+(?:\\.[a-z0-9-]+)+)(?::\\d+)?(?:/[^\\s]*)?$",
        RegexOption.IGNORE_CASE
    )

    fun isWebOnlyAlias(rawName: String): Boolean {
        val key = rawName.trim().lowercase(Locale.ROOT)
        return key in setOf(
            "irctc", "ఐఆర్‌సిటిసి", "ఐఆర్సిటిసి",
            "cricbuzz", "wikipedia", "wiki", "redbus", "రెడ్‌బస్",
            "abhibus", "అభిబస్", "apsrtc", "tsrtc", "tgsrtc",
            "makemytrip", "goibibo", "easemytrip", "cleartrip", "ixigo",
            "fssai", "foscos",
            "bookmyshow", "chatgpt", "github", "eenadu", "sakshi",
            "andhrajyothy", "tv9", "google news"
        )
    }

    fun normalizeUrl(rawInput: String): String? {
        val cleaned = rawInput.trim().trimEnd('.', ',', '!', '?')
        if (cleaned.isBlank()) return null

        val lower = cleaned.lowercase(Locale.ROOT)
        // Reject non-web URI schemes for safety.
        val colonIdx = lower.indexOf(':')
        if (colonIdx > 0) {
            val scheme = lower.substring(0, colonIdx)
            if (scheme !in setOf("http", "https")) return null
            if (lower.startsWith("http://") || lower.startsWith("https://")) {
                val parsed = runCatching { Uri.parse(cleaned) }.getOrNull() ?: return null
                return if (!parsed.host.isNullOrBlank()) cleaned else null
            }
        }

        SITE_ALIASES[lower]?.let { return it }

        // Check normalized spacing variant (e.g., "red bus" -> "redbus", "book my show" -> "bookmyshow")
        val compact = lower.replace(Regex("\\s+"), "")
        SITE_ALIASES[compact]?.let { return it }

        // Check domain pattern like "irctc.co.in", "amazon.in", "openai.com/blog"
        val candidate = cleaned.replace(Regex("\\s+dot\\s+", RegexOption.IGNORE_CASE), ".")
            .replace(" ", "")
        if (DOMAIN_REGEX.matches(candidate)) {
            return if (candidate.startsWith("http://", ignoreCase = true) ||
                candidate.startsWith("https://", ignoreCase = true)
            ) {
                candidate
            } else {
                "https://$candidate"
            }
        }
        return null
    }

    fun openUrl(context: Context, rawUrlOrSite: String): LaunchResult {
        val normalized = normalizeUrl(rawUrlOrSite)
            ?: return searchWeb(context, rawUrlOrSite)
        val displayHost = runCatching { Uri.parse(normalized).host }.getOrNull()
            ?.removePrefix("www.")
            .orEmpty()
            .ifBlank { rawUrlOrSite.trim() }

        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val result = startSafe(context, viewIntent, displayHost)
        return if (result.succeeded) {
            result
        } else {
            // Fallback without CATEGORY_BROWSABLE in case a custom browser omits it.
            startSafe(context, Intent(Intent.ACTION_VIEW, Uri.parse(normalized)), displayHost)
        }
    }

    fun searchWeb(context: Context, rawQuery: String): LaunchResult {
        val query = rawQuery.trim()
        if (query.isBlank()) {
            return openUrl(context, "https://www.google.com")
        }

        val encoded = Uri.encode(query)
        val searchUrl = Uri.parse("https://www.google.com/search?q=$encoded")

        // Prefer Chrome directly when installed so the exact search URL opens cleanly.
        val chromeIntent = Intent(Intent.ACTION_VIEW, searchUrl).apply {
            setPackage("com.android.chrome")
        }
        val chromeRes = startSafe(context, chromeIntent, "Chrome search for \"$query\"")
        if (chromeRes.succeeded) return chromeRes

        val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
        }
        val directResult = startSafe(context, webSearchIntent, "Web search for \"$query\"")
        if (directResult.succeeded) return directResult

        val fallbackBrowser = Intent(Intent.ACTION_VIEW, searchUrl)
        return startSafe(context, fallbackBrowser, "Browser search for \"$query\"")
    }

    fun openAppByName(context: Context, rawName: String): LaunchResult {
        val target = rawName.trim().lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trimEnd('.', ',', '!', '?')
            .removeSuffix(" app")
            .removeSuffix(" యాప్")
            .trim()
        if (target.isBlank()) return LaunchResult(false, "No app name specified.")

        // System built-in intents that don't always have standard launcher labels
        when {
            target == "settings" || target == "సెట్టింగ్స్" ->
                return startSafe(context, Intent(Settings.ACTION_SETTINGS), "Settings")

            target == "wifi" || target == "wi-fi" || target == "వైఫై" ->
                return SystemControlManager.openSettingPage(context, "wifi")

            target == "bluetooth" || target == "బ్లూటూత్" ->
                return SystemControlManager.openSettingPage(context, "bluetooth")

            target == "phone" || target == "dialer" || target == "ఫోన్" ->
                return startSafe(context, Intent(Intent.ACTION_DIAL), "Phone")

            target == "camera" || target == "కెమెరా" ->
                return startSafe(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera")

            target == "messages" || target == "sms" || target == "మెసేజెస్" ->
                return startSafe(
                    context,
                    Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_MESSAGING) },
                    "Messages"
                )

            target == "contacts" || target == "కాంటాక్ట్స్" -> {
                val catRes = startSafe(
                    context,
                    Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_CONTACTS) },
                    "Contacts"
                )
                return if (catRes.succeeded) catRes else startSafe(
                    context,
                    Intent(Intent.ACTION_VIEW, android.provider.ContactsContract.Contacts.CONTENT_URI),
                    "Contacts"
                )
            }

            target == "gallery" || target == "photos" || target == "గ్యాలరీ" || target == "ఫోటోలు" -> {
                val catRes = startSafe(
                    context,
                    Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_GALLERY) },
                    "Gallery"
                )
                return if (catRes.succeeded) catRes else startSafe(
                    context,
                    Intent(Intent.ACTION_VIEW).apply { type = "image/*" },
                    "Gallery"
                )
            }

            target == "files" || target == "file manager" || target == "my files" || target == "downloads" || target == "ఫైల్స్" -> {
                val catRes = startSafe(
                    context,
                    Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_FILES) },
                    "Files"
                )
                return if (catRes.succeeded) catRes else startSafe(
                    context,
                    Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS),
                    "Files"
                )
            }

            target.contains("voiceagent") || target.contains("voice agent") ->
                return LaunchResult(true, "VoiceAgent is already open.")
        }

        // Strict exact alias -> exact package -> exact label -> unique startsWith match
        when (val outcome = InstalledAppsRepository.resolveAppStrict(context, rawName)) {
            is InstalledAppsRepository.AppResolveOutcome.ExactMatch -> {
                val resolved = outcome.app
                val launchIntent = context.packageManager.getLaunchIntentForPackage(resolved.packageName)
                if (launchIntent != null) {
                    Log.i(TAG, "Opening ${resolved.label} (${resolved.packageName})…")
                    val launched = startSafe(context, launchIntent, resolved.label)
                    return if (launched.succeeded) {
                        LaunchResult(true, "Opening ${resolved.label}…")
                    } else launched
                }
            }
            is InstalledAppsRepository.AppResolveOutcome.Ambiguous -> {
                val options = outcome.candidates.joinToString(", ") { it.label }
                return LaunchResult(
                    succeeded = false,
                    message = "Which app do you want me to open? Matches: $options"
                )
            }
            InstalledAppsRepository.AppResolveOutcome.NotFound -> Unit
        }

        // Fallback for Clock / Alarms / Calculator system categories if exact package names weren't matched
        if (target == "clock" || target == "alarms" || target == "alarm" || target == "క్లాక్" || target == "గడియారం") {
            return startSafe(
                context,
                Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS),
                "Alarms"
            )
        }
        if (target == "calculator" || target == "calc" || target == "కాలిక్యులేటర్") {
            val calcIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_CALCULATOR)
            }
            val calcRes = startSafe(context, calcIntent, "Calculator")
            if (calcRes.succeeded) return calcRes
        }

        // Only open a website when the user clearly gave a known web-only alias or domain name
        if (isWebOnlyAlias(target) || DOMAIN_REGEX.matches(rawName.trim())) {
            normalizeUrl(rawName)?.let { url ->
                return openUrl(context, url)
            }
        }

        // Deep-link web fallback for known Travel, Transit, Food & Grocery services when app isn't installed
        val compactTarget = target.replace(Regex("\\s+"), "")
        if (target in TRAVEL_FOOD_WEB_FALLBACK_KEYS || compactTarget in TRAVEL_FOOD_WEB_FALLBACK_KEYS) {
            normalizeUrl(target)?.let { url ->
                val webResult = openUrl(context, url)
                return if (webResult.succeeded) {
                    LaunchResult(true, "App not installed — opening ${webResult.message.removePrefix("Opened ")} in browser…")
                } else webResult
            }
        }

        // Explicit safe web fallbacks only for exact core aliases when native app isn't installed
        return when (target) {
            "youtube", "yt", "యూట్యూబ్" ->
                startSafe(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")), "YouTube")

            "chrome", "google chrome", "క్రోమ్" ->
                startSafe(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")), "Browser")

            "maps", "google maps", "map", "మ్యాప్స్", "గూగుల్ మ్యాప్స్" ->
                startSafe(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com")), "Maps")

            else -> LaunchResult(
                succeeded = false,
                message = "Which app do you want me to open? I didn't find an exact match for \"$rawName\"."
            )
        }
    }

    fun resolveTargetPackage(context: Context, rawName: String): String? {
        val target = rawName.trim().lowercase(Locale.ROOT)
        if (target.isBlank()) return null
        return when {
            target == "settings" || target == "సెట్టింగ్స్" -> "com.android.settings"
            target == "wifi" || target == "wi-fi" || target == "వైఫై" -> "com.android.settings"
            target == "bluetooth" || target == "బ్లూటూత్" -> "com.android.settings"
            target.contains("voiceagent") || target.contains("voice agent") -> context.packageName
            else -> InstalledAppsRepository.resolveApp(context, rawName)?.packageName
        }
    }

    fun dialNumber(context: Context, number: String): LaunchResult {
        val cleaned = number.filter { it.isDigit() || it == '+' }
        if (cleaned.isBlank()) {
            return startSafe(context, Intent(Intent.ACTION_DIAL), "Phone dialer")
        }
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned"))
        return startSafe(context, intent, "Dialer for $cleaned")
    }

    fun searchYouTube(context: Context, query: String): LaunchResult {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            return startSafe(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")), "YouTube")
        }
        // 1. Direct YouTube app search intent with exact query.
        val appIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", cleanQuery)
        }
        val appResult = startSafe(context, appIntent, "YouTube search for \"$cleanQuery\"")
        if (appResult.succeeded) return appResult

        // 2. Fallback: URL-encoded YouTube search URL.
        val encoded = Uri.encode(cleanQuery)
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=$encoded")
        )
        return startSafe(context, webIntent, "YouTube search for \"$cleanQuery\"")
    }

    fun openWhatsAppChat(context: Context, messageOrPhone: String): LaunchResult {
        val trimmed = messageOrPhone.trim()
        val digitsOnly = trimmed.filter { it.isDigit() || it == '+' }
        val intent = if (digitsOnly.length >= 7 && digitsOnly.length == trimmed.replace(" ", "").length) {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$digitsOnly"))
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage("com.whatsapp")
                putExtra(Intent.EXTRA_TEXT, trimmed)
            }
        }
        val result = startSafe(context, intent, "WhatsApp")
        return if (result.succeeded) result else openAppByName(context, "WhatsApp")
    }

    private fun startSafe(context: Context, intent: Intent, label: String): LaunchResult {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            LaunchResult(true, "Opened $label")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch $label", e)
            LaunchResult(false, "Could not open $label: ${e.localizedMessage ?: "app unavailable"}")
        }
    }
}
