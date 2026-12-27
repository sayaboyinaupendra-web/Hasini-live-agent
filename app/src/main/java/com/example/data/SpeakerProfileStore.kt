package com.example.data

import android.content.Context
import com.example.voice.VoiceFingerprintExtractor

enum class SpeakerSensitivity(
    val key: String,
    val label: String,
    val threshold: Float,
    val shortHint: String
) {
    LOW("low", "Low", 0.45f, "Forgiving · Best for noise, distance & pitch changes"),
    MEDIUM("medium", "Medium", 0.60f, "Balanced owner matching"),
    HIGH("high", "High", 0.74f, "Strict · Best in quiet rooms");

    companion object {
        fun fromKey(raw: String?): SpeakerSensitivity =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: LOW
    }
}

data class SpeakerVoiceProfile(
    val isRegistered: Boolean = false,
    val onlyRespondToMyVoice: Boolean = false,
    val sampleCount: Int = 0,
    val threshold: Float = SpeakerSensitivity.LOW.threshold,
    val sensitivity: SpeakerSensitivity = SpeakerSensitivity.LOW,
    val registeredAtMs: Long = 0L
) {
    companion object {
        const val REQUIRED_SAMPLES = 3
        val DEFAULT_THRESHOLD: Float get() = SpeakerSensitivity.LOW.threshold
    }
}

data class SpeakerMatchResult(
    val matched: Boolean,
    val similarity: Float,
    val threshold: Float,
    val sensitivity: SpeakerSensitivity,
    val sourceLabel: String
)

/**
 * Persists the lightweight on-device MFCC voice fingerprint profile in private SharedPreferences.
 * No raw audio is saved; only the averaged 13-dim MFCC centroid, individual sample vectors for
 * forgiving best-of-N matching, and the user's selected sensitivity level.
 */
class SpeakerProfileStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun getProfile(): SpeakerVoiceProfile {
        val rawVec = prefs.getString(KEY_CENTROID, "").orEmpty()
        val sampleCount = prefs.getInt(KEY_SAMPLE_COUNT, 0)
        val registered = rawVec.isNotBlank() && sampleCount >= SpeakerVoiceProfile.REQUIRED_SAMPLES
        val enabled = registered && prefs.getBoolean(KEY_LOCK_ENABLED, false)
        val sensitivity = SpeakerSensitivity.fromKey(prefs.getString(KEY_SENSITIVITY, SpeakerSensitivity.LOW.key))
        return SpeakerVoiceProfile(
            isRegistered = registered,
            onlyRespondToMyVoice = enabled,
            sampleCount = if (registered) sampleCount else 0,
            threshold = sensitivity.threshold,
            sensitivity = sensitivity,
            registeredAtMs = prefs.getLong(KEY_REGISTERED_AT, 0L)
        )
    }

    fun saveEnrolledSamples(samples: List<FloatArray>): SpeakerVoiceProfile {
        require(samples.size >= SpeakerVoiceProfile.REQUIRED_SAMPLES) {
            "Need at least ${SpeakerVoiceProfile.REQUIRED_SAMPLES} voice samples"
        }
        val centroid = VoiceFingerprintExtractor.averageCentroid(samples)
        val serializedCentroid = centroid.joinToString(",") { it.toString() }
        val serializedSamples = samples.joinToString(";") { vec -> vec.joinToString(",") { it.toString() } }
        val sensitivity = SpeakerSensitivity.fromKey(prefs.getString(KEY_SENSITIVITY, SpeakerSensitivity.LOW.key))
        val now = System.currentTimeMillis()

        prefs.edit()
            .putString(KEY_CENTROID, serializedCentroid)
            .putString(KEY_SAMPLES, serializedSamples)
            .putInt(KEY_SAMPLE_COUNT, samples.size)
            .putString(KEY_SENSITIVITY, sensitivity.key)
            .putFloat(KEY_THRESHOLD, sensitivity.threshold)
            .putBoolean(KEY_LOCK_ENABLED, false)
            .putLong(KEY_REGISTERED_AT, now)
            .apply()

        return getProfile()
    }

    fun setSensitivity(sensitivity: SpeakerSensitivity) {
        prefs.edit()
            .putString(KEY_SENSITIVITY, sensitivity.key)
            .putFloat(KEY_THRESHOLD, sensitivity.threshold)
            .apply()
    }

    fun setOnlyRespondToMyVoice(enabled: Boolean) {
        // Always allow turning the lock OFF anytime so the user is never hard-blocked.
        if (!enabled) {
            prefs.edit().putBoolean(KEY_LOCK_ENABLED, false).apply()
            return
        }
        if (!getProfile().isRegistered) return
        prefs.edit().putBoolean(KEY_LOCK_ENABLED, true).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    fun verify(candidateVector: FloatArray): Boolean =
        verifyDetailed(candidateVector, sourceLabel = "audio").matched

    fun verifyDetailed(candidateVector: FloatArray, sourceLabel: String): SpeakerMatchResult {
        val sensitivity = SpeakerSensitivity.fromKey(prefs.getString(KEY_SENSITIVITY, SpeakerSensitivity.LOW.key))
        val threshold = sensitivity.threshold
        val referenceVectors = loadReferenceVectors()
        if (referenceVectors.isEmpty()) {
            return SpeakerMatchResult(
                matched = false,
                similarity = 0f,
                threshold = threshold,
                sensitivity = sensitivity,
                sourceLabel = sourceLabel
            )
        }
        // Best similarity across centroid + individual enrolled samples for natural voice variation.
        val bestSimilarity = referenceVectors.maxOf { ref ->
            VoiceFingerprintExtractor.cosineSimilarity(candidateVector, ref)
        }
        return SpeakerMatchResult(
            matched = bestSimilarity >= threshold,
            similarity = bestSimilarity,
            threshold = threshold,
            sensitivity = sensitivity,
            sourceLabel = sourceLabel
        )
    }

    fun similarityScore(candidateVector: FloatArray): Float? {
        val referenceVectors = loadReferenceVectors()
        if (referenceVectors.isEmpty()) return null
        return referenceVectors.maxOf { ref ->
            VoiceFingerprintExtractor.cosineSimilarity(candidateVector, ref)
        }
    }

    private fun loadReferenceVectors(): List<FloatArray> {
        val refs = mutableListOf<FloatArray>()
        loadVector(prefs.getString(KEY_CENTROID, ""))?.let { refs.add(it) }
        val rawSamples = prefs.getString(KEY_SAMPLES, "").orEmpty()
        if (rawSamples.isNotBlank()) {
            rawSamples.split(";").forEach { entry ->
                loadVector(entry)?.let { refs.add(it) }
            }
        }
        return refs
    }

    private fun loadVector(raw: String?): FloatArray? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val parts = raw.split(",")
            FloatArray(parts.size) { i -> parts[i].toFloat() }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    companion object {
        private const val PREFS_NAME = "voiceagent_speaker_mfcc_prefs"
        private const val KEY_CENTROID = "mfcc_centroid"
        private const val KEY_SAMPLES = "mfcc_samples"
        private const val KEY_SAMPLE_COUNT = "sample_count"
        private const val KEY_THRESHOLD = "match_threshold"
        private const val KEY_SENSITIVITY = "match_sensitivity"
        private const val KEY_LOCK_ENABLED = "only_my_voice_enabled_v2"
        private const val KEY_REGISTERED_AT = "registered_at_ms"
    }
}
