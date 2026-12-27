package com.example.model

import java.util.Locale

enum class VoiceLanguage(
    val code: String,
    val bcp47: String,
    val shortLabel: String,
    val nativeName: String,
    val englishName: String,
    val sampleCommands: List<String>,
    val testPhrase: String
) {
    TELUGU(
        code = "te",
        bcp47 = "te-IN",
        shortLabel = "తె",
        nativeName = "తెలుగు",
        englishName = "Telugu",
        sampleCommands = listOf(
            "వాట్సాప్ ఓపెన్ చేసి నరేష్ కి హాయ్ అని మెసేజ్ పెట్టు",
            "యూట్యూబ్‌లో తెలుగు న్యూస్ పెట్టు",
            "వైఫై సెట్టింగ్స్ తెరువు",
            "ఫ్లాష్ లైట్ ఆన్ చేయి",
            "అమ్మకి కాల్ చేయి",
            "ఉదయం 7 గంటలకు అలారం పెట్టు"
        ),
        testPhrase = "నమస్కారం! మీ ఫోన్‌ను తెలుగులో నియంత్రించడానికి వాయిస్ ఏజెంట్ సిద్ధంగా ఉంది."
    ),
    ENGLISH(
        code = "en",
        bcp47 = "en-IN",
        shortLabel = "EN",
        nativeName = "English",
        englishName = "English",
        sampleCommands = listOf(
            "Open Pay",
            "Open Wi-Fi settings",
            "Turn on flashlight",
            "Set alarm for 7:30 AM",
            "Lock phone",
            "Uninstall Instagram"
        ),
        testPhrase = "Hello! VoiceAgent is ready to control your phone in English."
    );

    fun toLocale(): Locale = Locale.forLanguageTag(bcp47)

    companion object {
        fun fromCode(code: String?): VoiceLanguage = when (code?.lowercase()?.take(2)) {
            "en" -> ENGLISH
            else -> TELUGU // Default safely to Telugu (te-IN)
        }
    }
}

enum class SpeechRecognitionMode(
    val code: String,
    val label: String,
    val shortLabel: String,
    val bcp47: String,
    val preferenceTag: String,
    val fallbackVoiceLanguage: VoiceLanguage
) {
    TELUGU(
        code = "te",
        label = "Telugu (te-IN)",
        shortLabel = "Telugu",
        bcp47 = "te-IN",
        preferenceTag = "te-IN",
        fallbackVoiceLanguage = VoiceLanguage.TELUGU
    ),
    TANGLISH(
        code = "en",
        label = "English / Tanglish (en-IN)",
        shortLabel = "Tanglish",
        bcp47 = "en-IN",
        preferenceTag = "en-IN",
        fallbackVoiceLanguage = VoiceLanguage.ENGLISH
    ),
    AUTO(
        code = "auto",
        label = "Auto Switch",
        shortLabel = "Auto",
        bcp47 = "te-IN",
        preferenceTag = "en-IN",
        fallbackVoiceLanguage = VoiceLanguage.TELUGU
    );

    companion object {
        fun fromCode(code: String?): SpeechRecognitionMode = when (code?.lowercase(Locale.ROOT)) {
            "te", "telugu" -> TELUGU
            "en", "tanglish" -> TANGLISH
            else -> AUTO
        }
    }
}

enum class AgentActionType(val jsonName: String) {
    OPEN_APP("open_app"),
    UNINSTALL_APP("uninstall_app"),
    OPEN_SETTING("open_setting"),
    TOGGLE_FLASHLIGHT("toggle_flashlight"),
    SET_VOLUME("set_volume"),
    SET_BRIGHTNESS("set_brightness"),
    SET_ALARM("set_alarm"),
    SET_TIMER("set_timer"),
    LOCK_SCREEN("lock_screen"),
    CLICK_TEXT("click_text"),
    SCROLL_DOWN("scroll_down"),
    SCROLL_UP("scroll_up"),
    SWIPE_LEFT("swipe_left"),
    SWIPE_RIGHT("swipe_right"),
    GO_BACK("go_back"),
    GO_HOME("go_home"),
    OPEN_RECENTS("open_recents"),
    OPEN_NOTIFICATIONS("open_notifications"),
    OPEN_QUICK_SETTINGS("open_quick_settings"),
    TYPE_TEXT("type_text"),
    SUBMIT_TEXT("submit_text"),
    OPEN_URL("open_url"),
    SEARCH_WEB("search_web"),
    DIAL_NUMBER("dial_number"),
    CALL_CONTACT("call_contact"),
    END_CALL("end_call"),
    READ_CONTACT_NUMBER("read_contact_number"),
    SEND_SMS("send_sms"),
    COMPOSE_EMAIL("compose_email"),
    CREATE_CALENDAR_EVENT("create_calendar_event"),
    CREATE_NOTE("create_note"),
    SCAN_NOTE_PHOTO("scan_note_photo"),
    SEARCH_YOUTUBE("search_youtube"),
    OPEN_WHATSAPP_CHAT("open_whatsapp_chat"),
    READ_SCREEN("read_screen"),
    TAKE_SCREENSHOT("take_screenshot"),
    GET_TIME("get_time"),
    GET_DATE("get_date"),
    GET_DAY("get_day"),
    GET_BATTERY("get_battery"),
    READ_NOTIFICATIONS("read_notifications"),
    REPLY_NOTIFICATION("reply_notification"),
    RUN_ROUTINE("run_routine"),
    SUMMARIZE_SCREEN("summarize_screen"),
    ADD_EXPENSE("add_expense"),
    QUERY_EXPENSES("query_expenses"),
    READ_NOTES("read_notes"),
    SET_RINGER_MODE("set_ringer_mode"),
    SET_RING_VOLUME("set_ring_volume"),
    TOGGLE_DND("toggle_dnd"),
    DESCRIBE_CAMERA_VIEW("describe_camera_view"),
    MORNING_BRIEFING("morning_briefing"),
    LOCAL_DEVICE_CONTROL("local_device_control"),
    SPEAK_ONLY("speak_only"),
    DONE("done");

    companion object {
        fun fromJson(raw: String): AgentActionType = when (raw.trim().uppercase(Locale.ROOT)) {
            "OPEN_APP" -> OPEN_APP
            "UNINSTALL_APP" -> UNINSTALL_APP
            "OPEN_SETTING" -> OPEN_SETTING
            "TOGGLE_FLASHLIGHT" -> TOGGLE_FLASHLIGHT
            "SET_VOLUME" -> SET_VOLUME
            "SET_BRIGHTNESS" -> SET_BRIGHTNESS
            "SET_ALARM" -> SET_ALARM
            "SET_TIMER" -> SET_TIMER
            "LOCK_SCREEN" -> LOCK_SCREEN
            "CLICK_TEXT" -> CLICK_TEXT
            "SCROLL_DOWN" -> SCROLL_DOWN
            "SCROLL_UP" -> SCROLL_UP
            "SWIPE_LEFT" -> SWIPE_LEFT
            "SWIPE_RIGHT" -> SWIPE_RIGHT
            "BACK", "GO_BACK" -> GO_BACK
            "HOME", "GO_HOME" -> GO_HOME
            "OPEN_RECENTS" -> OPEN_RECENTS
            "OPEN_NOTIFICATIONS" -> OPEN_NOTIFICATIONS
            "OPEN_QUICK_SETTINGS" -> OPEN_QUICK_SETTINGS
            "TYPE_TEXT" -> TYPE_TEXT
            "SUBMIT_TEXT", "TYPE_AND_SUBMIT", "TYPE_AND_SEARCH", "TYPE_AND_SEND" -> SUBMIT_TEXT
            "OPEN_URL", "OPEN_WEBSITE", "OPEN_SITE", "BROWSE_URL" -> OPEN_URL
            "SEARCH_WEB", "WEB_SEARCH", "GOOGLE_SEARCH" -> SEARCH_WEB
            "DIAL_NUMBER" -> DIAL_NUMBER
            "CALL_CONTACT" -> CALL_CONTACT
            "END_CALL", "REJECT_CALL", "CUT_CALL", "HANG_UP" -> END_CALL
            "READ_CONTACT_NUMBER", "GET_CONTACT_NUMBER" -> READ_CONTACT_NUMBER
            "SEND_SMS" -> SEND_SMS
            "COMPOSE_EMAIL", "SEND_EMAIL", "EMAIL" -> COMPOSE_EMAIL
            "CREATE_CALENDAR_EVENT", "ADD_CALENDAR_EVENT", "CALENDAR_EVENT", "SCHEDULE_EVENT" -> CREATE_CALENDAR_EVENT
            "CREATE_NOTE", "SAVE_NOTE", "ADD_NOTE" -> CREATE_NOTE
            "SCAN_NOTE_PHOTO", "PHOTO_TO_NOTE", "NOTE_OCR", "SCAN_NOTE" -> SCAN_NOTE_PHOTO
            "SEARCH_YOUTUBE" -> SEARCH_YOUTUBE
            "OPEN_WHATSAPP_CHAT" -> OPEN_WHATSAPP_CHAT
            "READ_SCREEN" -> READ_SCREEN
            "TAKE_SCREENSHOT" -> TAKE_SCREENSHOT
            "GET_TIME" -> GET_TIME
            "GET_DATE" -> GET_DATE
            "GET_DAY" -> GET_DAY
            "GET_BATTERY" -> GET_BATTERY
            "READ_NOTIFICATIONS" -> READ_NOTIFICATIONS
            "REPLY_NOTIFICATION" -> REPLY_NOTIFICATION
            "RUN_ROUTINE" -> RUN_ROUTINE
            "SUMMARIZE_SCREEN" -> SUMMARIZE_SCREEN
            "ADD_EXPENSE" -> ADD_EXPENSE
            "QUERY_EXPENSES" -> QUERY_EXPENSES
            "READ_NOTES" -> READ_NOTES
            "SET_RINGER_MODE" -> SET_RINGER_MODE
            "SET_RING_VOLUME" -> SET_RING_VOLUME
            "TOGGLE_DND" -> TOGGLE_DND
            "DESCRIBE_CAMERA_VIEW", "CAMERA_VISION" -> DESCRIBE_CAMERA_VIEW
            "MORNING_BRIEFING" -> MORNING_BRIEFING
            "LOCAL_DEVICE_CONTROL", "LAN_DEVICE", "CONTROL_DEVICE" -> LOCAL_DEVICE_CONTROL
            "SPEAK", "SPEAK_ONLY" -> SPEAK_ONLY
            "DONE" -> DONE
            else -> entries.firstOrNull { it.jsonName.equals(raw.trim(), ignoreCase = true) }
                ?: SPEAK_ONLY
        }
    }
}

data class AgentAction(
    val type: AgentActionType,
    val target: String? = null,
    val delayMs: Int = 550,
    val description: String = ""
)

enum class CommandSource(val label: String) {
    GEMINI("Gemini AI"),
    GROQ("Groq AI"),
    OFFLINE_BRAIN("Offline Brain"),
    OFFLINE_GEMMA("Offline Gemma"),
    OPENROUTER("OpenRouter"),
    CLOUDFLARE("Cloudflare AI"),
    MISTRAL("Mistral AI"),
    QUICK("Quick Action")
}

enum class AiEnginePreference(val code: String, val label: String) {
    AUTO("auto", "Auto"),
    GEMINI("gemini", "Gemini"),
    GROQ("groq", "Groq");

    companion object {
        fun fromCode(code: String?): AiEnginePreference = when (code?.lowercase(Locale.ROOT)) {
            "gemini" -> GEMINI
            "groq" -> GROQ
            else -> AUTO
        }
    }
}

data class ParsedCommandPlan(
    val intent: String,
    val language: VoiceLanguage,
    val reply: String,
    val actions: List<AgentAction>,
    val rawJson: String,
    val source: CommandSource,
    val modelUsed: String? = null
)

data class StepResult(
    val action: AgentAction,
    val succeeded: Boolean,
    val message: String,
    val needsAccessibility: Boolean = false
)

sealed interface AgentPhase {
    data object Idle : AgentPhase
    data class Listening(val partialText: String = "", val rmsDb: Float = 0f) : AgentPhase
    data class Thinking(val transcript: String) : AgentPhase
    data class Executing(val transcript: String, val stepLabel: String) : AgentPhase
    data class Speaking(val replyText: String) : AgentPhase
    data class Error(val message: String) : AgentPhase
}

enum class HistoryFilter(val label: String) {
    ALL("All"),
    VOICE("Voice"),
    TV_DEVICES("TV & Devices"),
    OFFLINE("Offline"),
    ONLINE_AI("Online AI"),
    SETTINGS("Settings"),
    ERRORS("Errors")
}
