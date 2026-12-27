package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.util.Log
import com.example.model.VoiceLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class IncomingMessage(
    val id: String = UUID.randomUUID().toString(),
    val notificationKey: String,
    val packageName: String,
    val appLabel: String,
    val sender: String,
    val text: String,
    val timestampMs: Long,
    val replyPendingIntent: PendingIntent? = null,
    val remoteInputs: Array<RemoteInput>? = null
) {
    val canReply: Boolean
        get() = replyPendingIntent != null && !remoteInputs.isNullOrEmpty()
}

/**
 * In-memory inbox of recent incoming WhatsApp/SMS messages captured by
 * [VoiceNotificationListenerService]. Never persisted to disk or uploaded.
 */
object MessageInboxStore {
    private const val TAG = "MessageInboxStore"
    private const val MAX_MESSAGES = 20

    private val lock = Any()
    private val _messages = MutableStateFlow<List<IncomingMessage>>(emptyList())
    val messages: StateFlow<List<IncomingMessage>> = _messages.asStateFlow()

    fun addOrUpdate(message: IncomingMessage) {
        synchronized(lock) {
            val current = _messages.value.toMutableList()
            // Deduplicate identical recent messages from the same notification/sender/text.
            val dupIdx = current.indexOfFirst {
                it.packageName == message.packageName &&
                    it.sender.equals(message.sender, ignoreCase = true) &&
                    it.text == message.text
            }
            if (dupIdx >= 0) {
                current.removeAt(dupIdx)
            }
            current.add(0, message)
            if (current.size > MAX_MESSAGES) {
                current.subList(MAX_MESSAGES, current.size).clear()
            }
            _messages.value = current
        }
    }

    fun clear() {
        synchronized(lock) {
            _messages.value = emptyList()
        }
    }

    fun getLatest(): List<IncomingMessage> = _messages.value

    fun getLatestReplyable(): IncomingMessage? =
        _messages.value.firstOrNull { it.canReply }

    fun isAccessEnabled(context: Context): Boolean {
        val expected = ComponentName(context, VoiceNotificationListenerService::class.java)
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        while (splitter.hasNext()) {
            val comp = ComponentName.unflattenFromString(splitter.next())
            if (comp != null && comp == expected) return true
        }
        return false
    }

    fun openSettings(context: Context): Boolean = runCatching {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.onFailure { e ->
        Log.w(TAG, "Unable to open Notification Listener settings", e)
    }.getOrDefault(false)

    fun buildReadMessagesReply(
        context: Context,
        language: VoiceLanguage,
        maxCount: Int = 3
    ): Pair<Boolean, String> {
        if (!isAccessEnabled(context)) {
            openSettings(context)
            val msg = when (language) {
                VoiceLanguage.TELUGU -> "వాట్సాప్ మెసేజ్‌లు చదవడానికి సెట్టింగ్స్‌లో నోటిఫికేషన్ యాక్సెస్ ఆన్ చేయండి. ఇప్పుడే సెట్టింగ్స్ ఓపెన్ చేస్తున్నాను."
                VoiceLanguage.ENGLISH -> "Please enable Notification Access in Settings to read WhatsApp and SMS messages. Opening Settings now."
            }
            return false to msg
        }

        val list = _messages.value.take(maxCount)
        if (list.isEmpty()) {
            val msg = when (language) {
                VoiceLanguage.TELUGU -> "ప్రస్తుతం కొత్త వాట్సాప్ లేదా ఎస్ఎంఎస్ మెసేజ్‌లు లేవు."
                VoiceLanguage.ENGLISH -> "There are no recent WhatsApp or SMS messages right now."
            }
            return true to msg
        }

        val summary = when (language) {
            VoiceLanguage.TELUGU -> {
                val items = list.joinToString(" ") { m ->
                    "${m.sender} నుండి: ${m.text.take(120)}."
                }
                "మీకు ${list.size} కొత్త మెసేజ్‌లు ఉన్నాయి. $items"
            }
            VoiceLanguage.ENGLISH -> {
                val items = list.joinToString(" ") { m ->
                    "From ${m.sender}: ${m.text.take(120)}."
                }
                "You have ${list.size} recent ${if (list.size == 1) "message" else "messages"}. $items"
            }
        }
        return true to summary
    }

    fun buildReadEmailsReply(
        context: Context,
        language: VoiceLanguage,
        maxCount: Int = 3
    ): Pair<Boolean, String> {
        if (!isAccessEnabled(context)) {
            openSettings(context)
            val msg = when (language) {
                VoiceLanguage.TELUGU -> "ఈమెయిల్స్ చదవడానికి సెట్టింగ్స్‌లో నోటిఫికేషన్ యాక్సెస్ ఆన్ చేయండి. ఇప్పుడే సెట్టింగ్స్ ఓపెన్ చేస్తున్నాను."
                VoiceLanguage.ENGLISH -> "Please enable Notification Access in Settings to read Gmail notifications. Opening Settings now."
            }
            return false to msg
        }

        val emails = _messages.value
            .filter { it.packageName == "com.google.android.gm" || it.appLabel.equals("Gmail", ignoreCase = true) }
            .take(maxCount)
        if (emails.isEmpty()) {
            val msg = when (language) {
                VoiceLanguage.TELUGU -> "ప్రస్తుతం కొత్త Gmail ఈమెయిల్ నోటిఫికేషన్లు లేవు."
                VoiceLanguage.ENGLISH -> "There are no recent Gmail email notifications right now."
            }
            return true to msg
        }

        val summary = when (language) {
            VoiceLanguage.TELUGU -> {
                val items = emails.joinToString(" ") { m ->
                    "${m.sender} నుండి: ${m.text.take(120)}."
                }
                "మీకు ${emails.size} కొత్త ఈమెయిల్స్ ఉన్నాయి. $items"
            }
            VoiceLanguage.ENGLISH -> {
                val items = emails.joinToString(" ") { m ->
                    "From ${m.sender}: ${m.text.take(120)}."
                }
                "You have ${emails.size} recent ${if (emails.size == 1) "email" else "emails"}. $items"
            }
        }
        return true to summary
    }

    fun replyToLatest(
        context: Context,
        replyText: String,
        language: VoiceLanguage
    ): Pair<Boolean, String> {
        val cleanReply = replyText.trim()
        if (cleanReply.isBlank()) {
            val msg = when (language) {
                VoiceLanguage.TELUGU -> "పంపాల్సిన రిప్లై మెసేజ్ చెప్పండి."
                VoiceLanguage.ENGLISH -> "Please say the reply message you want to send."
            }
            return false to msg
        }

        if (!isAccessEnabled(context)) {
            openSettings(context)
            val msg = when (language) {
                VoiceLanguage.TELUGU -> "రిప్లై పంపడానికి సెట్టింగ్స్‌లో నోటిఫికేషన్ యాక్సెస్ ఆన్ చేయండి. ఇప్పుడే సెట్టింగ్స్ ఓపెన్ చేస్తున్నాను."
                VoiceLanguage.ENGLISH -> "Please enable Notification Access in Settings to reply to messages. Opening Settings now."
            }
            return false to msg
        }

        val target = getLatestReplyable()
        if (target == null) {
            val msg = when (language) {
                VoiceLanguage.TELUGU -> "రిప్లై ఇవ్వడానికి కొత్త మెసేజ్ ఏదీ దొరకలేదు."
                VoiceLanguage.ENGLISH -> "I couldn't find a recent message that supports quick reply."
            }
            return false to msg
        }

        val remoteInputs = target.remoteInputs ?: return false to "Quick reply unavailable."
        val pendingIntent = target.replyPendingIntent ?: return false to "Quick reply unavailable."

        return try {
            val replyIntent = Intent()
            val results = Bundle()
            for (input in remoteInputs) {
                results.putCharSequence(input.resultKey, cleanReply)
            }
            RemoteInput.addResultsToIntent(remoteInputs, replyIntent, results)
            pendingIntent.send(context, 0, replyIntent)
            val msg = when (language) {
                VoiceLanguage.TELUGU -> "${target.sender} కు రిప్లై పంపించాను: $cleanReply"
                VoiceLanguage.ENGLISH -> "Replied to ${target.sender}: $cleanReply"
            }
            true to msg
        } catch (e: Exception) {
            Log.w(TAG, "Failed to send RemoteInput reply", e)
            val msg = when (language) {
                VoiceLanguage.TELUGU -> "ఇప్పుడు రిప్లై పంపలేకపోయాను. మళ్లీ ప్రయత్నించండి."
                VoiceLanguage.ENGLISH -> "Couldn't send that reply right now. Please try again."
            }
            false to msg
        }
    }
}

/**
 * Listens for incoming WhatsApp and SMS notifications and stores recent entries
 * strictly in memory inside [MessageInboxStore] for voice readout and RemoteInput reply.
 */
class VoiceNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName.orEmpty()
        val notification = sbn.notification ?: return

        // Skip summary headers for grouped notifications.
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val isWhatsApp = pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b"
        val isGmail = pkg == "com.google.android.gm"
        val isSmsApp = pkg in SMS_PACKAGES || notification.category == Notification.CATEGORY_MESSAGE
        if (!isWhatsApp && !isSmsApp && !isGmail) return

        val extras = notification.extras ?: return
        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim()
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        val sender = when {
            !convTitle.isNullOrBlank() && !title.isNullOrBlank() && convTitle != title -> "$title ($convTitle)"
            !title.isNullOrBlank() -> title
            !convTitle.isNullOrBlank() -> convTitle
            isGmail -> "Gmail"
            isWhatsApp -> "WhatsApp"
            else -> "Message"
        }

        if (text.isBlank()) return
        // Filter out generic background notifications.
        val lower = text.lowercase()
        if (lower.contains("checking for new messages") ||
            lower.contains("backup in progress") ||
            lower.contains("syncing mail")
        ) return

        val replyAction = notification.actions?.firstOrNull { action ->
            action.actionIntent != null && !action.remoteInputs.isNullOrEmpty()
        }

        val appLabel = when (pkg) {
            "com.whatsapp", "com.whatsapp.w4b" -> "WhatsApp"
            "com.google.android.gm" -> "Gmail"
            else -> "SMS"
        }

        MessageInboxStore.addOrUpdate(
            IncomingMessage(
                notificationKey = sbn.key,
                packageName = pkg,
                appLabel = appLabel,
                sender = sender,
                text = text,
                timestampMs = sbn.postTime,
                replyPendingIntent = replyAction?.actionIntent,
                remoteInputs = replyAction?.remoteInputs
            )
        )
        Log.d(TAG, "Captured $appLabel message from $sender (reply=${replyAction != null})")
    }

    companion object {
        private const val TAG = "VoiceNotifListener"
        private val SMS_PACKAGES = setOf(
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.android.mms",
            "com.oneplus.mms",
            "com.coloros.mms",
            "com.miui.mms"
        )
    }
}
