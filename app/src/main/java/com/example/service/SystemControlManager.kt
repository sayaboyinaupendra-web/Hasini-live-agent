package com.example.service

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import com.example.model.VoiceLanguage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Handles system settings navigation, flashlight torch control, volume, brightness,
 * alarms, and timers with graceful fallbacks and permission checks.
 */
object SystemControlManager {
    private const val TAG = "SystemControlManager"

    const val WRITE_SETTINGS_TELUGU_GUIDE =
        "Settings lo Three Dots nokki Allow Restricted Settings on chesi, Modify System Settings allow cheyandi"

    @Volatile
    private var lastTorchOn: Boolean = false

    fun openWriteSettingsWithFallback(context: Context): AppLauncher.LaunchResult {
        val writeIntent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val direct = launch(context, writeIntent, "Modify System Settings")
        if (direct.succeeded) return direct
        val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launch(context, detailsIntent, "App Details Settings")
    }

    fun openSettingPage(context: Context, rawSetting: String): AppLauncher.LaunchResult {
        val target = rawSetting.trim().lowercase(Locale.ROOT)
        return when {
            target.contains("wi-fi") || target.contains("wifi") || target.contains("wi fi") || target.contains("వైఫై") || target.contains("వై-ఫై") || target.contains("वाईफाई") ->
                launch(context, Intent(Settings.ACTION_WIFI_SETTINGS), "Wi-Fi Settings")

            target.contains("bluetooth") || target.contains("బ్లూటూత్") || target.contains("ब्लूटूथ") ->
                launch(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth Settings")

            target.contains("hotspot") || target.contains("tether") || target.contains("హాట్‌స్పాట్") || target.contains("హాట్ స్పాట్") || target.contains("हॉटस्पॉट") -> {
                val tetherIntent = Intent().setComponent(
                    ComponentName("com.android.settings", "com.android.settings.TetherSettings")
                )
                val res = launch(context, tetherIntent, "Hotspot Settings")
                if (res.succeeded) res else launch(context, Intent(Settings.ACTION_WIRELESS_SETTINGS), "Wireless & Hotspot Settings")
            }

            target.contains("airplane") || target.contains("aeroplane") || target.contains("flight") || target.contains("ఫ్లైట్ మోడ్") || target.contains("ఎయిర్‌ప్లేన్") ->
                launch(context, Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), "Airplane Mode Settings")

            target.contains("display") || target.contains("brightness") || target.contains("డిస్‌ప్లే") || target.contains("డిస్ప్లే") || target.contains("डिस्प्ले") ->
                launch(context, Intent(Settings.ACTION_DISPLAY_SETTINGS), "Display Settings")

            target.contains("sound") || target.contains("audio") || target.contains("volume") || target.contains("vibration") || target.contains("సౌండ్") || target.contains("साउंड") || target.contains("ध्वनि") ->
                launch(context, Intent(Settings.ACTION_SOUND_SETTINGS), "Sound Settings")

            target.contains("battery saver") || target.contains("power saver") || target.contains("power saving") || target.contains("బ్యాటరీ సేవర్") -> {
                val saverRes = launch(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), "Battery Saver Settings")
                if (saverRes.succeeded) saverRes else launch(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY), "Battery Settings")
            }

            target.contains("battery") || target.contains("power") || target.contains("బ్యాటరీ") || target.contains("बैटरी") -> {
                val powerRes = launch(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY), "Battery Settings")
                if (powerRes.succeeded) powerRes else launch(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), "Battery Saver Settings")
            }

            target.contains("storage") || target.contains("memory") || target.contains("స్టోరేజ్") || target.contains("మెమరీ") -> {
                val res = launch(context, Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), "Storage Settings")
                if (res.succeeded) res else launch(context, Intent(Settings.ACTION_MEMORY_CARD_SETTINGS), "Memory Settings")
            }

            target.contains("accessibility") || target.contains("యాక్సెసిబిలిటీ") ->
                launch(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), "Accessibility Settings")

            target.contains("privacy") || target.contains("ప్రైవసీ") -> {
                val res = launch(context, Intent(Settings.ACTION_PRIVACY_SETTINGS), "Privacy Settings")
                if (res.succeeded) res else launch(context, Intent(Settings.ACTION_SECURITY_SETTINGS), "Security Settings")
            }

            target.contains("security") || target.contains("lock") || target.contains("password") || target.contains("fingerprint") || target.contains("సెక్యూరిటీ") -> {
                val res = launch(context, Intent(Settings.ACTION_SECURITY_SETTINGS), "Security Settings")
                if (res.succeeded) res else launch(context, Intent(Settings.ACTION_PRIVACY_SETTINGS), "Privacy Settings")
            }

            target.contains("location") || target.contains("gps") || target.contains("లొకేషన్") || target.contains("लोकेशन") ->
                launch(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS), "Location Settings")

            target.contains("keyboard") || target.contains("input method") || target.contains("కీబోర్డ్") -> {
                val res = launch(context, Intent(Settings.ACTION_INPUT_METHOD_SETTINGS), "Keyboard Settings")
                if (res.succeeded) res else launch(context, Intent(Settings.ACTION_LOCALE_SETTINGS), "Language Settings")
            }

            target.contains("language") || target.contains("locale") || target.contains("భాష") -> {
                val res = launch(context, Intent(Settings.ACTION_LOCALE_SETTINGS), "Language Settings")
                if (res.succeeded) res else launch(context, Intent(Settings.ACTION_INPUT_METHOD_SETTINGS), "Keyboard Settings")
            }

            target.contains("date") || target.contains("time") || target.contains("తేదీ") ->
                launch(context, Intent(Settings.ACTION_DATE_SETTINGS), "Date & Time Settings")

            target.contains("developer") || target.contains("డెవలపర్") ->
                launch(context, Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), "Developer Options")

            target.contains("cast") || target.contains("mirror") || target.contains("wireless display") || target.contains("మిర్రరింగ్") -> {
                val castRes = launch(context, Intent(Settings.ACTION_CAST_SETTINGS), "Cast Settings")
                if (castRes.succeeded) {
                    castRes
                } else {
                    val wfdRes = launch(context, Intent("android.settings.WIFI_DISPLAY_SETTINGS"), "Screen Mirroring")
                    if (wfdRes.succeeded) wfdRes else launch(context, Intent(Settings.ACTION_WIFI_SETTINGS), "Wi-Fi Settings")
                }
            }

            target.contains("app") || target.contains("యాప్") || target.contains("ऐप") -> {
                val res = launch(context, Intent(Settings.ACTION_APPLICATION_SETTINGS), "Apps Settings")
                if (res.succeeded) res else launch(context, Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS), "App Management")
            }

            target.contains("mobile data") || target.contains("sim") || target.contains("5g") || target.contains("4g") ||
                target.contains("network") || target.contains("data") || target.contains("cellular") ||
                target.contains("మొబైల్ డేటా") || target.contains("సిమ్") || target.contains("నెట్‌వర్క్") || target.contains("డేటా") -> {
                val opRes = launch(context, Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS), "Mobile Network Settings")
                if (opRes.succeeded) return opRes
                val wirelessRes = launch(context, Intent(Settings.ACTION_WIRELESS_SETTINGS), "Wireless & Network Settings")
                if (wirelessRes.succeeded) return wirelessRes
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    launch(context, Intent(Settings.ACTION_DATA_USAGE_SETTINGS), "Mobile Data Settings")
                } else {
                    launch(context, Intent(Settings.ACTION_DATA_ROAMING_SETTINGS), "Mobile Data Settings")
                }
            }

            target.contains("dnd") || target.contains("do not disturb") || target.contains("disturb") || target.contains("అంతరాయం") || target.contains("डिस्टर्ब") -> {
                val res = launch(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), "Do Not Disturb Access")
                if (res.succeeded) res else launch(context, Intent(Settings.ACTION_SOUND_SETTINGS), "Sound & DND Settings")
            }

            target.contains("notification listener") || target.contains("notification access") || target.contains("నోటిఫికేషన్ యాక్సెస్") ->
                launch(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Notification Access Settings")

            else -> launch(context, Intent(Settings.ACTION_SETTINGS), "Settings")
        }
    }

    fun controlFlashlight(context: Context, mode: String?): AppLauncher.LaunchResult {
        val manager = context.getSystemService(CameraManager::class.java)
            ?: return AppLauncher.LaunchResult(false, "Camera flashlight service unavailable.")

        val cameraId = try {
            manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error inspecting cameras", e)
            null
        } ?: return AppLauncher.LaunchResult(false, "No flashlight found on this device.")

        val norm = mode?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val desiredOn = when {
            norm in listOf("on", "enable", "start", "ఆన్", "चालू", "true") -> true
            norm in listOf("off", "disable", "stop", "ఆఫ్", "बंद", "false") -> false
            else -> !lastTorchOn
        }

        return try {
            manager.setTorchMode(cameraId, desiredOn)
            lastTorchOn = desiredOn
            AppLauncher.LaunchResult(true, if (desiredOn) "Flashlight turned on" else "Flashlight turned off")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to toggle torch", e)
            AppLauncher.LaunchResult(false, "Could not toggle flashlight: ${e.localizedMessage ?: "busy"}")
        }
    }

    fun adjustVolume(context: Context, command: String?): AppLauncher.LaunchResult {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return AppLauncher.LaunchResult(false, "Audio service unavailable.")

        val stream = AudioManager.STREAM_MUSIC
        val maxVol = audio.getStreamMaxVolume(stream)
        val norm = command?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val pct = Regex("(\\d{1,3})").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()

        return try {
            when {
                norm.contains("mute") || norm.contains("silent") || norm.contains("మ్యూట్") || norm.contains("म्यूट") -> {
                    audio.setStreamVolume(stream, 0, AudioManager.FLAG_SHOW_UI)
                    AppLauncher.LaunchResult(true, "Volume muted")
                }
                norm.contains("max") || norm.contains("full") || norm.contains("ఫుల్") || norm.contains("फुल") -> {
                    audio.setStreamVolume(stream, maxVol, AudioManager.FLAG_SHOW_UI)
                    AppLauncher.LaunchResult(true, "Volume set to maximum")
                }
                pct != null && pct in 0..100 -> {
                    val target = ((pct / 100f) * maxVol).toInt().coerceIn(0, maxVol)
                    audio.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
                    AppLauncher.LaunchResult(true, "Volume set to $pct%")
                }
                norm.contains("down") || norm.contains("low") || norm.contains("decrease") ||
                    norm.contains("తగ్గించు") || norm.contains("తక్కువ") || norm.contains("कम") -> {
                    audio.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    audio.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, 0)
                    AppLauncher.LaunchResult(true, "Volume decreased")
                }
                else -> {
                    audio.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    audio.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, 0)
                    AppLauncher.LaunchResult(true, "Volume increased")
                }
            }
        } catch (e: Exception) {
            AppLauncher.LaunchResult(false, "Could not adjust volume: ${e.localizedMessage ?: "error"}")
        }
    }

    fun adjustRingVolume(context: Context, command: String?): AppLauncher.LaunchResult {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return AppLauncher.LaunchResult(false, "Audio service unavailable.")
        val nm = context.getSystemService(NotificationManager::class.java)
        val stream = AudioManager.STREAM_RING
        val maxVol = audio.getStreamMaxVolume(stream)
        val norm = command?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val pct = Regex("(\\d{1,3})").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()

        return try {
            val targetVol = when {
                norm.contains("mute") || norm.contains("silent") || pct == 0 -> 0
                norm.contains("max") || norm.contains("full") -> maxVol
                pct != null && pct in 0..100 -> ((pct / 100f) * maxVol).toInt().coerceIn(0, maxVol)
                norm.contains("down") || norm.contains("low") || norm.contains("decrease") ->
                    (audio.getStreamVolume(stream) - 2).coerceAtLeast(0)
                else -> (audio.getStreamVolume(stream) + 2).coerceAtMost(maxVol)
            }
            if (targetVol == 0 && nm != null && !nm.isNotificationPolicyAccessGranted) {
                return setRingerMode(context, "silent")
            }
            audio.setStreamVolume(stream, targetVol, AudioManager.FLAG_SHOW_UI)
            val resultPct = if (maxVol > 0) (targetVol * 100) / maxVol else 0
            AppLauncher.LaunchResult(true, "Ring volume set to $resultPct%")
        } catch (e: SecurityException) {
            openSettingPage(context, "dnd")
            AppLauncher.LaunchResult(false, "Allow Do Not Disturb access to silence the ringer.")
        } catch (e: Exception) {
            AppLauncher.LaunchResult(false, "Could not adjust ring volume.")
        }
    }

    fun setRingerMode(context: Context, mode: String?): AppLauncher.LaunchResult {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return AppLauncher.LaunchResult(false, "Audio service unavailable.")
        val nm = context.getSystemService(NotificationManager::class.java)
        val norm = mode?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val desired = when {
            norm.contains("vibrate") || norm.contains("వైబ్రేట్") || norm.contains("वाइब्रेट") ->
                AudioManager.RINGER_MODE_VIBRATE
            norm.contains("silent") || norm.contains("mute") || norm.contains("సైలెంట్") || norm.contains("साइलेंट") ->
                AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        val label = when (desired) {
            AudioManager.RINGER_MODE_SILENT -> "Silent mode"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate mode"
            else -> "Normal mode"
        }

        if (desired == AudioManager.RINGER_MODE_SILENT && nm != null && !nm.isNotificationPolicyAccessGranted) {
            launch(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), "Do Not Disturb Access")
            return AppLauncher.LaunchResult(
                false,
                "Allow Do Not Disturb access to turn on Silent mode."
            )
        }

        return try {
            audio.ringerMode = desired
            AppLauncher.LaunchResult(true, "$label enabled")
        } catch (_: SecurityException) {
            launch(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), "Do Not Disturb Access")
            AppLauncher.LaunchResult(false, "Allow Do Not Disturb access to change ringer mode.")
        } catch (_: Exception) {
            AppLauncher.LaunchResult(false, "Could not switch to $label.")
        }
    }

    fun toggleDnd(context: Context, mode: String?): AppLauncher.LaunchResult {
        val nm = context.getSystemService(NotificationManager::class.java)
            ?: return AppLauncher.LaunchResult(false, "Notification service unavailable.")

        if (!nm.isNotificationPolicyAccessGranted) {
            val res = launch(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), "Do Not Disturb Access")
            if (!res.succeeded) {
                launch(context, Intent(Settings.ACTION_SOUND_SETTINGS), "Sound Settings")
            }
            return AppLauncher.LaunchResult(
                false,
                "Allow Do Not Disturb access for VoiceAgent to toggle DND."
            )
        }

        val norm = mode?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val enable = when {
            norm in listOf("off", "disable", "stop", "false", "ఆఫ్", "बंद") -> false
            norm in listOf("on", "enable", "start", "true", "ఆన్", "चालू") -> true
            else -> nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL
        }

        return try {
            nm.setInterruptionFilter(
                if (enable) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else NotificationManager.INTERRUPTION_FILTER_ALL
            )
            AppLauncher.LaunchResult(true, if (enable) "Do Not Disturb turned on" else "Do Not Disturb turned off")
        } catch (_: SecurityException) {
            launch(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), "Do Not Disturb Access")
            AppLauncher.LaunchResult(false, "Allow Do Not Disturb access to toggle DND.")
        } catch (_: Exception) {
            AppLauncher.LaunchResult(false, "Could not change Do Not Disturb mode.")
        }
    }

    fun adjustBrightness(context: Context, command: String?): AppLauncher.LaunchResult {
        if (!Settings.System.canWrite(context)) {
            openWriteSettingsWithFallback(context)
            return AppLauncher.LaunchResult(
                false,
                WRITE_SETTINGS_TELUGU_GUIDE
            )
        }

        val current = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128)

        val norm = command?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val pct = Regex("(\\d{1,3})").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val next = when {
            pct != null && pct in 0..100 -> ((pct / 100f) * 255f).toInt().coerceIn(5, 255)
            norm.contains("max") || norm.contains("full") -> 255
            norm.contains("min") || norm.contains("dim") -> 20
            norm.contains("down") || norm.contains("low") || norm.contains("decrease") ||
                norm.contains("తగ్గించు") || norm.contains("कम") -> (current - 55).coerceAtLeast(10)
            else -> (current + 55).coerceAtMost(255)
        }

        return try {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, next)
            val percent = ((next / 255f) * 100f).toInt()
            AppLauncher.LaunchResult(true, "Brightness set to $percent%")
        } catch (e: Exception) {
            AppLauncher.LaunchResult(false, "Could not change brightness: ${e.localizedMessage ?: "error"}")
        }
    }

    fun setAlarm(context: Context, spec: String?): AppLauncher.LaunchResult {
        val raw = spec?.trim().orEmpty()
        val timeMatch = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?", RegexOption.IGNORE_CASE).find(raw)
        var hour = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 7
        val minute = (timeMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0).coerceIn(0, 59)
        val meridiem = timeMatch?.groupValues?.getOrNull(3)?.lowercase(Locale.ROOT).orEmpty()

        if (meridiem.startsWith("p") && hour in 1..11) hour += 12
        if (meridiem.startsWith("a") && hour == 12) hour = 0
        hour = hour.coerceIn(0, 23)

        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, "VoiceAgent Alarm")
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        return launch(context, intent, String.format(Locale.US, "Alarm for %02d:%02d", hour, minute))
    }

    fun setTimer(context: Context, spec: String?): AppLauncher.LaunchResult {
        val raw = spec?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val number = Regex("(\\d+)").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 5
        val seconds = when {
            raw.contains("hour") || raw.contains("hr") || raw.contains("గంట") || raw.contains("घंट") -> number * 3600
            raw.contains("sec") || raw.contains("సెక") || raw.contains("सेक") -> number
            else -> number * 60
        }.coerceIn(1, 86_400)

        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, "VoiceAgent Timer")
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        val label = if (seconds >= 60) "${seconds / 60} min timer" else "$seconds sec timer"
        return launch(context, intent, label)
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

    fun getCurrentTimeReply(language: VoiceLanguage): String {
        val now = Date()
        val cal = Calendar.getInstance().apply { time = now }
        val time12 = SimpleDateFormat("h:mm a", Locale.US).format(now)
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val timeShort = SimpleDateFormat("h:mm", Locale.US).format(now)
        return when (language) {
            VoiceLanguage.TELUGU -> {
                val period = when (hour24) {
                    in 4..11 -> "ఉదయం"
                    in 12..15 -> "మధ్యాహ్నం"
                    in 16..19 -> "సాయంత్రం"
                    else -> "రాత్రి"
                }
                "ఇప్పుడు సమయం $period $timeShort అయింది."
            }
            VoiceLanguage.ENGLISH -> "The time is $time12."
        }
    }

    fun getCurrentDateReply(language: VoiceLanguage): String {
        val now = Date()
        val cal = Calendar.getInstance().apply { time = now }
        val dayNum = cal.get(Calendar.DAY_OF_MONTH)
        val monthIdx = cal.get(Calendar.MONTH)
        val year = cal.get(Calendar.YEAR)
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        return when (language) {
            VoiceLanguage.TELUGU -> {
                val teMonth = teluguMonthName(monthIdx)
                val teDay = teluguDayName(dayOfWeek)
                "ఈరోజు తేదీ $dayNum $teMonth $year, $teDay."
            }
            VoiceLanguage.ENGLISH -> {
                val enDate = SimpleDateFormat("d MMMM yyyy", Locale.ENGLISH).format(now)
                val enDay = SimpleDateFormat("EEEE", Locale.ENGLISH).format(now)
                "Today is $enDay, $enDate."
            }
        }
    }

    fun getCurrentDayReply(language: VoiceLanguage): String {
        val now = Date()
        val dayOfWeek = Calendar.getInstance().apply { time = now }.get(Calendar.DAY_OF_WEEK)
        return when (language) {
            VoiceLanguage.TELUGU -> "ఈరోజు ${teluguDayName(dayOfWeek)}."
            VoiceLanguage.ENGLISH -> {
                val enDay = SimpleDateFormat("EEEE", Locale.ENGLISH).format(now)
                "Today is $enDay."
            }
        }
    }

    fun getBatteryReply(context: Context, language: VoiceLanguage): String {
        val bm = context.getSystemService(BatteryManager::class.java)
        val sticky = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val propCap = runCatching {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }.getOrNull()

        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pctFromIntent = if (level >= 0 && scale > 0) (level * 100) / scale else -1

        val percent = when {
            propCap != null && propCap in 0..100 -> propCap
            pctFromIntent in 0..100 -> pctFromIntent
            else -> -1
        }

        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            (bm?.isCharging == true)

        if (percent < 0) {
            return when (language) {
                VoiceLanguage.TELUGU -> "క్షమించండి, ఇప్పుడు బ్యాటరీ శాతం చదవలేకపోయాను."
                VoiceLanguage.ENGLISH -> "Sorry, I couldn't read the battery percentage right now."
            }
        }

        return when (language) {
            VoiceLanguage.TELUGU -> {
                val chargeSuffix = if (isCharging) ", ఫోన్ చార్జింగ్ అవుతోంది" else ""
                "మీ ఫోన్ బ్యాటరీ $percent శాతం ఉంది$chargeSuffix."
            }
            VoiceLanguage.ENGLISH -> {
                val chargeSuffix = if (isCharging) " and charging" else ""
                "Your battery is at $percent percent$chargeSuffix."
            }
        }
    }

    private fun teluguDayName(dayOfWeek: Int): String = when (dayOfWeek) {
        Calendar.SUNDAY -> "ఆదివారం"
        Calendar.MONDAY -> "సోమవారం"
        Calendar.TUESDAY -> "మంగళవారం"
        Calendar.WEDNESDAY -> "బుధవారం"
        Calendar.THURSDAY -> "గురువారం"
        Calendar.FRIDAY -> "శుక్రవారం"
        Calendar.SATURDAY -> "శనివారం"
        else -> ""
    }

    private fun teluguMonthName(monthIndex: Int): String = when (monthIndex) {
        Calendar.JANUARY -> "జనవరి"
        Calendar.FEBRUARY -> "ఫిబ్రవరి"
        Calendar.MARCH -> "మార్చి"
        Calendar.APRIL -> "ఏప్రిల్"
        Calendar.MAY -> "మే"
        Calendar.JUNE -> "జూన్"
        Calendar.JULY -> "జూలై"
        Calendar.AUGUST -> "ఆగస్టు"
        Calendar.SEPTEMBER -> "సెప్టెంబర్"
        Calendar.OCTOBER -> "అక్టోబర్"
        Calendar.NOVEMBER -> "నవంబర్"
        Calendar.DECEMBER -> "డిసెంబర్"
        else -> ""
    }
}
