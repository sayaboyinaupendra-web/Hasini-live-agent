package com.example.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

enum class RoutineStepKind(val code: String, val label: String) {
    BRIGHTNESS("brightness", "Brightness %"),
    MEDIA_VOLUME("media_volume", "Media Volume %"),
    RING_VOLUME("ring_volume", "Ring Volume %"),
    RINGER_MODE("ringer_mode", "Ringer Mode"),
    DND("dnd", "Do Not Disturb"),
    OPEN_APP("open_app", "Open App"),
    FLASHLIGHT("flashlight", "Flashlight"),
    OPEN_SETTING("open_setting", "Open Setting"),
    SPEAK("speak", "Speak Status"),
    SET_ALARM("set_alarm", "Morning Alarm");

    companion object {
        fun fromCode(raw: String?): RoutineStepKind =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: SPEAK
    }
}

data class RoutineStep(
    val kind: RoutineStepKind,
    val target: String = ""
) {
    fun shortLabel(): String = when (kind) {
        RoutineStepKind.BRIGHTNESS -> "Brightness ${target.ifBlank { "50" }}%"
        RoutineStepKind.MEDIA_VOLUME -> "Media ${target.ifBlank { "50" }}%"
        RoutineStepKind.RING_VOLUME -> "Ring ${target.ifBlank { "50" }}%"
        RoutineStepKind.RINGER_MODE -> "Ringer ${target.ifBlank { "normal" }}"
        RoutineStepKind.DND -> "DND ${target.ifBlank { "on" }}"
        RoutineStepKind.OPEN_APP -> "Open $target"
        RoutineStepKind.FLASHLIGHT -> "Torch ${target.ifBlank { "toggle" }}"
        RoutineStepKind.OPEN_SETTING -> "Settings: $target"
        RoutineStepKind.SPEAK -> "Speak: ${target.take(24)}"
        RoutineStepKind.SET_ALARM -> "Alarm ${target.ifBlank { "7:00 AM" }}"
    }
}

data class VoiceRoutine(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val steps: List<RoutineStep>,
    val isBuiltIn: Boolean = false
)

/**
 * Stores custom multi-step voice routines (macros) in private SharedPreferences
 * alongside built-in local routines: "Night mode" and "Driving mode".
 */
class RoutinesStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private val _routines = MutableStateFlow(loadCombined())
    val routines: StateFlow<List<VoiceRoutine>> = _routines.asStateFlow()

    fun getAll(): List<VoiceRoutine> = _routines.value

    fun getCustomRoutines(): List<VoiceRoutine> = _routines.value.filterNot { it.isBuiltIn }

    fun replaceCustomRoutines(custom: List<VoiceRoutine>) {
        persistCustom(custom.filterNot { it.isBuiltIn })
    }

    fun addOrUpdate(name: String, steps: List<RoutineStep>): Boolean {
        val cleanName = name.trim()
        if (cleanName.length < 2 || steps.isEmpty()) return false
        val custom = loadCustom().toMutableList()
        val idx = custom.indexOfFirst { normalize(it.name) == normalize(cleanName) }
        val entry = VoiceRoutine(
            id = if (idx >= 0) custom[idx].id else UUID.randomUUID().toString(),
            name = cleanName,
            steps = steps,
            isBuiltIn = false
        )
        if (idx >= 0) custom[idx] = entry else custom.add(0, entry)
        persistCustom(custom)
        return true
    }

    fun remove(id: String) {
        val custom = loadCustom().filterNot { it.id == id }
        persistCustom(custom)
    }

    fun matchRoutine(rawTranscript: String): VoiceRoutine? {
        val norm = normalize(rawTranscript)
        if (norm.length < 2) return null

        // Built-in aliases in English, Telugu, and Hindi
        if (containsAny(norm, "night mode", "sleep mode", "bedtime mode", "bed time mode", "నైట్ మోడ్", "నిద్ర మోడ్", "नाइट मोड")) {
            return builtInRoutines().firstOrNull { it.id == ID_NIGHT_MODE }
        }
        if (containsAny(norm, "driving mode", "drive mode", "car mode", "డ్రైవింగ్ మోడ్", "డ్రైవ్ మోడ్", "ड्राइविंग मोड")) {
            return builtInRoutines().firstOrNull { it.id == ID_DRIVING_MODE }
        }

        // Custom user routines (match exact or concise wrapped phrase like "run <name>" / "<name> start")
        return _routines.value
            .sortedByDescending { it.name.length }
            .firstOrNull { routine ->
                val target = normalize(routine.name)
                if (target.isBlank()) return@firstOrNull false
                if (norm == target) return@firstOrNull true
                val padded = " $norm "
                val words = norm.split(' ').size
                padded.contains(" $target ") && words <= 5
            }
    }

    private fun loadCombined(): List<VoiceRoutine> = builtInRoutines() + loadCustom()

    private fun loadCustom(): List<VoiceRoutine> {
        val raw = prefs.getString(KEY_ROUTINES_JSON, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    val stepsArr = obj.optJSONArray("steps") ?: continue
                    val steps = buildList {
                        for (j in 0 until stepsArr.length()) {
                            val stepObj = stepsArr.optJSONObject(j) ?: continue
                            add(
                                RoutineStep(
                                    kind = RoutineStepKind.fromCode(stepObj.optString("kind")),
                                    target = stepObj.optString("target", "")
                                )
                            )
                        }
                    }
                    if (name.isNotBlank() && steps.isNotEmpty()) {
                        add(
                            VoiceRoutine(
                                id = obj.optString("id", UUID.randomUUID().toString()),
                                name = name,
                                steps = steps,
                                isBuiltIn = false
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistCustom(custom: List<VoiceRoutine>) {
        val snapshot = custom.toList()
        _routines.value = builtInRoutines() + snapshot
        ioScope.launch {
            val arr = JSONArray()
            for (routine in snapshot) {
                val stepsArr = JSONArray()
                for (step in routine.steps) {
                    stepsArr.put(
                        JSONObject()
                            .put("kind", step.kind.code)
                            .put("target", step.target)
                    )
                }
                arr.put(
                    JSONObject()
                        .put("id", routine.id)
                        .put("name", routine.name)
                        .put("steps", stepsArr)
                )
            }
            prefs.edit().putString(KEY_ROUTINES_JSON, arr.toString()).commit()
        }
    }

    private fun builtInRoutines(): List<VoiceRoutine> = listOf(
        VoiceRoutine(
            id = ID_NIGHT_MODE,
            name = "Night mode",
            isBuiltIn = true,
            steps = listOf(
                RoutineStep(RoutineStepKind.BRIGHTNESS, "10"),
                RoutineStep(RoutineStepKind.MEDIA_VOLUME, "10"),
                RoutineStep(RoutineStepKind.RING_VOLUME, "0"),
                RoutineStep(RoutineStepKind.RINGER_MODE, "silent"),
                RoutineStep(RoutineStepKind.DND, "on")
            )
        ),
        VoiceRoutine(
            id = ID_DRIVING_MODE,
            name = "Driving mode",
            isBuiltIn = true,
            steps = listOf(
                RoutineStep(RoutineStepKind.MEDIA_VOLUME, "100"),
                RoutineStep(RoutineStepKind.OPEN_APP, "Google Maps")
            )
        )
    )

    private fun containsAny(text: String, vararg tokens: String): Boolean =
        tokens.any { text.contains(it, ignoreCase = true) }

    private fun normalize(raw: String): String =
        raw.replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
            .trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[,.;:!?\"'`()\\[\\]{}—–\\-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    companion object {
        private const val PREFS_NAME = "voiceagent_routines"
        private const val KEY_ROUTINES_JSON = "custom_routines_json"
        const val ID_NIGHT_MODE = "builtin_night_mode"
        const val ID_DRIVING_MODE = "builtin_driving_mode"

        @Volatile
        private var instance: RoutinesStore? = null

        fun getInstance(context: Context): RoutinesStore {
            return instance ?: synchronized(this) {
                instance ?: RoutinesStore(context.applicationContext).also { instance = it }
            }
        }
    }
}
