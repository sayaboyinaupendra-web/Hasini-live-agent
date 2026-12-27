package com.example.ai

import android.content.Context
import com.example.data.GeminiDiagnosticsLog
import com.example.data.PersonalMemoryStore
import com.example.data.RoutinesStore
import com.example.data.RoutineStepKind
import com.example.data.SmartNotesExpensesStore
import com.example.data.VoiceRoutine
import com.example.model.AgentAction
import com.example.model.AgentActionType
import com.example.model.AiEnginePreference
import com.example.model.CommandSource
import com.example.model.ParsedCommandPlan
import com.example.model.VoiceLanguage
import com.example.service.AccessibilityBridge
import com.example.service.MessageInboxStore
import com.example.service.SmartClipboardStore
import com.example.service.SystemControlManager
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

data class ScreenSummaryResult(
    val reply: String,
    val succeeded: Boolean,
    val modelUsed: String? = null,
    val source: CommandSource = CommandSource.GROQ
)

/**
 * Shared 0ms command router for the 6 VoiceAgent power features, invoked by both
 * [com.example.service.WakeWordService] and [com.example.ui.VoiceAgentViewModel].
 */
object PowerCommandRouter {

    /**
     * Attempts to match offline local power-feature commands (WhatsApp/SMS read & reply,
     * routines/macros, notes & expense logger, and instant ringer/DND/system controls).
     * Returns null if the utterance should continue to general routing / AI.
     */
    fun tryMatchLocalPlan(
        context: Context,
        rawTranscript: String,
        language: VoiceLanguage
    ): ParsedCommandPlan? {
        val text = rawTranscript.trim()
        if (text.length < 2) return null
        val lower = normalize(text)

        // 0. Proactive Morning Briefing (0ms offline)
        if (isMorningBriefingRequest(lower)) {
            return buildMorningBriefingPlan(context, language)
        }

        // 0b. Camera Vision Assistant ("What is this?" / "Read this bill" / "Idi enti chudu")
        if (isCameraVisionRequest(lower)) {
            val reply = when (language) {
                VoiceLanguage.TELUGU -> "కెమెరా తెరుస్తున్నాను, ఫోటో తీసి చూసి చెబుతాను."
                VoiceLanguage.ENGLISH -> "Opening the camera to inspect what's in front of you."
            }
            return localPlan(
                intent = "Camera Vision Assistant",
                language = language,
                reply = reply,
                actions = listOf(
                    AgentAction(
                        type = AgentActionType.DESCRIBE_CAMERA_VIEW,
                        target = text,
                        delayMs = 0,
                        description = reply
                    )
                ),
                modelUsed = "camera-vision"
            )
        }

        // 1. WhatsApp / SMS Reply ("reply <message>")
        matchReplyMessage(text, lower)?.let { replyBody ->
            val target = "${language.code}||$replyBody"
            val confirmText = when (language) {
                VoiceLanguage.TELUGU -> "రిప్లై పంపడానికి సిద్ధంగా ఉన్నాను: $replyBody"
                VoiceLanguage.ENGLISH -> "Ready to reply: $replyBody"
            }
            return localPlan(
                intent = "Reply to latest message",
                language = language,
                reply = confirmText,
                actions = listOf(
                    AgentAction(
                        type = AgentActionType.REPLY_NOTIFICATION,
                        target = target,
                        delayMs = 0,
                        description = "Reply: ${replyBody.take(32)}"
                    )
                ),
                modelUsed = "local-notif-reply"
            )
        }

        // 2. WhatsApp / SMS Auto-Read
        if (isReadMessagesRequest(lower)) {
            return localPlan(
                intent = "Read recent WhatsApp/SMS messages",
                language = language,
                reply = "",
                actions = listOf(
                    AgentAction(
                        type = AgentActionType.READ_NOTIFICATIONS,
                        target = language.code,
                        delayMs = 0,
                        description = "Read unread WhatsApp/SMS"
                    )
                ),
                modelUsed = "local-notif-reader"
            )
        }

        // 3. Built-in & custom multi-step routines (Night mode, Driving mode, user macros)
        val routine = RoutinesStore.getInstance(context).matchRoutine(text)
        if (routine != null) {
            return buildRoutinePlan(routine, language)
        }

        // 4. Smart Notes & Expense Logger (queries first so "today expenses" never logs)
        matchExpenseQuery(lower)?.let { isMonth ->
            val store = SmartNotesExpensesStore.getInstance(context)
            val total = if (isMonth) store.monthExpensesTotal() else store.todayExpensesTotal()
            val formatted = formatRupees(total)
            val reply = when (language) {
                VoiceLanguage.TELUGU -> if (isMonth) {
                    if (total <= 0.0) "ఈ నెలలో ఇంకా ఖర్చులు ఏవీ నమోదు కాలేదు."
                    else "ఈ నెల మీ మొత్తం ఖర్చు $formatted రూపాయలు."
                } else {
                    if (total <= 0.0) "ఈరోజు ఇంకా ఖర్చులు ఏవీ నమోదు కాలేదు."
                    else "ఈరోజు మీ మొత్తం ఖర్చు $formatted రూపాయలు."
                }
                VoiceLanguage.ENGLISH -> if (isMonth) {
                    if (total <= 0.0) "You haven't logged any expenses this month yet."
                    else "Your total expenses this month are $formatted rupees."
                } else {
                    if (total <= 0.0) "You haven't logged any expenses today yet."
                    else "Your total expenses today are $formatted rupees."
                }
            }
            return localPlan(
                intent = if (isMonth) "Monthly expense total" else "Today's expense total",
                language = language,
                reply = reply,
                actions = listOf(
                    AgentAction(
                        type = AgentActionType.QUERY_EXPENSES,
                        target = if (isMonth) "month" else "today",
                        delayMs = 0,
                        description = reply
                    )
                ),
                modelUsed = "local-expenses"
            )
        }

        if (isReadNotesRequest(lower)) {
            val notes = SmartNotesExpensesStore.getInstance(context).recentNotes(limit = 5)
            val reply = if (notes.isEmpty()) {
                when (language) {
                    VoiceLanguage.TELUGU -> "ఇంకా నోట్స్ ఏవీ సేవ్ చేయబడలేదు."
                    VoiceLanguage.ENGLISH -> "You don't have any saved notes yet."
                }
            } else {
                val joined = notes.joinToString(". ") { it.description.take(90) }
                when (language) {
                    VoiceLanguage.TELUGU -> "మీ చివరి ${notes.size} నోట్స్: $joined."
                    VoiceLanguage.ENGLISH -> "Your latest ${notes.size} ${if (notes.size == 1) "note" else "notes"}: $joined."
                }
            }
            return localPlan(
                intent = "Read saved notes",
                language = language,
                reply = reply,
                actions = listOf(
                    AgentAction(
                        type = AgentActionType.READ_NOTES,
                        target = notes.size.toString(),
                        delayMs = 0,
                        description = reply
                    )
                ),
                modelUsed = "local-notes"
            )
        }

        matchAddExpense(text, lower)?.let { (amount, desc) ->
            val category = SmartNotesExpensesStore.inferCategory(desc)
            SmartNotesExpensesStore.getInstance(context).addExpense(
                amount = amount,
                category = category,
                description = desc
            )
            val amtLabel = formatRupees(amount)
            val reply = when (language) {
                VoiceLanguage.TELUGU -> "$desc కోసం $amtLabel రూపాయలు ($category) సేవ్ చేశాను."
                VoiceLanguage.ENGLISH -> "Saved expense: $amtLabel rupees for $desc under $category."
            }
            return localPlan(
                intent = "Log expense: $desc $amtLabel",
                language = language,
                reply = reply,
                actions = listOf(
                    AgentAction(
                        type = AgentActionType.ADD_EXPENSE,
                        target = "$desc:$amtLabel",
                        delayMs = 0,
                        description = reply
                    )
                ),
                modelUsed = "local-expenses"
            )
        }

        matchAddNote(text)?.let { noteBody ->
            SmartNotesExpensesStore.getInstance(context).addNote(noteBody)
            val reply = when (language) {
                VoiceLanguage.TELUGU -> "నోట్ సేవ్ చేశాను: $noteBody"
                VoiceLanguage.ENGLISH -> "Saved note: $noteBody"
            }
            return localPlan(
                intent = "Save local note",
                language = language,
                reply = reply,
                actions = listOf(
                    AgentAction(
                        type = AgentActionType.READ_NOTES,
                        target = noteBody,
                        delayMs = 0,
                        description = reply
                    )
                ),
                modelUsed = "local-notes"
            )
        }

        // 4b. Personal Long-Term Memory ("Remember this" / read all / direct recall)
        matchSaveMemoryFact(text, lower)?.let { fact ->
            PersonalMemoryStore.getInstance(context).addFact(fact)
            val reply = when (language) {
                VoiceLanguage.TELUGU -> "గుర్తుపెట్టుకున్నాను: $fact"
                VoiceLanguage.ENGLISH -> "Got it, I'll remember: $fact"
            }
            return localPlan(
                intent = "Remember personal fact",
                language = language,
                reply = reply,
                actions = listOf(
                    AgentAction(
                        type = AgentActionType.SPEAK_ONLY,
                        target = fact,
                        delayMs = 0,
                        description = reply
                    )
                ),
                modelUsed = "local-memory"
            )
        }

        if (isReadMemoryRequest(lower)) {
            val facts = PersonalMemoryStore.getInstance(context).getAll().take(5)
            val reply = if (facts.isEmpty()) {
                when (language) {
                    VoiceLanguage.TELUGU -> "నేను ఇంకా ఏ వ్యక్తిగత విషయాలను గుర్తుపెట్టుకోలేదు."
                    VoiceLanguage.ENGLISH -> "I don't have any saved personal memories yet."
                }
            } else {
                val joined = facts.joinToString(". ") { it.text.take(90) }
                when (language) {
                    VoiceLanguage.TELUGU -> "నేను గుర్తుపెట్టుకున్న ${facts.size} విషయాలు: $joined."
                    VoiceLanguage.ENGLISH -> "Here are my latest ${facts.size} saved memories: $joined."
                }
            }
            return localPlan(
                intent = "Read saved personal memories",
                language = language,
                reply = reply,
                actions = listOf(
                    AgentAction(
                        type = AgentActionType.SPEAK_ONLY,
                        target = facts.size.toString(),
                        delayMs = 0,
                        description = reply
                    )
                ),
                modelUsed = "local-memory"
            )
        }

        // 4c. Smart Clipboard History (read / paste last copied snippet)
        if (isReadClipboardRequest(lower)) {
            val latest = SmartClipboardStore.getLatest(context, captureIfEnabled = true)
            val reply = if (latest.isNullOrBlank()) {
                if (!SmartClipboardStore.helperEnabled.value) {
                    when (language) {
                        VoiceLanguage.TELUGU -> "క్లిప్‌బోర్డ్ చదవడానికి సెట్టింగ్స్‌లో స్మార్ట్ క్లిప్‌బోర్డ్ హెల్పర్ ఆన్ చేయండి లేదా టెక్స్ట్ కాపీ చేసి క్యాప్చర్ నొక్కండి."
                        VoiceLanguage.ENGLISH -> "Your clipboard history is empty. Enable Smart Clipboard Helper in Settings or tap Capture Clipboard."
                    }
                } else {
                    when (language) {
                        VoiceLanguage.TELUGU -> "క్లిప్‌బోర్డ్‌లో కాపీ చేసిన టెక్స్ట్ ఏదీ దొరకలేదు."
                        VoiceLanguage.ENGLISH -> "Your clipboard appears to be empty."
                    }
                }
            } else {
                val spoken = latest.replace(Regex("\\s+"), " ").take(260)
                when (language) {
                    VoiceLanguage.TELUGU -> "మీ చివరి క్లిప్‌బోర్డ్ టెక్స్ట్: $spoken"
                    VoiceLanguage.ENGLISH -> "Your last copied text is: $spoken"
                }
            }
            return localPlan(
                intent = "Read clipboard",
                language = language,
                reply = reply,
                actions = listOf(
                    AgentAction(
                        type = AgentActionType.SPEAK_ONLY,
                        target = latest.orEmpty().take(120),
                        delayMs = 0,
                        description = "Read clipboard"
                    )
                ),
                modelUsed = "local-clipboard"
            )
        }

        if (isPasteClipboardRequest(lower)) {
            val latest = SmartClipboardStore.getLatest(context, captureIfEnabled = true)
            if (latest.isNullOrBlank()) {
                val emptyMsg = when (language) {
                    VoiceLanguage.TELUGU -> "పేస్ట్ చేయడానికి క్లిప్‌బోర్డ్‌లో టెక్స్ట్ ఏదీ లేదు."
                    VoiceLanguage.ENGLISH -> "There is no copied text to paste yet. Enable Smart Clipboard Helper or capture a snippet in Settings."
                }
                return localPlan(
                    intent = "Paste clipboard (empty)",
                    language = language,
                    reply = emptyMsg,
                    actions = listOf(AgentAction(AgentActionType.SPEAK_ONLY, description = emptyMsg)),
                    modelUsed = "local-clipboard"
                )
            }
            val reply = when (language) {
                VoiceLanguage.TELUGU -> "మీ చివరి కాపీ చేసిన టెక్స్ట్ పేస్ట్ చేస్తున్నాను."
                VoiceLanguage.ENGLISH -> "Pasting your last copied text."
            }
            return localPlan(
                intent = "Paste last copied text",
                language = language,
                reply = reply,
                actions = listOf(
                    AgentAction(
                        type = AgentActionType.TYPE_TEXT,
                        target = latest,
                        delayMs = 0,
                        description = "Paste: ${latest.take(36)}"
                    )
                ),
                modelUsed = "local-clipboard"
            )
        }

        // 5. Instant Local System Controls (0ms offline: DND, ringer mode, ring volume)
        matchInstantSystemControl(lower, language)?.let { return it }

        // 6. Direct offline recall from Personal Long-Term Memory (0ms if exact/strong match)
        PersonalMemoryStore.getInstance(context).findDirectOfflineRecall(text)?.let { match ->
            val reply = when (language) {
                VoiceLanguage.TELUGU -> "మీరు గుర్తుపెట్టుకోమన్నది: ${match.text}"
                VoiceLanguage.ENGLISH -> "From your memory: ${match.text}"
            }
            return localPlan(
                intent = "Recall personal memory",
                language = language,
                reply = reply,
                actions = listOf(
                    AgentAction(
                        type = AgentActionType.SPEAK_ONLY,
                        target = match.text,
                        delayMs = 0,
                        description = reply
                    )
                ),
                modelUsed = "local-memory"
            )
        }

        return null
    }

    fun isScreenSummarizeRequest(rawTranscript: String): Boolean {
        val lower = normalize(rawTranscript)
        return containsAny(
            lower,
            "summarize this screen",
            "summarise this screen",
            "summarize screen",
            "summarise screen",
            "screen summary",
            "what is on my screen",
            "what is on this screen",
            "what's on my screen",
            "what's on this screen",
            "ee screen meeda em undi",
            "ee screen lo em undi",
            "ee screen ni telugu lo cheppu",
            "ee screen gurinchi cheppu",
            "screen meeda em undi",
            "screen ni summarize",
            "ఈ స్క్రీన్ మీద ఏముంది",
            "ఈ స్క్రీన్ లో ఏముంది",
            "ఈ స్క్రీన్ సారాంశం",
            "స్క్రీన్ చదువు",
            "ఈ స్క్రీన్ తెలుగులో చెప్పు",
            "इस स्क्रीन पर क्या है",
            "स्क्रीन सारांश",
            "स्क्रीन को संक्षेप"
        )
    }

    suspend fun summarizeCurrentScreen(
        context: Context,
        rawTranscript: String,
        commandExecutor: VoiceCommandExecutor,
        preferredLanguage: VoiceLanguage,
        preferredEngine: AiEnginePreference
    ): ScreenSummaryResult {
        val screenText = AccessibilityBridge.readCurrentScreenSummary()?.trim().orEmpty()
        if (screenText.isBlank()) {
            val isConnected = AccessibilityBridge.isConnected.value
            val msg = if (!isConnected) {
                when (preferredLanguage) {
                    VoiceLanguage.TELUGU -> "స్క్రీన్ చదవడానికి సెట్టింగ్స్‌లో వాయిస్ ఏజెంట్ యాక్సెసిబిలిటీ కంట్రోల్ ఆన్ చేయండి."
                    VoiceLanguage.ENGLISH -> "Please enable VoiceAgent Accessibility Control in Settings to summarize your screen."
                }
            } else {
                when (preferredLanguage) {
                    VoiceLanguage.TELUGU -> "ఈ స్క్రీన్‌పై చదవగలిగే టెక్స్ట్ ఏదీ దొరకలేదు."
                    VoiceLanguage.ENGLISH -> "I couldn't find readable text on this screen."
                }
            }
            return ScreenSummaryResult(reply = msg, succeeded = false)
        }

        val lower = normalize(rawTranscript)
        val targetLang = when {
            lower.contains("telugu") || lower.contains("తెలుగు") -> VoiceLanguage.TELUGU
            lower.contains("english") -> VoiceLanguage.ENGLISH
            else -> preferredLanguage
        }
        val langName = when (targetLang) {
            VoiceLanguage.TELUGU -> "natural Telugu (Telugu script)"
            VoiceLanguage.ENGLISH -> "simple English"
        }

        val clipped = screenText.replace(Regex("\\s+"), " ").take(2200)
        val prompt = """
            Summarize the visible mobile screen text below in ONLY 2 to 3 short spoken sentences in $langName.
            Be clear, direct, and skip button noise or technical symbols.
            Screen text:
            $clipped
        """.trimIndent()

        return try {
            val (reply, modelUsed, source) = commandExecutor.answerQuestionWithRouting(
                question = prompt,
                preferredLanguage = targetLang,
                preferredEngine = preferredEngine,
                recentTurns = emptyList(),
                allowWebSearch = false
            )
            ScreenSummaryResult(
                reply = reply.trim(),
                succeeded = reply.isNotBlank(),
                modelUsed = modelUsed,
                source = source
            )
        } catch (e: GeminiApiException) {
            GeminiDiagnosticsLog.recordFailure("Screen Summarizer", e.httpCode, e.technicalDetail)
            ScreenSummaryResult(
                reply = e.message ?: GeminiCommandParser.friendlyUnavailableMessage(targetLang, e.httpCode),
                succeeded = false
            )
        } catch (e: Exception) {
            val detail = e.localizedMessage ?: "Screen summary failed"
            GeminiDiagnosticsLog.recordFailure("Screen Summarizer", null, detail)
            ScreenSummaryResult(
                reply = GeminiCommandParser.friendlyUnavailableMessage(targetLang, null),
                succeeded = false
            )
        }
    }

    fun isClipboardSummarizeRequest(rawTranscript: String): Boolean {
        val lower = normalize(rawTranscript)
        return containsAny(
            lower,
            "summarize what i copied",
            "summarise what i copied",
            "summarize clipboard",
            "summarise clipboard",
            "summarize my clipboard",
            "summarise my clipboard",
            "clipboard summary",
            "copy chesinadi summarize",
            "copy chesindi summarize",
            "కాపీ చేసినది సారాంశం",
            "క్లిప్‌బోర్డ్ సారాంశం",
            "कॉपी किया हुआ संक्षेप",
            "क्लिपबोर्ड सारांश"
        )
    }

    suspend fun summarizeClipboard(
        context: Context,
        commandExecutor: VoiceCommandExecutor,
        preferredLanguage: VoiceLanguage,
        preferredEngine: AiEnginePreference
    ): ScreenSummaryResult {
        val copied = SmartClipboardStore.getLatest(context, captureIfEnabled = true)?.trim().orEmpty()
        if (copied.isBlank()) {
            val msg = if (!SmartClipboardStore.helperEnabled.value) {
                when (preferredLanguage) {
                    VoiceLanguage.TELUGU -> "క్లిప్‌బోర్డ్ సారాంశం కోసం సెట్టింగ్స్‌లో స్మార్ట్ క్లిప్‌బోర్డ్ హెల్పర్ ఆన్ చేయండి లేదా టెక్స్ట్ క్యాప్చర్ చేయండి."
                    VoiceLanguage.ENGLISH -> "No clipboard snippet found. Enable Smart Clipboard Helper or tap Capture Clipboard in Settings."
                }
            } else {
                when (preferredLanguage) {
                    VoiceLanguage.TELUGU -> "క్లిప్‌బోర్డ్‌లో కాపీ చేసిన టెక్స్ట్ ఏదీ లేదు."
                    VoiceLanguage.ENGLISH -> "There is no copied text in your clipboard to summarize."
                }
            }
            return ScreenSummaryResult(reply = msg, succeeded = false, source = CommandSource.QUICK)
        }

        val langName = when (preferredLanguage) {
            VoiceLanguage.TELUGU -> "natural Telugu (Telugu script)"
            VoiceLanguage.ENGLISH -> "simple English"
        }
        val clipped = copied.replace(Regex("\\s+"), " ").take(2000)
        val prompt = """
            Summarize the copied clipboard text below in ONLY 2 to 3 concise spoken sentences in $langName.
            Clipboard text:
            $clipped
        """.trimIndent()

        return try {
            val (reply, modelUsed, source) = commandExecutor.answerQuestionWithRouting(
                question = prompt,
                preferredLanguage = preferredLanguage,
                preferredEngine = preferredEngine,
                recentTurns = emptyList(),
                allowWebSearch = false
            )
            ScreenSummaryResult(
                reply = reply.trim(),
                succeeded = reply.isNotBlank(),
                modelUsed = modelUsed,
                source = source
            )
        } catch (e: GeminiApiException) {
            GeminiDiagnosticsLog.recordFailure("Clipboard Summarizer", e.httpCode, e.technicalDetail)
            ScreenSummaryResult(
                reply = e.message ?: GeminiCommandParser.friendlyUnavailableMessage(preferredLanguage, e.httpCode),
                succeeded = false
            )
        } catch (e: Exception) {
            val detail = e.localizedMessage ?: "Clipboard summary failed"
            GeminiDiagnosticsLog.recordFailure("Clipboard Summarizer", null, detail)
            ScreenSummaryResult(
                reply = GeminiCommandParser.friendlyUnavailableMessage(preferredLanguage, null),
                succeeded = false
            )
        }
    }

    fun buildRoutinePlan(routine: VoiceRoutine, language: VoiceLanguage): ParsedCommandPlan {
        val actions = routine.steps.mapNotNull { step ->
            when (step.kind) {
                RoutineStepKind.BRIGHTNESS -> AgentAction(
                    AgentActionType.SET_BRIGHTNESS,
                    target = step.target.ifBlank { "50" },
                    delayMs = 200,
                    description = step.shortLabel()
                )
                RoutineStepKind.MEDIA_VOLUME -> AgentAction(
                    AgentActionType.SET_VOLUME,
                    target = step.target.ifBlank { "50" },
                    delayMs = 150,
                    description = step.shortLabel()
                )
                RoutineStepKind.RING_VOLUME -> AgentAction(
                    AgentActionType.SET_RING_VOLUME,
                    target = step.target.ifBlank { "50" },
                    delayMs = 150,
                    description = step.shortLabel()
                )
                RoutineStepKind.RINGER_MODE -> AgentAction(
                    AgentActionType.SET_RINGER_MODE,
                    target = step.target.ifBlank { "normal" },
                    delayMs = 150,
                    description = step.shortLabel()
                )
                RoutineStepKind.DND -> AgentAction(
                    AgentActionType.TOGGLE_DND,
                    target = step.target.ifBlank { "on" },
                    delayMs = 150,
                    description = step.shortLabel()
                )
                RoutineStepKind.OPEN_APP -> AgentAction(
                    AgentActionType.OPEN_APP,
                    target = step.target,
                    delayMs = 250,
                    description = step.shortLabel()
                )
                RoutineStepKind.FLASHLIGHT -> AgentAction(
                    AgentActionType.TOGGLE_FLASHLIGHT,
                    target = step.target.ifBlank { "toggle" },
                    delayMs = 150,
                    description = step.shortLabel()
                )
                RoutineStepKind.OPEN_SETTING -> AgentAction(
                    AgentActionType.OPEN_SETTING,
                    target = step.target,
                    delayMs = 200,
                    description = step.shortLabel()
                )
                RoutineStepKind.SET_ALARM -> AgentAction(
                    AgentActionType.SET_ALARM,
                    target = step.target.ifBlank { "7:00 AM" },
                    delayMs = 200,
                    description = step.shortLabel()
                )
                RoutineStepKind.SPEAK -> AgentAction(
                    AgentActionType.SPEAK_ONLY,
                    target = step.target,
                    delayMs = 0,
                    description = step.target
                )
            }
        }

        val reply = when {
            routine.id == RoutinesStore.ID_NIGHT_MODE -> when (language) {
                VoiceLanguage.TELUGU -> "నైట్ మోడ్ ఆన్ చేశాను. బ్రైట్‌నెస్ తగ్గించి, సౌండ్ తక్కువ చేశాను. ఉదయం అలారం పెట్టాలా?"
                VoiceLanguage.ENGLISH -> "Night mode is on. Lowered brightness and volume, and enabled quiet settings. Would you like a morning alarm?"
            }
            routine.id == RoutinesStore.ID_DRIVING_MODE -> when (language) {
                VoiceLanguage.TELUGU -> "డ్రైవింగ్ మోడ్ రెడీ. గూగుల్ మ్యాప్స్ తెరిచి మీడియా వాల్యూమ్ ఫుల్ చేశాను. సేఫ్ డ్రైవ్!"
                VoiceLanguage.ENGLISH -> "Driving mode ready. Media volume is at 100 percent and Google Maps is open. Drive safely!"
            }
            else -> when (language) {
                VoiceLanguage.TELUGU -> "${routine.name} రొటీన్ రన్ చేశాను."
                VoiceLanguage.ENGLISH -> "Ran routine ${routine.name}."
            }
        }

        return localPlan(
            intent = "Routine: ${routine.name}",
            language = language,
            reply = reply,
            actions = actions.ifEmpty {
                listOf(AgentAction(AgentActionType.RUN_ROUTINE, target = routine.name, description = reply))
            },
            modelUsed = "local-routine"
        )
    }

    private fun matchReplyMessage(raw: String, lower: String): String? {
        val prefixes = listOf(
            "reply to message ",
            "reply to whatsapp ",
            "reply whatsapp ",
            "whatsapp reply ",
            "reply ",
            "రిప్లై పంపు ",
            "రిప్లై ",
            "जवाब दो ",
            "जवाब "
        )
        for (prefix in prefixes) {
            if (lower.startsWith(prefix)) {
                val stripped = raw.trim().drop(prefix.length).trim().trim('"', '\'', ':')
                if (stripped.isNotBlank()) return stripped
            }
        }
        return null
    }

    private fun isReadMessagesRequest(lower: String): Boolean {
        if (lower.startsWith("reply ")) return false
        return containsAny(
            lower,
            "read whatsapp",
            "whatsapp messages chaduvu",
            "whatsapp message chaduvu",
            "whatsapp chaduvu",
            "read my whatsapp",
            "read unread messages",
            "read messages",
            "read my messages",
            "read sms",
            "any new whatsapp",
            "latest whatsapp message",
            "new whatsapp messages",
            "వాట్సాప్ మెసేజ్",
            "మెసేజ్‌లు చదువు",
            "మెసేజ్ చదువు",
            "व्हाट्सएप संदेश पढ़ो",
            "मैसेज पढ़ो"
        )
    }

    /** Returns `true` for month total, `false` for today's total, or `null`. */
    private fun matchExpenseQuery(lower: String): Boolean? {
        val isMonth = containsAny(
            lower,
            "ee nela total karchu",
            "ee nela karchu",
            "nela total karchu",
            "month expense",
            "monthly expense",
            "this month expense",
            "total expense",
            "total expenses",
            "total karchu",
            "karchu entha",
            "ఈ నెల ఖర్చు",
            "ఈ నెల మొత్తం ఖర్చు",
            "మొత్తం ఖర్చు ఎంత",
            "इस महीने का खर्च",
            "कुल खर्च"
        )
        if (isMonth) return true

        val isToday = containsAny(
            lower,
            "today's expense",
            "todays expense",
            "today expense",
            "today expenses",
            "eroju karchu",
            "ee roju karchu",
            "ఈరోజు ఖర్చు",
            "ఈ రోజు ఖర్చు",
            "आज का खर्च"
        )
        if (isToday) return false
        return null
    }

    private fun isReadNotesRequest(lower: String): Boolean =
        containsAny(
            lower,
            "read my notes",
            "read notes",
            "show my notes",
            "show notes",
            "naa notes chaduvu",
            "na notes chaduvu",
            "notes chaduvu",
            "నా నోట్స్ చదువు",
            "నోట్స్ చదువు",
            "मेरे नोट्स पढ़ो"
        )

    private fun matchAddExpense(raw: String, lower: String): Pair<Double, String>? {
        val hasExpenseCue = containsAny(
            lower,
            "add expense",
            "log expense",
            "expense",
            "spent",
            "rasi pettu",
            "rasipettu",
            "karchu",
            "kharchu",
            "ఖర్చు",
            "రాసి పెట్టు",
            "खर्च"
        )
        if (!hasExpenseCue) return null

        val numMatch = Regex("(\\d+(?:\\.\\d{1,2})?)").find(raw) ?: return null
        val amount = numMatch.groupValues[1].toDoubleOrNull()?.takeIf { it > 0.0 && it <= 10_000_000.0 }
            ?: return null

        var desc = raw
            .replace(Regex("(?i)\\b(add expense|log expense|expense|spent|rasi pettu|rasipettu|karchu|kharchu|rupees|rupee|rs\\.?|inr|for|on)\\b"), " ")
            .replace(Regex("(ఖర్చు|రాసి పెట్టు|రూపాయలు|खर्च|रुपये|₹)"), " ")
            .replace(numMatch.value, " ")
            .replace(Regex("[:;,]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (desc.isBlank()) desc = "Expense"
        return amount to desc.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }

    private fun matchAddNote(raw: String): String? {
        val trimmed = raw.trim()
        val prefixes = listOf(
            "note:",
            "note ",
            "add note:",
            "add note ",
            "save note:",
            "save note ",
            "remember:",
            "remember to ",
            "rasi pettu ",
            "నోట్:",
            "నోట్ ",
            "నమోదు చేయి ",
            "नोट:",
            "नोट "
        )
        val lower = trimmed.lowercase(Locale.ROOT)
        for (prefix in prefixes) {
            if (lower.startsWith(prefix)) {
                val body = trimmed.drop(prefix.length).trim()
                if (body.length >= 2) return body
            }
        }
        return null
    }

    private fun matchInstantSystemControl(lower: String, language: VoiceLanguage): ParsedCommandPlan? {
        // Silent / Vibrate / Normal mode
        when {
            containsAny(lower, "silent mode", "put phone on silent", "phone silent", "set silent", "సైలెంట్ మోడ్", "ఫోన్ సైలెంట్", "साइलेंट मोड") -> {
                return localPlan(
                    intent = "Enable Silent mode",
                    language = language,
                    reply = when (language) {
                        VoiceLanguage.TELUGU -> "ఫోన్‌ను సైలెంట్ మోడ్‌లో పెట్టాను."
                        VoiceLanguage.ENGLISH -> "Switched to Silent mode."
                    },
                    actions = listOf(AgentAction(AgentActionType.SET_RINGER_MODE, target = "silent", delayMs = 0, description = "Silent mode")),
                    modelUsed = "local-system"
                )
            }
            containsAny(lower, "vibrate mode", "put phone on vibrate", "phone vibrate", "set vibrate", "వైబ్రేట్ మోడ్", "ఫోన్ వైబ్రేట్", "वाइब्रेट मोड") -> {
                return localPlan(
                    intent = "Enable Vibrate mode",
                    language = language,
                    reply = when (language) {
                        VoiceLanguage.TELUGU -> "ఫోన్‌ను వైబ్రేట్ మోడ్‌లో పెట్టాను."
                        VoiceLanguage.ENGLISH -> "Switched to Vibrate mode."
                    },
                    actions = listOf(AgentAction(AgentActionType.SET_RINGER_MODE, target = "vibrate", delayMs = 0, description = "Vibrate mode")),
                    modelUsed = "local-system"
                )
            }
            containsAny(lower, "normal mode", "unmute phone", "ring mode", "sound mode", "నార్మల్ మోడ్", "సాధారణ మోడ్", "नॉर्मल मोड") -> {
                return localPlan(
                    intent = "Enable Normal mode",
                    language = language,
                    reply = when (language) {
                        VoiceLanguage.TELUGU -> "ఫోన్‌ను నార్మల్ మోడ్‌లో పెట్టాను."
                        VoiceLanguage.ENGLISH -> "Switched to Normal mode."
                    },
                    actions = listOf(AgentAction(AgentActionType.SET_RINGER_MODE, target = "normal", delayMs = 0, description = "Normal mode")),
                    modelUsed = "local-system"
                )
            }
        }

        // Ring volume control
        if (containsAny(lower, "ring volume", "ringer volume", "ringtone volume", "రింగ్ వాల్యూమ్", "रिंग वॉल्यूम")) {
            val pct = Regex("(\\d{1,3})").find(lower)?.groupValues?.getOrNull(1)
            val arg = when {
                pct != null -> pct
                containsAny(lower, "mute", "silent", "zero") -> "0"
                containsAny(lower, "max", "full") -> "100"
                containsAny(lower, "down", "low", "decrease", "తగ్గించు") -> "down"
                else -> "up"
            }
            return localPlan(
                intent = "Adjust ring volume",
                language = language,
                reply = when (language) {
                    VoiceLanguage.TELUGU -> "రింగ్ వాల్యూమ్ సర్దుబాటు చేశాను."
                    VoiceLanguage.ENGLISH -> "Adjusted ring volume."
                },
                actions = listOf(AgentAction(AgentActionType.SET_RING_VOLUME, target = arg, delayMs = 0, description = "Ring volume $arg")),
                modelUsed = "local-system"
            )
        }

        // Do Not Disturb toggle
        if (containsAny(lower, "do not disturb", "dnd", "డిఎన్డి", "डू नॉट डिस्टर्ब")) {
            val mode = when {
                containsAny(lower, "off", "disable", "stop", "ఆఫ్", "बंद") -> "off"
                containsAny(lower, "on", "enable", "start", "ఆన్", "चालू") -> "on"
                else -> "toggle"
            }
            return localPlan(
                intent = "Toggle Do Not Disturb",
                language = language,
                reply = when (language) {
                    VoiceLanguage.TELUGU -> if (mode == "off") "డూ నాట్ డిస్టర్బ్ ఆఫ్ చేశాను." else "డూ నాట్ డిస్టర్బ్ అప్‌డేట్ చేశాను."
                    VoiceLanguage.ENGLISH -> if (mode == "off") "Turning off Do Not Disturb." else "Updating Do Not Disturb."
                },
                actions = listOf(AgentAction(AgentActionType.TOGGLE_DND, target = mode, delayMs = 0, description = "DND $mode")),
                modelUsed = "local-system"
            )
        }

        return null
    }

    private fun isMorningBriefingRequest(lower: String): Boolean =
        containsAny(
            lower,
            "morning briefing",
            "good morning",
            "my briefing",
            "daily briefing",
            "shubhodayam",
            "subhodayam",
            "శుభోదయం",
            "మార్నింగ్ బ్రీఫింగ్",
            "सुप्रभात",
            "मॉर्निंग ब्रीफिंग"
        )

    private fun isCameraVisionRequest(lower: String): Boolean =
        containsAny(
            lower,
            "what is in front of me",
            "what's in front of me",
            "what is this",
            "what's this",
            "read this bill",
            "scan this bill",
            "check this bill",
            "ee bill chaduvu",
            "bill chaduvu",
            "idi enti chudu",
            "idi enti",
            "edhi enti",
            "mundu em undi",
            "camera tho chudu",
            "ఇది ఏంటి",
            "ఈ బిల్లు చదువు",
            "బిల్లు చదువు",
            "ముందు ఏముంది",
            "यह क्या है",
            "बिल पढ़ो",
            "सामने क्या है"
        )

    fun buildMorningBriefingPlan(context: Context, language: VoiceLanguage): ParsedCommandPlan {
        val timeLine = SystemControlManager.getCurrentTimeReply(language)
        val dateLine = SystemControlManager.getCurrentDateReply(language)
        val batteryLine = SystemControlManager.getBatteryReply(context, language)
        val unreadCount = MessageInboxStore.messages.value.size
        val notesStore = SmartNotesExpensesStore.getInstance(context)
        val todayNotes = notesStore.todayNotes(limit = 3)
        val yesterdayExpenses = notesStore.yesterdayExpensesTotal()
        val expStr = formatRupees(yesterdayExpenses)

        val reply = when (language) {
            VoiceLanguage.TELUGU -> buildString {
                append("శుభోదయం! ").append(dateLine).append(" ").append(timeLine).append(" ")
                append(batteryLine).append(" ")
                if (unreadCount == 0) append("కొత్త వాట్సాప్ మెసేజ్‌లు లేవు. ")
                else append("మీకు ").append(unreadCount).append(" కొత్త మెసేజ్‌లు ఉన్నాయి. ")
                if (todayNotes.isEmpty()) append("ఈరోజు సేవ్ చేసిన నోట్స్ లేవు. ")
                else append("ఈరోజు నోట్స్: ").append(todayNotes.joinToString(", ") { it.description.take(50) }).append(". ")
                if (yesterdayExpenses <= 0.0) append("నిన్న ఖర్చులు నమోదు కాలేదు.")
                else append("నిన్న మీ మొత్తం ఖర్చు ").append(expStr).append(" రూపాయలు.")
            }
            VoiceLanguage.ENGLISH -> buildString {
                append("Good morning! ").append(dateLine).append(" ").append(timeLine).append(" ")
                append(batteryLine).append(" ")
                if (unreadCount == 0) append("You have no unread WhatsApp messages. ")
                else append("You have ").append(unreadCount).append(" unread ").append(if (unreadCount == 1) "message. " else "messages. ")
                if (todayNotes.isEmpty()) append("No reminders saved for today. ")
                else append("Today's notes: ").append(todayNotes.joinToString(", ") { it.description.take(50) }).append(". ")
                if (yesterdayExpenses <= 0.0) append("Yesterday's logged expenses are zero.")
                else append("Yesterday's total expenses were ").append(expStr).append(" rupees.")
            }
        }

        return localPlan(
            intent = "Morning Briefing",
            language = language,
            reply = reply,
            actions = listOf(
                AgentAction(
                    type = AgentActionType.MORNING_BRIEFING,
                    target = language.code,
                    delayMs = 0,
                    description = reply
                )
            ),
            modelUsed = "local-briefing"
        )
    }

    private fun localPlan(
        intent: String,
        language: VoiceLanguage,
        reply: String,
        actions: List<AgentAction>,
        modelUsed: String
    ): ParsedCommandPlan {
        val first = actions.firstOrNull()
        val rawJson = JSONObject()
            .put("action", first?.type?.jsonName ?: "done")
            .put("target", first?.target ?: JSONObject.NULL)
            .put("reply", reply)
            .toString(2)
        return ParsedCommandPlan(
            intent = intent,
            language = language,
            reply = reply,
            actions = actions,
            rawJson = rawJson,
            source = CommandSource.QUICK,
            modelUsed = modelUsed
        )
    }

    private fun formatRupees(value: Double): String {
        val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN"))
        nf.maximumFractionDigits = if (value % 1.0 == 0.0) 0 else 2
        return nf.format(value)
    }

    private fun containsAny(text: String, vararg tokens: String): Boolean =
        tokens.any { text.contains(it, ignoreCase = true) }

    private fun matchSaveMemoryFact(raw: String, lower: String): String? {
        val trimmed = raw.trim()
        val rawLower = trimmed.lowercase(Locale.ROOT)
        val prefixes = listOf(
            "remember that ",
            "remember: ",
            "idi gurtupettuko: ",
            "idi gurtupettuko ",
            "idigurtupettuko ",
            "gurtupettuko: ",
            "gurtupettuko ",
            "gurthupettuko: ",
            "gurthupettuko ",
            "ఇది గుర్తుపెట్టుకో: ",
            "ఇది గుర్తుపెట్టుకో ",
            "గుర్తుపెట్టుకో: ",
            "గుర్తుపెట్టుకో ",
            "याद रखो कि ",
            "याद रखो: ",
            "याद रखो ",
            "याद रखना कि ",
            "याद रखना "
        )
        for (prefix in prefixes) {
            if (rawLower.startsWith(prefix)) {
                val body = trimmed.drop(prefix.length).trim().trim('"', '\'', ':')
                if (body.length >= 2) return body
            }
        }
        // Handle bare "remember <fact>" unless it's a reminder ("remember to ...") or a question.
        if (lower.startsWith("remember ") &&
            !lower.startsWith("remember to ") &&
            !lower.contains("what ") &&
            !lower.contains("where ") &&
            !lower.contains("when ") &&
            !lower.contains("who ") &&
            !lower.contains("do you remember")
        ) {
            val idx = rawLower.indexOf("remember ")
            if (idx >= 0) {
                val body = trimmed.drop(idx + "remember ".length).trim().trim('"', '\'', ':')
                if (body.length >= 3) return body
            }
        }
        return null
    }

    private fun isReadMemoryRequest(lower: String): Boolean =
        containsAny(
            lower,
            "what do you remember",
            "read my memory",
            "show my memory",
            "my memories",
            "list memories",
            "naa memory",
            "na memory",
            "em gurtupettukunnav",
            "నా మెమరీ చదువు",
            "నా మెమరీ",
            "मेरी यादें",
            "क्या याद है"
        )

    private fun isReadClipboardRequest(lower: String): Boolean =
        containsAny(
            lower,
            "read my clipboard",
            "read clipboard",
            "what did i copy",
            "what's in my clipboard",
            "what is in my clipboard",
            "clipboard chaduvu",
            "copy chesindi chaduvu",
            "క్లిప్‌బోర్డ్ చదువు",
            "క్లిప్ బోర్డ్ చదువు",
            "क्लिपबोर्ड पढ़ो",
            "मैंने क्या कॉपी किया"
        )

    private fun isPasteClipboardRequest(lower: String): Boolean =
        containsAny(
            lower,
            "paste my last copied text",
            "paste last copied text",
            "paste last copied",
            "paste my clipboard",
            "paste clipboard",
            "paste that",
            "paste chey",
            "పేస్ట్ చేయి",
            "పేస్ట్ చేయండి",
            "पेस्ट करो"
        )

    private fun normalize(raw: String): String =
        raw.replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
            .trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[,.;:!?\"'`()\\[\\]{}—–\\-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
