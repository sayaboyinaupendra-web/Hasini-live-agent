package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.GeminiDiagnosticsLog
import com.example.model.VoiceLanguage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.ArrayDeque
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

data class TtsStatus(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val voiceWarning: String? = null
)

/**
 * Process-wide hard lock and 5-second echo filter preventing VoiceAgent's own TTS audio
 * from re-entering SpeechRecognizer, CommandProcessor, or Gemini ConversationMemory.
 */
object TtsEchoGuard {
    const val ECHO_WINDOW_MS = 5_000L
    const val POST_TTS_COOLDOWN_MS = 80L
    const val POST_MANUAL_STOP_COOLDOWN_MS = 80L

    private data class SpokenEntry(val normalizedText: String, val timestampMs: Long)

    val isSpeakingNow = AtomicBoolean(false)
    val isTaskRunning = AtomicBoolean(false)
    private val lastFinishedAtMs = AtomicLong(0L)
    private val activeCooldownMs = AtomicLong(POST_TTS_COOLDOWN_MS)
    private val recentPhrases = ArrayDeque<SpokenEntry>(4)
    private val engineSpeakingChecks = ConcurrentHashMap<Int, () -> Boolean>()

    fun registerEngineSpeakingCheck(token: Int, check: () -> Boolean) {
        engineSpeakingChecks[token] = check
    }

    fun unregisterEngineSpeakingCheck(token: Int) {
        engineSpeakingChecks.remove(token)
    }

    fun isAnyEngineSpeaking(): Boolean = engineSpeakingChecks.values.any { runCatching { it() }.getOrDefault(false) }

    fun recordSpeaking(rawText: String) {
        val now = System.currentTimeMillis()
        isSpeakingNow.set(true)
        val norm = normalize(rawText)
        if (norm.isNotBlank()) {
            synchronized(recentPhrases) {
                recentPhrases.addLast(SpokenEntry(norm, now))
                while (recentPhrases.size > 4) {
                    recentPhrases.removeFirst()
                }
            }
        }
    }

    fun markSpeechFinished(cooldownMs: Long = POST_TTS_COOLDOWN_MS) {
        val now = System.currentTimeMillis()
        isSpeakingNow.set(false)
        activeCooldownMs.set(cooldownMs.coerceAtLeast(0L))
        lastFinishedAtMs.set(now)
        synchronized(recentPhrases) {
            val last = recentPhrases.pollLast()
            if (last != null) {
                recentPhrases.addLast(last.copy(timestampMs = now))
            }
        }
    }

    fun setTaskRunning(running: Boolean) {
        isTaskRunning.set(running)
    }

    fun isHardLocked(): Boolean =
        isSpeakingNow.get() || isAnyEngineSpeaking() || isTaskRunning.get()

    fun remainingCooldownMs(cooldownMs: Long? = null): Long {
        val finished = lastFinishedAtMs.get()
        if (finished == 0L) return 0L
        val target = cooldownMs ?: activeCooldownMs.get()
        val elapsed = System.currentTimeMillis() - finished
        return (target - elapsed).coerceAtLeast(0L)
    }

    fun isInPostTtsCooldown(cooldownMs: Long? = null): Boolean = remainingCooldownMs(cooldownMs) > 0L

    fun isLikelyEcho(candidateRaw: String): Boolean {
        if (isSpeakingNow.get()) return true
        val candidate = normalize(candidateRaw)
        if (candidate.isBlank()) return false

        val now = System.currentTimeMillis()
        val snapshot = synchronized(recentPhrases) {
            recentPhrases.removeAll { now - it.timestampMs > ECHO_WINDOW_MS }
            recentPhrases.toList()
        }
        if (snapshot.isEmpty()) return false

        val candidateTokens = candidate.split(' ').filter { it.isNotBlank() }.toSet()

        for (entry in snapshot) {
            val spoken = entry.normalizedText
            if (candidate == spoken) return true
            if (candidate.length >= 4 && spoken.contains(candidate)) return true
            if (spoken.length >= 4 && candidate.contains(spoken)) return true

            val spokenTokens = spoken.split(' ').filter { it.isNotBlank() }.toSet()
            if (candidateTokens.isNotEmpty() && spokenTokens.isNotEmpty()) {
                val overlap = candidateTokens.intersect(spokenTokens).size
                val ratio = overlap.toFloat() / minOf(candidateTokens.size, spokenTokens.size).toFloat()
                if (ratio >= 0.65f && overlap >= 2) return true
                if (spokenTokens.size == 1 && candidateTokens.size == 1 && isSimilarShortWord(candidate, spoken)) {
                    return true
                }
            }
        }
        return false
    }

    private fun isSimilarShortWord(a: String, b: String): Boolean {
        if (a.length < 4 || b.length < 4) return false
        val maxLen = maxOf(a.length, b.length)
        var common = 0
        for (i in 0 until minOf(a.length, b.length)) {
            if (a[i] == b[i]) common++
        }
        return common.toFloat() / maxLen.toFloat() >= 0.7f
    }

    private fun normalize(raw: String): String =
        raw.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[,.;:!?\"'`()\\[\\]{}—–\\-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}

class VoiceReplyManager(
    context: Context,
    private val onBeforeSpeak: (() -> Unit)? = null
) {
    private val appContext = context.applicationContext
    private val engineToken = System.identityHashCode(this)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioFocusHelper = DuckingAudioFocusHelper(appContext)
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private var tts: TextToSpeech? = null
    private var currentSpeechRate: Float = 1.1f
    private val completionCallbacks = ConcurrentHashMap<String, () -> Unit>()
    private val activeWatchdogs = ConcurrentHashMap<String, Runnable>()

    private val _status = MutableStateFlow(TtsStatus())
    val status: StateFlow<TtsStatus> = _status.asStateFlow()

    fun isEngineSpeaking(): Boolean = runCatching { tts?.isSpeaking == true }.getOrDefault(false)

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    /**
     * Ensures media volume isn't completely muted when speaking a greeting or response.
     * Logs a clear warning in diagnostics if it was at 0 so mute issues are immediately visible.
     */
    private fun ensureAudibleVolume(): String? {
        val am = audioManager ?: return null
        return runCatching {
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (current == 0 && max > 0) {
                val safeVol = (max * 0.35f).toInt().coerceAtLeast(1)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, safeVol, 0)
                Log.w(TAG, "STREAM_MUSIC volume was 0 — raised gently to $safeVol/$max so TTS is audible")
                "Media volume was muted; raised gently so voice replies are audible."
            } else {
                null
            }
        }.getOrNull()
    }

    private fun dispatchUtteranceFinished(
        utteranceId: String?,
        cooldownMs: Long = TtsEchoGuard.POST_TTS_COOLDOWN_MS,
        delayMs: Long = TTS_MAIN_CALLBACK_DELAY_MS
    ) {
        mainHandler.post {
            utteranceId?.let { id ->
                activeWatchdogs.remove(id)?.let { mainHandler.removeCallbacks(it) }
            }
            audioFocusHelper.abandonFocus()
            TtsEchoGuard.markSpeechFinished(cooldownMs)
            _status.value = _status.value.copy(isSpeaking = false)
            com.example.data.MicStateRepository.resumeAfterTts(150L)
            val callback = utteranceId?.let { completionCallbacks.remove(it) } ?: return@post
            mainHandler.postDelayed({ callback.invoke() }, delayMs)
        }
    }

    private fun armTtsWatchdog(utteranceId: String, maxWaitMs: Long = 10_000L) {
        mainHandler.post {
            activeWatchdogs.remove(utteranceId)?.let { mainHandler.removeCallbacks(it) }
            val startedAtMs = System.currentTimeMillis()
            val watchdog = object : Runnable {
                override fun run() {
                    if (!completionCallbacks.containsKey(utteranceId) && !TtsEchoGuard.isSpeakingNow.get()) {
                        activeWatchdogs.remove(utteranceId)
                        return
                    }
                    val elapsed = System.currentTimeMillis() - startedAtMs
                    val stillPlaying = isEngineSpeaking()
                    if (!stillPlaying || elapsed >= maxWaitMs) {
                        Log.w(TAG, "TTS safety watchdog fired after ${elapsed}ms (stillPlaying=$stillPlaying)")
                        dispatchUtteranceFinished(
                            utteranceId = utteranceId,
                            cooldownMs = TtsEchoGuard.POST_TTS_COOLDOWN_MS,
                            delayMs = TTS_MAIN_CALLBACK_DELAY_MS
                        )
                    } else {
                        mainHandler.postDelayed(this, TTS_WATCHDOG_POLL_MS)
                    }
                }
            }
            activeWatchdogs[utteranceId] = watchdog
            mainHandler.postDelayed(watchdog, TTS_WATCHDOG_CHECK_MS)
        }
    }

    init {
        TtsEchoGuard.registerEngineSpeakingCheck(engineToken) { isEngineSpeaking() }
        tts = TextToSpeech(appContext) { initCode ->
            if (initCode == TextToSpeech.SUCCESS) {
                runOnMain {
                    val engine = tts ?: return@runOnMain
                    runCatching {
                        val attrs = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                        engine.setAudioAttributes(attrs)
                    }.onFailure { e ->
                        Log.w(TAG, "Failed to set TTS AudioAttributes", e)
                    }
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            TtsEchoGuard.isSpeakingNow.set(true)
                            _status.value = _status.value.copy(isSpeaking = true)
                        }

                        override fun onDone(utteranceId: String?) {
                            dispatchUtteranceFinished(
                                utteranceId = utteranceId,
                                cooldownMs = TtsEchoGuard.POST_TTS_COOLDOWN_MS,
                                delayMs = TTS_MAIN_CALLBACK_DELAY_MS
                            )
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            Log.w(TAG, "TTS onError (legacy) for utterance=$utteranceId")
                            dispatchUtteranceFinished(
                                utteranceId = utteranceId,
                                cooldownMs = TtsEchoGuard.POST_TTS_COOLDOWN_MS,
                                delayMs = TTS_MAIN_CALLBACK_DELAY_MS
                            )
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            Log.w(TAG, "TTS onError code=$errorCode for utterance=$utteranceId")
                            GeminiDiagnosticsLog.recordFailure("TTS Engine", errorCode, "Utterance failed with code $errorCode")
                            dispatchUtteranceFinished(
                                utteranceId = utteranceId,
                                cooldownMs = TtsEchoGuard.POST_TTS_COOLDOWN_MS,
                                delayMs = TTS_MAIN_CALLBACK_DELAY_MS
                            )
                        }

                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            dispatchUtteranceFinished(
                                utteranceId = utteranceId,
                                cooldownMs = if (interrupted) TtsEchoGuard.POST_MANUAL_STOP_COOLDOWN_MS else TtsEchoGuard.POST_TTS_COOLDOWN_MS,
                                delayMs = TTS_MAIN_CALLBACK_DELAY_MS
                            )
                        }
                    })
                    _status.value = _status.value.copy(isReady = true)
                    preWarmVoices(engine)
                    Log.i(TAG, "TextToSpeech initialized with USAGE_MEDIA / CONTENT_TYPE_SPEECH (te-IN & en-IN pre-warmed)")
                }
            } else {
                Log.e(TAG, "TextToSpeech initialization failed with code $initCode")
                _status.value = TtsStatus(
                    isReady = false,
                    voiceWarning = "Text-to-Speech engine unavailable on this device."
                )
            }
        }
    }

    fun updateSpeechRate(rate: Float) {
        currentSpeechRate = rate.coerceIn(0.7f, 1.5f)
        runOnMain {
            tts?.setSpeechRate(currentSpeechRate)
        }
    }

    fun speak(text: String, language: VoiceLanguage) {
        val engine = tts ?: return
        if (!_status.value.isReady || text.isBlank()) return

        runOnMain {
            // Strictly destroy/stop SpeechRecognizer BEFORE queuing TTS audio.
            com.example.data.MicStateRepository.pauseForTts()
            onBeforeSpeak?.invoke()
            val volWarning = ensureAudibleVolume()
            TtsEchoGuard.recordSpeaking(text)
            audioFocusHelper.requestDuckingFocus()
            if (isEngineSpeaking()) {
                runCatching { engine.stop() }
            }
            val effectiveLang = resolveScriptAwareLanguage(text, language)
            val langWarning = applyLocale(engine, effectiveLang)
            engine.setSpeechRate(currentSpeechRate)
            _status.value = _status.value.copy(isSpeaking = true, voiceWarning = langWarning ?: volWarning)
            val utteranceId = UUID.randomUUID().toString()
            val queued = runCatching {
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            }.getOrDefault(TextToSpeech.ERROR)
            if (queued == TextToSpeech.SUCCESS) {
                armTtsWatchdog(utteranceId, maxWaitMs = 12_000L)
            } else {
                Log.e(TAG, "TTS speak() returned ERROR for \"$text\"")
                audioFocusHelper.abandonFocus()
                TtsEchoGuard.markSpeechFinished()
                _status.value = _status.value.copy(isSpeaking = false)
                com.example.data.MicStateRepository.resumeAfterTts(150L)
            }
        }
    }

    suspend fun speakAndWait(
        text: String,
        language: VoiceLanguage,
        timeoutMs: Long = 10_000L
    ) {
        val engine = tts ?: return
        if (!_status.value.isReady || text.isBlank()) return

        runOnMain {
            com.example.data.MicStateRepository.pauseForTts()
            onBeforeSpeak?.invoke()
        }
        val volWarning = ensureAudibleVolume()
        TtsEchoGuard.recordSpeaking(text)
        audioFocusHelper.requestDuckingFocus()
        _status.value = _status.value.copy(isSpeaking = true)

        val utteranceId = UUID.randomUUID().toString()
        var completedNaturally = false
        try {
            val result = withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine { cont ->
                    completionCallbacks[utteranceId] = {
                        if (cont.isActive) cont.resume(Unit)
                    }
                    cont.invokeOnCancellation {
                        completionCallbacks.remove(utteranceId)
                    }
                    runOnMain {
                        if (isEngineSpeaking()) {
                            runCatching { engine.stop() }
                        }
                        val effectiveLang = resolveScriptAwareLanguage(text, language)
                        val langWarning = applyLocale(engine, effectiveLang)
                        engine.setSpeechRate(currentSpeechRate)
                        _status.value = _status.value.copy(voiceWarning = langWarning ?: volWarning)
                        val queued = runCatching {
                            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                        }.getOrDefault(TextToSpeech.ERROR)
                        if (queued == TextToSpeech.SUCCESS) {
                            armTtsWatchdog(utteranceId, maxWaitMs = timeoutMs)
                        } else {
                            Log.e(TAG, "TTS speakAndWait() returned ERROR for \"$text\"")
                            completionCallbacks.remove(utteranceId)
                            if (cont.isActive) cont.resume(Unit)
                        }
                    }
                }
            }
            completedNaturally = (result != null)
        } finally {
            runOnMain {
                activeWatchdogs.remove(utteranceId)?.let { mainHandler.removeCallbacks(it) }
                completionCallbacks.remove(utteranceId)
                if (!completedNaturally && isEngineSpeaking()) {
                    runCatching { engine.stop() }
                }
                audioFocusHelper.abandonFocus()
                TtsEchoGuard.markSpeechFinished(TtsEchoGuard.POST_TTS_COOLDOWN_MS)
                _status.value = _status.value.copy(isSpeaking = false)
                com.example.data.MicStateRepository.resumeAfterTts(150L)
            }
        }

        // Avoid double-waiting if onDone/onError/onStop already waited 250ms before resuming.
        if (!completedNaturally) {
            val waitMs = TtsEchoGuard.remainingCooldownMs(TtsEchoGuard.POST_TTS_COOLDOWN_MS)
            if (waitMs > 0L) {
                delay(waitMs)
            }
        }
    }

    /**
     * When a user configures a Latin-script custom greeting like "Sare mama" while Telugu TTS is
     * selected (or vice-versa), pick a locale that won't silently drop or garble the utterance.
     */
    private fun resolveScriptAwareLanguage(text: String, preferred: VoiceLanguage): VoiceLanguage {
        val hasTeluguScript = text.any { it in '\u0C00'..'\u0C7F' }
        val hasLatinLetters = text.any { it in 'A'..'Z' || it in 'a'..'z' }
        return when {
            hasTeluguScript -> VoiceLanguage.TELUGU
            hasLatinLetters && preferred == VoiceLanguage.TELUGU -> VoiceLanguage.ENGLISH
            else -> preferred
        }
    }

    fun checkLanguagePack(language: VoiceLanguage): String? {
        val engine = tts ?: return "TTS engine not initialized."
        return when (engine.isLanguageAvailable(language.toLocale())) {
            TextToSpeech.LANG_MISSING_DATA ->
                "${language.englishName} voice pack is missing. Replies may fall back to English."
            TextToSpeech.LANG_NOT_SUPPORTED ->
                "${language.englishName} voice is not supported by the current TTS engine."
            else -> null
        }
    }

    fun stop() {
        runOnMain {
            activeWatchdogs.values.forEach { mainHandler.removeCallbacks(it) }
            activeWatchdogs.clear()
            completionCallbacks.clear()
            if (isEngineSpeaking()) {
                runCatching { tts?.stop() }
            }
            audioFocusHelper.abandonFocus()
            TtsEchoGuard.markSpeechFinished(TtsEchoGuard.POST_MANUAL_STOP_COOLDOWN_MS)
            _status.value = _status.value.copy(isSpeaking = false)
            com.example.data.MicStateRepository.resumeAfterTts(150L)
        }
    }

    fun shutdown() {
        runOnMain {
            activeWatchdogs.values.forEach { mainHandler.removeCallbacks(it) }
            activeWatchdogs.clear()
            completionCallbacks.clear()
            TtsEchoGuard.unregisterEngineSpeakingCheck(engineToken)
            runCatching { tts?.stop() }
            runCatching { tts?.shutdown() }
            tts = null
            audioFocusHelper.abandonFocus()
            TtsEchoGuard.markSpeechFinished(TtsEchoGuard.POST_MANUAL_STOP_COOLDOWN_MS)
            _status.value = _status.value.copy(isSpeaking = false)
        }
    }

    private fun applyLocale(engine: TextToSpeech, language: VoiceLanguage): String? {
        val preferred = language.toLocale()
        val result = runCatching { engine.setLanguage(preferred) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
            return null
        }
        val enInRes = runCatching { engine.setLanguage(Locale.forLanguageTag("en-IN")) }
            .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (enInRes == TextToSpeech.LANG_MISSING_DATA || enInRes == TextToSpeech.LANG_NOT_SUPPORTED) {
            runCatching { engine.setLanguage(Locale.US) }
        }
        return "${language.englishName} TTS voice pack not installed on device; using English fallback."
    }

    fun preWarm() {
        runOnMain {
            tts?.let { preWarmVoices(it) }
        }
    }

    private fun preWarmVoices(engine: TextToSpeech) {
        runCatching {
            val teAvail = engine.isLanguageAvailable(Locale.forLanguageTag("te-IN"))
            val enAvail = engine.isLanguageAvailable(Locale.forLanguageTag("en-IN"))
            if (enAvail >= TextToSpeech.LANG_AVAILABLE) {
                engine.setLanguage(Locale.forLanguageTag("en-IN"))
            }
            if (teAvail >= TextToSpeech.LANG_AVAILABLE) {
                engine.setLanguage(Locale.forLanguageTag("te-IN"))
            }
            engine.setSpeechRate(currentSpeechRate)
        }
    }

    companion object {
        private const val TAG = "VoiceReplyManager"
        const val TTS_MAIN_CALLBACK_DELAY_MS = 60L
        const val TTS_WATCHDOG_CHECK_MS = 2_000L
        const val TTS_GREETING_WATCHDOG_MS = 4_000L
        private const val TTS_WATCHDOG_POLL_MS = 350L
    }
}
