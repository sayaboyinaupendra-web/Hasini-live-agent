package com.example.service

import android.content.Intent
import android.provider.Settings
import com.example.ai.OfflineBrainTopic

enum class OppoExecutionTier {
    PUBLIC_INTENT,
    COLOROS_SEARCH_FALLBACK,
    DIRECT_ACTION,
    OFFLINE_GUIDE_ONLY
}

data class OppoCatalogSection(
    val number: Int,
    val title: String,
    val teluguTitle: String,
    val itemCountLabel: String = ""
)

data class OppoCatalogEntry(
    val id: String,
    val sectionNumber: Int,
    val title: String,
    val teluguTitle: String,
    val keywords: List<String>,
    val primaryAction: String? = null,
    val fallbackAction: String? = null,
    val colorOsSearchQuery: String? = null,
    val directActionKey: String? = null,
    val tier: OppoExecutionTier = OppoExecutionTier.PUBLIC_INTENT,
    val isProtectedSecurity: Boolean = false,
    val englishInfo: String,
    val teluguInfo: String,
    val usageTipEn: String = "",
    val usageTipTe: String = "",
    val safetyWarningEn: String = "",
    val safetyWarningTe: String = ""
)

/**
 * Complete offline reference & command data for OPPO Reno16 5G (CPH2865 / ColorOS 17).
 * Covers ALL 15 sections, ALL 99 settings/features (Sections 1–12), CPH2865 specs,
 * 3 open-settings methods, 7-item recommended setup checklist, 5-item safety notes,
 * and the step-by-step screenshot tutor.
 */
object OppoReno16CatalogData {

    const val DEVICE_NAME = "OPPO Reno16 5G"
    const val MODEL_NUMBER = "CPH2865"
    const val SOFTWARE_VERSION = "17.0.2.300 (EX01C30P01)"
    const val TOTAL_SECTIONS = 15

    const val DEVICE_SPECS_EN =
        "OPPO Reno16 5G (CPH2865) · ColorOS 17.0.2.300 (EX01C30P01)\n" +
            "• Processor: Qualcomm Snapdragon 7 Gen 4 Mobile Platform\n" +
            "• RAM: 8 GB physical + 16 GB RAM expansion (virtual memory, not physical RAM)\n" +
            "• Storage: 112 GB used / 256 GB total (screenshot snapshot — open Storage for live usage)\n" +
            "• Cameras: Front 50 MP | Rear 50 MP + 50 MP + 50 MP\n" +
            "• Battery: 6700 mAh (typical) Silicon-Carbon battery\n" +
            "• Display: 16.05 cm"

    const val DEVICE_SPECS_TE =
        "OPPO Reno16 5G (CPH2865) · ColorOS 17.0.2.300 (EX01C30P01)\n" +
            "• ప్రాసెసర్: Qualcomm Snapdragon 7 Gen 4 Mobile Platform\n" +
            "• RAM: 8 GB ఫిజికల్ + 16 GB RAM ఎక్స్‌పాన్షన్ (వర్చువల్ మెమరీ, ఫిజికల్ RAM కాదు)\n" +
            "• స్టోరేజ్: 112 GB వాడబడింది / 256 GB మొత్తం (స్క్రీన్‌షాట్ స్నాప్‌షాట్ — లైవ్ కోసం Storage ఓపెన్ చేయండి)\n" +
            "• కెమెరాలు: ఫ్రంట్ 50 MP | రియర్ 50 MP + 50 MP + 50 MP\n" +
            "• బ్యాటరీ: 6700 mAh (టిపికల్) సిలికాన్-కార్బన్ బ్యాటరీ\n" +
            "• డిస్‌ప్లే: 16.05 cm"

    const val OPEN_SETTINGS_METHODS_EN =
        "3 ways to open Settings on OPPO Reno16 5G:\n" +
            "1. App drawer -> Settings (gear icon).\n" +
            "2. Swipe down from top-right -> Quick Settings / Control Centre -> gear icon.\n" +
            "3. Settings top search bar (try: \"Hotspot\", \"App Lock\", \"Refresh rate\", \"Permissions\")."

    const val OPEN_SETTINGS_METHODS_TE =
        "OPPO Reno16 5G లో Settings ఓపెన్ చేసే 3 మార్గాలు:\n" +
            "1. యాప్ డ్రాయర్ -> Settings (గేర్ ఐకాన్).\n" +
            "2. పై-కుడి వైపు నుండి కిందికి స్వైప్ -> Quick Settings / Control Centre -> గేర్ ఐకాన్.\n" +
            "3. Settings టాప్ సెర్చ్ బార్ (\"Hotspot\", \"App Lock\", \"Refresh rate\", \"Permissions\" అని వెతకండి)."

    val RECOMMENDED_SETUP_CHECKLIST_EN: List<String> = listOf(
        "1. Security first: strong screen lock, fingerprint, Find My Device, Play Protect ON, review permissions.",
        "2. Connectivity: correct default SIM for calls/data, auto 5G/4G where available.",
        "3. Battery: Auto Brightness, suitable Refresh Rate, review high background battery apps.",
        "4. Storage: keep free internal storage, back up photos/documents before deleting.",
        "5. Notifications: allow important alerts, silence unnecessary apps.",
        "6. Updates: official system/app updates only; avoid unknown/unofficial firmware.",
        "7. Privacy: app-by-app permission controls, avoid broad access without clear reason."
    )

    val RECOMMENDED_SETUP_CHECKLIST_TE: List<String> = listOf(
        "1. సెక్యూరిటీ ముందు: బలమైన స్క్రీన్ లాక్, ఫింగర్‌ప్రింట్, Find My Device, Play Protect ఆన్ చేసి పర్మిషన్స్ రివ్యూ చేయండి.",
        "2. కనెక్టివిటీ: కాల్స్/డేటా కోసం సరైన డిఫాల్ట్ SIM, అందుబాటులో ఉన్న చోట ఆటో 5G/4G.",
        "3. బ్యాటరీ: Auto Brightness, సరిపడే Refresh Rate, బ్యాక్‌గ్రౌండ్ బ్యాటరీ వాడే యాప్స్ చెక్ చేయండి.",
        "4. స్టోరేజ్: ఫ్రీ స్టోరేజ్ ఉంచండి, డిలీట్ చేసే ముందు ఫోటోలు/డాక్యుమెంట్లు బ్యాకప్ చేయండి.",
        "5. నోటిఫికేషన్లు: ముఖ్యమైన అలర్ట్‌లకు అనుమతి ఇచ్చి, అవసరం లేని యాప్స్ సైలెంట్ చేయండి.",
        "6. అప్‌డేట్స్: అధికారిక సిస్టమ్/యాప్ అప్‌డేట్స్ మాత్రమే; అన్-అఫీషియల్ ఫర్మ్‌వేర్ వద్దు.",
        "7. ప్రైవసీ: యాప్-వారీ పర్మిషన్స్ కంట్రోల్ చేయండి, అనవసర పూర్తి యాక్సెస్ ఇవ్వకండి."
    )

    val SAFETY_NOTES_EN: List<String> = listOf(
        "1. Never share screen-lock PIN, passwords, banking PINs, or OTPs.",
        "2. Do not install apps from unknown websites unless source is verified and risk is understood.",
        "3. Do not disable security protections just because an app or website asks.",
        "4. Before a factory reset, back up important data and confirm you know the Google account & password previously used on the phone.",
        "5. Menu labels vary across updates — search by setting name or consult OPPO support for build 17.0.2.300 (EX01C30P01)."
    )

    val SAFETY_NOTES_TE: List<String> = listOf(
        "1. స్క్రీన్ లాక్ PIN, పాస్‌వర్డ్‌లు, బ్యాంకింగ్ PINలు లేదా OTPలను ఎప్పుడూ షేర్ చేయకండి.",
        "2. సోర్స్ నిర్ధారణ లేకుండా తెలియని వెబ్‌సైట్ల నుండి APK యాప్స్ ఇన్‌స్టాల్ చేయకండి.",
        "3. ఏదైనా యాప్ లేదా వెబ్‌సైట్ అడిగిందని సెక్యూరిటీ ప్రొటెక్షన్స్ ఆఫ్ చేయకండి.",
        "4. ఫ్యాక్టరీ రీసెట్ ముందు ముఖ్యమైన డేటా బ్యాకప్ చేసి, గతంలో వాడిన Google అకౌంట్ & పాస్‌వర్డ్ తెలుసా అని చెక్ చేసుకోండి.",
        "5. అప్‌డేట్‌లను బట్టి మెనూ పేర్లు మారవచ్చు — పేరుతో సెర్చ్ చేయండి లేదా 17.0.2.300 (EX01C30P01) బిల్డ్ కోసం OPPO సపోర్ట్ చూడండి."
    )

    const val SCREENSHOT_TUTOR_EN =
        "Settings Step-by-Step Tutor (CPH2865): I've opened Settings. Take or share a screenshot of the first Settings page, and I will explain each visible menu one by one in order without changing advanced or security settings until you confirm."

    const val SCREENSHOT_TUTOR_TE =
        "సెట్టింగ్స్ స్టెప్-బై-స్టెప్ ట్యూటర్ (CPH2865): Settings ఓపెన్ చేశాను. మొదటి Settings పేజీ స్క్రీన్‌షాట్ తీసుకోండి లేదా షేర్ చేయండి. మీరు నిర్ధారించే వరకు అడ్వాన్స్‌డ్ లేదా సెక్యూరిటీ సెట్టింగ్స్ మార్చకుండా ప్రతి మెనూను వరుసగా వివరిస్తాను."

    val sections: List<OppoCatalogSection> = listOf(
        OppoCatalogSection(1, "Network, SIM and Internet", "నెట్‌వర్క్, సిమ్ & ఇంటర్నెట్", "9/9"),
        OppoCatalogSection(2, "Privacy and Security", "ప్రైవసీ & సెక్యూరిటీ", "10/10"),
        OppoCatalogSection(3, "Battery and Charging", "బ్యాటరీ & ఛార్జింగ్", "7/7"),
        OppoCatalogSection(4, "Display and Brightness", "డిస్‌ప్లే & బ్రైట్‌నెస్", "8/8"),
        OppoCatalogSection(5, "Sound and Vibration", "సౌండ్ & వైబ్రేషన్", "7/7"),
        OppoCatalogSection(6, "Camera and Photos", "కెమెరా & ఫోటోలు", "11/11"),
        OppoCatalogSection(7, "Apps and App Management", "యాప్స్ & యాప్ మేనేజ్‌మెంట్", "7/7"),
        OppoCatalogSection(8, "Home Screen, Lock Screen & Personalisation", "హోమ్ స్క్రీన్, లాక్ స్క్రీన్ & పర్సనలైజేషన్", "8/8"),
        OppoCatalogSection(9, "Smart Features and Convenience", "స్మార్ట్ ఫీచర్లు & సౌకర్యాలు", "8/8"),
        OppoCatalogSection(10, "Google Services and Accounts", "గూగుల్ సర్వీసులు & అకౌంట్లు", "7/7"),
        OppoCatalogSection(11, "AI Features and ChatGPT", "AI ఫీచర్లు & ChatGPT", "6/6"),
        OppoCatalogSection(12, "Additional System Settings", "అదనపు సిస్టమ్ సెట్టింగ్స్", "11/11"),
        OppoCatalogSection(13, "Practical Recommended Setup", "సిఫార్సు చేసిన సెటప్ చెక్‌లిస్ట్", "7/7"),
        OppoCatalogSection(14, "Important Safety Notes", "ముఖ్యమైన భద్రతా సూచనలు", "5/5"),
        OppoCatalogSection(15, "Step-by-Step Screenshot Tutor", "స్క్రీన్‌షాట్ స్టెప్-బై-స్టెప్ ట్యూటర్", "1/1")
    )

    // Exactly 99 entries across Sections 1–12
    val entries: List<OppoCatalogEntry> = listOf(
        // ==================== SECTION 1: NETWORK, SIM AND INTERNET (9/9) ====================
        OppoCatalogEntry(
            id = "s1_sim",
            sectionNumber = 1,
            title = "SIM 1 / SIM 2",
            teluguTitle = "SIM 1 / SIM 2",
            keywords = listOf("sim 1", "sim 2", "sim card", "sim settings", "dual sim", "default sim", "సిమ్", "సిమ్ కార్డ్"),
            primaryAction = Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
            fallbackAction = Settings.ACTION_WIRELESS_SETTINGS,
            colorOsSearchQuery = "SIM",
            englishInfo = "Check SIM status, rename SIMs, and choose default SIM for calls, messages, and mobile data.",
            teluguInfo = "SIM స్టేటస్, SIM పేర్లు మార్చడం, కాల్స్/మెసేజ్‌లు/మొబైల్ డేటా కోసం డిఫాల్ట్ SIM ఎంచుకోవడం."
        ),
        OppoCatalogEntry(
            id = "s1_mobile_data",
            sectionNumber = 1,
            title = "Mobile Data",
            teluguTitle = "మొబైల్ డేటా",
            keywords = listOf("mobile data", "cellular data", "internet settings", "data settings", "data on", "data off", "మొబైల్ డేటా", "డేటా"),
            primaryAction = Settings.ACTION_DATA_USAGE_SETTINGS,
            fallbackAction = Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
            colorOsSearchQuery = "Mobile data",
            englishInfo = "Turn mobile internet on/off and check which SIM is active for data.",
            teluguInfo = "మొబైల్ ఇంటర్నెట్ ఆన్/ఆఫ్ చేయడం మరియు ఏ SIM లో డేటా యాక్టివ్‌లో ఉందో చూడటం."
        ),
        OppoCatalogEntry(
            id = "s1_preferred_network",
            sectionNumber = 1,
            title = "Preferred Network Type",
            teluguTitle = "ప్రిఫర్డ్ నెట్‌వర్క్ టైప్ (5G/4G)",
            keywords = listOf("preferred network", "network type", "5g", "4g", "3g", "2g", "5g settings", "network mode", "5జీ", "నెట్‌వర్క్ టైప్"),
            primaryAction = Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
            fallbackAction = Settings.ACTION_WIRELESS_SETTINGS,
            colorOsSearchQuery = "Preferred network type",
            englishInfo = "Choose 5G/4G/3G/2G auto. 5G depends on carrier, plan, coverage, and SIM.",
            teluguInfo = "5G/4G/3G/2G ఆటో ఎంచుకోండి. 5G ఆపరేటర్, ప్లాన్, కవరేజ్ మరియు SIM పై ఆధారపడి ఉంటుంది."
        ),
        OppoCatalogEntry(
            id = "s1_data_usage",
            sectionNumber = 1,
            title = "Data Usage",
            teluguTitle = "డేటా యూసేజ్",
            keywords = listOf("data usage", "data limit", "data warning", "mobile data usage", "డేటా యూసేజ్", "డేటా లిమిట్"),
            primaryAction = Settings.ACTION_DATA_USAGE_SETTINGS,
            fallbackAction = Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
            colorOsSearchQuery = "Data usage",
            englishInfo = "See total and app-by-app data use, and set a data warning or limit.",
            teluguInfo = "మొత్తం మరియు యాప్-వారీ డేటా వాడకాన్ని చూసి, డేటా వార్నింగ్ లేదా లిమిట్ సెట్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s1_data_saving",
            sectionNumber = 1,
            title = "Data Saving",
            teluguTitle = "డేటా సేవింగ్",
            keywords = listOf("data saving", "data saver", "background data", "restrict background data", "డేటా సేవర్", "డేటా సేవింగ్"),
            primaryAction = Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS,
            fallbackAction = Settings.ACTION_DATA_USAGE_SETTINGS,
            colorOsSearchQuery = "Data saving",
            englishInfo = "Restricts background data usage; some apps may update less frequently.",
            teluguInfo = "బ్యాక్‌గ్రౌండ్ డేటా వాడకాన్ని తగ్గిస్తుంది; కొన్ని యాప్స్ తక్కువగా అప్‌డేట్ కావచ్చు."
        ),
        OppoCatalogEntry(
            id = "s1_hotspot",
            sectionNumber = 1,
            title = "Personal Hotspot",
            teluguTitle = "పర్సనల్ హాట్‌స్పాట్",
            keywords = listOf("personal hotspot", "hotspot", "tethering", "wifi hotspot", "హాట్‌స్పాట్", "హాట్ స్పాట్"),
            primaryAction = "com.android.settings.TetherSettings",
            fallbackAction = Settings.ACTION_WIRELESS_SETTINGS,
            colorOsSearchQuery = "Personal hotspot",
            englishInfo = "Share mobile data over Wi-Fi. Use a strong password and turn it off when finished.",
            teluguInfo = "మొబైల్ డేటాను Wi-Fi ద్వారా షేర్ చేయండి. బలమైన పాస్‌వర్డ్ వాడి, పని అయ్యాక ఆఫ్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s1_wifi",
            sectionNumber = 1,
            title = "Wi-Fi",
            teluguTitle = "Wi-Fi",
            keywords = listOf("wi-fi", "wifi", "wi fi", "wireless", "వైఫై", "వై-ఫై"),
            primaryAction = Settings.ACTION_WIFI_SETTINGS,
            colorOsSearchQuery = "Wi-Fi",
            englishInfo = "Connect to trusted Wi-Fi networks, forget old networks, and manage saved settings.",
            teluguInfo = "నమ్మదగిన Wi-Fi నెట్‌వర్క్‌లకు కనెక్ట్ అవ్వండి, పాత నెట్‌వర్క్‌లను తొలగించండి."
        ),
        OppoCatalogEntry(
            id = "s1_bluetooth",
            sectionNumber = 1,
            title = "Bluetooth",
            teluguTitle = "బ్లూటూత్",
            keywords = listOf("bluetooth", "pair device", "bt settings", "బ్లూటూత్"),
            primaryAction = Settings.ACTION_BLUETOOTH_SETTINGS,
            colorOsSearchQuery = "Bluetooth",
            englishInfo = "Pair headphones, speakers, and watches. Turn off when unused to save battery.",
            teluguInfo = "హెడ్‌ఫోన్స్, స్పీకర్లు, వాచ్‌లను పెయిర్ చేయండి. వాడనప్పుడు ఆఫ్ చేసి బ్యాటరీ సేవ్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s1_airplane",
            sectionNumber = 1,
            title = "Airplane Mode",
            teluguTitle = "ఎయిర్‌ప్లేన్ మోడ్",
            keywords = listOf("airplane mode", "aeroplane mode", "flight mode", "airplane", "flight", "ఎయిర్‌ప్లేన్", "ఫ్లైట్ మోడ్"),
            primaryAction = Settings.ACTION_AIRPLANE_MODE_SETTINGS,
            colorOsSearchQuery = "Airplane mode",
            englishInfo = "Disables cellular radio. Wi-Fi and Bluetooth can be turned on separately where allowed.",
            teluguInfo = "సెల్యులార్ నెట్‌వర్క్ ఆఫ్ అవుతుంది. అనుమతించిన చోట Wi-Fi, Bluetooth విడిగా ఆన్ చేయవచ్చు."
        ),

        // ==================== SECTION 2: PRIVACY AND SECURITY (10/10) ====================
        OppoCatalogEntry(
            id = "s2_screen_lock",
            sectionNumber = 2,
            title = "Screen Lock",
            teluguTitle = "స్క్రీన్ లాక్",
            keywords = listOf("screen lock", "lock password", "pin lock", "pattern lock", "lock settings", "స్క్రీన్ లాక్", "పిన్ లాక్"),
            primaryAction = Settings.ACTION_SECURITY_SETTINGS,
            colorOsSearchQuery = "Screen lock",
            isProtectedSecurity = true,
            englishInfo = "Set or update screen lock PIN, password, or pattern.",
            teluguInfo = "స్క్రీన్ లాక్ PIN, పాస్‌వర్డ్ లేదా ప్యాటర్న్ సెట్ చేయండి.",
            safetyWarningEn = "Use a strong PIN, password, or pattern. Never share it.",
            safetyWarningTe = "బలమైన PIN, పాస్‌వర్డ్ లేదా ప్యాటర్న్ వాడండి. ఎవరికీ చెప్పకండి."
        ),
        OppoCatalogEntry(
            id = "s2_fingerprint",
            sectionNumber = 2,
            title = "Fingerprint",
            teluguTitle = "ఫింగర్‌ప్రింట్",
            keywords = listOf("fingerprint", "biometric", "thumb lock", "finger lock", "ఫింగర్‌ప్రింట్", "వేలిముద్ర"),
            primaryAction = Settings.ACTION_BIOMETRIC_ENROLL,
            fallbackAction = Settings.ACTION_SECURITY_SETTINGS,
            colorOsSearchQuery = "Fingerprint",
            isProtectedSecurity = true,
            englishInfo = "Enroll or manage fingerprints for unlocking and authentication.",
            teluguInfo = "అన్‌లాక్ మరియు ఆథెంటికేషన్ కోసం ఫింగర్‌ప్రింట్ జోడించండి లేదా మార్చండి.",
            safetyWarningEn = "Add only your own trusted fingerprints.",
            safetyWarningTe = "మీ స్వంత నమ్మదగిన వేలిముద్రలను మాత్రమే జోడించండి."
        ),
        OppoCatalogEntry(
            id = "s2_face_unlock",
            sectionNumber = 2,
            title = "Face Unlock",
            teluguTitle = "ఫేస్ అన్‌లాక్",
            keywords = listOf("face unlock", "face lock", "face recognition", "face settings", "ఫేస్ అన్‌లాక్", "ఫేస్ లాక్"),
            primaryAction = Settings.ACTION_SECURITY_SETTINGS,
            colorOsSearchQuery = "Face",
            isProtectedSecurity = true,
            englishInfo = "Manage Face Unlock settings for quick device access.",
            teluguInfo = "త్వరిత అన్‌లాక్ కోసం ఫేస్ అన్‌లాక్ సెట్టింగ్స్ నిర్వహించండి.",
            safetyWarningEn = "Keep a strong PIN or password for sensitive information.",
            safetyWarningTe = "ముఖ్యమైన సమాచారం కోసం బలమైన PIN లేదా పాస్‌వర్డ్ కూడా ఉంచండి."
        ),
        OppoCatalogEntry(
            id = "s2_app_lock",
            sectionNumber = 2,
            title = "App Lock",
            teluguTitle = "యాప్ లాక్",
            keywords = listOf("app lock", "applock", "lock apps", "యాప్ లాక్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_PRIVACY_SETTINGS,
            colorOsSearchQuery = "App lock",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            isProtectedSecurity = true,
            englishInfo = "Protect individual apps with your privacy password or biometrics.",
            teluguInfo = "వ్యక్తిగత యాప్‌లను ప్రైవసీ పాస్‌వర్డ్ లేదా ఫింగర్‌ప్రింట్‌తో లాక్ చేయండి.",
            safetyWarningEn = "Protect your App Lock password and recovery email/question.",
            safetyWarningTe = "App Lock పాస్‌వర్డ్ & రికవరీ వివరాలను సురక్షితంగా ఉంచండి."
        ),
        OppoCatalogEntry(
            id = "s2_private_safe",
            sectionNumber = 2,
            title = "Private Safe",
            teluguTitle = "ప్రైవేట్ సేఫ్",
            keywords = listOf("private safe", "vault", "hide photos", "hide files", "hidden vault", "ప్రైవేట్ సేఫ్", "ఫోటోలు దాచు"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_PRIVACY_SETTINGS,
            colorOsSearchQuery = "Private Safe",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            isProtectedSecurity = true,
            englishInfo = "Store private photos, videos, audio, and documents securely.",
            teluguInfo = "ప్రైవేట్ ఫోటోలు, వీడియోలు మరియు ఫైళ్లను సురక్షితంగా దాచి ఉంచండి.",
            safetyWarningEn = "Remember your Private Safe password and recovery method.",
            safetyWarningTe = "Private Safe పాస్‌వర్డ్ & రికవరీ వివరాలను మర్చిపోకండి."
        ),
        OppoCatalogEntry(
            id = "s2_permission_manager",
            sectionNumber = 2,
            title = "Permission Manager",
            teluguTitle = "పర్మిషన్ మేనేజర్",
            keywords = listOf("permission manager", "permissions", "manage permissions", "privacy permissions", "పర్మిషన్ మేనేజర్", "పర్మిషన్స్"),
            primaryAction = Settings.ACTION_PRIVACY_SETTINGS,
            colorOsSearchQuery = "Permission manager",
            englishInfo = "Review Camera, Microphone, Location, Contacts, Photos, and Files access.",
            teluguInfo = "కెమెరా, మైక్రోఫోన్, లొకేషన్, కాంటాక్ట్స్, ఫోటోలు & ఫైళ్ల యాక్సెస్‌ను సమీక్షించండి."
        ),
        OppoCatalogEntry(
            id = "s2_privacy_dashboard",
            sectionNumber = 2,
            title = "Privacy Dashboard",
            teluguTitle = "ప్రైవసీ డ్యాష్‌బోర్డ్",
            keywords = listOf("privacy dashboard", "privacy settings", "privacy", "who used camera", "who used mic", "ప్రైవసీ డ్యాష్‌బోర్డ్", "ప్రైవసీ"),
            primaryAction = Settings.ACTION_PRIVACY_SETTINGS,
            colorOsSearchQuery = "Privacy dashboard",
            englishInfo = "See recent app access to location, camera, and microphone.",
            teluguInfo = "ఇటీవల ఏ యాప్స్ లొకేషన్, కెమెరా, మైక్ వాడాయో చూడండి."
        ),
        OppoCatalogEntry(
            id = "s2_find_my_device",
            sectionNumber = 2,
            title = "Find My Device",
            teluguTitle = "ఫైండ్ మై డివైస్",
            keywords = listOf("find my device", "find phone", "lost phone", "locate phone", "ఫైండ్ మై డివైస్"),
            primaryAction = Settings.ACTION_SECURITY_SETTINGS,
            colorOsSearchQuery = "Find My Device",
            englishInfo = "Helps locate, ring, or lock a lost phone. Needs Google account, location, and connectivity.",
            teluguInfo = "ఫోన్ పోయినప్పుడు కనుగొనడానికి సహాయపడుతుంది. Google అకౌంట్, లొకేషన్, ఇంటర్నెట్ అవసరం."
        ),
        OppoCatalogEntry(
            id = "s2_play_protect",
            sectionNumber = 2,
            title = "Play Protect",
            teluguTitle = "ప్లే ప్రొటెక్ట్",
            keywords = listOf("play protect", "virus scan", "app scan", "security scan", "ప్లే ప్రొటెక్ట్"),
            primaryAction = Settings.ACTION_SECURITY_SETTINGS,
            colorOsSearchQuery = "Play Protect",
            directActionKey = "play_store",
            isProtectedSecurity = true,
            englishInfo = "Scans apps for harmful behavior via Google Play Store.",
            teluguInfo = "Google Play Store ద్వారా యాప్స్ సురక్షితమా కాదా అని స్కాన్ చేస్తుంది.",
            safetyWarningEn = "Keep Play Protect ON and avoid unknown APK files.",
            safetyWarningTe = "Play Protect ఎప్పుడూ ఆన్‌లో ఉంచండి, తెలియని APK ఫైళ్లు ఇన్‌స్టాల్ చేయకండి."
        ),
        OppoCatalogEntry(
            id = "s2_payment_protection",
            sectionNumber = 2,
            title = "Payment Protection",
            teluguTitle = "పేమెంట్ ప్రొటెక్షన్",
            keywords = listOf("payment protection", "upi protection", "safe payment", "పేమెంట్ ప్రొటెక్షన్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_SECURITY_SETTINGS,
            colorOsSearchQuery = "Payment protection",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            isProtectedSecurity = true,
            englishInfo = "Checks security environment when using supported payment and banking apps.",
            teluguInfo = "పేమెంట్ మరియు బ్యాంకింగ్ యాప్స్ వాడేటప్పుడు సెక్యూరిటీ చెక్ చేస్తుంది.",
            safetyWarningEn = "Supports payment apps, but does not replace safe banking habits and never sharing OTPs.",
            safetyWarningTe = "ఇది అదనపు రక్షణ మాత్రమే — OTPలు లేదా PINలు ఎవరికీ చెప్పకుండా జాగ్రత్తగా ఉండండి."
        ),

        // ==================== SECTION 3: BATTERY AND CHARGING (7/7) ====================
        OppoCatalogEntry(
            id = "s3_battery_usage",
            sectionNumber = 3,
            title = "Battery Usage",
            teluguTitle = "బ్యాటరీ యూసేజ్",
            keywords = listOf("battery usage", "battery drain", "battery settings", "power usage", "బ్యాటరీ యూసేజ్", "బ్యాటరీ సెట్టింగ్స్"),
            primaryAction = Intent.ACTION_POWER_USAGE_SUMMARY,
            fallbackAction = Settings.ACTION_BATTERY_SAVER_SETTINGS,
            colorOsSearchQuery = "Battery usage",
            englishInfo = "Review apps and system features with high background power usage.",
            teluguInfo = "ఎక్కువ బ్యాటరీ వాడే యాప్స్ మరియు బ్యాక్‌గ్రౌండ్ ఫీచర్లను చెక్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s3_power_saving",
            sectionNumber = 3,
            title = "Power Saving Mode",
            teluguTitle = "పవర్ సేవింగ్ మోడ్",
            keywords = listOf("power saving", "power saving mode", "battery saver", "power saver", "low power", "బ్యాటరీ సేవర్", "పవర్ సేవింగ్"),
            primaryAction = Settings.ACTION_BATTERY_SAVER_SETTINGS,
            fallbackAction = Intent.ACTION_POWER_USAGE_SUMMARY,
            colorOsSearchQuery = "Power saving mode",
            englishInfo = "Reduces background activity and peak performance to extend battery life.",
            teluguInfo = "బ్యాక్‌గ్రౌండ్ యాక్టివిటీ & పెర్ఫార్మెన్స్ తగ్గించి బ్యాటరీని ఎక్కువసేపు కాపాడుతుంది."
        ),
        OppoCatalogEntry(
            id = "s3_super_power_saving",
            sectionNumber = 3,
            title = "Super Power Saving Mode",
            teluguTitle = "సూపర్ పవర్ సేవింగ్ మోడ్",
            keywords = listOf("super power saving", "ultra battery saver", "emergency power", "సూపర్ పవర్ సేవింగ్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_BATTERY_SAVER_SETTINGS,
            colorOsSearchQuery = "Super power saving mode",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Emergency low-power mode limiting available apps to maximize standby time.",
            teluguInfo = "అత్యవసర సమయాల్లో కొన్ని ముఖ్య యాప్‌లనే ఉంచి బ్యాటరీని ఎక్కువసేపు కాపాడుతుంది."
        ),
        OppoCatalogEntry(
            id = "s3_app_battery_mgmt",
            sectionNumber = 3,
            title = "App Battery Management",
            teluguTitle = "యాప్ బ్యాటరీ మేనేజ్‌మెంట్",
            keywords = listOf("app battery management", "battery optimization", "background battery", "battery restrict", "యాప్ బ్యాటరీ"),
            primaryAction = Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
            fallbackAction = Settings.ACTION_BATTERY_SAVER_SETTINGS,
            colorOsSearchQuery = "App battery management",
            englishInfo = "Control background activity per app. Restricting apps may delay notifications.",
            teluguInfo = "యాప్-వారీ బ్యాక్‌గ్రౌండ్ బ్యాటరీ కంట్రోల్. రిస్ట్రిక్ట్ చేస్తే నోటిఫికేషన్లు ఆలస్యం కావచ్చు."
        ),
        OppoCatalogEntry(
            id = "s3_optimized_charging",
            sectionNumber = 3,
            title = "Optimized Night Charging",
            teluguTitle = "ఆప్టిమైజ్డ్ నైట్ ఛార్జింగ్",
            keywords = listOf("optimized night charging", "night charging", "smart charging", "charging settings", "నైట్ ఛార్జింగ్", "ఛార్జింగ్ సెట్టింగ్స్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_BATTERY_SAVER_SETTINGS,
            colorOsSearchQuery = "Optimized night charging",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Learns your overnight charging routine to slow aging near full charge.",
            teluguInfo = "రాత్రి ఛార్జింగ్ అలవాటును నేర్చుకుని బ్యాటరీ లైఫ్ పెంచేలా ఛార్జింగ్‌ను నియంత్రిస్తుంది."
        ),
        OppoCatalogEntry(
            id = "s3_charging_advice",
            sectionNumber = 3,
            title = "Charging Advice",
            teluguTitle = "ఛార్జింగ్ సూచనలు",
            keywords = listOf("charging advice", "charging tips", "how to charge", "fast charging tips", "ఛార్జింగ్ టిప్స్"),
            tier = OppoExecutionTier.OFFLINE_GUIDE_ONLY,
            englishInfo = "Use a compatible, good-quality charger and cable. Avoid excessive heat, direct sunlight, and covering the phone while charging.",
            teluguInfo = "మంచి క్వాలిటీ ఛార్జర్ & కేబుల్ వాడండి. ఎక్కువ వేడి, ఎండలో ఛార్జ్ చేయడం లేదా ఛార్జింగ్ సమయంలో ఫోన్‌ను కవర్ చేయడం వద్దు."
        ),
        OppoCatalogEntry(
            id = "s3_battery_health",
            sectionNumber = 3,
            title = "Battery Health",
            teluguTitle = "బ్యాటరీ హెల్త్",
            keywords = listOf("battery health", "battery capacity", "battery life tips", "బ్యాటరీ హెల్త్"),
            primaryAction = null,
            fallbackAction = Intent.ACTION_POWER_USAGE_SUMMARY,
            colorOsSearchQuery = "Battery health",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Battery capacity naturally changes with age and use. Avoid unnecessary heat and use built-in charging protections.",
            teluguInfo = "వయస్సు & వాడకాన్ని బట్టి బ్యాటరీ సామర్థ్యం సహజంగా మారుతుంది. వేడిని తగ్గించి, ఫోన్‌లోని బిల్ట్-ఇన్ ఛార్జింగ్ ఫీచర్లు వాడండి."
        ),

        // ==================== SECTION 4: DISPLAY AND BRIGHTNESS (8/8) ====================
        OppoCatalogEntry(
            id = "s4_brightness",
            sectionNumber = 4,
            title = "Brightness",
            teluguTitle = "బ్రైట్‌నెస్",
            keywords = listOf("brightness settings", "auto brightness", "screen brightness", "adaptive brightness", "బ్రైట్‌నెస్ సెట్టింగ్స్", "ఆటో బ్రైట్‌నెస్"),
            primaryAction = Settings.ACTION_DISPLAY_SETTINGS,
            colorOsSearchQuery = "Brightness",
            englishInfo = "Adjust manual brightness slider or enable Auto Brightness for comfort and battery savings.",
            teluguInfo = "బ్రైట్‌నెస్ స్లైడర్ లేదా Auto Brightness ఆన్ చేసి కంటి సౌకర్యం & బ్యాటరీ సేవ్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s4_dark_mode",
            sectionNumber = 4,
            title = "Dark Mode",
            teluguTitle = "డార్క్ మోడ్",
            keywords = listOf("dark mode", "night mode", "dark theme", "డార్క్ మోడ్", "నైట్ మోడ్"),
            primaryAction = Settings.ACTION_DISPLAY_SETTINGS,
            colorOsSearchQuery = "Dark mode",
            englishInfo = "Darker interface for dim surroundings and battery savings on supported displays.",
            teluguInfo = "చీకటి వాతావరణంలో కంటికి సౌకర్యంగా ఉండి, సపోర్టెడ్ డిస్‌ప్లేలలో బ్యాటరీ సేవ్ చేస్తుంది."
        ),
        OppoCatalogEntry(
            id = "s4_eye_comfort",
            sectionNumber = 4,
            title = "Eye Comfort",
            teluguTitle = "ఐ కంఫర్ట్ (బ్లూ లైట్ ఫిల్టర్)",
            keywords = listOf("eye comfort", "blue light", "night display", "reading mode", "eye protection", "ఐ కంఫర్ట్"),
            primaryAction = Settings.ACTION_NIGHT_DISPLAY_SETTINGS,
            fallbackAction = Settings.ACTION_DISPLAY_SETTINGS,
            colorOsSearchQuery = "Eye comfort",
            englishInfo = "Reduces harsh blue-toned light and supports custom schedules.",
            teluguInfo = "బ్లూ లైట్ తగ్గించి కళ్ళపై ఒత్తిడి లేకుండా చేస్తుంది; షెడ్యూల్ కూడా పెట్టుకోవచ్చు."
        ),
        OppoCatalogEntry(
            id = "s4_refresh_rate",
            sectionNumber = 4,
            title = "Refresh Rate",
            teluguTitle = "రిఫ్రెష్ రేట్",
            keywords = listOf("refresh rate", "120hz", "90hz", "60hz", "screen refresh", "smooth display", "రిఫ్రెష్ రేట్"),
            primaryAction = Settings.ACTION_DISPLAY_SETTINGS,
            colorOsSearchQuery = "Refresh rate",
            englishInfo = "Switch between Auto, Standard, or Higher refresh rate. Higher is smoother but uses more battery.",
            teluguInfo = "Auto / Standard / Higher ఎంచుకోండి. ఎక్కువ రిఫ్రెష్ రేట్ స్మూత్‌గా ఉంటుంది కానీ కొంచెం ఎక్కువ బ్యాటరీ వాడుతుంది."
        ),
        OppoCatalogEntry(
            id = "s4_screen_timeout",
            sectionNumber = 4,
            title = "Screen Timeout / Auto Screen Off",
            teluguTitle = "స్క్రీన్ టైమ్‌అవుట్ / ఆటో స్క్రీన్ ఆఫ్",
            keywords = listOf("screen timeout", "auto screen off", "sleep timeout", "screen sleep", "స్క్రీన్ టైమ్‌అవుట్", "ఆటో స్క్రీన్ ఆఫ్"),
            primaryAction = Settings.ACTION_DISPLAY_SETTINGS,
            colorOsSearchQuery = "Auto screen off",
            englishInfo = "Choose how soon the screen turns off when idle. Shorter timeout saves battery.",
            teluguInfo = "వాడనప్పుడు స్క్రీన్ ఎంతసేపటికి ఆఫ్ అవ్వాలో ఎంచుకోండి. తక్కువ టైమ్‌అవుట్ బ్యాటరీ సేవ్ చేస్తుంది."
        ),
        OppoCatalogEntry(
            id = "s4_font_display_size",
            sectionNumber = 4,
            title = "Font Size and Display Size",
            teluguTitle = "ఫాంట్ సైజ్ & డిస్‌ప్లే సైజ్",
            keywords = listOf("font size", "display size", "text size", "font style", "bigger text", "ఫాంట్ సైజ్", "డిస్‌ప్లే సైజ్"),
            primaryAction = Settings.ACTION_DISPLAY_SETTINGS,
            colorOsSearchQuery = "Font",
            englishInfo = "Adjust text size and UI scale for comfortable readability.",
            teluguInfo = "సులభంగా చదవడానికి అక్షరాల పరిమాణం & స్క్రీన్ స్కేల్ మార్చండి."
        ),
        OppoCatalogEntry(
            id = "s4_screen_resolution",
            sectionNumber = 4,
            title = "Screen Resolution",
            teluguTitle = "స్క్రీన్ రిజల్యూషన్",
            keywords = listOf("screen resolution", "resolution", "fhd", "display resolution", "రిజల్యూషన్"),
            primaryAction = Settings.ACTION_DISPLAY_SETTINGS,
            colorOsSearchQuery = "Screen resolution",
            englishInfo = "Balance screen sharpness versus battery usage where supported.",
            teluguInfo = "సపోర్ట్ ఉన్న చోట స్క్రీన్ స్పష్టత మరియు బ్యాటరీ మధ్య సమతుల్యతను ఎంచుకోండి."
        ),
        OppoCatalogEntry(
            id = "s4_full_screen",
            sectionNumber = 4,
            title = "Full-screen Display",
            teluguTitle = "ఫుల్-స్క్రీన్ డిస్‌ప్లే",
            keywords = listOf("full screen", "full-screen display", "cutout", "notch display", "display cutout", "ఫుల్ స్క్రీన్"),
            primaryAction = Settings.ACTION_DISPLAY_SETTINGS,
            colorOsSearchQuery = "Full screen",
            englishInfo = "Manage app screen area, camera cut-outs, and rounded edge display.",
            teluguInfo = "యాప్‌ల స్క్రీన్ ఏరియా, కెమెరా కట్-అవుట్ మరియు అంచులను నిర్వహించండి."
        ),

        // ==================== SECTION 5: SOUND AND VIBRATION (7/7) ====================
        OppoCatalogEntry(
            id = "s5_ringtone",
            sectionNumber = 5,
            title = "Ringtone",
            teluguTitle = "రింగ్‌టోన్",
            keywords = listOf("ringtone", "call tone", "ring tone", "రింగ్‌టోన్"),
            primaryAction = Settings.ACTION_SOUND_SETTINGS,
            colorOsSearchQuery = "Ringtone",
            englishInfo = "Select incoming call ringtone (per-SIM where supported).",
            teluguInfo = "కాల్స్ కోసం రింగ్‌టోన్ మార్చండి (సపోర్ట్ ఉన్న చోట SIM-వారీగా)."
        ),
        OppoCatalogEntry(
            id = "s5_notification_sound",
            sectionNumber = 5,
            title = "Notification Sound",
            teluguTitle = "నోటిఫికేషన్ సౌండ్",
            keywords = listOf("notification sound", "message tone", "alert sound", "నోటిఫికేషన్ సౌండ్"),
            primaryAction = Settings.ACTION_SOUND_SETTINGS,
            colorOsSearchQuery = "Notification sound",
            englishInfo = "Choose alert sounds for app notifications and messages.",
            teluguInfo = "యాప్ నోటిఫికేషన్లు & మెసేజ్ అలర్ట్ టోన్లు మార్చండి."
        ),
        OppoCatalogEntry(
            id = "s5_alarm_sound",
            sectionNumber = 5,
            title = "Alarm Sound",
            teluguTitle = "అలారం సౌండ్",
            keywords = listOf("alarm sound", "alarm tone", "alarm settings", "alarm volume settings", "అలారం సౌండ్"),
            primaryAction = Settings.ACTION_SOUND_SETTINGS,
            colorOsSearchQuery = "Alarm",
            directActionKey = "clock",
            englishInfo = "Configure alarm tone and alarm volume in Sound Settings or the Clock app.",
            teluguInfo = "Sound Settings లేదా Clock యాప్‌లో అలారం టోన్ & వాల్యూమ్ మార్చండి."
        ),
        OppoCatalogEntry(
            id = "s5_media_volume",
            sectionNumber = 5,
            title = "Media Volume",
            teluguTitle = "మీడియా వాల్యూమ్",
            keywords = listOf("media volume", "music volume", "video volume", "sound settings", "సౌండ్ సెట్టింగ్స్", "మీడియా వాల్యూమ్"),
            primaryAction = Settings.ACTION_SOUND_SETTINGS,
            directActionKey = "media_volume",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Controls music, videos, and games volume directly via STREAM_MUSIC.",
            teluguInfo = "మ్యూజిక్, వీడియోలు మరియు గేమ్స్ వాల్యూమ్‌ను నేరుగా కంట్రోల్ చేస్తుంది."
        ),
        OppoCatalogEntry(
            id = "s5_call_volume",
            sectionNumber = 5,
            title = "Call Volume",
            teluguTitle = "కాల్ వాల్యూమ్",
            keywords = listOf("call volume", "voice call volume", "in-call volume", "earpiece volume", "కాల్ వాల్యూమ్"),
            primaryAction = Settings.ACTION_SOUND_SETTINGS,
            directActionKey = "call_volume",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Controls the other person's voice volume during calls via STREAM_VOICE_CALL.",
            teluguInfo = "కాల్ సమయంలో ఎదుటివారి వాయిస్ వాల్యూమ్‌ను నియంత్రిస్తుంది."
        ),
        OppoCatalogEntry(
            id = "s5_vibration",
            sectionNumber = 5,
            title = "Vibration",
            teluguTitle = "వైబ్రేషన్",
            keywords = listOf("vibration", "vibrate settings", "haptic intensity", "వైబ్రేషన్"),
            primaryAction = Settings.ACTION_SOUND_SETTINGS,
            colorOsSearchQuery = "Vibration",
            englishInfo = "Adjust strength and patterns for calls, notifications, and touch feedback.",
            teluguInfo = "కాల్స్, నోటిఫికేషన్లు & టచ్ ఫీడ్‌బ్యాక్ వైబ్రేషన్ బలం మార్చండి."
        ),
        OppoCatalogEntry(
            id = "s5_touch_sounds",
            sectionNumber = 5,
            title = "Touch Sounds",
            teluguTitle = "టచ్ సౌండ్స్ / హాప్టిక్స్",
            keywords = listOf("touch sounds", "haptics", "keypad tone", "lock screen sound", "tap sound", "టచ్ సౌండ్స్"),
            primaryAction = Settings.ACTION_SOUND_SETTINGS,
            colorOsSearchQuery = "Touch sounds",
            englishInfo = "Turn on/off sounds for tapping, locking, and system actions.",
            teluguInfo = "ట్యాప్ చేయడం, స్క్రీన్ లాక్ మరియు సిస్టమ్ యాక్షన్ల సౌండ్స్ ఆన్/ఆఫ్ చేయండి."
        ),

        // ==================== SECTION 6: CAMERA AND PHOTOS (11/11) ====================
        OppoCatalogEntry(
            id = "s6_open_camera",
            sectionNumber = 6,
            title = "Open Camera",
            teluguTitle = "కెమెరా ఓపెన్",
            keywords = listOf("open camera", "camera app", "launch camera", "కెమెరా", "కెమెరా ఓపెన్"),
            directActionKey = "still_camera",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Opens the device Camera ready for instant capture.",
            teluguInfo = "వెంటనే ఫోటో తీయడానికి కెమెరాను ఓపెన్ చేస్తుంది."
        ),
        OppoCatalogEntry(
            id = "s6_photo_mode",
            sectionNumber = 6,
            title = "Photo Mode",
            teluguTitle = "ఫోటో మోడ్",
            keywords = listOf("photo mode", "take photo tip", "camera photo", "ఫోటో మోడ్"),
            directActionKey = "still_camera",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Opens Camera. Tip: Tap the subject to focus and slide to adjust exposure.",
            teluguInfo = "కెమెరా ఓపెన్ అవుతుంది. టిప్: సబ్జెక్ట్‌పై ట్యాప్ చేసి ఫోకస్ మరియు ఎక్స్‌పోజర్ అడ్జస్ట్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s6_portrait_mode",
            sectionNumber = 6,
            title = "Portrait Mode",
            teluguTitle = "పోర్ట్రెయిట్ మోడ్",
            keywords = listOf("portrait mode", "bokeh", "background blur", "పోర్ట్రెయిట్ మోడ్"),
            directActionKey = "still_camera",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Opens Camera. Tip: Subject focus with background blur; check edges around hair and objects.",
            teluguInfo = "కెమెరా ఓపెన్ అవుతుంది. టిప్: సబ్జెక్ట్ స్పష్టంగా ఉండి బ్యాక్‌గ్రౌండ్ బ్లర్ అవుతుంది; జుట్టు/అంచులను చెక్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s6_night_mode",
            sectionNumber = 6,
            title = "Night Mode",
            teluguTitle = "నైట్ మోడ్",
            keywords = listOf("night mode camera", "night photo", "low light photo", "నైట్ మోడ్ ఫోటో"),
            directActionKey = "still_camera",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Opens Camera. Tip: For low light, hold the phone steady until exposure finishes.",
            teluguInfo = "కెమెరా ఓపెన్ అవుతుంది. టిప్: తక్కువ వెలుతురులో ఫోటో పూర్తయ్యే వరకు ఫోన్‌ను కదల్చకుండా పట్టుకోండి."
        ),
        OppoCatalogEntry(
            id = "s6_panorama_mode",
            sectionNumber = 6,
            title = "Panorama Mode",
            teluguTitle = "పనోరమా మోడ్",
            keywords = listOf("panorama", "panorama mode", "wide photo", "పనోరమా"),
            directActionKey = "still_camera",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Opens Camera. Tip: For wide scenes, move the phone steadily in the direction shown.",
            teluguInfo = "కెమెరా ఓపెన్ అవుతుంది. టిప్: విశాల దృశ్యాల కోసం చూపించిన దిశలో ఫోన్‌ను నెమ్మదిగా కదపండి."
        ),
        OppoCatalogEntry(
            id = "s6_video_mode",
            sectionNumber = 6,
            title = "Video Mode",
            teluguTitle = "వీడియో మోడ్",
            keywords = listOf("video mode", "record video", "video camera", "open video camera", "వీడియో మోడ్", "వీడియో కెమెరా"),
            directActionKey = "video_camera",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Opens Video Camera. Tip: Pick the right resolution and frame rate for your scene.",
            teluguInfo = "వీడియో కెమెరా ఓపెన్ అవుతుంది. టిప్: అవసరానికి తగ్గ రిజల్యూషన్ & ఫ్రేమ్ రేట్ ఎంచుకోండి."
        ),
        OppoCatalogEntry(
            id = "s6_4k_fps",
            sectionNumber = 6,
            title = "4K / Frame Rate",
            teluguTitle = "4K / ఫ్రేమ్ రేట్",
            keywords = listOf("4k", "frame rate", "60fps", "30fps", "video resolution", "4k video", "ఫ్రేమ్ రేట్"),
            directActionKey = "video_camera",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Tip: Use 4K or high FPS only when needed because video files take much more storage.",
            teluguInfo = "టిప్: 4K / హై FPS వీడియోలు ఎక్కువ స్టోరేజ్ తీసుకుంటాయి, అవసరమైనప్పుడే వాడండి."
        ),
        OppoCatalogEntry(
            id = "s6_hdr",
            sectionNumber = 6,
            title = "HDR",
            teluguTitle = "HDR",
            keywords = listOf("hdr", "camera hdr", "high dynamic range"),
            directActionKey = "still_camera",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "HDR balances bright and dark areas. Automatic HDR is the practical default.",
            teluguInfo = "HDR వెలుగు & నీడ భాగాలను సమతుల్యం చేస్తుంది. Auto మోడ్ ఉత్తమమైనది."
        ),
        OppoCatalogEntry(
            id = "s6_grid_lines",
            sectionNumber = 6,
            title = "Grid Lines",
            teluguTitle = "గ్రిడ్ లైన్స్",
            keywords = listOf("grid lines", "camera grid", "composition grid", "rule of thirds", "గ్రిడ్ లైన్స్"),
            directActionKey = "still_camera",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Grid lines help frame subjects and keep horizons straight.",
            teluguInfo = "సబ్జెక్ట్‌ను సరిగ్గా ఫ్రేమ్ చేయడానికి మరియు హారిజోన్ నిటారుగా ఉంచడానికి గ్రిడ్ లైన్స్ సహాయపడతాయి."
        ),
        OppoCatalogEntry(
            id = "s6_front_camera",
            sectionNumber = 6,
            title = "Front Camera",
            teluguTitle = "ఫ్రంట్ కెమెరా / సెల్ఫీ",
            keywords = listOf("front camera", "selfie camera", "selfie", "take selfie", "ఫ్రంట్ కెమెరా", "సెల్ఫీ"),
            directActionKey = "front_camera",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Opens front-facing Camera (50 MP) for selfies and video calls. Adjust beauty, portrait, and ratio.",
            teluguInfo = "సెల్ఫీలు & వీడియో కాల్స్ కోసం ఫ్రంట్ కెమెరా (50 MP) ఓపెన్ అవుతుంది."
        ),
        OppoCatalogEntry(
            id = "s6_storage_backup",
            sectionNumber = 6,
            title = "Storage and Backup",
            teluguTitle = "ఫోటోల స్టోరేజ్ & బ్యాకప్",
            keywords = listOf("photo backup", "photos storage", "gallery backup", "camera storage", "ఫోటో బ్యాకప్", "గ్యాలరీ బ్యాకప్"),
            primaryAction = Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
            directActionKey = "gallery",
            englishInfo = "Review save location and back up important photos to a trusted cloud service or PC.",
            teluguInfo = "ఫోటోల సేవ్ లొకేషన్ చెక్ చేసి, ముఖ్యమైన ఫోటోలను నమ్మదగిన క్లౌడ్ లేదా PC లో బ్యాకప్ చేయండి."
        ),

        // ==================== SECTION 7: APPS AND APP MANAGEMENT (7/7) ====================
        OppoCatalogEntry(
            id = "s7_app_mgmt",
            sectionNumber = 7,
            title = "App Management",
            teluguTitle = "యాప్ మేనేజ్‌మెంట్",
            keywords = listOf("app management", "manage apps", "all apps", "apps settings", "force stop", "clear cache", "యాప్ మేనేజ్‌మెంట్", "యాప్ సెట్టింగ్స్"),
            primaryAction = Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS,
            fallbackAction = Settings.ACTION_APPLICATION_SETTINGS,
            colorOsSearchQuery = "App management",
            englishInfo = "View installed apps, force stop, clear cache, or open storage/uninstall options for any app.",
            teluguInfo = "ఇన్‌స్టాల్ చేసిన యాప్‌లను చూడటం, ఫోర్స్ స్టాప్, క్లియర్ క్యాష్ లేదా అన్‌ఇన్‌స్టాల్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s7_default_apps",
            sectionNumber = 7,
            title = "Default Apps",
            teluguTitle = "డిఫాల్ట్ యాప్స్",
            keywords = listOf("default apps", "default browser", "default phone app", "default launcher", "డిఫాల్ట్ యాప్స్"),
            primaryAction = Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
            colorOsSearchQuery = "Default apps",
            englishInfo = "Set default browser, calling app, messaging app, and link handling.",
            teluguInfo = "డిఫాల్ట్ బ్రౌజర్, కాల్స్, మెసేజ్‌లు మరియు లింక్ ఓపెన్ యాప్‌లను సెట్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s7_app_permissions",
            sectionNumber = 7,
            title = "App Permissions",
            teluguTitle = "యాప్ పర్మిషన్స్",
            keywords = listOf("app permissions", "camera permission", "mic permission", "location permission", "యాప్ పర్మిషన్స్"),
            primaryAction = Settings.ACTION_PRIVACY_SETTINGS,
            colorOsSearchQuery = "App permissions",
            englishInfo = "Manage camera, microphone, location, contacts, and files access per app.",
            teluguInfo = "యాప్-వారీగా కెమెరా, మైక్, లొకేషన్, కాంటాక్ట్స్, ఫైల్స్ పర్మిషన్స్ కంట్రోల్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s7_auto_launch",
            sectionNumber = 7,
            title = "Auto Launch / Background Activity",
            teluguTitle = "ఆటో లాంచ్ / బ్యాక్‌గ్రౌండ్ యాక్టివిటీ",
            keywords = listOf("auto launch", "autolaunch", "background activity", "startup apps", "ఆటో లాంచ్", "బ్యాక్‌గ్రౌండ్ యాక్టివిటీ"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
            colorOsSearchQuery = "Auto launch",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Allow or restrict background startup. Restricting may delay notifications or alarms.",
            teluguInfo = "బ్యాక్‌గ్రౌండ్ స్టార్టప్ నియంత్రించండి. రిస్ట్రిక్ట్ చేస్తే నోటిఫికేషన్లు ఆలస్యం కావచ్చు."
        ),
        OppoCatalogEntry(
            id = "s7_special_access",
            sectionNumber = 7,
            title = "Special App Access",
            teluguTitle = "స్పెషల్ యాప్ యాక్సెస్",
            keywords = listOf(
                "special app access", "display over other apps", "overlay permission", "draw over apps",
                "notification access", "install unknown apps", "unknown sources", "modify system settings",
                "write settings", "unrestricted data", "స్పెషల్ యాప్ యాక్సెస్", "ఓవర్‌లే పర్మిషన్"
            ),
            primaryAction = Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            colorOsSearchQuery = "Special app access",
            directActionKey = "special_access_dispatch",
            englishInfo = "Manage Display over other apps, Notification access, Install unknown apps, Modify system settings, and Unrestricted data.",
            teluguInfo = "ఓవర్‌లే పర్మిషన్, నోటిఫికేషన్ యాక్సెస్, అన్‌నోన్ యాప్స్, సిస్టమ్ సెట్టింగ్స్ మార్పు & అన్‌రిస్ట్రిక్టెడ్ డేటా నిర్వహించండి.",
            safetyWarningEn = "Only grant Special App Access to apps you fully trust.",
            safetyWarningTe = "పూర్తిగా నమ్మే యాప్స్‌కి మాత్రమే స్పెషల్ యాక్సెస్ ఇవ్వండి."
        ),
        OppoCatalogEntry(
            id = "s7_clone_apps",
            sectionNumber = 7,
            title = "Clone Apps",
            teluguTitle = "క్లోన్ యాప్స్ (డ్యూయల్ యాప్)",
            keywords = listOf("clone apps", "app cloner", "dual app", "dual whatsapp", "second app", "క్లోన్ యాప్స్", "డ్యూయల్ యాప్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_APPLICATION_SETTINGS,
            colorOsSearchQuery = "Clone apps",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Create a second instance for a separate account. Not all apps support cloning.",
            teluguInfo = "వేరే అకౌంట్ కోసం యాప్ రెండో కాపీ తయారు చేయండి (అన్ని యాప్స్ సపోర్ట్ చేయవు)."
        ),
        OppoCatalogEntry(
            id = "s7_uninstall_disable",
            sectionNumber = 7,
            title = "Uninstall / Disable",
            teluguTitle = "యాప్ అన్‌ఇన్‌స్టాల్ / డిజేబుల్",
            keywords = listOf("disable app", "uninstall settings", "remove app settings", "అన్‌ఇన్‌స్టాల్ సెట్టింగ్స్", "డిజేబుల్ యాప్"),
            primaryAction = Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS,
            colorOsSearchQuery = "App management",
            englishInfo = "Open app info to uninstall or disable apps.",
            teluguInfo = "యాప్ వివరాలు ఓపెన్ చేసి అన్‌ఇన్‌స్టాల్ లేదా డిజేబుల్ చేయండి.",
            safetyWarningEn = "Do not disable pre-installed system apps unless you understand the effect.",
            safetyWarningTe = "దాని ప్రభావం పూర్తిగా తెలియకుండా సిస్టమ్ యాప్స్ డిజేబుల్ చేయకండి."
        ),

        // ==================== SECTION 8: HOME SCREEN, LOCK SCREEN & PERSONALISATION (8/8) ====================
        OppoCatalogEntry(
            id = "s8_home_layout",
            sectionNumber = 8,
            title = "Home Screen Layout",
            teluguTitle = "హోమ్ స్క్రీన్ లేఅవుట్",
            keywords = listOf("home screen layout", "home layout", "app grid", "home settings", "హోమ్ స్క్రీన్ లేఅవుట్"),
            primaryAction = Settings.ACTION_HOME_SETTINGS,
            fallbackAction = Settings.ACTION_SETTINGS,
            colorOsSearchQuery = "Home screen layout",
            englishInfo = "Customize icon arrangement and number of icons per Home screen page.",
            teluguInfo = "హోమ్ స్క్రీన్ ఐకాన్ల అమరిక & ఒక పేజీలో ఎన్ని ఐకాన్లు ఉండాలో మార్చండి."
        ),
        OppoCatalogEntry(
            id = "s8_icon_style",
            sectionNumber = 8,
            title = "Icon Size and Style",
            teluguTitle = "ఐకాన్ సైజ్ & స్టైల్",
            keywords = listOf("icon size", "icon style", "icons", "custom icons", "ఐకాన్ సైజ్", "ఐకాన్ స్టైల్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_DISPLAY_SETTINGS,
            colorOsSearchQuery = "Icons",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Change app icon shapes, size, and label style.",
            teluguInfo = "యాప్ ఐకాన్ ఆకారం, సైజ్ మరియు స్టైల్ మార్చుకోండి."
        ),
        OppoCatalogEntry(
            id = "s8_wallpaper",
            sectionNumber = 8,
            title = "Wallpaper",
            teluguTitle = "వాల్‌పేపర్",
            keywords = listOf("wallpaper", "change wallpaper", "background photo", "వాల్‌పేపర్"),
            primaryAction = Intent.ACTION_SET_WALLPAPER,
            fallbackAction = Settings.ACTION_DISPLAY_SETTINGS,
            colorOsSearchQuery = "Wallpaper",
            englishInfo = "Choose a photo or built-in image for Home and Lock screens.",
            teluguInfo = "హోమ్ & లాక్ స్క్రీన్ కోసం ఫోటో లేదా బిల్ట్-ఇన్ వాల్‌పేపర్ ఎంచుకోండి."
        ),
        OppoCatalogEntry(
            id = "s8_themes",
            sectionNumber = 8,
            title = "Themes",
            teluguTitle = "థీమ్స్",
            keywords = listOf("themes", "theme store", "phone theme", "థీమ్స్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_DISPLAY_SETTINGS,
            colorOsSearchQuery = "Themes",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Browse visual styles, icon packs, and wallpapers.",
            teluguInfo = "విజువల్ స్టైల్స్, ఐకాన్ ప్యాక్స్ మరియు వాల్‌పేపర్లు మార్చండి."
        ),
        OppoCatalogEntry(
            id = "s8_aod",
            sectionNumber = 8,
            title = "Always-On Display",
            teluguTitle = "ఆల్వేస్-ఆన్ డిస్‌ప్లే (AOD)",
            keywords = listOf("always on display", "always-on display", "aod", "screen off clock", "ఆల్వేస్ ఆన్ డిస్‌ప్లే"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_DISPLAY_SETTINGS,
            colorOsSearchQuery = "Always-On Display",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Shows limited info like clock/alerts when screen is off. Check schedule and battery impact.",
            teluguInfo = "స్క్రీన్ ఆఫ్‌లో ఉన్నా టైమ్/నోటిఫికేషన్లు చూపుతుంది. షెడ్యూల్ & బ్యాటరీ ప్రభావం చెక్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s8_lock_notifs",
            sectionNumber = 8,
            title = "Lock Screen Notifications",
            teluguTitle = "లాక్ స్క్రీన్ నోటిఫికేషన్స్",
            keywords = listOf("lock screen notifications", "hide notifications", "lock notifications", "లాక్ స్క్రీన్ నోటిఫికేషన్స్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_APP_NOTIFICATION_SETTINGS,
            colorOsSearchQuery = "Lock screen notifications",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Choose full, limited, or hidden notification content on the lock screen.",
            teluguInfo = "లాక్ స్క్రీన్‌పై నోటిఫికేషన్లు పూర్తిగా, పరిమితంగా లేదా దాచి ఉంచాలో ఎంచుకోండి."
        ),
        OppoCatalogEntry(
            id = "s8_widgets",
            sectionNumber = 8,
            title = "Widgets",
            teluguTitle = "విడ్జెట్లు",
            keywords = listOf("widgets", "add widget", "home widgets", "clock widget", "weather widget", "విడ్జెట్లు"),
            tier = OppoExecutionTier.OFFLINE_GUIDE_ONLY,
            englishInfo = "Pinch in or long-press an empty spot on the Home screen, tap Widgets, then drag clock or weather panels onto the screen.",
            teluguInfo = "హోమ్ స్క్రీన్‌పై ఖాళీ స్థలంలో లాంగ్-ప్రెస్ చేసి, Widgets నొక్కి క్లాక్/వెదర్ ప్యానెల్స్ యాడ్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s8_fp_animation",
            sectionNumber = 8,
            title = "Fingerprint Animation",
            teluguTitle = "ఫింగర్‌ప్రింట్ యానిమేషన్",
            keywords = listOf("fingerprint animation", "fp animation", "unlock animation", "ఫింగర్‌ప్రింట్ యానిమేషన్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_SECURITY_SETTINGS,
            colorOsSearchQuery = "Fingerprint animation",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Customize the unlock animation around the in-display fingerprint sensor.",
            teluguInfo = "డిస్‌ప్లే ఫింగర్‌ప్రింట్ అన్‌లాక్ యానిమేషన్ స్టైల్ మార్చండి."
        ),

        // ==================== SECTION 9: SMART FEATURES AND CONVENIENCE (8/8) ====================
        OppoCatalogEntry(
            id = "s9_smart_sidebar",
            sectionNumber = 9,
            title = "Smart Sidebar",
            teluguTitle = "స్మార్ట్ సైడ్‌బార్",
            keywords = listOf("smart sidebar", "sidebar", "side bar", "edge panel", "స్మార్ట్ సైడ్‌బార్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_SETTINGS,
            colorOsSearchQuery = "Smart Sidebar",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Quick side panel for favorite apps, screenshot, and screen recording tools.",
            teluguInfo = "ఇష్టమైన యాప్స్, స్క్రీన్‌షాట్ & స్క్రీన్ రికార్డింగ్ షార్ట్‌కట్‌ల కోసం సైడ్ ప్యానెల్."
        ),
        OppoCatalogEntry(
            id = "s9_split_screen",
            sectionNumber = 9,
            title = "Split Screen",
            teluguTitle = "స్ప్లిట్ స్క్రీన్",
            keywords = listOf("split screen", "split view", "two apps", "dual screen", "స్ప్లిట్ స్క్రీన్"),
            directActionKey = "split_screen",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Use two apps side by side. Manual way: open Recent Apps -> app menu -> Split Screen -> pick second app.",
            teluguInfo = "రెండు యాప్‌లను ఒకేసారి వాడండి. మాన్యువల్: Recent Apps -> యాప్ మెనూ -> Split Screen -> రెండో యాప్ ఎంచుకోండి."
        ),
        OppoCatalogEntry(
            id = "s9_floating_window",
            sectionNumber = 9,
            title = "Floating Window",
            teluguTitle = "ఫ్లోటింగ్ విండో / ఫ్లెక్సిబుల్ విండో",
            keywords = listOf("floating window", "flexible window", "mini window", "pop up window", "ఫ్లోటింగ్ విండో"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_SETTINGS,
            colorOsSearchQuery = "Floating window",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Keep an app open in a resizable floating window over other apps.",
            teluguInfo = "ఇతర యాప్‌లపై ఒక యాప్‌ను చిన్న ఫ్లోటింగ్ విండోలో వాడుకోండి."
        ),
        OppoCatalogEntry(
            id = "s9_assistive_ball",
            sectionNumber = 9,
            title = "Assistive Ball",
            teluguTitle = "అసిస్టివ్ బాల్",
            keywords = listOf("assistive ball", "floating ball", "touch ball", "అసిస్టివ్ బాల్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_SETTINGS,
            colorOsSearchQuery = "Assistive ball",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "On-screen floating shortcut button for Back, Home, Recents, or Screenshot.",
            teluguInfo = "బ్యాక్, హోమ్, రీసెంట్స్ లేదా స్క్రీన్‌షాట్ కోసం స్క్రీన్‌పై ఫ్లోటింగ్ బటన్."
        ),
        OppoCatalogEntry(
            id = "s9_gestures",
            sectionNumber = 9,
            title = "Gestures",
            teluguTitle = "జెస్చర్లు & మోషన్స్",
            keywords = listOf("gestures", "motions", "screen-off gestures", "raise to wake", "double tap to wake", "జెస్చర్లు"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_SETTINGS,
            colorOsSearchQuery = "Gestures & motions",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Manage raise to wake, double-tap to wake, and screen-off gestures.",
            teluguInfo = "రైజ్ టు వేక్, డబుల్-ట్యాప్ వేక్ & స్క్రీన్-ఆఫ్ జెస్చర్లు నిర్వహించండి."
        ),
        OppoCatalogEntry(
            id = "s9_screen_recording",
            sectionNumber = 9,
            title = "Screen Recording",
            teluguTitle = "స్క్రీన్ రికార్డింగ్",
            keywords = listOf("screen recording", "screen record", "record screen", "స్క్రీన్ రికార్డింగ్"),
            colorOsSearchQuery = "Screen recording",
            directActionKey = "quick_settings",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Opens Quick Settings / Control Centre for Screen Recording. Check audio and privacy before recording.",
            teluguInfo = "Quick Settings ఓపెన్ అవుతుంది. రికార్డ్ చేసే ముందు ఆడియో & ప్రైవసీ సెట్టింగ్స్ చెక్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s9_one_handed",
            sectionNumber = 9,
            title = "One-Handed Mode",
            teluguTitle = "వన్-హ్యాండెడ్ మోడ్",
            keywords = listOf("one handed mode", "one-handed mode", "one hand", "వన్ హ్యాండెడ్ మోడ్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_SETTINGS,
            colorOsSearchQuery = "One-handed mode",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Lowers the screen temporarily for easier single-hand reach.",
            teluguInfo = "ఒక చేత్తో సులభంగా వాడేందుకు స్క్రీన్‌ను కిందికి జరుపుతుంది."
        ),
        OppoCatalogEntry(
            id = "s9_quick_settings",
            sectionNumber = 9,
            title = "Quick Settings",
            teluguTitle = "క్విక్ సెట్టింగ్స్ / కంట్రోల్ సెంటర్",
            keywords = listOf("quick settings", "control centre", "control center", "edit tiles", "క్విక్ సెట్టింగ్స్", "కంట్రోల్ సెంటర్"),
            directActionKey = "quick_settings",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Swipe down top-right to access Quick Settings. Tap the edit icon to customize tiles.",
            teluguInfo = "పై-కుడి వైపు నుండి స్వైప్ చేసి Quick Settings చూడండి. ఎడిట్ ఐకాన్‌తో టైల్స్ మార్చవచ్చు."
        ),

        // ==================== SECTION 10: GOOGLE SERVICES AND ACCOUNTS (7/7) ====================
        OppoCatalogEntry(
            id = "s10_google_account",
            sectionNumber = 10,
            title = "Google Account",
            teluguTitle = "గూగుల్ అకౌంట్",
            keywords = listOf("google account", "accounts", "sync settings", "manage account", "గూగుల్ అకౌంట్", "అకౌంట్స్"),
            primaryAction = Settings.ACTION_SYNC_SETTINGS,
            colorOsSearchQuery = "Google",
            englishInfo = "Check signed-in Google account, sync, security, and recovery options.",
            teluguInfo = "సైన్-ఇన్ అయిన Google అకౌంట్, సింక్, సెక్యూరిటీ & రికవరీ చెక్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s10_backup",
            sectionNumber = 10,
            title = "Backup",
            teluguTitle = "బ్యాకప్",
            keywords = listOf("backup", "phone backup", "cloud backup", "google backup", "బ్యాకప్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_PRIVACY_SETTINGS,
            colorOsSearchQuery = "Backup",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Back up device data, contacts, and settings. Check Wi-Fi vs mobile data usage.",
            teluguInfo = "ఫోన్ డేటా, కాంటాక్ట్స్ & సెట్టింగ్స్ బ్యాకప్ చేయండి. Wi-Fi / మొబైల్ డేటా చెక్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s10_find_my_device",
            sectionNumber = 10,
            title = "Find My Device (Google)",
            teluguTitle = "ఫైండ్ మై డివైస్ (Google)",
            keywords = listOf("google find my device", "find device setup", "track lost phone"),
            primaryAction = Settings.ACTION_SECURITY_SETTINGS,
            colorOsSearchQuery = "Find My Device",
            englishInfo = "Enable Find My Device before your phone is ever lost.",
            teluguInfo = "ఫోన్ పోకముందే Find My Device ఆన్ చేసి ఉంచండి."
        ),
        OppoCatalogEntry(
            id = "s10_password_manager",
            sectionNumber = 10,
            title = "Google Password Manager",
            teluguTitle = "గూగుల్ పాస్‌వర్డ్ మేనేజర్",
            keywords = listOf("password manager", "saved passwords", "autofill", "passkeys", "పాస్‌వర్డ్ మేనేజర్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_PRIVACY_SETTINGS,
            colorOsSearchQuery = "Password manager",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            isProtectedSecurity = true,
            englishInfo = "View or manage saved passwords and passkeys. Use unique passwords for every site.",
            teluguInfo = "సేవ్ చేసిన పాస్‌వర్డ్‌లు & పాస్‌కీలను చూడండి. ప్రతి సైట్‌కు వేరే బలమైన పాస్‌వర్డ్ వాడండి.",
            safetyWarningEn = "Protect your Google account with a strong password and 2-step verification.",
            safetyWarningTe = "Google అకౌంట్‌కు బలమైన పాస్‌వర్డ్ & 2-Step Verification ఉంచండి."
        ),
        OppoCatalogEntry(
            id = "s10_location",
            sectionNumber = 10,
            title = "Location",
            teluguTitle = "లొకేషన్ (GPS)",
            keywords = listOf("location", "gps", "location settings", "precise location", "లొకేషన్", "జీపీఎస్"),
            primaryAction = Settings.ACTION_LOCATION_SOURCE_SETTINGS,
            colorOsSearchQuery = "Location",
            englishInfo = "Master location toggle plus approximate vs precise access per app.",
            teluguInfo = "మాస్టర్ లొకేషన్ టోగుల్ మరియు యాప్-వారీగా ఖచ్చితమైన/సుమారు లొకేషన్ కంట్రోల్."
        ),
        OppoCatalogEntry(
            id = "s10_play_protect",
            sectionNumber = 10,
            title = "Google Play Protect",
            teluguTitle = "గూగుల్ ప్లే ప్రొటెక్ట్",
            keywords = listOf("google play protect", "play store updates", "app security update"),
            primaryAction = Settings.ACTION_SECURITY_SETTINGS,
            colorOsSearchQuery = "Play Protect",
            directActionKey = "play_store",
            isProtectedSecurity = true,
            englishInfo = "App scanning and regular Play Store updates help keep your device safe.",
            teluguInfo = "యాప్ స్కానింగ్ & ప్లే స్టోర్ అప్‌డేట్స్ ఫోన్‌ను సురక్షితంగా ఉంచుతాయి."
        ),
        OppoCatalogEntry(
            id = "s10_google_assistant",
            sectionNumber = 10,
            title = "Google Assistant",
            teluguTitle = "గూగుల్ అసిస్టెంట్ / వాయిస్ ఇన్‌పుట్",
            keywords = listOf("google assistant", "voice input", "default assistant", "digital assistant", "వాయిస్ ఇన్‌పుట్"),
            primaryAction = Settings.ACTION_VOICE_INPUT_SETTINGS,
            colorOsSearchQuery = "Google Assistant",
            englishInfo = "Configure voice assistant language, region, and default digital assistant.",
            teluguInfo = "వాయిస్ అసిస్టెంట్ భాష, ప్రాంతం మరియు డిఫాల్ట్ అసిస్టెంట్ సెట్ చేయండి."
        ),

        // ==================== SECTION 11: AI FEATURES AND CHATGPT (6/6) ====================
        OppoCatalogEntry(
            id = "s11_builtin_ai",
            sectionNumber = 11,
            title = "Built-in AI Features",
            teluguTitle = "బిల్ట్-ఇన్ AI ఫీచర్లు",
            keywords = listOf("built-in ai", "oppo ai", "coloros ai", "ai features", "ai eraser", "ai summary", "AI ఫీచర్లు"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_SETTINGS,
            colorOsSearchQuery = "AI",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Built-in AI tools in Camera, Photos, Notes, and system apps. Availability varies by version and region.",
            teluguInfo = "కెమెరా, ఫోటోలు, నోట్స్ మరియు సిస్టమ్ యాప్‌లలో AI ఫీచర్లు. వెర్షన్ & ప్రాంతాన్ని బట్టి మారుతాయి."
        ),
        OppoCatalogEntry(
            id = "s11_chatgpt_app",
            sectionNumber = 11,
            title = "ChatGPT App",
            teluguTitle = "ChatGPT యాప్",
            keywords = listOf("chatgpt", "open chatgpt", "chatgpt app", "చాట్‌జీపీటీ"),
            directActionKey = "chatgpt",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Opens ChatGPT if installed. Otherwise install the official app from Play Store and grant only needed permissions.",
            teluguInfo = "ఇన్‌స్టాల్ అయి ఉంటే ChatGPT ఓపెన్ అవుతుంది. లేకపోతే అధికారిక యాప్ మాత్రమే Play Store నుండి ఇన్‌స్టాల్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s11_voice_conv",
            sectionNumber = 11,
            title = "Voice Conversations",
            teluguTitle = "AI వాయిస్ సంభాషణలు",
            keywords = listOf("voice conversation", "chatgpt voice", "ai voice chat"),
            directActionKey = "chatgpt",
            tier = OppoExecutionTier.DIRECT_ACTION,
            englishInfo = "Check microphone permission and privacy before speaking sensitive details aloud.",
            teluguInfo = "ముఖ్యమైన/వ్యక్తిగత వివరాలు మాట్లాడే ముందు మైక్ పర్మిషన్ & ప్రైవసీ చెక్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s11_images_docs",
            sectionNumber = 11,
            title = "Images and Documents",
            teluguTitle = "ఫోటోలు & డాక్యుమెంట్ AI",
            keywords = listOf("explain screenshot", "summarize document", "document ai", "image ai"),
            tier = OppoExecutionTier.OFFLINE_GUIDE_ONLY,
            englishInfo = "Use AI tools to explain screenshots, summarise documents, translate text, or draft messages.",
            teluguInfo = "స్క్రీన్‌షాట్ వివరణ, డాక్యుమెంట్ సారాంశం, అనువాదం & మెసేజ్ డ్రాఫ్టింగ్ కోసం AI వాడవచ్చు."
        ),
        OppoCatalogEntry(
            id = "s11_agent_caps",
            sectionNumber = 11,
            title = "Agent Capabilities",
            teluguTitle = "AI ఏజెంట్ సామర్థ్యాలు",
            keywords = listOf("agent capabilities", "what can ai agent do", "ai limits"),
            tier = OppoExecutionTier.OFFLINE_GUIDE_ONLY,
            englishInfo = "AI agents help with multi-step tasks, tools, and browsing, but CANNOT bypass Android security prompts or change every protected phone setting automatically.",
            teluguInfo = "AI ఏజెంట్లు మల్టీ-స్టెప్ పనులు చేస్తాయి, కానీ Android సెక్యూరిటీ ప్రాంప్ట్‌లను దాటవేయలేవు."
        ),
        OppoCatalogEntry(
            id = "s11_ai_safety",
            sectionNumber = 11,
            title = "AI Safety",
            teluguTitle = "AI భద్రత",
            keywords = listOf("ai safety", "ai privacy", "chatgpt safety", "AI భద్రత"),
            tier = OppoExecutionTier.OFFLINE_GUIDE_ONLY,
            isProtectedSecurity = true,
            englishInfo = "Never share passwords, OTPs, banking PINs, or recovery codes with AI. Review actions before sending messages, paying, or changing account settings.",
            teluguInfo = "పాస్‌వర్డ్‌లు, OTPలు, బ్యాంకింగ్ PINలు లేదా రికవరీ కోడ్లను AI తో షేర్ చేయకండి. మెసేజ్ పంపే ముందు లేదా పేమెంట్ చేసే ముందు చెక్ చేయండి."
        ),

        // ==================== SECTION 12: ADDITIONAL SYSTEM SETTINGS (11/11) ====================
        OppoCatalogEntry(
            id = "s12_about_device",
            sectionNumber = 12,
            title = "About Device",
            teluguTitle = "అబౌట్ డివైస్ (ఫోన్ వివరాలు)",
            keywords = listOf("about device", "about phone", "device info", "model number", "cph2865", "specs", "ఫోన్ వివరాలు", "అబౌట్ ఫోన్"),
            primaryAction = Settings.ACTION_DEVICE_INFO_SETTINGS,
            colorOsSearchQuery = "About device",
            englishInfo = DEVICE_SPECS_EN,
            teluguInfo = DEVICE_SPECS_TE
        ),
        OppoCatalogEntry(
            id = "s12_storage",
            sectionNumber = 12,
            title = "Storage",
            teluguTitle = "స్టోరేజ్",
            keywords = listOf("storage", "internal storage", "free space", "storage settings", "స్టోరేజ్", "మెమరీ"),
            primaryAction = Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
            fallbackAction = Settings.ACTION_MEMORY_CARD_SETTINGS,
            colorOsSearchQuery = "Storage",
            englishInfo = "Review large videos, downloads, and unused apps. Back up files before deleting.",
            teluguInfo = "పెద్ద వీడియోలు, డౌన్‌లోడ్లు & వాడని యాప్స్ చూడండి. డిలీట్ చేసే ముందు బ్యాకప్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s12_ram_expansion",
            sectionNumber = 12,
            title = "RAM Expansion",
            teluguTitle = "RAM ఎక్స్‌పాన్షన్",
            keywords = listOf("ram expansion", "virtual ram", "expand ram", "ram settings", "రామ్ ఎక్స్‌పాన్షన్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_DEVICE_INFO_SETTINGS,
            colorOsSearchQuery = "RAM expansion",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Virtual memory using internal storage (not physical RAM). Does not guarantee faster performance.",
            teluguInfo = "ఇంటర్నల్ స్టోరేజ్ వాడే వర్చువల్ మెమరీ (ఫిజికల్ RAM కాదు). వేగం ఖచ్చితంగా పెరుగుతుందని హామీ లేదు."
        ),
        OppoCatalogEntry(
            id = "s12_software_update",
            sectionNumber = 12,
            title = "Software Update",
            teluguTitle = "సాఫ్ట్‌వేర్ అప్‌డేట్",
            keywords = listOf("software update", "system update", "coloros update", "android update", "సాఫ్ట్‌వేర్ అప్‌డేట్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_DEVICE_INFO_SETTINGS,
            colorOsSearchQuery = "Software update",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Install official updates only with stable internet and sufficient battery.",
            teluguInfo = "స్థిరమైన ఇంటర్నెట్ & సరిపడా బ్యాటరీ ఉన్నప్పుడే అధికారిక అప్‌డేట్స్ ఇన్‌స్టాల్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s12_system_navigation",
            sectionNumber = 12,
            title = "System Navigation",
            teluguTitle = "సిస్టమ్ నావిగేషన్",
            keywords = listOf("system navigation", "navigation buttons", "gesture navigation", "3 buttons", "నావిగేషన్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_SETTINGS,
            colorOsSearchQuery = "System navigation",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Switch between swipe gesture navigation and classic 3-button navigation.",
            teluguInfo = "స్వైప్ జెస్చర్ నావిగేషన్ లేదా 3-బటన్ నావిగేషన్ ఎంచుకోండి."
        ),
        OppoCatalogEntry(
            id = "s12_language_region",
            sectionNumber = 12,
            title = "Language & Region",
            teluguTitle = "భాష, ప్రాంతం, తేదీ & సమయం",
            keywords = listOf("language and region", "language settings", "locale", "region", "date and time", "time zone", "భాష", "తేదీ"),
            primaryAction = Settings.ACTION_LOCALE_SETTINGS,
            fallbackAction = Settings.ACTION_DATE_SETTINGS,
            colorOsSearchQuery = "Language",
            directActionKey = "date_time",
            englishInfo = "Change device language, region, date, time, and regional preferences.",
            teluguInfo = "ఫోన్ భాష, ప్రాంతం, తేదీ, సమయం & రీజినల్ ఫార్మాట్లు మార్చండి."
        ),
        OppoCatalogEntry(
            id = "s12_keyboard",
            sectionNumber = 12,
            title = "Keyboard",
            teluguTitle = "కీబోర్డ్ (Gboard / తెలుగు)",
            keywords = listOf("keyboard", "gboard", "input method", "telugu keyboard", "voice typing", "కీబోర్డ్"),
            primaryAction = Settings.ACTION_INPUT_METHOD_SETTINGS,
            colorOsSearchQuery = "Keyboard",
            englishInfo = "Manage typing languages, autocorrect, voice typing, and Telugu input.",
            teluguInfo = "టైపింగ్ భాషలు, ఆటోకరెక్ట్, వాయిస్ టైపింగ్ & తెలుగు కీబోర్డ్ నిర్వహించండి."
        ),
        OppoCatalogEntry(
            id = "s12_accessibility",
            sectionNumber = 12,
            title = "Accessibility",
            teluguTitle = "యాక్సెసిబిలిటీ & క్యాప్షన్స్",
            keywords = listOf("accessibility", "captions", "magnification", "color correction", "tts settings", "యాక్సెసిబిలిటీ", "క్యాప్షన్స్"),
            primaryAction = Settings.ACTION_ACCESSIBILITY_SETTINGS,
            colorOsSearchQuery = "Accessibility",
            directActionKey = "captions",
            englishInfo = "Magnification, live captions, color correction, text-to-speech, and interaction assistance.",
            teluguInfo = "మాగ్నిఫికేషన్, క్యాప్షన్స్, కలర్ కరెక్షన్, టెక్స్ట్-టు-స్పీచ్ & ఇంటరాక్షన్ సపోర్ట్."
        ),
        OppoCatalogEntry(
            id = "s12_digital_wellbeing",
            sectionNumber = 12,
            title = "Digital Wellbeing",
            teluguTitle = "డిజిటల్ వెల్‌బీయింగ్",
            keywords = listOf("digital wellbeing", "screen time", "app timer", "focus mode", "bedtime mode", "స్క్రీన్ టైమ్", "డిజిటల్ వెల్‌బీయింగ్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_SETTINGS,
            colorOsSearchQuery = "Digital Wellbeing",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Track screen time, set app timers, focus tools, and bedtime mode.",
            teluguInfo = "స్క్రీన్ టైమ్ చూడండి, యాప్ టైమర్లు, ఫోకస్ & బెడ్‌టైమ్ మోడ్ సెట్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s12_parental_controls",
            sectionNumber = 12,
            title = "Parental Controls",
            teluguTitle = "పేరెంటల్ కంట్రోల్స్",
            keywords = listOf("parental controls", "family link", "kids mode", "పేరెంటల్ కంట్రోల్స్"),
            primaryAction = null,
            fallbackAction = Settings.ACTION_SETTINGS,
            colorOsSearchQuery = "Parental controls",
            tier = OppoExecutionTier.COLOROS_SEARCH_FALLBACK,
            englishInfo = "Set up family safety controls with appropriate account and consent.",
            teluguInfo = "సరైన అకౌంట్ & సమ్మతితో కుటుంబ భద్రతా కంట్రోల్స్ సెట్ చేయండి."
        ),
        OppoCatalogEntry(
            id = "s12_developer_options",
            sectionNumber = 12,
            title = "Developer Options",
            teluguTitle = "డెవలపర్ ఆప్షన్స్",
            keywords = listOf("developer options", "usb debugging", "adb settings", "animation scale", "డెవలపర్ ఆప్షన్స్"),
            primaryAction = Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
            colorOsSearchQuery = "Developer options",
            isProtectedSecurity = true,
            englishInfo = "Advanced diagnostic settings for app developers.",
            teluguInfo = "యాప్ డెవలపర్ల కోసం అడ్వాన్స్‌డ్ డయాగ్నాస్టిక్ సెట్టింగ్స్.",
            safetyWarningEn = "Do NOT change USB debugging, animation scales, or background process limits unless you know why.",
            safetyWarningTe = "పూర్తిగా తెలియకుండా USB debugging, యానిమేషన్ స్కేల్స్ లేదా బ్యాక్‌గ్రౌండ్ ప్రాసెస్ లిమిట్లు మార్చకండి."
        )
    )

    fun buildOfflineBrainTopics(): List<OfflineBrainTopic> {
        val coreTopics = listOf(
            OfflineBrainTopic(
                id = "oppo_cph2865_specs",
                title = "OPPO Reno16 5G (CPH2865) Specs",
                category = "OPPO Reno16",
                keywords = listOf(
                    "phone details", "phone specs", "my phone", "cph2865", "reno 16", "reno16",
                    "snapdragon 7 gen 4", "ram entha", "storage entha", "battery entha", "camera mp",
                    "processor", "display size", "software version", "నా ఫోన్ వివరాలు", "ఫోన్ స్పెక్స్", "ఫోన్ డీటెయిల్స్"
                ),
                teluguAnswer = DEVICE_SPECS_TE,
                englishAnswer = DEVICE_SPECS_EN
            ),
            OfflineBrainTopic(
                id = "oppo_open_settings_ways",
                title = "3 Ways to Open Settings",
                category = "OPPO Reno16",
                keywords = listOf("how to open settings", "settings ela open", "open settings methods", "control centre gear", "సెట్టింగ్స్ ఎలా ఓపెన్"),
                teluguAnswer = OPEN_SETTINGS_METHODS_TE,
                englishAnswer = OPEN_SETTINGS_METHODS_EN
            ),
            OfflineBrainTopic(
                id = "oppo_setup_checklist",
                title = "Recommended Setup Checklist (7/7)",
                category = "OPPO Reno16",
                keywords = listOf("setup checklist", "recommended setup", "best settings", "phone setup", "సెటప్ చెక్‌లిస్ట్", "బెస్ట్ సెట్టింగ్స్"),
                teluguAnswer = RECOMMENDED_SETUP_CHECKLIST_TE.joinToString("\n"),
                englishAnswer = RECOMMENDED_SETUP_CHECKLIST_EN.joinToString("\n")
            ),
            OfflineBrainTopic(
                id = "oppo_safety_notes",
                title = "Important Safety Notes (5/5)",
                category = "OPPO Reno16 Safety",
                keywords = listOf(
                    "safety notes", "otp safety", "unknown apk", "factory reset safety", "disable protection",
                    "banking pin", "scam safety", "భద్రతా సూచనలు", "సేఫ్టీ టిప్స్", "ఫ్యాక్టరీ రీసెట్"
                ),
                teluguAnswer = SAFETY_NOTES_TE.joinToString("\n"),
                englishAnswer = SAFETY_NOTES_EN.joinToString("\n")
            ),
            OfflineBrainTopic(
                id = "oppo_screenshot_tutor",
                title = "Step-by-Step Screenshot Tutor",
                category = "OPPO Reno16",
                keywords = listOf("screenshot guide", "step by step", "nerpinchu", "settings tutor", "స్టెప్ బై స్టెప్", "స్క్రీన్‌షాట్ గైడ్"),
                teluguAnswer = SCREENSHOT_TUTOR_TE,
                englishAnswer = SCREENSHOT_TUTOR_EN
            )
        )

        val entryTopics = entries.map { entry ->
            val enText = buildString {
                append("${entry.title}: ${entry.englishInfo}")
                if (entry.usageTipEn.isNotBlank()) append(" Tip: ${entry.usageTipEn}")
                if (entry.safetyWarningEn.isNotBlank()) append(" Safety: ${entry.safetyWarningEn}")
            }
            val teText = buildString {
                append("${entry.teluguTitle}: ${entry.teluguInfo}")
                if (entry.usageTipTe.isNotBlank()) append(" టిప్: ${entry.usageTipTe}")
                if (entry.safetyWarningTe.isNotBlank()) append(" భద్రత: ${entry.safetyWarningTe}")
            }
            OfflineBrainTopic(
                id = "oppo_${entry.id}",
                title = entry.title,
                category = "OPPO Reno16",
                keywords = (entry.keywords + entry.title.lowercase()).distinct(),
                teluguAnswer = teText,
                englishAnswer = enText
            )
        }

        return coreTopics + entryTopics
    }
}
