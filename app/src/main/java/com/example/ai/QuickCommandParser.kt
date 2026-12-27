package com.example.ai

import com.example.model.AgentAction
import com.example.model.AgentActionType
import com.example.model.CommandSource
import com.example.model.ParsedCommandPlan
import com.example.model.VoiceLanguage
import com.example.service.AppLauncher
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fast offline local parser for voice commands in Telugu, English, and Hindi.
 * Handles direct website URLs, Google web searches, YouTube searches, dynamic app launches
 * (including aliases), uninstalls, specific system settings pages, flashlight, volume, brightness,
 * alarms, timers, lock screen, click by text, type/submit text, scroll, back/home, dial, and read screen
 * — with zero API key delay or internet required.
 */
object QuickCommandParser {

    // Pre-compiled regexes for zero-allocation <2ms parsing
    private val ZERO_WIDTH_REGEX = Regex("[\\u200B-\\u200D\\uFEFF]")
    private val WS_REGEX = Regex("\\s+")
    private val OPEN_PHONETIC_REGEX = Regex(
        "\\bopen\\s+(?:cheyandi|cheyyandi|cheyyi|cheyi|chey|chay|che|chai|jai|jey|jay|ji|jee|cheyru|cheyava|cheyara|karo|kardo)\\b",
        RegexOption.IGNORE_CASE
    )
    private val OPEN_WORD_REGEX = Regex(
        "\\b(?:teruvu|teravandi|teravava|teeru|kholo|kholiye|khol)\\b",
        RegexOption.IGNORE_CASE
    )
    private val ON_PHONETIC_REGEX = Regex(
        "\\bon\\s+(?:cheyandi|cheyyandi|cheyyi|cheyi|chey|chay|jai|jey|jay|ji|karo|kardo)\\b",
        RegexOption.IGNORE_CASE
    )
    private val ON_WORD_REGEX = Regex("\\b(?:veyyi|veyi|vesey|veeyi)\\b", RegexOption.IGNORE_CASE)
    private val OFF_PHONETIC_REGEX = Regex(
        "\\boff\\s+(?:cheyandi|cheyyandi|cheyyi|cheyi|chey|chay|jai|jey|jay|ji|karo|kardo)\\b",
        RegexOption.IGNORE_CASE
    )
    private val OFF_WORD_REGEX = Regex("\\b(?:aapu|aapey|aapandi|band\\s+chey|band\\s+cheyi)\\b", RegexOption.IGNORE_CASE)
    private val DEFAULT_WAKE_REGEX = Regex(
        "^(?:(?:hey|ok|okay|hi|hello|హే|ఓకే|హాయ్)\\s+)?(?:hasini|hasinee|hashini|haasini|హాసిని|హాసినీ)(?:\\s*[,.:!?]+|\\s+)+",
        RegexOption.IGNORE_CASE
    )

    // Pre-compiled single-token STT mis-hear corrections map (O(1) lookup)
    private val STT_CORRECTIONS: Map<String, String> = mapOf(
        "settigs" to "settings",
        "setings" to "settings",
        "seting" to "setting",
        "settin" to "settings",
        "sethings" to "settings",
        "whatsap" to "whatsapp",
        "watsapp" to "whatsapp",
        "watsap" to "whatsapp",
        "whatapp" to "whatsapp",
        "tarch" to "torch",
        "torc" to "torch",
        "flshlight" to "flashlight",
        "flashlite" to "flashlight",
        "bateri" to "battery",
        "batry" to "battery",
        "batery" to "battery",
        "blutooth" to "bluetooth",
        "blutoot" to "bluetooth",
        "hotspote" to "hotspot",
        "hotspat" to "hotspot",
        "brigtnes" to "brightness",
        "brightnes" to "brightness",
        "volum" to "volume",
        "valume" to "volume",
        "yotube" to "youtube",
        "utube" to "youtube",
        "calulator" to "calculator",
        "calculater" to "calculator",
        "kamara" to "camera",
        "camara" to "camera",
        "crome" to "chrome",
        "krom" to "chrome",
        "gogle" to "google",
        "alram" to "alarm",
        "alaram" to "alarm",
        "dispaly" to "display"
    )

    // Pre-compiled Telugu Unicode -> canonical English tokens for zero-lag bilingual commands
    private val TELUGU_DIRECT_REPLACEMENTS: List<Pair<String, String>> = listOf(
        "ఓపెన్ చేయండి" to "open",
        "ఓపెన్ చేయి" to "open",
        "ఓపెన్ చెయ్" to "open",
        "తెరవండి" to "open",
        "తెరువు" to "open",
        "ఓపెన్" to "open",
        "ఆన్ చేయండి" to "on",
        "ఆన్ చేయి" to "on",
        "ఆన్ చెయ్" to "on",
        "వెయ్యి" to "on",
        "ఆఫ్ చేయండి" to "off",
        "ఆఫ్ చేయి" to "off",
        "ఆఫ్ చెయ్" to "off",
        "ఆపు" to "off",
        "పెంచు" to "up",
        "పెంచండి" to "up",
        "తగ్గించు" to "down",
        "తగ్గించండి" to "down",
        "రామ్ ఎక్స్‌పాన్షన్" to "ram expansion",
        "రామ్ ఎక్స్పాన్షన్" to "ram expansion",
        "యాప్ లాక్" to "app lock",
        "ప్రైవేట్ సేఫ్" to "private safe",
        "క్లోన్ యాప్స్" to "clone apps",
        "స్ప్లిట్ స్క్రీన్" to "split screen",
        "మొబైల్ డేటా" to "mobile data",
        "హాట్‌స్పాట్" to "hotspot",
        "హాట్ స్పాట్" to "hotspot",
        "కాలిక్యులేటర్" to "calculator",
        "కాంటాక్ట్స్" to "contacts",
        "సెట్టింగ్స్" to "settings",
        "బ్రైట్‌నెస్" to "brightness",
        "వాల్యూమ్" to "volume",
        "బ్లూటూత్" to "bluetooth",
        "ఫ్లాష్‌లైట్" to "flashlight",
        "ఫ్లాష్ లైట్" to "flashlight",
        "టార్చ్" to "torch",
        "డిస్‌ప్లే" to "display",
        "బ్యాటరీ" to "battery",
        "వైఫై" to "wifi",
        "వై-ఫై" to "wifi",
        "వాట్సాప్" to "whatsapp",
        "యూట్యూబ్" to "youtube",
        "మ్యాప్స్" to "maps",
        "క్రోమ్" to "chrome",
        "కెమెరా" to "camera",
        "వీడియో" to "video",
        "క్లాక్" to "clock",
        "అలారం" to "alarm",
        "మెసేజ్" to "messages",
        "రీసెంట్ యాప్స్" to "recent apps",
        "రీసెంట్" to "recent apps"
    )

    @Volatile
    private var warmedUp = false

    /**
     * Pre-warms QuickCommandParser regexes, lookup tables, VoiceAliasStore, and OPPO catalog
     * on a background thread at app launch for <2ms voice matching.
     */
    fun warmUp(context: android.content.Context? = null) {
        if (warmedUp) return
        warmedUp = true
        if (context != null) {
            com.example.data.VoiceAliasStore.warmUp(context)
        }
        com.example.service.OppoReno16SettingsCatalog.warmUp()
        // Touch compiled regexes/maps
        STT_CORRECTIONS.size
        TELUGU_DIRECT_REPLACEMENTS.size
        normalizePhoneticCommand("open settings")
    }

    fun tryParse(
        rawInput: String,
        preferredLanguage: VoiceLanguage,
        context: android.content.Context? = null
    ): ParsedCommandPlan? = tryParseInternal(rawInput, preferredLanguage, context, allowAliasLookup = true)

    private fun tryParseInternal(
        rawInput: String,
        preferredLanguage: VoiceLanguage,
        context: android.content.Context?,
        allowAliasLookup: Boolean
    ): ParsedCommandPlan? {
        val rawCleaned = rawInput
            .replace(ZERO_WIDTH_REGEX, "")
            .replace(WS_REGEX, " ")
            .trim()
            .trimEnd('.', '!', '?', '।')
        if (rawCleaned.isBlank()) return null

        val text = stripLeadingWakeWord(rawCleaned, context)
        if (text.isBlank()) return null

        // 000. Ultra-fast <1ms personal VoiceAliasStore lookup (user-trained Telugu/Tanglish shortcuts)
        if (allowAliasLookup) {
            if (context != null) com.example.data.VoiceAliasStore.init(context)
            val aliasTarget = com.example.data.VoiceAliasStore.matchExactWithOptionalWake(rawCleaned, text)
            if (aliasTarget != null) {
                return tryParseInternal(
                    rawInput = aliasTarget,
                    preferredLanguage = preferredLanguage,
                    context = context,
                    allowAliasLookup = false
                )
            }
        }

        val phoneticText = normalizePhoneticCommand(text)
        val lower = text.lowercase()
        val phoneticLower = phoneticText.lowercase()
        val detectedLang = detectLanguageHint(text, preferredLanguage)

        // 00. Instant 0ms local answers for time, date, day, and battery (never call Gemini API)
        parseLocalSystemInfo(phoneticLower, detectedLang)?.let { return it }

        // 00a. Instant 0ms local Wi-Fi (LAN) smart device control (no internet required)
        val lanController = if (context != null) {
            com.example.service.LocalDeviceController.getInstance(context)
        } else {
            com.example.service.LocalDeviceController.peekInstance()
        }
        lanController?.parseVoiceCommand(text)?.let { match ->
            val devName = match.device.name
            val actionLabel = match.actionLabel
            return buildPlan(
                intent = "Control $devName: $actionLabel",
                language = detectedLang,
                reply = localized(
                    detectedLang,
                    "Sending $actionLabel to $devName on Wi-Fi.",
                    "వైఫై ద్వారా $devName కి $actionLabel పంపుతున్నాను."
                ),
                action = AgentAction(
                    AgentActionType.LOCAL_DEVICE_CONTROL,
                    target = "${match.device.id}||${match.actionKey}",
                    delayMs = 0,
                    description = "$devName → $actionLabel"
                )
            )
        }

        // 00a2. Instant 0ms OPPO Reno16 5G (CPH2865 / ColorOS 17) Complete Settings & Features Catalog (15/15 sections, 99 items)
        com.example.service.OppoReno16SettingsCatalog.matchToCommandPlan(
            rawInput = phoneticText,
            preferredLanguage = detectedLang,
            context = context
        )?.let { return it }

        // 00b. Instant 0ms pop-up menu / dialog / dropdown click ("select X", "click Allow/OK/Cancel/Skip")
        extractPopupOrButtonClick(text)?.let { target ->
            return buildPlan(
                intent = "Click \"$target\"",
                language = detectedLang,
                reply = localized(detectedLang, "Done, clicked $target.", "సరే, $target క్లిక్ చేశాను."),
                action = AgentAction(AgentActionType.CLICK_TEXT, target = target, delayMs = 0, description = "Click \"$target\"")
            )
        }

        // 0. Instant local direct YouTube search (handles "youtube lo ... pettu" and "youtube open chesi ... pettu")
        extractYouTubeQuery(text)?.let { query ->
            return buildPlan(
                intent = "Search YouTube for \"$query\"",
                language = detectedLang,
                reply = localized(detectedLang, "Searching YouTube for $query.", "యూట్యూబ్‌లో $query వెతుకుతున్నాను.", "यूट्यूब पर $query खोज रहा हूँ।"),
                action = AgentAction(AgentActionType.SEARCH_YOUTUBE, target = query, delayMs = 0, description = "Search YouTube for \"$query\"")
            )
        }

        // 0b. Instant local Google web search (handles "google lo ... search chey", "browser open chesi ... search chey", etc.)
        extractWebSearchQuery(text)?.let { query ->
            return buildPlan(
                intent = "Search Google for \"$query\"",
                language = detectedLang,
                reply = localized(detectedLang, "Searching Google for $query.", "గూగుల్‌లో $query వెతుకుతున్నాను.", "गूगल पर $query खोज रहा हूँ।"),
                action = AgentAction(AgentActionType.SEARCH_WEB, target = query, delayMs = 0, description = "Google search \"$query\"")
            )
        }

        // 0b2. Instant online product price comparison (Amazon.in + Flipkart)
        extractPriceCompareQuery(text)?.let { productQuery ->
            val (amazonUrl, flipkartUrl) = WorkflowPromptTemplates.buildPriceComparisonUrls(productQuery)
            return buildMultiActionPlan(
                intent = "Compare prices for \"$productQuery\"",
                language = detectedLang,
                reply = localized(
                    detectedLang,
                    "Sare mama, opening Amazon and Flipkart to compare prices for $productQuery.",
                    "సరే మామ, $productQuery ధరలు పోల్చడానికి అమెజాన్ మరియు ఫ్లిప్‌కార్ట్ తెరుస్తున్నాను."
                ),
                actions = listOf(
                    AgentAction(AgentActionType.OPEN_URL, target = amazonUrl, delayMs = 0, description = "Amazon search \"$productQuery\""),
                    AgentAction(AgentActionType.OPEN_URL, target = flipkartUrl, delayMs = 900, description = "Flipkart search \"$productQuery\"")
                )
            )
        }

        // 0b3. Direct Gmail open / search (skips summarize, urgent, draft, and reply AI workflows)
        extractDirectGmailSearchOrOpen(text)?.let { gmailQuery ->
            val isInbox = gmailQuery == "in:inbox"
            val url = if (isInbox) {
                "https://mail.google.com/mail/u/0/#inbox"
            } else {
                "https://mail.google.com/mail/u/0/#search/${android.net.Uri.encode(gmailQuery)}"
            }
            val desc = if (isInbox) "Open Gmail inbox" else "Search Gmail: $gmailQuery"
            return buildPlan(
                intent = desc,
                language = detectedLang,
                reply = if (isInbox) {
                    localized(detectedLang, "Opening Gmail inbox.", "జీమెయిల్ ఇన్‌బాక్స్ తెరుస్తున్నాను.")
                } else {
                    localized(detectedLang, "Searching Gmail for $gmailQuery.", "జీమెయిల్‌లో $gmailQuery వెతుకుతున్నాను.")
                },
                action = AgentAction(AgentActionType.OPEN_URL, target = url, delayMs = 0, description = desc)
            )
        }

        // 0c. Instant local direct URL / Website opening (handles "browser open chesi irctc open chey", "open amazon.in", etc.)
        extractWebsiteTarget(text)?.let { site ->
            val normalizedUrl = AppLauncher.normalizeUrl(site)
            if (normalizedUrl != null) {
                val hostLabel = site.trim().removePrefix("https://").removePrefix("http://").removePrefix("www.")
                return buildPlan(
                    intent = "Open website $hostLabel",
                    language = detectedLang,
                    reply = localized(detectedLang, "Opening $hostLabel.", "$hostLabel తెరుస్తున్నాను.", "$hostLabel खोल रहा हूँ।"),
                    action = AgentAction(AgentActionType.OPEN_URL, target = normalizedUrl, delayMs = 0, description = "Open $hostLabel")
                )
            }
        }

        // 0d. Instant local Notebook OCR: "photo teesi notes lo save chey"
        if (isScanNoteCommand(lower)) {
            return buildPlan(
                intent = "Scan notebook photo into Notes",
                language = detectedLang,
                reply = localized(
                    detectedLang,
                    "Opening camera. Take a clear photo of your notebook.",
                    "కెమెరా తెరుస్తున్నాను. మీ నోట్‌బుక్ ఫోటో తీయండి.",
                    "कैमरा खोल रहा हूँ। अपनी नोटबुक की साफ फोटो लें।"
                ),
                action = AgentAction(
                    AgentActionType.SCAN_NOTE_PHOTO,
                    delayMs = 0,
                    description = "Capture photo & OCR to Notes"
                )
            )
        }

        // 0e. Instant local "phone open chesi <number> ki call chey"
        if (lower.contains("phone open chesi") || lower.contains("ఫోన్ ఓపెన్ చేసి")) {
            extractPhoneNumber(text)?.let { number ->
                return buildPlan(
                    intent = "Call $number",
                    language = detectedLang,
                    reply = localized(detectedLang, "Calling $number.", "$number కు కాల్ చేస్తున్నాను.", "$number को कॉल कर रहा हूँ।"),
                    action = AgentAction(AgentActionType.CALL_CONTACT, target = number, delayMs = 0, description = "Call $number")
                )
            }
        }

        // 1. Instant local single-intent system controls (run BEFORE compound filter so phrases like "alarm pettu" stay 0ms offline)
        if (matchesAny(
                lower,
                "lock phone", "lock screen", "lock my phone", "turn off screen", "lock mobile",
                "ఫోన్ లాక్ చేయి", "ఫోన్ లాక్", "స్క్రీన్ లాక్", "లాక్ చేయి", "మొబైల్ లాక్",
                "फोन लॉक करो", "फ़ोन लॉक करो", "स्क्रीन लॉक करो", "लॉक करो"
            )
        ) {
            return buildPlan(
                intent = "Lock phone screen",
                language = detectedLang,
                reply = localized(detectedLang, "Locking your phone.", "మీ ఫోన్ లాక్ చేస్తున్నాను.", "आपका फोन लॉक कर रहा हूँ।"),
                action = AgentAction(AgentActionType.LOCK_SCREEN, delayMs = 0, description = "Lock device screen")
            )
        }

        // 2. Flashlight / Torch
        parseFlashlight(phoneticLower, detectedLang)?.let { return it }

        // 3. Volume (skip when user asks for "sound/volume settings")
        parseVolume(phoneticLower, detectedLang)?.let { return it }

        // 4. Brightness (skip when user asks for "brightness/display settings")
        parseBrightness(phoneticLower, detectedLang)?.let { return it }

        // 5. Alarm & Timer
        parseAlarm(text, phoneticLower, detectedLang)?.let { return it }
        parseTimer(text, phoneticLower, detectedLang)?.let { return it }

        if (isCompoundCommand(lower)) return null

        // 0f. Simple dictated note ("save note ...", "create note ...")
        extractQuickNoteText(text)?.let { noteText ->
            return buildPlan(
                intent = "Save note",
                language = detectedLang,
                reply = localized(detectedLang, "Saving your note.", "మీ నోట్ సేవ్ చేస్తున్నాను.", "आपका नोट सेव कर रहा हूँ।"),
                action = AgentAction(AgentActionType.CREATE_NOTE, target = noteText, delayMs = 0, description = "Save note")
            )
        }

        // 6. Uninstall app
        extractUninstallTarget(text)?.let { target ->
            return buildPlan(
                intent = "Uninstall $target",
                language = detectedLang,
                reply = localized(detectedLang, "Opening uninstall for $target.", "$target అన్‌ఇన్‌స్టాల్ తెరుస్తున్నాను.", "$target अनइंस्टॉल खोल रहा हूँ।"),
                action = AgentAction(AgentActionType.UNINSTALL_APP, target = target, delayMs = 0, description = "Uninstall $target")
            )
        }

        // 7. Specific Settings pages & quick offline tasks (uses phonetic-normalized text)
        parseSettingPage(phoneticLower, detectedLang)?.let { return it }

        // 8. Submit text (type + Enter/Search/Send) & Type text
        extractSubmitTextTarget(text)?.let { payload ->
            return buildPlan(
                intent = "Type and submit \"$payload\"",
                language = detectedLang,
                reply = localized(detectedLang, "Searching $payload.", "$payload టైప్ చేసి సబ్మిట్ చేస్తున్నాను.", "$payload टाइप करके सबमिट कर रहा हूँ।"),
                action = AgentAction(AgentActionType.SUBMIT_TEXT, target = payload, delayMs = 0, description = "Submit \"$payload\"")
            )
        }
        extractTypeTextTarget(text)?.let { payload ->
            return buildPlan(
                intent = "Type \"$payload\"",
                language = detectedLang,
                reply = localized(detectedLang, "Typing $payload.", "$payload టైప్ చేస్తున్నాను.", "$payload टाइप कर रहा हूँ।"),
                action = AgentAction(AgentActionType.TYPE_TEXT, target = payload, delayMs = 0, description = "Type \"$payload\"")
            )
        }

        // 9. Direct Click by Text
        extractClickTarget(text)?.let { target ->
            return buildPlan(
                intent = "Click \"$target\"",
                language = detectedLang,
                reply = localized(detectedLang, "Clicking $target.", "$target మీద క్లిక్ చేస్తున్నాను.", "$target पर क्लिक कर रहा हूँ।"),
                action = AgentAction(AgentActionType.CLICK_TEXT, target = target, delayMs = 0, description = "Click \"$target\"")
            )
        }

        // 10. End / Reject call ("cut the call", "call reject chey", "కాల్ కట్ చేయి")
        if (isEndCallCommand(lower)) {
            return buildPlan(
                intent = "End / reject call",
                language = detectedLang,
                reply = localized(detectedLang, "Ending the call.", "కాల్ కట్ చేస్తున్నాను."),
                action = AgentAction(AgentActionType.END_CALL, target = detectedLang.code, delayMs = 0, description = "End/reject call")
            )
        }

        // 10b. Read contact's phone number aloud ("Read Nazeer's number", "Amma number cheppu", "అమ్మ నంబర్ చెప్పు")
        extractReadNumberTarget(text)?.let { contactName ->
            return buildPlan(
                intent = "Read $contactName's number",
                language = detectedLang,
                reply = localized(detectedLang, "Checking $contactName's number.", "$contactName నంబర్ చూస్తున్నాను."),
                action = AgentAction(
                    AgentActionType.READ_CONTACT_NUMBER,
                    target = "$contactName||${detectedLang.code}",
                    delayMs = 0,
                    description = "Read $contactName's number"
                )
            )
        }

        // 10c. Dial phone number or call contact
        extractPhoneNumber(text)?.let { number ->
            return buildPlan(
                intent = "Dial $number",
                language = detectedLang,
                reply = localized(detectedLang, "Calling $number.", "$number కు కాల్ చేస్తున్నాను."),
                action = AgentAction(AgentActionType.CALL_CONTACT, target = number, delayMs = 0, description = "Call $number")
            )
        }
        extractContactCallTarget(text)?.let { contactName ->
            return buildPlan(
                intent = "Call $contactName",
                language = detectedLang,
                reply = localized(detectedLang, "Calling $contactName.", "$contactName కి కాల్ చేస్తున్నాను."),
                action = AgentAction(AgentActionType.CALL_CONTACT, target = contactName, delayMs = 0, description = "Call $contactName")
            )
        }

        // 11. Read screen
        if (matchesAny(
                lower,
                "read screen", "what is on my screen", "what's on my screen",
                "స్క్రీన్ చదువు", "స్క్రీన్ మీద ఏముంది", "स्क्रीन पढ़ो", "स्क्रीन पर क्या है"
            )
        ) {
            return buildPlan(
                intent = "Read current screen",
                language = detectedLang,
                reply = localized(detectedLang, "Reading the screen.", "స్క్రీన్ చదువుతున్నాను.", "स्क्रीन पढ़ रहा हूँ।"),
                action = AgentAction(AgentActionType.READ_SCREEN, description = "Read visible screen text")
            )
        }

        // 12. System navigation & scroll
        when {
            matchesAny(lower, "go home", "home screen", "home", "హోమ్‌కి వెళ్ళు", "హోమ్ వెళ్ళు", "హోమ్", "होम जाओ", "होम स्क्रीन", "होम", "ghar jao") ->
                return buildPlan(
                    intent = "Go to Home screen",
                    language = detectedLang,
                    reply = localized(detectedLang, "Going home.", "హోమ్ స్క్రీన్‌కు వెళ్తున్నాను.", "होम स्क्रीन पर जा रहा हूँ।"),
                    action = AgentAction(AgentActionType.GO_HOME, description = "Navigate to Home screen")
                )

            matchesAny(lower, "go back", "back", "వెనక్కి వెళ్ళు", "వెనక్కి", "బ్యాక్", "वापस जाओ", "वापस", "पीछे जाओ", "बैक") ->
                return buildPlan(
                    intent = "Navigate back",
                    language = detectedLang,
                    reply = localized(detectedLang, "Going back.", "వెనక్కి వెళ్తున్నాను.", "वापस जा रहा हूँ।"),
                    action = AgentAction(AgentActionType.GO_BACK, description = "Press system Back button")
                )

            matchesAny(lower, "swipe left", "left swipe", "next page", "next item", "ఎడమవైపు స్వైప్", "లెఫ్ట్ స్వైప్", "ఎడమవైపు") ->
                return buildPlan(
                    intent = "Swipe left",
                    language = detectedLang,
                    reply = localized(detectedLang, "Swiping left.", "ఎడమవైపు స్వైప్ చేస్తున్నాను."),
                    action = AgentAction(AgentActionType.SWIPE_LEFT, description = "Swipe left (right to left)")
                )

            matchesAny(lower, "swipe right", "right swipe", "previous page", "previous item", "కుడివైపు స్వైప్", "రైట్ స్వైప్", "కుడివైపు") ->
                return buildPlan(
                    intent = "Swipe right",
                    language = detectedLang,
                    reply = localized(detectedLang, "Swiping right.", "కుడివైపు స్వైప్ చేస్తున్నాను."),
                    action = AgentAction(AgentActionType.SWIPE_RIGHT, description = "Swipe right (left to right)")
                )

            matchesAny(lower, "scroll down", "swipe down", "move down", "కిందకి స్క్రోల్ చేయి", "కిందకి స్క్రోల్", "కిందకు స్క్రోల్", "కిందకి వెళ్ళు") ->
                return buildPlan(
                    intent = "Scroll down",
                    language = detectedLang,
                    reply = localized(detectedLang, "Scrolling down.", "కిందకి స్క్రోల్ చేస్తున్నాను."),
                    action = AgentAction(AgentActionType.SCROLL_DOWN, description = "Scroll current view down")
                )

            matchesAny(lower, "scroll up", "swipe up", "move up", "పైకి స్క్రోల్ చేయి", "పైకి స్క్రోల్", "పైకి వెళ్ళు") ->
                return buildPlan(
                    intent = "Scroll up",
                    language = detectedLang,
                    reply = localized(detectedLang, "Scrolling up.", "పైకి స్క్రోల్ చేస్తున్నాను."),
                    action = AgentAction(AgentActionType.SCROLL_UP, description = "Scroll current view up")
                )

            matchesAny(lower, "open recents", "recent apps", "recents", "రీసెంట్ యాప్స్", "రీసెంట్స్", "रीसेंट ऐप्स") ->
                return buildPlan(
                    intent = "Open recent apps",
                    language = detectedLang,
                    reply = localized(detectedLang, "Opening recent apps.", "రీసెంట్ యాప్స్ తెరుస్తున్నాను.", "रीसेंट ऐप्स खोल रहा हूँ।"),
                    action = AgentAction(AgentActionType.OPEN_RECENTS, description = "Open recent apps overview")
                )

            matchesAny(lower, "open notifications", "notifications", "నోటిఫికేషన్లు", "నోటిఫికేషన్", "नोटिफिकेशन खोलो", "नोटिफिकेशन") ->
                return buildPlan(
                    intent = "Open notifications",
                    language = detectedLang,
                    reply = localized(detectedLang, "Opening notifications.", "నోటిఫికేషన్లు తెరుస్తున్నాను.", "नोटिफिकेशन खोल रहा हूँ।"),
                    action = AgentAction(AgentActionType.OPEN_NOTIFICATIONS, description = "Expand notification shade")
                )

            matchesAny(lower, "quick settings", "open quick settings", "క్విక్ సెట్టింగ్స్", "क्विक सेटिंग्स") ->
                return buildPlan(
                    intent = "Open quick settings",
                    language = detectedLang,
                    reply = localized(detectedLang, "Opening quick settings.", "క్విక్ సెట్టింగ్స్ తెరుస్తున్నాను.", "क्विक सेटिंग्स खोल रहा हूँ।"),
                    action = AgentAction(AgentActionType.OPEN_QUICK_SETTINGS, description = "Open Quick Settings panel")
                )

            matchesAny(lower, "take screenshot", "screenshot", "స్క్రీన్ షాట్", "స్క్రీన్‌షాట్", "स्क्रीनशॉट", "स्क्रीनशॉट लो") ->
                return buildPlan(
                    intent = "Take screenshot",
                    language = detectedLang,
                    reply = localized(detectedLang, "Taking a screenshot.", "స్క్రీన్‌షాట్ తీస్తున్నాను.", "स्क्रीनशॉट ले रहा हूँ।"),
                    action = AgentAction(AgentActionType.TAKE_SCREENSHOT, description = "Capture screenshot")
                )
        }

        // 13. Strict "open <app>" / "<app> తెరువు" with ambiguity clarification instead of guessing
        val vagueOpenPhrases = setOf(
            "open", "launch", "start", "open app", "open an app", "open the app",
            "launch app", "start app", "open something", "తెరువు", "ఓపెన్", "ఓపెన్ చేయి", "యాప్ ఓపెన్ చేయి"
        )
        if (lower.trimEnd('.', ',', '!', '?') in vagueOpenPhrases) {
            return buildPlan(
                intent = "Clarify app name",
                language = detectedLang,
                reply = localized(detectedLang, "Which app do you want me to open?", "ఏ యాప్ ఓపెన్ చేయాలి?", ""),
                action = AgentAction(AgentActionType.SPEAK_ONLY, description = "Ask which app to open")
            )
        }
        extractOpenAppTarget(phoneticText)?.let { appName ->
            return buildPlan(
                intent = "Open $appName",
                language = detectedLang,
                reply = localized(detectedLang, "Opening $appName…", "$appName తెరుస్తున్నాను…", ""),
                action = AgentAction(AgentActionType.OPEN_APP, target = appName, description = "Opening $appName…")
            )
        }

        return null
    }

    /**
     * Strips leading wake words ("hasini", "hey hasini", "ok hasini", custom agent name,
     * Telugu "హాసిని"/"హే హాసిని") before command parsing so STT wake prefixes never break matches.
     */
    fun stripLeadingWakeWord(rawInput: String, context: android.content.Context? = null): String {
        var result = rawInput.trim()
        val agentName = if (context != null) {
            runCatching { com.example.data.AgentNameStore.getName(context) }
                .getOrDefault("Hasini")
        } else {
            "Hasini"
        }.trim()
        val wakeRegex = if (agentName.equals("Hasini", ignoreCase = true)) {
            DEFAULT_WAKE_REGEX
        } else {
            val escapedAgent = Regex.escape(agentName)
            Regex(
                "^(?:(?:hey|ok|okay|hi|hello|హే|ఓకే|హాయ్)\\s+)?(?:hasini|hasinee|hashini|haasini|హాసిని|హాసినీ|$escapedAgent)(?:\\s*[,.:!?]+|\\s+)+",
                RegexOption.IGNORE_CASE
            )
        }
        repeat(2) {
            val next = result.replace(wakeRegex, "").trim()
            if (next == result) return result
            result = next
        }
        return result
    }

    /**
     * Normalizes common Telugu Unicode, Tanglish, and STT mis-hear variants using pre-compiled
     * regexes and O(1) correction maps (<1ms).
     */
    fun normalizePhoneticCommand(rawInput: String): String {
        var normalized = rawInput.replace(WS_REGEX, " ").trim()
        normalized = normalized.replace(OPEN_PHONETIC_REGEX, "open")
        normalized = normalized.replace(OPEN_WORD_REGEX, "open")
        normalized = normalized.replace(ON_PHONETIC_REGEX, "on")
        normalized = normalized.replace(ON_WORD_REGEX, "on")
        normalized = normalized.replace(OFF_PHONETIC_REGEX, "off")
        normalized = normalized.replace(OFF_WORD_REGEX, "off")

        // Apply pre-compiled Telugu Unicode -> canonical English tokens
        if (normalized.any { it in '\u0C00'..'\u0C7F' }) {
            for ((te, en) in TELUGU_DIRECT_REPLACEMENTS) {
                if (normalized.contains(te)) {
                    normalized = normalized.replace(te, " $en ")
                }
            }
        }

        // Apply O(1) STT typo corrections token-by-token
        val tokens = normalized.split(WS_REGEX)
        var modified = false
        val sb = StringBuilder(normalized.length + 8)
        for (i in tokens.indices) {
            val tok = tokens[i]
            if (tok.isEmpty()) continue
            val lowerTok = tok.lowercase()
            val fixed = STT_CORRECTIONS[lowerTok]
            if (sb.isNotEmpty()) sb.append(' ')
            if (fixed != null) {
                sb.append(fixed)
                modified = true
            } else {
                sb.append(tok)
            }
        }
        return if (modified) sb.toString() else normalized.replace(WS_REGEX, " ").trim()
    }

    /**
     * Returns true when a QuickCommandPlan represents a direct, deterministic local
     * phone/settings/hardware action that must execute immediately (both online & offline)
     * before Gemini, Groq, Cache, or Offline Gemma.
     */
    fun isDirectLocalActionPlan(plan: ParsedCommandPlan?): Boolean {
        if (plan?.modelUsed == com.example.service.OppoReno16SettingsCatalog.MODEL_TAG) return true
        val actions = plan?.actions ?: return false
        return actions.isNotEmpty() && actions.all {
            it.type in setOf(
                AgentActionType.GET_TIME,
                AgentActionType.GET_DATE,
                AgentActionType.GET_DAY,
                AgentActionType.GET_BATTERY,
                AgentActionType.OPEN_SETTING,
                AgentActionType.OPEN_APP,
                AgentActionType.TOGGLE_FLASHLIGHT,
                AgentActionType.SET_VOLUME,
                AgentActionType.SET_BRIGHTNESS,
                AgentActionType.SET_ALARM,
                AgentActionType.SET_TIMER,
                AgentActionType.LOCK_SCREEN,
                AgentActionType.LOCAL_DEVICE_CONTROL,
                AgentActionType.GO_HOME,
                AgentActionType.GO_BACK,
                AgentActionType.OPEN_RECENTS,
                AgentActionType.OPEN_NOTIFICATIONS,
                AgentActionType.OPEN_QUICK_SETTINGS,
                AgentActionType.TAKE_SCREENSHOT
            )
        }
    }

    fun isDirectSystemInfoPlan(plan: ParsedCommandPlan?): Boolean {
        val actions = plan?.actions ?: return false
        return actions.isNotEmpty() && actions.all {
            it.type == AgentActionType.GET_TIME ||
                it.type == AgentActionType.GET_DATE ||
                it.type == AgentActionType.GET_DAY ||
                it.type == AgentActionType.GET_BATTERY
        }
    }

    /**
     * Detects general conversational / Q&A queries that should use clean plain-text Gemini generation
     * (no responseMimeType: "application/json", no ReAct UI loop).
     */
    fun isGeneralQuestion(rawInput: String): Boolean {
        val text = rawInput.trim()
        if (text.length < 3) return false
        val lower = text.lowercase()

        // Never intercept explicit device/app action requests.
        val deviceActionKeywords = listOf(
            "open ", "launch ", "start ", "click ", "tap ", "press ", "scroll ", "swipe ",
            "type ", "write ", "submit ", "uninstall", "delete app", "remove app",
            "call ", "dial ", "sms", "message ", "send ", "email", "mail ", "note ", "notes",
            "photo", "camera", "scan", "alarm", "timer", "calendar", "schedule", "event",
            "remind", "flashlight", "torch", "volume", "brightness", "mute", "lock ",
            "settings", "wifi", "wi-fi", "bluetooth", "hotspot", "back", "home", "recents",
            "notification", "screenshot", "youtube", "amazon", "flipkart", "swiggy", "zomato",
            "whatsapp", "instagram", "phonepe", "gpay", "paytm", "bookmyshow", "irctc",
            "filter", "color", "colour", "size", "shirt", "shoe", "buy ", "order ", "cart",
            "search ", "find ", "play ", "open chesi", "chesi ", "pettu", "pampu", "pampinchu",
            "teeru", "teruvu", "kholo", "open jai", "open jey", "open chay", "open chey", "open cheyi",
            "on jai", "off jai", "veyyi", "aapu", "sim", "5g", "network", "storage", "memory",
            "accessibility", "security", "privacy", "developer", "mirroring", "cast", "display",
            "sound", "airplane", "flight mode", "language", "keyboard", "date and time", "gallery",
            "files", "contacts", "calculator", "alarms", "clock",
            "ఓపెన్", "తెరువు", "కాల్", "మెసేజ్", "పంపించు", "అలారం", "టైమర్",
            "క్లిక్", "స్క్రోల్", "లాక్", "ఫ్లాష్", "సెట్టింగ్స్"
        )
        if (deviceActionKeywords.any { lower.contains(it) }) return false

        val phraseMarkers = listOf(
            "?", "what ", "who ", "why ", "when ", "where ", "how ", "which ", "whose ",
            "explain ", "tell me", "define ", "meaning ", "difference between", "is it ",
            "are you", "can you tell", "do you know", "translate ", "summarize",
            "namaskaram", "namaste", "ela unnav", "em chestunnav", "gurinchi cheppu",
            "ఏంటి", "ఎవరు", "ఎందుకు", "ఎప్పుడు", "ఎక్కడ", "ఎలా", "చెప్పు", "నమస్కారం"
        )
        if (phraseMarkers.any { lower.contains(it) }) return true

        val wordRegex = Regex("\\b(?:hi|hello|hey|joke|story|fact|entha|enti|evaru|enduku|eppudu|ekkada|ela|cheppu)\\b")
        return wordRegex.containsMatchIn(lower)
    }

    /**
     * Returns true ONLY for ultra-fast simple casual chat (greetings, small talk, jokes, thanks/bye)
     * that can be answered directly by Groq without live Google Search grounding.
     * All factual, current, real-time, location, movie, news, price, weather, or general knowledge
     * questions return false so they route directly to Gemini + Google Search.
     */
    fun isCasualChatOnly(rawInput: String): Boolean {
        val cleaned = rawInput.trim()
            .lowercase()
            .replace(Regex("[,.;:!?\"'`]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isBlank()) return true

        // Exact short casual phrases
        val exactCasual = setOf(
            "hi", "hii", "hiii", "hello", "hey", "yo", "sup", "hola",
            "good morning", "good afternoon", "good evening", "good night",
            "gm", "gn", "namaskaram", "namaste", "hai",
            "how are you", "how r u", "how are you doing", "whats up", "what's up", "what is up",
            "ela unnav", "ela unnaru", "ela unnavu", "em chestunnav", "em chestunnaru", "bagunnava", "bagunnara",
            "who are you", "what is your name", "whats your name", "nee peru enti", "nuvvu evaru",
            "thank you", "thanks", "thanks a lot", "dhanyavadalu", "thx", "ty",
            "bye", "goodbye", "see you", "ok bye", "good bye", "tata",
            "ok", "okay", "sure", "cool", "nice", "great", "awesome", "super", "superb", "fine", "good",
            "హాయ్", "హలో", "నమస్కారం", "ఎలా ఉన్నావు", "ఎలా ఉన్నారు", "ఏం చేస్తున్నావు",
            "బాగున్నావా", "నీ పేరు ఏంటి", "నువ్వు ఎవరు", "ధన్యవాదాలు", "థాంక్స్", "బై", "సరే"
        )
        if (cleaned in exactCasual) return true

        // Light casual chat / joke requests (only if no factual/search markers are present)
        if (cleaned.length <= 45) {
            val jokeOrSmallTalk = Regex(
                "^(?:tell me a joke|say a joke|joke cheppu|okati joke cheppu|oka joke cheppu|make me laugh|how is your day|i am bored|bored|నాకు ఒక జోక్ చెప్పు|జోక్ చెప్పు|hi |hello |hey ).{0,18}$"
            )
            if (jokeOrSmallTalk.matches(cleaned) && !isRealTimeSearchQuery(cleaned)) {
                val factualCue = Regex("\\b(?:who|what|when|where|why|how much|price|weather|news|movie|score|near|today|ippudu|eroju|rating|time|date)\\b")
                if (!factualCue.containsMatchIn(cleaned)) return true
            }
        }
        return false
    }

    /**
     * Detects real-time / current factual queries (movies, showtimes, news, weather, prices,
     * sports scores, "today", "ippudu", "now", "where", "ekkada", nearby places, etc.)
     * that should be routed directly to Gemini with Google Search Grounding enabled.
     */
    fun isRealTimeSearchQuery(rawInput: String): Boolean {
        val text = rawInput.trim()
        if (text.length < 3) return false
        val lower = text.lowercase()

        // Never hijack explicit local phone/app control commands.
        val localControlPrefixes = listOf(
            "open ", "launch ", "start ", "call ", "dial ", "sms ", "send ", "reply ",
            "uninstall ", "lock ", "turn on ", "turn off ", "toggle ", "set alarm", "set timer",
            "scroll ", "swipe ", "click ", "tap ", "press ", "type ", "write ", "submit ",
            "take screenshot", "go back", "go home", "note ", "add note", "save note",
            "add expense", "log expense", "remember ", "read whatsapp", "read messages",
            "read notes", "read clipboard", "summarize this screen", "summarize screen",
            "summarize clipboard", "open chesi", "ఓపెన్ ", "తెరువు ", "కాల్ ", "ఖర్చు "
        )
        if (localControlPrefixes.any { lower.startsWith(it) }) return false

        // Skip explicit app-search commands that already belong to local launchers / YouTube.
        val explicitAppSearchPhrases = listOf(
            "youtube lo", "on youtube", "in youtube", "search youtube",
            "google lo ", "search google for", "alarm pettu", "timer pettu",
            "flashlight", "torch", "volume", "brightness", "wi-fi", "wifi", "bluetooth",
            "hotspot", "dnd", "do not disturb", "silent mode", "vibrate mode", "night mode",
            "driving mode", "battery percentage", "battery level", "battery entha", "battery enta",
            "what time is it", "current time", "time entha", "time enti", "eroju date", "today's date",
            "today expense", "today's expense", "todays expense", "eroju karchu", "ee roju karchu"
        )
        if (explicitAppSearchPhrases.any { lower.contains(it) }) return false

        // 1. Live topic keywords (movies, showtimes, news, weather, prices, sports).
        val realTimeTopics = listOf(
            "movie", "movies", "showtime", "showtimes", "show time", "show timing", "show timings",
            "theatre", "theater", "theaters", "theatres", "cinema", "cinemas", "ticket", "tickets",
            "bookmyshow", "release date", "ott release", "in theatres", "in theaters",
            "news", "headline", "headlines", "latest", "breaking", "trending", "live score",
            "current ", "updates", "update on",
            "weather", "temperature", "forecast", "rain", "humidity", "climate",
            "price", "prices", "rate", "rates", "gold rate", "gold price", "silver rate",
            "petrol", "diesel", "sensex", "nifty", "stock", "share price", "bitcoin", "crypto",
            "exchange rate", "dollar to", "usd to", "inr",
            "score", "scores", "match", "cricket", "ipl", "world cup", "football", "fifa",
            "who won", "who is winning", "points table", "schedule", "timing", "timings",
            "open now", "near me", "nearby", "closest", "nearest", "restroom", "hospital",
            "restaurant", "petrol bunk", "bus timing", "train timing", "flight status",
            "election", "result", "results",
            // Telugu (Unicode)
            "సినిమా", "సినిమాలు", "థియేటర్", "షో టైం", "షో టైమింగ్", "టికెట్", "టికెట్లు",
            "వార్తలు", "తాజా", "న్యూస్", "వాతావరణం", "వర్షం", "ఉష్ణోగ్రత", "వెదర్",
            "ధర", "రేటు", "బంగారం", "వెండి", "పెట్రోల్", "డీజిల్",
            "స్కోర్", "మ్యాచ్", "క్రికెట్", "ఐపిఎల్", "ఎవరు గెలిచారు",
            "సమయాలు", "దగ్గరలో", "ఎక్కడ", "ఇప్పుడు", "ఈరోజు", "ఈ రోజు", "రేపు"
        )
        if (realTimeTopics.any { lower.contains(it) }) return true

        // 2. Time-sensitive / location cues combined as whole words (English & transliterated Telugu).
        val timeOrWhereRegex = Regex(
            "\\b(?:today|tonight|tomorrow|yesterday|now|right now|currently|latest|live|recent|ippudu|eroju|ee roju|repu|ninna|ekkada|dhaggara|daggara|where)\\b"
        )
        if (timeOrWhereRegex.containsMatchIn(lower)) {
            return true
        }

        // 3. Explicit factual Telugu/English question starters asking about world entities/events.
        val currentFactRegex = Regex(
            "\\b(?:who is the current|what is the current|how much is|when does|when is|is .+ open|where is|where can i|what happened|em jarugutundi|enti news)\\b"
        )
        return currentFactRegex.containsMatchIn(lower)
    }

    /**
     * Detects location-aware nearby places requests (theaters, malls, food courts, hotels, restaurants, etc.).
     * Supports English and transliterated/Unicode Telugu.
     */
    fun isNearbyPlacesQuery(rawInput: String): Boolean {
        val text = rawInput.trim()
        if (text.length < 3) return false
        val lower = text.lowercase()

        // Avoid hijacking explicit phone/app control commands.
        val blockedPrefixes = listOf(
            "call ", "dial ", "sms ", "send ", "reply ", "lock ", "turn on ", "turn off ",
            "toggle ", "set alarm", "set timer", "note ", "add note", "add expense", "remember "
        )
        if (blockedPrefixes.any { lower.startsWith(it) }) return false

        val placeKeywords = listOf(
            "theater", "theaters", "theatre", "theatres", "cinema", "cinemas", "movie hall",
            "mall", "malls", "shopping mall", "shopping center", "shopping centre",
            "food court", "food courts", "foodcourt", "food street",
            "hotel", "hotels", "restaurant", "restaurants", "cafe", "cafes", "bakery", "biryani",
            "tiffins", "tiffin", "dhabha", "dhaba", "lodge", "resort", "resorts",
            "atm", "hospital", "pharmacy", "medical shop", "petrol bunk", "petrol pump", "gas station",
            "park", "gym", "supermarket", "grocery", "places",
            // Telugu Unicode
            "థియేటర్", "థియేటర్లు", "సినిమా హాల్", "మాల్", "మాల్స్", "ఫుడ్ కోర్ట్", "హోటల్", "హోటళ్లు",
            "హోటల్స్", "రెస్టారెంట్", "రెస్టారెంట్లు", "టిఫిన్", "బిర్యానీ", "ఆసుపత్రి", "మెడికల్", "పెట్రోల్"
        )
        val hasPlace = placeKeywords.any { lower.contains(it) }
        if (!hasPlace) return false

        val proximityKeywords = listOf(
            "near me", "nearby", "near by", "closest", "nearest", "around me", "around here", "in this area",
            "here", "daggara", "dhaggara", "daggarlo", "daggaralo", "ikada", "ikkada", "pakka", "pakkana",
            "ekkada", "em unnayi", "emi unnayi", "unna", "unnayi", "unnaya", "chupinchu", "cheppu", "suggest",
            "distance entha", "dooram entha", "distance", "dooram", "km",
            "currently playing", "playing movies", "running movies", "nadustunna cinema", "showtime", "show timing",
            "best ", "good ", "top ", "list ", "find ", "search ", "show ",
            // Telugu Unicode
            "దగ్గర", "దగ్గరలో", "ఇక్కడ", "పక్కన", "ఎక్కడ", "ఉన్నాయి", "ఉన్నాయా", "చూపించు", "చెప్పు",
            "దూరం ఎంత", "దూరం"
        )
        if (proximityKeywords.any { lower.contains(it) }) return true

        // Short queries like "nearby theaters" / "food courts" / "malls" / "hotels"
        val words = lower.split(Regex("\\s+")).filter { it.isNotBlank() }
        return words.size <= 3 && !lower.contains("how to") && !lower.contains("what is")
    }

    /**
     * Maps a nearby-places voice command into a clean Google Maps search query.
     */
    fun extractNearbyPlaceCategory(rawInput: String): String {
        val lower = rawInput.lowercase()
        return when {
            lower.contains("food court") || lower.contains("foodcourt") || lower.contains("ఫుడ్ కోర్ట్") -> "food courts"
            lower.contains("mall") || lower.contains("shopping") || lower.contains("మాల్") -> "shopping malls"
            lower.contains("theater") || lower.contains("theatre") || lower.contains("cinema") || lower.contains("థియేటర్") -> "movie theaters"
            lower.contains("restaurant") || lower.contains("biryani") || lower.contains("tiffin") || lower.contains("రెస్టారెంట్") || lower.contains("బిర్యానీ") -> "restaurants"
            lower.contains("cafe") || lower.contains("coffee") -> "cafes"
            lower.contains("hotel") || lower.contains("lodge") || lower.contains("resort") || lower.contains("హోటల్") -> "hotels"
            lower.contains("hospital") || lower.contains("clinic") || lower.contains("ఆసుపత్రి") -> "hospitals"
            lower.contains("pharmacy") || lower.contains("medical") || lower.contains("మెడికల్") -> "pharmacy"
            lower.contains("petrol") || lower.contains("gas station") || lower.contains("పెట్రోల్") -> "petrol bunk"
            lower.contains("atm") -> "ATM"
            lower.contains("supermarket") || lower.contains("grocery") -> "supermarket"
            else -> rawInput.trim().take(60).ifBlank { "places" }
        }
    }

    /**
     * Detects voice fallback commands asking to open the last nearby-places result in Google Maps.
     */
    fun isOpenLastMapsQuery(rawInput: String): Boolean {
        val norm = rawInput.trim().lowercase().replace(Regex("[,.;:!?]+"), "")
        val phrases = listOf(
            "open in maps", "open maps", "open google maps", "show in maps", "show on maps",
            "take me there", "directions", "get directions", "route", "navigate there",
            "maps lo open chey", "maps lo chupinchu", "google maps open chey", "daggara maps",
            "మ్యాప్స్‌లో చూపించు", "మ్యాప్స్ ఓపెన్ చేయి", "దారి చూపించు"
        )
        return phrases.any { norm == it || norm.contains(it) }
    }

    /**
     * Detects explicit requests to enable Payment Mode (disables AccessibilityService via disableSelf()
     * so UPI apps like PhonePe/GPay/super.money work without accessibility warnings).
     */
    fun isPaymentModeCommand(rawInput: String): Boolean {
        val norm = rawInput.trim().lowercase().replace(Regex("[,.;:!?\"'`]+"), " ").replace(Regex("\\s+"), " ").trim()
        val phrases = listOf(
            "payment mode", "upi mode", "enable payment mode", "turn on payment mode",
            "payment mode on", "safe payment mode", "disable accessibility", "pause accessibility",
            "turn off accessibility", "super money mode",
            "పేమెంట్ మోడ్", "పేమెంట్ మోడ్ ఆన్", "యూపీఐ మోడ్", "యాక్సెసిబిలిటీ ఆఫ్"
        )
        return phrases.any { norm == it || norm.contains(it) }
    }

    private fun parseLocalSystemInfo(lower: String, lang: VoiceLanguage): ParsedCommandPlan? {
        val noPunct = lower
            .replace(Regex("[?,!.'\"।]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        // Remove ASCII filler words with word boundaries and Unicode Telugu filler words directly.
        val cleaned = noPunct
            .replace(
                Regex("\\b(?:cheppu|cheppandi|please|plz|tell me|tell|what is|what's|whats|what|the|now|right now|today|today's|todays|current|my|phone|is|it|in|bro|hasini|hey|hi|hello|entha|enti|enta)\\b"),
                " "
            )
            .replace(Regex("(?:చెప్పు|చెప్పండి|దయచేసి|ఇప్పుడు|ఈరోజు|ఇవ్వాళ|నా|ఫోన్|హాసిని|హే|ఏంటి|ఎంత)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        val wantsSettings = noPunct.contains("setting") || noPunct.contains("saver") || noPunct.contains("సెట్టింగ్") ||
            noPunct.contains("open battery") || noPunct.contains("battery open")

        // 1. Battery percentage
        if (!wantsSettings) {
            val isBatteryQuery = listOf(
                "battery percentage", "battery percent", "battery entha", "battery enta", "battery level", "battery status",
                "how much battery", "remaining battery", "battery charge", "charge entha", "charging entha",
                "బ్యాటరీ ఎంత", "బ్యాటరీ పర్సంటేజ్", "బ్యాటరీ శాతం", "ఛార్జింగ్ ఎంత", "చార్జింగ్ ఎంత",
                "बैटरी प्रतिशत", "बैटरी कितनी", "बैटरी स्टेटस"
            ).any { noPunct.contains(it) } || cleaned == "battery" || cleaned == "బ్యాటరీ" || cleaned == "बैटरी"
            if (isBatteryQuery) {
                return buildPlan(
                    intent = "Check battery percentage",
                    language = lang,
                    reply = localized(lang, "Checking battery level.", "బ్యాటరీ శాతం చూస్తున్నాను.", "बैटरी प्रतिशत देख रहा हूँ।"),
                    action = AgentAction(AgentActionType.GET_BATTERY, target = lang.code, delayMs = 0, description = "Read device battery percentage")
                )
            }
        }

        // 2. Date (check before "day" so "eroju date enti" matches Date)
        val isDateQuery = listOf(
            "eroju date", "ivvala date", "today date", "todays date", "today's date", "date enti", "date entha",
            "what date", "current date", "taredi", "theedi", "teedi", "tarikh", "tareekh",
            "ఈరోజు తేదీ", "తేదీ ఎంత", "తేదీ ఏమిటి", "తేది ఎంత", "తేది ఏమిటి", "తేదీ",
            "आज की तारीख", "तारीख क्या", "तारीख"
        ).any { noPunct.contains(it) } || cleaned == "date" || cleaned == "తారీఖు"
        if (isDateQuery) {
            return buildPlan(
                intent = "Get today's date",
                language = lang,
                reply = localized(lang, "Checking today's date.", "ఈరోజు తేదీ చూస్తున్నాను.", "आज की तारीख देख रहा हूँ।"),
                action = AgentAction(AgentActionType.GET_DATE, target = lang.code, delayMs = 0, description = "Read current date")
            )
        }

        // 3. Time (always handled locally via SimpleDateFormat without calling Gemini API)
        val compact = noPunct.replace(" ", "")
        val isTimeQuery = listOf(
            "time entha", "time enti", "time enta", "tym entha", "tim entha", "time please",
            "samayam", "samayam entha", "samayam enta", "samayam enti",
            "what time", "current time", "ippudu time", "time ayindi", "ganta ayindi", "time now",
            "టైమ్ ఎంత", "టైం ఎంత", "టైము ఎంత", "సమయం ఎంత", "సమయం ఏమిటి", "సమయం", "ఇప్పుడు టైమ్", "ఇప్పుడు టైం",
            "समय क्या", "टाइम क्या", "कितने बजे"
        ).any { noPunct.contains(it) } ||
            listOf("టైమెంత", "టైమ్ఎంత", "టైంఎంత", "సమయమెంత", "timeentha", "timeenta", "samayamentha").any { compact.contains(it) } ||
            cleaned == "time" || cleaned == "టైమ్" || cleaned == "టైం" || cleaned == "టైము" || cleaned == "సమయం" || cleaned == "समय"
        if (isTimeQuery) {
            return buildPlan(
                intent = "Get current time",
                language = lang,
                reply = localized(lang, "Checking the time.", "ఇప్పుడు సమయం చూస్తున్నాను.", "अभी का समय देख रहा हूँ।"),
                action = AgentAction(AgentActionType.GET_TIME, target = lang.code, delayMs = 0, description = "Read current time")
            )
        }

        // 4. Day of week
        val isDayQuery = listOf(
            "what day", "which day", "day enti", "eroju em day", "eroju em varam", "ivvala em varam",
            "varam enti", "today day", "eroju varam", "aaj kaun sa din", "kaun sa din",
            "ఈరోజు ఏ వారం", "ఏ వారం", "వారం ఏమిటి", "వారం", "వరం",
            "आज कौन सा दिन", "कौन सा दिन"
        ).any { noPunct.contains(it) } || cleaned == "day" || cleaned == "din"
        if (isDayQuery) {
            return buildPlan(
                intent = "Get day of the week",
                language = lang,
                reply = localized(lang, "Checking today's day.", "ఈరోజు ఏ వారమో చూస్తున్నాను.", "आज कौन सा दिन है देख रहा हूँ।"),
                action = AgentAction(AgentActionType.GET_DAY, target = lang.code, delayMs = 0, description = "Read current day of week")
            )
        }

        return null
    }

    private fun parseFlashlight(lower: String, lang: VoiceLanguage): ParsedCommandPlan? {
        val mentionsTorch = listOf("flashlight", "torch", "flash light", "ఫ్లాష్ లైట్", "ఫ్లాష్‌లైట్", "టార్చ్", "फ्लैशलाइट", "टॉर्च").any { lower.contains(it) }
        if (!mentionsTorch) return null

        val isOff = listOf("off", "stop", "disable", "ఆఫ్", "बंद").any { lower.contains(it) }
        val isOn = listOf("on", "start", "enable", "ఆన్", "चालू").any { lower.contains(it) }
        val target = when {
            isOff -> "off"
            isOn -> "on"
            else -> "toggle"
        }
        val reply = when (target) {
            "on" -> localized(lang, "Turning flashlight on.", "ఫ్లాష్ లైట్ ఆన్ చేస్తున్నాను.", "फ्लैशलाइट चालू कर रहा हूँ।")
            "off" -> localized(lang, "Turning flashlight off.", "ఫ్లాష్ లైట్ ఆఫ్ చేస్తున్నాను.", "फ्लैशलाइट बंद कर रहा हूँ।")
            else -> localized(lang, "Toggling flashlight.", "ఫ్లాష్ లైట్ మారుస్తున్నాను.", "फ्लैशलाइट बदल रहा हूँ।")
        }
        return buildPlan("Flashlight $target", lang, reply, AgentAction(AgentActionType.TOGGLE_FLASHLIGHT, target = target, description = "Flashlight $target"))
    }

    private fun parseVolume(lower: String, lang: VoiceLanguage): ParsedCommandPlan? {
        // Let "sound settings" / "volume settings" open Android Sound Settings instead of changing volume.
        if (lower.contains("setting") || lower.contains("సెట్టింగ్")) return null
        val mentionsVol = listOf("volume", "sound", "వాల్యూమ్", "శబ్దం").any { lower.contains(it) }
        if (!mentionsVol && !lower.contains("mute") && !lower.contains("unmute")) return null

        val stream = when {
            lower.contains("alarm") || lower.contains("అలారం") -> "alarm"
            lower.contains("notif") || lower.contains("నోటిఫికేషన్") -> "notification"
            lower.contains("ring") || lower.contains("రింగ్") -> "ring"
            else -> "media"
        }
        val pct = Regex("(\\d{1,3})").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val level = when {
            lower.contains("mute") || lower.contains("silent") || lower.contains("మ్యూట్") -> "mute"
            lower.contains("max") || lower.contains("full") || lower.contains("ఫుల్") -> "max"
            pct != null && pct in 0..100 -> "$pct%"
            lower.contains("down") || lower.contains("low") || lower.contains("decrease") || lower.contains("తగ్గించు") -> "down"
            else -> "up"
        }
        val target = "$stream $level"
        val reply = localized(lang, "Adjusting $stream volume ($level).", "$stream వాల్యూమ్ $level చేస్తున్నాను.")
        return buildPlan("Set $stream volume $level", lang, reply, AgentAction(AgentActionType.SET_VOLUME, target = target, description = "Set $stream volume $level"))
    }

    private fun parseBrightness(lower: String, lang: VoiceLanguage): ParsedCommandPlan? {
        // Let "display/brightness settings" open Android Display Settings instead of tweaking brightness.
        if (lower.contains("setting") || lower.contains("సెట్టింగ్")) return null
        val mentionsBright = listOf("brightness", "బ్రైట్‌నెస్", "బ్రైట్నెస్", "వెలుతురు", "ब्राइटनेस").any { lower.contains(it) }
        if (!mentionsBright) return null

        val pct = Regex("(\\d{1,3})").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val target = when {
            pct != null && pct in 0..100 -> "$pct%"
            lower.contains("max") || lower.contains("full") -> "max"
            lower.contains("min") || lower.contains("dim") -> "min"
            lower.contains("down") || lower.contains("low") || lower.contains("decrease") || lower.contains("తగ్గించు") || lower.contains("कम") -> "down"
            else -> "up"
        }
        val reply = localized(lang, "Adjusting brightness ($target).", "బ్రైట్‌నెస్ $target చేస్తున్నాను.", "ब्राइटनेस $target कर रहा हूँ।")
        return buildPlan("Set brightness $target", lang, reply, AgentAction(AgentActionType.SET_BRIGHTNESS, target = target, description = "Set brightness $target"))
    }

    private fun parseAlarm(raw: String, lower: String, lang: VoiceLanguage): ParsedCommandPlan? {
        val isAlarm = listOf("alarm", "అలారం", "अलार्म").any { lower.contains(it) }
        if (!isAlarm) return null
        val hasTimeDigits = Regex("\\d").containsMatchIn(lower)
        val hasSetCue = listOf("set", "pettu", "keep", "put", "add", "create", "పెట్టు").any { lower.contains(it) }
        // If user says "open alarms" / "alarms open chey" with no time, launch Clock/Alarms app instead.
        if (!hasTimeDigits && !hasSetCue && (lower.contains("open") || lower.contains("show"))) return null
        val time = Regex("(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)", RegexOption.IGNORE_CASE).find(raw)?.value?.trim() ?: "7:00 AM"
        val reply = localized(lang, "Setting alarm for $time.", "$time కు అలారం పెడుతున్నాను.", "$time का अलार्म लगा रहा हूँ।")
        return buildPlan("Set alarm $time", lang, reply, AgentAction(AgentActionType.SET_ALARM, target = time, description = "Set alarm for $time"))
    }

    private fun parseTimer(raw: String, lower: String, lang: VoiceLanguage): ParsedCommandPlan? {
        val isTimer = listOf("timer", "టైమర్", "टाइमर").any { lower.contains(it) }
        if (!isTimer) return null
        val spec = Regex("(\\d+\\s*(?:seconds?|secs?|minutes?|mins?|hours?|hrs?|సెకన్లు|నిమిషాలు|గంటలు|सेकंड|मिनट|घंटे)?)", RegexOption.IGNORE_CASE)
            .find(raw)?.value?.trim() ?: "5 minutes"
        val reply = localized(lang, "Setting timer for $spec.", "$spec టైమర్ పెడుతున్నాను.", "$spec का टाइमर लगा रहा हूँ।")
        return buildPlan("Set timer $spec", lang, reply, AgentAction(AgentActionType.SET_TIMER, target = spec, description = "Set timer for $spec"))
    }

    private fun parseSettingPage(lower: String, lang: VoiceLanguage): ParsedCommandPlan? {
        // Note: More specific entries MUST appear before the generic "settings" catch-all at the bottom.
        val settingMap = listOf(
            "wi-fi" to listOf("wifi", "wi-fi", "wi fi", "internet setting", "వైఫై", "వై-ఫై"),
            "bluetooth" to listOf("bluetooth", "బ్లూటూత్"),
            "hotspot" to listOf("hotspot", "hot spot", "tethering", "tether", "హాట్‌స్పాట్", "హాట్ స్పాట్"),
            "airplane mode" to listOf("airplane mode", "aeroplane mode", "airplane", "aeroplane", "flight mode", "ఫ్లైట్ మోడ్", "ఎయిర్‌ప్లేన్"),
            "mobile data" to listOf(
                "mobile data", "cellular", "sim settings", "sim card", "sim network", "5g network",
                "5g setting", "4g setting", "network operator", "network settings", "mobile network",
                "data settings", "data usage", "మొబైల్ డేటా", "మోబైల్ డేటా", "సిమ్ సెట్టింగ్స్", "నెట్‌వర్క్ సెట్టింగ్స్"
            ),
            "auto rotate on" to listOf("auto rotate on", "turn on auto rotate", "ఆటో రొటేట్ ఆన్"),
            "auto rotate off" to listOf("auto rotate off", "turn off auto rotate", "ఆటో రొటేట్ ఆఫ్"),
            "auto rotate" to listOf("auto rotate", "auto-rotate", "autorotate", "screen rotation", "ఆటో రొటేట్"),
            "dark mode on" to listOf("dark mode on", "turn on dark mode", "enable dark mode", "డార్క్ మోడ్ ఆన్"),
            "dark mode off" to listOf("dark mode off", "turn off dark mode", "light mode", "డార్క్ మోడ్ ఆఫ్"),
            "dark mode" to listOf("dark mode", "night mode", "డార్క్ మోడ్"),
            "display" to listOf("display setting", "display", "brightness setting", "screen setting", "డిస్‌ప్లే సెట్టింగ్స్", "డిస్‌ప్లే"),
            "sound" to listOf("sound setting", "volume setting", "vibration setting", "sound and vibration", "sound & vibration", "సౌండ్ సెట్టింగ్స్", "సౌండ్"),
            "battery saver" to listOf("battery saver", "power saver", "power saving", "బ్యాటరీ సేవర్", "పవర్ సేవింగ్"),
            "battery" to listOf("battery setting", "battery usage", "battery optimization", "బ్యాటరీ సెట్టింగ్స్"),
            "storage" to listOf("storage setting", "storage", "internal storage", "memory setting", "phone memory", "స్టోరేజ్ సెట్టింగ్స్", "స్టోరేజ్", "మెమరీ"),
            "apps" to listOf("app management", "apps management", "manage apps", "apps setting", "app setting", "installed apps", "యాప్ సెట్టింగ్స్", "యాప్ మేనేజ్‌మెంట్"),
            "accessibility" to listOf("accessibility setting", "accessibility", "యాక్సెసిబిలిటీ సెట్టింగ్స్", "యాక్సెసిబిలిటీ"),
            "privacy" to listOf("privacy setting", "privacy", "ప్రైవసీ సెట్టింగ్స్", "ప్రైవసీ"),
            "security" to listOf("security setting", "security", "lock setting", "screen lock setting", "password setting", "fingerprint setting", "సెక్యూరిటీ సెట్టింగ్స్", "సెక్యూరిటీ"),
            "location" to listOf("location setting", "gps setting", "location", "gps", "లొకేషన్ సెట్టింగ్స్", "లొకేషన్"),
            "keyboard" to listOf("keyboard setting", "input method", "keyboard", "కీబోర్డ్ సెట్టింగ్స్", "కీబోర్డ్"),
            "language" to listOf("language setting", "languages", "language", "locale setting", "భాష సెట్టింగ్స్", "భాష"),
            "date and time" to listOf("date and time", "date & time", "date setting", "time setting", "తేదీ మరియు సమయం"),
            "developer options" to listOf("developer options", "developer option", "developer setting", "developer mode", "డెవలపర్ ఆప్షన్స్"),
            "cast" to listOf("screen mirroring", "screen cast", "cast setting", "cast screen", "screencast", "miracast", "wireless display", "స్క్రీన్ మిర్రరింగ్", "కాస్ట్ సెట్టింగ్స్"),
            "dnd" to listOf("do not disturb", "dnd setting", "dnd"),
            "notification access" to listOf("notification access", "notification listener", "నోటిఫికేషన్ యాక్సెస్"),
            "settings" to listOf(
                "mobile settings", "mobile setting", "phone settings", "phone setting",
                "device settings", "device setting", "system settings", "system setting",
                "android settings", "all settings", "main settings", "settings", "setting",
                "మొబైల్ సెట్టింగ్స్", "ఫోన్ సెట్టింగ్స్", "సెట్టింగ్స్", "సెట్టింగ్"
            )
        )

        val hasActionCue = listOf(
            "open", "setting", "turn", "enable", "disable", "toggle", "show", "go to",
            "on", "off", "launch", "start", "సెట్టింగ్", "ఆన్", "ఆఫ్", "చూపించు"
        ).any { lower.contains(it) }

        for ((canonical, keywords) in settingMap) {
            if (keywords.any { lower.contains(it) } && (hasActionCue || keywords.any { lower == it })) {
                val reply = localized(lang, "Opening $canonical.", "$canonical తెరుస్తున్నాను.")
                return buildPlan(
                    "Setting: $canonical",
                    lang,
                    reply,
                    AgentAction(AgentActionType.OPEN_SETTING, target = canonical, description = "Setting: $canonical")
                )
            }
        }
        return null
    }

    private fun isEndCallCommand(lower: String): Boolean {
        val phrases = listOf(
            "cut the call", "cut call", "reject call", "reject the call", "call reject chey",
            "end call", "end the call", "hang up", "disconnect call", "decline call",
            "కాల్ కట్ చేయి", "కాల్ కట్ చెయ్", "కాల్ కట్", "కాల్ రిజెక్ట్ చేయి", "కాల్ రిజెక్ట్"
        )
        return phrases.any { lower.contains(it) }
    }

    private fun extractReadNumberTarget(raw: String): String? {
        val en = Regex("^(?:read|tell me|what is|what's|get)\\s+(.+?)(?:'s)?\\s+(?:phone\\s+)?number$", RegexOption.IGNORE_CASE)
        en.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }

        val tanglish = Regex("^(.+?)\\s+(?:phone\\s+)?number\\s+(?:cheppu|cheppandi|chudu)$", RegexOption.IGNORE_CASE)
        tanglish.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }

        val te = Regex("^(.+?)\\s+(?:ఫోన్\\s+)?నంబర్\\s+(?:చెప్పు|చెప్పండి|చదువు)$")
        te.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        return null
    }

    private fun extractUninstallTarget(raw: String): String? {
        val en = Regex("^(?:uninstall|delete app|remove app|remove)\\s+(.+)$", RegexOption.IGNORE_CASE)
        en.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        if (raw.contains("అన్‌ఇన్‌స్టాల్")) return raw.substringBefore("అన్‌ఇన్‌స్టాల్").trim().takeIf { it.isNotBlank() }
        if (raw.contains("అన్ ఇన్స్టాల్")) return raw.substringBefore("అన్ ఇన్స్టాల్").trim().takeIf { it.isNotBlank() }
        if (raw.contains("अनइंस्टॉल")) return raw.substringBefore("अनइंस्टॉल").trim().takeIf { it.isNotBlank() }
        return null
    }

    private fun extractOpenAppTarget(raw: String): String? {
        val cleanedRaw = raw.trim().trimEnd('.', ',', '!', '?').trim()
        val lower = cleanedRaw.lowercase()
        val nonAppTargets = setOf(
            "app", "an app", "the app", "something", "door", "window", "file", "pdf",
            "report", "complaint", "draft", "letter", "timeline", "email draft", "csv",
            "link", "website", "page", "menu", "tab", "it", "this", "that"
        )

        fun sanitizeCandidate(candidate: String?): String? {
            val cleaned = candidate
                ?.trim()
                ?.trimEnd('.', ',', '!', '?')
                ?.removeSuffix(" app")
                ?.removeSuffix(" యాప్")
                ?.trim()
                ?: return null
            if (cleaned.length < 2) return null
            val lc = cleaned.lowercase()
            if (lc in nonAppTargets) return null
            // Reject full conversational sentences mistaken for app names
            if (cleaned.split(Regex("\\s+")).size > 4) return null
            return cleaned
        }

        val enRegex = Regex("^(?:open|launch|start)\\s+(?:the\\s+)?(.+)$", RegexOption.IGNORE_CASE)
        enRegex.find(cleanedRaw)?.groupValues?.getOrNull(1)?.let { return sanitizeCandidate(it) }

        val teSuffixes = listOf(
            "ఓపెన్ చేయి", "ఓపెన్ చెయ్", "తెరువు", "ఓపెన్", "తెరవండి",
            "open cheyyi", "open cheyi", "open chey", "open chay", "open jai", "open jey",
            "teruvu", "kholo", "open"
        )
        for (suffix in teSuffixes) {
            if (cleanedRaw.endsWith(suffix, ignoreCase = true)) {
                val base = cleanedRaw.dropLast(suffix.length)
                return sanitizeCandidate(base)
            }
        }

        val quickSingleAliases = setOf(
            "whatsapp", "wa", "youtube", "yt", "instagram", "insta", "facebook", "fb",
            "telegram", "tg", "pay", "phonepe", "gpay", "google pay", "paytm", "chrome",
            "maps", "gmail", "camera", "phone", "dialer", "settings", "spotify", "swiggy", "zomato",
            "rapido", "uber", "ola", "flipkart", "amazon", "hdfc", "sbi", "yono", "icici",
            "axis", "kotak", "cred", "calculator", "calc", "clock", "alarms", "alarm",
            "files", "file manager", "gallery", "photos", "contacts", "messages", "sms",
            "వాట్సాప్", "యూట్యూబ్", "ఇన్‌స్టా", "సెట్టింగ్స్", "ఫోన్", "స్విగ్గీ", "జొమాటో",
            "రాపిడో", "ఫోన్‌పే", "పేటీఎం", "జీపే", "మ్యాప్స్", "క్రోమ్", "కెమెరా",
            "గ్యాలరీ", "ఫోటోలు", "ఫైల్స్", "కాంటాక్ట్స్", "మెసేజెస్", "క్లాక్", "కాలిక్యులేటర్"
        )
        if (lower in quickSingleAliases) return cleanedRaw
        return null
    }

    private fun isCompoundCommand(lower: String): Boolean =
        lower.contains(" and ") || lower.contains(" then ") ||
            lower.contains(" మరియు ") || lower.contains(" తెరిచి ") ||
            lower.contains(" ఓపెన్ చేసి ") || lower.contains(" open chesi ") ||
            lower.contains(" chesi ") || lower.contains(" pettu") ||
            lower.contains(" cheppu") || lower.contains(" malli chudu") ||
            lower.contains(" send chey") || lower.contains(" daaniki") ||
            lower.contains(" దానికి ") || lower.contains(" మళ్ళీ చూడు") ||
            lower.contains(" పంపించు") || lower.contains(" మెసేజ్ ") ||
            lower.contains(" sms ") || lower.contains(" message ") ||
            lower.contains(" और ") || lower.contains(" फिर ") || lower.contains(" खोलकर ")

    private fun extractClickTarget(raw: String): String? {
        val lower = raw.lowercase()
        val enRegex = Regex("^(?:click|tap|press)(?:\\s+on)?\\s+(.+)$", RegexOption.IGNORE_CASE)
        enRegex.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        if (lower.contains("మీద క్లిక్")) return raw.substringBefore("మీద క్లిక్").trim().takeIf { it.isNotBlank() }
        if (lower.startsWith("క్లిక్ ")) return raw.removePrefix("క్లిక్ ").trim().takeIf { it.isNotBlank() }
        if (lower.contains("पर क्लिक")) return raw.substringBefore("पर क्लिक").trim().takeIf { it.isNotBlank() }
        if (lower.startsWith("क्लिक ")) return raw.removePrefix("क्लिक ").trim().takeIf { it.isNotBlank() }
        return null
    }

    private fun extractPhoneNumber(raw: String): String? {
        val hasCallKeyword = listOf("call ", "dial ", "కాల్ ", "कॉल ", "डायल ").any {
            raw.contains(it, ignoreCase = true)
        }
        if (!hasCallKeyword) return null
        return raw.filter { it.isDigit() || it == '+' }.takeIf { it.length >= 3 }
    }

    private fun extractContactCallTarget(raw: String): String? {
        val en = Regex("^call\\s+([a-zA-Z ]{2,30})$", RegexOption.IGNORE_CASE)
        en.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        if (raw.endsWith("కి కాల్ చేయి") || raw.endsWith("కు కాల్ చేయి")) {
            return raw.replace("కి కాల్ చేయి", "").replace("కు కాల్ చేయి", "").trim().takeIf { it.isNotBlank() }
        }
        if (raw.endsWith("को कॉल करो")) {
            return raw.removeSuffix("को कॉल करो").trim().takeIf { it.isNotBlank() }
        }
        return null
    }

    private fun extractYouTubeQuery(raw: String): String? {
        val lower = raw.lowercase()
        val regex = Regex("^search\\s+youtube\\s+(?:for\\s+)?(.+)$", RegexOption.IGNORE_CASE)
        regex.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }

        if (lower.startsWith("youtube search ")) return raw.substring(15).trim().takeIf { it.isNotBlank() }

        val compoundYt = Regex(
            "^(?:(?:youtube|yt)\\s+(?:open\\s+chesi|lo)|యూట్యూబ్[‌]?\\s*(?:ఓపెన్\\s+చేసి|లో))\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        compoundYt.find(raw)?.groupValues?.getOrNull(1)?.let { rest ->
            val cleaned = stripActionVerbSuffix(rest)
            if (cleaned.isNotBlank()) return cleaned
        }

        val reverseYt = Regex(
            "^(.+?)\\s+(?:on|in)\\s+(?:youtube|yt)$",
            RegexOption.IGNORE_CASE
        )
        reverseYt.find(raw)?.groupValues?.getOrNull(1)?.let { rest ->
            val cleaned = rest.replace(Regex("^(?:search|play|find|open)\\s+(?:for\\s+)?", RegexOption.IGNORE_CASE), "").trim()
            if (cleaned.isNotBlank() && (lower.startsWith("search ") || lower.startsWith("play ") || lower.startsWith("find "))) {
                return cleaned
            }
        }
        return null
    }

    private fun extractWebSearchQuery(raw: String): String? {
        val lower = raw.lowercase()

        // Direct English prefixes: "google search X", "search google for X", "web search X", "search web for X"
        val enPrefix = Regex(
            "^(?:search\\s+(?:on\\s+)?(?:google|web|browser|chrome)(?:\\s+for)?|(?:google|web)\\s+search(?:\\s+for)?|google)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        enPrefix.find(raw)?.groupValues?.getOrNull(1)?.trim()?.let { rest ->
            val restLower = rest.lowercase()
            // Avoid stealing compound Telugu/Hinglish phrases like "google lo X" or "google open chesi X"
            if (restLower.startsWith("lo ") || restLower.startsWith("open chesi ") ||
                restLower in setOf("open", "pay", "maps", "map", "chrome", "drive", "docs", "photos", "meet", "settings", "app", "website", "site", "com", "open chey", "తెరువు")
            ) {
                return@let
            }
            if (lower.startsWith("google ") && !lower.startsWith("google search ") && rest.split(Regex("\\s+")).size <= 1 && !restLower.contains("search")) {
                return@let
            }
            val cleaned = stripActionVerbSuffix(rest)
            if (cleaned.isNotBlank()) return cleaned
        }

        // Telugu / Hinglish browser/google search: "browser open chesi X search chey", "google lo X vetuku"
        val compoundSearch = Regex(
            "^(?:(?:browser|chrome|google)\\s+(?:open\\s+chesi|lo)|(?:బ్రౌజర్|క్రోమ్|గూగుల్)[‌]?\\s*(?:ఓపెన్\\s+చేసి|లో)|(?:गूगल|ब्राउज़र|क्रोम)\\s*(?:खोलकर|पर|में))\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        compoundSearch.find(raw)?.groupValues?.getOrNull(1)?.let { rest ->
            val restLower = rest.lowercase()
            val hasSearchVerb = listOf(
                "search", "find", "vetuku", "vethuku", "gurinchi", "chudu",
                "సెర్చ్", "వెతుకు", "చూడు", "खोजो", "सर्च", "ढूंढो"
            ).any { restLower.contains(it) }
            if (hasSearchVerb) {
                val cleaned = stripActionVerbSuffix(rest)
                if (cleaned.isNotBlank()) return cleaned
            }
        }

        // Suffix pattern: "X google lo search chey" / "X search on google"
        val enSuffix = Regex("^(.+?)\\s+(?:search\\s+)?on\\s+(?:google|web|chrome)$", RegexOption.IGNORE_CASE)
        enSuffix.find(raw)?.groupValues?.getOrNull(1)?.let { rest ->
            val cleaned = rest.replace(Regex("^(?:search|find)\\s+(?:for\\s+)?", RegexOption.IGNORE_CASE), "").trim()
            if (cleaned.isNotBlank()) return cleaned
        }

        return null
    }

    private fun extractWebsiteTarget(raw: String): String? {
        val trimmed = raw.trim()

        // 1. Explicit browser / chrome / website wrapper: "browser open chesi irctc open chey", "chrome lo amazon open chey"
        val browserPrefix = Regex(
            "^(?:(?:browser|chrome)\\s+(?:open\\s+chesi|open\\s+and\\s+open|and\\s+open|lo)|open\\s+(?:the\\s+)?(?:browser|chrome)\\s+(?:and\\s+(?:open|go\\s+to|visit)|to)|(?:బ్రౌజర్|క్రోమ్)[‌]?\\s*(?:ఓపెన్\\s+చేసి|లో)|(?:ब्राउज़र|क्रोम)\\s*(?:खोलकर|पर|में)|(?:open\\s+)?(?:the\\s+)?(?:browser|chrome|website|site|web))\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        browserPrefix.find(trimmed)?.groupValues?.getOrNull(1)?.let { rest ->
            val cleaned = stripSiteVerbSuffix(rest)
                .replace(Regex("^(?:open\\s+chesi|open|go\\s+to|visit|load|browse)\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
            if (cleaned.isNotBlank() && AppLauncher.normalizeUrl(cleaned) != null) {
                return cleaned
            }
        }

        // 2. Direct "open <domain-or-url>" / "go to <site>" / "visit <site>" / "<domain> open chey"
        val directPrefix = Regex(
            "^(?:open|go\\s+to|visit|browse|launch|open\\s+website|open\\s+site)\\s+(?:the\\s+)?(.+)$",
            RegexOption.IGNORE_CASE
        )
        directPrefix.find(trimmed)?.groupValues?.getOrNull(1)?.let { rest ->
            val cleaned = stripSiteVerbSuffix(rest)
            val isExplicitUrl = cleaned.contains('.') || cleaned.startsWith("http://", true) || cleaned.startsWith("https://", true)
            if (isExplicitUrl || AppLauncher.isWebOnlyAlias(cleaned)) {
                if (AppLauncher.normalizeUrl(cleaned) != null) return cleaned
            }
        }

        // 3. Bare URL, domain, or web-only alias with Telugu/Hindi/English suffix (e.g., "irctc open chey", "irctc.co.in")
        val stripped = stripSiteVerbSuffix(trimmed)
        if (stripped.isNotBlank() && !stripped.contains(' ')) {
            val isExplicitUrl = stripped.contains('.') || stripped.startsWith("http://", true) || stripped.startsWith("https://", true)
            if (isExplicitUrl || AppLauncher.isWebOnlyAlias(stripped)) {
                if (AppLauncher.normalizeUrl(stripped) != null) return stripped
            }
        }
        return null
    }

    private fun extractSubmitTextTarget(raw: String): String? {
        val regex = Regex(
            "^(?:submit|type\\s+and\\s+(?:search|send|submit|enter|go)|enter\\s+and\\s+(?:search|send|submit))\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        return regex.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun extractTypeTextTarget(raw: String): String? {
        val regex = Regex("^(?:type|write|enter\\s+text)\\s+(.+)$", RegexOption.IGNORE_CASE)
        return regex.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun stripActionVerbSuffix(text: String): String =
        text.replace(
            Regex(
                "\\s*(?:search\\s+chey|search\\s+cheyi|search\\s+chesi|pettu|play|search|find|chupinchu|vetuku|vethuku|chudu|ani\\s+search\\s+chey|సెర్చ్\\s+చేయి|వెతుకు|చూపించు|పెట్టు|ప్లే\\s+చేయి|खोजो|सर्च\\s+करो|ढूंढो)$",
                RegexOption.IGNORE_CASE
            ),
            ""
        ).trim()

    private fun stripSiteVerbSuffix(text: String): String =
        text.replace(
            Regex(
                "\\s*(?:open\\s+chey|open\\s+cheyi|open\\s+cheyandi|open|teruvu|website|site|dot\\s+com|ఓపెన్\\s+చేయి|తెరువు|తెరవండి|ओपन\\s+करो|खोलो|खोलिए)$",
                RegexOption.IGNORE_CASE
            ),
            ""
        ).trim()

    private fun isScanNoteCommand(lower: String): Boolean {
        val mentionsPhotoOrScan = listOf(
            "photo", "camera", "scan", "snap", "picture",
            "ఫోటో", "కెమెరా", "స్కాన్", "फोटो", "कैमरा", "स्कैन"
        ).any { lower.contains(it) }
        val mentionsNote = listOf(
            "note", "notes", "notebook", "document", "ocr", "keep",
            "నోట్", "నోట్స్", "నోట్‌బుక్", "नोट", "नोट्स", "नोटबुक"
        ).any { lower.contains(it) }
        return (mentionsPhotoOrScan && mentionsNote) ||
            lower.contains("photo teesi notes lo save") ||
            lower.contains("ఫోటో తీసి నోట్స్ లో సేవ్")
    }

    private fun extractQuickNoteText(raw: String): String? {
        val regex = Regex("^(?:save|create|add|write)\\s+(?:a\\s+)?note\\s+(?:saying\\s+|that\\s+)?(.+)$", RegexOption.IGNORE_CASE)
        return regex.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun matchesAny(text: String, vararg phrases: String): Boolean {
        val trimmed = text.trimEnd('.', '!', '?').trim()
        return phrases.any { trimmed == it }
    }

    private fun detectLanguageHint(text: String, fallback: VoiceLanguage): VoiceLanguage = when {
        text.any { it in '\u0C00'..'\u0C7F' } -> VoiceLanguage.TELUGU
        else -> fallback
    }

    @Suppress("UNUSED_PARAMETER")
    private fun localized(lang: VoiceLanguage, en: String, te: String, hi: String = ""): String = when (lang) {
        VoiceLanguage.ENGLISH -> en
        VoiceLanguage.TELUGU -> te
    }

    private fun buildPlan(
        intent: String,
        language: VoiceLanguage,
        reply: String,
        action: AgentAction
    ): ParsedCommandPlan = buildMultiActionPlan(intent, language, reply, listOf(action))

    private fun buildMultiActionPlan(
        intent: String,
        language: VoiceLanguage,
        reply: String,
        actions: List<AgentAction>
    ): ParsedCommandPlan {
        val actionsJson = JSONArray().apply {
            actions.forEach { action ->
                put(
                    JSONObject().apply {
                        put("type", action.type.jsonName)
                        if (action.target != null) put("target", action.target)
                        put("delay_ms", action.delayMs)
                        put("description", action.description)
                    }
                )
            }
        }
        val root = JSONObject().apply {
            put("intent", intent)
            put("language", language.code)
            put("reply", reply)
            put("actions", actionsJson)
        }
        return ParsedCommandPlan(
            intent = intent,
            language = language,
            reply = reply,
            actions = actions,
            rawJson = root.toString(2),
            source = CommandSource.QUICK,
            modelUsed = "Local Offline Engine"
        )
    }

    /**
     * Returns true when the command targets one of Hasini's structured Telugu/English workflows
     * (cybercrime, bank, agent/broker, consumer court, evidence/annexures, timeline, audio analysis,
     * complaint letter, RTI, Gmail draft/summary, govt portals, business plan, CSV ledger).
     */
    fun isStructuredWorkflowQuery(rawInput: String): Boolean =
        WorkflowPromptTemplates.detectWorkflow(rawInput) != null ||
            AutonomousAgentLoop.detectMultiStepGoal(rawInput)

    enum class ExportCommandKind {
        SAVE_PDF,
        SAVE_CSV,
        SHARE_PDF,
        SHARE_REPORT
    }

    /**
     * Recognizes direct voice commands for saving/exporting/sharing the latest generated report:
     * - PDF: "PDF గా సేవ్ చేయి", "Save as PDF", "PDF export"
     * - Excel/CSV: "Excel గా సేవ్ చేయి", "CSV export", "షీట్ సేవ్ చేయి"
     * - Share: "Share PDF", "PDF షేర్ చేయి", "షేర్ చేయి", "Share report"
     */
    fun extractExportCommand(rawInput: String): ExportCommandKind? {
        val lower = rawInput.trim().lowercase()
        if (lower.length < 3) return null

        // Do not intercept workflow creation requests like "evidence pdf report outline" or "excel table create".
        if (lower.contains("outline") || lower.contains("structure") || lower.contains("draft") ||
            lower.contains("create ") || lower.contains("make ") || lower.contains("prepare ")
        ) {
            return null
        }

        val sharePdf = listOf(
            "share pdf", "pdf share", "send pdf",
            "pdf షేర్", "పిడిఎఫ్ షేర్", "పి.డి.ఎఫ్ షేర్"
        ).any { lower.contains(it) }
        if (sharePdf) return ExportCommandKind.SHARE_PDF

        val savePdf = listOf(
            "save as pdf", "save pdf", "pdf export", "export pdf", "export as pdf", "pdf save",
            "pdf గా సేవ్", "పిడిఎఫ్ గా సేవ్", "పిడిఎఫ్ సేవ్", "పిడిఎఫ్ ఎక్స్‌పోర్ట్", "pdf సేవ్ చేయి"
        ).any { lower.contains(it) }
        if (savePdf) return ExportCommandKind.SAVE_PDF

        val saveCsv = listOf(
            "save as csv", "save csv", "csv export", "export csv", "save excel", "export excel",
            "excel export", "excel save", "sheet save", "save sheet", "csv save",
            "excel గా సేవ్", "ఎక్సెల్ గా సేవ్", "ఎక్సెల్ సేవ్", "సిఎస్‌వి సేవ్", "షీట్ సేవ్ చేయి",
            "షీట్ సేవ్", "excel సేవ్ చేయి"
        ).any { lower.contains(it) }
        if (saveCsv) return ExportCommandKind.SAVE_CSV

        val shareReport = listOf(
            "share report", "share this", "share letter", "share complaint", "share timeline",
            "share annexure", "share file", "share result",
            "షేర్ చేయి", "షేర్ చేయండి", "రిపోర్ట్ షేర్"
        ).any { lower.contains(it) }
        if (shareReport) return ExportCommandKind.SHARE_REPORT

        return null
    }

    /**
     * Returns true when the user explicitly requests autonomous multi-step execution
     * ("ee pani chey", "plan chesi complete chey", "step by step") or a legal/evidence workflow.
     */
    fun isAutonomousMultiStepGoal(rawInput: String): Boolean =
        AutonomousAgentLoop.detectMultiStepGoal(rawInput)

    /**
     * Extracts product name for side-by-side online price comparison across Amazon.in & Flipkart.
     */
    private fun extractPriceCompareQuery(rawInput: String): String? {
        val text = rawInput.trim()
        val lower = text.lowercase()
        val cues = listOf(
            "price compare", "compare price", "compare prices",
            "amazon flipkart", "amazon and flipkart", "flipkart amazon",
            "ధర పోల్చు", "ధరల పోలిక", "రేటు పోల్చు"
        )
        if (cues.none { lower.contains(it) }) return null

        val cleaned = text
            .replace(
                Regex(
                    "(?:price\\s+compare|compare\\s+prices?|on\\s+amazon\\s+and\\s+flipkart|amazon\\s+and\\s+flipkart|amazon\\s+flipkart|flipkart\\s+amazon|for|in|check|dhara|ధర\\s*పోల్చు|ధరల\\s*పోలిక|రేటు\\s*పోల్చు|చూపించు)",
                    RegexOption.IGNORE_CASE
                ),
                " "
            )
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.takeIf { it.length >= 2 }
    }

    /**
     * Handles direct Gmail inbox open or search (`open gmail`, `gmail lo X search`, `search gmail for X`).
     * Intentionally skips AI-powered email workflows (summarize, urgent, draft, reply, checklist).
     */
    private fun extractDirectGmailSearchOrOpen(rawInput: String): String? {
        val text = rawInput.trim()
        val lower = text.lowercase()
        val mentionsGmail = lower.contains("gmail") || lower.contains("జీమెయిల్")
        if (!mentionsGmail) return null

        // Let AI handle summarization, urgent detection, drafting, replies, and attachment checklists.
        val isAiWorkflow = listOf(
            "summarize", "summary", "urgent", "important", "priority",
            "draft", "reply", "write", "compose", "complaint", "checklist", "old email",
            "సారాంశం", "ముఖ్యమైన", "అర్జెంట్", "రాయి", "డ్రాఫ్ట్", "రిప్లై", "ఫిర్యాదు"
        ).any { lower.contains(it) }
        if (isAiWorkflow) return null

        val isOpenOnly = listOf(
            "open gmail", "launch gmail", "gmail open", "gmail teruvu",
            "జీమెయిల్ ఓపెన్", "జీమెయిల్ తెరువు", "జీమెయిల్ తెరవండి"
        ).any { lower == it || lower.startsWith("$it ") } &&
            !lower.contains("search") && !lower.contains("find") &&
            !lower.contains("from:") && !lower.contains("subject:") &&
            !lower.contains("has:attachment") && !lower.contains("వెతుకు")
        if (isOpenOnly) return "in:inbox"

        val isSearch = listOf(
            "search", "find", "gmail lo", "from:", "subject:", "has:attachment", "వెతుకు", "సెర్చ్"
        ).any { lower.contains(it) }
        if (!isSearch) return null

        return WorkflowPromptTemplates.buildGmailSearchQuery(text)
    }

    /**
     * Extracts target label for instant 0ms pop-up menu, AlertDialog, bottom sheet, and dropdown clicks:
     * e.g. "click Allow", "select English", "choose Option 2", "press OK", "tap Skip", "cancel click chey",
     * "సరే క్లిక్ చేయి", "అనుమతించు ఎంచుకో".
     */
    private fun extractPopupOrButtonClick(rawInput: String): String? {
        val text = rawInput.trim()
        if (text.length < 3) return null
        val lower = text.lowercase()

        // Avoid hijacking multi-step commands ("open X and click Y") or web searches
        if (lower.contains(" and ") || lower.contains(" open chesi ") || lower.contains("search ")) return null

        val exactDialogWords = mapOf(
            "allow" to "Allow",
            "ok" to "OK",
            "okay" to "OK",
            "cancel" to "Cancel",
            "skip" to "Skip",
            "not now" to "Not now",
            "deny" to "Deny",
            "don't allow" to "Don't allow",
            "while using the app" to "While using the app",
            "continue" to "Continue",
            "got it" to "Got it",
            "dismiss" to "Dismiss",
            "accept" to "Accept",
            "agree" to "Agree",
            "close" to "Close",
            "done" to "Done",
            "అనుమతించు" to "Allow",
            "వద్దు" to "Not now",
            "దాటవేయి" to "Skip"
        )

        val enPrefixRegex = Regex("^(?:please\\s+)?(?:click|tap|press|select|choose|hit|pick)\\s+(?:on\\s+|the\\s+|option\\s+)?(.+?)(?:\\s+(?:button|option|popup|menu))?$")
        enPrefixRegex.find(lower)?.groupValues?.getOrNull(1)?.trim()?.let { rawTarget ->
            if (rawTarget.length in 1..40 && !rawTarget.contains("setting")) {
                exactDialogWords[rawTarget]?.let { return it }
                // Preserve original casing from input where possible
                val idx = lower.indexOf(rawTarget)
                return if (idx >= 0) text.substring(idx, idx + rawTarget.length).trim() else rawTarget
            }
        }

        val teSuffixRegex = Regex("^(.+?)\\s+(?:క్లిక్\\s*చేయి|క్లిక్|ఎంచుకో|నొక్కు|సెలెక్ట్\\s*చేయి|click\\s*chey|select\\s*chey|press\\s*chey|tap\\s*chey)$", RegexOption.IGNORE_CASE)
        teSuffixRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.let { rawTarget ->
            val key = rawTarget.lowercase()
            if (rawTarget.length in 1..40 && !key.contains("youtube") && !key.contains("whatsapp")) {
                exactDialogWords[key]?.let { return it }
                return rawTarget
            }
        }

        return null
    }
}
