package com.example.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import com.example.model.AgentAction
import com.example.model.AgentActionType
import com.example.model.StepResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicLong

object AccessibilityBridge {
    private const val PREFS_NAME = "voiceagent_accessibility_prefs"
    private const val KEY_WAS_EVER_CONNECTED = "was_ever_connected"
    private const val KEY_CONNECTED_AT_MS = "last_connected_at_ms"

    private var serviceRef: WeakReference<VoiceAgentAccessibilityService>? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _wasEverConnected = MutableStateFlow(false)
    val wasEverConnected: StateFlow<Boolean> = _wasEverConnected.asStateFlow()

    private val _activePackage = MutableStateFlow<String?>(null)
    val activePackage: StateFlow<String?> = _activePackage.asStateFlow()

    private val _lastStatus = MutableStateFlow("Accessibility service not connected")
    val lastStatus: StateFlow<String> = _lastStatus.asStateFlow()

    private val windowChangeEvents = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    private val lastWindowChangeAtMs = AtomicLong(0L)
    private val accessibilityScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Launches an Accessibility action on a dedicated isolated coroutine scope so UI automation
     * can NEVER block or cancel the foreground mic service scope.
     */
    fun executeActionAsync(
        context: Context,
        action: AgentAction,
        onComplete: (StepResult) -> Unit = {}
    ): Job = accessibilityScope.launch {
        val result = executeAction(context.applicationContext, action)
        withContext(Dispatchers.Main) {
            onComplete(result)
        }
    }

    fun notifyWindowStateChanged() {
        val now = System.currentTimeMillis()
        lastWindowChangeAtMs.set(now)
        windowChangeEvents.tryEmit(now)
    }

    fun getCurrentWindowPackage(): String? =
        serviceRef?.get()?.getCurrentRootPackageName() ?: _activePackage.value

    /**
     * Waits for TYPE_WINDOW_STATE_CHANGED (including events that fired after [afterTimestampMs]
     * during action execution) or falls back to [timeoutMs] (default 700ms).
     */
    suspend fun awaitNextScreenChange(
        afterTimestampMs: Long = System.currentTimeMillis(),
        timeoutMs: Long = 700L
    ) {
        if (lastWindowChangeAtMs.get() > afterTimestampMs) return
        withTimeoutOrNull(timeoutMs) {
            windowChangeEvents.first { it > afterTimestampMs }
        }
    }

    /**
     * Waits until `rootInActiveWindow?.packageName` matches [expectedPackage] (or changes away
     * from [previousPackage] when [expectedPackage] is unknown), up to [timeoutMs] (default 700ms).
     */
    suspend fun awaitPackageOrScreenChange(
        expectedPackage: String?,
        previousPackage: String?,
        afterTimestampMs: Long = System.currentTimeMillis(),
        timeoutMs: Long = 700L
    ) {
        val deadlineMs = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadlineMs) {
            val currentPkg = serviceRef?.get()?.getCurrentRootPackageName()
            if (!expectedPackage.isNullOrBlank()) {
                if (currentPkg == expectedPackage) return
            } else if (!previousPackage.isNullOrBlank() && !currentPkg.isNullOrBlank() && currentPkg != previousPackage) {
                return
            } else if (expectedPackage.isNullOrBlank() && lastWindowChangeAtMs.get() > afterTimestampMs) {
                return
            }
            val remaining = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L)
            if (remaining <= 0L) return
            delay(minOf(50L, remaining))
        }
    }

    /**
     * Polls active windows until a node matching [textOrId] (text, contentDescription, hint,
     * or viewIdResourceName) appears, or [timeoutMs] expires.
     */
    suspend fun waitForNode(
        textOrId: String,
        timeoutMs: Long = 5_000L,
        pollIntervalMs: Long = 200L
    ): Boolean {
        val clean = textOrId.trim()
        if (clean.isBlank()) return false
        val deadlineMs = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadlineMs) {
            val svc = serviceRef?.get() ?: return false
            if (runCatching { svc.hasNodeMatching(clean) }.getOrDefault(false)) {
                return true
            }
            val remaining = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L)
            if (remaining <= 0L) break
            delay(minOf(pollIntervalMs, remaining))
        }
        return false
    }

    /**
     * Safely retries a flaky UI action (e.g., during slow app launch or ColorOS animations)
     * up to [maxRetries] times with [backoffMs] delay between attempts.
     */
    suspend fun executeWithRetry(
        maxRetries: Int = 2,
        backoffMs: Long = 300L,
        block: suspend () -> Boolean
    ): Boolean {
        var attempt = 0
        while (attempt <= maxRetries) {
            if (runCatching { block() }.getOrDefault(false)) {
                return true
            }
            attempt++
            if (attempt <= maxRetries) {
                delay(backoffMs)
            }
        }
        return false
    }

    fun attach(service: VoiceAgentAccessibilityService) {
        serviceRef = WeakReference(service)
        _isConnected.value = true
        _wasEverConnected.value = true
        _lastStatus.value = "Control service active"
        service.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WAS_EVER_CONNECTED, true)
            .putLong(KEY_CONNECTED_AT_MS, System.currentTimeMillis())
            .apply()
    }

    fun detach(service: VoiceAgentAccessibilityService) {
        if (serviceRef?.get() === service) {
            serviceRef = null
        }
        _isConnected.value = false
        _lastStatus.value = "Accessibility service disconnected"
    }

    fun syncPersistedStatus(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val everConnected = prefs.getBoolean(KEY_WAS_EVER_CONNECTED, false) || _isConnected.value
        _wasEverConnected.value = everConnected
        return everConnected
    }

    fun updateActivePackage(packageName: String?) {
        if (!packageName.isNullOrBlank()) {
            _activePackage.value = packageName
        }
    }

    fun isServiceEnabledInSettings(context: Context): Boolean {
        val expectedComponent = ComponentName(context, VoiceAgentAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val enabled = ComponentName.unflattenFromString(splitter.next())
            if (enabled != null && enabled == expectedComponent) {
                return true
            }
        }
        return false
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun triggerPaymentMode(context: Context): Boolean {
        val svc = serviceRef?.get()
        if (svc != null) {
            val disabled = svc.disableForPaymentMode()
            if (disabled) {
                _lastStatus.value = "Payment Mode ON — Accessibility paused for UPI apps"
                return true
            }
        }
        return if (isServiceEnabledInSettings(context)) {
            runCatching { openAccessibilitySettings(context) }
            false
        } else {
            _lastStatus.value = "Payment Mode ON — Accessibility already off"
            true
        }
    }

    fun readCurrentScreenSummary(): String? = serviceRef?.get()?.collectReadableScreenText()

    fun getScreenSummary(includeBounds: Boolean = false): String =
        serviceRef?.get()?.getScreenSummary(includeBounds = includeBounds)
            ?: "Accessibility service not connected (no screen access)."

    fun isScreenLoading(): Boolean =
        serviceRef?.get()?.isScreenLoading() == true

    fun clickSearchIcon(): String? =
        serviceRef?.get()?.clickSearchIcon()

    fun toggleSplitScreen(): Boolean =
        serviceRef?.get()?.toggleSplitScreen() == true

    fun openQuickSettingsGlobal(): Boolean =
        serviceRef?.get()?.openQuickSettings() == true

    /**
     * Tier 2 ColorOS fallback: taps the Settings top search bar and enters [query]
     * so protected/vendor submenus (App Lock, Private Safe, Clone Apps, RAM Expansion,
     * Refresh rate, Hotspot, Permissions) appear immediately. Never enters passwords/PINs.
     */
    suspend fun searchInsideSettings(query: String): Boolean {
        val service = serviceRef?.get() ?: return false
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return false
        return runCatching {
            val clickedSearch = service.clickSearchIcon() != null ||
                service.clickByText("Search") ||
                service.clickByText("Search settings")
            if (clickedSearch) {
                delay(260L)
            }
            val submitted = service.submitText(cleanQuery)
            if (submitted.succeeded) {
                recordStatus("Searched Settings for \"$cleanQuery\"")
                true
            } else {
                val typed = service.typeText(cleanQuery)
                if (typed) recordStatus("Typed \"$cleanQuery\" in Settings search")
                typed
            }
        }.getOrDefault(false)
    }

    fun getActivePopupOptions(maxItems: Int = 6): List<String> =
        serviceRef?.get()?.getActivePopupOptions(maxItems).orEmpty()

    /**
     * Attempts to dismiss common blocking popups/prompts (permissions, "Not now", "Skip", "Later")
     * during self-healing ReAct recovery. Returns the label clicked, or null if none matched.
     */
    fun dismissCommonPopup(): String? {
        val service = serviceRef?.get() ?: return null
        val popupLabels = listOf(
            "While using the app", "Allow", "Not now", "No thanks", "Skip",
            "Dismiss", "Later", "Maybe later", "Got it", "Close", "Continue", "OK",
            "వద్దు", "దాటవేయి", "సరే", "అనుమతించు"
        )
        for (label in popupLabels) {
            if (runCatching { service.clickByText(label) }.getOrDefault(false)) {
                recordStatus("Dismissed popup \"$label\"")
                return label
            }
        }
        return null
    }

    suspend fun captureScreenVisionBase64(): String? =
        serviceRef?.get()?.captureScreenshotBase64()

    suspend fun executeAction(context: Context, action: AgentAction): StepResult {
        val service = serviceRef?.get()
        return when (action.type) {
            AgentActionType.OPEN_APP -> {
                val appName = action.target.orEmpty().ifBlank { "Settings" }
                val res = AppLauncher.openAppByName(context, appName)
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.UNINSTALL_APP -> {
                val res = InstalledAppsRepository.requestUninstall(context, action.target.orEmpty())
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.OPEN_SETTING -> {
                val rawTarget = action.target.orEmpty()
                val res = if (rawTarget.startsWith("oppo:") ||
                    rawTarget.startsWith("oppo_pkg:") ||
                    rawTarget.startsWith("oppo_tutor:")
                ) {
                    OppoReno16SettingsCatalog.executeEncodedTarget(context, rawTarget)
                } else {
                    SystemSettingsHelper.openSetting(context, rawTarget)
                }
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.TOGGLE_FLASHLIGHT -> {
                val res = SystemControlManager.controlFlashlight(context, action.target)
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.SET_VOLUME -> {
                val res = SystemSettingsHelper.adjustVolumeStream(context, action.target)
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.SET_BRIGHTNESS -> {
                val res = SystemControlManager.adjustBrightness(context, action.target)
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.SET_ALARM -> {
                val res = SystemControlManager.setAlarm(context, action.target)
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.SET_TIMER -> {
                val res = SystemControlManager.setTimer(context, action.target)
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.LOCK_SCREEN -> {
                if (service == null) return needsService(action)
                val ok = service.lockScreen()
                val msg = if (ok) "Phone locked" else "Lock screen requires Android 9 or newer."
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.DIAL_NUMBER -> {
                val res = AppLauncher.dialNumber(context, action.target.orEmpty())
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.CALL_CONTACT -> {
                val res = ContactsHelper.callContactAsync(context, action.target.orEmpty())
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.END_CALL -> {
                val lang = com.example.model.VoiceLanguage.fromCode(action.target)
                val res = ContactsHelper.endCurrentCall(context, lang)
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.READ_CONTACT_NUMBER -> {
                val parts = action.target.orEmpty().split("||", limit = 2)
                val contactName = parts.getOrNull(0).orEmpty()
                val lang = com.example.model.VoiceLanguage.fromCode(parts.getOrNull(1))
                val res = ContactsHelper.readContactNumber(context, contactName, lang)
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.SEND_SMS -> {
                val res = PersonalToolsManager.sendSms(context, action.target.orEmpty())
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.COMPOSE_EMAIL -> {
                val res = SkyDiveToolsManager.composeEmail(context, action.target.orEmpty())
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.CREATE_CALENDAR_EVENT -> {
                val res = SkyDiveToolsManager.createCalendarEvent(context, action.target.orEmpty())
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.CREATE_NOTE -> {
                val res = SkyDiveToolsManager.saveTextToNotes(context, action.target.orEmpty())
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.SCAN_NOTE_PHOTO -> {
                NoteOcrBridge.requestCameraCapture(context)
                val msg = "Opening Camera to scan your notebook into Notes"
                recordStatus(msg)
                StepResult(action, true, msg)
            }

            AgentActionType.SEARCH_YOUTUBE -> {
                val res = AppLauncher.searchYouTube(context, action.target.orEmpty())
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.OPEN_WHATSAPP_CHAT -> {
                val res = AppLauncher.openWhatsAppChat(context, action.target.orEmpty())
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.GET_TIME -> {
                val lang = com.example.model.VoiceLanguage.fromCode(action.target)
                val msg = SystemControlManager.getCurrentTimeReply(lang)
                recordStatus(msg)
                StepResult(action, true, msg)
            }

            AgentActionType.GET_DATE -> {
                val lang = com.example.model.VoiceLanguage.fromCode(action.target)
                val msg = SystemControlManager.getCurrentDateReply(lang)
                recordStatus(msg)
                StepResult(action, true, msg)
            }

            AgentActionType.GET_DAY -> {
                val lang = com.example.model.VoiceLanguage.fromCode(action.target)
                val msg = SystemControlManager.getCurrentDayReply(lang)
                recordStatus(msg)
                StepResult(action, true, msg)
            }

            AgentActionType.GET_BATTERY -> {
                val lang = com.example.model.VoiceLanguage.fromCode(action.target)
                val msg = SystemControlManager.getBatteryReply(context, lang)
                recordStatus(msg)
                StepResult(action, true, msg)
            }

            AgentActionType.SPEAK_ONLY, AgentActionType.DONE -> {
                StepResult(action, true, action.description.ifBlank { "Done" })
            }

            AgentActionType.CLICK_TEXT -> {
                if (service == null) return needsService(action)
                val query = action.target.orEmpty().trim()
                if (query.isBlank()) {
                    return StepResult(action, false, "No button text specified.")
                }
                // Support coordinate tap "@x,y" (0..1000 normalized) for unlabeled icons detected via Screen Vision.
                if (query.startsWith("@") && query.contains(",")) {
                    val coords = query.removePrefix("@").split(",")
                    val x = coords.getOrNull(0)?.trim()?.toFloatOrNull()
                    val y = coords.getOrNull(1)?.trim()?.toFloatOrNull()
                    if (x != null && y != null) {
                        val tapped = service.clickAtCoordinate(x, y)
                        val msg = if (tapped) "Tapped icon at ($x, $y)" else "Could not tap at ($x, $y)."
                        recordStatus(msg)
                        return StepResult(action, tapped, msg)
                    }
                }
                FloatingBubbleBridge.update(stepStatus = "Waiting for \"$query\"...")
                val ok = executeWithRetry(maxRetries = 2, backoffMs = 300L) {
                    if (service.clickByText(query)) return@executeWithRetry true
                    // Wait briefly for slow app loads before next retry
                    waitForNode(query, timeoutMs = 1_500L, pollIntervalMs = 200L) && service.clickByText(query)
                }
                val msg = if (ok) "Clicked \"$query\"" else "Could not find \"$query\" on screen."
                recordStatus(msg)
                FloatingBubbleBridge.update(stepStatus = if (ok) "Tapped \"$query\"" else "")
                StepResult(action, ok, msg)
            }

            AgentActionType.SCROLL_DOWN -> {
                if (service == null) return needsService(action)
                val ok = executeWithRetry(maxRetries = 2, backoffMs = 300L) { service.scrollForward() }
                val msg = if (ok) "Scrolled down" else "Unable to scroll down."
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.SCROLL_UP -> {
                if (service == null) return needsService(action)
                val ok = executeWithRetry(maxRetries = 2, backoffMs = 300L) { service.scrollBackward() }
                val msg = if (ok) "Scrolled up" else "Unable to scroll up."
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.SWIPE_LEFT -> {
                if (service == null) return needsService(action)
                val ok = service.swipeLeft()
                val msg = if (ok) "Swiped left" else "Unable to swipe left."
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.SWIPE_RIGHT -> {
                if (service == null) return needsService(action)
                val ok = service.swipeRight()
                val msg = if (ok) "Swiped right" else "Unable to swipe right."
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.GO_BACK -> {
                if (service == null) return needsService(action)
                val ok = service.goBack()
                val msg = if (ok) "Navigated back" else "Could not go back."
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.GO_HOME -> {
                if (service == null) return needsService(action)
                val ok = service.goHome()
                val msg = if (ok) "Went to Home screen" else "Could not go home."
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.OPEN_RECENTS -> {
                if (service == null) return needsService(action)
                val ok = service.openRecents()
                val msg = if (ok) "Opened Recent apps" else "Could not open Recent apps."
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.OPEN_NOTIFICATIONS -> {
                if (service == null) return needsService(action)
                val ok = service.openNotifications()
                val msg = if (ok) "Opened Notifications" else "Could not open Notifications."
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.OPEN_QUICK_SETTINGS -> {
                if (service == null) return needsService(action)
                val ok = service.openQuickSettings()
                val msg = if (ok) "Opened Quick Settings" else "Could not open Quick Settings."
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.TAKE_SCREENSHOT -> {
                if (service == null) return needsService(action)
                val ok = service.takeScreenCapture()
                val msg = if (ok) "Captured screenshot" else "Screenshot requires Android 9 or newer."
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.TYPE_TEXT -> {
                if (service == null) return needsService(action)
                val text = action.target.orEmpty()
                val ok = executeWithRetry(maxRetries = 2, backoffMs = 300L) { service.typeText(text) }
                val msg = if (ok) "Typed \"$text\"" else "No focused text field found."
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.SUBMIT_TEXT -> {
                if (service == null) return needsService(action)
                val text = action.target.orEmpty()
                var lastRes = VoiceAgentAccessibilityService.SubmitResult(false, "No editable input found.")
                val ok = executeWithRetry(maxRetries = 2, backoffMs = 300L) {
                    val res = service.submitText(text)
                    lastRes = res
                    res.succeeded
                }
                recordStatus(lastRes.message)
                StepResult(action, ok, lastRes.message)
            }

            AgentActionType.OPEN_URL -> {
                val res = AppLauncher.openUrl(context, action.target.orEmpty())
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.SEARCH_WEB -> {
                val res = AppLauncher.searchWeb(context, action.target.orEmpty())
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.READ_SCREEN -> {
                if (service == null) return needsService(action)
                val text = service.collectReadableScreenText()
                val msg = if (text.isNotBlank()) text else "No readable text found on screen."
                recordStatus("Read screen content")
                StepResult(action, text.isNotBlank(), msg)
            }

            AgentActionType.READ_NOTIFICATIONS -> {
                val (ok, msg) = MessageInboxStore.buildReadMessagesReply(
                    context,
                    com.example.model.VoiceLanguage.fromCode(action.target)
                )
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.REPLY_NOTIFICATION -> {
                val parts = action.target.orEmpty().split("||", limit = 2)
                val lang = com.example.model.VoiceLanguage.fromCode(parts.getOrNull(0))
                val text = parts.getOrNull(1) ?: action.target.orEmpty()
                val (ok, msg) = MessageInboxStore.replyToLatest(context, text, lang)
                recordStatus(msg)
                StepResult(action, ok, msg)
            }

            AgentActionType.SET_RINGER_MODE -> {
                val res = SystemControlManager.setRingerMode(context, action.target)
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.SET_RING_VOLUME -> {
                val res = SystemControlManager.adjustRingVolume(context, action.target)
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.TOGGLE_DND -> {
                val res = SystemControlManager.toggleDnd(context, action.target)
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.DESCRIBE_CAMERA_VIEW -> {
                NoteOcrBridge.requestCameraCapture(
                    context = context,
                    purpose = CameraCapturePurpose.CAMERA_VISION,
                    prompt = action.target.orEmpty()
                )
                val msg = action.description.ifBlank { "Opening camera to look at what's in front of you." }
                recordStatus(msg)
                StepResult(action, true, msg)
            }

            AgentActionType.MORNING_BRIEFING -> {
                val msg = action.description.ifBlank { action.target.orEmpty().ifBlank { "Good morning!" } }
                recordStatus("Morning briefing")
                StepResult(action, true, msg)
            }

            AgentActionType.LOCAL_DEVICE_CONTROL -> {
                val res = LocalDeviceController.getInstance(context)
                    .executeEncodedTarget(action.target.orEmpty())
                recordStatus(res.message)
                StepResult(action, res.succeeded, res.message)
            }

            AgentActionType.RUN_ROUTINE,
            AgentActionType.SUMMARIZE_SCREEN,
            AgentActionType.ADD_EXPENSE,
            AgentActionType.QUERY_EXPENSES,
            AgentActionType.READ_NOTES -> {
                StepResult(action, true, action.description.ifBlank { action.target.orEmpty().ifBlank { "Done" } })
            }
        }
    }

    private fun needsService(action: AgentAction): StepResult {
        val msg = "Enable VoiceAgent Control Service in Settings to perform ${action.type.jsonName}."
        recordStatus(msg)
        return StepResult(action, false, msg, needsAccessibility = true)
    }

    private fun recordStatus(msg: String) {
        _lastStatus.value = msg
    }
}
