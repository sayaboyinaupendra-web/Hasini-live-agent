package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

data class InstalledAppInfo(
    val label: String,
    val packageName: String,
    val isSensitive: Boolean
)

/**
 * Dynamically scans all launchable installed apps using PackageManager (QUERY_ALL_PACKAGES)
 * and resolves spoken app queries across English, Telugu, Hindi, and common shorthand aliases.
 */
object InstalledAppsRepository {
    private const val TAG = "InstalledAppsRepo"

    @Volatile
    private var cachedApps: List<InstalledAppInfo> = emptyList()

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var packageReceiver: BroadcastReceiver? = null

    fun registerPackageReceiver(context: Context) {
        if (packageReceiver != null) return
        val appCtx = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                if (action == Intent.ACTION_PACKAGE_ADDED ||
                    action == Intent.ACTION_PACKAGE_REMOVED ||
                    action == Intent.ACTION_PACKAGE_REPLACED
                ) {
                    val pkg = intent.data?.schemeSpecificPart.orEmpty()
                    Log.i(TAG, "Package event $action for $pkg — refreshing app registry on IO")
                    repoScope.launch {
                        scanInstalledApps(appCtx, forceRefresh = true)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        runCatching {
            ContextCompat.registerReceiver(appCtx, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            packageReceiver = receiver
            Log.i(TAG, "Registered live package registry BroadcastReceiver")
        }.onFailure { e ->
            Log.w(TAG, "Failed to register package BroadcastReceiver", e)
        }
        repoScope.launch { scanInstalledApps(appCtx, forceRefresh = true) }
    }

    fun unregisterPackageReceiver(context: Context) {
        val receiver = packageReceiver ?: return
        runCatching { context.applicationContext.unregisterReceiver(receiver) }
        packageReceiver = null
    }

    sealed interface AppResolveOutcome {
        data class ExactMatch(val app: InstalledAppInfo) : AppResolveOutcome
        data class Ambiguous(val candidates: List<InstalledAppInfo>) : AppResolveOutcome
        data object NotFound : AppResolveOutcome
    }

    /**
     * Exact spoken alias -> prioritized exact package names (English + Telugu only).
     * Never falls back to loose substring matching so opening an app never launches the wrong one.
     */
    private val EXACT_ALIAS_TO_PACKAGES: Map<String, List<String>> = mapOf(
        // WhatsApp
        "wa" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "whats app" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "వాట్సాప్" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "వాట్సప్" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        // YouTube
        "yt" to listOf("com.google.android.youtube"),
        "youtube" to listOf("com.google.android.youtube"),
        "you tube" to listOf("com.google.android.youtube"),
        "యూట్యూబ్" to listOf("com.google.android.youtube"),
        // Rapido
        "rapido" to listOf("com.rapido.passenger"),
        "రాపిడో" to listOf("com.rapido.passenger"),
        "ర్యాపిడో" to listOf("com.rapido.passenger"),
        // Swiggy
        "swiggy" to listOf("in.swiggy.android"),
        "స్విగ్గీ" to listOf("in.swiggy.android"),
        "స్విగ్గి" to listOf("in.swiggy.android"),
        // Zomato
        "zomato" to listOf("com.application.zomato"),
        "జొమాటో" to listOf("com.application.zomato"),
        "జోమాటో" to listOf("com.application.zomato"),
        // PhonePe
        "phonepe" to listOf("com.phonepe.app"),
        "phone pe" to listOf("com.phonepe.app"),
        "ఫోన్‌పే" to listOf("com.phonepe.app"),
        "ఫోన్పే" to listOf("com.phonepe.app"),
        "ఫోన్ పే" to listOf("com.phonepe.app"),
        // GPay
        "gpay" to listOf("com.google.android.apps.nbu.paisa.user"),
        "g pay" to listOf("com.google.android.apps.nbu.paisa.user"),
        "google pay" to listOf("com.google.android.apps.nbu.paisa.user"),
        "googlepay" to listOf("com.google.android.apps.nbu.paisa.user"),
        "జీపే" to listOf("com.google.android.apps.nbu.paisa.user"),
        "గూగుల్ పే" to listOf("com.google.android.apps.nbu.paisa.user"),
        // Paytm
        "paytm" to listOf("net.one97.paytm"),
        "pay tm" to listOf("net.one97.paytm"),
        "పేటీఎం" to listOf("net.one97.paytm"),
        "పేటిఎం" to listOf("net.one97.paytm"),
        // Google Maps
        "maps" to listOf("com.google.android.apps.maps"),
        "google maps" to listOf("com.google.android.apps.maps"),
        "googlemaps" to listOf("com.google.android.apps.maps"),
        "map" to listOf("com.google.android.apps.maps"),
        "మ్యాప్స్" to listOf("com.google.android.apps.maps"),
        "గూగుల్ మ్యాప్స్" to listOf("com.google.android.apps.maps"),
        // Chrome
        "chrome" to listOf("com.android.chrome"),
        "google chrome" to listOf("com.android.chrome"),
        "క్రోమ్" to listOf("com.android.chrome"),
        // Calculator
        "calculator" to listOf(
            "com.google.android.calculator",
            "com.android.calculator2",
            "com.sec.android.app.popupcalculator",
            "com.miui.calculator",
            "com.oneplus.calculator",
            "com.coloros.calculator",
            "com.vivo.calculator"
        ),
        "calc" to listOf(
            "com.google.android.calculator",
            "com.android.calculator2",
            "com.sec.android.app.popupcalculator",
            "com.miui.calculator",
            "com.oneplus.calculator",
            "com.coloros.calculator",
            "com.vivo.calculator"
        ),
        "కాలిక్యులేటర్" to listOf(
            "com.google.android.calculator",
            "com.android.calculator2",
            "com.sec.android.app.popupcalculator",
            "com.miui.calculator",
            "com.oneplus.calculator",
            "com.coloros.calculator",
            "com.vivo.calculator"
        ),
        // Clock
        "clock" to listOf(
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.sec.android.app.clockpackage",
            "com.oneplus.deskclock",
            "com.coloros.alarmclock",
            "com.vivo.alarmclock"
        ),
        "alarms" to listOf(
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.sec.android.app.clockpackage",
            "com.oneplus.deskclock",
            "com.coloros.alarmclock",
            "com.vivo.alarmclock"
        ),
        "క్లాక్" to listOf(
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.sec.android.app.clockpackage",
            "com.oneplus.deskclock",
            "com.coloros.alarmclock",
            "com.vivo.alarmclock"
        ),
        "గడియారం" to listOf(
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.sec.android.app.clockpackage",
            "com.oneplus.deskclock",
            "com.coloros.alarmclock",
            "com.vivo.alarmclock"
        ),
        // Other common exact apps
        "insta" to listOf("com.instagram.android"),
        "instagram" to listOf("com.instagram.android"),
        "ఇన్‌స్టా" to listOf("com.instagram.android"),
        "ఇన్‌స్టాగ్రామ్" to listOf("com.instagram.android"),
        "fb" to listOf("com.facebook.katana"),
        "facebook" to listOf("com.facebook.katana"),
        "face book" to listOf("com.facebook.katana"),
        "ఫేస్‌బుక్" to listOf("com.facebook.katana"),
        "ఫేస్బుక్" to listOf("com.facebook.katana"),
        "tg" to listOf("org.telegram.messenger"),
        "telegram" to listOf("org.telegram.messenger"),
        "టెలిగ్రామ్" to listOf("org.telegram.messenger"),
        "gmail" to listOf("com.google.android.gm"),
        "email" to listOf("com.google.android.gm"),
        "mail" to listOf("com.google.android.gm"),
        "జీమెయిల్" to listOf("com.google.android.gm"),
        "ఈమెయిల్" to listOf("com.google.android.gm"),
        "మెయిల్" to listOf("com.google.android.gm"),
        "spotify" to listOf("com.spotify.music"),
        "amazon" to listOf("in.amazon.mShop.android.shopping", "com.amazon.mShop.android.shopping"),
        "అమెజాన్" to listOf("in.amazon.mShop.android.shopping", "com.amazon.mShop.android.shopping"),
        "flipkart" to listOf("com.flipkart.android"),
        "ఫ్లిప్‌కార్ట్" to listOf("com.flipkart.android"),
        "ఫ్లిప్కార్ట్" to listOf("com.flipkart.android"),
        "gemini" to listOf("com.google.android.apps.bard"),
        "జెమిని" to listOf("com.google.android.apps.bard"),
        "chatgpt" to listOf("com.openai.chatgpt"),
        "chat gpt" to listOf("com.openai.chatgpt"),
        "చాట్‌జీపీటీ" to listOf("com.openai.chatgpt"),
        "చాట్ జీపీటీ" to listOf("com.openai.chatgpt"),
        "meta ai" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "మెటా ఏఐ" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "uber" to listOf("com.ubercab"),
        "ola" to listOf("com.olacabs.customer"),
        "hdfc" to listOf("com.snapwork.hdfc"),
        "sbi" to listOf("com.sbi.lotusintouch", "com.sbi.SBIFreedomPlus"),
        "yono" to listOf("com.sbi.lotusintouch"),
        "icici" to listOf("com.csam.icici.bank.imobile"),
        "axis" to listOf("com.axis.mobile"),
        "kotak" to listOf("com.msf.kbank.mobile"),
        "cred" to listOf("com.dreamplug.androidapp")
    )

    private val AMBIGUOUS_PAYMENT_PACKAGES = listOf(
        "com.phonepe.app",
        "com.google.android.apps.nbu.paisa.user",
        "net.one97.paytm",
        "in.org.npci.upiapp"
    )

    private val SENSITIVE_KEYWORDS = listOf(
        "phonepe", "gpay", "google pay", "paytm", "bhim", "paisa",
        "hdfc", "sbi", "yono", "icici", "imobile", "axis", "kotak",
        "canara", "bob world", "cred", "bank", "banking", "upi", "wallet",
        "razorpay", "mobikwik", "freecharge", "amazon pay", "slice", "jupiter", "fi money"
    )

    fun scanInstalledApps(context: Context, forceRefresh: Boolean = false): List<InstalledAppInfo> {
        if (!forceRefresh && cachedApps.isNotEmpty()) return cachedApps

        val pm = context.packageManager
        val discovered = LinkedHashMap<String, InstalledAppInfo>()

        // 1. Scan all launchable activities (fast primary list)
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
            if (label.isBlank()) continue
            discovered[pkg] = InstalledAppInfo(
                label = label,
                packageName = pkg,
                isSensitive = isSensitivePackageOrLabel(pkg, label)
            )
        }

        // 2. Merge PackageManager.getInstalledApplications() for any launchable package missed above
        val installedApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }
        for (appInfo in installedApps) {
            val pkg = appInfo.packageName ?: continue
            if (discovered.containsKey(pkg)) continue
            if (pm.getLaunchIntentForPackage(pkg) == null) continue
            val label = runCatching { pm.getApplicationLabel(appInfo).toString().trim() }.getOrDefault("")
            if (label.isBlank()) continue
            discovered[pkg] = InstalledAppInfo(
                label = label,
                packageName = pkg,
                isSensitive = isSensitivePackageOrLabel(pkg, label)
            )
        }

        val apps = discovered.values.sortedBy { it.label.lowercase(Locale.ROOT) }
        cachedApps = apps
        Log.d(TAG, "Scanned ${apps.size} launchable installed apps (live registry)")
        return apps
    }

    fun getCompactAppNames(context: Context, limit: Int = 60): List<String> =
        scanInstalledApps(context)
            .map { it.label }
            .distinct()
            .take(limit)

    fun getExactPackageCandidates(spokenQuery: String): List<String> {
        val raw = normalizeQuery(spokenQuery)
        return EXACT_ALIAS_TO_PACKAGES[raw].orEmpty()
    }

    /**
     * Strict resolver:
     * 1. Exact alias -> exact package name (never substring alias matching).
     * 2. Case-insensitive exact match on PackageManager app label.
     * 3. Case-insensitive unique startsWith match on PackageManager app label.
     *    If multiple apps match, returns [AppResolveOutcome.Ambiguous] so the agent asks the user
     *    instead of launching the wrong app.
     */
    fun resolveAppStrict(context: Context, spokenQuery: String): AppResolveOutcome {
        val raw = normalizeQuery(spokenQuery)
        if (raw.isBlank()) return AppResolveOutcome.NotFound

        val apps = scanInstalledApps(context)

        // Generic "pay" / "payment" is ambiguous if multiple UPI apps are installed -> ask user.
        if (raw == "pay" || raw == "upi" || raw == "payment") {
            val installedPayApps = AMBIGUOUS_PAYMENT_PACKAGES.mapNotNull { pkg ->
                apps.firstOrNull { it.packageName.equals(pkg, ignoreCase = true) }
            }
            return when {
                installedPayApps.size == 1 -> AppResolveOutcome.ExactMatch(installedPayApps.first())
                installedPayApps.size > 1 -> AppResolveOutcome.Ambiguous(installedPayApps)
                else -> AppResolveOutcome.NotFound
            }
        }

        // 1. Exact alias -> exact package match (first installed package wins).
        EXACT_ALIAS_TO_PACKAGES[raw]?.let { pkgs ->
            for (pkg in pkgs) {
                apps.firstOrNull { it.packageName.equals(pkg, ignoreCase = true) }?.let {
                    return AppResolveOutcome.ExactMatch(it)
                }
            }
        }

        // 2. Exact PackageManager package name lookup (case-insensitive).
        apps.firstOrNull { it.packageName.equals(raw, ignoreCase = true) }?.let {
            return AppResolveOutcome.ExactMatch(it)
        }

        // 3. Exact PackageManager label match (case-insensitive).
        val exactLabelMatches = apps.filter { it.label.trim().lowercase(Locale.ROOT) == raw }
        if (exactLabelMatches.size == 1) {
            return AppResolveOutcome.ExactMatch(exactLabelMatches.first())
        }
        if (exactLabelMatches.size > 1) {
            return AppResolveOutcome.Ambiguous(exactLabelMatches)
        }

        // 4. Compact spacing match (e.g., "phone pe" == "PhonePe", "google pay" == "GooglePay").
        val compactRaw = raw.replace(" ", "")
        if (compactRaw.length >= 3) {
            val compactMatches = apps.filter {
                it.label.trim().lowercase(Locale.ROOT).replace(" ", "") == compactRaw
            }
            if (compactMatches.size == 1) return AppResolveOutcome.ExactMatch(compactMatches.first())
            if (compactMatches.size > 1) return AppResolveOutcome.Ambiguous(compactMatches.take(5))
        }

        // 5. Safe whole-word prefix match ONLY when query is >= 4 chars (never loose substring or fuzzy guessing).
        if (raw.length >= 4) {
            val wordPrefixMatches = apps.filter { app ->
                val label = app.label.trim().lowercase(Locale.ROOT)
                label.startsWith("$raw ")
            }
            when {
                wordPrefixMatches.size == 1 -> return AppResolveOutcome.ExactMatch(wordPrefixMatches.first())
                wordPrefixMatches.size > 1 -> return AppResolveOutcome.Ambiguous(wordPrefixMatches.take(5))
            }
        }
        return AppResolveOutcome.NotFound
    }

    private fun levenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }

    fun resolveApp(context: Context, spokenQuery: String): InstalledAppInfo? =
        (resolveAppStrict(context, spokenQuery) as? AppResolveOutcome.ExactMatch)?.app

    private fun normalizeQuery(raw: String): String = raw
        .trim()
        .lowercase(Locale.ROOT)
        .replace(Regex("\\s+"), " ")
        .trimEnd('.', ',', '!', '?')
        .removeSuffix(" app")
        .removeSuffix(" యాప్")
        .trim()

    fun isSensitiveAppQuery(context: Context, spokenQuery: String): Boolean {
        val resolved = resolveApp(context, spokenQuery)
        if (resolved != null) return resolved.isSensitive
        val lower = spokenQuery.lowercase(Locale.ROOT)
        return SENSITIVE_KEYWORDS.any { lower.contains(it) }
    }

    fun isSensitivePackageOrLabel(packageName: String, label: String): Boolean {
        val combined = "${packageName.lowercase(Locale.ROOT)} ${label.lowercase(Locale.ROOT)}"
        return SENSITIVE_KEYWORDS.any { combined.contains(it) }
    }

    fun requestUninstall(context: Context, spokenName: String): AppLauncher.LaunchResult {
        val app = resolveApp(context, spokenName)
            ?: return AppLauncher.LaunchResult(false, "Could not find installed app \"$spokenName\" to uninstall.")

        if (app.packageName == context.packageName) {
            return AppLauncher.LaunchResult(false, "Cannot uninstall VoiceAgent from itself.")
        }

        return try {
            val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AppLauncher.LaunchResult(true, "Opened uninstall confirmation for ${app.label}")
        } catch (e: Exception) {
            Log.w(TAG, "Uninstall intent failed for ${app.packageName}", e)
            AppLauncher.LaunchResult(false, "Could not open uninstall screen for ${app.label}.")
        }
    }
}
