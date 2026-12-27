package com.example.ai

import android.content.Context
import com.example.data.OfflineAnswerCache
import com.example.model.VoiceLanguage
import java.util.Locale

data class OfflineBrainTopic(
    val id: String,
    val title: String,
    val category: String,
    val keywords: List<String>,
    val teluguAnswer: String,
    val englishAnswer: String
)

data class OfflineBrainReply(
    val text: String,
    val modelLabel: String,
    val matchedTopic: String,
    val fromCache: Boolean
)

/**
 * Always-available Offline Local Knowledge & Fallback Engine for Hasini.
 *
 * Lookup order (zero API limits, zero internet required):
 * 1) User-taught custom offline Q&A facts ([OfflineAnswerCache])
 * 2) Previously cached successful Groq/Gemini answers ([OfflineAnswerCache])
 * 3) Curated Telugu + English + Tanglish local knowledge base (tech, troubleshooting,
 *    citizen/legal guides, business/ledger/Gmail templates, friendly "Sare mama" chat)
 * 4) Smart offline fallback message explaining how Hasini can still help locally.
 */
object OfflineKnowledgeBrain {

    private val baseTopics: List<OfflineBrainTopic> = listOf(
        // --- 1. Friendly "Sare mama" Conversational & Help ---
        OfflineBrainTopic(
            id = "greet_hi",
            title = "Greeting",
            category = "Chat",
            keywords = listOf("hi", "hello", "hey", "namaskaram", "namaste", "హాయ్", "హలో", "నమస్కారం"),
            teluguAnswer = "సరే మామ! ఏం చేయమంటావు? యాప్స్, కాల్స్, అలారం, ఖర్చులు, RTI/సైబర్‌క్రైమ్ టెంప్లేట్స్ లేదా PDF/CSV సేవ్ చేయడం చెప్పు!",
            englishAnswer = "Sare mama! What can I do for you? Ask me to open apps, make calls, set alarms, track expenses, draft templates, or export PDF/CSV!"
        ),
        OfflineBrainTopic(
            id = "greet_howareyou",
            title = "How Are You",
            category = "Chat",
            keywords = listOf("how are you", "ela unnav", "ela unnaru", "em chestunnav", "ఎలా ఉన్నావు", "ఎలా ఉన్నారు", "ఏం చేస్తున్నావు"),
            teluguAnswer = "సూపర్ మామ, రెడీగా ఉన్నాను! ఏం చేయమంటావు?",
            englishAnswer = "Doing great mama, always ready! What do you want to get done?"
        ),
        OfflineBrainTopic(
            id = "greet_thanks",
            title = "Thanks",
            category = "Chat",
            keywords = listOf("thank", "thanks", "dhanyavadalu", "thx", "ధన్యవాదాలు", "థాంక్స్"),
            teluguAnswer = "అరే మామ, థాంక్స్ ఎందుకు? ఎప్పుడైనా పిలువు, నేను రెడీ!",
            englishAnswer = "Anytime mama, no need for thanks! Just call me whenever you need anything."
        ),
        OfflineBrainTopic(
            id = "greet_morning",
            title = "Good Morning",
            category = "Chat",
            keywords = listOf("good morning", "gm", "subhodayam", "శుభోదయం", "గుడ్ మార్నింగ్"),
            teluguAnswer = "శుభోదయం మామ! ఈరోజు నీ ప్లాన్ ఏంటి? అలారం, నోట్స్ లేదా రోజువారీ ఖర్చులు రాసుకోవడానికి చెప్పు.",
            englishAnswer = "Good morning mama! What's the plan today? Tell me if you want to set alarms, check notes, or log daily expenses."
        ),
        OfflineBrainTopic(
            id = "greet_night",
            title = "Good Night",
            category = "Chat",
            keywords = listOf("good night", "gn", "subharatri", "శుభరాత్రి", "గుడ్ నైట్"),
            teluguAnswer = "శుభరాత్రి మామ! బాగా నిద్రపో. ఉదయం అలారం పెట్టమంటే చెప్పు.",
            englishAnswer = "Good night mama! Sleep well. Let me know if you want an alarm set for tomorrow morning."
        ),
        OfflineBrainTopic(
            id = "help_commands",
            title = "Voice Command Cheatsheet",
            category = "Help",
            keywords = listOf("help", "commands", "em cheyagalavu", "what can you do", "guide", "సహాయం", "కమాండ్స్", "ఏం చేయగలవు"),
            teluguAnswer = "సరే మామ, ఇంటర్నెట్ లేకపోయినా నేను ఇవి చేస్తాను:\n• యాప్స్ ఓపెన్ / కాల్ / SMS / అలారం / టైమర్ / ఫ్లాష్‌లైట్\n• టైమ్, డేట్, బ్యాటరీ చెప్పడం & నోట్స్/ఖర్చులు సేవ్\n• RTI, Cybercrime 1930, Consumer Court, Banking Ombudsman డ్రాఫ్ట్స్\n• Gmail సెర్చ్ కోడ్స్, Android/Windows ట్రబుల్‌షూటింగ్\n• 'PDF గా సేవ్ చేయి', 'Excel గా సేవ్ చేయి', 'షేర్ చేయి'\nఆన్‌లైన్ వచ్చాక Groq & Gemini లైవ్ సెర్చ్ కూడా పని చేస్తాయి.",
            englishAnswer = "Sare mama, even offline I can help with:\n• Open apps, calls, SMS, alarms, timers, flashlight, settings\n• Time, date, battery, notes, and daily expense tracking\n• RTI Act 2005, Cybercrime 1930, Consumer Court & RBI Ombudsman templates\n• Gmail search queries, Android/Windows troubleshooting & coding basics\n• 'Save as PDF', 'Export CSV', and 'Share report'\nOnce online, Groq & Gemini handle live web search and multimodal tasks automatically."
        ),

        // --- 2. Core Technology, Programming, Networking & AI Basics ---
        OfflineBrainTopic(
            id = "tech_ai_basics",
            title = "AI & LLM Basics",
            category = "Tech & AI",
            keywords = listOf("what is ai", "llm", "machine learning", "prompt", "gemini", "groq", "artificial intelligence", "ఏఐ", "ఆర్టిఫిషియల్ ఇంటెలిజెన్స్"),
            teluguAnswer = "AI (Artificial Intelligence) అంటే మనుషులలా ఆలోచించే, చదివే, రాసే కంప్యూటర్ సిస్టమ్స్. LLM (Large Language Model) అనేది కోట్ల టెక్స్ట్ డేటాపై ట్రైన్ అయి, నీ ప్రశ్నలకు వెంటనే సహజమైన తెలుగు/ఇంగ్లీష్‌లో సమాధానం ఇస్తుంది.\nమంచి ప్రాంప్ట్ టిప్స్: (1) నీ లక్ష్యం క్లియర్‌గా చెప్పు, (2) ఫార్మాట్ అడుగు (టేబుల్ / పాయింట్లు / లెటర్), (3) కాంటెక్స్ట్ ఇవ్వు (తేదీలు, పేర్లు, ఆధారాలు).",
            englishAnswer = "AI (Artificial Intelligence) lets computers reason, summarize, and generate answers like a smart assistant. An LLM (Large Language Model) predicts helpful text from massive training data.\nQuick prompt tips: (1) State your exact goal, (2) Ask for a clear format (table, bullet list, formal letter), and (3) Include relevant facts, dates, and tone."
        ),
        OfflineBrainTopic(
            id = "tech_rate_limit",
            title = "API Rate Limit (HTTP 429)",
            category = "Tech & AI",
            keywords = listOf("429", "rate limit", "quota", "too many requests", "api error", "రేట్ లిమిట్", "కోటా"),
            teluguAnswer = "HTTP 429 (Rate Limit) అంటే ఒక నిమిషంలో లేదా రోజులో ఉచిత API అభ్యర్థనల పరిమితి పూర్తయింది అని అర్థం.\nపరిష్కారం:\n1. 30–60 సెకన్లు ఆగి మళ్ళీ ప్రయత్నించు.\n2. Groq & Gemini రెండింటికీ వేర్వేరు API కీస్ సెట్టింగ్స్‌లో సేవ్ చేయి — ఒకటి లిమిట్ అయితే రెండోది ఆటోమేటిక్‌గా తీసుకుంటుంది.\n3. రెండూ లిమిట్ అయినా ఈ ఆఫ్‌లైన్ బ్రెయిన్ + క్యాష్ వెంటనే సమాధానం ఇస్తుంది!",
            englishAnswer = "HTTP 429 (Rate Limit) means your free API quota for the minute or day was reached.\nHow to fix:\n1. Wait 30–60 seconds and retry.\n2. Keep both Groq and Gemini API keys configured in Settings so Hasini switches automatically.\n3. If both hit limits or you have no internet, Offline Brain & Cache still answer immediately!"
        ),
        OfflineBrainTopic(
            id = "tech_programming_kotlin",
            title = "Kotlin & Android Coroutines Basics",
            category = "Programming",
            keywords = listOf("kotlin", "coroutine", "coroutines", "dispatcher", "dispatchers.io", "main thread", "android dev", "jetpack compose", "కోట్లిన్"),
            teluguAnswer = "Kotlin Coroutines వల్ల హెవీ పని (API కాల్స్, ఫైల్ రీడ్/రైట్, డేటాబేస్) బ్యాక్‌గ్రౌండ్‌లో జరిగి యాప్ లాగ్ అవ్వకుండా స్మూత్‌గా ఉంటుంది:\n• Dispatchers.IO → నెట్‌వర్క్, ఫైల్స్, డేటాబేస్ కోసం\n• Dispatchers.Default → హెవీ లెక్కింపు, సార్టింగ్ కోసం\n• Dispatchers.Main → UI అప్‌డేట్స్ (Jetpack Compose స్టేట్) కోసం మాత్రమే\nఎప్పుడూ నెట్‌వర్క్ కాల్ Main thread పై చేయొద్దు!",
            englishAnswer = "Kotlin Coroutines keep Android apps smooth by moving heavy work off the UI thread:\n• Dispatchers.IO → Network calls, files, database I/O\n• Dispatchers.Default → CPU-heavy sorting, JSON parsing, math\n• Dispatchers.Main → UI state updates (Jetpack Compose) only\nTip: Wrap blocking calls in withContext(Dispatchers.IO) and never block the Main thread."
        ),
        OfflineBrainTopic(
            id = "tech_programming_git",
            title = "Git Essential Commands",
            category = "Programming",
            keywords = listOf("git", "github", "commit", "push", "pull", "branch", "merge", "గిట్"),
            teluguAnswer = "ముఖ్యమైన Git కమాండ్స్:\n• git status → మార్చిన ఫైల్స్ చూపుతుంది\n• git add . → అన్ని మార్పులను స్టేజ్ చేస్తుంది\n• git commit -m \"message\" → సేవ్ చేస్తుంది\n• git pull origin main → కొత్త కోడ్ డౌన్‌లోడ్ చేస్తుంది\n• git push origin main → GitHub కి అప్‌లోడ్ చేస్తుంది\n• git checkout -b feature-name → కొత్త బ్రాంచ్ క్రియేట్ చేస్తుంది",
            englishAnswer = "Essential Git commands:\n• git status → Check modified files\n• git add . → Stage all changes\n• git commit -m \"message\" → Save snapshot\n• git pull origin main → Fetch & merge latest changes\n• git push origin main → Upload commits to remote\n• git checkout -b feature-name → Create & switch branch"
        ),
        OfflineBrainTopic(
            id = "tech_programming_sql",
            title = "SQL Quick Reference",
            category = "Programming",
            keywords = listOf("sql", "database", "select", "insert", "update", "delete", "join", "sqlite", "room", "డేటాబేస్"),
            teluguAnswer = "SQL ముఖ్యమైన క్వెరీలు:\n• SELECT * FROM table WHERE condition;\n• INSERT INTO table (col1, col2) VALUES (val1, val2);\n• UPDATE table SET col1 = val WHERE id = 1;\n• DELETE FROM table WHERE id = 1;\n• GROUP BY / ORDER BY col DESC LIMIT 10;\nఎప్పుడూ parameterized queries వాడు (SQL injection రాకుండా).",
            englishAnswer = "SQL quick reference:\n• SELECT cols FROM table WHERE cond ORDER BY col DESC LIMIT 10;\n• INSERT INTO table (c1, c2) VALUES (?, ?);\n• UPDATE table SET c1 = ? WHERE id = ?;\n• DELETE FROM table WHERE id = ?;\nAlways use parameterized queries (?) to prevent SQL injection."
        ),
        OfflineBrainTopic(
            id = "tech_programming_api",
            title = "REST API & JSON Basics",
            category = "Programming",
            keywords = listOf("rest api", "json", "http", "get", "post", "status code", "401", "403", "404", "500", "api"),
            teluguAnswer = "REST API ముఖ్య HTTP కోడ్స్:\n• 200 OK → సక్సెస్\n• 400 Bad Request → పంపిన JSON/పారామీటర్ తప్పు\n• 401 Unauthorized → API కీ తప్పు లేదా ఖాళీ\n• 403 Forbidden → అనుమతి లేదు\n• 404 Not Found → URL లేదా మోడల్ పేరు దొరకలేదు\n• 429 Too Many Requests → రేట్ లిమిట్ పూర్తయింది\n• 500/503 → సర్వర్ తాత్కాలిక సమస్య",
            englishAnswer = "Common REST API HTTP status codes:\n• 200 OK → Success\n• 400 Bad Request → Invalid JSON or parameters\n• 401 Unauthorized → Invalid or missing API key\n• 403 Forbidden → Permission denied\n• 404 Not Found → Endpoint or model not found\n• 429 Too Many Requests → Rate limit hit\n• 500/503 → Temporary server issue"
        ),
        OfflineBrainTopic(
            id = "tech_programming_python",
            title = "Python Basics",
            category = "Programming",
            keywords = listOf("python", "pip", "venv", "flask", "script", "పైథాన్"),
            teluguAnswer = "Python స్టార్టర్ టిప్స్:\n• వర్చువల్ env: python -m venv venv\n• యాక్టివేట్ (Windows): venv\\Scripts\\activate\n• ప్యాకేజీలు: pip install requests\n• లిస్ట్ కాంప్రహెన్షన్: nums = [x*2 for x in range(5)]\n• సేఫ్ JSON రీడింగ్: import json; data = json.load(open('file.json', encoding='utf-8'))",
            englishAnswer = "Python starter tips:\n• Virtual env: python -m venv venv\n• Activate (Windows): venv\\Scripts\\activate\n• Install package: pip install requests\n• List comprehension: nums = [x * 2 for x in range(5)]\n• UTF-8 JSON read: json.load(open('file.json', encoding='utf-8'))"
        ),

        // --- 3. Android, Windows & Networking Troubleshooting ---
        OfflineBrainTopic(
            id = "trouble_android",
            title = "Android Slow / Battery / Mic Fix",
            category = "Troubleshooting",
            keywords = listOf("android slow", "phone hang", "phone lag", "battery drain", "storage full", "mic not working", "accessibility", "ఫోన్ స్లో", "హ్యాంగ్", "బ్యాటరీ", "మైక్"),
            teluguAnswer = "Android ఫోన్ స్లో / బ్యాటరీ / మైక్ పరిష్కారాలు:\n1. స్టోరేజ్ కనీసం 15% ఖాళీ ఉంచు (WhatsApp మీడియా & క్యాష్ క్లియర్ చేయి).\n2. Settings → Apps → Hasini → Battery → 'Unrestricted' పెట్టు (బ్యాక్‌గ్రౌండ్ వేక్‌వర్డ్ ఆగకుండా).\n3. మైక్ పని చేయకపోతే App Permissions → Microphone → Allow check చేయి.\n4. Accessibility ఆఫ్ అవుతుంటే Auto-start/Battery optimization ఆఫ్ చేయి.\n5. వారానికి ఒకసారి ఫోన్ Restart చేయి.",
            englishAnswer = "Android troubleshooting checklist:\n1. Keep at least 15% free storage (clear heavy WhatsApp media & app cache).\n2. Set Hasini Battery usage to 'Unrestricted' so background wake-word stays alive.\n3. If mic fails, verify App Info → Permissions → Microphone → Allow while using.\n4. If Accessibility toggles off, disable battery optimization & enable auto-start.\n5. Restart the phone once a week to clear stuck background processes."
        ),
        OfflineBrainTopic(
            id = "trouble_windows",
            title = "Windows Troubleshooting Commands",
            category = "Troubleshooting",
            keywords = listOf("windows", "laptop slow", "pc slow", "bsod", "blue screen", "sfc", "dism", "task manager", "విండోస్", "ల్యాప్‌టాప్ స్లో"),
            teluguAnswer = "Windows స్లో / ఎర్రర్ ఫిక్స్ కమాండ్స్ (CMD as Administrator):\n1. sfc /scannow → పాడైన సిస్టమ్ ఫైల్స్ రిపేర్ చేస్తుంది.\n2. DISM /Online /Cleanup-Image /RestoreHealth → Windows ఇమేజ్ రిపేర్.\n3. Ctrl + Shift + Esc → Task Manager → Startup Apps లో అనవసర యాప్స్ Disable చేయి.\n4. Win + R → temp మరియు %temp% టైప్ చేసి పాత టెంప్ ఫైల్స్ డిలీట్ చేయి.\n5. Disk Cleanup రన్ చేసి C: డ్రైవ్ ఖాళీ చేయి.",
            englishAnswer = "Windows fix commands (Run CMD as Administrator):\n1. sfc /scannow → Repairs corrupted system files.\n2. DISM /Online /Cleanup-Image /RestoreHealth → Repairs Windows image.\n3. Press Ctrl+Shift+Esc → Task Manager → Startup → Disable heavy unused apps.\n4. Press Win+R → open `temp` and `%temp%` → delete safe temporary files.\n5. Keep at least 20 GB free on the C: drive for smooth updates."
        ),
        OfflineBrainTopic(
            id = "trouble_network",
            title = "Wi-Fi / Internet / DNS Troubleshooting",
            category = "Networking",
            keywords = listOf("wifi", "wi-fi", "internet not working", "no internet", "dns", "ipconfig", "network", "ping", "hotspot", "వైఫై", "ఇంటర్నెట్ రావడం లేదు", "నెట్‌వర్క్"),
            teluguAnswer = "నెట్‌వర్క్ / Wi-Fi / DNS సమస్యలకు పరిష్కారం:\n• Android: Airplane Mode 10 సెకన్లు ఆన్ చేసి ఆఫ్ చేయి → Wi-Fi Forget చేసి మళ్ళీ కనెక్ట్ చేయి → Private DNS `dns.google` లేదా `Auto` పెట్టు.\n• Windows (Admin CMD):\n  1) ipconfig /flushdns\n  2) netsh winsock reset\n  3) netsh int ip reset\n  4) ping 8.8.8.8 (ఇంటర్నెట్ కనెక్టివిటీ టెస్ట్)\n• రూటర్‌ను 30 సెకన్లు పవర్ ఆఫ్ చేసి ఆన్ చేయి.",
            englishAnswer = "Wi-Fi, Internet & DNS fix:\n• Android: Toggle Airplane Mode for 10s → Forget & reconnect Wi-Fi → Check Private DNS (Auto or dns.google).\n• Windows (Admin CMD):\n  1) ipconfig /flushdns\n  2) netsh winsock reset\n  3) netsh int ip reset\n  4) ping 8.8.8.8 (checks raw internet connectivity)\n• Power-cycle the router for 30 seconds if all devices are affected."
        ),

        // --- 4. Citizen & Legal Guides (RTI, Cybercrime, Consumer, Banking, Agent, Annexures) ---
        OfflineBrainTopic(
            id = "legal_rti",
            title = "RTI Act 2005 Application Guide",
            category = "Citizen & Legal",
            keywords = listOf("rti", "right to information", "సమాచార హక్కు", "rti act", "2005", "pio", "first appeal"),
            teluguAnswer = "RTI Act 2005 — దరఖాస్తు గైడ్:\n• ఫీజు: సాధారణంగా ₹10 (BPL వారికి ఉచితం). ఆన్‌లైన్ పోర్టల్: rtionline.gov.in\n• గడువు: PIO (Public Information Officer) 30 రోజులలో సమాధానం ఇవ్వాలి (ప్రాణ/స్వేచ్ఛ విషయంలో 48 గంటలు).\n• ఫార్మాట్:\n  To: The Public Information Officer (PIO), [Department Name & Address]\n  Subject: Application under Section 6(1) of RTI Act, 2005\n  1. సమాచారం కావాల్సిన ప్రశ్నలను పాయింట్ల వారీగా రాయి (అభిప్రాయాలు కాదు, రికార్డులు/తేదీలు అడుగు).\n  2. ₹10 IPO/DD/Online రశీదు నంబర్ జత చేయి.\n  3. 30 రోజులలో సమాధానం రాకపోతే Section 19(1) కింద First Appeal (90 రోజులలోపు) పెట్టు.",
            englishAnswer = "RTI Act 2005 — Application Guide:\n• Fee: ₹10 (free for BPL applicants). Central portal: rtionline.gov.in\n• Timeline: PIO must reply within 30 days (48 hours for life/liberty).\n• Structure:\n  To: The Public Information Officer (PIO), [Department Name & Address]\n  Subject: Application under Section 6(1) of the RTI Act, 2005\n  1. List crisp, numbered questions seeking records, dates, certified copies, or action-taken reports.\n  2. Attach ₹10 fee proof (IPO/DD/online receipt).\n  3. No reply in 30 days? File First Appeal under Section 19(1) to the First Appellate Authority."
        ),
        OfflineBrainTopic(
            id = "legal_cybercrime",
            title = "Cybercrime 1930 & Online Fraud Guide",
            category = "Citizen & Legal",
            keywords = listOf("cybercrime", "cyber crime", "1930", "scam", "fraud", "upi fraud", "online fraud", "సైబర్ క్రైమ్", "మోసం", "స్కామ్"),
            teluguAnswer = "Cybercrime 1930 — వెంటనే చేయాల్సిన పనులు:\n1. గోల్డెన్ అవర్: డబ్బు పోయిన వెంటనే 1930 కి కాల్ చేయి లేదా cybercrime.gov.in లో ఫిర్యాదు నమోదు చేయి (డబ్బు ఫ్రీజ్ అయ్యే అవకాశం ఎక్కువ).\n2. ఆధారాలు దాచుకో: UTR / Transaction ID, బ్యాంక్ SMS, స్కామర్ ఫోన్ నంబర్, UPI ID, WhatsApp/కాల్ స్క్రీన్‌షాట్లు.\n3. బ్యాంక్‌లో కంప్లెయింట్: కస్టమర్ కేర్‌కి కాల్ చేసి రిఫరెన్స్ నంబర్ తీసుకో, కార్డ్/UPI తాత్కాలికంగా బ్లాక్ చేయి.\n4. SMS/OTP ఎవరికీ షేర్ చేయవద్దు, అన్యోన్ APK ఇన్‌స్టాల్ చేయవద్దు.\n(ఫైనల్ ఫిర్యాదు సబ్మిట్ చేసే ముందు అన్నీ ఒకసారి చెక్ చేసుకోండి!)",
            englishAnswer = "Cybercrime 1930 — Immediate Action Checklist:\n1. Golden Hour: Call 1930 immediately or file at cybercrime.gov.in to maximize chances of freezing scammed funds.\n2. Preserve Evidence: UTR/Transaction ID, bank debit SMS, scammer phone/UPI ID, WhatsApp chats, call logs, and screenshots.\n3. Notify Your Bank: Lodge a dispute immediately, obtain a complaint reference number, and block compromised cards/UPI.\n4. Do not install remote-access apps or share OTPs.\n(Always review details before final portal submission!)"
        ),
        OfflineBrainTopic(
            id = "legal_consumer_court",
            title = "Consumer Court Complaint Draft Guide",
            category = "Citizen & Legal",
            keywords = listOf("consumer court", "consumer", "edaakhil", "ejagriti", "refund", "defective product", "వినియోగదారుల కోర్టు", "కన్స్యూమర్ కోర్ట్", "రిఫండ్"),
            teluguAnswer = "Consumer Court (e-Jagriti / National Consumer Helpline 1915) గైడ్:\n• మొదట NCH (1915 / consumerhelpline.gov.in) లో గ్రీవెన్స్ నమోదు చేయి.\n• సమస్య పరిష్కారం కాకపోతే జిల్లా వినియోగదారుల కమిషన్ (District Commission) లో కేసు ఫైల్ చేయి.\n• డ్రాఫ్ట్ భాగాలు:\n  1. Title & Parties (Complainant vs Opposite Party)\n  2. Facts in Chronological Order (కొనుగోలు తేదీ, బిల్లు, సమస్య, పంపిన ఈమెయిల్స్)\n  3. Deficiency in Service / Unfair Trade Practice\n  4. Relief Requested (రిఫండ్ + వడ్డీ + పరిహారం + ఖర్చులు)\n  5. Annexures (Annexure-A: Invoice, Annexure-B: Payment Proof, Annexure-C: Emails/Chats, Annexure-D: Legal Notice).",
            englishAnswer = "Consumer Court (NCH 1915 / District Commission) Guide:\n• Step 1: Log a grievance via National Consumer Helpline (1915 / consumerhelpline.gov.in).\n• Step 2: If unresolved, send a written legal/demand notice keeping delivery proof.\n• Step 3: Draft complaint for District Consumer Disputes Redressal Commission:\n  1. Parties (Complainant vs Opposite Party)\n  2. Chronological Facts (purchase date, invoice, defect/delay, correspondence)\n  3. Deficiency in Service / Unfair Trade Practice\n  4. Relief Sought (refund + interest + compensation + litigation cost)\n  5. Annexures (Annexure-A: Invoice, B: Payment Receipt, C: Chats/Emails, D: Notice)."
        ),
        OfflineBrainTopic(
            id = "legal_banking_ombudsman",
            title = "Banking & RBI Ombudsman Complaint",
            category = "Citizen & Legal",
            keywords = listOf("rbi", "ombudsman", "bank complaint", "unauthorized transaction", "bank fraud", "బ్యాంక్ ఫిర్యాదు", "ఆర్బీఐ", "ఒంబుడ్స్‌మన్"),
            teluguAnswer = "బ్యాంక్ ఫిర్యాదు & RBI Ombudsman (cms.rbi.org.in):\n1. మొదట బ్యాంక్ బ్రాంచ్/ఈమెయిల్‌లో లిఖితపూర్వక ఫిర్యాదు చేసి Acknowledgement/Ticket ID తీసుకో.\n2. 30 రోజులలో బ్యాంక్ సమాధానం ఇవ్వకపోతే లేదా సమాధానం సంతృప్తికరంగా లేకపోతే RBI Integrated Ombudsman (`cms.rbi.org.in`, టోల్ ఫ్రీ: 14448) కి ఆన్‌లైన్‌లో ఫిర్యాదు పెట్టు.\n3. జత చేయాల్సినవి: బ్యాంక్ స్టేట్‌మెంట్, UTR, ఫిర్యాదు కాపీ, బ్యాంక్ రిప్లై/30-రోజుల గడువు ఆధారం.\n4. నివేదికను Hasini లో 'PDF గా సేవ్ చేయి' అని చెప్పి A4 PDF గా సిద్ధం చేసుకోవచ్చు.",
            englishAnswer = "Bank Complaint & RBI Ombudsman (`cms.rbi.org.in`, Toll-Free: 14448):\n1. First submit a written complaint to your bank and keep the Ticket/Acknowledgement ID.\n2. If unresolved after 30 days (or reply is unsatisfactory), escalate online to the RBI Integrated Ombudsman Scheme.\n3. Attach bank statement, UTR/transaction proof, copy of initial complaint, and bank response.\n4. You can export your drafted summary straight to A4 PDF using 'Save as PDF'."
        ),
        OfflineBrainTopic(
            id = "legal_agent_complaint",
            title = "Agent / Broker / Middleman Complaint Format",
            category = "Citizen & Legal",
            keywords = listOf("agent complaint", "broker", "middleman", "job fraud", "visa fraud", "ఏజెంట్", "బ్రోకర్", "దళారి", "మోసం ఫిర్యాదు"),
            teluguAnswer = "ఏజెంట్ / బ్రోకర్ / మిడిల్‌మ్యాన్ ఫిర్యాదు ఫార్మాట్:\n• To: Station House Officer (SHO) / Consumer / Labour Authority\n• Subject: Formal Complaint against [Agent Name & Phone] for Cheating / Breach of Trust\n• వివరాలు:\n  1. చెల్లించిన డబ్బు: ₹[Amount], తేదీలు, UTR/క్యాష్ రశీదు\n  2. ఏజెంట్ చేసిన వాగ్దానం vs జరిగిన వాస్తవం\n  3. టైమ్‌లైన్ టేబుల్: Date | Event | Details | Evidence\n  4. ఆధారాలు: Annexure-A (Payment Screenshot), Annexure-B (WhatsApp/Call Recordings Transcript), Annexure-C (Agreement/ID Copy)\n  5. అభ్యర్థన: FIR / విచారణ మరియు ₹[Amount] రిఫండ్.",
            englishAnswer = "Agent / Broker / Middleman Complaint Format:\n• To: Station House Officer (SHO) / Relevant Regulatory Authority\n• Subject: Formal Complaint against [Agent Name & Phone] for Cheating / Non-Delivery\n• Include:\n  1. Exact amount paid (₹), payment dates, UTR/mode of payment\n  2. Promise made vs actual failure/refusal\n  3. Chronological Timeline Table: Date | Event | Details | Source/Evidence\n  4. Annexures: A (Payment proof), B (Chats/call transcript), C (Agreement/ID copy)\n  5. Relief requested: Investigation, registration of complaint, and full refund."
        ),
        OfflineBrainTopic(
            id = "legal_annexures_timeline",
            title = "Timeline & Annexures Index Template",
            category = "Citizen & Legal",
            keywords = listOf("annexure", "annexures", "timeline", "evidence list", "chronological", "అనుబంధాలు", "టైమ్‌లైన్", "సాక్ష్యాలు"),
            teluguAnswer = "సాక్ష్యాల టైమ్‌లైన్ & Annexures ఇండెక్స్ టెంప్లేట్:\n\nటైమ్‌లైన్ టేబుల్:\nDate | Event | Details | Source/Evidence\n[DD-MM-YYYY] | ఒప్పందం / కొనుగోలు | [వివరాలు] | Annexure-A\n[DD-MM-YYYY] | చెల్లింపు | ₹[మొత్తం], UTR | Annexure-B\n[DD-MM-YYYY] | చాట్ / కాల్ | [ముఖ్య అంశం] | Annexure-C\n\nAnnexures ఇండెక్స్:\n• Annexure-A: బిల్లు / ఇన్‌వాయిస్ / అగ్రిమెంట్\n• Annexure-B: బ్యాంక్ స్టేట్‌మెంట్ / UPI స్క్రీన్‌షాట్\n• Annexure-C: WhatsApp చాట్ / ఆడియో ట్రాన్స్‌క్రిప్ట్\n• Annexure-D: పంపిన ఈమెయిల్ / నోటీస్ & రిప్లై\n(PDF/CSV కోసం 'PDF గా సేవ్ చేయి' లేదా 'Excel గా సేవ్ చేయి' అని చెప్పు.)",
            englishAnswer = "Chronological Timeline & Annexures Index Template:\n\nTimeline Table:\nDate | Event | Details | Source/Evidence\n[DD-MM-YYYY] | Agreement / Purchase | [Summary] | Annexure-A\n[DD-MM-YYYY] | Payment | ₹[Amount], UTR | Annexure-B\n[DD-MM-YYYY] | Communication | [Key admission/delay] | Annexure-C\n\nAnnexures Index:\n• Annexure-A: Invoice / Agreement / Offer copy\n• Annexure-B: Bank statement / UPI screenshot\n• Annexure-C: WhatsApp chats / call transcript\n• Annexure-D: Emails / formal notice & delivery proof\n(Say 'Save as PDF' or 'Export CSV' to export your report.)"
        ),

        // --- 5. Business, Marketing, Daily Ledger & Gmail Search Templates ---
        OfflineBrainTopic(
            id = "biz_ledger",
            title = "Daily Income & Expense Ledger Logic",
            category = "Business & Finance",
            keywords = listOf("ledger", "income", "expense", "daily expense", "profit", "loss", "budget", "csv", "excel", "ఆదాయం", "ఖర్చులు", "లాభం", "లెడ్జర్"),
            teluguAnswer = "రోజువారీ ఆదాయం & ఖర్చుల లెడ్జర్ ఫార్ములా:\n• CSV కాలమ్స్: Date,Type(Income/Expense),Category,Description,PaymentMode,Amount\n• నికర బ్యాలెన్స్ (Net) = మొత్తం ఆదాయం − మొత్తం ఖర్చులు\n• లాభ శాతం (%) = (లాభం / మొత్తం ఆదాయం) × 100\n• టిప్: ప్రతీ రోజు రాత్రి 5 నిమిషాలు ఎంట్రీ చెప్పు (ఉదా: 'రెంట్ 5000 ఖర్చు రాసుకో'), ఆపై 'Excel గా సేవ్ చేయి' అని చెబితే UTF-8 BOM CSV Excel లో తెలుగు అక్షరాలతో క్లీన్‌గా ఓపెన్ అవుతుంది!",
            englishAnswer = "Daily Income & Expense Ledger Structure:\n• CSV Columns: Date,Type(Income/Expense),Category,Description,PaymentMode,Amount\n• Net Balance = Total Income − Total Expenses\n• Profit Margin (%) = (Net Profit / Total Income) × 100\n• Tip: Say 'Export CSV' / 'Excel గా సేవ్ చేయి' to generate a UTF-8 BOM CSV that opens cleanly with Telugu & English text in Excel or Google Sheets."
        ),
        OfflineBrainTopic(
            id = "biz_marketing",
            title = "Business & Local Marketing Basics",
            category = "Business & Finance",
            keywords = listOf("business", "marketing", "sales", "customers", "whatsapp business", "promote", "వ్యాపారం", "మార్కెటింగ్", "సేల్స్"),
            teluguAnswer = "లోకల్ బిజినెస్ మార్కెటింగ్ టిప్స్:\n1. Google Business Profile క్లీన్‌గా పెట్టు (ఫోటోలు, టైమింగ్స్, ఫోన్ నంబర్, రివ్యూలు).\n2. WhatsApp Business క్యాటలాగ్ & బ్రాడ్‌కాస్ట్ లిస్టులు వాడు (రోజువారీ ఆఫర్లు పంపడానికి).\n3. కస్టమర్ ఫీడ్‌బ్యాక్ & రెఫరల్ డిస్కౌంట్ ఇవ్వు.\n4. కస్టమర్ ధర పోల్చుకునేలా 3 ప్లాన్స్ (Basic / Popular / Best) చూపించు.\n5. వారం వారం ఆదాయం/ఖర్చుల లెడ్జర్ సమీక్షించి లాభం ఎక్కువ ఉన్న వస్తువులపై ఫోకస్ చేయి.",
            englishAnswer = "Local business & marketing playbook:\n1. Optimize your Google Business Profile (photos, hours, phone, reviews).\n2. Use WhatsApp Business catalog, quick replies, and opt-in broadcast lists.\n3. Collect short customer testimonials and offer simple referral perks.\n4. Present 3 clear tiers (Basic / Popular / Best) to boost conversion.\n5. Review your weekly income/expense ledger to double down on top-margin items."
        ),
        OfflineBrainTopic(
            id = "gmail_search_templates",
            title = "Gmail Search Query Templates",
            category = "Productivity",
            keywords = listOf("gmail", "email search", "search email", "find email", "has:attachment", "from:", "subject:", "ఈమెయిల్", "జీమెయిల్"),
            teluguAnswer = "Gmail అడ్వాన్స్‌డ్ సెర్చ్ క్వెరీలు:\n• పంపినవారి ద్వారా: from:bank@example.com\n• సబ్జెక్ట్ ద్వారా: subject:(invoice OR receipt OR complaint)\n• అటాచ్‌మెంట్ ఉన్నవి: has:attachment filename:pdf\n• తేదీ తర్వాత: after:2025/01/01 before:2026/01/01\n• చదవని ముఖ్యమైనవి: is:unread is:important\n• కాంబినేషన్ ఉదాహరణ: from:hdfcbank subject:statement has:attachment after:2025/06/01",
            englishAnswer = "Gmail advanced search query templates:\n• By sender: from:bank@example.com\n• By subject: subject:(invoice OR receipt OR complaint)\n• With PDF attachment: has:attachment filename:pdf\n• Date range: after:2025/01/01 before:2026/01/01\n• Unread & important: is:unread is:important\n• Combined example: from:hdfcbank subject:statement has:attachment after:2025/06/01"
        )
    )

    private val topics: List<OfflineBrainTopic> =
        baseTopics +
            OfflineTravelFoodKnowledge.topics +
            OfflineTechKnowledge.topics +
            com.example.service.OppoReno16CatalogData.buildOfflineBrainTopics()

    val builtInTopicsCount: Int
        get() = topics.size

    fun listTopicTitles(): List<String> = topics.map { "${it.category}: ${it.title}" }

    fun answerOffline(
        context: Context,
        question: String,
        preferredLanguage: VoiceLanguage,
        agentName: String = "Hasini"
    ): OfflineBrainReply {
        val cleanQ = question.trim()
        val cache = OfflineAnswerCache.getInstance(context)

        // 1) Custom user-taught offline facts & cached previous Groq/Gemini answers
        cache.findBestMatch(cleanQ)?.let { (cachedText, originLabel) ->
            return OfflineBrainReply(
                text = cachedText,
                modelLabel = "Offline Brain · $originLabel",
                matchedTopic = originLabel,
                fromCache = true
            )
        }

        // 2) Built-in structured Telugu + English + Tanglish knowledge base
        val lower = cleanQ.lowercase(Locale.ROOT)
        val matched = findBestTopic(lower)
        if (matched != null) {
            val answer = when (preferredLanguage) {
                VoiceLanguage.TELUGU -> matched.teluguAnswer
                VoiceLanguage.ENGLISH -> matched.englishAnswer
            }
            return OfflineBrainReply(
                text = answer,
                modelLabel = "Offline Brain · ${matched.category}",
                matchedTopic = matched.title,
                fromCache = false
            )
        }

        // 3) Check if it matches one of Hasini's built-in structured workflows (RTI/Complaint/Ledger/etc.)
        val workflowKind = WorkflowPromptTemplates.detectWorkflow(cleanQ)
        if (workflowKind != null) {
            val tpl = WorkflowPromptTemplates.buildQuickTemplate(workflowKind, cleanQ, preferredLanguage)
            return OfflineBrainReply(
                text = tpl,
                modelLabel = "Offline Brain · Template",
                matchedTopic = workflowKind.label,
                fromCache = false
            )
        }

        // 4) Friendly "Sare mama" universal offline fallback
        val name = agentName.trim().ifBlank { "Hasini" }
        val fallback = when (preferredLanguage) {
            VoiceLanguage.TELUGU ->
                "దానికి నా దగ్గర సేవ్ చేసిన సమాధానం లేదు మామ. సెట్టింగ్స్ → 'Offline Brain & Cache' లో నీ స్వంత Q&A యాడ్ చేయవచ్చు. కాల్స్, అలారం, సెట్టింగ్స్, ఖర్చులు లేదా టెంప్లేట్స్ అడుగు!"
            VoiceLanguage.ENGLISH ->
                "I don't have a saved answer for that yet. You can add custom Q&A in Settings → 'Offline Brain & Cache', or ask for calls, alarms, settings, expenses, or templates!"
        }
        return OfflineBrainReply(
            text = fallback,
            modelLabel = "Offline Brain · Fallback",
            matchedTopic = "Offline Helper",
            fromCache = false
        )
    }

    private fun findBestTopic(lowerQuery: String): OfflineBrainTopic? {
        if (lowerQuery.isBlank()) return null
        val normalized = OfflineAnswerCache.normalizeQuery(lowerQuery)
        val queryTokens = OfflineAnswerCache.tokenize(normalized)

        var bestTopic: OfflineBrainTopic? = null
        var bestScore = 0.0

        for (topic in topics) {
            var score = 0.0
            for (kw in topic.keywords) {
                val kwLower = kw.lowercase(Locale.ROOT)
                if (lowerQuery == kwLower) {
                    score = maxOf(score, 10.0)
                } else if (kwLower.length >= 3 && lowerQuery.contains(kwLower)) {
                    score += 3.0 + (kwLower.length.coerceAtMost(20) * 0.1)
                } else {
                    val kwNorm = OfflineAnswerCache.normalizeQuery(kwLower)
                    val kwTokens = OfflineAnswerCache.tokenize(kwNorm)
                    if (kwTokens.isNotEmpty() && queryTokens.isNotEmpty()) {
                        val overlap = queryTokens.intersect(kwTokens).size
                        if (overlap > 0) {
                            score += overlap * 1.4
                        }
                    }
                }
            }
            if (score > bestScore && score >= 2.0) {
                bestScore = score
                bestTopic = topic
            }
        }
        return bestTopic
    }
}
