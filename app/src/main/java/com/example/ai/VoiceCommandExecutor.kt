package com.example.ai

import android.content.Context
import com.example.data.AiFallbackKeyStore
import com.example.data.CommandHistoryRepository
import com.example.data.CommandLogEntity
import com.example.data.GeminiDiagnosticsLog
import com.example.data.GeminiKeyStore
import com.example.data.GroqKeyStore
import com.example.data.OfflineAnswerCache
import com.example.data.OwnerVoiceProfileStore
import com.example.data.VoiceAgentDatabase
import com.example.model.AgentActionType
import com.example.model.AiEnginePreference
import com.example.model.CommandSource
import com.example.model.ParsedCommandPlan
import com.example.model.StepResult
import com.example.model.VoiceLanguage
import com.example.service.AccessibilityBridge
import com.example.service.InstalledAppsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class CommandExecutionOutcome(
    val transcript: String,
    val plan: ParsedCommandPlan,
    val stepResults: List<StepResult>,
    val allSucceeded: Boolean,
    val spokenReply: String,
    val needsAccessibility: Boolean
)

/**
 * Shared command planner and executor used by both VoiceAgentViewModel and WakeWordService.
 * Implements a clean multi-provider free AI & web search fallback chain with zero blank-key calls
 * and automatic `Last Engine` logging into [GeminiDiagnosticsLog].
 */
class VoiceCommandExecutor(
    private val context: Context,
    private val geminiParser: GeminiCommandParser = GeminiCommandParser(),
    private val groqClient: GroqApiClient = GroqApiClient(),
    private val keyStore: GeminiKeyStore = GeminiKeyStore(context),
    private val groqKeyStore: GroqKeyStore = GroqKeyStore(context),
    private val fallbackKeyStore: AiFallbackKeyStore = AiFallbackKeyStore(context),
    private val offlineCache: OfflineAnswerCache = OfflineAnswerCache.getInstance(context),
    private val fallbackLlmClient: MultiProviderFallbackClient = MultiProviderFallbackClient(),
    private val webSearchClient: WebSearchFallbackClient = WebSearchFallbackClient(),
    private val ownerProfileStore: OwnerVoiceProfileStore = OwnerVoiceProfileStore(context),
    private val historyRepo: CommandHistoryRepository = CommandHistoryRepository(
        VoiceAgentDatabase.getInstance(context).commandLogDao()
    )
) {
    suspend fun planCommand(
        rawTranscript: String,
        preferredLanguage: VoiceLanguage,
        alwaysUseGemini: Boolean,
        preferredEngine: AiEnginePreference = AiEnginePreference.AUTO,
        onThinking: ((String) -> Unit)? = null
    ): ParsedCommandPlan = withContext(Dispatchers.IO) {
        val transcript = rawTranscript.trim()
        val quickPlan = QuickCommandParser.tryParse(transcript, preferredLanguage, context)
        val isOnline = MultiProviderFallbackClient.isNetworkAvailable(context)
        val geminiKey = keyStore.getApiKey()
        val groqKey = groqKeyStore.getApiKey()
        val fallbackKeys = fallbackKeyStore.snapshot()
        val hasAnyKey = geminiKey.isNotBlank() ||
            groqKey.isNotBlank() ||
            fallbackKeys.hasOpenRouter ||
            fallbackKeys.hasCloudflare ||
            fallbackKeys.hasMistral

        val isDirectLocal = QuickCommandParser.isDirectLocalActionPlan(quickPlan)
        if (quickPlan != null && (isDirectLocal || !isOnline || !alwaysUseGemini || !hasAnyKey)) {
            return@withContext quickPlan
        }

        // Instant zero-latency offline mode: skip cloud calls completely when disconnected.
        if (!isOnline) {
            val agentName = com.example.data.AgentNameStore.getName(context)
            val isStructured = WorkflowPromptTemplates.detectWorkflow(transcript)?.isStructured == true
            val (offlineText, modelUsed, source) = MultiProviderFallbackClient.answerOfflineWithGemmaFallback(
                context = context,
                question = transcript,
                preferredLanguage = preferredLanguage,
                agentName = agentName,
                structuredMode = isStructured
            )
            return@withContext ParsedCommandPlan(
                intent = if (source == CommandSource.OFFLINE_GEMMA) "Offline Gemma Reply" else "Offline Brain Reply",
                language = preferredLanguage,
                reply = offlineText,
                actions = listOf(com.example.model.AgentAction(AgentActionType.SPEAK_ONLY, null, 0, "Offline reply")),
                rawJson = "{}",
                source = source,
                modelUsed = modelUsed
            )
        }

        onThinking?.invoke(transcript)
        val screenSnapshot = AccessibilityBridge.readCurrentScreenSummary()
        val appsSample = InstalledAppsRepository.getCompactAppNames(context, limit = 50)
        val activePkg = AccessibilityBridge.activePackage.value

        val order = if (preferredEngine == AiEnginePreference.GEMINI) {
            listOf("gemini", "groq", "openrouter", "cloudflare", "mistral")
        } else {
            listOf("groq", "gemini", "openrouter", "cloudflare", "mistral")
        }

        var lastError: GeminiApiException? = null
        return@withContext try {
            for (providerId in order) {
                try {
                    val plan = when (providerId) {
                        "groq" -> if (groqKey.isNotBlank()) {
                            groqClient.parseCommand(
                                apiKey = groqKey,
                                transcript = transcript,
                                preferredLanguage = preferredLanguage,
                                activePackage = activePkg,
                                screenSummary = screenSnapshot,
                                installedAppsSample = appsSample,
                                cachedModel = groqKeyStore.getSelectedModel(),
                                onModelSelected = { groqKeyStore.saveSelectedModel(it) }
                            ).also { GeminiDiagnosticsLog.recordEngineUsed("Groq") }
                        } else null

                        "openrouter" -> if (fallbackKeys.hasOpenRouter) {
                            fallbackLlmClient.parseCommand(
                                provider = FallbackLlmProvider.OPENROUTER,
                                apiKey = fallbackKeys.openRouterKey,
                                model = fallbackKeys.openRouterModel,
                                transcript = transcript,
                                preferredLanguage = preferredLanguage,
                                activePackage = activePkg,
                                screenSummary = screenSnapshot,
                                installedAppsSample = appsSample
                            ).also { GeminiDiagnosticsLog.recordEngineUsed("OpenRouter") }
                        } else null

                        "cloudflare" -> if (fallbackKeys.hasCloudflare) {
                            fallbackLlmClient.parseCommand(
                                provider = FallbackLlmProvider.CLOUDFLARE,
                                apiKey = fallbackKeys.cloudflareApiToken,
                                model = fallbackKeys.cloudflareModel,
                                transcript = transcript,
                                preferredLanguage = preferredLanguage,
                                activePackage = activePkg,
                                screenSummary = screenSnapshot,
                                installedAppsSample = appsSample,
                                cloudflareAccountId = fallbackKeys.cloudflareAccountId
                            ).also { GeminiDiagnosticsLog.recordEngineUsed("Cloudflare Workers AI") }
                        } else null

                        "mistral" -> if (fallbackKeys.hasMistral) {
                            fallbackLlmClient.parseCommand(
                                provider = FallbackLlmProvider.MISTRAL,
                                apiKey = fallbackKeys.mistralApiKey,
                                model = fallbackKeys.mistralModel,
                                transcript = transcript,
                                preferredLanguage = preferredLanguage,
                                activePackage = activePkg,
                                screenSummary = screenSnapshot,
                                installedAppsSample = appsSample
                            ).also { GeminiDiagnosticsLog.recordEngineUsed("Mistral") }
                        } else null

                        "gemini" -> if (geminiKey.isNotBlank()) {
                            geminiParser.parseCommand(
                                geminiKey,
                                transcript,
                                preferredLanguage,
                                activePkg,
                                screenSnapshot,
                                appsSample
                            ).also { GeminiDiagnosticsLog.recordEngineUsed("Gemini") }
                        } else null

                        else -> null
                    }
                    if (plan != null) return@withContext plan
                } catch (e: GeminiApiException) {
                    lastError = e
                    if (e.isOffline) throw e
                }
            }
            throw lastError ?: GeminiApiException(
                message = GeminiCommandParser.missingKeyMessage(preferredLanguage),
                technicalDetail = "No AI provider key configured"
            )
        } catch (e: GeminiApiException) {
            if (quickPlan != null) {
                quickPlan.copy(
                    reply = "${quickPlan.reply} (${GeminiCommandParser.friendlyUnavailableMessage(preferredLanguage, e.httpCode)})"
                )
            } else {
                throw e
            }
        }
    }

    /**
     * Answers conversational Q&A using the automatic multi-layer fallback chain:
     * - Real-time / factual / search / nearby queries:
     *   1) Gemini (`gemini-3.5-flash-lite`) with Google Search Grounding
     *   2) Optional TinySearch / Firecrawl live snippets -> Groq -> OpenRouter -> Cloudflare Workers AI -> Mistral
     * - Fast casual chat:
     *   1) Groq -> 2) OpenRouter -> 3) Cloudflare Workers AI -> 4) Mistral -> 5) Gemini
     *
     * Skips any provider whose key is blank and logs the responding engine into [GeminiDiagnosticsLog].
     */
    suspend fun answerQuestionWithRouting(
        question: String,
        preferredLanguage: VoiceLanguage,
        preferredEngine: AiEnginePreference,
        recentTurns: List<ConversationTurn>,
        allowWebSearch: Boolean = true,
        locationContext: String? = null
    ): Triple<String, String, CommandSource> = withContext(Dispatchers.IO) {
        val geminiKey = keyStore.getApiKey()
        val groqKey = groqKeyStore.getApiKey()
        val fallbackKeys = fallbackKeyStore.snapshot()
        val hasAnyKey = geminiKey.isNotBlank() ||
            groqKey.isNotBlank() ||
            fallbackKeys.hasOpenRouter ||
            fallbackKeys.hasCloudflare ||
            fallbackKeys.hasMistral
        val isOnline = MultiProviderFallbackClient.isNetworkAvailable(context)

        val agentName = com.example.data.AgentNameStore.getName(context)

        // Instant zero-latency offline mode: if no internet or no API keys, skip cloud calls immediately.
        if (!isOnline || !hasAnyKey) {
            val isStructured = WorkflowPromptTemplates.detectWorkflow(question)?.isStructured == true
            return@withContext MultiProviderFallbackClient.answerOfflineWithGemmaFallback(
                context = context,
                question = question,
                preferredLanguage = preferredLanguage,
                agentName = agentName,
                structuredMode = isStructured
            )
        }

        val memorySnippet = com.example.data.PersonalMemoryStore
            .getInstance(context)
            .formatForPrompt(question, maxResults = 4)
        val workflow = WorkflowPromptTemplates.detectWorkflow(question)
        val isMultiStepGoal = workflow == null && AutonomousAgentLoop.detectMultiStepGoal(question)
        val structuredMode = workflow?.isStructured == true || isMultiStepGoal
        val basePrompt = when {
            workflow != null -> WorkflowPromptTemplates.buildWorkflowPrompt(workflow, question, preferredLanguage)
            isMultiStepGoal -> AutonomousAgentLoop.buildGenericMultiStepPrompt(question, preferredLanguage)
            else -> question
        }
        val enrichedQuestion = if (memorySnippet.isNotBlank()) {
            "Relevant personal memory saved by the user:\n$memorySnippet\n\n$basePrompt"
        } else {
            basePrompt
        }

        val workflowNeedsSearch = workflow in setOf(
            WorkflowPromptTemplates.WorkflowKind.GOVT_PORTALS_SEARCH,
            WorkflowPromptTemplates.WorkflowKind.GOVT_SCHEMES,
            WorkflowPromptTemplates.WorkflowKind.GOVT_COMPLAINT_GUIDE,
            WorkflowPromptTemplates.WorkflowKind.OFFICER_LOOKUP,
            WorkflowPromptTemplates.WorkflowKind.COMPETITOR_PRICE_COMPARE,
            WorkflowPromptTemplates.WorkflowKind.MARKET_RESEARCH,
            WorkflowPromptTemplates.WorkflowKind.BUSINESS_IDEAS,
            WorkflowPromptTemplates.WorkflowKind.CYBERCRIME_COMPLAINT,
            WorkflowPromptTemplates.WorkflowKind.BANKING_COMPLAINT,
            WorkflowPromptTemplates.WorkflowKind.CONSUMER_COURT_DRAFT
        )
        val isComplexReasoning = MultiProviderFallbackClient.isComplexReasoningTask(question, workflow)
        val isCasualChat = workflow == null && !isMultiStepGoal && !isComplexReasoning && QuickCommandParser.isCasualChatOnly(question)
        val needsWebSearch = allowWebSearch && (workflowNeedsSearch || !locationContext.isNullOrBlank() || (!isCasualChat && !isComplexReasoning))

        if (needsWebSearch) {
            // Layer 1: Gemini with Google Search Grounding
            if (geminiKey.isNotBlank()) {
                try {
                    val groundedText = geminiParser.answerWithWebSearch(
                        apiKey = geminiKey,
                        question = enrichedQuestion,
                        preferredLanguage = preferredLanguage,
                        recentTurns = recentTurns,
                        agentName = agentName,
                        locationContext = locationContext,
                        structuredMode = structuredMode || isComplexReasoning
                    )
                    GeminiDiagnosticsLog.recordEngineUsed("Gemini Search")
                    offlineCache.cacheAnswer(question, groundedText, "Gemini Search", preferredLanguage.code)
                    return@withContext Triple(groundedText, "${GeminiCommandParser.MODEL_NAME} + Search", CommandSource.GEMINI)
                } catch (e: GeminiApiException) {
                    if (e.isOffline) {
                        return@withContext MultiProviderFallbackClient.answerOfflineWithGemmaFallback(
                            context = context,
                            question = question,
                            preferredLanguage = preferredLanguage,
                            agentName = agentName,
                            structuredMode = structuredMode || isComplexReasoning
                        )
                    }
                }
            }

            // Layer 2: Optional search snippets fed into Groq -> OpenRouter -> Cloudflare -> Mistral
            val searchResult = if (fallbackKeys.hasSearchFallback) {
                webSearchClient.fetchSnippets(
                    query = question,
                    apiKey = fallbackKeys.searchApiKey,
                    kind = fallbackKeys.searchProviderKind,
                    locationContext = locationContext
                )
            } else {
                null
            }
            val snippetsSuffix = searchResult?.providerName?.let { " + $it" }.orEmpty()
            val questionWithSnippets = if (searchResult != null) {
                "Live web search snippets (${searchResult.providerName}):\n${searchResult.snippetsText}\n\n$enrichedQuestion"
            } else {
                enrichedQuestion
            }

            tryFallbackChain(
                order = listOf("groq", "openrouter", "cloudflare", "mistral"),
                groqKey = groqKey,
                geminiKey = "",
                fallbackKeys = fallbackKeys,
                question = questionWithSnippets,
                searchSnippets = searchResult?.snippetsText,
                preferredLanguage = preferredLanguage,
                recentTurns = recentTurns,
                agentName = agentName,
                engineSuffix = snippetsSuffix,
                structuredMode = structuredMode || isComplexReasoning
            )?.let { result ->
                offlineCache.cacheAnswer(question, result.first, result.third.label, preferredLanguage.code)
                return@withContext result
            }

            // Layer 3 & 4: OfflineAnswerCache + OfflineKnowledgeBrain -> optional LocalGemmaEngine
            return@withContext MultiProviderFallbackClient.answerOfflineWithGemmaFallback(
                context = context,
                question = question,
                preferredLanguage = preferredLanguage,
                agentName = agentName,
                structuredMode = structuredMode || isComplexReasoning
            )
        }

        // Primary fallback chain for Q&A & chat:
        // 1) Groq (fast primary) -> 2) Gemini (Telugu / Vision / Multimodal) -> 3) Offline Brain
        val chatOrder = if (preferredEngine == AiEnginePreference.GEMINI) {
            listOf("gemini", "groq", "openrouter", "cloudflare", "mistral")
        } else {
            listOf("groq", "gemini", "openrouter", "cloudflare", "mistral")
        }
        tryFallbackChain(
            order = chatOrder,
            groqKey = groqKey,
            geminiKey = geminiKey,
            fallbackKeys = fallbackKeys,
            question = enrichedQuestion,
            searchSnippets = null,
            preferredLanguage = preferredLanguage,
            recentTurns = recentTurns,
            agentName = agentName,
            engineSuffix = "",
            structuredMode = structuredMode || isComplexReasoning
        )?.let { result ->
            offlineCache.cacheAnswer(question, result.first, result.third.label, preferredLanguage.code)
            return@withContext result
        }

        // Final guaranteed fallback: OfflineAnswerCache + OfflineKnowledgeBrain -> optional LocalGemmaEngine
        return@withContext MultiProviderFallbackClient.answerOfflineWithGemmaFallback(
            context = context,
            question = question,
            preferredLanguage = preferredLanguage,
            agentName = agentName,
            structuredMode = structuredMode || isComplexReasoning
        )
    }

    /**
     * Executes Hasini's 5-step Autonomous Multi-Step Agent Loop:
     * 1) Plan -> 2) Gather & Open (official portal URL + context) -> 3) Execute (draft/sort/annexures)
     * -> 4) Human-in-the-Loop Approval Checkpoint -> 5) Copy/Share/CSV-Export-Ready Final Output.
     */
    suspend fun runAutonomousWorkflow(
        goal: String,
        preferredLanguage: VoiceLanguage,
        preferredEngine: AiEnginePreference,
        recentTurns: List<ConversationTurn>,
        allowWebSearch: Boolean = true,
        locationContext: String? = null,
        onPlanReady: (suspend (planAnnouncement: String, steps: List<AgentLoopStep>) -> Unit)? = null
    ): AutonomousGoalResult {
        val kind = WorkflowPromptTemplates.detectWorkflow(goal)
        val taskLabel = kind?.label ?: "Multi-Step Task"
        val portal = AutonomousAgentLoop.resolveOfficialPortal(kind)
        val needsApproval = AutonomousAgentLoop.requiresHumanApproval(goal, kind)
        val steps = AutonomousAgentLoop.buildSteps(
            goal = goal,
            workflowKind = kind,
            language = preferredLanguage,
            officialPortal = portal,
            needsApproval = needsApproval
        )
        val spokenPlan = AutonomousAgentLoop.buildSpokenPlanAnnouncement(taskLabel, preferredLanguage)
        onPlanReady?.invoke(spokenPlan, steps)

        val isOnline = MultiProviderFallbackClient.isNetworkAvailable(context)
        val hasAnyKey = keyStore.hasApiKey() ||
            groqKeyStore.hasApiKey() ||
            fallbackKeyStore.snapshot().let { it.hasOpenRouter || it.hasCloudflare || it.hasMistral }

        val (outputText, modelUsed, source) = if (isOnline && hasAnyKey) {
            try {
                answerQuestionWithRouting(
                    question = goal,
                    preferredLanguage = preferredLanguage,
                    preferredEngine = preferredEngine,
                    recentTurns = recentTurns,
                    allowWebSearch = allowWebSearch,
                    locationContext = locationContext
                )
            } catch (e: GeminiApiException) {
                val offline = if (kind != null) {
                    WorkflowPromptTemplates.buildQuickTemplate(kind, goal, preferredLanguage)
                } else {
                    OfflineKnowledgeBrain.answerOffline(context, goal, preferredLanguage).text
                }
                Triple(offline, "Offline Brain · Template", CommandSource.OFFLINE_BRAIN)
            }
        } else {
            val offline = if (kind != null) {
                WorkflowPromptTemplates.buildQuickTemplate(kind, goal, preferredLanguage)
            } else {
                val brainReply = OfflineKnowledgeBrain.answerOffline(context, goal, preferredLanguage).text
                buildString {
                    appendLine("=== 5-STEP AUTONOMOUS PLAN: $taskLabel ===")
                    steps.forEach { appendLine("${it.title}: ${it.detail}") }
                    appendLine()
                    appendLine(brainReply)
                }.trim()
            }
            Triple(offline, "Offline Brain · Template", CommandSource.OFFLINE_BRAIN)
        }

        val approvalPrompt = if (needsApproval) {
            AutonomousAgentLoop.buildApprovalPrompt(taskLabel, preferredLanguage)
        } else {
            ""
        }
        val spokenFinal = AutonomousAgentLoop.buildSpokenFinalSummary(
            workflowLabel = taskLabel,
            needsApproval = needsApproval,
            language = preferredLanguage
        )

        return AutonomousGoalResult(
            goal = goal,
            workflowKind = kind,
            steps = steps,
            finalOutput = outputText,
            spokenPlanAnnouncement = spokenPlan,
            spokenFinalSummary = spokenFinal,
            requiresApproval = needsApproval,
            approvalPrompt = approvalPrompt,
            officialPortalLabel = portal?.first,
            officialPortalUrl = portal?.second,
            source = source,
            modelUsed = modelUsed
        )
    }

    /**
     * Executes direct voice commands to export or share the latest generated report/complaint/ledger
     * (A4 PDF, Excel/CSV with UTF-8 BOM, or FileProvider Share Sheet).
     */
    suspend fun handleExportVoiceCommand(
        kind: QuickCommandParser.ExportCommandKind,
        preferredLanguage: VoiceLanguage
    ): String {
        val snapshot = com.example.service.ReportExportHelper.latestReport.value
        if (snapshot == null || snapshot.content.isBlank()) {
            return when (preferredLanguage) {
                VoiceLanguage.TELUGU -> "ఇంకా సేవ్ లేదా షేర్ చేయడానికి ఏ రిపోర్ట్ సిద్ధంగా లేదు. ముందుగా ఒక ఫిర్యాదు, టైమ్‌లైన్ లేదా లెడ్జర్ రూపొందించండి."
                VoiceLanguage.ENGLISH -> "No report is ready to export yet. Generate a complaint, timeline, or ledger first."
            }
        }

        return when (kind) {
            QuickCommandParser.ExportCommandKind.SAVE_PDF -> {
                val file = com.example.service.ReportExportHelper.exportToPdf(
                    context = context,
                    title = snapshot.title,
                    body = snapshot.content,
                    fileName = snapshot.title
                )
                if (file != null) {
                    GeminiDiagnosticsLog.recordAction("Saved PDF: ${file.name}")
                    when (preferredLanguage) {
                        VoiceLanguage.TELUGU -> "సరే మామ, A4 PDF ఫైల్‌ను Documents/HasiniReports మరియు Downloads లో సేవ్ చేశాను."
                        VoiceLanguage.ENGLISH -> "Done! Saved the A4 PDF to Documents/HasiniReports and Downloads."
                    }
                } else {
                    when (preferredLanguage) {
                        VoiceLanguage.TELUGU -> "క్షమించండి, ఇప్పుడు PDF సేవ్ చేయలేకపోయాను."
                        VoiceLanguage.ENGLISH -> "Sorry, I couldn't save the PDF right now."
                    }
                }
            }

            QuickCommandParser.ExportCommandKind.SAVE_CSV -> {
                val file = com.example.service.ReportExportHelper.exportToCsv(
                    context = context,
                    fileName = snapshot.title,
                    csvContent = snapshot.content
                )
                if (file != null) {
                    GeminiDiagnosticsLog.recordAction("Saved CSV: ${file.name}")
                    when (preferredLanguage) {
                        VoiceLanguage.TELUGU -> "సరే మామ, Excel/CSV ఫైల్‌ను Documents/HasiniReports మరియు Downloads లో సేవ్ చేశాను."
                        VoiceLanguage.ENGLISH -> "Done! Saved the Excel-ready CSV file to Documents/HasiniReports and Downloads."
                    }
                } else {
                    when (preferredLanguage) {
                        VoiceLanguage.TELUGU -> "క్షమించండి, ఇప్పుడు CSV సేవ్ చేయలేకపోయాను."
                        VoiceLanguage.ENGLISH -> "Sorry, I couldn't save the CSV file right now."
                    }
                }
            }

            QuickCommandParser.ExportCommandKind.SHARE_PDF -> {
                val pdf = com.example.service.ReportExportHelper.exportToPdf(
                    context = context,
                    title = snapshot.title,
                    body = snapshot.content,
                    fileName = snapshot.title
                )
                val shared = if (pdf != null) {
                    com.example.service.ReportExportHelper.shareFile(context, pdf, "application/pdf")
                } else {
                    com.example.service.ReportExportHelper.sharePlainText(context, snapshot.title, snapshot.content)
                }
                if (shared) {
                    GeminiDiagnosticsLog.recordAction("Shared PDF: ${snapshot.title}")
                    when (preferredLanguage) {
                        VoiceLanguage.TELUGU -> "సరే మామ, PDF షేర్ షీట్ తెరుస్తున్నాను."
                        VoiceLanguage.ENGLISH -> "Opening the Share Sheet with your PDF."
                    }
                } else {
                    when (preferredLanguage) {
                        VoiceLanguage.TELUGU -> "క్షమించండి, షేర్ షీట్ తెరవలేకపోయాను."
                        VoiceLanguage.ENGLISH -> "Sorry, I couldn't open the Share Sheet."
                    }
                }
            }

            QuickCommandParser.ExportCommandKind.SHARE_REPORT -> {
                val shared = com.example.service.ReportExportHelper.exportAndShareFile(
                    context = context,
                    title = snapshot.title,
                    content = snapshot.content,
                    extension = "pdf"
                )
                if (shared) {
                    GeminiDiagnosticsLog.recordAction("Shared report: ${snapshot.title}")
                    when (preferredLanguage) {
                        VoiceLanguage.TELUGU -> "సరే మామ, మీ రిపోర్ట్ షేర్ చేయడానికి షేర్ షీట్ తెరుస్తున్నాను."
                        VoiceLanguage.ENGLISH -> "Opening the Share Sheet for your report."
                    }
                } else {
                    when (preferredLanguage) {
                        VoiceLanguage.TELUGU -> "క్షమించండి, ఇప్పుడు షేర్ చేయలేకపోయాను."
                        VoiceLanguage.ENGLISH -> "Sorry, I couldn't share that report right now."
                    }
                }
            }
        }
    }

    /**
     * Returns an offline, copy-ready starter template (pre-filled with Upendra's sender details)
     * when the user triggers a structured workflow without an AI API key configured.
     */
    fun buildOfflineWorkflowReply(
        question: String,
        preferredLanguage: VoiceLanguage
    ): Pair<String, String>? {
        val kind = WorkflowPromptTemplates.detectWorkflow(question) ?: return null
        val template = WorkflowPromptTemplates.buildQuickTemplate(kind, question, preferredLanguage)
        return template to kind.label
    }

    /**
     * Short TTS announcement for long structured workflow results so the full document/table/CSV
     * stays readable and shareable on screen without forcing TTS to read hundreds of characters.
     */
    fun buildSpokenWorkflowSummary(
        workflowLabel: String,
        language: VoiceLanguage
    ): String = when (language) {
        VoiceLanguage.TELUGU -> "సరే మామ, మీ $workflowLabel సిద్ధంగా ఉంది. స్క్రీన్‌పై చదవండి లేదా షేర్ / CSV ఎక్స్‌పోర్ట్ చేయండి."
        VoiceLanguage.ENGLISH -> "Sare mama, your $workflowLabel is ready on screen. You can share it as text or export CSV."
    }

    private suspend fun tryFallbackChain(
        order: List<String>,
        groqKey: String,
        geminiKey: String,
        fallbackKeys: com.example.data.AiFallbackKeysSnapshot,
        question: String,
        searchSnippets: String?,
        preferredLanguage: VoiceLanguage,
        recentTurns: List<ConversationTurn>,
        agentName: String,
        engineSuffix: String,
        structuredMode: Boolean = false
    ): Triple<String, String, CommandSource>? {
        for (providerId in order) {
            try {
                when (providerId) {
                    "groq" -> if (groqKey.isNotBlank()) {
                        val (text, modelId) = groqClient.answerConversationally(
                            apiKey = groqKey,
                            question = question,
                            preferredLanguage = preferredLanguage,
                            recentTurns = recentTurns,
                            cachedModel = groqKeyStore.getSelectedModel(),
                            agentName = agentName,
                            structuredMode = structuredMode,
                            onModelSelected = { groqKeyStore.saveSelectedModel(it) }
                        )
                        GeminiDiagnosticsLog.recordEngineUsed("Groq$engineSuffix")
                        return Triple(text, modelId + engineSuffix, CommandSource.GROQ)
                    }

                    "openrouter" -> if (fallbackKeys.hasOpenRouter) {
                        val (text, modelId) = fallbackLlmClient.answerConversationally(
                            provider = FallbackLlmProvider.OPENROUTER,
                            apiKey = fallbackKeys.openRouterKey,
                            model = fallbackKeys.openRouterModel,
                            question = question,
                            preferredLanguage = preferredLanguage,
                            recentTurns = recentTurns,
                            agentName = agentName,
                            searchSnippets = searchSnippets,
                            structuredMode = structuredMode
                        )
                        GeminiDiagnosticsLog.recordEngineUsed("OpenRouter$engineSuffix")
                        return Triple(text, modelId + engineSuffix, CommandSource.OPENROUTER)
                    }

                    "cloudflare" -> if (fallbackKeys.hasCloudflare) {
                        val (text, modelId) = fallbackLlmClient.answerConversationally(
                            provider = FallbackLlmProvider.CLOUDFLARE,
                            apiKey = fallbackKeys.cloudflareApiToken,
                            model = fallbackKeys.cloudflareModel,
                            question = question,
                            preferredLanguage = preferredLanguage,
                            recentTurns = recentTurns,
                            agentName = agentName,
                            cloudflareAccountId = fallbackKeys.cloudflareAccountId,
                            searchSnippets = searchSnippets,
                            structuredMode = structuredMode
                        )
                        GeminiDiagnosticsLog.recordEngineUsed("Cloudflare Workers AI$engineSuffix")
                        return Triple(text, modelId + engineSuffix, CommandSource.CLOUDFLARE)
                    }

                    "mistral" -> if (fallbackKeys.hasMistral) {
                        val (text, modelId) = fallbackLlmClient.answerConversationally(
                            provider = FallbackLlmProvider.MISTRAL,
                            apiKey = fallbackKeys.mistralApiKey,
                            model = fallbackKeys.mistralModel,
                            question = question,
                            preferredLanguage = preferredLanguage,
                            recentTurns = recentTurns,
                            agentName = agentName,
                            searchSnippets = searchSnippets,
                            structuredMode = structuredMode
                        )
                        GeminiDiagnosticsLog.recordEngineUsed("Mistral$engineSuffix")
                        return Triple(text, modelId + engineSuffix, CommandSource.MISTRAL)
                    }

                    "gemini" -> if (geminiKey.isNotBlank()) {
                        val text = geminiParser.answerConversationally(
                            geminiKey,
                            question,
                            preferredLanguage,
                            recentTurns,
                            agentName,
                            structuredMode = structuredMode
                        )
                        GeminiDiagnosticsLog.recordEngineUsed("Gemini")
                        return Triple(text, GeminiCommandParser.MODEL_NAME, CommandSource.GEMINI)
                    }
                }
            } catch (e: GeminiApiException) {
                // If device is offline, stop trying other network providers and drop to Offline Brain immediately.
                if (e.isOffline) return null
            }
        }
        return null
    }

    fun requiresOwnerVerification(plan: ParsedCommandPlan): Boolean =
        ownerProfileStore.isVerificationRequired(context, plan.actions)

    fun requiresSafetyConfirmation(plan: ParsedCommandPlan): Boolean =
        ownerProfileStore.isSafetyConfirmationRequired(context, plan.actions)

    fun sensitiveDescription(plan: ParsedCommandPlan): String =
        ownerProfileStore.describeSensitiveAction(context, plan.actions)

    fun verifyOwnerPassphrase(spokenOrTyped: String): Boolean =
        ownerProfileStore.verifyPassphrase(spokenOrTyped)

    suspend fun executePlan(
        transcript: String,
        plan: ParsedCommandPlan,
        onStepStart: ((String) -> Unit)? = null
    ): CommandExecutionOutcome = withContext(Dispatchers.IO) {
        val stepResults = mutableListOf<StepResult>()
        var needsA11y = false
        for (action in plan.actions) {
            if (action.delayMs > 0) {
                delay(action.delayMs.toLong())
            }
            // Show exact matched app name (or ask briefly if ambiguous) before launching.
            if (action.type == AgentActionType.OPEN_APP) {
                val targetName = action.target.orEmpty().trim()
                if (targetName.isBlank()) {
                    val askMsg = "Which app do you want me to open?"
                    onStepStart?.invoke(askMsg)
                    stepResults.add(StepResult(action, succeeded = false, message = askMsg))
                    continue
                }
                when (val outcome = InstalledAppsRepository.resolveAppStrict(context, targetName)) {
                    is InstalledAppsRepository.AppResolveOutcome.ExactMatch -> {
                        val openingMsg = "Opening ${outcome.app.label}…"
                        onStepStart?.invoke(openingMsg)
                        val result = AccessibilityBridge.executeAction(context, action.copy(target = outcome.app.label))
                        stepResults.add(result)
                        if (result.needsAccessibility) needsA11y = true
                        continue
                    }
                    is InstalledAppsRepository.AppResolveOutcome.Ambiguous -> {
                        val opts = outcome.candidates.joinToString(", ") { it.label }
                        val askMsg = "Which app do you want me to open? Matches: $opts"
                        onStepStart?.invoke(askMsg)
                        stepResults.add(StepResult(action, succeeded = false, message = askMsg))
                        continue
                    }
                    InstalledAppsRepository.AppResolveOutcome.NotFound -> {
                        onStepStart?.invoke("Checking $targetName…")
                    }
                }
            } else {
                val stepLabel = action.description.ifBlank { action.type.jsonName }
                onStepStart?.invoke(stepLabel)
            }
            val result = AccessibilityBridge.executeAction(context, action)
            stepResults.add(result)
            if (result.needsAccessibility) {
                needsA11y = true
            }
        }

        val allSucceeded = stepResults.all { it.succeeded }
        val summaryText = stepResults.joinToString(" • ") { it.message }
        GeminiDiagnosticsLog.recordCommand(transcript)
        GeminiDiagnosticsLog.recordAction(summaryText.ifBlank { plan.intent })
        val spokenReply = buildSpokenReply(plan, stepResults)

        historyRepo.record(
            CommandLogEntity(
                transcript = transcript,
                languageCode = plan.language.code,
                intent = plan.intent,
                reply = spokenReply,
                rawJson = plan.rawJson,
                source = plan.source.label,
                modelUsed = plan.modelUsed,
                succeeded = allSucceeded,
                statusDetail = summaryText
            )
        )

        return@withContext CommandExecutionOutcome(
            transcript = transcript,
            plan = plan.copy(reply = spokenReply),
            stepResults = stepResults,
            allSucceeded = allSucceeded,
            spokenReply = spokenReply,
            needsAccessibility = needsA11y
        )
    }

    suspend fun recordError(transcript: String, lang: VoiceLanguage, message: String) {
        historyRepo.record(
            CommandLogEntity(
                transcript = transcript,
                languageCode = lang.code,
                intent = "Blocked / Failed",
                reply = message,
                rawJson = "{}",
                source = "VoiceAgent Security",
                modelUsed = GeminiCommandParser.MODEL_NAME,
                succeeded = false,
                statusDetail = message
            )
        )
    }

    suspend fun recordOcrNoteSuccess(
        language: VoiceLanguage,
        reply: String,
        extractedText: String,
        statusDetail: String
    ) {
        historyRepo.record(
            CommandLogEntity(
                transcript = "Photo to Notes (OCR)",
                languageCode = language.code,
                intent = "Notebook OCR -> Notes",
                reply = reply,
                rawJson = org.json.JSONObject()
                    .put("action", "scan_note_photo")
                    .put("extracted_text", extractedText.take(1200))
                    .toString(2),
                source = "Gemini AI",
                modelUsed = GeminiCommandParser.MODEL_NAME,
                succeeded = true,
                statusDetail = statusDetail
            )
        )
    }

    private fun buildSpokenReply(plan: ParsedCommandPlan, results: List<StepResult>): String {
        val localInfoResult = results.firstOrNull {
            it.action.type == AgentActionType.GET_TIME ||
                it.action.type == AgentActionType.GET_DATE ||
                it.action.type == AgentActionType.GET_DAY ||
                it.action.type == AgentActionType.GET_BATTERY ||
                it.action.type == AgentActionType.READ_NOTIFICATIONS ||
                it.action.type == AgentActionType.REPLY_NOTIFICATION ||
                it.action.type == AgentActionType.MORNING_BRIEFING
        }
        if (localInfoResult != null && localInfoResult.message.isNotBlank()) {
            return localInfoResult.message
        }
        val readResult = results.firstOrNull { it.action.type == AgentActionType.READ_SCREEN && it.succeeded }
        if (readResult != null && plan.reply.length < 25) {
            return "${plan.reply} ${readResult.message.take(180)}"
        }
        val firstFailure = results.firstOrNull { !it.succeeded }
        return if (firstFailure != null && (
                firstFailure.needsAccessibility ||
                    firstFailure.message == com.example.service.SystemControlManager.WRITE_SETTINGS_TELUGU_GUIDE ||
                    firstFailure.action.type == AgentActionType.CALL_CONTACT ||
                    firstFailure.action.type == AgentActionType.SEND_SMS ||
                    firstFailure.action.type == AgentActionType.SET_RINGER_MODE ||
                    firstFailure.action.type == AgentActionType.SET_RING_VOLUME ||
                    firstFailure.action.type == AgentActionType.TOGGLE_DND ||
                    firstFailure.action.type == AgentActionType.SET_BRIGHTNESS
                )
        ) {
            firstFailure.message
        } else {
            plan.reply
        }
    }
}
