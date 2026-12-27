package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.SmsManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.BusyModeStore
import com.example.model.VoiceLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Monitors incoming call state when Busy Mode is enabled.
 * On CALL_STATE_RINGING:
 *  - Looks up caller name on Dispatchers.IO via ContactsHelper
 *  - Announces caller name via onAnnounce callback (TTS)
 *  - Sends polite SMS auto-reply if SEND_SMS is granted
 *  - Optionally declines the call via TelecomManager.endCall() if autoDecline is enabled
 */
class BusyCallMonitor(
    private val context: Context,
    private val getLanguage: () -> VoiceLanguage,
    private val onAnnounce: (String, VoiceLanguage) -> Unit
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var telephonyManager: TelephonyManager? = null
    private var modernCallback: TelephonyCallback? = null
    @Suppress("DEPRECATION")
    private var legacyListener: PhoneStateListener? = null
    private var isRegistered = false
    private var lastRepliedNumber: String = ""
    private var lastRepliedAtMs: Long = 0L

    fun start() {
        if (isRegistered) return
        val hasPhoneState = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) {
            Log.d(TAG, "READ_PHONE_STATE not granted — BusyCallMonitor waiting")
            return
        }

        val tm = appContext.getSystemService(TelephonyManager::class.java) ?: return
        telephonyManager = tm

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        handleCallState(state, "")
                    }
                }
                tm.registerTelephonyCallback(appContext.mainExecutor, cb)
                modernCallback = cb
            } else {
                @Suppress("DEPRECATION")
                val listener = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                        handleCallState(state, phoneNumber.orEmpty())
                    }
                }
                @Suppress("DEPRECATION")
                tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
                legacyListener = listener
            }
            isRegistered = true
            Log.i(TAG, "BusyCallMonitor registered")
        }.onFailure { e ->
            Log.w(TAG, "Failed to register BusyCallMonitor", e)
        }
    }

    fun stop() {
        if (!isRegistered) return
        val tm = telephonyManager
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                modernCallback?.let { tm?.unregisterTelephonyCallback(it) }
                modernCallback = null
            } else {
                @Suppress("DEPRECATION")
                legacyListener?.let { tm?.listen(it, PhoneStateListener.LISTEN_NONE) }
                legacyListener = null
            }
        }
        isRegistered = false
    }

    private fun handleCallState(state: Int, incomingNumber: String) {
        if (state != TelephonyManager.CALL_STATE_RINGING) return
        val settings = BusyModeStore.getSettings(appContext)
        if (!settings.enabled) return

        val now = System.currentTimeMillis()
        val dedupeKey = incomingNumber.ifBlank { "unknown_caller" }
        if (dedupeKey == lastRepliedNumber && now - lastRepliedAtMs < 30_000L) return
        lastRepliedNumber = dedupeKey
        lastRepliedAtMs = now

        scope.launch {
            val lang = getLanguage()
            val callerName = if (incomingNumber.isNotBlank()) {
                ContactsHelper.findCallerNameByNumber(appContext, incomingNumber)
            } else {
                null
            }
            val displayCaller = callerName ?: incomingNumber.ifBlank {
                if (lang == VoiceLanguage.TELUGU) "తెలియని నంబర్" else "unknown caller"
            }

            // 1. Announce caller aloud
            val announcement = when (lang) {
                VoiceLanguage.TELUGU -> "$displayCaller కాల్ చేస్తున్నారు. Busy Mode ఆన్‌లో ఉంది."
                VoiceLanguage.ENGLISH -> "Incoming call from $displayCaller. Busy Mode is active."
            }
            onAnnounce(announcement, lang)

            // 2. Send polite SMS auto-reply when number is available and SEND_SMS is granted
            if (incomingNumber.isNotBlank()) {
                sendAutoReplySms(incomingNumber, settings.replyMessage)
            }

            // 3. Optionally decline the incoming call
            if (settings.autoDecline) {
                val endRes = ContactsHelper.endCurrentCall(appContext, lang)
                Log.i(TAG, "Busy Mode auto-decline result: ${endRes.message}")
            }
        }
    }

    private fun sendAutoReplySms(number: String, message: String) {
        val hasSms = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasSms) {
            Log.d(TAG, "SEND_SMS not granted — skipping Busy Mode SMS auto-reply")
            return
        }
        runCatching {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            smsManager?.sendTextMessage(number, null, message, null, null)
            Log.i(TAG, "Sent Busy Mode auto-reply SMS to $number")
        }.onFailure { e ->
            Log.w(TAG, "Failed to send Busy Mode SMS to $number", e)
        }
    }

    companion object {
        private const val TAG = "BusyCallMonitor"
    }
}
