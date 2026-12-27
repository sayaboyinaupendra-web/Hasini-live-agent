package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.SpeechRecognitionMode
import com.example.model.VoiceLanguage
import com.example.service.LocalDevice
import com.example.service.LocalDeviceAction
import com.example.service.LocalDeviceController
import com.example.service.LocalDeviceType
import com.example.service.LocalHttpMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class BackupRestoreResult(
    val succeeded: Boolean,
    val message: String
)

/**
 * Local JSON Backup & Restore (schema v2, backward-compatible with v1) using Android SAF URIs.
 * Runs 100% off the main thread on [Dispatchers.IO] with zero broad storage permissions.
 *
 * Covers non-sensitive user configuration:
 * - Notes & Expenses
 * - Custom Voice Routines
 * - Quick Local Shortcuts
 * - Saved Smart TV / Wi-Fi devices (`LocalDeviceController`)
 * - Voice Alias shortcuts (`VoiceAliasStore`)
 * - Custom Offline Q&A facts (`OfflineAnswerCache`)
 * - UI & Mic preferences (`UserPreferencesRepository`)
 *
 * **Strictly EXCLUDES all API keys and secrets.**
 */
object BackupRestoreManager {
    private const val SCHEMA_VERSION = 2

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        shortcutsStore: QuickShortcutsStore
    ): BackupRestoreResult = withContext(Dispatchers.IO) {
        try {
            val notesStore = SmartNotesExpensesStore.getInstance(context)
            val routinesStore = RoutinesStore.getInstance(context)
            val devicesController = LocalDeviceController.getInstance(context)
            val offlineCache = OfflineAnswerCache.getInstance(context)
            val prefsRepo = UserPreferencesRepository(context)

            val notesArr = JSONArray()
            val notesList = notesStore.getAll()
            for (item in notesList) {
                notesArr.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("type", item.type.code)
                        .put("amount", item.amount)
                        .put("category", item.category)
                        .put("description", item.description)
                        .put("timestampMs", item.timestampMs)
                )
            }

            val routinesArr = JSONArray()
            val customRoutines = routinesStore.getCustomRoutines()
            for (routine in customRoutines) {
                val stepsArr = JSONArray()
                for (step in routine.steps) {
                    stepsArr.put(
                        JSONObject()
                            .put("kind", step.kind.code)
                            .put("target", step.target)
                    )
                }
                routinesArr.put(
                    JSONObject()
                        .put("id", routine.id)
                        .put("name", routine.name)
                        .put("steps", stepsArr)
                )
            }

            val shortcutsArr = JSONArray()
            val shortcutsList = shortcutsStore.getAll()
            for (sc in shortcutsList) {
                shortcutsArr.put(
                    JSONObject()
                        .put("id", sc.id)
                        .put("trigger", sc.triggerPhrase)
                        .put("kind", sc.actionKind.code)
                        .put("target", sc.targetValue)
                )
            }

            val devicesArr = JSONArray()
            val savedDevices = devicesController.getSavedDevices()
            for (d in savedDevices) {
                val actionsArr = JSONArray()
                for (a in d.customActions) {
                    actionsArr.put(
                        JSONObject()
                            .put("id", a.id)
                            .put("label", a.label)
                            .put("url", a.url)
                            .put("method", a.method.name)
                            .put("body", a.body)
                    )
                }
                devicesArr.put(
                    JSONObject()
                        .put("id", d.id)
                        .put("name", d.name)
                        .put("host", d.host)
                        .put("port", d.port)
                        .put("type", d.type.name)
                        .put("httpMethod", d.httpMethod.name)
                        .put("onUrl", d.onUrl)
                        .put("offUrl", d.offUrl)
                        .put("discoveredVia", d.discoveredVia)
                        .put("serviceType", d.serviceType)
                        .put("avTransportUrl", d.avTransportUrl)
                        .put("renderingControlUrl", d.renderingControlUrl)
                        .put("castPort", d.castPort)
                        .put("remotePort", d.remotePort)
                        .put("pairingPort", d.pairingPort)
                        .put("dialPort", d.dialPort)
                        .put("aliases", JSONArray(d.aliases))
                        .put("customActions", actionsArr)
                )
            }

            val aliasesArr = JSONArray()
            val aliasesList = VoiceAliasStore.getAll(context)
            for (alias in aliasesList) {
                aliasesArr.put(
                    JSONObject()
                        .put("id", alias.id)
                        .put("heardPhrase", alias.heardPhrase)
                        .put("targetCommand", alias.targetCommand)
                        .put("targetLabel", alias.targetLabel)
                        .put("createdAtMs", alias.createdAtMs)
                )
            }

            val offlineQaArr = JSONArray()
            val customFacts = offlineCache.getCustomFacts()
            for (fact in customFacts) {
                offlineQaArr.put(
                    JSONObject()
                        .put("id", fact.id)
                        .put("question", fact.question)
                        .put("answer", fact.answer)
                        .put("category", fact.category)
                        .put("updatedAtMillis", fact.updatedAtMillis)
                )
            }

            // Explicitly non-sensitive UI & Mic preferences ONLY (zero API keys)
            val currentPrefs = prefsRepo.preferences.first()
            val prefsObj = JSONObject()
                .put("language", currentPrefs.language.code)
                .put("speechMode", currentPrefs.speechRecognitionMode.code)
                .put("speechRate", currentPrefs.speechRate.toDouble())
                .put("autoSpeak", currentPrefs.autoSpeak)
                .put("keepScreenOnWhileWorking", currentPrefs.keepScreenOnWhileWorking)
                .put("keepScreenOnWhileMicActive", currentPrefs.keepScreenOnWhileMicActive)

            val root = JSONObject()
                .put("version", SCHEMA_VERSION)
                .put("exportedAtMs", System.currentTimeMillis())
                .put("notesExpenses", notesArr)
                .put("customRoutines", routinesArr)
                .put("quickShortcuts", shortcutsArr)
                .put("wifiDevices", devicesArr)
                .put("voiceAliases", aliasesArr)
                .put("offlineQa", offlineQaArr)
                .put("preferences", prefsObj)

            val outStream = context.contentResolver.openOutputStream(uri)
                ?: return@withContext BackupRestoreResult(false, "Could not open destination file.")
            outStream.use { stream ->
                stream.write(root.toString(2).toByteArray(Charsets.UTF_8))
                stream.flush()
            }

            BackupRestoreResult(
                true,
                "Backup saved: ${notesList.size} notes, ${customRoutines.size} routines, ${shortcutsList.size} shortcuts, ${savedDevices.size} devices, ${aliasesList.size} aliases, ${customFacts.size} Q&A (no API keys)."
            )
        } catch (e: Exception) {
            AppDiagnosticsStore.recordEvent(context, "BackupExport", "Export failed", e)
            BackupRestoreResult(false, "Could not export backup file. Please choose another location.")
        }
    }

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        shortcutsStore: QuickShortcutsStore
    ): BackupRestoreResult = withContext(Dispatchers.IO) {
        try {
            val inStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext BackupRestoreResult(false, "Could not open selected backup file.")
            val raw = inStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (raw.isBlank()) {
                return@withContext BackupRestoreResult(false, "Selected backup file is empty.")
            }

            val root = JSONObject(raw)
            val notesStore = SmartNotesExpensesStore.getInstance(context)
            val routinesStore = RoutinesStore.getInstance(context)
            val devicesController = LocalDeviceController.getInstance(context)
            val offlineCache = OfflineAnswerCache.getInstance(context)
            val prefsRepo = UserPreferencesRepository(context)

            val importedNotes = mutableListOf<NoteExpenseItem>()
            root.optJSONArray("notesExpenses")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val desc = obj.optString("description", "").trim()
                    if (desc.isBlank()) continue
                    importedNotes.add(
                        NoteExpenseItem(
                            id = obj.optString("id", UUID.randomUUID().toString()).ifBlank { UUID.randomUUID().toString() },
                            type = NoteExpenseType.fromCode(obj.optString("type")),
                            amount = obj.optDouble("amount", 0.0),
                            category = obj.optString("category", "General"),
                            description = desc,
                            timestampMs = obj.optLong("timestampMs", System.currentTimeMillis())
                        )
                    )
                }
            }

            val importedRoutines = mutableListOf<VoiceRoutine>()
            root.optJSONArray("customRoutines")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    val stepsArr = obj.optJSONArray("steps") ?: continue
                    val steps = buildList {
                        for (j in 0 until stepsArr.length()) {
                            val sObj = stepsArr.optJSONObject(j) ?: continue
                            add(
                                RoutineStep(
                                    kind = RoutineStepKind.fromCode(sObj.optString("kind")),
                                    target = sObj.optString("target", "")
                                )
                            )
                        }
                    }
                    if (name.isNotBlank() && steps.isNotEmpty()) {
                        importedRoutines.add(
                            VoiceRoutine(
                                id = obj.optString("id", UUID.randomUUID().toString()).ifBlank { UUID.randomUUID().toString() },
                                name = name,
                                steps = steps,
                                isBuiltIn = false
                            )
                        )
                    }
                }
            }

            val importedShortcuts = mutableListOf<QuickShortcut>()
            root.optJSONArray("quickShortcuts")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val trigger = obj.optString("trigger", "").trim()
                    val target = obj.optString("target", "").trim()
                    if (trigger.isBlank() || target.isBlank()) continue
                    importedShortcuts.add(
                        QuickShortcut(
                            id = obj.optString("id", UUID.randomUUID().toString()).ifBlank { UUID.randomUUID().toString() },
                            triggerPhrase = trigger,
                            actionKind = ShortcutActionKind.fromCode(obj.optString("kind")),
                            targetValue = target
                        )
                    )
                }
            }

            val importedDevices = mutableListOf<LocalDevice>()
            root.optJSONArray("wifiDevices")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    val host = obj.optString("host", "").trim()
                    if (name.isBlank() || host.isBlank()) continue
                    val actions = mutableListOf<LocalDeviceAction>()
                    obj.optJSONArray("customActions")?.let { aArr ->
                        for (j in 0 until aArr.length()) {
                            val aObj = aArr.optJSONObject(j) ?: continue
                            val aLabel = aObj.optString("label").trim()
                            val aUrl = aObj.optString("url").trim()
                            if (aLabel.isNotBlank() && aUrl.isNotBlank()) {
                                actions.add(
                                    LocalDeviceAction(
                                        id = aObj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                        label = aLabel,
                                        url = aUrl,
                                        method = runCatching {
                                            LocalHttpMethod.valueOf(aObj.optString("method", "GET"))
                                        }.getOrDefault(LocalHttpMethod.GET),
                                        body = aObj.optString("body")
                                    )
                                )
                            }
                        }
                    }
                    val aliases = buildList {
                        obj.optJSONArray("aliases")?.let { alArr ->
                            for (j in 0 until alArr.length()) {
                                val a = alArr.optString(j).trim()
                                if (a.isNotBlank()) add(a)
                            }
                        }
                    }
                    importedDevices.add(
                        LocalDevice(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = name,
                            host = host,
                            port = obj.optInt("port", 80).coerceIn(1, 65535),
                            type = runCatching {
                                LocalDeviceType.valueOf(obj.optString("type", "CUSTOM"))
                            }.getOrDefault(LocalDeviceType.CUSTOM),
                            httpMethod = runCatching {
                                LocalHttpMethod.valueOf(obj.optString("httpMethod", "GET"))
                            }.getOrDefault(LocalHttpMethod.GET),
                            onUrl = obj.optString("onUrl"),
                            offUrl = obj.optString("offUrl"),
                            customActions = actions,
                            discoveredVia = obj.optString("discoveredVia", "Backup"),
                            serviceType = obj.optString("serviceType"),
                            avTransportUrl = obj.optString("avTransportUrl"),
                            renderingControlUrl = obj.optString("renderingControlUrl"),
                            castPort = obj.optInt("castPort", 8009),
                            remotePort = obj.optInt("remotePort", 6466),
                            pairingPort = obj.optInt("pairingPort", 6467),
                            dialPort = obj.optInt("dialPort", 8008),
                            aliases = aliases
                        )
                    )
                }
            }

            val importedAliases = mutableListOf<VoiceAlias>()
            root.optJSONArray("voiceAliases")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val heard = obj.optString("heardPhrase").trim()
                    val target = obj.optString("targetCommand").trim()
                    if (heard.isBlank() || target.isBlank()) continue
                    importedAliases.add(
                        VoiceAlias(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            heardPhrase = heard,
                            targetCommand = target,
                            targetLabel = obj.optString("targetLabel").ifBlank { target },
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
                        )
                    )
                }
            }

            val importedFacts = mutableListOf<CustomOfflineFact>()
            root.optJSONArray("offlineQa")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val q = obj.optString("question").trim()
                    val a = obj.optString("answer").trim()
                    if (q.isBlank() || a.isBlank()) continue
                    importedFacts.add(
                        CustomOfflineFact(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            question = q,
                            answer = a,
                            category = obj.optString("category", "Personal").ifBlank { "Personal" },
                            updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }

            val prefsObj = root.optJSONObject("preferences")
            val hasAnyRecognizedSection =
                root.has("notesExpenses") ||
                    root.has("customRoutines") ||
                    root.has("quickShortcuts") ||
                    root.has("wifiDevices") ||
                    root.has("voiceAliases") ||
                    root.has("offlineQa") ||
                    prefsObj != null

            if (!hasAnyRecognizedSection) {
                return@withContext BackupRestoreResult(
                    false,
                    "No valid Hasini backup data found in that JSON file."
                )
            }

            if (root.has("notesExpenses")) notesStore.replaceAll(importedNotes)
            if (root.has("customRoutines")) routinesStore.replaceCustomRoutines(importedRoutines)
            if (root.has("quickShortcuts")) shortcutsStore.replaceAll(importedShortcuts)
            if (root.has("wifiDevices")) devicesController.replaceSavedDevices(importedDevices)
            if (root.has("voiceAliases")) VoiceAliasStore.replaceAll(context, importedAliases)
            if (root.has("offlineQa")) offlineCache.replaceCustomFacts(importedFacts)

            if (prefsObj != null) {
                if (prefsObj.has("language")) {
                    prefsRepo.setLanguage(VoiceLanguage.fromCode(prefsObj.optString("language")))
                }
                if (prefsObj.has("speechMode")) {
                    prefsRepo.setSpeechRecognitionMode(SpeechRecognitionMode.fromCode(prefsObj.optString("speechMode")))
                }
                if (prefsObj.has("speechRate")) {
                    prefsRepo.setSpeechRate(prefsObj.optDouble("speechRate", 1.1).toFloat())
                }
                if (prefsObj.has("autoSpeak")) {
                    prefsRepo.setAutoSpeak(prefsObj.optBoolean("autoSpeak", true))
                }
                if (prefsObj.has("keepScreenOnWhileWorking")) {
                    prefsRepo.setKeepScreenOnWhileWorking(prefsObj.optBoolean("keepScreenOnWhileWorking", true))
                }
                if (prefsObj.has("keepScreenOnWhileMicActive")) {
                    prefsRepo.setKeepScreenOnWhileMicActive(prefsObj.optBoolean("keepScreenOnWhileMicActive", true))
                }
            }

            BackupRestoreResult(
                true,
                "Restored ${importedNotes.size} notes, ${importedRoutines.size} routines, ${importedShortcuts.size} shortcuts, ${importedDevices.size} devices, ${importedAliases.size} aliases, ${importedFacts.size} Q&A."
            )
        } catch (e: Exception) {
            AppDiagnosticsStore.recordEvent(context, "BackupImport", "Import failed", e)
            BackupRestoreResult(false, "Invalid backup JSON file. Please pick a Hasini export.")
        }
    }
}
