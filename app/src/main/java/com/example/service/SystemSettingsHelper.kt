package com.example.service

import android.app.NotificationManager
import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import java.util.Locale

/**
 * Unified Android device settings controller (Telugu & English only — zero Hindi).
 * Supports Wi-Fi panel, Bluetooth, Mobile Data, Hotspot, Airplane Mode, Location,
 * Brightness, Auto-Rotate, Dark Mode, Volume streams (Media/Ring/Alarm/Notification),
 * Do Not Disturb, Flashlight, Battery Saver, and specific Settings pages.
 */
object SystemSettingsHelper {
    private const val TAG = "SystemSettingsHelper"

    fun openSetting(context: Context, rawSetting: String): AppLauncher.LaunchResult {
        val target = rawSetting.trim().lowercase(Locale.ROOT)
        return when {
            // Wi-Fi settings page (direct ACTION_WIFI_SETTINGS for reliable ColorOS 17 behavior)
            target.contains("wi-fi") || target.contains("wifi") || target.contains("wi fi") || target.contains("వైఫై") || target.contains("వై-ఫై") ->
                launch(context, Intent(Settings.ACTION_WIFI_SETTINGS), "Wi-Fi Settings")

            // Airplane Mode
            target.contains("airplane") || target.contains("aeroplane") || target.contains("flight mode") || target.contains("ఫ్లైట్ మోడ్") || target.contains("ఎయిర్‌ప్లేన్") ->
                launch(context, Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), "Airplane Mode Settings")

            // Auto-Rotate toggle (requires WRITE_SETTINGS)
            target.contains("auto rotate") || target.contains("auto-rotate") || target.contains("autorotate") ||
                target.contains("screen rotation") || target.contains("ఆటో రొటేట్") ->
                toggleAutoRotate(context, target)

            // Dark Mode toggle / Display settings
            target.contains("dark mode") || target.contains("night mode") || target.contains("డార్క్ మోడ్") ->
                handleDarkMode(context, target)

            // Battery Saver
            target.contains("battery saver") || target.contains("power saver") || target.contains("power saving") || target.contains("బ్యాటరీ సేవర్") -> {
                val saverRes = launch(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), "Battery Saver Settings")
                if (saverRes.succeeded) saverRes else launch(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY), "Battery Settings")
            }

            // Hotspot
            target.contains("hotspot") || target.contains("tether") || target.contains("హాట్‌స్పాట్") || target.contains("హాట్ స్పాట్") -> {
                val tetherIntent = Intent().setComponent(
                    ComponentName("com.android.settings", "com.android.settings.TetherSettings")
                )
                val res = launch(context, tetherIntent, "Hotspot Settings")
                if (res.succeeded) res else launch(context, Intent(Settings.ACTION_WIRELESS_SETTINGS), "Hotspot & Network Settings")
            }

            // Bluetooth / Location / Mobile Data / SIM / 5G / Cast / Storage / Security / Privacy / Language / Keyboard / Developer Options
            target.contains("bluetooth") || target.contains("బ్లూటూత్") ->
                launch(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth Settings")

            target.contains("location") || target.contains("gps") || target.contains("లొకేషన్") ->
                launch(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS), "Location Settings")

            target.contains("volume setting") || target.contains("sound setting") ->
                launch(context, Intent(Settings.ACTION_SOUND_SETTINGS), "Sound Settings")

            target.contains("volume") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                val res = launch(context, Intent(Settings.Panel.ACTION_VOLUME), "Volume Panel")
                if (res.succeeded) res else launch(context, Intent(Settings.ACTION_SOUND_SETTINGS), "Sound Settings")
            }

            else -> SystemControlManager.openSettingPage(context, rawSetting)
        }
    }

    fun toggleAutoRotate(context: Context, command: String): AppLauncher.LaunchResult {
        if (!Settings.System.canWrite(context)) {
            SystemControlManager.openWriteSettingsWithFallback(context)
            return AppLauncher.LaunchResult(
                false,
                SystemControlManager.WRITE_SETTINGS_TELUGU_GUIDE
            )
        }
        val norm = command.lowercase(Locale.ROOT)
        val current = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION)
        }.getOrDefault(0)
        val enable = when {
            norm.contains("off") || norm.contains("disable") || norm.contains("ఆఫ్") -> false
            norm.contains("on") || norm.contains("enable") || norm.contains("ఆన్") -> true
            else -> current == 0
        }
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                if (enable) 1 else 0
            )
            AppLauncher.LaunchResult(true, if (enable) "Auto-Rotate turned on" else "Auto-Rotate turned off")
        }.getOrElse {
            launch(context, Intent(Settings.ACTION_DISPLAY_SETTINGS), "Display Settings")
        }
    }

    fun handleDarkMode(context: Context, command: String): AppLauncher.LaunchResult {
        val norm = command.lowercase(Locale.ROOT)
        val uiMode = context.getSystemService(UiModeManager::class.java)
        if (uiMode != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val mode = when {
                norm.contains("off") || norm.contains("light") || norm.contains("ఆఫ్") ->
                    UiModeManager.MODE_NIGHT_NO
                else -> UiModeManager.MODE_NIGHT_YES
            }
            val applied = runCatching {
                uiMode.nightMode = mode
                true
            }.getOrDefault(false)
            if (applied) {
                return AppLauncher.LaunchResult(
                    true,
                    if (mode == UiModeManager.MODE_NIGHT_YES) "Dark Mode enabled" else "Light Mode enabled"
                )
            }
        }
        return launch(context, Intent(Settings.ACTION_DISPLAY_SETTINGS), "Display Settings (Dark Mode)")
    }

    /**
     * Adjusts a specific volume stream: "media", "ring", "alarm", or "notification".
     */
    fun adjustVolumeStream(context: Context, rawCommand: String?): AppLauncher.LaunchResult {
        val norm = rawCommand?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val (stream, label) = when {
            norm.contains("alarm") || norm.contains("అలారం") ->
                AudioManager.STREAM_ALARM to "Alarm"
            norm.contains("notif") || norm.contains("నోటిఫికేషన్") ->
                AudioManager.STREAM_NOTIFICATION to "Notification"
            norm.contains("ring") || norm.contains("రింగ్") ->
                AudioManager.STREAM_RING to "Ring"
            else -> AudioManager.STREAM_MUSIC to "Media"
        }

        if (stream == AudioManager.STREAM_MUSIC) {
            return SystemControlManager.adjustVolume(context, rawCommand)
        }
        if (stream == AudioManager.STREAM_RING) {
            return SystemControlManager.adjustRingVolume(context, rawCommand)
        }

        val audio = context.getSystemService(AudioManager::class.java)
            ?: return AppLauncher.LaunchResult(false, "Audio service unavailable.")
        val nm = context.getSystemService(NotificationManager::class.java)
        val maxVol = audio.getStreamMaxVolume(stream)
        val pct = Regex("(\\d{1,3})").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()

        return runCatching {
            val targetVol = when {
                norm.contains("mute") || norm.contains("silent") || norm.contains("మ్యూట్") || pct == 0 -> 0
                norm.contains("max") || norm.contains("full") || norm.contains("ఫుల్") -> maxVol
                pct != null && pct in 0..100 -> ((pct / 100f) * maxVol).toInt().coerceIn(0, maxVol)
                norm.contains("down") || norm.contains("low") || norm.contains("decrease") || norm.contains("తగ్గించు") ->
                    (audio.getStreamVolume(stream) - 2).coerceAtLeast(0)
                else -> (audio.getStreamVolume(stream) + 2).coerceAtMost(maxVol)
            }
            if (targetVol == 0 && stream == AudioManager.STREAM_NOTIFICATION && nm != null && !nm.isNotificationPolicyAccessGranted) {
                launch(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), "Do Not Disturb Access")
                return@runCatching AppLauncher.LaunchResult(false, "Allow Do Not Disturb access to mute notifications.")
            }
            audio.setStreamVolume(stream, targetVol, AudioManager.FLAG_SHOW_UI)
            val resultPct = if (maxVol > 0) (targetVol * 100) / maxVol else 0
            AppLauncher.LaunchResult(true, "$label volume set to $resultPct%")
        }.getOrElse { e ->
            Log.w(TAG, "Failed to adjust $label volume", e)
            AppLauncher.LaunchResult(false, "Could not adjust $label volume.")
        }
    }

    private fun launch(context: Context, intent: Intent, label: String): AppLauncher.LaunchResult {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            AppLauncher.LaunchResult(true, "Opened $label")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open $label", e)
            AppLauncher.LaunchResult(false, "Could not open $label on this device.")
        }
    }
}
