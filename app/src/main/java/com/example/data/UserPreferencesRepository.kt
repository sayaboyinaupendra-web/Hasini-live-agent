package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiEnginePreference
import com.example.model.SpeechRecognitionMode
import com.example.model.VoiceLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.voiceAgentDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voiceagent_preferences"
)

data class UserPreferences(
    val language: VoiceLanguage = VoiceLanguage.TELUGU,
    val autoSpeak: Boolean = true,
    val alwaysUseGemini: Boolean = false,
    val speechRate: Float = 1.1f,
    val disclosureAccepted: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val preferredAiEngine: AiEnginePreference = AiEnginePreference.AUTO,
    val batteryAlertsEnabled: Boolean = false,
    val batteryAlertTargetPercent: Int = 100,
    val chargerAlertsEnabled: Boolean = true,
    val speechRecognitionMode: SpeechRecognitionMode = SpeechRecognitionMode.AUTO,
    val keepScreenOnWhileWorking: Boolean = true,
    val keepScreenOnWhileMicActive: Boolean = true
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val ALWAYS_GEMINI = booleanPreferencesKey("always_use_gemini")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val DISCLOSURE_ACCEPTED = booleanPreferencesKey("disclosure_accepted")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val PREFERRED_AI_ENGINE = stringPreferencesKey("preferred_ai_engine")
        val BATTERY_ALERTS_ENABLED = booleanPreferencesKey("battery_alerts_enabled")
        val BATTERY_ALERT_TARGET = intPreferencesKey("battery_alert_target_percent")
        val CHARGER_ALERTS_ENABLED = booleanPreferencesKey("charger_alerts_enabled")
        val SPEECH_RECOGNITION_MODE = stringPreferencesKey("speech_recognition_mode")
        val KEEP_SCREEN_ON_WORKING = booleanPreferencesKey("keep_screen_on_working")
        val KEEP_SCREEN_ON_MIC = booleanPreferencesKey("keep_screen_on_mic")
    }

    val preferences: Flow<UserPreferences> = context.voiceAgentDataStore.data.map { prefs ->
        val rawTarget = prefs[Keys.BATTERY_ALERT_TARGET] ?: 100
        UserPreferences(
            language = VoiceLanguage.fromCode(prefs[Keys.LANGUAGE]),
            autoSpeak = prefs[Keys.AUTO_SPEAK] ?: true,
            alwaysUseGemini = prefs[Keys.ALWAYS_GEMINI] ?: false,
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.1f).coerceIn(0.7f, 1.5f),
            disclosureAccepted = prefs[Keys.DISCLOSURE_ACCEPTED] ?: false,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            preferredAiEngine = AiEnginePreference.fromCode(prefs[Keys.PREFERRED_AI_ENGINE]),
            batteryAlertsEnabled = prefs[Keys.BATTERY_ALERTS_ENABLED] ?: false,
            batteryAlertTargetPercent = if (rawTarget == 85) 85 else 100,
            chargerAlertsEnabled = prefs[Keys.CHARGER_ALERTS_ENABLED] ?: true,
            speechRecognitionMode = SpeechRecognitionMode.fromCode(prefs[Keys.SPEECH_RECOGNITION_MODE]),
            keepScreenOnWhileWorking = prefs[Keys.KEEP_SCREEN_ON_WORKING] ?: true,
            keepScreenOnWhileMicActive = prefs[Keys.KEEP_SCREEN_ON_MIC] ?: true
        )
    }

    suspend fun setLanguage(language: VoiceLanguage) {
        context.voiceAgentDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setAlwaysUseGemini(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.ALWAYS_GEMINI] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.voiceAgentDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.7f, 1.5f) }
    }

    suspend fun setDisclosureAccepted(accepted: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.DISCLOSURE_ACCEPTED] = accepted }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setPreferredAiEngine(engine: AiEnginePreference) {
        context.voiceAgentDataStore.edit { it[Keys.PREFERRED_AI_ENGINE] = engine.code }
    }

    suspend fun setBatteryAlertsEnabled(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.BATTERY_ALERTS_ENABLED] = enabled }
    }

    suspend fun setBatteryAlertTargetPercent(targetPercent: Int) {
        val safe = if (targetPercent == 85) 85 else 100
        context.voiceAgentDataStore.edit { it[Keys.BATTERY_ALERT_TARGET] = safe }
    }

    suspend fun setChargerAlertsEnabled(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.CHARGER_ALERTS_ENABLED] = enabled }
    }

    suspend fun setSpeechRecognitionMode(mode: SpeechRecognitionMode) {
        context.voiceAgentDataStore.edit { it[Keys.SPEECH_RECOGNITION_MODE] = mode.code }
    }

    suspend fun setKeepScreenOnWhileWorking(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.KEEP_SCREEN_ON_WORKING] = enabled }
    }

    suspend fun setKeepScreenOnWhileMicActive(enabled: Boolean) {
        context.voiceAgentDataStore.edit { it[Keys.KEEP_SCREEN_ON_MIC] = enabled }
    }
}
