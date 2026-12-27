package com.example.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.model.AgentAction
import com.example.model.AgentActionType
import com.example.model.VoiceLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Universal cross-app automation bridge across Emails (Gmail), Shopping (Amazon/Flipkart),
 * Video & Social (YouTube/Facebook), and External AI Apps (Gemini/ChatGPT/Meta AI).
 * Strictly announces app actions and pauses for explicit voice confirmation ("Confirm cheyamantara?")
 * before sending emails, posting, buying, or submitting irreversible actions.
 */
object CrossAppAutomation {
    private const val TAG = "CrossAppAuto"

    const val PKG_GMAIL = "com.google.android.gm"
    const val PKG_AMAZON = "in.amazon.mShop.android.shopping"
    const val PKG_AMAZON_ALT = "com.amazon.mShop.android.shopping"
    const val PKG_FLIPKART = "com.flipkart.android"
    const val PKG_YOUTUBE = "com.google.android.youtube"
    const val PKG_FACEBOOK = "com.facebook.katana"
    const val PKG_GEMINI = "com.google.android.apps.bard"
    const val PKG_CHATGPT = "com.openai.chatgpt"
    const val PKG_WHATSAPP = "com.whatsapp"

    sealed interface CrossAppRequest {
        data object ReadEmails : CrossAppRequest
        data class SearchEmails(val query: String) : CrossAppRequest
        data class DraftEmail(val recipientHint: String?, val body: String) : CrossAppRequest

        data class ShopSearch(
            val storeLabel: String,
            val packageName: String,
            val altPackageName: String? = null,
            val query: String,
            val addToCart: Boolean,
            val buyNowIntent: Boolean
        ) : CrossAppRequest

        data class YouTubePlay(val query: String) : CrossAppRequest
        data class FacebookAction(val postDraft: String?, val profileOrSearch: String?) : CrossAppRequest

        data class DelegateToAiApp(
            val appLabel: String,
            val packageName: String,
            val prompt: String,
            val isImageTask: Boolean
        ) : CrossAppRequest
    }

    data class CrossAppResult(
        val intentLabel: String,
        val spokenReply: String,
        val rawSummary: String,
        val needsAccessibility: Boolean = false,
        val awaitsConfirmation: Boolean = false
    )

    fun parseRequest(rawInput: String): CrossAppRequest? {
        val text = rawInput.trim()
        if (text.length < 4) return null
        val lower = text.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

        parseEmailRequest(text, lower)?.let { return it }
        parseShoppingRequest(text, lower)?.let { return it }
        parseExternalAiRequest(text, lower)?.let { return it }
        parseYouTubePlayRequest(text, lower)?.let { return it }
        parseFacebookRequest(text, lower)?.let { return it }
        return null
    }

    private fun parseEmailRequest(original: String, lower: String): CrossAppRequest? {
        val mentionsEmail = lower.contains("gmail") || lower.contains("email") || lower.contains("e-mail") ||
            lower.contains("mail ") || lower.endsWith(" mail") ||
            original.contains("జీమెయిల్") || original.contains("ఈమెయిల్") || original.contains("మెయిల్")
        if (!mentionsEmail) return null

        val isRead = listOf("read", "check", "latest", "recent", "new", "unread", "chaduvu", "chudu", "choodu", "చదువు", "చూడు", "కొత్త").any {
            lower.contains(it) || original.contains(it)
        }
        val isSearch = listOf("search", "find", "open mail", "open email", "vetuku", "వెతుకు").any {
            lower.contains(it) || original.contains(it)
        }
        val isSendOrDraft = listOf("send", "compose", "write", "draft", "reply", "rayi", "pampu", "pamputa", "రాయి", "పంపు", "పంపించు", "రిప్లై").any {
            lower.contains(it) || original.contains(it)
        }

        if (isSendOrDraft) {
            val emailRegex = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
            val recipient = emailRegex.find(original)?.value
            var body = original
                .replace(recipient.orEmpty(), " ")
                .replace(Regex("""(?i)\b(?:gmail|email|e-mail|mail|send|compose|write|draft|reply|to|lo|ki|chey|cheyyi|cheyandi|pampu|rayi|please)\b"""), " ")
                .replace(Regex("""(?:జీమెయిల్|ఈమెయిల్|మెయిల్|లో|కి|కు|పంపు|పంపించు|రాయి|రిప్లై|చెయ్|చేయ్|చేయండి)"""), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (body.length < 2 && recipient == null) return null
            return CrossAppRequest.DraftEmail(recipientHint = recipient, body = body)
        }

        if (isSearch) {
            val query = original
                .replace(Regex("""(?i)\b(?:gmail|email|e-mail|mail|search|find|open|in|on|lo|chey|cheyyi|vetuku|chudu|please)\b"""), " ")
                .replace(Regex("""(?:జీమెయిల్|ఈమెయిల్|మెయిల్|లో|వెతుకు|చూడు|ఓపెన్)"""), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (query.length >= 2) return CrossAppRequest.SearchEmails(query)
        }

        if (isRead) return CrossAppRequest.ReadEmails
        return null
    }

    private fun parseShoppingRequest(original: String, lower: String): CrossAppRequest? {
        val isAmazon = lower.contains("amazon") || original.contains("అమెజాన్")
        val isFlipkart = lower.contains("flipkart") || original.contains("ఫ్లిప్‌కార్ట్") || original.contains("ఫ్లిప్కార్ట్")
        if (!isAmazon && !isFlipkart) return null

        val hasAction = listOf(
            "search", "find", "buy", "order", "cart", "add to cart", "chudu", "choodu",
            "konu", "konali", "price", "rate", "check", "vetuku",
            "చూడు", "కొను", "ఆర్డర్", "కార్ట్", "వెతుకు", "ధర", "రేటు"
        ).any { lower.contains(it) || original.contains(it) }
        if (!hasAction) return null

        val addToCart = lower.contains("cart") || original.contains("కార్ట్")
        val buyNow = lower.contains("buy") || lower.contains("order") || lower.contains("place order") ||
            original.contains("కొను") || original.contains("ఆర్డర్")

        val query = original
            .replace(Regex("""(?i)\b(?:in|on|from)\s+(?:amazon|flipkart)\b"""), " ")
            .replace(Regex("""(?i)\b(?:amazon|flipkart)\s+lo\b"""), " ")
            .replace(Regex("""(?:అమెజాన్|ఫ్లిప్‌కార్ట్|ఫ్లిప్కార్ట్)\s*లో"""), " ")
            .replace(Regex("""(?i)\b(?:amazon|flipkart|search|find|buy|now|order|place|add|to|cart|price|rate|chudu|choodu|chey|cheyyi|cheyandi|konu|konali|please)\b"""), " ")
            .replace(Regex("""(?:అమెజాన్|ఫ్లిప్‌కార్ట్|ఫ్లిప్కార్ట్|చూడు|కొను|ఆర్డర్|కార్ట్|లో|వేయి|పెట్టు|చెయ్|చేయ్|ధర|రేటు)"""), " ")
            .replace(Regex("[,.:;!?\"']+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (query.length < 2) return null

        return if (isAmazon) {
            CrossAppRequest.ShopSearch("Amazon", PKG_AMAZON, PKG_AMAZON_ALT, query, addToCart, buyNow)
        } else {
            CrossAppRequest.ShopSearch("Flipkart", PKG_FLIPKART, null, query, addToCart, buyNow)
        }
    }

    private fun parseExternalAiRequest(original: String, lower: String): CrossAppRequest? {
        val isGemini = lower.contains("gemini") || original.contains("జెమిని")
        val isChatGpt = lower.contains("chatgpt") || lower.contains("chat gpt") ||
            original.contains("చాట్‌జీపీటీ") || original.contains("చాట్ జీపీటీ")
        val isMetaAi = lower.contains("meta ai") || lower.contains("metaai") || original.contains("మెటా ఏఐ")
        if (!isGemini && !isChatGpt && !isMetaAi) return null

        val hasDelegateCue = listOf(
            "lo ", "ni ", "tho ", "ask ", "edit ", "photo", "image", "generate", "create",
            "send ", "open ", "adugu", "chey", "cheyyi", "cheppu", "prompt", "explain",
            "లో", "ని", "తో", "అడుగు", "చెయ్", "చేయి", "ఫోటో", "ఇమేజ్", "ఎడిట్"
        ).any { lower.contains(it) || original.contains(it) }
        if (!hasDelegateCue) return null

        val isImage = listOf("photo", "image", "edit", "pic", "picture", "draw", "generate", "ఫోటో", "ఇమేజ్", "ఎడిట్").any {
            lower.contains(it) || original.contains(it)
        }
        val prompt = original
            .replace(Regex("""(?i)\b(?:gemini|chatgpt|chat gpt|meta ai|metaai)\s*(?:lo|ni|tho|to)?\b"""), " ")
            .replace(Regex("""(?:జెమిని|చాట్‌జీపీటీ|చాట్ జీపీటీ|మెటా ఏఐ)\s*(?:లో|ని|తో)?"""), " ")
            .replace(Regex("""(?i)\b(?:please|open|ask|send|chey|cheyyi|cheyandi|adugu|adagandi|idi|ee)\b"""), " ")
            .replace(Regex("""(?:దయచేసి|అడుగు|అడగండి|చెయ్|చేయండి|ఓపెన్)"""), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { original.trim() }

        return when {
            isGemini -> CrossAppRequest.DelegateToAiApp("Gemini", PKG_GEMINI, prompt, isImage)
            isChatGpt -> CrossAppRequest.DelegateToAiApp("ChatGPT", PKG_CHATGPT, prompt, isImage)
            else -> CrossAppRequest.DelegateToAiApp("Meta AI (WhatsApp)", PKG_WHATSAPP, prompt, isImage)
        }
    }

    private fun parseYouTubePlayRequest(original: String, lower: String): CrossAppRequest? {
        val isYouTube = lower.contains("youtube") || lower.contains("yt ") || original.contains("యూట్యూబ్")
        if (!isYouTube) return null
        val wantsPlay = listOf("play", "pettu", "pettandi", "pett", "vesey", "chudu", "song", "video", "ప్లే", "పెట్టు", "పాట", "వీడియో", "చూడు").any {
            lower.contains(it) || original.contains(it)
        }
        if (!wantsPlay) return null

        val query = original
            .replace(Regex("""(?i)\b(?:in|on)\s+(?:youtube|yt)\b"""), " ")
            .replace(Regex("""(?i)\b(?:youtube|yt)\s+lo\b"""), " ")
            .replace(Regex("""(?:యూట్యూబ్)\s*లో"""), " ")
            .replace(Regex("""(?i)\b(?:youtube|yt|play|pettu|pettandi|search|find|chudu|please)\b"""), " ")
            .replace(Regex("""(?:యూట్యూబ్|ప్లే|పెట్టు|చూడు|వెతుకు)"""), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (query.length < 2) return null
        return CrossAppRequest.YouTubePlay(query)
    }

    private fun parseFacebookRequest(original: String, lower: String): CrossAppRequest? {
        val isFb = lower.contains("facebook") || lower.contains("fb ") || lower.endsWith(" fb") ||
            original.contains("ఫేస్‌బుక్") || original.contains("ఫేస్బుక్")
        if (!isFb) return null

        val isPostOrComment = listOf("post", "comment", "write", "draft", "status", "upload", "పోస్ట్", "కామెంట్", "రాయి").any {
            lower.contains(it) || original.contains(it)
        }
        val cleaned = original
            .replace(Regex("""(?i)\b(?:in|on)\s+(?:facebook|fb)\b"""), " ")
            .replace(Regex("""(?i)\b(?:facebook|fb)\s+lo\b"""), " ")
            .replace(Regex("""(?:ఫేస్‌బుక్|ఫేస్బుక్)\s*లో"""), " ")
            .replace(Regex("""(?i)\b(?:facebook|fb|open|search|find|profile|feed|post|comment|write|draft|status|chey|cheyyi|pettu|please)\b"""), " ")
            .replace(Regex("""(?:ఫేస్‌బుక్|ఫేస్బుక్|ఓపెన్|పోస్ట్|కామెంట్|రాయి|పెట్టు|చెయ్|చూడు)"""), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        return if (isPostOrComment) {
            CrossAppRequest.FacebookAction(postDraft = cleaned.ifBlank { null }, profileOrSearch = null)
        } else {
            CrossAppRequest.FacebookAction(postDraft = null, profileOrSearch = cleaned.ifBlank { null })
        }
    }

    suspend fun execute(
        context: Context,
        request: CrossAppRequest,
        language: VoiceLanguage,
        onStepStart: (String) -> Unit = {}
    ): CrossAppResult = withContext(Dispatchers.IO) {
        when (request) {
            CrossAppRequest.ReadEmails -> {
                onStepStart("Reading Gmail notifications…")
                val (ok, reply) = MessageInboxStore.buildReadEmailsReply(context, language)
                CrossAppResult(
                    intentLabel = "GMAIL_READ",
                    spokenReply = reply,
                    rawSummary = "ok=$ok"
                )
            }
            is CrossAppRequest.SearchEmails -> executeGmailSearch(context, request, language, onStepStart)
            is CrossAppRequest.DraftEmail -> executeDraftEmail(context, request, language, onStepStart)
            is CrossAppRequest.ShopSearch -> executeShopSearch(context, request, language, onStepStart)
            is CrossAppRequest.YouTubePlay -> executeYouTubePlay(context, request, language, onStepStart)
            is CrossAppRequest.FacebookAction -> executeFacebookAction(context, request, language, onStepStart)
            is CrossAppRequest.DelegateToAiApp -> executeDelegateToAiApp(context, request, language, onStepStart)
        }
    }

    private fun announceAction(appName: String, action: String, language: VoiceLanguage): String = when (language) {
        VoiceLanguage.TELUGU -> "$appName open chesi $action chestunnanu, okay na?"
        VoiceLanguage.ENGLISH -> "Opening $appName to $action — okay?"
    }

    private fun ensureAccessibility(context: Context, intentLabel: String, language: VoiceLanguage): CrossAppResult? {
        if (!AccessibilityBridge.isConnected.value &&
            !AccessibilityBridge.isServiceEnabledInSettings(context)
        ) {
            AppPermissionsHelper.openAccessibilitySettings(context)
            return CrossAppResult(
                intentLabel = intentLabel,
                spokenReply = AppPermissionsHelper.accessibilityMissingSpeech(language),
                rawSummary = "Accessibility service disabled",
                needsAccessibility = true
            )
        }
        return null
    }

    private suspend fun executeGmailSearch(
        context: Context,
        request: CrossAppRequest.SearchEmails,
        language: VoiceLanguage,
        onStepStart: (String) -> Unit
    ): CrossAppResult {
        ensureAccessibility(context, "GMAIL_SEARCH", language)?.let { return it }
        onStepStart(announceAction("Gmail", "email search", language))
        if (!launchPackage(context, PKG_GMAIL)) {
            return CrossAppResult("GMAIL_SEARCH", appMissingReply("Gmail", language), "missing:$PKG_GMAIL")
        }
        AccessibilityBridge.awaitPackageOrScreenChange(PKG_GMAIL, null, System.currentTimeMillis(), 2_500L)
        delay(600L)
        val clickedSearch = AccessibilityBridge.clickSearchIcon() != null
        delay(400L)
        val typed = AccessibilityBridge.executeAction(
            context,
            AgentAction(AgentActionType.SUBMIT_TEXT, target = request.query, description = "Search emails")
        )
        delay(900L)
        val preview = readTopSnippet()
        val reply = when (language) {
            VoiceLanguage.TELUGU -> if (preview.isNotBlank()) {
                "Gmail open chesi ${request.query} search చేశాను. కనిపిస్తున్నవి: $preview."
            } else {
                "Gmail open chesi ${request.query} search చేశాను."
            }
            VoiceLanguage.ENGLISH -> if (preview.isNotBlank()) {
                "Opened Gmail and searched for ${request.query}. Top results: $preview."
            } else {
                "Opened Gmail and searched for ${request.query}."
            }
        }
        return CrossAppResult("GMAIL_SEARCH", reply, "clicked=$clickedSearch typed=${typed.succeeded} preview=$preview")
    }

    private suspend fun executeDraftEmail(
        context: Context,
        request: CrossAppRequest.DraftEmail,
        language: VoiceLanguage,
        onStepStart: (String) -> Unit
    ): CrossAppResult {
        onStepStart(announceAction("Gmail", "email draft", language))
        val uri = if (!request.recipientHint.isNullOrBlank()) {
            Uri.parse("mailto:${Uri.encode(request.recipientHint)}")
        } else {
            Uri.parse("mailto:")
        }
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            setPackage(PKG_GMAIL)
            putExtra(Intent.EXTRA_TEXT, request.body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val started = runCatching { context.startActivity(intent); true }.getOrDefault(false) ||
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_SENDTO, uri).apply {
                        putExtra(Intent.EXTRA_TEXT, request.body)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            }.getOrDefault(false)

        if (!started) {
            return CrossAppResult("GMAIL_DRAFT", appMissingReply("Gmail", language), "intent_failed")
        }
        val targetDesc = request.recipientHint ?: "email"
        val reply = when (language) {
            VoiceLanguage.TELUGU -> "Gmail open chesi $targetDesc కి draft సిద్ధం చేశాను. Send చేసే ముందు కన్ఫర్మ్ చేయాలా? Confirm cheyamantara?"
            VoiceLanguage.ENGLISH -> "Opened Gmail with your draft ready. Should I leave it for review or send it? Confirm cheyamantara?"
        }
        return CrossAppResult(
            intentLabel = "GMAIL_DRAFT",
            spokenReply = reply,
            rawSummary = "recipient=${request.recipientHint}, bodyLen=${request.body.length}",
            awaitsConfirmation = true
        )
    }

    private suspend fun executeShopSearch(
        context: Context,
        request: CrossAppRequest.ShopSearch,
        language: VoiceLanguage,
        onStepStart: (String) -> Unit
    ): CrossAppResult {
        ensureAccessibility(context, "SHOP_${request.storeLabel.uppercase()}", language)?.let { return it }
        onStepStart(announceAction(request.storeLabel, "${request.query} search", language))
        val pkgToLaunch = if (context.packageManager.getLaunchIntentForPackage(request.packageName) != null) {
            request.packageName
        } else {
            request.altPackageName ?: request.packageName
        }

        if (!launchPackage(context, pkgToLaunch)) {
            return CrossAppResult(
                "SHOP_${request.storeLabel.uppercase()}",
                appMissingReply(request.storeLabel, language),
                "missing:$pkgToLaunch"
            )
        }
        AccessibilityBridge.awaitPackageOrScreenChange(pkgToLaunch, null, System.currentTimeMillis(), 2_800L)
        delay(650L)
        AccessibilityBridge.dismissCommonPopup()
        delay(200L)

        var clickedSearch = AccessibilityBridge.clickSearchIcon() != null
        if (!clickedSearch) {
            for (hint in listOf("Search Amazon", "Search for products", "Search Flipkart", "Search", "What are you looking for")) {
                val res = AccessibilityBridge.executeAction(
                    context,
                    AgentAction(AgentActionType.CLICK_TEXT, target = hint, description = "Tap search")
                )
                if (res.succeeded) {
                    clickedSearch = true
                    break
                }
            }
        }
        delay(450L)
        val typed = AccessibilityBridge.executeAction(
            context,
            AgentAction(AgentActionType.SUBMIT_TEXT, target = request.query, description = "Search ${request.query}")
        )
        delay(1_100L)

        var cartTapped = false
        if (request.addToCart && typed.succeeded) {
            cartTapped = AccessibilityBridge.executeAction(
                context,
                AgentAction(AgentActionType.CLICK_TEXT, target = "Add to Cart", description = "Add to cart")
            ).succeeded
            if (!cartTapped) {
                cartTapped = AccessibilityBridge.executeAction(
                    context,
                    AgentAction(AgentActionType.CLICK_TEXT, target = "Add to cart", description = "Add to cart")
                ).succeeded
            }
        }

        val options = readShoppingSnippet()
        val needsConfirm = request.buyNowIntent || request.addToCart
        val reply = when (language) {
            VoiceLanguage.TELUGU -> buildString {
                append("${request.storeLabel} open chesi ${request.query} చూశాను. ")
                if (options.isNotBlank()) append("ఆప్షన్లు: $options. ")
                if (cartTapped) append("కార్ట్‌లో యాడ్ చేశాను. ")
                if (needsConfirm) append("Buy Now లేదా Place Order చేసే ముందు కన్ఫర్మ్ చేయాలా? Confirm cheyamantara?")
            }.trim()
            VoiceLanguage.ENGLISH -> buildString {
                append("Opened ${request.storeLabel} and searched ${request.query}. ")
                if (options.isNotBlank()) append("Options: $options. ")
                if (cartTapped) append("Added to cart. ")
                if (needsConfirm) append("Pausing before Buy Now or Place Order — confirm cheyamantara?")
            }.trim()
        }

        Log.d(TAG, "Shop search store=${request.storeLabel} clicked=$clickedSearch typed=${typed.succeeded} cart=$cartTapped")
        return CrossAppResult(
            intentLabel = "SHOP_${request.storeLabel.uppercase()}",
            spokenReply = reply,
            rawSummary = "pkg=$pkgToLaunch query=${request.query} clicked=$clickedSearch typed=${typed.succeeded} cart=$cartTapped options=$options",
            awaitsConfirmation = needsConfirm
        )
    }

    private suspend fun executeYouTubePlay(
        context: Context,
        request: CrossAppRequest.YouTubePlay,
        language: VoiceLanguage,
        onStepStart: (String) -> Unit
    ): CrossAppResult {
        onStepStart(announceAction("YouTube", "${request.query} play", language))
        val launchRes = AppLauncher.searchYouTube(context, request.query)
        if (!launchRes.succeeded) {
            return CrossAppResult("YOUTUBE_PLAY", appMissingReply("YouTube", language), launchRes.message)
        }
        // Best-effort auto-tap first visible video title if Accessibility is connected
        var tappedFirst = false
        if (AccessibilityBridge.isConnected.value) {
            AccessibilityBridge.awaitPackageOrScreenChange(PKG_YOUTUBE, null, System.currentTimeMillis(), 2_500L)
            delay(1_100L)
            val firstTitle = readTopSnippet().split(',').firstOrNull()?.trim().orEmpty()
            if (firstTitle.length >= 6) {
                tappedFirst = AccessibilityBridge.executeAction(
                    context,
                    AgentAction(AgentActionType.CLICK_TEXT, target = firstTitle, description = "Play first result")
                ).succeeded
            }
        }
        val reply = when (language) {
            VoiceLanguage.TELUGU -> if (tappedFirst) {
                "YouTube open chesi ${request.query} ప్లే చేస్తున్నాను."
            } else {
                "YouTube open chesi ${request.query} సెర్చ్ చేశాను. మీకు కావాల్సిన వీడియోపై నొక్కండి."
            }
            VoiceLanguage.ENGLISH -> if (tappedFirst) {
                "Opened YouTube and started playing ${request.query}."
            } else {
                "Opened YouTube with results for ${request.query}."
            }
        }
        return CrossAppResult("YOUTUBE_PLAY", reply, "tappedFirst=$tappedFirst")
    }

    private suspend fun executeFacebookAction(
        context: Context,
        request: CrossAppRequest.FacebookAction,
        language: VoiceLanguage,
        onStepStart: (String) -> Unit
    ): CrossAppResult {
        ensureAccessibility(context, "FACEBOOK", language)?.let { return it }
        onStepStart(announceAction("Facebook", if (request.postDraft != null) "post draft" else "open", language))
        if (!launchPackage(context, PKG_FACEBOOK)) {
            return CrossAppResult("FACEBOOK", appMissingReply("Facebook", language), "missing:$PKG_FACEBOOK")
        }
        AccessibilityBridge.awaitPackageOrScreenChange(PKG_FACEBOOK, null, System.currentTimeMillis(), 2_500L)
        delay(650L)

        if (request.postDraft != null) {
            AccessibilityBridge.executeAction(
                context,
                AgentAction(AgentActionType.CLICK_TEXT, target = "What's on your mind", description = "Open composer")
            )
            delay(500L)
            AccessibilityBridge.executeAction(
                context,
                AgentAction(AgentActionType.TYPE_TEXT, target = request.postDraft, description = "Draft post")
            )
            val reply = when (language) {
                VoiceLanguage.TELUGU -> "Facebook open chesi పోస్ట్ డ్రాఫ్ట్ చేశాను. Post చేసే ముందు కన్ఫర్మ్ చేయాలా? Confirm cheyamantara?"
                VoiceLanguage.ENGLISH -> "Opened Facebook and drafted your post. Pausing before posting — confirm cheyamantara?"
            }
            return CrossAppResult("FACEBOOK_POST_DRAFT", reply, "draft=${request.postDraft}", awaitsConfirmation = true)
        }

        val query = request.profileOrSearch
        if (!query.isNullOrBlank()) {
            AccessibilityBridge.clickSearchIcon()
            delay(400L)
            AccessibilityBridge.executeAction(
                context,
                AgentAction(AgentActionType.SUBMIT_TEXT, target = query, description = "Search Facebook")
            )
        }
        val reply = when (language) {
            VoiceLanguage.TELUGU -> if (!query.isNullOrBlank()) "Facebook open chesi $query చూస్తున్నాను." else "Facebook open చేశాను."
            VoiceLanguage.ENGLISH -> if (!query.isNullOrBlank()) "Opened Facebook and searched $query." else "Opened Facebook."
        }
        return CrossAppResult("FACEBOOK_OPEN", reply, "query=${query.orEmpty()}")
    }

    private suspend fun executeDelegateToAiApp(
        context: Context,
        request: CrossAppRequest.DelegateToAiApp,
        language: VoiceLanguage,
        onStepStart: (String) -> Unit
    ): CrossAppResult {
        onStepStart(announceAction(request.appLabel, if (request.isImageTask) "photo/image task" else "prompt", language))

        // 1. Try targeted ACTION_SEND with prompt text to the exact AI app package
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(request.packageName)
            putExtra(Intent.EXTRA_TEXT, request.prompt)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val shared = runCatching { context.startActivity(shareIntent); true }.getOrDefault(false)

        // 2. Fallback: launch app directly and type via AccessibilityService
        var typedFallback = false
        if (!shared) {
            if (!launchPackage(context, request.packageName)) {
                return CrossAppResult(
                    "DELEGATE_${request.appLabel.uppercase()}",
                    appMissingReply(request.appLabel, language),
                    "missing:${request.packageName}"
                )
            }
            if (AccessibilityBridge.isConnected.value) {
                AccessibilityBridge.awaitPackageOrScreenChange(request.packageName, null, System.currentTimeMillis(), 2_800L)
                delay(700L)
                typedFallback = AccessibilityBridge.executeAction(
                    context,
                    AgentAction(AgentActionType.TYPE_TEXT, target = request.prompt, description = "Type prompt")
                ).succeeded
            }
        }

        val reply = when (language) {
            VoiceLanguage.TELUGU -> "${request.appLabel} open chesi మీ prompt పంపాను. Send నొక్కే ముందు ఒకసారి చూడండి — Confirm cheyamantara?"
            VoiceLanguage.ENGLISH -> "Opened ${request.appLabel} with your prompt ready. Please review before tapping Send — confirm cheyamantara?"
        }
        return CrossAppResult(
            intentLabel = "DELEGATE_${request.appLabel.uppercase()}",
            spokenReply = reply,
            rawSummary = "pkg=${request.packageName} shared=$shared typedFallback=$typedFallback promptLen=${request.prompt.length}",
            awaitsConfirmation = true
        )
    }

    private fun launchPackage(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun appMissingReply(appLabel: String, language: VoiceLanguage): String = when (language) {
        VoiceLanguage.TELUGU -> "$appLabel యాప్ ఫోన్‌లో ఇన్‌స్టాల్ కాలేదు."
        VoiceLanguage.ENGLISH -> "$appLabel is not installed on this phone."
    }

    private fun readTopSnippet(): String {
        val popup = AccessibilityBridge.getActivePopupOptions(maxItems = 4)
        val raw = if (popup.isNotEmpty()) popup.joinToString(", ") else AccessibilityBridge.readCurrentScreenSummary().orEmpty()
        return raw.split('|', '\n', ',')
            .map { it.trim() }
            .filter { it.length in 3..45 }
            .filterNot { line ->
                val l = line.lowercase(Locale.ROOT)
                l.startsWith("search") || l == "back" || l == "home" || l == "menu" || l == "filters"
            }
            .distinct()
            .take(4)
            .joinToString(", ")
            .take(150)
    }

    private fun readShoppingSnippet(): String {
        val raw = AccessibilityBridge.readCurrentScreenSummary().orEmpty()
        val lines = raw.split('|', '\n', ',')
            .map { it.trim() }
            .filter { it.length in 3..48 }
        val priced = lines.filter { it.contains("₹") || it.lowercase(Locale.ROOT).contains("rs") }.distinct().take(4)
        val chosen = if (priced.isNotEmpty()) priced else lines.distinct().take(4)
        return chosen.joinToString(", ").take(160)
    }
}
