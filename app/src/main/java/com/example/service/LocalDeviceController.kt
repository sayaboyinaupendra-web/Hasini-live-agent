package com.example.service

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

enum class LocalDeviceType(val label: String) {
    SMART_TV("Smart TV"),
    SMART_PLUG("Smart Plug"),
    PC_COMPANION("My PC"),
    CUSTOM("Wi-Fi Device")
}

enum class LocalHttpMethod(val label: String) {
    GET("GET"),
    POST("POST")
}

data class LocalDeviceAction(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val url: String,
    val method: LocalHttpMethod = LocalHttpMethod.GET,
    val body: String = ""
)

data class LocalDevice(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val port: Int = 80,
    val type: LocalDeviceType = LocalDeviceType.CUSTOM,
    val httpMethod: LocalHttpMethod = LocalHttpMethod.GET,
    val onUrl: String = "",
    val offUrl: String = "",
    val customActions: List<LocalDeviceAction> = emptyList(),
    val discoveredVia: String = "Manual",
    val serviceType: String = "",
    val avTransportUrl: String = "",
    val renderingControlUrl: String = "",
    val castPort: Int = 8009,
    val remotePort: Int = 6466,
    val pairingPort: Int = 6467,
    val dialPort: Int = 8008,
    val aliases: List<String> = emptyList(),
    val isOnline: Boolean = false
) {
    val baseUrl: String
        get() {
            val cleanHost = host.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore("/")
            return if (port in 1..65535 && port != 80) "http://$cleanHost:$port" else "http://$cleanHost"
        }

    val isSmartTvOrCast: Boolean
        get() = type == LocalDeviceType.SMART_TV ||
            serviceType.contains("googlecast", ignoreCase = true) ||
            serviceType.contains("androidtv", ignoreCase = true) ||
            port in setOf(8008, 8009, 6466, 8060, 8001, 55000, 9197, 7676)
}

data class DiscoveredLanDevice(
    val name: String,
    val host: String,
    val port: Int,
    val type: LocalDeviceType,
    val serviceType: String,
    val source: String = "mDNS",
    val locationUrl: String = "",
    val avTransportUrl: String = "",
    val renderingControlUrl: String = ""
) {
    val supportsDlnaCast: Boolean
        get() = avTransportUrl.isNotBlank() ||
            source.contains("SSDP", ignoreCase = true) ||
            source.contains("UPnP", ignoreCase = true)
}

data class LocalControlResult(
    val succeeded: Boolean,
    val message: String,
    val statusCode: Int? = null
)

data class ParsedLocalDeviceCommand(
    val device: LocalDevice,
    val actionKey: String,
    val actionLabel: String
)

/**
 * Rock-solid Local Wi-Fi (LAN) device discovery & HTTP webhook controller.
 * Designed for dual-SIM 5G phones and Indian home routers (JioFiber 192.168.29.x, Airtel, TP-Link):
 * - Explicitly binds UDP/TCP/HTTP sockets to the active `TRANSPORT_WIFI` [Network] so mobile data
 *   never steals multicast or LAN discovery packets.
 * - Combines 3 parallel discovery engines strictly on [Dispatchers.IO] with live streaming results:
 *   1) Staggered Android [NsdManager] mDNS/Zeroconf (`_googlecast._tcp.`, `_androidtvremote2._tcp.`,
 *      `_airplay._tcp.`, `_http._tcp.`).
 *   2) 2-burst SSDP / UPnP multicast (`239.255.255.250:1900`, `M-SEARCH`) resolving friendly names
 *      and DLNA `AVTransport` control URLs.
 *   3) Full 253-host concurrent subnet sweep (`Semaphore(80)`) + HTTP/Chromecast/Roku fingerprinting
 *      so Smart TVs, Jio STBs, Routers, Smart Plugs, and PCs show up with real friendly names.
 * - Supports instant single-IP probing ([probeSingleHost]) even on routers with partial isolation.
 */
class LocalDeviceController private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val resolveMutex = Mutex()
    private val scanMutex = Mutex()

    private val _savedDevices = MutableStateFlow<List<LocalDevice>>(loadDevicesFromPrefs())
    val savedDevices: StateFlow<List<LocalDevice>> = _savedDevices.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredLanDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredLanDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanProgress = MutableStateFlow(0f)
    val scanProgress: StateFlow<Float> = _scanProgress.asStateFlow()

    private val _wifiInfoLabel = MutableStateFlow(buildWifiInfoLabel(appContext))
    val wifiInfoLabel: StateFlow<String> = _wifiInfoLabel.asStateFlow()

    private val _lastStatus = MutableStateFlow<String?>(null)
    val lastStatus: StateFlow<String?> = _lastStatus.asStateFlow()

    fun getSavedDevices(): List<LocalDevice> = _savedDevices.value

    fun replaceSavedDevices(devices: List<LocalDevice>) {
        val normalized = devices.map { d ->
            val cleanName = d.name.trim()
            d.copy(
                id = d.id.ifBlank { UUID.randomUUID().toString() },
                name = cleanName,
                host = sanitizeHost(d.host),
                port = d.port.coerceIn(1, 65535),
                aliases = buildAliasesForDevice(cleanName, d.type, d.aliases)
            )
        }.filter { it.name.isNotBlank() && it.host.isNotBlank() }
        persistDevices(normalized)
        _savedDevices.value = normalized
    }

    fun refreshWifiInfo(): String {
        val label = buildWifiInfoLabel(appContext)
        _wifiInfoLabel.value = label
        return label
    }

    fun saveDevice(device: LocalDevice): LocalDevice {
        val cleanName = device.name.trim()
        val cleanHost = sanitizeHost(device.host)
        val mergedAliases = buildAliasesForDevice(cleanName, device.type, device.aliases)
        val normalized = device.copy(
            id = device.id.ifBlank { UUID.randomUUID().toString() },
            name = cleanName,
            host = cleanHost,
            port = device.port.coerceIn(1, 65535),
            onUrl = normalizeWebhookUrl(device.onUrl),
            offUrl = normalizeWebhookUrl(device.offUrl),
            customActions = device.customActions
                .filter { it.label.isNotBlank() && it.url.isNotBlank() }
                .map { it.copy(label = it.label.trim(), url = normalizeWebhookUrl(it.url)) },
            avTransportUrl = device.avTransportUrl.trim(),
            renderingControlUrl = device.renderingControlUrl.trim(),
            aliases = mergedAliases
        )
        val current = _savedDevices.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == normalized.id }
        if (existingIdx >= 0) {
            current[existingIdx] = normalized
        } else {
            current.add(normalized)
        }
        persistDevices(current)
        _savedDevices.value = current
        _lastStatus.value = "Saved \"${normalized.name}\" (${normalized.host}:${normalized.port}) — voice aliases active."
        return normalized
    }

    private fun buildAliasesForDevice(
        name: String,
        type: LocalDeviceType,
        existing: List<String>
    ): List<String> {
        val set = linkedSetOf<String>()
        existing.forEach { a ->
            val norm = normalizeSpeech(a)
            if (norm.length >= 2) set.add(norm)
        }
        val normName = normalizeSpeech(name)
        if (normName.length >= 2) set.add(normName)

        if (type == LocalDeviceType.SMART_TV || normName.contains("tv") || normName.contains("cast")) {
            val tokens = normName.split(" ").filter { it.length >= 2 }
            val modelToken = tokens.firstOrNull { t -> t.any { it.isDigit() } && t != "tv" }
            if (modelToken != null) {
                set.add(modelToken)
                set.add("$modelToken tv")
            }
            val stripped = normName
                .replace(Regex("\\b(smart|android|google|led|oled|qled|4k|uhd)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (stripped.length >= 2) set.add(stripped)
            set.add("smart tv")
            set.add("tv")
        }
        return set.toList()
    }

    fun removeDevice(deviceId: String) {
        val target = _savedDevices.value.firstOrNull { it.id == deviceId }
        val updated = _savedDevices.value.filterNot { it.id == deviceId }
        persistDevices(updated)
        _savedDevices.value = updated
        if (target != null) {
            _lastStatus.value = "Removed \"${target.name}\"."
        }
    }

    /**
     * Scans the local Wi-Fi network combining NSD/mDNS, 2-burst SSDP/UPnP multicast, and a full
     * high-concurrency subnet sweep bound explicitly to the Wi-Fi [Network].
     * Publishes live results into [discoveredDevices] as each device replies.
     */
    suspend fun scanLocalNetwork(timeoutMs: Long = 5_500L): List<DiscoveredLanDevice> =
        withContext(Dispatchers.IO) {
            scanMutex.withLock {
                _isScanning.value = true
                _scanProgress.value = 0.03f
                _wifiInfoLabel.value = buildWifiInfoLabel(appContext)
                _lastStatus.value = "Scanning Wi-Fi (mDNS + SSDP + full subnet)…"

                val wifiNetwork = findWifiNetwork(appContext)
                val localIp = getLocalIpv4Address(appContext)
                if (!hasLocalWifiOrLan(appContext) && localIp == null) {
                    _scanProgress.value = 0f
                    _isScanning.value = false
                    _lastStatus.value = "Not connected to Wi-Fi LAN. Connect to Wi-Fi or add a device IP manually."
                    return@withLock emptyList()
                }

                val found = ConcurrentHashMap<String, DiscoveredLanDevice>()
                val multicastLock = acquireMulticastLock()
                val nsdManager = runCatching {
                    appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
                }.getOrNull()
                val listeners = CopyOnWriteArrayList<NsdManager.DiscoveryListener>()
                val pendingServices = CopyOnWriteArrayList<NsdServiceInfo>()

                fun publishLive() {
                    _discoveredDevices.value = sortDiscovered(found.values)
                }

                try {
                    // 1) Start staggered top-4 NSD / mDNS listeners (avoids ColorOS listener cap)
                    if (nsdManager != null) {
                        for (serviceType in MDNS_SERVICE_TYPES) {
                            val listener = object : NsdManager.DiscoveryListener {
                                override fun onDiscoveryStarted(regType: String) {}
                                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                                    Log.w(TAG, "NSD start failed ($serviceType): $errorCode")
                                }
                                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                                override fun onDiscoveryStopped(serviceType: String) {}
                                override fun onServiceLost(service: NsdServiceInfo) {}
                                override fun onServiceFound(service: NsdServiceInfo) {
                                    pendingServices.add(service)
                                }
                            }
                            val started = runCatching {
                                nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                            }.isSuccess
                            if (started) listeners.add(listener)
                            delay(45L)
                        }
                    }

                    // 2) Run SSDP multicast + full concurrent subnet sweep in parallel
                    coroutineScope {
                        val ssdpJob = async(Dispatchers.IO) {
                            discoverSsdpDevices(wifiNetwork, found, timeoutMs.coerceIn(2_800L, 4_500L)) {
                                publishLive()
                            }
                        }
                        val probeJob = async(Dispatchers.IO) {
                            probeLocalSubnet(wifiNetwork, found, localIp) { progress ->
                                _scanProgress.value = progress
                                publishLive()
                            }
                        }
                        val mDnsResolveJob = async(Dispatchers.IO) {
                            // Wait briefly for mDNS beacons, then resolve live before stopping listeners
                            delay(1_800L)
                            if (nsdManager != null) {
                                val resolvedSet = HashSet<String>()
                                repeat(2) {
                                    val batch = pendingServices
                                        .distinctBy { "${it.serviceType}|${it.serviceName}" }
                                        .filter { resolvedSet.add("${it.serviceType}|${it.serviceName}") }
                                        .take(18)
                                    for (service in batch) {
                                        resolveServiceSafely(nsdManager, service)?.let { resolved ->
                                            val enriched = enrichIfPossible(wifiNetwork, resolved)
                                            mergeDiscovered(found, enriched)
                                            publishLive()
                                        }
                                    }
                                    delay(1_200L)
                                }
                            }
                        }
                        listOf(ssdpJob, probeJob, mDnsResolveJob).awaitAll()
                    }

                    val results = sortDiscovered(found.values)
                    _discoveredDevices.value = results
                    _scanProgress.value = 1f
                    val subnetLabel = localIp?.substringBeforeLast(".")?.let { " ($it.x)" }.orEmpty()
                    _lastStatus.value = if (results.isEmpty()) {
                        "No devices responded on Wi-Fi$subnetLabel. Check router AP isolation or test a device IP directly below."
                    } else {
                        "Found ${results.size} smart device${if (results.size == 1) "" else "s"} on Wi-Fi$subnetLabel!"
                    }
                    results
                } catch (e: Exception) {
                    Log.w(TAG, "LAN scan error: ${e.localizedMessage}", e)
                    _lastStatus.value = "LAN scan error: ${e.localizedMessage ?: "unknown"}"
                    sortDiscovered(found.values)
                } finally {
                    for (listener in listeners) {
                        runCatching { nsdManager?.stopServiceDiscovery(listener) }
                    }
                    runCatching {
                        if (multicastLock?.isHeld == true) multicastLock.release()
                    }
                    _isScanning.value = false
                }
            }
        }

    /**
     * Probes a single user-entered IP address directly on all common smart TV, plug, PC, and router ports,
     * plus checks UPnP/Chromecast/HTTP headers. Useful when a router blocks broadcast/multicast!
     */
    suspend fun probeSingleHost(rawHost: String): DiscoveredLanDevice? = withContext(Dispatchers.IO) {
        val host = sanitizeHost(rawHost)
        if (host.isBlank()) {
            _lastStatus.value = "Enter a valid local IP address (e.g., 192.168.29.55)."
            return@withContext null
        }
        val wifiNetwork = findWifiNetwork(appContext)
        _isScanning.value = true
        _lastStatus.value = "Checking $host on Wi-Fi…"
        try {
            val openPorts = coroutineScope {
                QUICK_PROBE_PORTS.plus(SECONDARY_PROBE_PORTS).distinct().map { port ->
                    async(Dispatchers.IO) {
                        if (isPortOpen(wifiNetwork, host, port, 550)) port else null
                    }
                }.awaitAll().filterNotNull()
            }
            if (openPorts.isEmpty()) {
                val reachable = runCatching {
                    InetAddress.getByName(host).isReachable(1_200)
                }.getOrDefault(false)
                if (!reachable) {
                    _lastStatus.value = "No open smart-device ports found at $host. Check IP or same Wi-Fi."
                    return@withContext null
                }
                val device = DiscoveredLanDevice(
                    name = "Wi-Fi Host ($host)",
                    host = host,
                    port = 80,
                    type = LocalDeviceType.CUSTOM,
                    serviceType = "icmp",
                    source = "Direct Ping"
                )
                val updated = sortDiscovered(_discoveredDevices.value + device)
                _discoveredDevices.value = updated
                _lastStatus.value = "$host is online on Wi-Fi (ping OK, custom HTTP port needed)."
                return@withContext device
            }

            val bestPort = openPorts.firstOrNull { it in setOf(8008, 8009, 8060, 6466, 8001, 55000, 8123, 5000, 3000) }
                ?: openPorts.first()
            val base = DiscoveredLanDevice(
                name = defaultNameForPort(host, bestPort),
                host = host,
                port = bestPort,
                type = classifyDevice("", "", bestPort),
                serviceType = "tcp:$bestPort",
                source = "Direct Probe"
            )
            val enriched = enrichIfPossible(wifiNetwork, base)
            val merged = ConcurrentHashMap<String, DiscoveredLanDevice>().apply {
                _discoveredDevices.value.forEach { put("${it.host}:${it.port}", it) }
                mergeDiscovered(this, enriched)
            }
            _discoveredDevices.value = sortDiscovered(merged.values)
            _lastStatus.value = "Connected! Found \"${enriched.name}\" at $host:${enriched.port} (open: ${openPorts.joinToString(", ")})."
            enriched
        } finally {
            _isScanning.value = false
        }
    }

    private fun sortDiscovered(values: Collection<DiscoveredLanDevice>): List<DiscoveredLanDevice> =
        values.sortedWith(
            compareBy(
                { if (it.avTransportUrl.isNotBlank()) 0 else 1 },
                { it.type.ordinal },
                { if (it.name.contains("Router", ignoreCase = true) || it.name.contains("Gateway", ignoreCase = true)) 1 else 0 },
                { it.name.lowercase(Locale.ROOT) },
                { it.host }
            )
        )

    private fun mergeDiscovered(
        map: ConcurrentHashMap<String, DiscoveredLanDevice>,
        incoming: DiscoveredLanDevice
    ) {
        val key = "${incoming.host}:${incoming.port}"
        map.compute(key) { _, existing ->
            if (existing == null) {
                incoming
            } else {
                val mergedSources = buildList {
                    addAll(existing.source.split(" + ").map(String::trim).filter(String::isNotBlank))
                    if (incoming.source.isNotBlank() && incoming.source !in this) add(incoming.source)
                }.joinToString(" + ")
                val existingGeneric = existing.name.startsWith("LAN ") ||
                    existing.name.startsWith("UPnP Device") ||
                    existing.name.startsWith("Wi-Fi Device")
                val incomingGeneric = incoming.name.startsWith("LAN ") ||
                    incoming.name.startsWith("UPnP Device") ||
                    incoming.name.startsWith("Wi-Fi Device")
                val betterName = when {
                    !existingGeneric && incomingGeneric -> existing.name
                    !incomingGeneric && incoming.name.isNotBlank() -> incoming.name
                    existing.name.isNotBlank() -> existing.name
                    else -> incoming.name
                }
                existing.copy(
                    name = betterName,
                    type = if (existing.type != LocalDeviceType.CUSTOM) existing.type else incoming.type,
                    serviceType = existing.serviceType.ifBlank { incoming.serviceType },
                    source = mergedSources.ifBlank { incoming.source },
                    locationUrl = existing.locationUrl.ifBlank { incoming.locationUrl },
                    avTransportUrl = existing.avTransportUrl.ifBlank { incoming.avTransportUrl }
                )
            }
        }
    }

    /**
     * 2-burst SSDP / UPnP discovery explicitly bound to the Wi-Fi [Network] so dual-SIM
     * phones send multicast packets over Wi-Fi rather than cellular.
     */
    private suspend fun discoverSsdpDevices(
        wifiNetwork: Network?,
        found: ConcurrentHashMap<String, DiscoveredLanDevice>,
        listenMs: Long,
        onFound: () -> Unit
    ) = withContext(Dispatchers.IO) {
        val locations = ConcurrentHashMap<String, String>()
        var socket: DatagramSocket? = null
        try {
            val multicast = runCatching {
                MulticastSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(0))
                    soTimeout = 400
                    timeToLive = 4
                    wifiNetwork?.bindSocket(this)
                    findWifiNetworkInterface(appContext)?.let { intf ->
                        runCatching { networkInterface = intf }
                    }
                }
            }.getOrNull()

            socket = multicast ?: DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                bind(InetSocketAddress(0))
                soTimeout = 400
                wifiNetwork?.bindSocket(this)
            }

            val group = InetAddress.getByName(SSDP_HOST)
            fun sendBurst() {
                for (st in SSDP_SEARCH_TARGETS) {
                    val payload = buildString {
                        append("M-SEARCH * HTTP/1.1\r\n")
                        append("HOST: $SSDP_HOST:$SSDP_PORT\r\n")
                        append("MAN: \"ssdp:discover\"\r\n")
                        append("MX: 2\r\n")
                        append("ST: $st\r\n")
                        append("USER-AGENT: Android/UPnP HasiniVoiceAgent/1.1\r\n")
                        append("\r\n")
                    }.toByteArray(Charsets.US_ASCII)
                    runCatching {
                        socket.send(DatagramPacket(payload, payload.size, group, SSDP_PORT))
                    }
                }
            }

            sendBurst()
            val startMs = System.currentTimeMillis()
            val deadline = startMs + listenMs.coerceIn(2_200L, 4_200L)
            var secondBurstSent = false
            val buffer = ByteArray(4096)

            while (System.currentTimeMillis() < deadline) {
                if (!secondBurstSent && System.currentTimeMillis() - startMs > 650L) {
                    secondBurstSent = true
                    sendBurst()
                }
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val response = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val headers = parseHttpHeaders(response)
                    val location = headers["location"].orEmpty().trim()
                    val server = headers["server"].orEmpty().trim()
                    val st = headers["st"].orEmpty().trim()
                    if (location.startsWith("http://", ignoreCase = true) ||
                        location.startsWith("https://", ignoreCase = true)
                    ) {
                        locations.putIfAbsent(location, "$st|$server")
                    }
                } catch (_: SocketTimeoutException) {
                    // Continue waiting for slower Smart TVs
                } catch (_: Exception) {
                    break
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "SSDP scan skipped: ${e.localizedMessage}")
        } finally {
            runCatching { socket?.close() }
        }

        // Resolve UPnP description XMLs in parallel for speed
        coroutineScope {
            locations.entries.take(24).map { (locUrl, meta) ->
                async(Dispatchers.IO) {
                    val uri = runCatching { Uri.parse(locUrl) }.getOrNull() ?: return@async
                    val host = uri.host?.takeIf { it.isNotBlank() } ?: return@async
                    val port = if (uri.port > 0) uri.port else 80
                    val desc = fetchUpnpDescriptor(wifiNetwork, locUrl)
                    val stHint = meta.substringBefore("|")
                    val serverHint = meta.substringAfter("|", "")
                    val rawName = desc?.friendlyName?.ifBlank { null }
                        ?: serverHint.substringBefore("/").ifBlank { "UPnP Device ($host)" }
                    val devType = classifyDevice(rawName, "$stHint ${desc?.deviceType.orEmpty()}", port)
                    mergeDiscovered(
                        found,
                        DiscoveredLanDevice(
                            name = rawName,
                            host = host,
                            port = port,
                            type = devType,
                            serviceType = stHint.ifBlank { "upnp" },
                            source = if (!desc?.avTransportUrl.isNullOrBlank()) "SSDP/DLNA" else "SSDP",
                            locationUrl = locUrl,
                            avTransportUrl = desc?.avTransportUrl.orEmpty(),
                            renderingControlUrl = desc?.renderingControlUrl.orEmpty()
                        )
                    )
                    onFound()
                }
            }.awaitAll()
        }
    }

    private data class UpnpDescriptor(
        val friendlyName: String,
        val deviceType: String,
        val avTransportUrl: String,
        val renderingControlUrl: String = ""
    )

    private fun openWifiConnection(wifiNetwork: Network?, url: URL): HttpURLConnection {
        val raw = if (wifiNetwork != null) {
            runCatching { wifiNetwork.openConnection(url) }.getOrElse { url.openConnection() }
        } else {
            url.openConnection()
        }
        return raw as HttpURLConnection
    }

    private fun fetchUpnpDescriptor(wifiNetwork: Network?, locationUrl: String): UpnpDescriptor? {
        var conn: HttpURLConnection? = null
        return try {
            conn = openWifiConnection(wifiNetwork, URL(locationUrl)).apply {
                requestMethod = "GET"
                connectTimeout = 950
                readTimeout = 1_250
                useCaches = false
            }
            if (conn.responseCode !in 200..299) return null
            val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(48_000) }
            val friendlyName = Regex("<friendlyName>(.*?)</friendlyName>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(xml)?.groupValues?.get(1)?.trim().orEmpty()
            val deviceType = Regex("<deviceType>(.*?)</deviceType>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(xml)?.groupValues?.get(1)?.trim().orEmpty()
            val avTransport = extractServiceControlUrl(locationUrl, xml, "AVTransport")
            val renderingControl = extractServiceControlUrl(locationUrl, xml, "RenderingControl")
            UpnpDescriptor(friendlyName, deviceType, avTransport, renderingControl)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractServiceControlUrl(baseLocationUrl: String, xml: String, serviceKeyword: String): String {
        val serviceRegex = Regex("<service>(.*?)</service>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val typeRegex = Regex("<serviceType>(.*?)</serviceType>", RegexOption.IGNORE_CASE)
        val controlRegex = Regex("<controlURL>(.*?)</controlURL>", RegexOption.IGNORE_CASE)

        for (match in serviceRegex.findAll(xml)) {
            val block = match.groupValues[1]
            val sType = typeRegex.find(block)?.groupValues?.get(1).orEmpty()
            if (sType.contains(serviceKeyword, ignoreCase = true)) {
                val rawCtrl = controlRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty()
                if (rawCtrl.isNotBlank()) {
                    return runCatching { URL(URL(baseLocationUrl), rawCtrl).toString() }
                        .getOrDefault(rawCtrl)
                }
            }
        }
        return ""
    }

    private fun parseHttpHeaders(raw: String): Map<String, String> {
        val out = HashMap<String, String>()
        for (line in raw.split("\r\n", "\n")) {
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                val value = line.substring(colon + 1).trim()
                out[key] = value
            }
        }
        return out
    }

    private suspend fun resolveServiceSafely(
        nsdManager: NsdManager,
        serviceInfo: NsdServiceInfo
    ): DiscoveredLanDevice? = resolveMutex.withLock {
        withTimeoutOrNull(850L) {
            kotlinx.coroutines.suspendCancellableCoroutine<DiscoveredLanDevice?> { cont ->
                val listener = object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                        if (cont.isActive) cont.resume(null) {}
                    }

                    override fun onServiceResolved(info: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val hostAddr = info.host?.hostAddress?.takeIf { it.isNotBlank() }
                        val port = info.port
                        val rawName = info.serviceName.orEmpty().trim().ifBlank { "Wi-Fi Device" }
                        if (hostAddr != null && port > 0) {
                            val type = classifyDevice(rawName, info.serviceType.orEmpty(), port)
                            if (cont.isActive) {
                                cont.resume(
                                    DiscoveredLanDevice(
                                        name = rawName,
                                        host = hostAddr,
                                        port = port,
                                        type = type,
                                        serviceType = info.serviceType.orEmpty(),
                                        source = "mDNS"
                                    )
                                ) {}
                            }
                        } else if (cont.isActive) {
                            cont.resume(null) {}
                        }
                    }
                }
                val started = runCatching {
                    @Suppress("DEPRECATION")
                    nsdManager.resolveService(serviceInfo, listener)
                }.isSuccess
                if (!started && cont.isActive) {
                    cont.resume(null) {}
                }
            }
        }
    }

    /**
     * Full 253-host concurrent subnet sweep bound to Wi-Fi!
     * Uses a high-concurrency semaphore (`80`) and 2 waves so ALL hosts finish cleanly without
     * cutting off at `.37`.
     */
    private suspend fun probeLocalSubnet(
        wifiNetwork: Network?,
        found: ConcurrentHashMap<String, DiscoveredLanDevice>,
        localIp: String?,
        onProgress: (Float) -> Unit
    ) = coroutineScope {
        val ip = localIp ?: return@coroutineScope
        val parts = ip.split(".")
        if (parts.size != 4) return@coroutineScope
        val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
        val selfOctet = parts[3].toIntOrNull() ?: -1

        val semaphore = Semaphore(MAX_CONCURRENT_PROBES)
        val totalHosts = 253
        val scannedCount = AtomicInteger(0)

        // Probe gateway (.1) & common smart-home DHCP addresses first for instant UI feedback!
        val orderedOctets = (1..254)
            .filter { it != selfOctet }
            .sortedBy { octet ->
                when {
                    octet == 1 -> 0
                    octet in 2..40 -> 1
                    octet in 100..150 -> 2
                    else -> 3
                }
            }

        val liveHosts = CopyOnWriteArrayList<String>()

        // Wave 1: fast smart-home port check across ALL 253 hosts
        val wave1 = orderedOctets.map { octet ->
            val host = "$prefix.$octet"
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    var matchedPort: Int? = null
                    for (port in QUICK_PROBE_PORTS) {
                        if (isPortOpen(wifiNetwork, host, port, PROBE_TIMEOUT_MS)) {
                            matchedPort = port
                            break
                        }
                    }
                    if (matchedPort != null) {
                        liveHosts.add(host)
                        val initial = DiscoveredLanDevice(
                            name = defaultNameForPort(host, matchedPort),
                            host = host,
                            port = matchedPort,
                            type = classifyDevice("", "", matchedPort),
                            serviceType = "tcp:$matchedPort",
                            source = "Wi-Fi Scan"
                        )
                        val enriched = enrichIfPossible(wifiNetwork, initial)
                        mergeDiscovered(found, enriched)
                    }
                    val done = scannedCount.incrementAndGet()
                    if (done % 12 == 0 || matchedPort != null) {
                        onProgress((done.toFloat() / totalHosts.toFloat()).coerceIn(0.05f, 0.85f))
                    }
                }
            }
        }
        withTimeoutOrNull(7_500L) { wave1.awaitAll() }
        onProgress(0.88f)

        // Wave 2: check secondary PC/Camera/SmartTV ports on gateway + responsive hosts + common pool
        val wave2Targets = (listOf("$prefix.1") + liveHosts + (2..25).map { "$prefix.$it" } + (100..120).map { "$prefix.$it" })
            .distinct()
            .filter { it != ip }
        val wave2 = wave2Targets.map { host ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    for (port in SECONDARY_PROBE_PORTS) {
                        val key = "$host:$port"
                        if (found.containsKey(key)) continue
                        if (isPortOpen(wifiNetwork, host, port, 200)) {
                            // Only add if host isn't already represented by a TV/Cast port, or it's a distinct smart service
                            if (port in setOf(8001, 55000, 8123, 5000, 3000, 554, 9197, 7676) || found.keys.none { it.startsWith("$host:") }) {
                                val enriched = enrichIfPossible(
                                    wifiNetwork,
                                    DiscoveredLanDevice(
                                        name = defaultNameForPort(host, port),
                                        host = host,
                                        port = port,
                                        type = classifyDevice("", "", port),
                                        serviceType = "tcp:$port",
                                        source = "Wi-Fi Scan"
                                    )
                                )
                                mergeDiscovered(found, enriched)
                                onProgress(0.95f)
                            }
                            break
                        }
                    }
                }
            }
        }
        withTimeoutOrNull(2_200L) { wave2.awaitAll() }
        onProgress(0.98f)
    }

    /**
     * Fetches friendly names via Chromecast Eureka Info (`:8008`), Roku (`:8060`), or HTTP `<title>`/`Server`
     * so users see `"Living Room TV"` or `"JioFiber Router"` instead of generic IPs!
     */
    private fun enrichIfPossible(wifiNetwork: Network?, device: DiscoveredLanDevice): DiscoveredLanDevice {
        // 1) Chromecast / Google TV / Android TV
        if (device.port == 8008) {
            val eurekaName = fetchEurekaFriendlyName(wifiNetwork, device.host)
            if (!eurekaName.isNullOrBlank()) {
                return device.copy(
                    name = eurekaName,
                    type = LocalDeviceType.SMART_TV,
                    source = if (device.source.contains("Cast")) device.source else "${device.source} + Cast"
                )
            }
        }
        // 2) Roku TV
        if (device.port == 8060) {
            val rokuName = fetchRokuFriendlyName(wifiNetwork, device.host)
            if (!rokuName.isNullOrBlank()) {
                return device.copy(name = rokuName, type = LocalDeviceType.SMART_TV)
            }
        }
        // 3) Lightweight HTTP banner/title probe (safe for routers, smart plugs, PC servers)
        if (device.port in setOf(80, 8080, 8123, 5000, 3000) &&
            (device.name.startsWith("LAN ") || device.name.startsWith("Wi-Fi Device") || device.name.startsWith("Home Assistant"))
        ) {
            val banner = fetchHttpBanner(wifiNetwork, device.host, device.port)
            if (banner != null) {
                val betterName = banner.first.takeIf { it.isNotBlank() } ?: device.name
                val classified = classifyDevice(betterName, banner.second, device.port)
                return device.copy(name = betterName, type = classified)
            }
        }
        return device
    }

    private fun fetchEurekaFriendlyName(wifiNetwork: Network?, host: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = openWifiConnection(wifiNetwork, URL("http://$host:8008/setup/eureka_info")).apply {
                requestMethod = "GET"
                connectTimeout = 550
                readTimeout = 700
                useCaches = false
            }
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(8_000) }
            JSONObject(body).optString("name").trim().ifBlank { null }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchRokuFriendlyName(wifiNetwork: Network?, host: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = openWifiConnection(wifiNetwork, URL("http://$host:8060/query/device-info")).apply {
                requestMethod = "GET"
                connectTimeout = 550
                readTimeout = 700
                useCaches = false
            }
            if (conn.responseCode !in 200..299) return null
            val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(8_000) }
            Regex("<friendly-device-name>(.*?)</friendly-device-name>", RegexOption.IGNORE_CASE)
                .find(xml)?.groupValues?.get(1)?.trim()?.ifBlank { null }
                ?: Regex("<model-name>(.*?)</model-name>", RegexOption.IGNORE_CASE)
                    .find(xml)?.groupValues?.get(1)?.trim()?.ifBlank { null }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchHttpBanner(wifiNetwork: Network?, host: String, port: Int): Pair<String, String>? {
        var conn: HttpURLConnection? = null
        return try {
            val url = if (port == 80) URL("http://$host/") else URL("http://$host:$port/")
            conn = openWifiConnection(wifiNetwork, url).apply {
                requestMethod = "GET"
                connectTimeout = 500
                readTimeout = 650
                instanceFollowRedirects = false
                useCaches = false
            }
            val server = conn.getHeaderField("Server").orEmpty().trim()
            val body = runCatching {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(4_096) }
            }.getOrDefault("")
            val rawTitle = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(body)?.groupValues?.get(1)
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                ?.take(42)
                .orEmpty()
            val combined = "$rawTitle $server".lowercase(Locale.ROOT)
            val label = when {
                combined.contains("jio") -> "JioFiber Router ($host)"
                combined.contains("airtel") -> "Airtel Router ($host)"
                combined.contains("tp-link") || combined.contains("tplink") -> "TP-Link Router ($host)"
                combined.contains("tasmota") -> "Tasmota Smart Plug ($host)"
                combined.contains("esphome") -> "ESPHome Switch ($host)"
                combined.contains("shelly") -> "Shelly Smart Switch ($host)"
                combined.contains("home assistant") -> "Home Assistant ($host)"
                combined.contains("samsung") -> "Samsung Smart TV ($host)"
                combined.contains("webos") || combined.contains("lg") -> "LG Smart TV ($host)"
                rawTitle.isNotBlank() && !rawTitle.equals("index", true) && !rawTitle.contains("404") && !rawTitle.contains("error", true) -> rawTitle
                server.isNotBlank() && host.endsWith(".1") -> "Wi-Fi Router ($server)"
                host.endsWith(".1") -> "Wi-Fi Router ($host)"
                server.isNotBlank() -> "$server ($host)"
                else -> ""
            }
            if (label.isBlank() && server.isBlank()) null else Pair(label, server)
        } catch (_: Exception) {
            if (host.endsWith(".1") && port == 80) Pair("Wi-Fi Router ($host)", "router") else null
        } finally {
            conn?.disconnect()
        }
    }

    private fun isPortOpen(wifiNetwork: Network?, host: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                wifiNetwork?.let { runCatching { it.bindSocket(socket) } }
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun executeEncodedTarget(encoded: String): LocalControlResult = withContext(Dispatchers.IO) {
        val parts = encoded.split("||", limit = 2)
        val deviceId = parts.getOrNull(0).orEmpty().trim()
        val actionKey = parts.getOrNull(1).orEmpty().trim().ifBlank { "on" }
        val device = _savedDevices.value.firstOrNull { it.id == deviceId }
            ?: _savedDevices.value.firstOrNull { it.name.equals(deviceId, ignoreCase = true) }
            ?: return@withContext LocalControlResult(false, "Saved local Wi-Fi device not found.")
        executeDeviceAction(device, actionKey)
    }

    suspend fun executeDeviceAction(device: LocalDevice, actionKey: String): LocalControlResult =
        withContext(Dispatchers.IO) {
            val keyLower = actionKey.trim().lowercase(Locale.ROOT)

            // Route Smart TV / Cast commands through SmartTvControlEngine (Remote v2 -> CastV2 -> DLNA/DIAL)
            if (keyLower.startsWith("tv:")) {
                val cmdName = keyLower.removePrefix("tv:")
                val result = when (cmdName) {
                    "app_youtube" -> SmartTvControlEngine.launchTvApp(appContext, device, TvAppTarget.YOUTUBE)
                    "app_netflix" -> SmartTvControlEngine.launchTvApp(appContext, device, TvAppTarget.NETFLIX)
                    "app_prime" -> SmartTvControlEngine.launchTvApp(appContext, device, TvAppTarget.PRIME)
                    "app_hotstar" -> SmartTvControlEngine.launchTvApp(appContext, device, TvAppTarget.HOTSTAR)
                    "cast_open" -> CastAndMirrorManager.openScreenMirroringSettings(appContext)
                    "volume_up" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.VOLUME_UP)
                    "volume_down" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.VOLUME_DOWN)
                    "mute" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.MUTE)
                    "pause" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.PAUSE)
                    "play" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.PLAY)
                    "play_pause" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.PLAY_PAUSE)
                    "stop" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.STOP)
                    "home" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.HOME)
                    "back" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.BACK)
                    "menu" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.MENU)
                    "ok" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.OK)
                    "power" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.POWER)
                    "up" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.DPAD_UP)
                    "down" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.DPAD_DOWN)
                    "left" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.DPAD_LEFT)
                    "right" -> SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.DPAD_RIGHT)
                    else -> LocalControlResult(false, "Unknown TV action: $cmdName")
                }
                _lastStatus.value = result.message
                return@withContext result
            }

            val customMatch = device.customActions.firstOrNull {
                it.label.equals(actionKey, ignoreCase = true) ||
                    it.id == actionKey ||
                    it.label.lowercase(Locale.ROOT).contains(keyLower)
            }

            val (label, url, method, body) = when {
                customMatch != null -> Quad(customMatch.label, customMatch.url, customMatch.method, customMatch.body)
                keyLower in ON_TOKENS -> Quad("ON", device.onUrl, device.httpMethod, "")
                keyLower in OFF_TOKENS -> Quad("OFF", device.offUrl, device.httpMethod, "")
                else -> return@withContext LocalControlResult(
                    false,
                    "No \"$actionKey\" webhook configured for ${device.name}."
                )
            }

            if (url.isBlank()) {
                // Fallback to Smart TV power key if a Smart TV has no webhook URL configured
                if (device.isSmartTvOrCast && (keyLower in ON_TOKENS || keyLower in OFF_TOKENS)) {
                    val result = SmartTvControlEngine.sendCommand(appContext, device, TvRemoteCommand.POWER)
                    _lastStatus.value = result.message
                    return@withContext result
                }
                val msg = "No $label URL set for ${device.name}. Edit it in Settings → Local Wi-Fi Devices."
                _lastStatus.value = msg
                return@withContext LocalControlResult(false, msg)
            }
            val result = sendHttpRequest(
                deviceName = device.name,
                actionLabel = label,
                rawUrl = url,
                method = method,
                body = body
            )
            _lastStatus.value = result.message
            result
        }

    suspend fun sendHttpRequest(
        deviceName: String,
        actionLabel: String,
        rawUrl: String,
        method: LocalHttpMethod = LocalHttpMethod.GET,
        body: String = ""
    ): LocalControlResult = withContext(Dispatchers.IO) {
        val cleanUrl = normalizeWebhookUrl(rawUrl)
        val parsedUri = runCatching { Uri.parse(cleanUrl) }.getOrNull()
        val scheme = parsedUri?.scheme?.lowercase(Locale.ROOT)
        if (cleanUrl.isBlank() || parsedUri == null || scheme !in setOf("http", "https") || parsedUri.host.isNullOrBlank()) {
            return@withContext LocalControlResult(false, "Invalid webhook URL for $deviceName ($actionLabel).")
        }

        val wifiNetwork = findWifiNetwork(appContext)
        var conn: HttpURLConnection? = null
        try {
            conn = openWifiConnection(wifiNetwork, URL(cleanUrl)).apply {
                requestMethod = method.label
                connectTimeout = HTTP_CONNECT_TIMEOUT_MS
                readTimeout = HTTP_READ_TIMEOUT_MS
                useCaches = false
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json, text/plain, */*")
                if (method == LocalHttpMethod.POST) {
                    doOutput = true
                    val isJson = body.trim().startsWith("{") || body.trim().startsWith("[")
                    setRequestProperty(
                        "Content-Type",
                        if (isJson) "application/json; charset=UTF-8" else "text/plain; charset=UTF-8"
                    )
                    if (body.isNotEmpty()) {
                        OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                            writer.write(body)
                            writer.flush()
                        }
                    }
                }
            }
            val code = conn.responseCode
            val ok = code in 200..299
            val msg = if (ok) {
                "$deviceName → $actionLabel sent (HTTP $code)."
            } else {
                "$deviceName returned HTTP $code for $actionLabel."
            }
            LocalControlResult(ok, msg, code)
        } catch (e: Exception) {
            val reason = e.localizedMessage?.take(90) ?: e.javaClass.simpleName
            Log.w(TAG, "LAN request failed for $deviceName ($cleanUrl): $reason")
            LocalControlResult(false, "Could not reach $deviceName on Wi-Fi: $reason")
        } finally {
            conn?.disconnect()
        }
    }

    fun parseVoiceCommand(rawInput: String): ParsedLocalDeviceCommand? {
        val devices = _savedDevices.value
        if (devices.isEmpty()) return null
        val lower = normalizeSpeech(rawInput)
        if (lower.isBlank()) return null

        // Prioritize explicit device name & model alias matches before generic "tv" alias
        val sortedDevices = devices.sortedByDescending { it.name.length }
        for (device in sortedDevices) {
            val devNorm = normalizeSpeech(device.name)
            val devCompact = devNorm.replace(" ", "")
            if (devNorm.length < 2) continue
            if (devNorm in RESERVED_SYSTEM_WORDS) continue

            val candidateAliases = (listOf(devNorm) + device.aliases.map { normalizeSpeech(it) })
                .filter { it.length >= 2 && it !in RESERVED_SYSTEM_WORDS }
                .distinct()
                .sortedByDescending { it.length }

            val mentionsDevice = candidateAliases.any { alias ->
                containsWordPhrase(lower, alias) ||
                    (alias.replace(" ", "").length >= 4 && lower.replace(" ", "").contains(alias.replace(" ", "")))
            } || (devCompact.length >= 4 && lower.replace(" ", "").contains(devCompact))

            if (!mentionsDevice) continue

            val customMatch = device.customActions
                .sortedByDescending { it.label.length }
                .firstOrNull { action ->
                    val labelNorm = normalizeSpeech(action.label)
                    labelNorm.isNotBlank() && containsWordPhrase(lower, labelNorm)
                }
            if (customMatch != null) {
                return ParsedLocalDeviceCommand(
                    device = device,
                    actionKey = customMatch.label,
                    actionLabel = customMatch.label
                )
            }

            // Smart TV / Chromecast rich offline Telugu + Tanglish + English actions
            if (device.isSmartTvOrCast) {
                val tvAction = matchSmartTvAction(lower)
                if (tvAction != null) {
                    return ParsedLocalDeviceCommand(device, tvAction.first, tvAction.second)
                }
            }

            val wantsOff = OFF_PATTERNS.any { containsWordPhrase(lower, it) }
            val wantsOn = ON_PATTERNS.any { containsWordPhrase(lower, it) }

            when {
                wantsOff && !wantsOn -> return ParsedLocalDeviceCommand(
                    device,
                    if (device.isSmartTvOrCast && device.offUrl.isBlank()) "tv:power" else "off",
                    "OFF"
                )
                wantsOn && !wantsOff -> return ParsedLocalDeviceCommand(
                    device,
                    if (device.isSmartTvOrCast && device.onUrl.isBlank()) "tv:power" else "on",
                    "ON"
                )
                else -> {
                    val hintMatch = COMMON_ACTION_HINTS.firstOrNull { hint ->
                        containsWordPhrase(lower, hint)
                    }
                    if (hintMatch != null) {
                        val fuzzyCustom = device.customActions.firstOrNull {
                            normalizeSpeech(it.label).contains(hintMatch)
                        }
                        if (fuzzyCustom != null) {
                            return ParsedLocalDeviceCommand(device, fuzzyCustom.label, fuzzyCustom.label)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun matchSmartTvAction(lower: String): Pair<String, String>? {
        return when {
            lower.contains("youtube") || lower.contains("యూట్యూబ్") -> "tv:app_youtube" to "Open YouTube"
            lower.contains("netflix") || lower.contains("నెట్ ఫ్లిక్స్") -> "tv:app_netflix" to "Open Netflix"
            lower.contains("prime") || lower.contains("ప్రైమ్") -> "tv:app_prime" to "Open Prime Video"
            lower.contains("hotstar") || lower.contains("హాట్ స్టార్") -> "tv:app_hotstar" to "Open Hotstar"
            lower.contains("cast") || lower.contains("mirror") || lower.contains("screencast") || lower.contains("క్యాస్ట్") ->
                "tv:cast_open" to "Cast Screen"
            (lower.contains("volume") || lower.contains("sound") || lower.contains("వాల్యూమ్") || lower.contains("సౌండ్")) &&
                (lower.contains("up") || lower.contains("penchu") || lower.contains("increase") || lower.contains("raise") ||
                    lower.contains("high") || lower.contains("పెంచు") || lower.contains("ఎక్కువ")) ->
                "tv:volume_up" to "Volume Up"
            (lower.contains("volume") || lower.contains("sound") || lower.contains("వాల్యూమ్") || lower.contains("సౌండ్")) &&
                (lower.contains("down") || lower.contains("tagginchu") || lower.contains("decrease") || lower.contains("lower") ||
                    lower.contains("low") || lower.contains("తగ్గించు") || lower.contains("తక్కువ")) ->
                "tv:volume_down" to "Volume Down"
            lower.contains("mute") || lower.contains("unmute") || lower.contains("మ్యూట్") ->
                "tv:mute" to "Mute Toggle"
            lower.contains("pause") || lower.contains("పాజ్") -> "tv:pause" to "Pause"
            lower.contains("play") || lower.contains("resume") || lower.contains("ప్లే") -> "tv:play" to "Play"
            lower.contains("stop") || lower.contains("ఆపు") -> "tv:stop" to "Stop"
            lower.contains("home") || lower.contains("హోమ్") -> "tv:home" to "Home"
            lower.contains("back") || lower.contains("వెనక్కి") -> "tv:back" to "Back"
            lower.contains("menu") || lower.contains("మెనూ") -> "tv:menu" to "Menu"
            lower.contains("select") || lower.contains(" ok") || lower.endsWith(" ok") || lower.contains("enter") ->
                "tv:ok" to "OK"
            else -> null
        }
    }

    private fun normalizeSpeech(raw: String): String = raw
        .lowercase(Locale.ROOT)
        .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
        .replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun containsWordPhrase(haystack: String, needle: String): Boolean {
        if (needle.isBlank()) return false
        return if (needle.any { it.code > 127 }) {
            haystack.contains(needle)
        } else {
            val regex = Regex("(?:^|\\s)${Regex.escape(needle)}(?:$|\\s)")
            regex.containsMatchIn(haystack)
        }
    }

    private fun acquireMulticastLock(): WifiManager.MulticastLock? = runCatching {
        val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return@runCatching null
        wm.createMulticastLock("hasini_lan_nsd_ssdp_lock").apply {
            setReferenceCounted(true)
            acquire()
        }
    }.getOrNull()

    private fun classifyDevice(name: String, serviceType: String, port: Int): LocalDeviceType {
        val lower = "$name $serviceType".lowercase(Locale.ROOT)
        return when {
            lower.contains("googlecast") || lower.contains("airplay") || lower.contains("dial") ||
                lower.contains("androidtv") || lower.contains("mediarenderer") || lower.contains("avtransport") ||
                lower.contains("tv") || lower.contains("bravia") || lower.contains("webos") || lower.contains("lg") ||
                lower.contains("samsung") || lower.contains("roku") || lower.contains("chromecast") ||
                lower.contains("mi box") || lower.contains("fire") || lower.contains("jio stb") ||
                port in setOf(8008, 8009, 8060, 6466, 8001, 55000, 9197, 7676) -> LocalDeviceType.SMART_TV
            lower.contains("esphome") || lower.contains("tasmota") || lower.contains("shelly") ||
                lower.contains("plug") || lower.contains("switch") || lower.contains("sonoff") ||
                lower.contains("home assistant") || port == 8123 -> LocalDeviceType.SMART_PLUG
            lower.contains("workstation") || lower.contains("pc") || lower.contains("desktop") ||
                lower.contains("laptop") || port in setOf(5000, 3000) -> LocalDeviceType.PC_COMPANION
            else -> LocalDeviceType.CUSTOM
        }
    }

    private fun defaultNameForPort(ip: String, port: Int): String = when (port) {
        8008, 8009 -> "Smart TV / Cast ($ip)"
        6466 -> "Android TV ($ip)"
        8060 -> "Roku Smart TV ($ip)"
        554 -> "IP Camera ($ip)"
        8001, 55000, 9197, 7676 -> "Smart TV ($ip)"
        8123 -> "Home Assistant ($ip)"
        5000, 3000 -> "PC Companion ($ip)"
        8080 -> "LAN Web Device ($ip)"
        80 -> if (ip.endsWith(".1")) "Wi-Fi Router ($ip)" else "Wi-Fi Device ($ip)"
        443, 8443 -> if (ip.endsWith(".1")) "Wi-Fi Router ($ip)" else "HTTPS Device ($ip)"
        else -> "Wi-Fi Device ($ip)"
    }

    private fun sanitizeHost(raw: String): String = raw.trim()
        .removePrefix("http://")
        .removePrefix("https://")
        .substringBefore("/")
        .substringBefore(":")
        .trim()

    private fun normalizeWebhookUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    private fun persistDevices(devices: List<LocalDevice>) {
        val arr = JSONArray()
        for (d in devices) {
            val actionsArr = JSONArray()
            for (a in d.customActions) {
                actionsArr.put(
                    JSONObject().apply {
                        put("id", a.id)
                        put("label", a.label)
                        put("url", a.url)
                        put("method", a.method.name)
                        put("body", a.body)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("name", d.name)
                    put("host", d.host)
                    put("port", d.port)
                    put("type", d.type.name)
                    put("httpMethod", d.httpMethod.name)
                    put("onUrl", d.onUrl)
                    put("offUrl", d.offUrl)
                    put("discoveredVia", d.discoveredVia)
                    put("serviceType", d.serviceType)
                    put("avTransportUrl", d.avTransportUrl)
                    put("renderingControlUrl", d.renderingControlUrl)
                    put("castPort", d.castPort)
                    put("remotePort", d.remotePort)
                    put("pairingPort", d.pairingPort)
                    put("dialPort", d.dialPort)
                    put("aliases", JSONArray(d.aliases))
                    put("customActions", actionsArr)
                }
            )
        }
        prefs.edit().putString(KEY_DEVICES_JSON, arr.toString()).apply()
    }

    private fun loadDevicesFromPrefs(): List<LocalDevice> {
        val raw = prefs.getString(KEY_DEVICES_JSON, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val actions = mutableListOf<LocalDeviceAction>()
                    val actionsArr = obj.optJSONArray("customActions")
                    if (actionsArr != null) {
                        for (j in 0 until actionsArr.length()) {
                            val aObj = actionsArr.optJSONObject(j) ?: continue
                            val aLabel = aObj.optString("label")
                            val aUrl = aObj.optString("url")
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
                    val aliasesList = mutableListOf<String>()
                    val aliasesArr = obj.optJSONArray("aliases")
                    if (aliasesArr != null) {
                        for (j in 0 until aliasesArr.length()) {
                            val a = aliasesArr.optString(j).trim()
                            if (a.isNotBlank()) aliasesList.add(a)
                        }
                    }
                    val name = obj.optString("name")
                    val host = obj.optString("host")
                    val type = runCatching {
                        LocalDeviceType.valueOf(obj.optString("type", "CUSTOM"))
                    }.getOrDefault(LocalDeviceType.CUSTOM)
                    if (name.isNotBlank() && host.isNotBlank()) {
                        add(
                            LocalDevice(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                name = name,
                                host = host,
                                port = obj.optInt("port", 80).coerceIn(1, 65535),
                                type = type,
                                httpMethod = runCatching {
                                    LocalHttpMethod.valueOf(obj.optString("httpMethod", "GET"))
                                }.getOrDefault(LocalHttpMethod.GET),
                                onUrl = obj.optString("onUrl"),
                                offUrl = obj.optString("offUrl"),
                                customActions = actions,
                                discoveredVia = obj.optString("discoveredVia", "Manual"),
                                serviceType = obj.optString("serviceType", ""),
                                avTransportUrl = obj.optString("avTransportUrl", ""),
                                renderingControlUrl = obj.optString("renderingControlUrl", ""),
                                castPort = obj.optInt("castPort", 8009).coerceIn(1, 65535),
                                remotePort = obj.optInt("remotePort", 6466).coerceIn(1, 65535),
                                pairingPort = obj.optInt("pairingPort", 6467).coerceIn(1, 65535),
                                dialPort = obj.optInt("dialPort", 8008).coerceIn(1, 65535),
                                aliases = buildAliasesForDevice(name, type, aliasesList)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    companion object {
        private const val TAG = "LocalDeviceController"
        private const val PREFS_NAME = "local_wifi_devices_prefs"
        private const val KEY_DEVICES_JSON = "saved_devices_json"
        private const val HTTP_CONNECT_TIMEOUT_MS = 3_500
        private const val HTTP_READ_TIMEOUT_MS = 4_000
        private const val PROBE_TIMEOUT_MS = 220
        private const val MAX_CONCURRENT_PROBES = 80

        private const val SSDP_HOST = "239.255.255.250"
        private const val SSDP_PORT = 1900

        // Top 4 high-signal mDNS service types (avoids ColorOS/Android listener limits)
        private val MDNS_SERVICE_TYPES = listOf(
            "_googlecast._tcp.",
            "_androidtvremote2._tcp.",
            "_airplay._tcp.",
            "_http._tcp."
        )

        private val SSDP_SEARCH_TARGETS = listOf(
            "urn:schemas-upnp-org:device:MediaRenderer:1",
            "urn:schemas-upnp-org:service:AVTransport:1",
            "urn:dial-multiscreen-org:service:dial:1",
            "upnp:rootdevice",
            "ssdp:all"
        )

        private val QUICK_PROBE_PORTS = listOf(8008, 8009, 80, 8080, 8001, 8060, 6466, 8123)
        private val SECONDARY_PROBE_PORTS = listOf(5000, 3000, 554, 55000, 9197, 7676, 443, 8443, 49152)

        private val RESERVED_SYSTEM_WORDS = setOf(
            "wifi", "wi fi", "bluetooth", "flashlight", "torch", "hotspot",
            "location", "gps", "dnd", "airplane", "airplane mode", "screen",
            "mobile data", "data", "battery", "camera", "brightness", "volume"
        )

        private val ON_TOKENS = setOf("on", "turn on", "power on", "switch on", "start", "enable")
        private val OFF_TOKENS = setOf("off", "turn off", "power off", "switch off", "stop", "disable")

        private val ON_PATTERNS = listOf(
            "turn on", "switch on", "power on", "on", "start", "enable",
            "ఆన్ చేయి", "ఆన్", "వెలిగించు"
        )
        private val OFF_PATTERNS = listOf(
            "turn off", "switch off", "power off", "off", "stop", "disable",
            "ఆఫ్ చేయి", "ఆఫ్", "ఆపేయి"
        )
        private val COMMON_ACTION_HINTS = listOf(
            "mute", "unmute", "volume up", "volume down", "pause", "play",
            "sleep", "shutdown", "restart", "lock", "toggle"
        )

        @Volatile
        private var instance: LocalDeviceController? = null

        fun getInstance(context: Context): LocalDeviceController =
            instance ?: synchronized(this) {
                instance ?: LocalDeviceController(context.applicationContext).also { instance = it }
            }

        fun peekInstance(): LocalDeviceController? = instance

        /**
         * Explicitly locates the Wi-Fi / Ethernet [Network] even when mobile 5G is also active.
         */
        @Suppress("DEPRECATION")
        fun findWifiNetwork(context: Context): Network? = runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching null
            cm.activeNetwork?.let { active ->
                val caps = cm.getNetworkCapabilities(active)
                if (caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
                ) {
                    return@runCatching active
                }
            }
            cm.allNetworks.firstOrNull { net ->
                val caps = cm.getNetworkCapabilities(net)
                caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
            }
        }.getOrNull()

        fun findWifiNetworkInterface(context: Context): NetworkInterface? = runCatching {
            val localIp = getLocalIpv4Address(context) ?: return@runCatching null
            val addr = InetAddress.getByName(localIp)
            NetworkInterface.getByInetAddress(addr)
        }.getOrNull()

        fun buildWifiInfoLabel(context: Context): String {
            val ip = getLocalIpv4Address(context)
            return if (ip != null) {
                val subnet = ip.substringBeforeLast(".")
                "Wi-Fi Ready • Phone $ip • Subnet $subnet.x"
            } else {
                "No Wi-Fi LAN detected — connect to the same router as your TV"
            }
        }

        fun hasLocalWifiOrLan(context: Context): Boolean {
            return findWifiNetwork(context) != null || getLocalIpv4Address(context) != null
        }

        fun getLocalIpv4Address(context: Context): String? {
            // 1) Prefer Wi-Fi / Ethernet Network LinkProperties across ALL active networks (handles dual-SIM 5G!)
            runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val wifiNet = findWifiNetwork(context)
                val lp: LinkProperties? = wifiNet?.let { cm?.getLinkProperties(it) }
                val wifiAddr = lp?.linkAddresses
                    ?.map { it.address }
                    ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
                if (wifiAddr?.hostAddress != null) return wifiAddr.hostAddress
            }
            // 2) Fallback: scan active non-cellular network interfaces
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching null
                for (intf in interfaces) {
                    if (!intf.isUp || intf.isLoopback) continue
                    val name = intf.name.lowercase(Locale.ROOT)
                    if (name.startsWith("rmnet") || name.startsWith("tun") || name.startsWith("pdp") || name.startsWith("ccmni")) continue
                    for (addr in intf.inetAddresses) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                            return@runCatching addr.hostAddress
                        }
                    }
                }
                null
            }.getOrNull()
        }
    }
}
