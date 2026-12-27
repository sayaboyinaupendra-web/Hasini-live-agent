package com.example.service

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.example.data.AppDiagnosticsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

data class ScreenAwakeState(
    val keepAwakeWhileWorking: Boolean = true,
    val keepAwakeWhileMicActive: Boolean = true,
    val isTaskRunning: Boolean = false,
    val isMicManuallyEnabled: Boolean = false,
    val isScreenAwakeActive: Boolean = false,
    val isWakeLockHeld: Boolean = false,
    val isOverlayKeepAwakeAttached: Boolean = false
)

/**
 * Cross-app Keep-Screen-On Guard for OPPO Reno 16 5G (ColorOS 17) so Hasini never sleeps
 * or gets frozen mid-task or while manual continuous listening is active.
 *
 * - Inside Hasini ([MainActivity]): dynamically adds/clears `FLAG_KEEP_SCREEN_ON`.
 * - Across other apps: attaches/detaches a 1x1 transparent `TYPE_APPLICATION_OVERLAY`
 *   keep-awake view when overlay permission is granted, and exposes [ScreenAwakeState]
 *   so [FloatingAssistantService] can also toggle `FLAG_KEEP_SCREEN_ON` on its window.
 * - Manages a safe `PARTIAL_WAKE_LOCK` released immediately when idle and mic is OFF.
 */
object ScreenAwakeManager {
    private const val TAG = "ScreenAwakeManager"
    private const val WAKELOCK_TAG = "VoiceAgent:ScreenAwakeGuardLock"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activityRef: WeakReference<Activity>? = null
    private var appContext: Context? = null
    private var keepAwakeView: View? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val _state = MutableStateFlow(ScreenAwakeState())
    val state: StateFlow<ScreenAwakeState> = _state.asStateFlow()

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun bindActivity(activity: Activity) {
        appContext = activity.applicationContext
        activityRef = WeakReference(activity)
        applyAllGuards()
    }

    fun unbindActivity(activity: Activity) {
        runOnMain {
            clearActivityFlag(activity)
            if (activityRef?.get() === activity) {
                activityRef = null
            }
        }
    }

    fun setPreferences(whileWorking: Boolean, whileMicActive: Boolean) {
        val cur = _state.value
        if (cur.keepAwakeWhileWorking == whileWorking && cur.keepAwakeWhileMicActive == whileMicActive) {
            return
        }
        _state.value = cur.copy(
            keepAwakeWhileWorking = whileWorking,
            keepAwakeWhileMicActive = whileMicActive
        )
        applyAllGuards()
    }

    fun setTaskRunning(running: Boolean) {
        val cur = _state.value
        if (cur.isTaskRunning == running) return
        _state.value = cur.copy(isTaskRunning = running)
        applyAllGuards()
    }

    fun setMicManuallyEnabled(enabled: Boolean) {
        val cur = _state.value
        if (cur.isMicManuallyEnabled == enabled) return
        _state.value = cur.copy(isMicManuallyEnabled = enabled)
        applyAllGuards()
    }

    fun shouldKeepScreenOn(snapshot: ScreenAwakeState = _state.value): Boolean {
        val activeForTask = snapshot.isTaskRunning && snapshot.keepAwakeWhileWorking
        val activeForMic = snapshot.isMicManuallyEnabled && snapshot.keepAwakeWhileMicActive
        return activeForTask || activeForMic
    }

    fun shouldKeepOverlayScreenOn(): Boolean = shouldKeepScreenOn(_state.value)

    fun refreshOverlayState(context: Context) {
        appContext = context.applicationContext
        applyAllGuards()
    }

    fun releaseAll() {
        runOnMain {
            activityRef?.get()?.let { clearActivityFlag(it) }
            detachOverlayKeepAwakeView()
            releaseWakeLockInternal()
            _state.value = _state.value.copy(
                isTaskRunning = false,
                isScreenAwakeActive = false,
                isWakeLockHeld = false,
                isOverlayKeepAwakeAttached = false
            )
        }
    }

    private fun applyAllGuards() {
        runOnMain {
            val cur = _state.value
            val keepScreen = shouldKeepScreenOn(cur)
            val needWakeLock = cur.isTaskRunning || cur.isMicManuallyEnabled

            // 1. Inside MainActivity window
            val act = activityRef?.get()
            if (act != null && !act.isFinishing && !act.isDestroyed) {
                if (keepScreen) {
                    act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    clearActivityFlag(act)
                }
            }

            // 2. Across other apps via 1x1 transparent TYPE_APPLICATION_OVERLAY keep-awake anchor
            val ctx = appContext
            val overlayAttached = if (ctx != null && keepScreen && Settings.canDrawOverlays(ctx)) {
                attachOverlayKeepAwakeView(ctx)
            } else {
                detachOverlayKeepAwakeView()
                false
            }

            // 3. Partial CPU WakeLock so task execution never freezes while active
            val lockHeld = if (ctx != null && needWakeLock) {
                acquireWakeLockInternal(ctx)
            } else {
                releaseWakeLockInternal()
                false
            }

            _state.value = _state.value.copy(
                isScreenAwakeActive = keepScreen,
                isWakeLockHeld = lockHeld,
                isOverlayKeepAwakeAttached = overlayAttached
            )
        }
    }

    private fun clearActivityFlag(activity: Activity) {
        runCatching {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun attachOverlayKeepAwakeView(context: Context): Boolean {
        if (keepAwakeView != null) return true
        val wm = context.getSystemService(WindowManager::class.java) ?: return false
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            1,
            1,
            type,
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            alpha = 0f
        }
        val view = View(context).apply {
            alpha = 0f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        return try {
            wm.addView(view, params)
            keepAwakeView = view
            true
        } catch (e: Exception) {
            Log.w(TAG, "Could not attach keep-awake overlay view: ${e.localizedMessage}")
            AppDiagnosticsStore.recordEvent(
                context = context,
                module = "ScreenAwake",
                message = "Overlay keep-awake attach failed",
                throwable = e
            )
            false
        }
    }

    private fun detachOverlayKeepAwakeView() {
        val view = keepAwakeView ?: return
        val ctx = appContext
        runCatching {
            ctx?.getSystemService(WindowManager::class.java)?.removeView(view)
        }
        keepAwakeView = null
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLockInternal(context: Context): Boolean {
        return runCatching {
            val pm = context.getSystemService(PowerManager::class.java) ?: return false
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKELOCK_TAG).apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire()
            }
            wakeLock?.isHeld == true
        }.getOrDefault(false)
    }

    private fun releaseWakeLockInternal() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
    }
}
