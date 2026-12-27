package com.example.ai

/**
 * Next-level offline Technology knowledge base in natural Telugu and English:
 * Android / ColorOS troubleshooting, AI & Edge LLM stack, Cloud/CI-CD,
 * Windows/Networking/Security, and Hardware/Smart Home wattage calculations.
 */
object OfflineTechKnowledge {

    val topics: List<OfflineBrainTopic> = listOf(
        // --- Android & ColorOS / OPPO ---
        OfflineBrainTopic(
            id = "tech_coloros_oppo",
            title = "Android & ColorOS / OPPO Optimization Guide",
            category = "Tech & Android",
            keywords = listOf(
                "coloros", "oppo", "5g drop", "5g issue", "restricted settings",
                "apk install", "sideload", "adb", "developer options", "auto start",
                "battery optimization", "background kill", "oneplus", "realme",
                "ఒప్పో", "కలర్ ఓఎస్", "5g డ్రాప్", "బ్యాటరీ డ్రైన్", "ఏపీకే", "స్టోరేజ్ క్లీనప్"
            ),
            teluguAnswer = "Android & ColorOS / OPPO / Realme ట్రబుల్‌షూటింగ్:\n" +
                "• 5G నెట్‌వర్క్ డ్రాప్స్ ఫిక్స్:\n" +
                "  Settings → Mobile Network → SIM → Preferred network type → '5G/4G/3G/2G Auto' → Smart 5G ఆఫ్ చేసి టెస్ట్ చేయి (బ్యాటరీ సేవ్ కోసం ఆటో-స్విచ్ తగ్గుతుంది) → Airplane Mode 10 సెకన్లు ఆన్/ఆఫ్ చేయి.\n" +
                "• Restricted Settings (Accessibility ఆన్ అవ్వనప్పుడు):\n" +
                "  Settings → Apps → App Management → [యాప్] → పై కుడివైపు 3-డాట్స్ మెనూ → 'Allow restricted settings' నొక్కి PIN ఇవ్వు.\n" +
                "• బ్యాక్‌గ్రౌండ్ కిల్ / బ్యాటరీ డ్రైన్ ఫిక్స్:\n" +
                "  1. App Info → Battery Usage → 'Allow background activity' (Hasini లాంటి వాయిస్ యాప్స్ కోసం).\n" +
                "  2. Recent Apps లో యాప్ కార్డ్‌పై 3-డాట్స్ → Lock పెట్టు.\n" +
                "  3. అనవసర యాప్స్‌కు 'Auto-optimize' పెట్టు.\n" +
                "• APK ఇన్‌స్టాల్ & సేఫ్టీ:\n" +
                "  కేవలం నమ్మకమైన సోర్స్ (GitHub Releases / నీ స్వంత బిల్డ్) మాత్రమే ఇన్‌స్టాల్ చేయి; Settings → Security → Install unknown apps‌లో ఆ ఒక్క యాప్‌కు మాత్రమే పర్మిషన్ ఇవ్వు.\n" +
                "• Developer Options & ADB బేసిక్స్:\n" +
                "  About Device → Version → 'Build number' 7 సార్లు ట్యాప్ చేయి → Developer Options → USB Debugging ఆన్.\n" +
                "  PC కమాండ్స్: `adb devices` • `adb install -r app.apk` • `adb logcat -s Hasini`.",
            englishAnswer = "Android & ColorOS / OPPO / Realme Deep Guide:\n" +
                "• 5G Drops Fix:\n" +
                "  Disable 'Smart 5G' if switching causes call/data stalls → toggle Airplane Mode 10s → reset Network Settings only if drops persist.\n" +
                "• Restricted Settings (Accessibility Blocked):\n" +
                "  Settings → Apps → App Management → [App] → top-right 3-dot menu → 'Allow restricted settings' → confirm PIN.\n" +
                "• Battery Drain & Background Kill Fix:\n" +
                "  1. For essential voice apps: App Info → Battery Usage → Allow background activity + Lock in Recents.\n" +
                "  2. For heavy idle apps: restrict background usage & disable auto-launch.\n" +
                "• Safe APK Install:\n" +
                "  Only sideload verified APKs (your builds / official GitHub releases) and revoke 'Install unknown apps' afterward.\n" +
                "• Developer Options & ADB Basics:\n" +
                "  Tap Build Number 7 times → enable USB Debugging.\n" +
                "  Key commands: `adb devices`, `adb install -r app.apk`, `adb logcat`, `adb shell pm list packages`."
        ),

        // --- AI, Edge LLMs & Inference Stack ---
        OfflineBrainTopic(
            id = "tech_edge_ai_stack",
            title = "Edge AI Stack: MediaPipe, Gemma, Quantization, Groq & Gemini",
            category = "AI & Dev Stack",
            keywords = listOf(
                "mediapipe", "gemma", "gemma 3", "gemma3", "int4", "int8", "quantization",
                "tasks-genai", "on-device llm", "edge ai", "offline llm", "llama", "token",
                "top k", "temperature", "streaming",
                "మీడియాపైప్", "జెమ్మా", "ఆఫ్‌లైన్ ఏఐ", "క్వాంటైజేషన్"
            ),
            teluguAnswer = "AI & Edge LLM స్టాక్ — సులభ గైడ్:\n" +
                "• Quantization (INT4 / INT8): పెద్ద LLM మోడల్‌ను చిన్న సైజులోకి (ఉదా. 1B model ≈ 500–700 MB INT4) మార్చే టెక్నిక్. RAM & బ్యాటరీ తక్కువ వాడుతుంది.\n" +
                "• MediaPipe LLM Inference (`tasks-genai`): `.task` బండిల్ (Gemma 3 1B INT4) ని నేరుగా Android ఫోన్‌లో ఆఫ్‌లైన్‌గా రన్ చేస్తుంది.\n" +
                "• స్పీడ్ సెట్టింగ్స్:\n" +
                "  - `maxTokens = 256` (చిన్న & ఫాస్ట్ వాయిస్ సమాధానాలకు బెస్ట్)\n" +
                "  - `topK = 20`, `temperature = 0.4f` (స్థిరమైన, వేగవంతమైన అవుట్‌పుట్)\n" +
                "  - `generateResponseAsync` + `Dispatchers.IO` + `Mutex` (UI ఫ్రీజ్ అవ్వకుండా స్ట్రీమింగ్)\n" +
                "• Groq vs Gemini vs Local Gemma:\n" +
                "  - Groq: అల్ట్రా-ఫాస్ట్ క్లౌడ్ వాయిస్ రిప్లైలు (LPU స్పీడ్).\n" +
                "  - Gemini API: మల్టీమోడల్ (ఇమేజ్/ఆడియో), లైవ్ గూగుల్ సెర్చ్ & లోతైన విశ్లేషణ.\n" +
                "  - Local Gemma + Offline Brain: ఇంటర్నెట్ లేనప్పుడు & రేట్ లిమిట్ (429) వచ్చినప్పుడు 100% ప్రైవేట్ ఆఫ్‌లైన్ బ్యాకప్!",
            englishAnswer = "AI & Edge LLM Stack — Quick Reference:\n" +
                "• Quantization (INT4 / INT8): Compresses model weights (e.g., Gemma 3 1B INT4 ≈ 500–700 MB) to fit comfortably inside phone RAM with faster inference.\n" +
                "• MediaPipe LLM Inference (`tasks-genai`): Loads `.task` bundles on-device with GPU/CPU backend fallback.\n" +
                "• Fast Voice Tuning:\n" +
                "  - `maxTokens = 256` keeps answers crisp & responsive.\n" +
                "  - `topK = 20`, `temperature = 0.4f` balances accuracy and speed.\n" +
                "  - Always run on `Dispatchers.IO`, cache the `LlmInference` instance, guard with a `Mutex`, and stream via `generateResponseAsync`.\n" +
                "• Provider Strengths:\n" +
                "  - Groq: Lowest latency cloud text/voice.\n" +
                "  - Gemini API: Multimodal (vision/audio), live web grounding & deep reasoning.\n" +
                "  - Local Gemma + Offline Brain: Zero-internet, zero-quota private fallback."
        ),

        // --- Cloud, CI/CD & Modern Dev Stack ---
        OfflineBrainTopic(
            id = "tech_cloud_cicd",
            title = "Cloudflare Workers, GitHub Actions CI/CD & Secrets Safety",
            category = "AI & Dev Stack",
            keywords = listOf(
                "cloudflare", "workers", "github actions", "ci/cd", "cicd", "workflow",
                "yaml", "apk build", "keystore", "secrets", "webhook", "serverless",
                "క్లౌడ్‌ఫ్లేర్", "గిట్‌హబ్ యాక్షన్స్", "వర్కర్స్"
            ),
            teluguAnswer = "Cloudflare Workers & GitHub Actions CI/CD గైడ్:\n" +
                "• Cloudflare Workers:\n" +
                "  - సర్వర్‌లెస్ ఎడ్జ్ API — 0ms కోల్డ్ స్టార్ట్‌తో వేగంగా రెస్పాండ్ అవుతుంది.\n" +
                "  - API కీస్‌ను `wrangler secret put API_KEY` ద్వారా స్టోర్ చేయి (కోడ్‌లో ఎప్పుడూ హార్డ్‌కోడ్ చేయొద్దు).\n" +
                "  - CORS హెడర్లు & రేట్ లిమిటింగ్ జత చేసి సురక్షిత ప్రాక్సీ API తయారు చేయొచ్చు.\n" +
                "• GitHub Actions (Android APK CI/CD):\n" +
                "  - `.github/workflows/android.yml` ఫైల్‌లో `on: push` సెట్ చేయి.\n" +
                "  - స్టెప్స్: `actions/checkout` → `actions/setup-java` (JDK 17/21) → `./gradlew assembleDebug` → `actions/upload-artifact`.\n" +
                "  - రిలీజ్ కీస్టోర్ (`.jks`) పాస్‌వర్డ్‌లను GitHub Repository Secrets లో Base64 గా సేవ్ చేయి — Git లో కీస్టోర్ కమిట్ చేయొద్దు!",
            englishAnswer = "Cloudflare Workers & GitHub Actions CI/CD Guide:\n" +
                "• Cloudflare Workers:\n" +
                "  - Edge serverless JavaScript/TypeScript functions with near-zero cold starts.\n" +
                "  - Store secrets safely via `wrangler secret put MY_KEY` — never hardcode API keys in source.\n" +
                "  - Ideal as a thin API proxy with caching, CORS headers, and request validation.\n" +
                "• GitHub Actions (Android CI/CD):\n" +
                "  - Workflow at `.github/workflows/build.yml`: checkout → setup-java (17/21) → Gradle cache → `./gradlew assembleDebug` → upload APK artifact.\n" +
                "  - Keep release `.jks` keystore and passwords strictly inside GitHub Secrets (Base64 encoded), never committed to Git."
        ),

        // --- Security, Phishing & Fraud Prevention ---
        OfflineBrainTopic(
            id = "tech_security_phishing",
            title = "IP/VPN, Phishing, OTP/UPI Fraud Prevention & 1930 Workflow",
            category = "Security & Networking",
            keywords = listOf(
                "vpn", "ip address", "phishing", "scam link", "fake apk", "otp fraud",
                "digital arrest", "screen share", "anydesk", "teamviewer", "2fa", "mfa",
                "ఫిషింగ్", "స్కామ్ లింక్", "ఓటీపీ మోసం", "వీపీఎన్", "డిజిటల్ అరెస్ట్"
            ),
            teluguAnswer = "సైబర్ సెక్యూరిటీ, VPN & స్కామ్ ప్రివెన్షన్ గైడ్:\n" +
                "• IP vs VPN బేసిక్స్:\n" +
                "  - IP అడ్రస్ నీ నెట్‌వర్క్ గుర్తింపు. పబ్లిక్ Wi-Fi (రైల్వే/కేఫ్) లో VPN వాడితే ట్రాఫిక్ ఎన్‌క్రిప్ట్ అవుతుంది.\n" +
                "  - 'Free VPN' యాప్స్ డేటా ట్రాక్ చేసే ప్రమాదం ఉంది — నమ్మకమైన/ఓపెన్ సోర్స్ VPN మాత్రమే వాడు.\n" +
                "• ఫిషింగ్ & నకిలీ APK గుర్తింపు:\n" +
                "  - బ్యాంక్ KYC / కరెంట్ బిల్లు / కొరియర్ / పోలీస్ 'డిజిటల్ అరెస్ట్' పేరుతో వచ్చే SMS/WhatsApp APK ఫైల్స్ ఎప్పుడూ ఓపెన్ చేయొద్దు.\n" +
                "  - URL స్పెల్లింగ్ జాగ్రత్తగా చూడు (ఉదా: `sbi-kyc-update.xyz` నకిలీ, `onlinesbi.sbi` అసలైనది).\n" +
                "• OTP / UPI ఫ్రాడ్ రూల్:\n" +
                "  - డబ్బు **రావడానికి** ఎప్పుడూ UPI PIN లేదా OTP అవసరం లేదు!\n" +
                "  - AnyDesk / TeamViewer / QuickSupport లాంటి స్క్రీన్ షేరింగ్ యాప్స్ అపరిచితులు చెప్తే ఇన్‌స్టాల్ చేయొద్దు.\n" +
                "  - మోసం జరిగితే వెంటనే 1930 కి కాల్ + https://cybercrime.gov.in + బ్యాంక్ ఛార్జ్‌బ్యాక్ టికెట్ నమోదు చేయి.",
            englishAnswer = "Cyber Security, VPN & Scam Prevention Guide:\n" +
                "• IP vs VPN:\n" +
                "  - Your IP identifies your network route. A trusted VPN encrypts traffic on public Wi-Fi (airports, cafés, hotels).\n" +
                "  - Avoid sketchy 'free VPN' apps that log browsing data.\n" +
                "• Spotting Phishing & Fake APKs:\n" +
                "  - Never install `.apk` files sent via WhatsApp/SMS claiming KYC expiry, electricity disconnection, courier hold, or 'digital arrest'.\n" +
                "  - Verify exact root domain before entering credentials or enabling 2FA/Passkeys.\n" +
                "• Golden OTP/UPI Rules:\n" +
                "  - You NEVER need to enter a UPI PIN or OTP to *receive* money.\n" +
                "  - Never install AnyDesk/TeamViewer for unknown callers.\n" +
                "  - If scammed: immediately call 1930, file at https://cybercrime.gov.in, and lock cards/UPI with your bank."
        ),

        // --- Hardware, Smart Home & Electricity Math ---
        OfflineBrainTopic(
            id = "tech_smart_home_power",
            title = "Electricity Wattage / kWh Bill Calculator, Fast Charging & SSD/RAM Upgrades",
            category = "Hardware & Smart Home",
            keywords = listOf(
                "wattage", "kwh", "electricity bill", "unit calculation", "smart plug",
                "ac power", "1.5 ton ac", "inverter ac", "fast charging", "usb pd",
                "pps", "supervooc", "nvme", "ssd", "ddr4", "ddr5", "ram upgrade",
                "కరెంట్ బిల్లు", "వాటేజ్", "స్మార్ట్ ప్లగ్", "ఏసీ బిల్లు", "ఫాస్ట్ ఛార్జింగ్", "ఎస్ఎస్డి", "రామ్"
            ),
            teluguAnswer = "హార్డ్‌వేర్, స్మార్ట్ ప్లగ్ & కరెంట్ బిల్లు ఫార్ములాలు:\n" +
                "• కరెంట్ యూనిట్ (kWh) ఫార్ములా:\n" +
                "  `Units (kWh) = (Watts × Hours) ÷ 1000`\n" +
                "  `రోజు బిల్లు = Units × Unit Rate (ఉదా. ₹7)`\n" +
                "• సాధారణ ఉపకరణాల అంచనా:\n" +
                "  - 1.5 Ton Inverter AC (~900–1300W సగటు): 8 గంటలకు ≈ 7–10 యూనిట్లు/రోజు (24–26°C లో వాడితే బిల్లు తగ్గుతుంది).\n" +
                "  - గీజర్ (2000W): 30 నిమిషాలు ≈ 1 యూనిట్.\n" +
                "  - సీలింగ్ ఫ్యాన్ BLDC (~28W): 10 గంటలకు ≈ 0.28 యూనిట్లు (సాధారణ ఫ్యాన్ 75W కంటే 60% సేవ్).\n" +
                "  - ఫ్రిజ్ (150–250L): రోజుకు ≈ 0.8–1.5 యూనిట్లు.\n" +
                "• ఫాస్ట్ ఛార్జింగ్ (USB-PD / PPS / SuperVOOC):\n" +
                "  - OPPO/OnePlus/Realme SuperVOOC కి ఒరిజినల్ కేబుల్ + అడాప్టర్ వాడితేనే పూర్తి వాటేజ్ వస్తుంది.\n" +
                "  - USB-PD PPS (Programmable Power Supply) ల్యాప్‌టాప్స్ & Samsung/Pixel ఫోన్లకు తక్కువ వేడితో ఫాస్ట్ ఛార్జ్ ఇస్తుంది.\n" +
                "• SSD / RAM అప్‌గ్రేడ్ టిప్:\n" +
                "  - పాత HDD → SATA SSD (5x ఫాస్ట్) లేదా NVMe M.2 SSD (10–30x ఫాస్ట్).\n" +
                "  - Dual-Channel RAM (ఉదా. 2×8GB = 16GB) ఒకే 16GB స్టిక్ కంటే మంచి స్పీడ్ ఇస్తుంది (DDR4 స్లాట్‌లో DDR5 సరిపోదు — ముందు చెక్ చేయి).",
            englishAnswer = "Smart Home Power Math, Fast Charging & PC Upgrades:\n" +
                "• Electricity Unit (kWh) Formula:\n" +
                "  `Units (kWh) = (Watts × Hours) ÷ 1000`\n" +
                "  `Cost = Units × Tariff Rate (e.g., ₹7/unit)`\n" +
                "  (Use a 16A energy-monitoring smart plug for ACs/geysers to measure real wattage.)\n" +
                "• Typical Daily Estimates:\n" +
                "  - 1.5 Ton Inverter AC (~900–1300W avg): ~7–10 units per 8 hrs (set 24–26°C to save heavily).\n" +
                "  - Geyser (2000W): ~1 unit per 30 min.\n" +
                "  - BLDC Fan (~28W): ~0.28 units per 10 hrs (~60% savings over 75W coil fans).\n" +
                "  - Fridge (150–250L): ~0.8–1.5 units/day.\n" +
                "• Fast Charging Specs:\n" +
                "  - USB-PD + PPS dynamically adjusts voltage for cooler, efficient charging on laptops, Pixels & Galaxy phones.\n" +
                "  - SuperVOOC / Dart uses proprietary high-current cables — third-party cables drop back to slow charging.\n" +
                "• SSD & RAM Upgrade Tips:\n" +
                "  - HDD → SATA SSD (~5× faster boot) or NVMe M.2 (~10–30× faster).\n" +
                "  - Matched dual-channel RAM (2×8GB) beats single-stick (1×16GB). Verify DDR4 vs DDR5 slot compatibility first."
        )
    )
}
