package com.example.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.model.VoiceLanguage

data class PermissionStatusSnapshot(
    val accessibilityEnabled: Boolean = false,
    val notificationAccessEnabled: Boolean = false,
    val overlayEnabled: Boolean = false,
    val modifySettingsEnabled: Boolean = false,
    val locationEnabled: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val offlineVoiceReady: Boolean = false
) {
    val enabledCount: Int
        get() = listOf(
            accessibilityEnabled,
            notificationAccessEnabled,
            overlayEnabled,
            modifySettingsEnabled,
            locationEnabled,
            batteryUnrestricted,
            offlineVoiceReady
        ).count { it }

    val totalCount: Int = 7
}

/**
 * Central read-only status checker and safe Android Settings intent launcher for
 * all app-control permissions required by VoiceAgent.
 *
 * Intentionally avoids adding restricted manifest permissions such as SYSTEM_ALERT_WINDOW,
 * WRITE_SETTINGS, or REQUEST_IGNORE_BATTERY_OPTIMIZATIONS — it only queries standard
 * OS status APIs and launches the corresponding system Settings screens directly.
 */
object AppPermissionsHelper {
    private const val TAG = "AppPermissionsHelper"

    fun snapshot(context: Context): PermissionStatusSnapshot {
        val accessibilityOk = AccessibilityBridge.isConnected.value ||
            AccessibilityBridge.isServiceEnabledInSettings(context)
        val notificationOk = MessageInboxStore.isAccessEnabled(context)
        val overlayOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        } else {
            true
        }
        val modifySettingsOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
        } else {
            true
        }
        val locationOk = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        val batteryOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = context.getSystemService(PowerManager::class.java)
            runCatching { pm?.isIgnoringBatteryOptimizations(context.packageName) == true }
                .getOrDefault(false)
        } else {
            true
        }
        val offlineVoiceOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }
                .getOrDefault(false)
        } else {
            runCatching { SpeechRecognizer.isRecognitionAvailable(context) }
                .getOrDefault(false)
        }
        return PermissionStatusSnapshot(
            accessibilityEnabled = accessibilityOk,
            notificationAccessEnabled = notificationOk,
            overlayEnabled = overlayOk,
            modifySettingsEnabled = modifySettingsOk,
            locationEnabled = locationOk,
            batteryUnrestricted = batteryOk,
            offlineVoiceReady = offlineVoiceOk
        )
    }

    fun accessibilityMissingSpeech(language: VoiceLanguage): String = when (language) {
        VoiceLanguage.TELUGU ->
            "యాప్‌లను కంట్రోల్ చేయడానికి సెట్టింగ్స్‌లో VoiceAgent Control Service యాక్సెసిబిలిటీని ఆన్ చేయండి. ఇప్పుడే సెట్టింగ్స్ ఓపెన్ చేస్తున్నాను."
        VoiceLanguage.ENGLISH ->
            "Please turn on VoiceAgent Control Service in Accessibility Settings to control apps. Opening Settings now."
    }

    fun openAccessibilitySettings(context: Context): Boolean = launch(
        context,
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    )

    fun openNotificationAccessSettings(context: Context): Boolean = launch(
        context,
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    )

    fun openOverlaySettings(context: Context): Boolean {
        val pkgIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        }
        return launch(context, pkgIntent) || openAppDetailsSettings(context)
    }

    fun openModifySystemSettings(context: Context): Boolean {
        val pkgIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        }
        return launch(context, pkgIntent) || openAppDetailsSettings(context)
    }

    fun openBatteryOptimizationSettings(context: Context): Boolean {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        }
        return launch(context, intent) || openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context): Boolean = launch(
        context,
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
    )

    /**
     * Opens Android Voice Input / Offline Speech Recognition language pack settings
     * with safe fallback intents for ColorOS / OPPO (Android 15+) and stock Android.
     */
    fun openOfflineSpeechSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent("com.android.settings.TTS_SETTINGS"),
            Intent("android.settings.VOICE_INPUT_SETTINGS"),
            Intent("com.google.android.tts.action.VOICE_DOWNLOAD"),
            Intent(Settings.ACTION_INPUT_METHOD_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        return candidates.any { launch(context, it) }
    }

    private fun launch(context: Context, intent: Intent): Boolean = runCatching {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.onFailure { e ->
        Log.w(TAG, "Unable to open settings screen for ${intent.action}", e)
    }.getOrDefault(false)
}
