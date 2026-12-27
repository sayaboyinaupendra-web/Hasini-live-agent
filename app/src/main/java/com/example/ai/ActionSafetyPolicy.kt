package com.example.ai

import com.example.model.AgentAction
import com.example.model.AgentActionType
import java.util.Locale

/** Central fail-safe policy for actions that can expose data or create external side effects. */
object ActionSafetyPolicy {
    fun requiresApproval(action: AgentAction, isPaymentOrOrderTarget: Boolean = false): Boolean {
        if (isPaymentOrOrderTarget) return true
        return when (action.type) {
            AgentActionType.UNINSTALL_APP,
            AgentActionType.SEND_SMS,
            AgentActionType.COMPOSE_EMAIL,
            AgentActionType.LOCK_SCREEN,
            AgentActionType.OPEN_WHATSAPP_CHAT,
            AgentActionType.REPLY_NOTIFICATION,
            AgentActionType.SUBMIT_TEXT,
            AgentActionType.CALL_CONTACT,
            AgentActionType.DIAL_NUMBER,
            AgentActionType.END_CALL,
            AgentActionType.CREATE_CALENDAR_EVENT,
            AgentActionType.LOCAL_DEVICE_CONTROL -> true
            AgentActionType.CLICK_TEXT -> containsIrreversibleIntent(action.target.orEmpty())
            AgentActionType.OPEN_APP -> isSensitiveAppName(action.target.orEmpty())
            else -> false
        }
    }

    fun containsIrreversibleIntent(rawTarget: String): Boolean {
        val target = java.text.Normalizer.normalize(rawTarget, java.text.Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .trim()
        if (target.isBlank()) return false
        val words = Regex("[\\p{L}\\p{M}\\p{N}]+")
            .findAll(target).map { it.value }.toSet()
        val criticalWords = setOf(
            "send", "reply", "post", "publish", "delete", "remove", "uninstall",
            "submit", "confirm", "pay", "purchase", "buy", "transfer",
            "checkout", "approve", "authorize", "erase", "revoke",
            "పంపు", "పంపించు", "తొలగించు", "చెల్లించు", "కొను", "సబ్మిట్",
            "भेजें", "भेजो", "हटाएं", "भुगतान"
        )
        return words.any { it in criticalWords }
    }

    private fun isSensitiveAppName(raw: String): Boolean {
        val value = raw.lowercase(Locale.ROOT)
        return listOf("bank", "payment", "paytm", "phonepe", "gpay", "google pay", "upi", "wallet")
            .any(value::contains)
    }
}
