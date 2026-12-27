package com.example.service

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.model.AgentAction
import com.example.model.AgentActionType
import com.example.model.VoiceLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Structured multi-step Accessibility automation for daily food ordering (Swiggy/Zomato)
 * and ride booking (Rapido). Strictly pauses and asks for explicit voice confirmation
 * BEFORE placing any order, making a payment, or tapping "Book".
 */
object DailyTasksAutomation {
    private const val TAG = "DailyTasksAuto"

    const val PKG_SWIGGY = "in.swiggy.android"
    const val PKG_ZOMATO = "com.application.zomato"
    const val PKG_RAPIDO = "com.rapido.passenger"

    sealed interface DailyTaskRequest {
        data class OrderFood(
            val appLabel: String,
            val packageName: String,
            val item: String
        ) : DailyTaskRequest

        data class BookRide(
            val destination: String,
            val vehicleType: String
        ) : DailyTaskRequest
    }

    data class AutomationResult(
        val handled: Boolean,
        val intentLabel: String,
        val spokenReply: String,
        val rawSummary: String,
        val needsAccessibility: Boolean = false,
        val awaitsConfirmation: Boolean = false
    )

    private val FOOD_ACTION_WORDS = listOf(
        "order", "chudu", "choodu", "search", "find", "book", "get", "buy", "want", "food",
        "ఆర్డర్", "చూడు", "వెతుకు", "కావాలి", "పెట్టు", "బుక్"
    )

    private val RIDE_ACTION_WORDS = listOf(
        "book", "ride", "bike", "auto", "cab", "drop", "go", "velali", "vellali", "chudu", "fare",
        "బుక్", "బైక్", "ఆటో", "క్యాబ్", "రైడ్", "వెళ్ళాలి", "చూడు", "ధర"
    )

    fun parseRequest(rawInput: String): DailyTaskRequest? {
        val text = rawInput.trim()
        if (text.length < 4) return null
        val lower = text.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

        parseFoodOrder(text, lower)?.let { return it }
        parseRideBooking(text, lower)?.let { return it }
        return null
    }

    private fun parseFoodOrder(original: String, lower: String): DailyTaskRequest? {
        val isSwiggy = lower.contains("swiggy") || original.contains("స్విగ్గీ") || original.contains("స్విగ్గి")
        val isZomato = lower.contains("zomato") || original.contains("జొమాటో") || original.contains("జోమాటో")
        if (!isSwiggy && !isZomato) return null

        val hasFoodIntent = FOOD_ACTION_WORDS.any { lower.contains(it) || original.contains(it) }
        if (!hasFoodIntent) return null

        val appLabel = if (isSwiggy) "Swiggy" else "Zomato"
        val pkg = if (isSwiggy) PKG_SWIGGY else PKG_ZOMATO

        val item = extractFoodItem(original)
        if (item.length < 2) return null

        return DailyTaskRequest.OrderFood(
            appLabel = appLabel,
            packageName = pkg,
            item = item
        )
    }

    private fun extractFoodItem(original: String): String {
        var cleaned = original.trim()
        val patterns = listOf(
            Regex("""(?i)\b(?:in|on)\s+(?:swiggy|zomato)\b"""),
            Regex("""(?i)\b(?:swiggy|zomato)\s+lo\b"""),
            Regex("""(?:స్విగ్గీ|స్విగ్గి|జొమాటో|జోమాటో)\s*లో"""),
            Regex("""(?i)\b(?:swiggy|zomato)\b"""),
            Regex("""(?:స్విగ్గీ|స్విగ్గి|జొమాటో|జోమాటో)"""),
            Regex("""(?i)\b(?:please|can you|order|search|find|book|get|me|a|an|for|chudu|choodu|chey|cheyyi|cheyandi|pettu|kavali|kavala|food)\b"""),
            Regex("""(?:దయచేసి|ఆర్డర్|చెయ్|చేయ్|చేయండి|చూడు|వెతుకు|కావాలి|పెట్టు|బుక్|నాకు)""")
        )
        for (regex in patterns) {
            cleaned = cleaned.replace(regex, " ")
        }
        return cleaned
            .replace(Regex("[,.:;!?\"']+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun parseRideBooking(original: String, lower: String): DailyTaskRequest? {
        val isRapido = lower.contains("rapido") || original.contains("రాపిడో") || original.contains("ర్యాపిడో")
        if (!isRapido) return null

        val hasRideIntent = RIDE_ACTION_WORDS.any { lower.contains(it) || original.contains(it) }
        if (!hasRideIntent) return null

        val vehicleType = when {
            lower.contains("auto") || original.contains("ఆటో") -> "Auto"
            lower.contains("cab") || lower.contains("car") || original.contains("క్యాబ్") -> "Cab"
            else -> "Bike"
        }

        val destination = extractDestination(original)
        if (destination.length < 2) return null

        return DailyTaskRequest.BookRide(
            destination = destination,
            vehicleType = vehicleType
        )
    }

    private fun extractDestination(original: String): String {
        var cleaned = original.trim()
        val patterns = listOf(
            Regex("""(?i)\b(?:in|on)\s+rapido\b"""),
            Regex("""(?i)\brapido\s+lo\b"""),
            Regex("""(?:రాపిడో|ర్యాపిడో)\s*లో"""),
            Regex("""(?i)\brapido\b"""),
            Regex("""(?:రాపిడో|ర్యాపిడో)"""),
            Regex("""(?i)\b(?:please|can you|book|ride|bike|auto|cab|car|drop|me|to|ki|ku|varaku|chudu|choodu|chey|cheyyi|cheyandi|pettu|fare|price|rate)\b"""),
            Regex("""(?:దయచేసి|బుక్|బైక్|ఆటో|క్యాబ్|రైడ్|కి|కు|వరకు|చెయ్|చేయ్|చేయండి|చూడు|ధర|రేట్|వెళ్ళాలి)""")
        )
        for (regex in patterns) {
            cleaned = cleaned.replace(regex, " ")
        }
        return cleaned
            .replace(Regex("[,.:;!?\"']+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    suspend fun execute(
        context: Context,
        request: DailyTaskRequest,
        language: VoiceLanguage,
        onStepStart: (String) -> Unit = {}
    ): AutomationResult = withContext(Dispatchers.IO) {
        when (request) {
            is DailyTaskRequest.OrderFood -> executeFoodOrder(context, request, language, onStepStart)
            is DailyTaskRequest.BookRide -> executeRideBooking(context, request, language, onStepStart)
        }
    }

    private suspend fun executeFoodOrder(
        context: Context,
        request: DailyTaskRequest.OrderFood,
        language: VoiceLanguage,
        onStepStart: (String) -> Unit
    ): AutomationResult {
        if (!AccessibilityBridge.isConnected.value &&
            !AccessibilityBridge.isServiceEnabledInSettings(context)
        ) {
            AppPermissionsHelper.openAccessibilitySettings(context)
            return AutomationResult(
                handled = true,
                intentLabel = "ORDER_FOOD (${request.appLabel})",
                spokenReply = AppPermissionsHelper.accessibilityMissingSpeech(language),
                rawSummary = "Accessibility service disabled",
                needsAccessibility = true
            )
        }

        onStepStart("Opening ${request.appLabel}…")
        val launchIntent = context.packageManager.getLaunchIntentForPackage(request.packageName)
            ?: return AutomationResult(
                handled = true,
                intentLabel = "ORDER_FOOD (${request.appLabel})",
                spokenReply = when (language) {
                    VoiceLanguage.TELUGU -> "${request.appLabel} యాప్ ఫోన్‌లో ఇన్‌స్టాల్ కాలేదు."
                    VoiceLanguage.ENGLISH -> "${request.appLabel} is not installed on this phone."
                },
                rawSummary = "Package not installed: ${request.packageName}"
            )

        val launched = runCatching {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)

        if (!launched) {
            return AutomationResult(
                handled = true,
                intentLabel = "ORDER_FOOD (${request.appLabel})",
                spokenReply = when (language) {
                    VoiceLanguage.TELUGU -> "${request.appLabel} ఓపెన్ చేయలేకపోయాను."
                    VoiceLanguage.ENGLISH -> "Couldn't open ${request.appLabel} right now."
                },
                rawSummary = "Launch failed for ${request.packageName}"
            )
        }

        val startedAt = System.currentTimeMillis()
        AccessibilityBridge.awaitPackageOrScreenChange(
            expectedPackage = request.packageName,
            previousPackage = null,
            afterTimestampMs = startedAt,
            timeoutMs = 2_800L
        )
        delay(650L)

        onStepStart("Searching \"${request.item}\" in ${request.appLabel}…")
        // Dismiss harmless promotional/location popups first if present.
        AccessibilityBridge.dismissCommonPopup()
        delay(200L)

        // Tap search bar / search icon using multiple exact UI hints.
        val searchLabels = listOf(
            "Search for",
            "Search",
            "Search restaurants",
            "Search dishes",
            "What's on your mind",
            "Biryani",
            "Find"
        )
        var clickedSearch = AccessibilityBridge.clickSearchIcon() != null
        if (!clickedSearch) {
            for (label in searchLabels) {
                val res = AccessibilityBridge.executeAction(
                    context,
                    AgentAction(AgentActionType.CLICK_TEXT, target = label, description = "Tap search")
                )
                if (res.succeeded) {
                    clickedSearch = true
                    break
                }
            }
        }
        delay(450L)

        // Type & submit the requested food item into the active search box.
        val typed = AccessibilityBridge.executeAction(
            context,
            AgentAction(AgentActionType.SUBMIT_TEXT, target = request.item, description = "Search ${request.item}")
        )
        Log.d(TAG, "Food search clicked=$clickedSearch typed=${typed.succeeded} app=${request.appLabel}")
        delay(1_100L)

        val optionsSnippet = readTopOptionsSnippet()
        val spoken = when {
            !typed.succeeded -> when (language) {
                VoiceLanguage.TELUGU -> "${request.appLabel} ఓపెన్ చేశాను. దయచేసి సెర్చ్ బార్‌పై నొక్కి ${request.item} చూడండి; ఆర్డర్ చేసే ముందు నన్ను కన్ఫర్మ్ చేయమని చెప్పండి."
                VoiceLanguage.ENGLISH -> "Opened ${request.appLabel}. I couldn't focus the search box automatically — please tap Search for ${request.item}. I'll pause before placing any order."
            }
            optionsSnippet.isNotBlank() -> when (language) {
                VoiceLanguage.TELUGU -> "${request.appLabel}‌లో ${request.item} ఆప్షన్లు కనిపిస్తున్నాయి: $optionsSnippet. ఆర్డర్ పెట్టే ముందు ఏది కావాలో కన్ఫర్మ్ చేయండి."
                VoiceLanguage.ENGLISH -> "Found ${request.item} options on ${request.appLabel}: $optionsSnippet. Which one should I select? Please confirm before I place the order."
            }
            else -> when (language) {
                VoiceLanguage.TELUGU -> "${request.appLabel}‌లో ${request.item} సెర్చ్ చేశాను. ఆప్షన్లు స్క్రీన్‌పై ఉన్నాయి — ఆర్డర్ పెట్టే ముందు నన్ను కన్ఫర్మ్ చేయండి."
                VoiceLanguage.ENGLISH -> "Searched ${request.item} on ${request.appLabel}. Check the options on screen — I will wait for your confirmation before placing the order."
            }
        }

        return AutomationResult(
            handled = true,
            intentLabel = "ORDER_FOOD (${request.appLabel})",
            spokenReply = spoken,
            rawSummary = "package=${request.packageName}, item=${request.item}, clickedSearch=$clickedSearch, typed=${typed.succeeded}, options=$optionsSnippet",
            awaitsConfirmation = true
        )
    }

    private suspend fun executeRideBooking(
        context: Context,
        request: DailyTaskRequest.BookRide,
        language: VoiceLanguage,
        onStepStart: (String) -> Unit
    ): AutomationResult {
        if (!AccessibilityBridge.isConnected.value &&
            !AccessibilityBridge.isServiceEnabledInSettings(context)
        ) {
            AppPermissionsHelper.openAccessibilitySettings(context)
            return AutomationResult(
                handled = true,
                intentLabel = "BOOK_RIDE (Rapido)",
                spokenReply = AppPermissionsHelper.accessibilityMissingSpeech(language),
                rawSummary = "Accessibility service disabled",
                needsAccessibility = true
            )
        }

        onStepStart("Opening Rapido…")
        val launchIntent = context.packageManager.getLaunchIntentForPackage(PKG_RAPIDO)
            ?: return AutomationResult(
                handled = true,
                intentLabel = "BOOK_RIDE (Rapido)",
                spokenReply = when (language) {
                    VoiceLanguage.TELUGU -> "రాపిడో యాప్ ఫోన్‌లో ఇన్‌స్టాల్ కాలేదు."
                    VoiceLanguage.ENGLISH -> "Rapido is not installed on this phone."
                },
                rawSummary = "Package not installed: $PKG_RAPIDO"
            )

        val launched = runCatching {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)

        if (!launched) {
            return AutomationResult(
                handled = true,
                intentLabel = "BOOK_RIDE (Rapido)",
                spokenReply = when (language) {
                    VoiceLanguage.TELUGU -> "రాపిడో ఓపెన్ చేయలేకపోయాను."
                    VoiceLanguage.ENGLISH -> "Couldn't open Rapido right now."
                },
                rawSummary = "Launch failed for $PKG_RAPIDO"
            )
        }

        val startedAt = System.currentTimeMillis()
        AccessibilityBridge.awaitPackageOrScreenChange(
            expectedPackage = PKG_RAPIDO,
            previousPackage = null,
            afterTimestampMs = startedAt,
            timeoutMs = 2_800L
        )
        delay(650L)

        onStepStart("Entering destination \"${request.destination}\"…")
        AccessibilityBridge.dismissCommonPopup()
        delay(200L)

        val dropPrompts = listOf(
            "Where are you going",
            "Enter drop location",
            "Drop location",
            "Destination",
            "Search destination",
            "Where to"
        )
        var clickedDrop = false
        for (prompt in dropPrompts) {
            val res = AccessibilityBridge.executeAction(
                context,
                AgentAction(AgentActionType.CLICK_TEXT, target = prompt, description = "Tap destination")
            )
            if (res.succeeded) {
                clickedDrop = true
                break
            }
        }
        if (!clickedDrop) {
            clickedDrop = AccessibilityBridge.clickSearchIcon() != null
        }
        delay(450L)

        val typed = AccessibilityBridge.executeAction(
            context,
            AgentAction(AgentActionType.SUBMIT_TEXT, target = request.destination, description = "Enter destination")
        )
        Log.d(TAG, "Rapido drop clicked=$clickedDrop typed=${typed.succeeded} dest=${request.destination}")
        delay(1_100L)

        // Try selecting the requested vehicle type only if it's a fare-preview option (never tap "Book"!).
        val fareSnippet = readRideOptionsSnippet()
        val spoken = when {
            !typed.succeeded -> when (language) {
                VoiceLanguage.TELUGU -> "రాపిడో ఓపెన్ చేశాను. దయచేసి ${request.destination} ఎంటర్ చేయండి. బుక్ బటన్ నొక్కే ముందు నేను మీ కన్ఫర్మేషన్ అడుగుతాను."
                VoiceLanguage.ENGLISH -> "Opened Rapido. I couldn't focus the destination box automatically — please enter ${request.destination}. I'll pause before tapping Book."
            }
            fareSnippet.isNotBlank() -> when (language) {
                VoiceLanguage.TELUGU -> "రాపిడోలో ${request.destination} కోసం ${request.vehicleType} మరియు ఆప్షన్లు కనిపిస్తున్నాయి: $fareSnippet. బుక్ చేసే ముందు దయచేసి కన్ఫర్మ్ చేయండి."
                VoiceLanguage.ENGLISH -> "On Rapido for ${request.destination} (${request.vehicleType}), I see: $fareSnippet. Please confirm before I tap Book."
            }
            else -> when (language) {
                VoiceLanguage.TELUGU -> "రాపిడోలో ${request.destination} ఎంటర్ చేశాను. ఫేర్ మరియు ${request.vehicleType} ఆప్షన్లు స్క్రీన్‌పై ఉన్నాయి — బుక్ చేసే ముందు కన్ఫర్మ్ చేయండి."
                VoiceLanguage.ENGLISH -> "Entered ${request.destination} in Rapido. Review the ${request.vehicleType}, Auto, and Cab fares on screen — I will wait for your confirmation before tapping Book."
            }
        }

        return AutomationResult(
            handled = true,
            intentLabel = "BOOK_RIDE (Rapido ${request.vehicleType})",
            spokenReply = spoken,
            rawSummary = "package=$PKG_RAPIDO, dest=${request.destination}, vehicle=${request.vehicleType}, clickedDrop=$clickedDrop, typed=${typed.succeeded}, options=$fareSnippet",
            awaitsConfirmation = true
        )
    }

    private fun readTopOptionsSnippet(): String {
        val popup = AccessibilityBridge.getActivePopupOptions(maxItems = 4)
        val rawText = if (popup.isNotEmpty()) {
            popup.joinToString(", ")
        } else {
            AccessibilityBridge.readCurrentScreenSummary().orEmpty()
        }
        return rawText
            .split('|', '\n', ',')
            .map { it.trim() }
            .filter { it.length in 3..45 }
            .filterNot { line ->
                val l = line.lowercase(Locale.ROOT)
                l.startsWith("search") || l == "back" || l == "home" || l == "cart" || l == "menu" || l == "filters"
            }
            .distinct()
            .take(4)
            .joinToString(", ")
            .take(150)
    }

    private fun readRideOptionsSnippet(): String {
        val rawText = AccessibilityBridge.readCurrentScreenSummary().orEmpty()
        val lines = rawText
            .split('|', '\n', ',')
            .map { it.trim() }
            .filter { it.length in 2..40 }

        val prioritized = lines.filter { line ->
            val l = line.lowercase(Locale.ROOT)
            l.contains("bike") || l.contains("auto") || l.contains("cab") ||
                l.contains("₹") || l.contains("rs") || l.contains("min")
        }.distinct().take(4)

        val picked = if (prioritized.isNotEmpty()) prioritized else lines.distinct().take(3)
        return picked.joinToString(", ").take(150)
    }
}
