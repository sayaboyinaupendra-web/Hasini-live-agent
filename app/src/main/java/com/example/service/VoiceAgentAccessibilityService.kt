package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class VoiceAgentAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityBridge.attach(this)
        Log.i(TAG, "VoiceAgentAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank() && pkg != packageName) {
            AccessibilityBridge.updateActivePackage(pkg)
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                AccessibilityBridge.notifyWindowStateChanged()
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "VoiceAgentAccessibilityService interrupted")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        AccessibilityBridge.detach(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        AccessibilityBridge.detach(this)
        super.onDestroy()
    }

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    fun toggleSplitScreen(): Boolean = performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)

    fun takeScreenCapture(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else {
            false
        }
    }

    fun lockScreen(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            false
        }
    }

    data class SubmitResult(val succeeded: Boolean, val message: String)

    fun clickByText(query: String): Boolean {
        val roots = getCandidateWindowRoots()
        if (roots.isEmpty()) return false
        val normalized = query.trim().lowercase()
        if (normalized.isBlank()) return false

        // Scan every active window (pop-up menus, AlertDialogs, PopupWindows, bottom sheets, spinners first)
        // Prioritize: visible exact clickable -> visible exact -> visible partial clickable -> visible partial -> any exact -> any partial
        val match = findAcrossRoots(roots, normalized, exactMatch = true, requireVisible = true, preferClickable = true)
            ?: findAcrossRoots(roots, normalized, exactMatch = true, requireVisible = true, preferClickable = false)
            ?: findAcrossRoots(roots, normalized, exactMatch = false, requireVisible = true, preferClickable = true)
            ?: findAcrossRoots(roots, normalized, exactMatch = false, requireVisible = true, preferClickable = false)
            ?: findAcrossRoots(roots, normalized, exactMatch = true, requireVisible = false, preferClickable = false)
            ?: findAcrossRoots(roots, normalized, exactMatch = false, requireVisible = false, preferClickable = false)
            ?: return false

        return performClickOrTap(match)
    }

    fun hasNodeMatching(textOrId: String): Boolean {
        val roots = getCandidateWindowRoots()
        if (roots.isEmpty()) return false
        val normalized = textOrId.trim().lowercase()
        if (normalized.isBlank()) return false
        for (root in roots) {
            if (containsNodeTextOrId(root, normalized)) return true
        }
        return false
    }

    private fun containsNodeTextOrId(node: AccessibilityNodeInfo, normalizedQuery: String): Boolean {
        if (node.isVisibleToUser) {
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            if (viewId.isNotEmpty() && viewId.contains(normalizedQuery)) return true
            if (nodeLabels(node).any { it.lowercase().contains(normalizedQuery) }) return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (containsNodeTextOrId(child, normalizedQuery)) return true
        }
        return false
    }

    private fun findAcrossRoots(
        roots: List<AccessibilityNodeInfo>,
        normalizedQuery: String,
        exactMatch: Boolean,
        requireVisible: Boolean,
        preferClickable: Boolean
    ): AccessibilityNodeInfo? {
        for (root in roots) {
            val found = findNodeMatchingText(root, normalizedQuery, exactMatch, requireVisible, preferClickable)
            if (found != null) return found
        }
        return null
    }

    /**
     * Returns all interactive window roots ordered so pop-up menus, AlertDialogs, PopupWindows,
     * dropdowns/spinners, and bottom sheets are inspected BEFORE the underlying app window.
     */
    private fun getCandidateWindowRoots(): List<AccessibilityNodeInfo> {
        val activeRoot = rootInActiveWindow
        val ordered = mutableListOf<AccessibilityNodeInfo>()
        val seenIds = HashSet<Int>()

        val allWindows = runCatching { windows }.getOrNull().orEmpty()
        // Highest layer first so foreground dialogs/popups always win over background screens
        val prioritized = allWindows.sortedWith(
            compareByDescending<android.view.accessibility.AccessibilityWindowInfo> { it.isActive }
                .thenByDescending { it.isFocused }
                .thenByDescending { it.layer }
        )

        for (win in prioritized) {
            val winRoot = runCatching { win.root }.getOrNull() ?: continue
            val pkg = winRoot.packageName?.toString().orEmpty()
            if (pkg == packageName) continue
            val hash = winRoot.hashCode()
            if (seenIds.add(hash)) {
                ordered.add(winRoot)
            }
        }
        if (activeRoot != null) {
            val pkg = activeRoot.packageName?.toString().orEmpty()
            if (pkg != packageName && seenIds.add(activeRoot.hashCode())) {
                ordered.add(0, activeRoot)
            }
        }
        return ordered
    }

    /**
     * Detects visible clickable options inside a pop-up menu, AlertDialog, bottom sheet,
     * or permission prompt (when multiple windows or dialog containers are present).
     */
    fun getActivePopupOptions(maxItems: Int = 6): List<String> {
        val roots = getCandidateWindowRoots()
        if (roots.isEmpty()) return emptyList()

        // Prefer a secondary/popup window if present; otherwise detect dialog-like container on main root
        val targetRoot = if (roots.size > 1) {
            roots.first()
        } else {
            val main = roots.first()
            if (!looksLikeDialogOrSheet(main)) return emptyList()
            main
        }

        val collected = LinkedHashSet<String>()
        collectClickableOptionsRecursive(targetRoot, collected, maxItems)
        return collected.toList()
    }

    private fun looksLikeDialogOrSheet(node: AccessibilityNodeInfo): Boolean {
        val cls = node.className?.toString()?.lowercase().orEmpty()
        if (cls.contains("dialog") || cls.contains("popup") || cls.contains("bottomsheet") || cls.contains("listview") || cls.contains("menu")) {
            return true
        }
        val textBlob = buildString {
            node.text?.let { append(it).append(' ') }
            node.contentDescription?.let { append(it) }
        }.lowercase()
        val promptHints = listOf("allow ", "deny", "while using the app", "only this time", "don't allow", "not now", "cancel", "skip")
        if (promptHints.any { textBlob.contains(it) }) return true
        for (i in 0 until node.childCount.coerceAtMost(12)) {
            val child = node.getChild(i) ?: continue
            if (looksLikeDialogOrSheet(child)) return true
        }
        return false
    }

    private fun collectClickableOptionsRecursive(
        node: AccessibilityNodeInfo,
        out: MutableSet<String>,
        maxItems: Int
    ) {
        if (out.size >= maxItems) return
        if (!node.isVisibleToUser) return
        if (node.isClickable) {
            val label = nodeLabels(node).firstOrNull()?.take(36)?.trim().orEmpty()
            if (label.length in 1..36) {
                out.add(label)
            }
        }
        for (i in 0 until node.childCount) {
            if (out.size >= maxItems) return
            val child = node.getChild(i) ?: continue
            collectClickableOptionsRecursive(child, out, maxItems)
        }
    }

    private fun performClickOrTap(match: AccessibilityNodeInfo): Boolean {
        // Walk up to the nearest clickable ancestor if the matched text node itself isn't clickable.
        var candidate: AccessibilityNodeInfo? = match
        while (candidate != null) {
            if (candidate.isClickable) {
                if (candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
            }
            candidate = candidate.parent
        }

        // Fallback: dispatch tap gesture at the node's visual center.
        val bounds = Rect()
        match.getBoundsInScreen(bounds)
        if (!bounds.isEmpty) {
            return dispatchTap(bounds.exactCenterX(), bounds.exactCenterY())
        }
        return false
    }

    enum class SwipeDirection(val label: String) {
        SWIPE_LEFT("Swipe Left (right→left 0.8→0.2)"),
        SWIPE_RIGHT("Swipe Right (left→right 0.2→0.8)"),
        SCROLL_DOWN("Scroll Down (bottom→top 0.75→0.25)"),
        SCROLL_UP("Scroll Up (top→bottom 0.25→0.75)")
    }

    fun scrollForward(): Boolean {
        val dispatched = dispatchDirectionalSwipe(SwipeDirection.SCROLL_DOWN)
        if (dispatched) return true
        val root = rootInActiveWindow ?: return false
        val scrollable = findScrollableNode(root, AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD.id)
        val ok = scrollable?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true
        if (ok) {
            com.example.data.GeminiDiagnosticsLog.recordGestureStatus("Scroll Down (ACTION_SCROLL_FORWARD)")
        }
        return ok
    }

    fun scrollBackward(): Boolean {
        val dispatched = dispatchDirectionalSwipe(SwipeDirection.SCROLL_UP)
        if (dispatched) return true
        val root = rootInActiveWindow ?: return false
        val scrollable = findScrollableNode(root, AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD.id)
        val ok = scrollable?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) == true
        if (ok) {
            com.example.data.GeminiDiagnosticsLog.recordGestureStatus("Scroll Up (ACTION_SCROLL_BACKWARD)")
        }
        return ok
    }

    fun swipeLeft(): Boolean = dispatchDirectionalSwipe(SwipeDirection.SWIPE_LEFT)

    fun swipeRight(): Boolean = dispatchDirectionalSwipe(SwipeDirection.SWIPE_RIGHT)

    fun typeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findBestEditableNode(root) ?: return false
        return applyTextToNode(target, text)
    }

    /**
     * Sets [text] on the focused/editable input node via ACTION_SET_TEXT and immediately triggers
     * ACTION_IME_ENTER (API 30+) or falls back to clicking a visible Search/Send/Go/Submit button.
     */
    fun submitText(text: String): SubmitResult {
        val root = rootInActiveWindow ?: return SubmitResult(false, "No active window found.")
        val target = findBestEditableNode(root)
            ?: return SubmitResult(false, "No editable search or input field found on screen.")

        val textSet = applyTextToNode(target, text)
        if (!textSet) {
            return SubmitResult(false, "Could not set text in the active input field.")
        }

        // 1. Primary: ACTION_IME_ENTER on Android 11 (API 30+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val imeEnterId = AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id
            val supportsIme = target.actionList.any { it.id == imeEnterId }
            if (supportsIme && target.performAction(imeEnterId)) {
                return SubmitResult(true, "Typed \"$text\" and pressed Enter")
            }
            // Attempt even if not explicitly advertised (some WebViews/browsers still accept it).
            if (target.performAction(imeEnterId)) {
                return SubmitResult(true, "Typed \"$text\" and pressed Enter")
            }
        }

        // 2. Fallback: Click visible Search / Send / Go / Submit / Done / Enter button
        val submitButton = findSubmitButton(root, excludeNode = target)
        if (submitButton != null && performClickOrTap(submitButton)) {
            val label = nodeLabels(submitButton).firstOrNull()?.take(24) ?: "submit button"
            return SubmitResult(true, "Typed \"$text\" and clicked \"$label\"")
        }

        return SubmitResult(true, "Typed \"$text\" (submit button not found)")
    }

    private fun applyTextToNode(target: AccessibilityNodeInfo, text: String): Boolean {
        if (!target.isFocused) {
            target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /**
     * Captures the current screen on Android 11+ (API 30+) using AccessibilityService.takeScreenshot,
     * downscales to ~[targetWidth]px width, compresses as JPEG [jpegQuality]%, and returns Base64.
     * Returns null safely on older OS versions or FLAG_SECURE windows.
     */
    suspend fun captureScreenshotBase64(
        targetWidth: Int = SkyDiveToolsManager.DEFAULT_VISION_WIDTH,
        jpegQuality: Int = SkyDiveToolsManager.DEFAULT_JPEG_QUALITY
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null

        return withTimeoutOrNull(2_000L) {
            suspendCancellableCoroutine { cont ->
                try {
                    takeScreenshot(
                        Display.DEFAULT_DISPLAY,
                        mainExecutor,
                        object : TakeScreenshotCallback {
                            override fun onSuccess(screenshot: ScreenshotResult) {
                                val buffer = screenshot.hardwareBuffer
                                var softBitmap: Bitmap? = null
                                val encoded = try {
                                    val wrapped = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                                    if (wrapped != null) {
                                        softBitmap = wrapped.copy(Bitmap.Config.ARGB_8888, false)
                                        wrapped.recycle()
                                        softBitmap?.let {
                                            SkyDiveToolsManager.compressBitmapToBase64(
                                                bitmap = it,
                                                targetWidth = targetWidth,
                                                jpegQuality = jpegQuality
                                            )
                                        }
                                    } else {
                                        null
                                    }
                                } catch (e: Exception) {
                                    Log.w(TAG, "Failed to encode screenshot bitmap", e)
                                    null
                                } finally {
                                    softBitmap?.recycle()
                                    buffer.close()
                                }
                                if (cont.isActive) cont.resume(encoded)
                            }

                            override fun onFailure(errorCode: Int) {
                                Log.w(TAG, "takeScreenshot failed with code=$errorCode")
                                if (cont.isActive) cont.resume(null)
                            }
                        }
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "takeScreenshot threw exception", e)
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    /**
     * Taps at either normalized coordinates (0..1000 scale) or absolute screen coordinates.
     */
    fun clickAtCoordinate(rawX: Float, rawY: Float): Boolean {
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat().coerceAtLeast(1f)
        val h = metrics.heightPixels.toFloat().coerceAtLeast(1f)
        val x = if (rawX in 0f..1000f && w > 1000f) (rawX / 1000f) * w else rawX.coerceIn(1f, w - 1f)
        val y = if (rawY in 0f..1000f && h > 1000f) (rawY / 1000f) * h else rawY.coerceIn(1f, h - 1f)
        return dispatchTap(x, y)
    }

    fun collectReadableScreenText(maxItems: Int = 20): String {
        val roots = getCandidateWindowRoots()
        if (roots.isEmpty()) return ""
        val collected = LinkedHashSet<String>()
        for (root in roots) {
            collectTextRecursive(root, collected, maxItems)
            if (collected.size >= maxItems) break
        }
        return collected.joinToString(separator = ", ")
    }

    fun getCurrentRootPackageName(): String? =
        rootInActiveWindow?.packageName?.toString()?.takeIf { it.isNotBlank() }

    /**
     * Returns true when the current active screen appears to be loading (visible ProgressBar/spinner
     * or very few meaningful visible text/clickable/editable nodes).
     */
    fun isScreenLoading(): Boolean {
        val root = rootInActiveWindow ?: return false
        val stats = ScreenInspectStats()
        inspectLoadingRecursive(root, stats)
        return stats.hasProgressBar || (stats.meaningfulNodes < 3 && !stats.hasEditable)
    }

    /**
     * Prioritizes clicking an in-app Search icon/button/bar matching contentDescription, text,
     * or hintText containing "Search", "Q" (exact/standalone), "Find", or "Movies".
     */
    fun clickSearchIcon(): String? {
        val root = rootInActiveWindow ?: return null
        val match = findSearchNode(root, SearchTier.EXACT_SEARCH)
            ?: findSearchNode(root, SearchTier.CONTAINS_SEARCH_OR_FIND)
            ?: findSearchNode(root, SearchTier.EXACT_Q)
            ?: findSearchNode(root, SearchTier.CONTAINS_MOVIES)
            ?: return null

        val label = nodeLabels(match).firstOrNull()?.take(36) ?: "Search"
        return if (performClickOrTap(match)) label else null
    }

    private enum class SearchTier {
        EXACT_SEARCH,
        CONTAINS_SEARCH_OR_FIND,
        EXACT_Q,
        CONTAINS_MOVIES
    }

    private data class ScreenInspectStats(
        var hasProgressBar: Boolean = false,
        var hasEditable: Boolean = false,
        var meaningfulNodes: Int = 0
    )

    private fun inspectLoadingRecursive(node: AccessibilityNodeInfo, stats: ScreenInspectStats) {
        if (stats.hasProgressBar && stats.meaningfulNodes >= 6) return
        if (!node.isVisibleToUser) return

        val cls = node.className?.toString()?.lowercase().orEmpty()
        if (cls.contains("progressbar") || cls.contains("spinner") || cls.contains("circularprogress")) {
            stats.hasProgressBar = true
        }
        if (node.isEditable) {
            stats.hasEditable = true
            stats.meaningfulNodes++
        } else {
            val hasLabel = nodeLabels(node).any { it.length >= 2 }
            if (hasLabel || node.isClickable) {
                stats.meaningfulNodes++
            }
        }
        for (i in 0 until node.childCount) {
            if (stats.hasProgressBar && stats.meaningfulNodes >= 6) return
            val child = node.getChild(i) ?: continue
            inspectLoadingRecursive(child, stats)
        }
    }

    private fun findSearchNode(node: AccessibilityNodeInfo, tier: SearchTier): AccessibilityNodeInfo? {
        if (node.isVisibleToUser) {
            val labels = nodeLabels(node)
            val matched = labels.any { raw ->
                val v = raw.trim().lowercase()
                when (tier) {
                    SearchTier.EXACT_SEARCH -> v == "search" || v == "find" || v == "search movies"
                    SearchTier.CONTAINS_SEARCH_OR_FIND ->
                        v.contains("search") || v.contains("find")
                    SearchTier.EXACT_Q -> v == "q" || v == "🔍"
                    SearchTier.CONTAINS_MOVIES -> v.contains("movies") || v == "movie"
                }
            }
            if (matched && (node.isClickable || node.isEditable || hasClickableAncestor(node))) {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findSearchNode(child, tier)
            if (found != null) return found
        }
        return null
    }

    /**
     * Compact screen vision summary trimmed to essential clickable buttons and editable fields
     * to keep Gemini prompts small and low-latency. When [includeBounds] is true (Vision mode),
     * appends compact normalized [x,y] centers (0..1000 scale) for clickable items and unlabeled icons.
     */
    fun getScreenSummary(includeBounds: Boolean = false): String {
        val root = rootInActiveWindow ?: return "No active window"
        val pkg = root.packageName?.toString().orEmpty().ifBlank { "unknown" }
        val appLabel = try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai)?.toString().orEmpty().ifBlank { pkg.substringAfterLast('.') }
        } catch (_: Exception) {
            pkg.substringAfterLast('.')
        }

        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels.toFloat().coerceAtLeast(1f)
        val screenH = metrics.heightPixels.toFloat().coerceAtLeast(1f)
        val clickables = LinkedHashSet<String>()
        val inputs = LinkedHashSet<String>()
        val fallbackLabels = LinkedHashSet<String>()
        collectStructuredRecursive(root, clickables, inputs, fallbackLabels, includeBounds, screenW, screenH)

        val stats = ScreenInspectStats()
        inspectLoadingRecursive(root, stats)
        val isLoading = stats.hasProgressBar || (clickables.isEmpty() && inputs.isEmpty() && fallbackLabels.size < 3)

        val popupOptions = runCatching { getActivePopupOptions(maxItems = 6) }.getOrDefault(emptyList())
        return buildString {
            append("App: $appLabel ($pkg)")
            if (popupOptions.isNotEmpty()) {
                append("\nPopupOptions: ${popupOptions.joinToString("|")}")
            }
            if (isLoading) {
                append("\nState: LOADING")
            }
            if (clickables.isNotEmpty()) {
                append("\nButtons: ${clickables.joinToString("|")}")
            }
            if (inputs.isNotEmpty()) {
                append("\nInputs: ${inputs.joinToString("|")}")
            }
            if (clickables.isEmpty() && inputs.isEmpty() && fallbackLabels.isNotEmpty()) {
                append("\nText: ${fallbackLabels.joinToString("|")}")
            }
        }
    }

    private fun collectStructuredRecursive(
        node: AccessibilityNodeInfo,
        clickables: MutableSet<String>,
        inputs: MutableSet<String>,
        labels: MutableSet<String>,
        includeBounds: Boolean,
        screenW: Float,
        screenH: Float
    ) {
        val maxButtons = if (includeBounds) 18 else 14
        if (clickables.size >= maxButtons && inputs.size >= 5) return
        if (!node.isVisibleToUser) return

        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()?.trim().orEmpty()
        } else {
            ""
        }
        val bestLabel = text.ifBlank { desc }.ifBlank { hint }

        val boundsSuffix = if (includeBounds) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty) {
                val nx = ((rect.exactCenterX() / screenW) * 1000f).toInt().coerceIn(0, 1000)
                val ny = ((rect.exactCenterY() / screenH) * 1000f).toInt().coerceIn(0, 1000)
                "[$nx,$ny]"
            } else {
                ""
            }
        } else {
            ""
        }

        if (node.isEditable && inputs.size < 5) {
            val descriptor = when {
                hint.isNotBlank() -> hint
                text.isNotBlank() -> text
                desc.isNotBlank() -> desc
                else -> "input"
            }
            inputs.add("${descriptor.take(36)}$boundsSuffix")
        } else if (node.isClickable && clickables.size < maxButtons) {
            if (bestLabel.length in 1..36) {
                clickables.add("$bestLabel$boundsSuffix")
            } else if (includeBounds && boundsSuffix.isNotEmpty()) {
                clickables.add("icon$boundsSuffix")
            }
        } else if (clickables.isEmpty() && inputs.isEmpty() && bestLabel.length in 2..40 && labels.size < 8) {
            labels.add(bestLabel)
        }

        for (i in 0 until node.childCount) {
            if (clickables.size >= maxButtons && inputs.size >= 5) return
            val child = node.getChild(i) ?: continue
            collectStructuredRecursive(child, clickables, inputs, labels, includeBounds, screenW, screenH)
        }
    }

    private fun nodeLabels(node: AccessibilityNodeInfo): List<String> = buildList {
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        }
    }

    private fun hasClickableAncestor(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 4) {
            if (current.isClickable) return true
            current = current.parent
            depth++
        }
        return false
    }

    private fun findNodeMatchingText(
        node: AccessibilityNodeInfo,
        normalizedQuery: String,
        exactMatch: Boolean,
        requireVisible: Boolean,
        preferClickable: Boolean
    ): AccessibilityNodeInfo? {
        if (!requireVisible || node.isVisibleToUser) {
            val matches = nodeLabels(node).any { raw ->
                val value = raw.lowercase()
                if (exactMatch) value == normalizedQuery else value.contains(normalizedQuery)
            }
            if (matches && (!preferClickable || hasClickableAncestor(node))) {
                return node
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNodeMatchingText(child, normalizedQuery, exactMatch, requireVisible, preferClickable)
            if (found != null) return found
        }
        return null
    }

    private fun findSubmitButton(
        root: AccessibilityNodeInfo,
        excludeNode: AccessibilityNodeInfo
    ): AccessibilityNodeInfo? {
        val exactTargets = listOf(
            "send", "search", "go", "submit", "done", "enter",
            "పంపించు", "వెతుకు", "भेजें", "खोजें"
        )
        for (keyword in exactTargets) {
            val found = findSubmitCandidate(root, keyword, exact = true, excludeNode = excludeNode)
            if (found != null) return found
        }
        val partialTargets = listOf("send", "search", "submit", "enter", "పంపించు", "వెతుకు")
        for (keyword in partialTargets) {
            val found = findSubmitCandidate(root, keyword, exact = false, excludeNode = excludeNode)
            if (found != null) return found
        }
        return null
    }

    private fun findSubmitCandidate(
        node: AccessibilityNodeInfo,
        keyword: String,
        exact: Boolean,
        excludeNode: AccessibilityNodeInfo
    ): AccessibilityNodeInfo? {
        if (node.isVisibleToUser && !node.isEditable && node != excludeNode && hasClickableAncestor(node)) {
            val matches = nodeLabels(node).any { raw ->
                val v = raw.lowercase()
                if (exact) v == keyword else v.contains(keyword)
            }
            if (matches) return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findSubmitCandidate(child, keyword, exact, excludeNode)
            if (found != null) return found
        }
        return null
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo, actionId: Int): AccessibilityNodeInfo? {
        if (node.isScrollable && node.actionList.any { it.id == actionId }) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollableNode(child, actionId)
            if (found != null) return found
        }
        return null
    }

    private fun findBestEditableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        return findEditableMatching(root) { it.isVisibleToUser && it.isFocused }
            ?: findEditableMatching(root) { it.isVisibleToUser }
            ?: findEditableMatching(root) { true }
    }

    private fun findEditableMatching(
        node: AccessibilityNodeInfo,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (node.isEditable && predicate(node)) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findEditableMatching(child, predicate)
            if (found != null) return found
        }
        return null
    }

    private fun collectTextRecursive(
        node: AccessibilityNodeInfo,
        out: MutableSet<String>,
        maxItems: Int
    ) {
        if (out.size >= maxItems) return
        val label = (node.text ?: node.contentDescription)?.toString()?.trim()
        if (!label.isNullOrBlank() && label.length in 2..80 && node.isVisibleToUser) {
            out.add(label)
        }
        for (i in 0 until node.childCount) {
            if (out.size >= maxItems) return
            val child = node.getChild(i) ?: continue
            collectTextRecursive(child, out, maxItems)
        }
    }

    private fun dispatchTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 80L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun dispatchDirectionalSwipe(direction: SwipeDirection): Boolean {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val height = metrics.heightPixels.toFloat()

        val (startX, startY, endX, endY) = when (direction) {
            // Swipe Left (next page/item): finger moves RIGHT -> LEFT
            SwipeDirection.SWIPE_LEFT -> floatArrayOf(width * 0.8f, height * 0.5f, width * 0.2f, height * 0.5f)
            // Swipe Right (previous page/item): finger moves LEFT -> RIGHT
            SwipeDirection.SWIPE_RIGHT -> floatArrayOf(width * 0.2f, height * 0.5f, width * 0.8f, height * 0.5f)
            // Scroll Down (see content below): finger moves BOTTOM -> TOP
            SwipeDirection.SCROLL_DOWN -> floatArrayOf(width * 0.5f, height * 0.75f, width * 0.5f, height * 0.25f)
            // Scroll Up (see content above): finger moves TOP -> BOTTOM
            SwipeDirection.SCROLL_UP -> floatArrayOf(width * 0.5f, height * 0.25f, width * 0.5f, height * 0.75f)
        }

        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 280L)
        val ok = dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        val status = "${direction.label} • (${startX.toInt()},${startY.toInt()})→(${endX.toInt()},${endY.toInt()}) • ${if (ok) "OK" else "FAILED"}"
        Log.i(TAG, "Gesture: $status")
        com.example.data.GeminiDiagnosticsLog.recordGestureStatus(status)
        return ok
    }

    fun disableForPaymentMode(): Boolean {
        return runCatching {
            disableSelf()
            AccessibilityBridge.detach(this)
            Log.i(TAG, "Payment Mode enabled: disabled AccessibilityService via disableSelf()")
            true
        }.onFailure { e ->
            Log.w(TAG, "Failed to disable AccessibilityService for Payment Mode", e)
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "VoiceAgentA11y"
    }
}
