package com.example.data

import android.content.Context
import android.util.Base64
import com.example.model.AgentAction
import com.example.model.AgentActionType
import com.example.service.InstalledAppsRepository
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

data class OwnerVoiceProfile(
    val isEnrolled: Boolean = false,
    val isEnabled: Boolean = false,
    val ownerName: String = "Owner",
    val enrolledAt: Long = 0L
)

/**
 * On-device Owner Voice Profile & secret passphrase verification stored in private SharedPreferences.
 * Stores only a salted SHA-256 hash of the normalized passphrase — never plaintext and never logged.
 */
class OwnerVoiceProfileStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun getProfile(): OwnerVoiceProfile {
        val hash = prefs.getString(KEY_HASH, "").orEmpty()
        val enrolled = hash.isNotBlank()
        return OwnerVoiceProfile(
            isEnrolled = enrolled,
            isEnabled = enrolled && prefs.getBoolean(KEY_ENABLED, true),
            ownerName = prefs.getString(KEY_OWNER_NAME, "Owner").orEmpty().ifBlank { "Owner" },
            enrolledAt = prefs.getLong(KEY_ENROLLED_AT, 0L)
        )
    }

    fun enroll(ownerName: String, rawPassphrase: String): Boolean {
        val normalized = normalize(rawPassphrase)
        if (normalized.length < 2) return false

        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val salt = Base64.encodeToString(saltBytes, Base64.NO_WRAP)
        val hash = sha256Hex("$salt:$normalized")

        prefs.edit()
            .putString(KEY_OWNER_NAME, ownerName.trim().ifBlank { "Owner" })
            .putString(KEY_SALT, salt)
            .putString(KEY_HASH, hash)
            .putBoolean(KEY_ENABLED, true)
            .putLong(KEY_ENROLLED_AT, System.currentTimeMillis())
            .apply()
        return true
    }

    fun setEnabled(enabled: Boolean) {
        if (!getProfile().isEnrolled) return
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    fun verifyPassphrase(spokenOrTyped: String): Boolean {
        val salt = prefs.getString(KEY_SALT, "").orEmpty()
        val storedHash = prefs.getString(KEY_HASH, "").orEmpty()
        if (salt.isBlank() || storedHash.isBlank()) return true // Not enrolled

        val candidate = normalize(spokenOrTyped)
        if (candidate.isBlank()) return false

        val candidateHash = sha256Hex("$salt:$candidate")
        return MessageDigest.isEqual(
            candidateHash.toByteArray(Charsets.UTF_8),
            storedHash.toByteArray(Charsets.UTF_8)
        )
    }

    fun isVerificationRequired(context: Context, actions: List<AgentAction>): Boolean {
        val profile = getProfile()
        if (!profile.isEnrolled || !profile.isEnabled) return false

        return actions.any { isSensitiveAction(context, it) }
    }

    /**
     * Always returns true for high-impact actions (uninstall, SMS, email, WhatsApp send,
     * orders/payments) regardless of whether an owner passphrase has been enrolled.
     */
    fun isSafetyConfirmationRequired(context: Context, actions: List<AgentAction>): Boolean =
        actions.any { action ->
            when (action.type) {
                AgentActionType.UNINSTALL_APP,
                AgentActionType.SEND_SMS,
                AgentActionType.COMPOSE_EMAIL,
                AgentActionType.OPEN_WHATSAPP_CHAT,
                AgentActionType.REPLY_NOTIFICATION -> true
                AgentActionType.CLICK_TEXT -> isPaymentOrOrderTarget(action.target.orEmpty())
                else -> false
            }
        }

    fun describeSensitiveAction(context: Context, actions: List<AgentAction>): String {
        val action = actions.firstOrNull { isSensitiveAction(context, it) } ?: return "this action"
        return when (action.type) {
            AgentActionType.UNINSTALL_APP -> "uninstalling ${action.target.orEmpty().ifBlank { "an app" }}"
            AgentActionType.LOCK_SCREEN -> "locking the phone"
            AgentActionType.OPEN_WHATSAPP_CHAT -> "sending a WhatsApp message"
            AgentActionType.REPLY_NOTIFICATION -> "replying to the latest message"
            AgentActionType.SEND_SMS -> "sending an SMS message"
            AgentActionType.COMPOSE_EMAIL -> "composing an email"
            AgentActionType.CLICK_TEXT -> "tapping \"${action.target.orEmpty()}\""
            AgentActionType.OPEN_APP -> "opening sensitive app ${action.target.orEmpty()}"
            else -> action.description.ifBlank { "this sensitive action" }
        }
    }

    private fun isSensitiveAction(context: Context, action: AgentAction): Boolean =
        when (action.type) {
            AgentActionType.UNINSTALL_APP,
            AgentActionType.LOCK_SCREEN,
            AgentActionType.SEND_SMS,
            AgentActionType.COMPOSE_EMAIL,
            AgentActionType.OPEN_WHATSAPP_CHAT,
            AgentActionType.REPLY_NOTIFICATION -> true
            AgentActionType.CLICK_TEXT -> isPaymentOrOrderTarget(action.target.orEmpty())
            AgentActionType.OPEN_APP -> InstalledAppsRepository.isSensitiveAppQuery(
                context,
                action.target.orEmpty()
            )
            else -> false
        }

    fun isPaymentOrOrderTarget(rawTarget: String): Boolean {
        val lower = rawTarget.trim().lowercase(Locale.ROOT)
        if (lower.isBlank()) return false
        val sensitivePhrases = listOf(
            "buy now", "place order", "submit order", "pay now", "proceed to pay",
            "proceed to checkout", "checkout", "complete payment", "confirm order",
            "confirm payment", "make payment", "pay with upi", "send money",
            "confirm purchase", "order now", "transfer", "upi",
            "ఆర్డర్", "చెల్లించు", "కొనుగోలు", "పేమెంట్", "డబ్బులు పంపు",
            "ऑर्डर", "भुगतान", "पैसे भेजें"
        )
        return sensitivePhrases.any { lower.contains(it) } ||
            lower == "send" || lower == "pay" || lower == "పంపించు" || lower == "भेजें"
    }

    private fun normalize(input: String): String =
        input.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[,.;:!?\"'`]+"), "")
            .replace(Regex("\\s+"), " ")

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val PREFS_NAME = "voiceagent_owner_voice_profile"
        private const val KEY_OWNER_NAME = "owner_name"
        private const val KEY_SALT = "passphrase_salt"
        private const val KEY_HASH = "passphrase_hash"
        private const val KEY_ENABLED = "verification_enabled"
        private const val KEY_ENROLLED_AT = "enrolled_at"
    }
}
