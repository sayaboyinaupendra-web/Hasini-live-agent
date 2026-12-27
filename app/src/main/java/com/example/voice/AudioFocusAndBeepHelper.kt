package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Strictly manages transient ducking audio focus (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`)
 * exclusively while VoiceAgent TTS is actively speaking, plus safe media playback detection.
 * Never requests `AUDIOFOCUS_GAIN` or `AUDIOFOCUS_GAIN_TRANSIENT`.
 */
class DuckingAudioFocusHelper(context: Context) {
    private val audioManager: AudioManager? =
        context.applicationContext.getSystemService(AudioManager::class.java)
    private val lock = Any()
    private var hasFocus = false
    private var focusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener {
        // No-op: TTS replies are short and transient; we always abandon focus immediately on finish.
    }

    fun requestDuckingFocus(): Boolean {
        val am = audioManager ?: return false
        synchronized(lock) {
            if (hasFocus) return true
            val granted = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val req = focusRequest ?: AudioFocusRequest.Builder(
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                    )
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .setAcceptsDelayedFocusGain(false)
                        .setWillPauseWhenDucked(false)
                        .setOnAudioFocusChangeListener(focusChangeListener)
                        .build()
                        .also { focusRequest = it }
                    am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                } else {
                    @Suppress("DEPRECATION")
                    am.requestAudioFocus(
                        focusChangeListener,
                        AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                    ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                }
            }.getOrDefault(false)
            hasFocus = granted
            return granted
        }
    }

    fun abandonFocus() {
        val am = audioManager ?: return
        synchronized(lock) {
            if (!hasFocus && focusRequest == null) return
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    focusRequest?.let { am.abandonAudioFocusRequest(it) }
                } else {
                    @Suppress("DEPRECATION")
                    am.abandonAudioFocus(focusChangeListener)
                }
            }
            hasFocus = false
        }
    }
}

/**
 * Acquires short-lived voice communication audio focus (`USAGE_VOICE_COMMUNICATION` +
 * `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`) and keeps `AudioManager.MODE_NORMAL` while
 * `SpeechRecognizer` listens, improving far-field clarity on ColorOS / Android 15+.
 */
class VoiceListeningAudioFocusHelper(context: Context) {
    private val audioManager: AudioManager? =
        context.applicationContext.getSystemService(AudioManager::class.java)
    private val lock = Any()
    private var hasFocus = false
    private var focusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener {
        // Short voice turns release focus on end/error/destroy.
    }

    fun requestListeningFocus(): Boolean {
        val am = audioManager ?: return false
        synchronized(lock) {
            runCatching {
                if (am.mode != AudioManager.MODE_NORMAL) {
                    am.mode = AudioManager.MODE_NORMAL
                }
            }
            if (hasFocus) return true
            val granted = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val req = focusRequest ?: AudioFocusRequest.Builder(
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                    )
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .setAcceptsDelayedFocusGain(false)
                        .setWillPauseWhenDucked(false)
                        .setOnAudioFocusChangeListener(focusChangeListener)
                        .build()
                        .also { focusRequest = it }
                    am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                } else {
                    @Suppress("DEPRECATION")
                    am.requestAudioFocus(
                        focusChangeListener,
                        AudioManager.STREAM_VOICE_CALL,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                    ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                }
            }.getOrDefault(false)
            hasFocus = granted
            return granted
        }
    }

    fun abandonFocus() {
        val am = audioManager ?: return
        synchronized(lock) {
            if (!hasFocus && focusRequest == null) return
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    focusRequest?.let { am.abandonAudioFocusRequest(it) }
                } else {
                    @Suppress("DEPRECATION")
                    am.abandonAudioFocus(focusChangeListener)
                }
            }
            hasFocus = false
        }
    }
}


/**
 * Safely mutes ONLY `STREAM_NOTIFICATION` and `STREAM_SYSTEM` (never `STREAM_MUSIC`)
 * during the brief start/stop chime window of Android's SpeechRecognizer so background
 * listening restarts never play annoying chimes or disrupt media apps like YouTube.
 *
 * Uses ref-counted tracking and a failsafe main-thread unmute timer so streams are
 * never left muted — and never unmutes a stream that was already muted by the user.
 */
object SpeechBeepMuter {
    private const val TAG = "SpeechBeepMuter"
    private const val DEFAULT_RESTORE_DELAY_MS = 700L
    private val BEEP_STREAMS = intArrayOf(
        AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_SYSTEM
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val mutedByUs = HashSet<Int>()
    private var appAudioManager: AudioManager? = null

    private val restoreRunnable = Runnable {
        restoreNowInternal()
    }

    fun muteTemporarily(context: Context, restoreDelayMs: Long = DEFAULT_RESTORE_DELAY_MS) {
        val am = context.applicationContext.getSystemService(AudioManager::class.java) ?: return
        synchronized(lock) {
            appAudioManager = am
            mainHandler.removeCallbacks(restoreRunnable)
            for (stream in BEEP_STREAMS) {
                if (stream in mutedByUs) continue
                val alreadyMuted = runCatching {
                    am.isStreamMute(stream) || am.getStreamVolume(stream) == 0
                }.getOrDefault(true)
                if (!alreadyMuted) {
                    val ok = runCatching {
                        am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0)
                        true
                    }.onFailure { e ->
                        Log.d(TAG, "Stream $stream mute skipped: ${e.javaClass.simpleName}")
                    }.getOrDefault(false)
                    if (ok) {
                        mutedByUs.add(stream)
                    }
                }
            }
            mainHandler.postDelayed(restoreRunnable, restoreDelayMs.coerceIn(150L, 1_500L))
        }
    }

    fun scheduleRestoreSoon(delayMs: Long = 220L) {
        synchronized(lock) {
            if (mutedByUs.isEmpty()) return
            mainHandler.removeCallbacks(restoreRunnable)
            mainHandler.postDelayed(restoreRunnable, delayMs.coerceIn(50L, 800L))
        }
    }

    fun forceRestoreNow(context: Context? = null) {
        synchronized(lock) {
            if (context != null && appAudioManager == null) {
                appAudioManager = context.applicationContext.getSystemService(AudioManager::class.java)
            }
            mainHandler.removeCallbacks(restoreRunnable)
            restoreNowInternal()
        }
    }

    private fun restoreNowInternal() {
        val am: AudioManager?
        val toRestore: List<Int>
        synchronized(lock) {
            am = appAudioManager
            if (mutedByUs.isEmpty()) return
            toRestore = mutedByUs.toList()
            mutedByUs.clear()
        }
        if (am == null) return
        for (stream in toRestore) {
            runCatching {
                am.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
            }.onFailure { e ->
                Log.d(TAG, "Stream $stream unmute skipped: ${e.javaClass.simpleName}")
            }
        }
    }
}
