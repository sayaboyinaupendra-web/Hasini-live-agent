package com.example.ai

import android.content.Context
import android.util.Log
import com.example.data.CommandHistoryRepository
import com.example.data.CommandLogEntity
import com.example.data.GeminiKeyStore
import com.example.data.GroqKeyStore
import com.example.data.OwnerVoiceProfileStore
import com.example.data.PersonalMemoryStore
import com.example.data.AgentTaskJournal
import com.example.data.VoiceAgentDatabase
import com.example.model.AgentAction
import com.example.model.AgentActionType
import com.example.model.AiEnginePreference
import com.example.model.CommandSource
import com.example.model.ParsedCommandPlan
import com.example.model.StepResult
import com.example.model.VoiceLanguage
import com.example.service.AccessibilityBridge
import com.example.service.AgentOverlayBridge
import com.example.service.AppLauncher
import com.example.service.InstalledAppsRepository
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

data class AutonomousLoopResult(
    val goal: String,
    val language: VoiceLanguage,
    val finalReply: String,
    val stepResults: List<StepResult>,
    val combinedJson: String,
    val allSucceeded: Boolean,
    val needsAccessibility: Boolean,
    val alreadySpoken: Boolean = false
)

/**
 * ReAct-style autonomous multi-step agent loop:
 * Observe (getScreenSummary) -> Think (Gemini gemini-3.5-flash-lite) -> Confirm if sensitive
 * -> Act (AccessibilityService / Android Intents) -> Event-driven wait (max 400ms) -> Repeat until DONE.
 */
class AutonomousAgentRunner(
    private val context: Context,
    private val geminiParser: GeminiCommandParser = GeminiCommandParser(),
    private val groqClient: GroqApiClient = GroqApiClient(),
    private val keyStore: GeminiKeyStore = GeminiKeyStore(context),
    private val groqKeyStore: GroqKeyStore = GroqKeyStore(context),
    private val ownerProfileStore: OwnerVoiceProfileStore = OwnerVoiceProfileStore(context),
    private val historyRepo: CommandHistoryRepository = CommandHistoryRepository(
        VoiceAgentDatabase.getInstance(context).commandLogDao()
    )
) {
    /**
     * Runs up to [MAX_STEPS] ReAct iterations.
     * [onConfirmSensitive] suspends to ask the user for quick voice confirmation or owner passphrase
     * before executing banking, SMS, uninstall, or lock steps. Returns true to approve, false to cancel.
     */
    suspend fun runGoal(
        goal: String,
        preferredLanguage: VoiceLanguage,
        preferredEngine: AiEnginePreference = AiEnginePreference.AUTO,
        onProgress: ((stepIndex: Int, maxSteps: Int, status: String, detail: String) -> Unit)? = null,
        onSpeakStep: (suspend (String, VoiceLanguage) -> Unit)? = null,
        onConfirmSensitive: (suspend (action: AgentAction, description: String, requiresPassphrase: Boolean) -> Boolean)? = null
    ): AutonomousLoopResult {
        val apiKey = keyStore.getApiKey()
        val groqKey = groqKeyStore.getApiKey()
        if (apiKey.isBlank() && groqKey.isBlank()) {
            throw GeminiApiException(GeminiCommandParser.missingKeyMessage(preferredLanguage))
        }

        val taskJournal = AgentTaskJournal.getInstance(context)
        val taskId = taskJournal.start(goal, preferredLanguage.code)
        val personalMemory = PersonalMemoryStore.getInstance(context)
        val savedMemorySnapshot = personalMemory.formatForPrompt(goal, maxResults = 6)
        val conversationSnapshot = buildString {
            append(ConversationMemory.formatForPrompt())
            if (savedMemorySnapshot.isNotBlank()) {
                append("\n\nRelevant saved personal memory (user-controlled):\n")
                append(savedMemorySnapshot)
            }
        }.trim()
        val appsSample = InstalledAppsRepository.getCompactAppNames(context, limit = 30)
        val executedSummaries = mutableListOf<String>()
        val stepResults = mutableListOf<StepResult>()
        val rawStepsJson = JSONArray()
        val openedPackages = mutableSetOf<String>()
        val openedUrls = mutableSetOf<String>()
        var searchAutoClickedForHost: String? = null
        var needsAccessibility = false
        var alreadySpoken = false
        var lastActionSignature: String? = null
        var lastSpeakNormalized: String? = null
        var consecutiveLoadingWaits = 0
        var recoveryAttempts = 0
        var chainedSnippet: String? = null
        var finalReply = when (preferredLanguage) {
            VoiceLanguage.TELUGU -> "సరే, పూర్తయింది."
            VoiceLanguage.ENGLISH -> "All done."
        }

        taskJournal.record(
            taskId, 0, "PLAN",
            "Create ordered steps, check prerequisites, verify each action, and stop for approval when required",
            "completed"
        )

        try {
            var stepIndex = 1
            while (stepIndex <= MAX_STEPS) {
                taskJournal.record(taskId, stepIndex, "OBSERVE", "Inspecting current app and screen", "running")
                val quickSummary = AccessibilityBridge.getScreenSummary(includeBounds = false)
                val currentAppPackage = AccessibilityBridge.getCurrentWindowPackage().orEmpty().ifBlank { "unknown" }

                // Detect loading page (ProgressBar/spinner or very few text nodes) and wait 1500ms
                // WITHOUT consuming a step or re-opening the URL.
                val hasLeftOwnApp = currentAppPackage != context.packageName && currentAppPackage != "unknown"
                val shouldCheckLoading = (openedPackages.isNotEmpty() || openedUrls.isNotEmpty() || hasLeftOwnApp) &&
                    stepIndex > 1
                val looksLoading = shouldCheckLoading && (
                    quickSummary.contains("State: LOADING") || AccessibilityBridge.isScreenLoading()
                )
                if (looksLoading && consecutiveLoadingWaits < MAX_LOADING_WAITS) {
                    consecutiveLoadingWaits += 1
                    Log.d(TAG, "Page still loading ($currentAppPackage); waiting ${LOADING_WAIT_MS}ms (wait $consecutiveLoadingWaits/$MAX_LOADING_WAITS)")
                    AgentOverlayBridge.update(
                        isActive = true,
                        stepIndex = stepIndex,
                        maxSteps = MAX_STEPS,
                        statusText = "Waiting for page…",
                        detailText = goal
                    )
                    onProgress?.invoke(stepIndex, MAX_STEPS, "Waiting for page…", goal)
                    delay(LOADING_WAIT_MS)
                    continue
                }
                consecutiveLoadingWaits = 0

                val needsVision = shouldAttachScreenVision(
                    goal = goal,
                    screenSummary = quickSummary,
                    stepHistory = executedSummaries
                )
                val screenSummary = if (needsVision) {
                    AccessibilityBridge.getScreenSummary(includeBounds = true)
                } else {
                    quickSummary
                }
                val screenshotBase64 = if (needsVision) {
                    AgentOverlayBridge.update(
                        isActive = true,
                        stepIndex = stepIndex,
                        maxSteps = MAX_STEPS,
                        statusText = "Seeing screen…",
                        detailText = goal
                    )
                    AccessibilityBridge.captureScreenVisionBase64()
                } else {
                    null
                }

                val observingLabel = if (screenshotBase64 != null) "Analyzing vision…" else "Observing screen…"
                AgentOverlayBridge.update(
                    isActive = true,
                    stepIndex = stepIndex,
                    maxSteps = MAX_STEPS,
                    statusText = observingLabel,
                    detailText = goal
                )
                onProgress?.invoke(stepIndex, MAX_STEPS, observingLabel, goal)

                val alreadyOpened = buildAlreadyOpenedList(openedPackages, openedUrls)
                val enrichedMemory = if (!chainedSnippet.isNullOrBlank()) {
                    "$conversationSnapshot\nExtractedFromPrevApp: ${chainedSnippet.take(350)}".trim()
                } else {
                    conversationSnapshot
                }
                // Always prefer Gemini when Screen Vision / screenshot is attached; otherwise honor engine selector.
                val hasVision = screenshotBase64 != null && apiKey.isNotBlank()
                val useGroqFirst = !hasVision && groqKey.isNotBlank() &&
                    (preferredEngine == AiEnginePreference.GROQ || preferredEngine == AiEnginePreference.AUTO || apiKey.isBlank())

                val decision = if (useGroqFirst) {
                    try {
                        groqClient.planNextReActStep(
                            apiKey = groqKey,
                            goal = goal,
                            preferredLanguage = preferredLanguage,
                            currentAppPackage = currentAppPackage,
                            screenSummary = screenSummary,
                            conversationHistory = enrichedMemory,
                            stepHistory = executedSummaries,
                            installedAppsSample = appsSample,
                            stepIndex = stepIndex,
                            maxSteps = MAX_STEPS,
                            alreadyOpenedItems = alreadyOpened,
                            cachedModel = groqKeyStore.getSelectedModel(),
                            onModelSelected = { groqKeyStore.saveSelectedModel(it) }
                        )
                    } catch (e: GeminiApiException) {
                        if (apiKey.isNotBlank() && !e.isOffline) {
                            geminiParser.planNextReActStep(
                                apiKey = apiKey,
                                goal = goal,
                                preferredLanguage = preferredLanguage,
                                currentAppPackage = currentAppPackage,
                                screenSummary = screenSummary,
                                conversationHistory = enrichedMemory,
                                stepHistory = executedSummaries,
                                installedAppsSample = appsSample,
                                stepIndex = stepIndex,
                                maxSteps = MAX_STEPS,
                                screenshotBase64 = screenshotBase64,
                                alreadyOpenedItems = alreadyOpened
                            )
                        } else {
                            throw e
                        }
                    }
                } else {
                    try {
                        geminiParser.planNextReActStep(
                            apiKey = apiKey,
                            goal = goal,
                            preferredLanguage = preferredLanguage,
                            currentAppPackage = currentAppPackage,
                            screenSummary = screenSummary,
                            conversationHistory = enrichedMemory,
                            stepHistory = executedSummaries,
                            installedAppsSample = appsSample,
                            stepIndex = stepIndex,
                            maxSteps = MAX_STEPS,
                            screenshotBase64 = screenshotBase64,
                            alreadyOpenedItems = alreadyOpened
                        )
                    } catch (e: GeminiApiException) {
                        if (groqKey.isNotBlank() && e.isRetryableServiceError) {
                            groqClient.planNextReActStep(
                                apiKey = groqKey,
                                goal = goal,
                                preferredLanguage = preferredLanguage,
                                currentAppPackage = currentAppPackage,
                                screenSummary = screenSummary,
                                conversationHistory = enrichedMemory,
                                stepHistory = executedSummaries,
                                installedAppsSample = appsSample,
                                stepIndex = stepIndex,
                                maxSteps = MAX_STEPS,
                                alreadyOpenedItems = alreadyOpened,
                                cachedModel = groqKeyStore.getSelectedModel(),
                                onModelSelected = { groqKeyStore.saveSelectedModel(it) }
                            )
                        } else {
                            throw e
                        }
                    }
                }

                runCatching { JSONObject(decision.rawJson) }
                    .getOrNull()
                    ?.let { rawStepsJson.put(it) }
                val normalizedReply = decision.reply.trim().lowercase().replace(Regex("\\s+"), " ")
                val actionSignature = "${decision.action.type.jsonName}|${decision.action.target.orEmpty().trim().lowercase()}"

                if (decision.action.type == AgentActionType.DONE) {
                    finalReply = decision.reply
                    taskJournal.record(taskId, stepIndex, "DONE", decision.reply, "completed")
                    Log.d(TAG, "ReAct finished at step $stepIndex: ${decision.reply}")
                    AgentOverlayBridge.update(
                        isActive = true,
                        stepIndex = stepIndex,
                        maxSteps = MAX_STEPS,
                        statusText = "Done",
                        detailText = decision.reply
                    )
                    break
                }

                if (decision.action.type == AgentActionType.SPEAK_ONLY) {
                    if (normalizedReply.isNotBlank() && normalizedReply == lastSpeakNormalized) {
                        Log.w(TAG, "Stopping ReAct loop: repeated SPEAK text")
                        alreadySpoken = true
                        executedSummaries.add("STOPPED: repeated SPEAK text")
                        break
                    }
                    lastSpeakNormalized = normalizedReply
                    finalReply = decision.reply
                    AgentOverlayBridge.update(
                        isActive = true,
                        stepIndex = stepIndex,
                        maxSteps = MAX_STEPS,
                        statusText = "Speaking",
                        detailText = decision.reply
                    )
                    if (onSpeakStep != null) {
                        onSpeakStep.invoke(decision.reply, preferredLanguage)
                        alreadySpoken = true
                    }
                    executedSummaries.add("SPEAK -> \"${decision.reply}\"")
                    stepResults.add(StepResult(decision.action, true, decision.reply))
                    break
                }

                val action = decision.action

                // Never re-open the same app or URL/domain that is already open on screen.
                val duplicateOpenReason = detectDuplicateOpen(
                    action = action,
                    currentAppPackage = currentAppPackage,
                    screenSummary = screenSummary,
                    openedPackages = openedPackages,
                    openedUrls = openedUrls
                )
                if (duplicateOpenReason != null) {
                    Log.w(TAG, "Blocked duplicate open action: $duplicateOpenReason")
                    if (AccessibilityBridge.isScreenLoading() && consecutiveLoadingWaits < MAX_LOADING_WAITS) {
                        consecutiveLoadingWaits += 1
                        executedSummaries.add("WAIT: $duplicateOpenReason (page loading, waiting ${LOADING_WAIT_MS}ms)")
                        delay(LOADING_WAIT_MS)
                        continue
                    }

                    // Try clicking an in-app Search icon directly (Search / Q / Find / Movies)
                    // instead of looping on the home page.
                    val searchKey = extractDomainKey(action.target.orEmpty()) ?: currentAppPackage
                    val alreadyHasInput = screenSummary.contains("\nInputs:")
                    if (!alreadyHasInput && searchAutoClickedForHost != searchKey) {
                        val clickedLabel = AccessibilityBridge.clickSearchIcon()
                        if (clickedLabel != null) {
                            searchAutoClickedForHost = searchKey
                            val searchAction = AgentAction(
                                type = AgentActionType.CLICK_TEXT,
                                target = clickedLabel,
                                description = "Open in-app Search ($clickedLabel)"
                            )
                            val msg = "Clicked \"$clickedLabel\" instead of re-opening"
                            stepResults.add(StepResult(searchAction, true, msg))
                            executedSummaries.add("BLOCKED duplicate open -> CLICK_TEXT($clickedLabel): OK")
                            lastActionSignature = "click_text|${clickedLabel.lowercase()}"
                            AccessibilityBridge.awaitPackageOrScreenChange(
                                expectedPackage = null,
                                previousPackage = currentAppPackage,
                                afterTimestampMs = System.currentTimeMillis(),
                                timeoutMs = STEP_WAIT_MS
                            )
                            stepIndex += 1
                            continue
                        }
                    }

                    executedSummaries.add(
                        "BLOCKED: $duplicateOpenReason. Do NOT call OPEN_APP/OPEN_URL again; interact with the current screen or click Search."
                    )
                    // Avoid infinite loop if Gemini refuses to do anything except re-open.
                    if (executedSummaries.count { it.startsWith("BLOCKED:") } >= 2) {
                        Log.w(TAG, "Stopping ReAct loop after repeated blocked re-open attempts")
                        break
                    }
                    stepIndex += 1
                    continue
                }

                // Immediately halt loop if Gemini emits the exact same action + target twice in a row.
                if (actionSignature == lastActionSignature) {
                    Log.w(TAG, "Stopping ReAct loop: repeated consecutive action $actionSignature")
                    executedSummaries.add("STOPPED: repeated action $actionSignature")
                    break
                }
                lastActionSignature = actionSignature
                lastSpeakNormalized = normalizedReply
                finalReply = decision.reply

                val requiresPassphrase = ownerProfileStore.isVerificationRequired(context, listOf(action))
                val paymentOrOrderTarget = ownerProfileStore.isPaymentOrOrderTarget(action.target.orEmpty())
                val isSensitive = requiresPassphrase || decision.requiresConfirmation ||
                    ActionSafetyPolicy.requiresApproval(action, paymentOrOrderTarget)

                if (isSensitive) {
                    val desc = ownerProfileStore.describeSensitiveAction(context, listOf(action))
                    AgentOverlayBridge.update(
                        isActive = true,
                        stepIndex = stepIndex,
                        maxSteps = MAX_STEPS,
                        statusText = "Confirming…",
                        detailText = desc,
                        awaitingConfirmation = true
                    )
                    // Fail closed: a sensitive action must never execute when its UI/voice
                    // confirmation callback is unavailable (for example, background service state loss).
                    val approved = onConfirmSensitive?.invoke(action, desc, requiresPassphrase) ?: false
                    if (!approved) {
                        val cancelledMsg = when (preferredLanguage) {
                            VoiceLanguage.TELUGU -> "ఈ చర్యకు మీ స్పష్టమైన అనుమతి అందలేదు. కాబట్టి Hasini దీన్ని చేయలేదు."
                            VoiceLanguage.ENGLISH -> "Explicit approval was not received, so Hasini did not perform this action."
                        }
                        finalReply = cancelledMsg
                        taskJournal.record(taskId, stepIndex, action.type.jsonName, desc, "blocked_approval")
                        executedSummaries.add("${action.type.jsonName}(${action.target.orEmpty()}) -> BLOCKED: approval missing or denied")
                        stepResults.add(StepResult(action, false, cancelledMsg))
                        break
                    }
                }

                val stepLabel = formatActionLabel(action)
                AgentOverlayBridge.update(
                    isActive = true,
                    stepIndex = stepIndex,
                    maxSteps = MAX_STEPS,
                    statusText = stepLabel,
                    detailText = decision.reply
                )
                onProgress?.invoke(stepIndex, MAX_STEPS, stepLabel, decision.reply)

                val previousPackage = AccessibilityBridge.getCurrentWindowPackage()
                val expectedPackage = when (action.type) {
                    AgentActionType.OPEN_APP -> AppLauncher.resolveTargetPackage(context, action.target.orEmpty())
                    AgentActionType.OPEN_SETTING -> "com.android.settings"
                    AgentActionType.SEARCH_YOUTUBE -> "com.google.android.youtube"
                    else -> null
                }
                val actionStartMs = System.currentTimeMillis()
                taskJournal.record(taskId, stepIndex, action.type.jsonName, action.description.ifBlank { action.target.orEmpty() }, "executing")
                val result = AccessibilityBridge.executeAction(context, action)
                taskJournal.record(
                    taskId, stepIndex, action.type.jsonName,
                    result.message.ifBlank { action.target.orEmpty() },
                    if (result.succeeded) "completed" else "failed"
                )
                stepResults.add(result)
                if (result.needsAccessibility) {
                    needsAccessibility = true
                    finalReply = result.message
                    break
                }

                if (result.succeeded) {
                    when (action.type) {
                        AgentActionType.OPEN_APP -> {
                            expectedPackage?.let { openedPackages.add(it.lowercase()) }
                            val rawApp = action.target.orEmpty().trim().lowercase()
                            if (rawApp.isNotBlank()) openedPackages.add(rawApp)
                        }
                        AgentActionType.OPEN_URL -> {
                            extractDomainKey(action.target.orEmpty())?.let { openedUrls.add(it) }
                        }
                        AgentActionType.OPEN_SETTING -> openedPackages.add("com.android.settings")
                        AgentActionType.SEARCH_YOUTUBE -> openedPackages.add("com.google.android.youtube")
                        AgentActionType.READ_SCREEN -> {
                            // Cross-app chaining: keep a concise snapshot of extracted screen text.
                            chainedSnippet = result.message.replace(Regex("\\s+"), " ").take(350)
                        }
                        else -> Unit
                    }
                }

                val outcomeTag = if (result.succeeded) "OK" else "FAILED"
                executedSummaries.add(
                    "${action.type.jsonName}(${action.target.orEmpty()}) -> $outcomeTag: ${result.message}"
                )

                val beforeScreenHash = quickSummary.take(400)
                // Wait until the newly launched app package matches rootInActiveWindow?.packageName (max 700ms).
                AccessibilityBridge.awaitPackageOrScreenChange(
                    expectedPackage = expectedPackage,
                    previousPackage = previousPackage,
                    afterTimestampMs = actionStartMs,
                    timeoutMs = STEP_WAIT_MS
                )
                val afterScreenHash = AccessibilityBridge.getScreenSummary(includeBounds = false).take(400)
                val screenUnchanged = action.type in listOf(AgentActionType.CLICK_TEXT, AgentActionType.SUBMIT_TEXT) &&
                    beforeScreenHash == afterScreenHash

                // Self-healing recovery: on failure or stuck screen, dismiss common popups or scroll down once.
                // Abort gracefully with a clear Telugu/Hindi/English reply after 2 failed recovery attempts.
                if (!result.succeeded || screenUnchanged) {
                    recoveryAttempts += 1
                    if (recoveryAttempts > MAX_RECOVERY_ATTEMPTS) {
                        finalReply = when (preferredLanguage) {
                            VoiceLanguage.TELUGU -> "రెండు సార్లు ప్రయత్నించినా ఈ దశ పూర్తి కాలేదు. దయచేసి స్క్రీన్ చెక్ చేసి మళ్లీ చెప్పండి."
                            VoiceLanguage.ENGLISH -> "I tried recovering twice, but this step couldn't be completed. Please check the screen and try again."
                        }
                        executedSummaries.add("RECOVERY ABORTED after $MAX_RECOVERY_ATTEMPTS attempts")
                        break
                    }

                    val dismissed = AccessibilityBridge.dismissCommonPopup()
                    if (dismissed != null) {
                        executedSummaries.add("SELF-HEAL($recoveryAttempts): dismissed popup \"$dismissed\"")
                        lastActionSignature = null
                        delay(250L)
                    } else {
                        val popupOptions = AccessibilityBridge.getActivePopupOptions(maxItems = 4)
                        if (popupOptions.isNotEmpty()) {
                            val optsText = popupOptions.joinToString(", ")
                            finalReply = when (preferredLanguage) {
                                VoiceLanguage.TELUGU -> "స్క్రీన్‌పై ఆప్షన్లు కనిపిస్తున్నాయి: $optsText. ఏది ఎంచుకోమంటారు?"
                                VoiceLanguage.ENGLISH -> "I see options on screen: $optsText. Which one should I select?"
                            }
                            executedSummaries.add("POPUP OPTIONS: $optsText")
                            break
                        }
                        if (action.type == AgentActionType.CLICK_TEXT) {
                            val scrollRes = AccessibilityBridge.executeAction(
                                context,
                                AgentAction(AgentActionType.SCROLL_DOWN, description = "Self-heal scroll")
                            )
                            executedSummaries.add("SELF-HEAL($recoveryAttempts): scroll_down -> ${if (scrollRes.succeeded) "OK" else "FAILED"}")
                            lastActionSignature = null
                            delay(250L)
                        }
                    }
                } else {
                    recoveryAttempts = 0
                }
                stepIndex += 1
            }
        } catch (e: CancellationException) {
            taskJournal.finish(taskId, "interrupted", "Task cancelled; review before resuming")
            throw e
        } catch (e: Exception) {
            taskJournal.finish(taskId, "failed", e.message ?: "Unexpected agent error")
            throw e
        } finally {
            AgentOverlayBridge.hide()
        }

        val allSucceeded = stepResults.isEmpty() || stepResults.all { it.succeeded }
        taskJournal.finish(
            taskId,
            if (allSucceeded) "completed" else "needs_review",
            finalReply
        )
        val combinedJsonObj = JSONObject().apply {
            put("task_id", taskId)
            put("task_status", if (allSucceeded) "completed" else "needs_review")
            put("goal", goal)
            put("steps_taken", executedSummaries.size)
            put("final_reply", finalReply)
            put("steps", rawStepsJson)
        }
        val combinedJson = combinedJsonObj.toString(2)

        historyRepo.record(
            CommandLogEntity(
                transcript = goal,
                languageCode = preferredLanguage.code,
                intent = "ReAct (${executedSummaries.size} steps)",
                reply = finalReply,
                rawJson = combinedJson,
                source = CommandSource.GEMINI.label,
                modelUsed = GeminiCommandParser.MODEL_NAME,
                succeeded = allSucceeded,
                statusDetail = executedSummaries.joinToString(" • ").ifBlank { finalReply }
            )
        )

        return AutonomousLoopResult(
            goal = goal,
            language = preferredLanguage,
            finalReply = finalReply,
            stepResults = stepResults,
            combinedJson = combinedJson,
            allSucceeded = allSucceeded,
            needsAccessibility = needsAccessibility,
            alreadySpoken = alreadySpoken
        )
    }

    /**
     * Captures a compressed screenshot ONLY when visual understanding helps:
     * shopping options/filters/colors/sizes, long YouTube browsing, sparse unlabeled UIs,
     * or recovering after a failed step. Never captures VoiceAgent's own screen on step 1.
     */
    private fun shouldAttachScreenVision(
        goal: String,
        screenSummary: String,
        stepHistory: List<String>
    ): Boolean {
        if (!AccessibilityBridge.isConnected.value) return false
        val isOwnApp = screenSummary.contains(context.packageName, ignoreCase = true)
        if (isOwnApp && stepHistory.isEmpty()) return false

        // Always inspect visually if the previous step failed so Gemini can recover.
        if (stepHistory.lastOrNull()?.contains("-> FAILED") == true) return true

        val lowerGoal = goal.lowercase()
        val visualKeywords = listOf(
            "filter", "sort", "color", "colour", "size", "shirt", "shoe", "dress", "pant",
            "amazon", "flipkart", "myntra", "meesho", "swiggy", "zomato", "cart", "checkout",
            "order", "buy", "price", "variant", "option", "select", "choose", "pick",
            "icon", "thumbnail", "long video", "video", "photo", "screen", "chudu", "chupinchu",
            "చూడు", "రంగు", "సైజు", "ఫిల్టర్", "కార్ట్", "ఆర్డర్", "वीडियो", "रंग", "फिल्टर"
        )
        if (visualKeywords.any { lowerGoal.contains(it) }) return true

        // Fallback to Vision when screen has very few labeled buttons (likely icons/WebView).
        val hasButtons = screenSummary.contains("\nButtons:")
        if (!hasButtons && !isOwnApp) return true
        val buttonCount = screenSummary
            .substringAfter("\nButtons:", "")
            .substringBefore("\n")
            .split("|")
            .count { it.isNotBlank() }
        return buttonCount in 1..2 && !isOwnApp
    }

    private fun formatActionLabel(action: AgentAction): String {
        val target = action.target?.takeIf { it.isNotBlank() }?.let { " \"$it\"" }.orEmpty()
        return when (action.type) {
            AgentActionType.OPEN_APP -> "Opening$target"
            AgentActionType.OPEN_URL -> "Opening site$target"
            AgentActionType.SEARCH_WEB -> "Web search$target"
            AgentActionType.CLICK_TEXT -> "Clicking$target"
            AgentActionType.TYPE_TEXT -> "Typing$target"
            AgentActionType.SUBMIT_TEXT -> "Submitting$target"
            AgentActionType.COMPOSE_EMAIL -> "Composing email"
            AgentActionType.CREATE_CALENDAR_EVENT -> "Adding event"
            AgentActionType.CREATE_NOTE -> "Saving note"
            AgentActionType.SCAN_NOTE_PHOTO -> "Scanning notebook"
            AgentActionType.SCROLL_DOWN -> "Scrolling down"
            AgentActionType.SCROLL_UP -> "Scrolling up"
            AgentActionType.GO_BACK -> "Going back"
            AgentActionType.GO_HOME -> "Going home"
            AgentActionType.LOCK_SCREEN -> "Locking screen"
            AgentActionType.SEND_SMS -> "Sending SMS"
            AgentActionType.CALL_CONTACT -> "Calling$target"
            AgentActionType.SET_ALARM -> "Setting alarm$target"
            AgentActionType.SET_TIMER -> "Setting timer$target"
            AgentActionType.UNINSTALL_APP -> "Uninstalling$target"
            AgentActionType.TOGGLE_FLASHLIGHT -> "Flashlight$target"
            AgentActionType.OPEN_SETTING -> "Opening$target settings"
            else -> action.type.jsonName
        }
    }

    private fun buildAlreadyOpenedList(
        openedPackages: Set<String>,
        openedUrls: Set<String>
    ): String {
        val items = mutableListOf<String>()
        items.addAll(openedUrls)
        items.addAll(openedPackages)
        return items.joinToString(", ")
    }

    private fun extractDomainKey(rawTarget: String): String? {
        val normalized = AppLauncher.normalizeUrl(rawTarget) ?: return null
        val host = runCatching { Uri.parse(normalized).host }.getOrNull()
            ?.lowercase()
            ?.removePrefix("www.")
            ?.removePrefix("m.")
            ?.removePrefix("in.")
            ?.takeIf { it.isNotBlank() }
        return host
    }

    private fun detectDuplicateOpen(
        action: AgentAction,
        currentAppPackage: String,
        screenSummary: String,
        openedPackages: Set<String>,
        openedUrls: Set<String>
    ): String? {
        val target = action.target.orEmpty().trim()
        if (target.isBlank()) return null

        return when (action.type) {
            AgentActionType.OPEN_APP -> {
                val resolvedPkg = AppLauncher.resolveTargetPackage(context, target)?.lowercase()
                val rawLower = target.lowercase()
                when {
                    resolvedPkg != null && resolvedPkg == currentAppPackage.lowercase() ->
                        "OPEN_APP($target) already active ($currentAppPackage)"
                    resolvedPkg != null && resolvedPkg in openedPackages ->
                        "OPEN_APP($target) already opened in this task"
                    rawLower in openedPackages ->
                        "OPEN_APP($target) already opened in this task"
                    else -> null
                }
            }

            AgentActionType.OPEN_URL -> {
                val host = extractDomainKey(target) ?: target.lowercase()
                val baseName = host.substringBefore('.').takeIf { it.length >= 4 }
                val summaryLower = screenSummary.lowercase()
                when {
                    host in openedUrls ->
                        "OPEN_URL($host) already opened in this task"
                    baseName != null && summaryLower.contains(baseName) &&
                        (currentAppPackage.contains("chrome") || currentAppPackage.contains("browser") ||
                            currentAppPackage.contains("brave") || currentAppPackage.contains("edge") ||
                            currentAppPackage.contains("firefox") || currentAppPackage.contains("samsung")) ->
                        "OPEN_URL($host) already visible in browser"
                    else -> null
                }
            }

            else -> null
        }
    }

    companion object {
        private const val TAG = "ReActRunner"
        const val MAX_STEPS = 10
        const val STEP_WAIT_MS = 700L
        const val LOADING_WAIT_MS = 1_500L
        const val MAX_LOADING_WAITS = 3
        const val MAX_RECOVERY_ATTEMPTS = 2
    }
}

fun AutonomousLoopResult.toSummaryPlan(): ParsedCommandPlan = ParsedCommandPlan(
    intent = "Autonomous ReAct (${stepResults.size} steps)",
    language = language,
    reply = finalReply,
    actions = stepResults.map { it.action },
    rawJson = combinedJson,
    source = CommandSource.GEMINI,
    modelUsed = GeminiCommandParser.MODEL_NAME
)
