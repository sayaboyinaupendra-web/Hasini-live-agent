package com.example.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import com.example.model.AgentAction
import com.example.model.AgentActionType
import com.example.model.CommandSource
import com.example.model.ParsedCommandPlan
import com.example.model.VoiceLanguage
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * 4-Tier Offline Execution Engine & Voice Matcher for OPPO Reno16 5G (CPH2865 / ColorOS 17).
 *
 * - Tier 1: Exact public Android `Settings.ACTION_*` / `MediaStore` / `Intent` launch.
 * - Tier 2: ColorOS submenu fallback — opens `Settings.ACTION_SETTINGS` and uses
 *   [AccessibilityBridge] to tap the top Settings search bar and type `colorOsSearchQuery`.
 * - Tier 3: Direct offline system actions (`CameraManager` torch, `AudioManager` streams,
 *   `GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN`, `GLOBAL_ACTION_QUICK_SETTINGS`, etc.).
 * - Tier 4: Offline Knowledge + Safety Guard — concise Telugu/English answer & safety warning
 *   for protected settings without ever bypassing Android security prompts.
 */
object OppoReno16SettingsCatalog {
    private const val TAG = "OppoReno16Catalog"
    const val MODEL_TAG = "oppo-reno16-catalog"
    const val TOTAL_SECTIONS: Int = OppoReno16CatalogData.TOTAL_SECTIONS

    val sections: List<OppoCatalogSection> get() = OppoReno16CatalogData.sections
    val entries: List<OppoCatalogEntry> get() = OppoReno16CatalogData.entries
    val totalItemsCount: Int get() = OppoReno16CatalogData.entries.size

    private val ZERO_WIDTH_REGEX = Regex("[\\u200B-\\u200D\\uFEFF]")
    private val PUNCT_REGEX = Regex("[,.;:!?।]+")
    private val WS_REGEX = Regex("\\s+")
    private val OPEN_ALIAS_REGEX = Regex(
        "\\bopen\\s+(?:cheyandi|cheyyandi|cheyyi|cheyi|chey|chay|jai|jey|jay|ji|karo|kardo)\\b",
        RegexOption.IGNORE_CASE
    )
    private val OPEN_VERB_REGEX = Regex("\\b(?:teruvu|teravandi|kholo|chupinchu|vellu|teeru)\\b", RegexOption.IGNORE_CASE)
    private val ON_ALIAS_REGEX = Regex(
        "\\bon\\s+(?:cheyandi|cheyyandi|cheyyi|cheyi|chey|chay|jai|jey|jay|ji)\\b",
        RegexOption.IGNORE_CASE
    )
    private val ON_VERB_REGEX = Regex("\\b(?:veyyi|veyi|start\\s+chey)\\b", RegexOption.IGNORE_CASE)
    private val OFF_ALIAS_REGEX = Regex(
        "\\boff\\s+(?:cheyandi|cheyyandi|cheyyi|cheyi|chey|chay|jai|jey|jay|ji)\\b",
        RegexOption.IGNORE_CASE
    )
    private val OFF_VERB_REGEX = Regex("\\b(?:aapu|aapey|band\\s+chey|band\\s+cheyi)\\b", RegexOption.IGNORE_CASE)
    private val DEFAULT_WAKE_REGEX = Regex(
        "^(?:hey|ok|okay|hi|hello|హే|ఓకే)?\\s*(?:hasini|jarvis)\\s+",
        RegexOption.IGNORE_CASE
    )
    private val EXPLICIT_OPEN_VERB_REGEX = Regex(
        "\\b(?:open|launch|show|go to|set|change|enable|disable|turn|on|off|toggle)\\b"
    )
    private val NUMERIC_VOL_BRIGHT_REGEX = Regex(
        "\\b(?:volume|brightness)\\s+(?:up|down|low|high|max|min|mute|full|\\d{1,3})\\b"
    )

    private data class IndexedEntry(
        val entry: OppoCatalogEntry,
        val titleLower: String,
        val keywordsLower: List<Pair<String, Boolean>> // (kwLower, isAsciiOnly)
    )

    private val indexedEntries: List<IndexedEntry> by lazy {
        OppoReno16CatalogData.entries.map { entry ->
            IndexedEntry(
                entry = entry,
                titleLower = entry.title.lowercase(Locale.ROOT),
                keywordsLower = entry.keywords.map { kw ->
                    val low = kw.lowercase(Locale.ROOT)
                    low to low.all { it.code < 128 }
                }
            )
        }
    }

    private val exactKeywordMap: Map<String, OppoCatalogEntry> by lazy {
        val map = HashMap<String, OppoCatalogEntry>(indexedEntries.size * 6)
        for (item in indexedEntries) {
            map.putIfAbsent(item.titleLower, item.entry)
            for ((kwLower, _) in item.keywordsLower) {
                map.putIfAbsent(kwLower, item.entry)
            }
        }
        map
    }

    fun warmUp() {
        indexedEntries.size
        exactKeywordMap.size
    }

    fun entriesForSection(sectionNumber: Int): List<OppoCatalogEntry> =
        OppoReno16CatalogData.entries.filter { it.sectionNumber == sectionNumber }

    fun findById(id: String): OppoCatalogEntry? =
        OppoReno16CatalogData.entries.firstOrNull { it.id == id }

    /**
     * Normalizes Telugu/Tanglish voice variants specifically for catalog matching:
     * - Strips leading wake words (`hasini`, `hey hasini`, `ok hasini`)
     * - Normalizes `open`, `on`, `off`, and `info/help` aliases.
     */
    fun normalizeForCatalog(rawInput: String, context: Context? = null): String {
        val customName = runCatching {
            if (context != null) com.example.data.AgentNameStore.getName(context) else "hasini"
        }.getOrDefault("hasini").trim().lowercase(Locale.ROOT)

        var s = rawInput
            .replace(ZERO_WIDTH_REGEX, "")
            .replace(PUNCT_REGEX, " ")
            .replace(WS_REGEX, " ")
            .trim()

        s = s.replace(DEFAULT_WAKE_REGEX, "")
        if (customName.length >= 2 && customName != "hasini" && customName != "jarvis") {
            val escaped = Regex.escape(customName)
            s = s.replace(Regex("^(?:hey|ok|okay|hi|hello|హే|ఓకే)?\\s*$escaped\\s+", RegexOption.IGNORE_CASE), "")
        }

        s = s.replace(OPEN_ALIAS_REGEX, "open")
        s = s.replace(OPEN_VERB_REGEX, "open")
        s = s.replace(ON_ALIAS_REGEX, "on")
        s = s.replace(ON_VERB_REGEX, "on")
        s = s.replace(OFF_ALIAS_REGEX, "off")
        s = s.replace(OFF_VERB_REGEX, "off")
        s = s.replace("ఓపెన్ చేయి", "open")
            .replace("ఓపెన్ చెయ్", "open")
            .replace("ఓపెన్ చేయండి", "open")
            .replace("తెరువు", "open")
            .replace("చూపించు", "open")
            .replace("ఆన్ చేయి", "on")
            .replace("ఆన్ చెయ్", "on")
            .replace("ఆఫ్ చేయి", "off")
            .replace("ఆఫ్ చెయ్", "off")
            .replace(WS_REGEX, " ")
            .trim()
        return s
    }

    private fun isInfoQuery(lower: String): Boolean {
        val infoCues = listOf(
            "gurinchi", "ante enti", "details", "info", "tips", "tip", "specs", "entha",
            "ela", "check chey", "what is", "how to", "explain", "guide", "advice", "about my",
            "గురించి", "అంటే ఏంటి", "వివరాలు", "టిప్స్", "ఎంత", "ఎలా"
        )
        return infoCues.any { lower.contains(it) }
    }

    private fun hasExplicitOpenVerb(lower: String): Boolean =
        EXPLICIT_OPEN_VERB_REGEX.containsMatchIn(lower) ||
            lower.contains("ఓపెన్") || lower.contains("తెరువు") || lower.contains("చూపించు") || lower.contains("మార్చు")

    /**
     * Attempts to match a spoken command against the complete OPPO Reno16 5G catalog
     * (device specs, 3 open-settings methods, setup checklist, safety notes, screenshot tutor,
     * and all 99 settings/features across Sections 1–12).
     *
     * Returns `null` if the phrase does not clearly belong to the catalog (never guesses wildly).
     */
    fun matchToCommandPlan(
        rawInput: String,
        preferredLanguage: VoiceLanguage,
        context: Context? = null
    ): ParsedCommandPlan? {
        val normalized = normalizeForCatalog(rawInput, context)
        if (normalized.length < 2) return null
        val lower = normalized.lowercase(Locale.ROOT)

        // Never hijack explicit generic web/youtube/app-specific messaging commands
        if (lower.contains("youtube") || lower.contains("google search") ||
            lower.contains("search google") || lower.contains("amazon") || lower.contains("flipkart") ||
            lower.contains("whatsapp message") || lower.contains("sms ") || lower.contains("call ") ||
            lower.contains("alarm for ") || lower.contains("timer for ") || lower.contains("minutes timer") ||
            lower.contains("expense") || lower.contains("kharchu") || lower.contains("pdf") || lower.contains("csv")
        ) {
            return null
        }

        val lang = if (normalized.any { it in '\u0C00'..'\u0C7F' }) VoiceLanguage.TELUGU else preferredLanguage

        // --- Special Meta Commands: Section 15 (Screenshot Tutor) ---
        if (lower.contains("step by step") || lower.contains("nerpinchu") ||
            lower.contains("screenshot guide") || lower.contains("settings tutor") ||
            lower.contains("స్టెప్ బై స్టెప్") || lower.contains("స్క్రీన్‌షాట్ గైడ్")
        ) {
            val reply = if (lang == VoiceLanguage.TELUGU) {
                OppoReno16CatalogData.SCREENSHOT_TUTOR_TE
            } else {
                OppoReno16CatalogData.SCREENSHOT_TUTOR_EN
            }
            return buildSettingPlan(
                intent = "Settings Step-by-Step Tutor (CPH2865)",
                language = lang,
                reply = reply,
                target = "oppo_tutor:open_settings"
            )
        }

        // --- Special Meta Commands: Section 13 (Practical Recommended Setup 7/7) ---
        if (lower.contains("setup checklist") || lower.contains("recommended setup") ||
            lower.contains("best settings") || lower.contains("phone setup") ||
            lower.contains("సెటప్ చెక్‌లిస్ట్") || lower.contains("బెస్ట్ సెట్టింగ్స్")
        ) {
            val reply = if (lang == VoiceLanguage.TELUGU) {
                OppoReno16CatalogData.RECOMMENDED_SETUP_CHECKLIST_TE.joinToString("\n")
            } else {
                OppoReno16CatalogData.RECOMMENDED_SETUP_CHECKLIST_EN.joinToString("\n")
            }
            return buildSpeakPlan("Recommended Setup Checklist (7/7)", lang, reply)
        }

        // --- Special Meta Commands: Section 14 (Important Safety Notes 5/5) ---
        if (lower.contains("safety notes") || lower.contains("safety tips") ||
            lower.contains("factory reset") || lower.contains("unknown apk") ||
            lower.contains("disable protection") || lower.contains("otp safety") ||
            lower.contains("banking pin") || lower.contains("భద్రతా సూచనలు") ||
            lower.contains("ఫ్యాక్టరీ రీసెట్")
        ) {
            val reply = if (lang == VoiceLanguage.TELUGU) {
                OppoReno16CatalogData.SAFETY_NOTES_TE.joinToString("\n")
            } else {
                OppoReno16CatalogData.SAFETY_NOTES_EN.joinToString("\n")
            }
            return buildSpeakPlan("Important Safety Notes (5/5)", lang, reply)
        }

        // --- Special Meta Commands: 3 Ways to Open Settings ---
        if (lower.contains("how to open settings") || lower.contains("settings ela open") ||
            lower.contains("ways to open settings") || lower.contains("సెట్టింగ్స్ ఎలా ఓపెన్")
        ) {
            val reply = if (lang == VoiceLanguage.TELUGU) {
                OppoReno16CatalogData.OPEN_SETTINGS_METHODS_TE
            } else {
                OppoReno16CatalogData.OPEN_SETTINGS_METHODS_EN
            }
            return buildSpeakPlan("3 Ways to Open Settings", lang, reply)
        }

        // --- Special Meta Commands: Exact CPH2865 Device Specs ---
        if (isDeviceSpecsQuery(lower)) {
            val reply = if (lang == VoiceLanguage.TELUGU) {
                OppoReno16CatalogData.DEVICE_SPECS_TE
            } else {
                OppoReno16CatalogData.DEVICE_SPECS_EN
            }
            return buildSpeakPlan("OPPO Reno16 5G (CPH2865) Specs", lang, reply)
        }

        // --- Generic "open camera" / "open brightness" / "volume up" should stay with QuickCommandParser when numeric ---
        if (NUMERIC_VOL_BRIGHT_REGEX.containsMatchIn(lower) &&
            !lower.contains("setting") && !lower.contains("call volume") && !lower.contains("media volume")
        ) {
            return null
        }

        // --- Named-app App Info / Force Stop / Clear Cache / Disable shortcut ---
        if (context != null && (lower.contains("app info") || lower.contains("force stop") ||
                lower.contains("clear cache") || lower.contains("disable "))
        ) {
            val namedPkg = extractNamedAppForDetails(context, lower)
            if (namedPkg != null) {
                val (appLabel, pkgName) = namedPkg
                val safetyNote = if (lower.contains("disable")) {
                    if (lang == VoiceLanguage.TELUGU) " సిస్టమ్ యాప్ అయితే దాని ప్రభావం తెలియకుండా డిజేబుల్ చేయకండి."
                    else " Avoid disabling pre-installed apps unless you understand the effect."
                } else ""
                val reply = if (lang == VoiceLanguage.TELUGU) {
                    "$appLabel యాప్ వివరాలు ఓపెన్ చేస్తున్నాను.$safetyNote"
                } else {
                    "Opening $appLabel app info.$safetyNote"
                }
                return buildSettingPlan(
                    intent = "App Info: $appLabel",
                    language = lang,
                    reply = reply,
                    target = "oppo_pkg:$pkgName||$appLabel"
                )
            }
        }

        // --- Match against ALL 99 catalog entries ---
        val bestEntry = findBestEntry(lower) ?: return null
        val wantsInfoOnly = (bestEntry.tier == OppoExecutionTier.OFFLINE_GUIDE_ONLY) ||
            (isInfoQuery(lower) && !hasExplicitOpenVerb(lower))

        if (wantsInfoOnly) {
            val reply = buildConciseReply(bestEntry, lang, includeOpeningPrefix = false)
            return buildSpeakPlan(
                intent = "${bestEntry.title} (Info)",
                language = lang,
                reply = reply
            )
        }

        val reply = buildConciseReply(bestEntry, lang, includeOpeningPrefix = true)
        return buildSettingPlan(
            intent = bestEntry.title,
            language = lang,
            reply = reply,
            target = "oppo:${bestEntry.id}||${normalized.take(120)}"
        )
    }

    private fun isDeviceSpecsQuery(lower: String): Boolean {
        val exactSpecsPhrases = listOf(
            "phone details", "phone specs", "my phone specs", "my phone details",
            "naa phone details", "naa phone specs", "cph2865", "reno16 specs", "reno 16 specs",
            "processor entha", "ram entha", "storage entha", "camera entha", "camera mp",
            "battery capacity", "battery mah", "software version", "build number",
            "display size", "phone specifications", "mobile details", "mobile specs",
            "నా ఫోన్ వివరాలు", "ఫోన్ స్పెక్స్", "ఫోన్ డీటెయిల్స్", "ర్యామ్ ఎంత", "స్టోరేజ్ ఎంత"
        )
        if (exactSpecsPhrases.any { lower.contains(it) }) return true
        val hasPhone = lower.contains("phone") || lower.contains("mobile") || lower.contains("oppo") || lower.contains("reno")
        val hasSpecWord = lower.contains("specs") || lower.contains("ram") || lower.contains("storage") ||
            lower.contains("processor") || lower.contains("snapdragon") || lower.contains("camera") ||
            lower.contains("battery") || lower.contains("version")
        return hasPhone && hasSpecWord && isInfoQuery(lower)
    }

    private fun findBestEntry(lower: String): OppoCatalogEntry? {
        // Guard against single-word false positives like "open settings" matching a sub-item
        if (lower in setOf("settings", "open settings", "mobile settings", "phone settings", "సెట్టింగ్స్", "open సెట్టింగ్స్")) {
            return null
        }

        // Fast O(1) exact keyword lookup first (<0.1ms)
        exactKeywordMap[lower]?.let { return it }
        val strippedVerb = lower
            .removePrefix("open ")
            .removePrefix("on ")
            .removePrefix("off ")
            .trim()
        if (strippedVerb != lower) {
            exactKeywordMap[strippedVerb]?.let { return it }
        }

        var best: OppoCatalogEntry? = null
        var bestScore = 0

        for (indexed in indexedEntries) {
            var score = 0
            val titleLower = indexed.titleLower
            if (titleLower.length >= 4 && lower.contains(titleLower)) {
                score = 100 + titleLower.length
            }

            for ((kwLower, isAsciiOnly) in indexed.keywordsLower) {
                if (kwLower.length >= 3 && containsWholeOrUnicode(lower, kwLower, isAsciiOnly)) {
                    val s = 60 + kwLower.length
                    if (s > score) score = s
                }
            }

            if (score > bestScore) {
                bestScore = score
                best = indexed.entry
            }
        }
        return if (bestScore >= 63) best else null
    }

    private fun containsWholeOrUnicode(haystack: String, needle: String, isAsciiOnly: Boolean): Boolean {
        if (!isAsciiOnly) return haystack.contains(needle)
        val idx = haystack.indexOf(needle)
        if (idx < 0) return false
        if (needle.contains(' ')) return true
        val startOk = idx == 0 || haystack[idx - 1] == ' '
        val endIdx = idx + needle.length
        val endOk = endIdx == haystack.length || haystack[endIdx] == ' '
        return startOk && endOk
    }

    private fun extractNamedAppForDetails(context: Context, lower: String): Pair<String, String>? {
        val cleaned = lower
            .replace(Regex("\\b(?:open|show|app info|force stop|clear cache|disable|uninstall|settings)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.length < 2) return null
        val match = runCatching { InstalledAppsRepository.resolveApp(context, cleaned) }.getOrNull()
            ?: return null
        return match.label to match.packageName
    }

    private fun buildConciseReply(
        entry: OppoCatalogEntry,
        language: VoiceLanguage,
        includeOpeningPrefix: Boolean
    ): String {
        val info = if (language == VoiceLanguage.TELUGU) entry.teluguInfo else entry.englishInfo
        val safety = if (language == VoiceLanguage.TELUGU) entry.safetyWarningTe else entry.safetyWarningEn
        return buildString {
            if (includeOpeningPrefix) {
                when (language) {
                    VoiceLanguage.TELUGU -> append("${entry.teluguTitle} ఓపెన్ చేస్తున్నాను.")
                    VoiceLanguage.ENGLISH -> append("Opening ${entry.title}.")
                }
                if (safety.isNotBlank()) {
                    append(" ")
                    append(safety)
                }
            } else {
                append(info)
                if (safety.isNotBlank()) {
                    append(" ")
                    append(safety)
                }
            }
        }.trim()
    }

    private fun buildSettingPlan(
        intent: String,
        language: VoiceLanguage,
        reply: String,
        target: String
    ): ParsedCommandPlan {
        val action = AgentAction(AgentActionType.OPEN_SETTING, target = target, delayMs = 0, description = intent)
        val raw = JSONObject()
            .put("intent", intent)
            .put("language", language.code)
            .put("reply", reply)
            .put(
                "actions",
                JSONArray().put(
                    JSONObject()
                        .put("type", action.type.jsonName)
                        .put("target", target)
                        .put("delayMs", 0)
                        .put("description", intent)
                )
            )
            .toString(2)
        return ParsedCommandPlan(
            intent = intent,
            language = language,
            reply = reply,
            actions = listOf(action),
            rawJson = raw,
            source = CommandSource.QUICK,
            modelUsed = MODEL_TAG
        )
    }

    private fun buildSpeakPlan(
        intent: String,
        language: VoiceLanguage,
        reply: String
    ): ParsedCommandPlan {
        val action = AgentAction(AgentActionType.SPEAK_ONLY, target = null, delayMs = 0, description = intent)
        return ParsedCommandPlan(
            intent = intent,
            language = language,
            reply = reply,
            actions = listOf(action),
            rawJson = JSONObject()
                .put("intent", intent)
                .put("language", language.code)
                .put("reply", reply)
                .toString(2),
            source = CommandSource.QUICK,
            modelUsed = MODEL_TAG
        )
    }

    /**
     * Executes encoded targets (`oppo:<id>||<raw>`, `oppo_pkg:<pkg>||<label>`,
     * `oppo_tutor:open_settings`) through the 4-tier offline execution architecture.
     * Safe to invoke from [AccessibilityBridge.executeAction] (suspending for Tier 2).
     */
    suspend fun executeEncodedTarget(context: Context, encodedTarget: String): AppLauncher.LaunchResult {
        return when {
            encodedTarget.startsWith("oppo_tutor:") -> {
                safeStartActivity(context, Intent(Settings.ACTION_SETTINGS), "Settings (Step-by-Step Tutor)")
            }
            encodedTarget.startsWith("oppo_pkg:") -> {
                val parts = encodedTarget.removePrefix("oppo_pkg:").split("||", limit = 2)
                val pkg = parts.getOrNull(0).orEmpty()
                val label = parts.getOrNull(1).orEmpty().ifBlank { pkg }
                val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:$pkg")
                }
                safeStartActivity(context, details, "$label App Info")
            }
            encodedTarget.startsWith("oppo:") -> {
                val parts = encodedTarget.removePrefix("oppo:").split("||", limit = 2)
                val id = parts.getOrNull(0).orEmpty()
                val rawCommand = parts.getOrNull(1).orEmpty()
                val entry = findById(id)
                    ?: return safeStartActivity(context, Intent(Settings.ACTION_SETTINGS), "Settings")
                executeEntry(context, entry, rawCommand)
            }
            else -> SystemSettingsHelper.openSetting(context, encodedTarget)
        }
    }

    /**
     * Synchronous Tier 1 / Tier 3 launcher for UI taps inside `SettingsScreen`.
     */
    fun launchEntrySync(context: Context, entry: OppoCatalogEntry): AppLauncher.LaunchResult {
        if (entry.tier == OppoExecutionTier.OFFLINE_GUIDE_ONLY) {
            return AppLauncher.LaunchResult(true, entry.englishInfo)
        }
        entry.directActionKey?.let { key ->
            tryDirectAction(context, key, entry.title.lowercase(Locale.ROOT), entry)?.let { return it }
        }
        entry.primaryAction?.let { action ->
            val res = launchByActionSpec(context, action, entry.title)
            if (res.succeeded) return res
        }
        entry.fallbackAction?.let { fb ->
            val res = launchByActionSpec(context, fb, entry.title)
            if (res.succeeded) return res
        }
        return safeStartActivity(context, Intent(Settings.ACTION_SETTINGS), entry.title)
    }

    /**
     * Full 4-Tier offline execution for a catalog entry.
     */
    suspend fun executeEntry(
        context: Context,
        entry: OppoCatalogEntry,
        rawCommand: String = ""
    ): AppLauncher.LaunchResult {
        val lower = rawCommand.lowercase(Locale.ROOT)

        if (entry.tier == OppoExecutionTier.OFFLINE_GUIDE_ONLY) {
            return AppLauncher.LaunchResult(true, entry.englishInfo)
        }

        // Tier 3: Direct offline system action where Android allows
        entry.directActionKey?.let { key ->
            tryDirectAction(context, key, lower, entry)?.let { res ->
                if (res.succeeded) return res
            }
        }

        // Tier 1: Exact public Android Settings / MediaStore / Intent action
        if (!entry.primaryAction.isNullOrBlank()) {
            val primaryRes = launchByActionSpec(context, entry.primaryAction, entry.title)
            if (primaryRes.succeeded) return primaryRes
        }

        // Tier 2: ColorOS submenu fallback — open Settings and search via AccessibilityBridge
        val searchQuery = entry.colorOsSearchQuery
        if (!searchQuery.isNullOrBlank() && AccessibilityBridge.isConnected.value) {
            val openedSettings = safeStartActivity(context, Intent(Settings.ACTION_SETTINGS), "Settings")
            if (openedSettings.succeeded) {
                AccessibilityBridge.awaitPackageOrScreenChange(
                    expectedPackage = "com.android.settings",
                    previousPackage = AccessibilityBridge.getCurrentWindowPackage(),
                    timeoutMs = 900L
                )
                delay(280L)
                val typed = AccessibilityBridge.searchInsideSettings(searchQuery)
                if (typed) {
                    return AppLauncher.LaunchResult(true, "Opened Settings and searched \"$searchQuery\" for ${entry.title}")
                }
            }
        }

        // Fallback public Settings page if defined
        if (!entry.fallbackAction.isNullOrBlank()) {
            val fbRes = launchByActionSpec(context, entry.fallbackAction, entry.title)
            if (fbRes.succeeded) return fbRes
        }

        return safeStartActivity(context, Intent(Settings.ACTION_SETTINGS), "Settings (${entry.title})")
    }

    private fun tryDirectAction(
        context: Context,
        key: String,
        lower: String,
        entry: OppoCatalogEntry
    ): AppLauncher.LaunchResult? {
        return when (key) {
            "split_screen" -> {
                val ok = AccessibilityBridge.toggleSplitScreen()
                if (ok) AppLauncher.LaunchResult(true, "Toggled Split Screen")
                else AppLauncher.LaunchResult(false, entry.englishInfo)
            }
            "quick_settings" -> {
                val ok = AccessibilityBridge.openQuickSettingsGlobal()
                if (ok) AppLauncher.LaunchResult(true, "Opened Quick Settings")
                else safeStartActivity(context, Intent(Settings.ACTION_SETTINGS), "Quick Settings")
            }
            "media_volume" -> {
                if (lower.contains("up") || lower.contains("down") || lower.contains("mute") ||
                    lower.contains("low") || lower.contains("max") || Regex("\\d").containsMatchIn(lower)
                ) {
                    SystemControlManager.adjustVolume(context, lower)
                } else {
                    safeStartActivity(context, Intent(Settings.ACTION_SOUND_SETTINGS), "Media Volume Settings")
                }
            }
            "call_volume" -> {
                if (lower.contains("up") || lower.contains("down") || lower.contains("mute") ||
                    lower.contains("low") || lower.contains("max") || Regex("\\d").containsMatchIn(lower)
                ) {
                    adjustCallVolume(context, lower)
                } else {
                    safeStartActivity(context, Intent(Settings.ACTION_SOUND_SETTINGS), "Call Volume Settings")
                }
            }
            "still_camera" -> {
                val res = safeStartActivity(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera")
                if (res.succeeded) res else AppLauncher.openAppByName(context, "Camera")
            }
            "video_camera" -> {
                val res = safeStartActivity(context, Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA), "Video Camera")
                if (res.succeeded) res else safeStartActivity(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera")
            }
            "front_camera" -> {
                val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                    putExtra("android.intent.extras.CAMERA_FACING", 1)
                    putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                    putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
                }
                val res = safeStartActivity(context, intent, "Front Camera")
                if (res.succeeded) res else AppLauncher.openAppByName(context, "Camera")
            }
            "gallery" -> AppLauncher.openAppByName(context, "Photos")
            "clock" -> AppLauncher.openAppByName(context, "Clock")
            "play_store" -> {
                val playIntent = context.packageManager.getLaunchIntentForPackage("com.android.vending")
                if (playIntent != null) safeStartActivity(context, playIntent, "Google Play Store (Play Protect)")
                else null
            }
            "chatgpt" -> {
                val chatIntent = context.packageManager.getLaunchIntentForPackage("com.openai.chatgpt")
                if (chatIntent != null) safeStartActivity(context, chatIntent, "ChatGPT")
                else AppLauncher.LaunchResult(true, entry.englishInfo)
            }
            "date_time" -> {
                if (lower.contains("date") || lower.contains("time") || lower.contains("తేదీ")) {
                    safeStartActivity(context, Intent(Settings.ACTION_DATE_SETTINGS), "Date & Time Settings")
                } else null
            }
            "captions" -> {
                if (lower.contains("caption") || lower.contains("క్యాప్షన్")) {
                    safeStartActivity(context, Intent(Settings.ACTION_CAPTIONING_SETTINGS), "Captions Settings")
                } else null
            }
            "special_access_dispatch" -> {
                when {
                    lower.contains("notification access") ->
                        safeStartActivity(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Notification Access")
                    lower.contains("unknown") ->
                        safeStartActivity(
                            context,
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                                data = Uri.parse("package:${context.packageName}")
                            },
                            "Install Unknown Apps"
                        )
                    lower.contains("modify system") || lower.contains("write settings") ->
                        SystemControlManager.openWriteSettingsWithFallback(context)
                    lower.contains("unrestricted data") ->
                        safeStartActivity(
                            context,
                            Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            },
                            "Unrestricted Data Usage"
                        )
                    lower.contains("overlay") || lower.contains("display over") || lower.contains("draw over") ->
                        safeStartActivity(
                            context,
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                                data = Uri.parse("package:${context.packageName}")
                            },
                            "Display Over Other Apps"
                        )
                    else -> null
                }
            }
            else -> null
        }
    }

    private fun adjustCallVolume(context: Context, norm: String): AppLauncher.LaunchResult {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return AppLauncher.LaunchResult(false, "Audio service unavailable.")
        val stream = AudioManager.STREAM_VOICE_CALL
        val maxVol = audio.getStreamMaxVolume(stream).coerceAtLeast(1)
        val pct = Regex("(\\d{1,3})").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return runCatching {
            val target = when {
                norm.contains("max") || norm.contains("full") -> maxVol
                pct != null && pct in 0..100 -> ((pct / 100f) * maxVol).toInt().coerceIn(1, maxVol)
                norm.contains("down") || norm.contains("low") || norm.contains("decrease") ->
                    (audio.getStreamVolume(stream) - 1).coerceAtLeast(1)
                else -> (audio.getStreamVolume(stream) + 1).coerceAtMost(maxVol)
            }
            audio.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
            val resultPct = (target * 100) / maxVol
            AppLauncher.LaunchResult(true, "Call volume set to $resultPct%")
        }.getOrElse {
            safeStartActivity(context, Intent(Settings.ACTION_SOUND_SETTINGS), "Call Volume Settings")
        }
    }

    private fun launchByActionSpec(context: Context, spec: String, label: String): AppLauncher.LaunchResult {
        val intent = when {
            spec == "com.android.settings.TetherSettings" -> Intent().setComponent(
                ComponentName("com.android.settings", "com.android.settings.TetherSettings")
            )
            spec == Settings.ACTION_MANAGE_OVERLAY_PERMISSION ||
                spec == Settings.ACTION_MANAGE_WRITE_SETTINGS ||
                spec == Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES ||
                spec == Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS -> {
                Intent(spec).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            }
            spec == Settings.ACTION_APP_NOTIFICATION_SETTINGS -> {
                Intent(spec).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            }
            spec == Settings.ACTION_BIOMETRIC_ENROLL && Build.VERSION.SDK_INT < Build.VERSION_CODES.R -> {
                Intent(Settings.ACTION_SECURITY_SETTINGS)
            }
            else -> Intent(spec)
        }
        return safeStartActivity(context, intent, label)
    }

    private fun safeStartActivity(context: Context, intent: Intent, label: String): AppLauncher.LaunchResult {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val resolved = intent.resolveActivity(context.packageManager)
            if (resolved == null) {
                Log.d(TAG, "No activity resolved for $label (${intent.action})")
                return AppLauncher.LaunchResult(false, "$label page not directly exposed on this build.")
            }
            context.startActivity(intent)
            AppLauncher.LaunchResult(true, "Opened $label")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch $label", e)
            AppLauncher.LaunchResult(false, "Could not open $label directly.")
        }
    }
}
