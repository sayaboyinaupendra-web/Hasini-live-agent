package com.example.ai

/**
 * Curated offline Travel, Transit, Food Delivery & Quick Commerce knowledge base
 * in natural Telugu and English. Works with zero internet and even if the apps are
 * not installed on the device.
 */
object OfflineTravelFoodKnowledge {

    val topics: List<OfflineBrainTopic> = listOf(
        // --- Travel & Transit ---
        OfflineBrainTopic(
            id = "travel_irctc",
            title = "IRCTC Rail Connect, Tatkal & PNR/TDR Guide",
            category = "Travel & Transit",
            keywords = listOf(
                "irctc", "train ticket", "tatkal", "pnr", "tdr", "railway", "139",
                "rail connect", "train booking", "train cancel", "waitlist",
                "రైలు", "ట్రైన్", "ఐఆర్‌సిటిసి", "ఐఆర్సిటిసి", "తత్కాల్", "పీఎన్‌ఆర్", "టికెట్ క్యాన్సిల్"
            ),
            teluguAnswer = "IRCTC Rail Connect — ఆఫ్‌లైన్ గైడ్:\n" +
                "• అధికారిక వెబ్‌సైట్: https://www.irctc.co.in (యాప్ లేకపోయినా బ్రౌజర్‌లో ఓపెన్ అవుతుంది).\n" +
                "• రైల్వే హెల్ప్‌లైన్ / PNR / ఫిర్యాదులు: 139 (SMS/కాల్), RailMadad: railmadad.indianrailways.gov.in\n" +
                "• Tatkal టైమింగ్స్ (ప్రయాణానికి 1 రోజు ముందు):\n" +
                "  - AC క్లాసులు (1A, 2A, 3A, CC, 3E): ఉదయం 10:00 AM\n" +
                "  - Non-AC (SL, 2S): ఉదయం 11:00 AM\n" +
                "• ముఖ్య రూల్స్ & టిప్స్:\n" +
                "  - మాస్టర్ లిస్ట్ (Master List) లో ప్రయాణికుల వివరాలు ముందుగానే సేవ్ చేసుకో, UPI ఆటోపే/QR వాడితే ఫాస్ట్‌గా బుక్ అవుతుంది.\n" +
                "  - PNR కన్ఫర్మ్ కాకపోతే (e-ticket Waitlist) ఆటోమేటిక్‌గా క్యాన్సిల్ అయి 3–5 రోజుల్లో రిఫండ్ వస్తుంది.\n" +
                "  - TDR ఎప్పుడు ఫైల్ చేయాలి? ట్రైన్ 3+ గంటలు ఆలస్యమైనా, AC పనిచేయకపోయినా, లేదా ట్రైన్ మిస్/డైవర్ట్ అయినప్పుడు IRCTC యాప్/సైట్‌లో సమయానికి TDR ఫైల్ చేయి.\n" +
                "  - కన్ఫర్మ్ Tatkal టికెట్ క్యాన్సిల్ చేస్తే సాధారణంగా రిఫండ్ రాదు (ట్రైన్ క్యాన్సిల్/3+ గంటలు డిలే అయితే మాత్రమే వస్తుంది).",
            englishAnswer = "IRCTC Rail Connect — Offline Guide:\n" +
                "• Official URL: https://www.irctc.co.in (works in browser even if the app is uninstalled).\n" +
                "• Railway Helpline / PNR / Complaints: 139 • Portal: railmadad.indianrailways.gov.in\n" +
                "• Tatkal Timings (1 day before journey from originating station):\n" +
                "  - AC classes (1A, 2A, 3A, CC, 3E): 10:00 AM\n" +
                "  - Non-AC (SL, 2S): 11:00 AM\n" +
                "• Key Rules & Tips:\n" +
                "  - Save passenger details in Master List beforehand and pay via UPI for faster checkout.\n" +
                "  - Fully waitlisted e-tickets auto-cancel after chart preparation and refund in 3–5 business days.\n" +
                "  - File TDR promptly if the train is delayed 3+ hours, diverted, AC fails, or passenger couldn't travel due to railway reasons.\n" +
                "  - Confirmed Tatkal tickets have zero refund on normal cancellation."
        ),
        OfflineBrainTopic(
            id = "travel_bus_booking",
            title = "Bus Booking (RedBus, AbhiBus, APSRTC & TSRTC/TGSRTC)",
            category = "Travel & Transit",
            keywords = listOf(
                "redbus", "abhibus", "apsrtc", "tsrtc", "tgsrtc", "bus booking",
                "bus ticket", "bus cancel", "rtc", "rtc helpline",
                "రెడ్‌బస్", "అభిబస్", "బస్ టికెట్", "బస్ బుకింగ్", "ఆర్టీసీ"
            ),
            teluguAnswer = "బస్ బుకింగ్ యాప్స్ — ఆఫ్‌లైన్ గైడ్:\n" +
                "• RedBus: https://www.redbus.in — లైవ్ ట్రాకింగ్, రెస్ట్ స్టాప్ సమాచారం, Primo రేటెడ్ బస్సులు.\n" +
                "• AbhiBus: https://www.abhibus.com — ప్రభుత్వ RTC + ప్రైవేట్ బస్సులు, అప్పుడప్పుడు ఫ్రీ క్యాన్సిలేషన్ కూపన్లు.\n" +
                "• APSRTC: https://www.apsrtconline.in — ఆంధ్రప్రదేశ్ ప్రభుత్వ బస్సులు, తక్కువ సర్వీస్ ఛార్జీ. కస్టమర్ కేర్: 0866-2570005 / 149.\n" +
                "• TGSRTC / TSRTC: https://www.tgsrtcbus.in — తెలంగాణ ప్రభుత్వ బస్సులు. కస్టమర్ కేర్: 040-69440000.\n" +
                "• బుకింగ్ & రిఫండ్ టిప్స్:\n" +
                "  - ప్రైవేట్ బస్ క్యాన్సిల్ చేస్తే బయలుదేరే సమయాన్ని బట్టి స్లాబ్ ఛార్జీ (10%–100%) కట్ అవుతుంది.\n" +
                "  - బస్ రద్దు అయితే లేదా బోర్డింగ్ మిస్/సమస్య వస్తే PNR, SMS స్క్రీన్‌షాట్ దాచుకొని 24 గంటల్లో సపోర్ట్ టికెట్ రైజ్ చేయి.\n" +
                "  - రిఫండ్ సాధారణంగా బ్యాంక్/UPI కి 5–7 పని దినాల్లో, వాలెట్‌కు త్వరగా వస్తుంది.",
            englishAnswer = "Bus Booking Apps — Offline Guide:\n" +
                "• RedBus: https://www.redbus.in — Live tracking, rest-stop ratings, Primo quality buses.\n" +
                "• AbhiBus: https://www.abhibus.com — Good offers across private and RTC buses.\n" +
                "• APSRTC: https://www.apsrtconline.in — Helpline: 0866-2570005 / 149.\n" +
                "• TGSRTC / TSRTC: https://www.tgsrtcbus.in — Helpline: 040-69440000.\n" +
                "• Booking & Refund Tips:\n" +
                "  - Cancellation fees depend on time left before departure (slab-based, often 10%–100% near boarding).\n" +
                "  - Save your ticket PDF/SMS and boarding photos if a bus is delayed, cancelled, or lacks promised amenities.\n" +
                "  - Wallet refunds are quick; bank/UPI refunds take 5–7 business days."
        ),
        OfflineBrainTopic(
            id = "travel_flights_hotels",
            title = "Flights & Hotels (MakeMyTrip, Goibibo, EaseMyTrip, Cleartrip, Ixigo)",
            category = "Travel & Transit",
            keywords = listOf(
                "makemytrip", "mmt", "goibibo", "easemytrip", "cleartrip", "ixigo",
                "flight booking", "hotel booking", "flight cancel", "airfare",
                "ఫ్లైట్", "విమానం", "హోటల్ బుకింగ్", "మేక్ మై ట్రిప్", "గోఐబిబో"
            ),
            teluguAnswer = "ఫ్లైట్స్ & హోటల్స్ బుకింగ్ యాప్స్ — ఆఫ్‌లైన్ గైడ్:\n" +
                "• MakeMyTrip: https://www.makemytrip.com — ఫ్లైట్+హోటల్ కాంబోలు, MMTBlack రివార్డ్స్.\n" +
                "• Goibibo: https://www.goibibo.com — GoCash డిస్కౌంట్లు, హోటల్ ఫ్లెక్సీ బుకింగ్స్.\n" +
                "• EaseMyTrip: https://www.easemytrip.com — తరచూ Zero Convenience Fee కోడ్స్.\n" +
                "• Cleartrip: https://www.cleartrip.com — సింపుల్ UI, Flipkart SuperCoins డీల్స్.\n" +
                "• Ixigo: https://www.ixigo.com — ఫ్లైట్/ట్రైన్ ఫేర్ అలర్ట్స్ & Assured Free Cancellation ప్లాన్స్.\n" +
                "• క్యాన్సిలేషన్ & రిఫండ్ టిప్స్:\n" +
                "  - చెక్‌అవుట్ ముందు 'Convenience Fee' తో కలిపి ఫైనల్ ధర పోల్చి చూడు.\n" +
                "  - DGCA రూల్ ప్రకారం, బుకింగ్ చేసిన 24 గంటల్లోపు (ప్రయాణానికి 7+ రోజుల ముందు) తప్పుగా బుక్ చేసిన ఫ్లైట్ టికెట్‌ను ఫ్రీగా మార్చుకునే/క్యాన్సిల్ చేసే అవకాశం చాలా ఎయిర్‌లైన్స్ ఇస్తాయి.\n" +
                "  - ఎయిర్‌లైన్ ఫ్లైట్ క్యాన్సిల్ చేస్తే పూర్తి రిఫండ్ (లేదా ఉచిత రీషెడ్యూల్) అడిగే హక్కు నీకు ఉంది.\n" +
                "  - రిఫండ్ ఆలస్యమైతే PNR తో AirSewa (airsewa.gov.in) లో ఫిర్యాదు చేయొచ్చు.",
            englishAnswer = "Flights & Hotels — Offline Guide:\n" +
                "• MakeMyTrip: https://www.makemytrip.com — Wide inventory, combo packages.\n" +
                "• Goibibo: https://www.goibibo.com — GoCash deals, flexible hotel stays.\n" +
                "• EaseMyTrip: https://www.easemytrip.com — Frequent zero-convenience-fee promos.\n" +
                "• Cleartrip: https://www.cleartrip.com — Clean booking flow, SuperCoins offers.\n" +
                "• Ixigo: https://www.ixigo.com — Smart fare alerts & Assured free cancellation add-ons.\n" +
                "• Booking & Refund Tips:\n" +
                "  - Always compare final checkout price including convenience fees.\n" +
                "  - Under DGCA norms, many airlines allow free correction/cancellation within 24 hours of booking (if flight is 7+ days away).\n" +
                "  - If the airline cancels, claim a full refund or free reschedule; escalate unresolved delays on AirSewa (airsewa.gov.in)."
        ),
        OfflineBrainTopic(
            id = "travel_cabs_maps",
            title = "Rides & Maps (Uber, Ola, Rapido, Namma Yatri & Offline Maps)",
            category = "Travel & Transit",
            keywords = listOf(
                "uber", "ola", "rapido", "namma yatri", "nammayatri", "cab", "auto booking",
                "bike taxi", "google maps offline", "offline maps", "ride fare",
                "ఉబర్", "ఓలా", "రాపిడో", "నమ్మ యాత్రి", "క్యాబ్", "ఆటో", "ఆఫ్‌లైన్ మ్యాప్స్"
            ),
            teluguAnswer = "క్యాబ్, ఆటో & బైక్ యాప్స్ — ఆఫ్‌లైన్ గైడ్:\n" +
                "• Uber: https://m.uber.com — లైవ్ లొకేషన్ షేర్, SOS సేఫ్టీ బటన్, యాప్‌లో ఫేర్ డిస్ప్యూట్.\n" +
                "• Ola: https://www.olacabs.com — క్యాబ్, ఆటో & బైక్ ఆప్షన్లు, OTP రైడ్ స్టార్ట్.\n" +
                "• Rapido: https://www.rapido.bike — బైక్ ట్యాక్సీ & ఆటోకు తక్కువ ఛార్జీలు.\n" +
                "• Namma Yatri: https://nammayatri.in — జీరో-కమిషన్ డైరెక్ట్ డ్రైవర్ పేమెంట్ (ONDC ఆధారిత).\n" +
                "• సేఫ్టీ & ఫేర్ డిస్ప్యూట్ టిప్స్:\n" +
                "  - ఎప్పుడూ OTP ఇచ్చే ముందు వాహనం నంబర్ ప్లేట్ సరిచూసుకో.\n" +
                "  - డ్రైవర్ ఎక్కువ డబ్బు అడిగితే లేదా రూట్ మార్చితే రైడ్ స్క్రీన్‌షాట్ తీసి యాప్‌లో 'I was charged more' / 'Review my fare' ద్వారా రీఫండ్ రిక్వెస్ట్ పెట్టు.\n" +
                "• Google Maps ఆఫ్‌లైన్ టిప్:\n" +
                "  - ఇంటర్నెట్ ఉన్నప్పుడు Google Maps → ప్రొఫైల్ ఐకాన్ → Offline Maps → Select your own map → డౌన్‌లోడ్ చేయి. అప్పుడు సిగ్నల్ లేకపోయినా టర్న్-బై-టర్న్ నావిగేషన్ పనిచేస్తుంది!",
            englishAnswer = "Rides & Offline Maps — Guide:\n" +
                "• Uber: https://m.uber.com — Trip share, SOS safety button, easy in-app fare review.\n" +
                "• Ola: https://www.olacabs.com — Cabs, autos, OTP verification before start.\n" +
                "• Rapido: https://www.rapido.bike — Fast budget bike taxis & autos.\n" +
                "• Namma Yatri: https://nammayatri.in — Zero-commission direct-to-driver rides (ONDC).\n" +
                "• Safety & Fare Dispute Tips:\n" +
                "  - Match the license plate before sharing your ride OTP.\n" +
                "  - For overcharging or detours, save the trip summary screenshot and file 'Review my fare' immediately in the app.\n" +
                "• Google Maps Offline Tip:\n" +
                "  - While online: Maps → Profile icon → Offline Maps → Select your own map → Download. Turn-by-turn navigation then works with zero mobile data."
        ),

        // --- Food Delivery, Quick Commerce & FSSAI ---
        OfflineBrainTopic(
            id = "food_delivery_apps",
            title = "Food Delivery (Swiggy, Zomato, Domino's, KFC, McDonald's, Magicpin)",
            category = "Food & Grocery",
            keywords = listOf(
                "swiggy", "zomato", "dominos", "domino's", "kfc", "mcdonalds", "mcdonald's",
                "magicpin", "food order", "food delivery", "missing item", "food refund",
                "స్విగ్గీ", "జొమాటో", "డొమినోస్", "ఫుడ్ ఆర్డర్", "ఫుడ్ రిఫండ్"
            ),
            teluguAnswer = "ఫుడ్ డెలివరీ యాప్స్ — ఆఫ్‌లైన్ గైడ్:\n" +
                "• Swiggy: https://www.swiggy.com — Help → Past Orders → Issue with order (చాట్/ఫోటో అప్‌లోడ్).\n" +
                "• Zomato: https://www.zomato.com — Profile → Your Orders → Need Help (ఫోటో ఆధారం అవసరమవుతుంది).\n" +
                "• Domino's: https://www.dominos.co.in — డైరెక్ట్ ఆర్డర్ చేస్తే యాప్ కంటే ధర తక్కువ, 30-min ట్రాకింగ్ & డీల్స్.\n" +
                "• KFC: https://online.kfc.co.in • McDonald's: https://www.mcdonaldsindia.com\n" +
                "• Magicpin: https://magicpin.in — ONDC ద్వారా తరచూ తక్కువ ధర ఫుడ్ డెలివరీ & డైనింగ్ వోచర్లు.\n" +
                "• మిస్సింగ్ / రాంగ్ ఐటెమ్ రిఫండ్ స్టెప్స్:\n" +
                "  1. ప్యాకెట్ ఓపెన్ చేసిన వెంటనే సీల్, బిల్లు & వచ్చిన ఫుడ్ ఫోటో స్పష్టంగా తీయి.\n" +
                "  2. 1–2 గంటల్లోపే యాప్ సపోర్ట్ చాట్‌లో ఆర్డర్ ID + ఫోటో జత చేసి రీఫండ్ అడుగు.\n" +
                "  3. రెస్టారెంట్ ఆర్డర్ కన్ఫర్మ్ చేసిన తర్వాత క్యాన్సిల్ చేస్తే సాధారణంగా 100% క్యాన్సిలేషన్ ఫీజు కట్ అవుతుంది — ఆర్డర్ ముందు చిరునామా & ఐటెమ్స్ చెక్ చేయి.\n" +
                "  4. సపోర్ట్ రెస్పాండ్ అవ్వకపోతే email/social + NCH 1915 లో ఫిర్యాదు చేయొచ్చు.",
            englishAnswer = "Food Delivery Apps — Offline Guide:\n" +
                "• Swiggy: https://www.swiggy.com — Help → Past Orders → Report missing/wrong item.\n" +
                "• Zomato: https://www.zomato.com — Profile → Orders → Need Help (photo proof speeds up refunds).\n" +
                "• Domino's: https://www.dominos.co.in — Often cheaper direct deals than aggregators.\n" +
                "• KFC: https://online.kfc.co.in • McDonald's: https://www.mcdonaldsindia.com\n" +
                "• Magicpin: https://magicpin.in — ONDC food orders & local dining discounts.\n" +
                "• Missing Item & Refund Escalation:\n" +
                "  1. Take clear photos of the sealed bag, printed receipt, and delivered items immediately.\n" +
                "  2. Raise an in-app ticket within 1–2 hours with Order ID + photos.\n" +
                "  3. Note: Cancelling after restaurant acceptance typically incurs up to a 100% fee — double-check address and items before paying.\n" +
                "  4. Unresolved? Escalate with screenshots to National Consumer Helpline (1915)."
        ),
        OfflineBrainTopic(
            id = "food_quick_commerce",
            title = "Grocery & Quick Commerce (Instamart, Blinkit, Zepto, BigBasket, JioMart)",
            category = "Food & Grocery",
            keywords = listOf(
                "instamart", "blinkit", "zepto", "bigbasket", "jiomart",
                "grocery", "quick commerce", "expired item", "damaged grocery",
                "బ్లింకిట్", "జెప్టో", "ఇన్‌స్టామార్ట్", "బిగ్‌బాస్కెట్", "జియోమార్ట్", "కిరాణా"
            ),
            teluguAnswer = "గ్రోసరీ & క్విక్ కామర్స్ యాప్స్ — ఆఫ్‌లైన్ గైడ్:\n" +
                "• Swiggy Instamart: https://www.swiggy.com/instamart — 10–15 నిమిషాల డెలివరీ.\n" +
                "• Blinkit: https://blinkit.com — కూరగాయలు, పాలు, ఎలక్ట్రానిక్స్ & డైలీ నీడ్స్.\n" +
                "• Zepto: https://www.zeptonow.com — వేగవంతమైన డెలివరీ, Zepto Pass ఫ్రీ డెలివరీ ఆఫర్లు.\n" +
                "• BigBasket: https://www.bigbasket.com — బల్క్ మంత్లీ కిరాణా + bbnow ఫాస్ట్ డెలివరీ.\n" +
                "• JioMart: https://www.jiomart.com — రిలయన్స్ డిజిటల్/కిరాణా డీల్స్, మినిమమ్ ధరలు.\n" +
                "• ఎక్స్‌పైరీ / డ్యామేజ్ రిఫండ్ టిప్స్:\n" +
                "  - డెలివరీ రాగానే ప్యాక్ చేసిన తేదీ (Mfg/Exp Date) & సీల్ చెక్ చేయి.\n" +
                "  - పాడైపోయినా లేదా ఎక్స్‌పైరీ అయిపోయినా వెంటనే యాప్‌లో 'Order Help → Quality/Expired Issue' కి వెళ్లి ఎక్స్‌పైరీ డేట్ స్పష్టంగా కనిపించే ఫోటో అప్‌లోడ్ చేయి.\n" +
                "  - వాలెట్ రిఫండ్స్ వెంటనే వస్తాయి; ఒరిజినల్ UPI/బ్యాంక్ రిఫండ్ 3–7 పని దినాల్లో వస్తుంది.",
            englishAnswer = "Grocery & Quick Commerce — Offline Guide:\n" +
                "• Swiggy Instamart: https://www.swiggy.com/instamart — 10–15 min essentials.\n" +
                "• Blinkit: https://blinkit.com — Groceries, dairy, gadgets & home supplies.\n" +
                "• Zepto: https://www.zeptonow.com — Express delivery with pass perks.\n" +
                "• BigBasket: https://www.bigbasket.com — Monthly bulk slots + bbnow fast delivery.\n" +
                "• JioMart: https://www.jiomart.com — Budget groceries & household combos.\n" +
                "• Damaged / Expired Item Refund Tips:\n" +
                "  - Check Mfg/Expiry date and seal immediately on delivery.\n" +
                "  - Upload a sharp photo showing both the barcode/label and expiry date under Order Help.\n" +
                "  - App wallet credits arrive almost instantly; original UPI/card refunds take 3–7 business days."
        ),
        OfflineBrainTopic(
            id = "food_fssai_complaint",
            title = "FSSAI Food Safety Complaint (1800-11-2100 / FoSCoS)",
            category = "Food & Grocery",
            keywords = listOf(
                "fssai", "foscos", "food safety", "food poisoning", "stale food",
                "adulteration", "1800-11-2100", "insect in food", "unhygienic food",
                "ఫుడ్ సేఫ్టీ", "కల్తీ", "పాడైపోయిన ఫుడ్", "ఎఫ్ఎస్ఎస్ఏఐ", "పురుగు"
            ),
            teluguAnswer = "FSSAI ఫుడ్ సేఫ్టీ ఫిర్యాదు (కల్తీ / పాడైన / అపరిశుభ్ర ఫుడ్):\n" +
                "• టోల్-ఫ్రీ హెల్ప్‌లైన్: 1800-11-2100 (Food Safety Connect)\n" +
                "• అధికారిక పోర్టల్ (FoSCoS): https://foscos.fssai.gov.in\n" +
                "• ఫిర్యాదు నమోదు చేసే ముందు సేకరించాల్సిన ఆధారాలు:\n" +
                "  1. బిల్లు / ఇన్‌వాయిస్ / ఆన్‌లైన్ ఆర్డర్ ID స్క్రీన్‌షాట్.\n" +
                "  2. ఫుడ్ ప్యాకెట్‌పై ఉన్న FSSAI లైసెన్స్ నంబర్, బ్యాచ్ నంబర్ & ఎక్స్‌పైరీ డేట్ ఫోటోలు.\n" +
                "  3. కల్తీ / పురుగు / పాడైపోయిన ఆహారం స్పష్టమైన ఫోటోలు & చిన్న వీడియో.\n" +
                "  4. అనారోగ్యం కలిగితే డాక్టర్ ప్రిస్క్రిప్షన్ / మెడికల్ రిపోర్ట్.\n" +
                "• Hasini లో 'ఫుడ్ కంప్లెయింట్ డ్రాఫ్ట్ PDF గా సేవ్ చేయి' అని చెప్తే నీ రిపోర్ట్ A4 PDF గా సిద్ధం అవుతుంది!",
            englishAnswer = "FSSAI Food Safety Complaint (Stale, Adulterated, or Unhygienic Food):\n" +
                "• Toll-Free Helpline: 1800-11-2100 (Food Safety Connect)\n" +
                "• Official Portal (FoSCoS): https://foscos.fssai.gov.in\n" +
                "• Evidence Checklist Before Filing:\n" +
                "  1. Invoice / receipt or Swiggy/Zomato Order ID screenshot.\n" +
                "  2. Clear photos of the FSSAI license number, batch number, and expiry date on packaging.\n" +
                "  3. Sharp photos/short video of the defect, contamination, or foreign object.\n" +
                "  4. Doctor prescription or medical report if food poisoning occurred.\n" +
                "• Tip: Ask Hasini to draft your complaint and export it as an A4 PDF."
        )
    )
}
