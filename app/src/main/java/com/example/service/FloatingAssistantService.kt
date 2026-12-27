package com.example.service

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class FloatingBubbleState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    OFFLINE
}

data class FloatingBubbleSnapshot(
    val isServiceRunning: Boolean = false,
    val orbState: FloatingBubbleState = FloatingBubbleState.IDLE,
    val statusText: String = "Ready",
    val transcriptText: String = "Tap Mic to speak continuously",
    val isContinuousMicOn: Boolean = false,
    val isOnline: Boolean = true,
    val stepStatus: String = "",
    val isTaskRunning: Boolean = false
)

/**
 * Process-local reactive bridge shared between [FloatingAssistantService] and the app ViewModel.
 */
object FloatingBubbleBridge {
    private val _state = MutableStateFlow(FloatingBubbleSnapshot())
    val state: StateFlow<FloatingBubbleSnapshot> = _state.asStateFlow()

    @Volatile
    private var toggleMicHandler: (() -> Unit)? = null

    @Volatile
    private var cancelTaskHandler: (() -> Unit)? = null

    fun registerToggleMicHandler(handler: (() -> Unit)?) {
        toggleMicHandler = handler
    }

    fun registerCancelTaskHandler(handler: (() -> Unit)?) {
        cancelTaskHandler = handler
    }

    fun requestCancelTask() {
        cancelTaskHandler?.invoke()
    }

    fun requestToggleMic(context: Context) {
        val handler = toggleMicHandler
        if (handler != null) {
            handler()
        } else {
            // If the activity isn't active yet, open the app so mic capture can start smoothly.
            val openIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(MainActivity.EXTRA_OPEN_MIC, true)
            }
            runCatching { context.startActivity(openIntent) }
        }
    }

    fun update(
        orbState: FloatingBubbleState = _state.value.orbState,
        statusText: String = _state.value.statusText,
        transcriptText: String = _state.value.transcriptText,
        isContinuousMicOn: Boolean = _state.value.isContinuousMicOn,
        isServiceRunning: Boolean = _state.value.isServiceRunning,
        isOnline: Boolean = _state.value.isOnline,
        stepStatus: String = _state.value.stepStatus,
        isTaskRunning: Boolean = _state.value.isTaskRunning
    ) {
        _state.value = FloatingBubbleSnapshot(
            isServiceRunning = isServiceRunning,
            orbState = orbState,
            statusText = statusText,
            transcriptText = transcriptText,
            isContinuousMicOn = isContinuousMicOn,
            isOnline = isOnline,
            stepStatus = stepStatus,
            isTaskRunning = isTaskRunning
        )
    }

    fun setServiceRunning(running: Boolean) {
        _state.value = _state.value.copy(isServiceRunning = running)
    }
}

/**
 * Sleek, draggable, dark-glassmorphic floating overlay AI bubble using [WindowManager]
 * (`TYPE_APPLICATION_OVERLAY`).
 *
 * - Displays a glowing AI orb that pulses when listening, thinking, or speaking.
 * - Tapping expands a compact floating bar with status pill, live transcript,
 *   **Mic (Continuous Toggle)**, **Open App**, and **Close** actions.
 * - Strictly checks [Settings.canDrawOverlays] before attaching views to prevent crashes.
 */
class FloatingAssistantService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var rootContainer: LinearLayout? = null
    private var orbView: View? = null
    private var panelContainer: LinearLayout? = null
    private var statusPillView: TextView? = null
    private var netStatusPillView: TextView? = null
    private var stepStatusView: TextView? = null
    private var transcriptView: TextView? = null
    private var micButton: TextView? = null
    private var cancelTaskButton: TextView? = null
    private var pulseAnimator: ObjectAnimator? = null
    private var isExpanded = false

    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Overlay permission not granted; stopping FloatingAssistantService.")
            FloatingBubbleBridge.setServiceRunning(false)
            stopSelf()
            return
        }

        NetworkStatusMonitor.start(applicationContext)
        ensureNotificationChannel()
        startForegroundSafely()
        buildAndAttachOverlay()
        FloatingBubbleBridge.setServiceRunning(true)

        serviceScope.launch {
            NetworkStatusMonitor.isOnline.collect { online ->
                FloatingBubbleBridge.update(isOnline = online)
            }
        }
        serviceScope.launch {
            FloatingBubbleBridge.state.collect { snap ->
                renderSnapshot(snap)
            }
        }
        serviceScope.launch {
            ScreenAwakeManager.state.collect { awakeState ->
                applyKeepScreenOnFlag(ScreenAwakeManager.shouldKeepScreenOn(awakeState))
            }
        }
        serviceScope.launch {
            com.example.data.MicStateRepository.state.collect { mic ->
                val orb = when {
                    mic.internalState == com.example.data.ContinuousMicInternalState.LISTENING -> FloatingBubbleState.LISTENING
                    mic.internalState == com.example.data.ContinuousMicInternalState.PAUSED_FOR_TTS -> FloatingBubbleState.SPEAKING
                    mic.internalState == com.example.data.ContinuousMicInternalState.RESTARTING -> FloatingBubbleState.THINKING
                    !FloatingBubbleBridge.state.value.isOnline -> FloatingBubbleState.OFFLINE
                    else -> FloatingBubbleState.IDLE
                }
                FloatingBubbleBridge.update(
                    orbState = orb,
                    statusText = when {
                        mic.internalState == com.example.data.ContinuousMicInternalState.PAUSED_FOR_TTS -> "Speaking…"
                        mic.internalState == com.example.data.ContinuousMicInternalState.PAUSED_FOR_CALL -> "Call Paused"
                        mic.isMicManuallyEnabled -> "MIC ON"
                        else -> "MIC OFF"
                    },
                    transcriptText = mic.partialTranscript.ifBlank {
                        if (mic.isMicManuallyEnabled) {
                            mic.lastFinalTranscript.ifBlank { "MIC ON — Waiting for command (Tap to OFF)" }
                        } else {
                            mic.lastFinalTranscript.ifBlank { "MIC OFF — Tap to Start" }
                        }
                    },
                    isContinuousMicOn = mic.isMicManuallyEnabled
                )
            }
        }
    }

    private fun applyKeepScreenOnFlag(keepOn: Boolean) {
        val root = rootContainer ?: return
        val params = layoutParams ?: return
        val hasFlag = (params.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        if (hasFlag == keepOn) return
        params.flags = if (keepOn) {
            params.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        } else {
            params.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
        }
        runCatching { windowManager?.updateViewLayout(root, params) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        removeOverlayView()
        FloatingBubbleBridge.setServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundSafely() {
        val notification = buildNotification()
        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasMicPermission) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // On Android 14+ a microphone-typed service must only pass FOREGROUND_SERVICE_TYPE_MICROPHONE
                // when RECORD_AUDIO is granted; avoid crashing if overlay is started before mic permission.
                if (hasMicPermission) {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Foreground start skipped gracefully: ${e.localizedMessage}")
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openPi = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, FloatingAssistantService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Hasini Floating Bubble")
            .setContentText("Tap orb for continuous hands-free voice control")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPi)
            .addAction(0, "Close", stopPi)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Floating Assistant Bubble",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Keeps the draggable Hasini AI bubble accessible over other apps."
                        setShowBadge(false)
                    }
                )
            }
        }
    }

    private fun buildAndAttachOverlay() {
        windowManager = getSystemService(WindowManager::class.java) ?: return
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(18)
            y = dp(190)
        }
        layoutParams = params

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }

        // Glowing draggable AI orb
        val orbSize = dp(58)
        val orb = TextView(this).apply {
            text = "H"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#F6F9FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            background = buildOrbDrawable(Color.parseColor("#00F0FF"))
            elevation = dp(10).toFloat()
            contentDescription = "Hasini Floating AI Orb"
        }
        root.addView(orb, LinearLayout.LayoutParams(orbSize, orbSize))

        // Expanded dark-glassmorphic mini-panel
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#EB0F162A"))
                setStroke(dp(1), Color.parseColor("#6600F0FF"))
            }
            elevation = dp(12).toFloat()
        }

        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val pill = TextView(this).apply {
            text = "Ready"
            setTextColor(Color.parseColor("#00F0FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(50).toFloat()
                setColor(Color.parseColor("#2400F0FF"))
            }
        }
        val netPill = TextView(this).apply {
            text = "● ONLINE"
            setTextColor(Color.parseColor("#00F5A0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(50).toFloat()
                setColor(Color.parseColor("#2400F5A0"))
            }
        }
        statusRow.addView(
            pill,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        statusRow.addView(
            View(this),
            LinearLayout.LayoutParams(0, 1, 1f)
        )
        statusRow.addView(
            netPill,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        panel.addView(
            statusRow,
            LinearLayout.LayoutParams(dp(236), LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        val stepText = TextView(this).apply {
            text = ""
            setTextColor(Color.parseColor("#B8C5E0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
            setPadding(0, dp(4), 0, 0)
        }
        panel.addView(
            stepText,
            LinearLayout.LayoutParams(dp(236), LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        val transcript = TextView(this).apply {
            text = "MIC OFF — Tap to Start"
            setTextColor(Color.parseColor("#F6F9FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, dp(8))
        }
        panel.addView(
            transcript,
            LinearLayout.LayoutParams(dp(236), LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        val cancelBtn = buildMiniButton(
            label = "Cancel Task",
            bgColor = "#30FFB703",
            strokeColor = "#FFB703",
            textColor = "#FFB703"
        ) {
            FloatingBubbleBridge.requestCancelTask()
        }.apply {
            visibility = View.GONE
        }
        panel.addView(
            cancelBtn,
            LinearLayout.LayoutParams(dp(236), dp(48)).apply {
                bottomMargin = dp(6)
            }
        )

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val micBtn = buildMiniButton(
            label = "MIC OFF",
            bgColor = "#2400F0FF",
            strokeColor = "#00F0FF",
            textColor = "#00F0FF"
        ) {
            FloatingBubbleBridge.requestToggleMic(this)
        }
        val openBtn = buildMiniButton(
            label = "Open",
            bgColor = "#229D4EDD",
            strokeColor = "#9D4EDD",
            textColor = "#F6F9FF"
        ) {
            val openIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            runCatching { startActivity(openIntent) }
            collapsePanel()
        }
        val closeBtn = buildMiniButton(
            label = "Close",
            bgColor = "#24FF4D8D",
            strokeColor = "#FF4D8D",
            textColor = "#FF4D8D"
        ) {
            stopSelf()
        }

        val btnLp = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
            marginEnd = dp(6)
        }
        val closeLp = LinearLayout.LayoutParams(0, dp(48), 1f)
        buttonRow.addView(micBtn, btnLp)
        buttonRow.addView(openBtn, btnLp)
        buttonRow.addView(closeBtn, closeLp)
        panel.addView(buttonRow, LinearLayout.LayoutParams(dp(236), LinearLayout.LayoutParams.WRAP_CONTENT))

        val panelLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(8)
        }
        root.addView(panel, panelLp)

        attachDragAndTapListener(orb, root, params)

        rootContainer = root
        orbView = orb
        panelContainer = panel
        statusPillView = pill
        netStatusPillView = netPill
        stepStatusView = stepText
        transcriptView = transcript
        micButton = micBtn
        cancelTaskButton = cancelBtn

        try {
            windowManager?.addView(root, params)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach overlay bubble: ${e.localizedMessage}", e)
            stopSelf()
        }
    }

    private fun buildMiniButton(
        label: String,
        bgColor: String,
        strokeColor: String,
        textColor: String,
        onClick: () -> Unit
    ): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(Color.parseColor(textColor))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.DEFAULT_BOLD
        minHeight = dp(48)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(12).toFloat()
            setColor(Color.parseColor(bgColor))
            setStroke(dp(1), Color.parseColor(strokeColor))
        }
        setOnClickListener { onClick() }
    }

    private fun attachDragAndTapListener(
        dragHandle: View,
        root: View,
        params: WindowManager.LayoutParams
    ) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var isDragging = false

        dragHandle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) {
                        isDragging = true
                        params.x = (initialX + dx).coerceAtLeast(0)
                        params.y = (initialY + dy).coerceAtLeast(dp(24))
                        runCatching { windowManager?.updateViewLayout(root, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        togglePanel()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun togglePanel() {
        isExpanded = !isExpanded
        panelContainer?.visibility = if (isExpanded) View.VISIBLE else View.GONE
    }

    private fun collapsePanel() {
        isExpanded = false
        panelContainer?.visibility = View.GONE
    }

    private fun renderSnapshot(snap: FloatingBubbleSnapshot) {
        val accentHex = when (snap.orbState) {
            FloatingBubbleState.LISTENING -> "#3A86FF"
            FloatingBubbleState.THINKING -> "#9D4EDD"
            FloatingBubbleState.SPEAKING -> "#00F5A0"
            FloatingBubbleState.OFFLINE -> "#FFB703"
            FloatingBubbleState.IDLE -> "#00F0FF"
        }
        val accent = Color.parseColor(accentHex)
        orbView?.background = buildOrbDrawable(accent)
        statusPillView?.text = snap.statusText.ifBlank { snap.orbState.name }
        statusPillView?.setTextColor(accent)
        statusPillView?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(50).toFloat()
            setColor(Color.argb(40, Color.red(accent), Color.green(accent), Color.blue(accent)))
        }
        val netColor = if (snap.isOnline) Color.parseColor("#00F5A0") else Color.parseColor("#FFB703")
        netStatusPillView?.text = if (snap.isOnline) "● ONLINE" else "● OFFLINE"
        netStatusPillView?.setTextColor(netColor)
        netStatusPillView?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(50).toFloat()
            setColor(Color.argb(38, Color.red(netColor), Color.green(netColor), Color.blue(netColor)))
        }
        if (snap.stepStatus.isNotBlank()) {
            stepStatusView?.text = snap.stepStatus
            stepStatusView?.visibility = View.VISIBLE
        } else {
            stepStatusView?.visibility = View.GONE
        }
        cancelTaskButton?.visibility = if (snap.isTaskRunning) View.VISIBLE else View.GONE

        transcriptView?.text = snap.transcriptText.ifBlank {
            if (snap.isContinuousMicOn) {
                "MIC ON — Waiting for command (Tap to OFF)"
            } else {
                "MIC OFF — Tap to Start"
            }
        }

        micButton?.text = if (snap.isContinuousMicOn) "MIC ON" else "MIC OFF"
        val micColor = if (snap.isContinuousMicOn) "#00F5A0" else "#00F0FF"
        val micBg = if (snap.isContinuousMicOn) "#3300F5A0" else "#2000F0FF"
        micButton?.setTextColor(Color.parseColor(micColor))
        micButton?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(12).toFloat()
            setColor(Color.parseColor(micBg))
            setStroke(dp(1), Color.parseColor(micColor))
        }

        val shouldPulse = snap.orbState == FloatingBubbleState.LISTENING ||
            snap.orbState == FloatingBubbleState.THINKING ||
            snap.orbState == FloatingBubbleState.SPEAKING
        updateOrbPulse(shouldPulse)
    }

    private fun updateOrbPulse(active: Boolean) {
        val view = orbView ?: return
        if (active) {
            if (pulseAnimator?.isRunning == true) return
            val sx = PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.12f, 1f)
            val sy = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.12f, 1f)
            pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(view, sx, sy).apply {
                duration = 950L
                repeatCount = ValueAnimator.INFINITE
                start()
            }
        } else {
            pulseAnimator?.cancel()
            pulseAnimator = null
            view.scaleX = 1f
            view.scaleY = 1f
        }
    }

    private fun buildOrbDrawable(accentColor: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.parseColor("#E6141B31"))
        setStroke(dp(3), accentColor)
    }

    private fun removeOverlayView() {
        val root = rootContainer ?: return
        runCatching { windowManager?.removeView(root) }
        rootContainer = null
        orbView = null
        panelContainer = null
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics
    ).toInt()

    companion object {
        private const val TAG = "FloatingAssistantSvc"
        private const val CHANNEL_ID = "hasini_floating_bubble_channel"
        private const val NOTIFICATION_ID = 4107
        private const val ACTION_STOP = "com.example.action.STOP_FLOATING_BUBBLE"

        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, FloatingAssistantService::class.java)
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.onFailure { e ->
                Log.w(TAG, "Unable to start FloatingAssistantService: ${e.localizedMessage}")
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FloatingAssistantService::class.java))
            }
            FloatingBubbleBridge.setServiceRunning(false)
        }
    }
}
