package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.UserPreferences
import com.example.model.VoiceLanguage

/**
 * Monitors battery level and charger connect/disconnect events dynamically while active.
 * Speaks a short Telugu/English voice alert once per charge cycle when hitting the
 * user-selected target (85% or 100%) and optionally on charger connect/disconnect.
 */
class BatteryAlertMonitor(
    private val context: Context,
    private val getPrefs: () -> UserPreferences,
    private val onSpeakAlert: (message: String, language: VoiceLanguage) -> Unit
) {
    private var registered = false
    private var lastAlertedTarget: Int = -1
    private var lastChargingKnown: Boolean? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val prefs = getPrefs()
            if (!prefs.batteryAlertsEnabled) return
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    lastChargingKnown = true
                    if (prefs.chargerAlertsEnabled) {
                        val msg = when (prefs.language) {
                            VoiceLanguage.TELUGU -> "చార్జర్ కనెక్ట్ అయింది."
                            VoiceLanguage.ENGLISH -> "Charger connected."
                        }
                        onSpeakAlert(msg, prefs.language)
                    }
                }

                Intent.ACTION_POWER_DISCONNECTED -> {
                    lastChargingKnown = false
                    lastAlertedTarget = -1
                    if (prefs.chargerAlertsEnabled) {
                        val msg = when (prefs.language) {
                            VoiceLanguage.TELUGU -> "చార్జర్ డిస్కనెక్ట్ అయింది."
                            VoiceLanguage.ENGLISH -> "Charger disconnected."
                        }
                        onSpeakAlert(msg, prefs.language)
                    }
                }

                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                    if (level < 0 || scale <= 0) return
                    val pct = (level * 100) / scale
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                    val target = if (prefs.batteryAlertTargetPercent == 85) 85 else 100

                    if (!isCharging && pct < target - 5) {
                        lastAlertedTarget = -1
                    }
                    lastChargingKnown = isCharging

                    if (isCharging && pct >= target && lastAlertedTarget != target) {
                        lastAlertedTarget = target
                        val msg = when (prefs.language) {
                            VoiceLanguage.TELUGU -> if (target >= 100) {
                                "బ్యాటరీ 100 శాతం ఫుల్ చార్జ్ అయింది. చార్జర్ తీసివేయండి."
                            } else {
                                "బ్యాటరీ $pct శాతం చార్జ్ అయింది. బ్యాటరీ ఆరోగ్యం కోసం చార్జర్ తీసివేయవచ్చు."
                            }
                            VoiceLanguage.ENGLISH -> if (target >= 100) {
                                "Battery is fully charged at 100 percent. You can unplug the charger."
                            } else {
                                "Battery has reached $pct percent. You can unplug the charger now."
                            }
                        }
                        onSpeakAlert(msg, prefs.language)
                    }
                }
            }
        }
    }

    fun start() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            registered = true
        }.onFailure { e ->
            Log.w(TAG, "Failed to register BatteryAlertMonitor receiver", e)
        }
    }

    fun stop() {
        if (!registered) return
        runCatching { context.unregisterReceiver(receiver) }
        registered = false
    }

    companion object {
        private const val TAG = "BatteryAlertMonitor"
    }
}
