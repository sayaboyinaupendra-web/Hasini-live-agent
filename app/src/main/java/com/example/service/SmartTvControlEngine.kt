package com.example.service

import android.content.Context
import android.content.SharedPreferences
import android.net.Network
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.OutputStreamWriter
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

enum class TvRemoteCommand(val label: String, val keyCode: Int) {
    POWER("Power", 26),
    VOLUME_UP("Volume +", 24),
    VOLUME_DOWN("Volume -", 25),
    MUTE("Mute", 164),
    DPAD_UP("Up", 19),
    DPAD_DOWN("Down", 20),
    DPAD_LEFT("Left", 21),
    DPAD_RIGHT("Right", 22),
    OK("OK", 23),
    BACK("Back", 4),
    HOME("Home", 3),
    PLAY_PAUSE("Play / Pause", 85),
    PLAY("Play", 126),
    PAUSE("Pause", 127),
    STOP("Stop", 86),
    MENU("Menu", 82),
    SEEK_FORWARD("Seek +10s", 90),
    SEEK_BACK("Seek -10s", 89)
}

enum class TvAppTarget(
    val label: String,
    val dialAppId: String,
    val deepLink: String
) {
    YOUTUBE("YouTube", "YouTube", "https://www.youtube.com"),
    NETFLIX("Netflix", "Netflix", "https://www.netflix.com/title"),
    PRIME("Prime Video", "AmazonInstantVideo", "https://app.primevideo.com"),
    HOTSTAR("Hotstar", "Hotstar", "https://www.hotstar.com/in")
}

sealed interface TvPairingState {
    data object Idle : TvPairingState
    data class Connecting(val host: String, val deviceName: String) : TvPairingState
    data class AwaitingPin(val host: String, val deviceName: String) : TvPairingState
    data class Verifying(val host: String, val deviceName: String) : TvPairingState
    data class Paired(val host: String, val deviceName: String, val message: String) : TvPairingState
    data class Error(val host: String, val message: String) : TvPairingState
}

/**
 * Pure-Kotlin, zero-dependency Smart TV & Chromecast Control Engine for LAN (no internet needed).
 *
 * Protocol stack (automatically selected per device, all bound to Wi-Fi [Network]):
 * 1) Android TV / Google TV Remote Protocol v2:
 *    - Port 6467 TLS pairing with 6-digit hex PIN (saved once per TV in app storage).
 *    - Port 6466 TLS remote key injection & app deep-link launch (Q65 Smart TV, Sony, TCL, Mi TV, etc.).
 * 2) Chromecast / Google Cast V2 (port 8009 TLS):
 *    - Length-prefixed CastMessage protobuf for CONNECT, LAUNCH (Default Media Receiver CC1AD845),
 *      LOAD (local HTTP stream or remote URL), PLAY, PAUSE, STOP, SEEK, SET_VOLUME, MUTE.
 * 3) DLNA / UPnP SOAP + DIAL HTTP Fallback (No PIN needed):
 *    - RenderingControl (SetVolume, SetMute), AVTransport (Play, Pause, Stop, SetAVTransportURI, Seek),
 *      and DIAL (:8008/apps/<App>) for instant YouTube / Netflix / Prime / Hotstar launch.
 */
object SmartTvControlEngine {

    private const val TAG = "SmartTvControlEngine"
    private const val PREFS_NAME = "smart_tv_control_prefs"
    private const val KEY_PAIRED_HOSTS = "paired_tv_hosts"
    private const val KEY_CLIENT_CERT_DER = "atv_client_cert_der"
    private const val KEY_CLIENT_KEY_DER = "atv_client_key_der"

    private const val CAST_PORT_DEFAULT = 8009
    private const val ATV_REMOTE_PORT_DEFAULT = 6466
    private const val ATV_PAIRING_PORT_DEFAULT = 6467
    private const val DIAL_PORT_DEFAULT = 8008
    private const val DEFAULT_MEDIA_RECEIVER_APP_ID = "CC1AD845"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pairingMutex = Mutex()
    private val remoteMutex = Mutex()
    private val castMutex = Mutex()

    private val _pairingState = MutableStateFlow<TvPairingState>(TvPairingState.Idle)
    val pairingState: StateFlow<TvPairingState> = _pairingState.asStateFlow()

    private val _pairedHosts = MutableStateFlow<Set<String>>(emptySet())
    val pairedHosts: StateFlow<Set<String>> = _pairedHosts.asStateFlow()

    private val _lastStatus = MutableStateFlow<String?>(null)
    val lastStatus: StateFlow<String?> = _lastStatus.asStateFlow()

    @Volatile
    private var prefsLoaded = false

    @Volatile
    private var pairingSocket: SSLSocket? = null

    @Volatile
    private var pairingHost: String = ""

    @Volatile
    private var pairingDeviceName: String = ""

    @Volatile
    private var pairingServerCert: X509Certificate? = null

    @Volatile
    private var pairingClientCert: X509Certificate? = null

    @Volatile
    private var pairingWatchJob: Job? = null

    // Track last known Cast volume per host (0.0..1.0)
    private val castVolumes = mutableMapOf<String, Double>()
    private val castMuted = mutableMapOf<String, Boolean>()
    private val castMediaSessionIds = mutableMapOf<String, Int>()
    private val castTransportIds = mutableMapOf<String, String>()

    fun ensureLoaded(context: Context) {
        if (prefsLoaded) return
        synchronized(this) {
            if (prefsLoaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_PAIRED_HOSTS, "[]").orEmpty()
            val set = runCatching {
                val arr = JSONArray(raw)
                buildSet {
                    for (i in 0 until arr.length()) {
                        val h = arr.optString(i).trim()
                        if (h.isNotBlank()) add(h)
                    }
                }
            }.getOrDefault(emptySet())
            _pairedHosts.value = set
            prefsLoaded = true
        }
    }

    fun isPaired(context: Context, host: String): Boolean {
        ensureLoaded(context)
        return host.trim() in _pairedHosts.value
    }

    fun unpair(context: Context, host: String) {
        ensureLoaded(context)
        val clean = host.trim()
        val updated = _pairedHosts.value - clean
        _pairedHosts.value = updated
        savePairedHosts(context, updated)
        if (_pairingState.value is TvPairingState.Paired &&
            (_pairingState.value as TvPairingState.Paired).host == clean
        ) {
            _pairingState.value = TvPairingState.Idle
        }
    }

    fun resetPairingState() {
        closePairingSocket()
        _pairingState.value = TvPairingState.Idle
    }

    private fun savePairedHosts(context: Context, hosts: Set<String>) {
        val arr = JSONArray()
        hosts.forEach { arr.put(it) }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PAIRED_HOSTS, arr.toString())
            .apply()
    }

    private fun markHostPaired(context: Context, host: String) {
        ensureLoaded(context)
        val updated = _pairedHosts.value + host.trim()
        _pairedHosts.value = updated
        savePairedHosts(context, updated)
    }

    /**
     * Initiates Android TV Remote v2 TLS pairing on port `6467`.
     * Once connected and options acknowledged, the TV shows a 6-digit hex code and
     * [pairingState] transitions to [TvPairingState.AwaitingPin].
     */
    fun startPairing(
        context: Context,
        host: String,
        deviceName: String,
        pairingPort: Int = ATV_PAIRING_PORT_DEFAULT
    ) {
        val appCtx = context.applicationContext
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) {
            _pairingState.value = TvPairingState.Error(host, "Invalid TV IP address.")
            return
        }
        pairingWatchJob?.cancel()
        pairingWatchJob = scope.launch {
            pairingMutex.withLock {
                closePairingSocket()
                _pairingState.value = TvPairingState.Connecting(cleanHost, deviceName)
                try {
                    ensureLoaded(appCtx)
                    val (clientCert, clientKey) = getOrCreateClientIdentity(appCtx)
                    val sslCtx = buildClientSslContext(clientCert, clientKey)
                    val wifiNet = LocalDeviceController.findWifiNetwork(appCtx)
                    val socket = openTlsSocket(
                        sslCtx = sslCtx,
                        wifiNet = wifiNet,
                        host = cleanHost,
                        port = pairingPort.coerceIn(1, 65535),
                        timeoutMs = 5_000
                    )
                    val serverCert = socket.session.peerCertificates.firstOrNull() as? X509Certificate
                        ?: throw IllegalStateException("TV did not present a TLS certificate.")

                    val out = DataOutputStream(socket.outputStream)
                    val inp = DataInputStream(socket.inputStream)

                    // 1) PairingRequest (outer field 10)
                    val reqBody = ProtoWriter()
                        .writeString(1, "hasini.voice.agent")
                        .writeString(2, "Hasini Voice")
                        .toByteArray()
                    val pairingReq = ProtoWriter()
                        .writeVarint(1, 2) // protocol_version = 2
                        .writeVarint(2, 200) // STATUS_OK
                        .writeBytes(10, reqBody)
                        .toByteArray()
                    writeVarintPrefixed(out, pairingReq)
                    val ack1 = readVarintPrefixed(inp)
                    ensurePairingOk(ack1, "PairingRequest")

                    // 2) PairingOption (outer field 20)
                    val encodingHex = ProtoWriter()
                        .writeVarint(1, 3) // ENCODING_TYPE_HEXADECIMAL
                        .writeVarint(2, 6) // symbol_length = 6
                        .toByteArray()
                    val optionBody = ProtoWriter()
                        .writeBytes(1, encodingHex) // input_encodings
                        .writeVarint(3, 1) // preferred_role = ROLE_TYPE_INPUT
                        .toByteArray()
                    val optionMsg = ProtoWriter()
                        .writeVarint(1, 2)
                        .writeVarint(2, 200)
                        .writeBytes(20, optionBody)
                        .toByteArray()
                    writeVarintPrefixed(out, optionMsg)
                    val ack2 = readVarintPrefixed(inp)
                    ensurePairingOk(ack2, "PairingOption")

                    // 3) PairingConfiguration (outer field 30)
                    val configBody = ProtoWriter()
                        .writeBytes(1, encodingHex) // encoding
                        .writeVarint(2, 1) // client_role = ROLE_TYPE_INPUT
                        .toByteArray()
                    val configMsg = ProtoWriter()
                        .writeVarint(1, 2)
                        .writeVarint(2, 200)
                        .writeBytes(30, configBody)
                        .toByteArray()
                    writeVarintPrefixed(out, configMsg)
                    val ack3 = readVarintPrefixed(inp)
                    ensurePairingOk(ack3, "PairingConfiguration")

                    // Keep socket open waiting for user to enter the 6-digit PIN from TV screen
                    pairingSocket = socket
                    pairingHost = cleanHost
                    pairingDeviceName = deviceName
                    pairingServerCert = serverCert
                    pairingClientCert = clientCert

                    _pairingState.value = TvPairingState.AwaitingPin(cleanHost, deviceName)
                    _lastStatus.value = "Enter the 6-digit code shown on $deviceName."
                } catch (e: Exception) {
                    closePairingSocket()
                    val reason = e.localizedMessage?.take(120) ?: e.javaClass.simpleName
                    Log.w(TAG, "TV pairing start failed for $cleanHost:$pairingPort -> $reason")
                    _pairingState.value = TvPairingState.Error(
                        cleanHost,
                        "Could not open pairing on $deviceName (port $pairingPort). Ensure Android TV Remote Service is active on the same Wi-Fi. ($reason)"
                    )
                }
            }
        }
    }

    /**
     * Completes Android TV Remote v2 pairing using the 6-digit hex PIN displayed on the TV.
     */
    fun submitPairingPin(context: Context, pinRaw: String) {
        val appCtx = context.applicationContext
        val cleanPin = pinRaw.trim().uppercase(Locale.ROOT).filter { it in "0123456789ABCDEF" }
        if (cleanPin.length != 6) {
            _pairingState.value = TvPairingState.Error(
                pairingHost,
                "Please enter the exact 6-character code shown on your TV."
            )
            return
        }
        scope.launch {
            pairingMutex.withLock {
                val socket = pairingSocket
                val serverCert = pairingServerCert
                val clientCert = pairingClientCert
                val host = pairingHost
                val name = pairingDeviceName
                if (socket == null || socket.isClosed || serverCert == null || clientCert == null) {
                    _pairingState.value = TvPairingState.Error(
                        host,
                        "Pairing session expired. Tap Pair PIN again."
                    )
                    return@withLock
                }
                _pairingState.value = TvPairingState.Verifying(host, name)
                try {
                    val secret = computePairingSecret(clientCert, serverCert, cleanPin)
                    val secretBody = ProtoWriter().writeBytes(1, secret).toByteArray()
                    val secretMsg = ProtoWriter()
                        .writeVarint(1, 2)
                        .writeVarint(2, 200)
                        .writeBytes(40, secretBody) // pairing_secret
                        .toByteArray()

                    val out = DataOutputStream(socket.outputStream)
                    val inp = DataInputStream(socket.inputStream)
                    writeVarintPrefixed(out, secretMsg)
                    val ack = readVarintPrefixed(inp)
                    ensurePairingOk(ack, "PairingSecret")

                    markHostPaired(appCtx, host)
                    closePairingSocket()
                    val msg = "$name paired! Voice & remote controls now work instantly over Wi-Fi."
                    _pairingState.value = TvPairingState.Paired(host, name, msg)
                    _lastStatus.value = msg
                } catch (e: Exception) {
                    closePairingSocket()
                    val reason = e.localizedMessage?.take(100) ?: e.javaClass.simpleName
                    Log.w(TAG, "PIN verify failed for $host: $reason")
                    _pairingState.value = TvPairingState.Error(
                        host,
                        "PIN rejected by $name. Double-check the 6-digit code and try again."
                    )
                }
            }
        }
    }

    /**
     * Unified smart TV command dispatcher:
     * 1) Android TV Remote v2 (port 6466) if paired.
     * 2) CastV2 (port 8009) for Play/Pause/Stop/Seek/Volume/Mute when media session or Cast is open.
     * 3) DLNA / UPnP SOAP RenderingControl & AVTransport fallback (no PIN needed).
     */
    suspend fun sendCommand(
        context: Context,
        device: LocalDevice,
        command: TvRemoteCommand
    ): LocalControlResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)

        // 1) Try paired Android TV Remote Protocol v2 first
        if (device.host in _pairedHosts.value) {
            val remoteRes = sendAtvRemoteKey(appCtx, device.host, device.remotePort, command.keyCode, command.label, device.name)
            if (remoteRes.succeeded) {
                _lastStatus.value = remoteRes.message
                return@withContext remoteRes
            }
            Log.w(TAG, "Remote v2 failed for ${device.name}, falling back: ${remoteRes.message}")
        }

        // 2) Try CastV2 for media & audio controls if applicable
        val isCastFriendly = command in setOf(
            TvRemoteCommand.PLAY, TvRemoteCommand.PAUSE, TvRemoteCommand.PLAY_PAUSE,
            TvRemoteCommand.STOP, TvRemoteCommand.VOLUME_UP, TvRemoteCommand.VOLUME_DOWN,
            TvRemoteCommand.MUTE, TvRemoteCommand.SEEK_FORWARD, TvRemoteCommand.SEEK_BACK
        )
        if (isCastFriendly && device.castPort in 1..65535) {
            val castRes = sendCastControlCommand(appCtx, device.host, device.castPort, device.name, command)
            if (castRes.succeeded) {
                _lastStatus.value = castRes.message
                return@withContext castRes
            }
        }

        // 3) Try DLNA / UPnP SOAP RenderingControl & AVTransport fallback (no PIN needed)
        val dlnaRes = sendDlnaCommandFallback(appCtx, device, command)
        if (dlnaRes.succeeded) {
            _lastStatus.value = dlnaRes.message
            return@withContext dlnaRes
        }

        // 4) Actionable fallback hint
        val hint = if (device.host !in _pairedHosts.value) {
            "${device.name} needs 1-time PIN pairing for ${command.label}. Tap the TV card → Pair PIN."
        } else {
            dlnaRes.message.ifBlank { "Could not send ${command.label} to ${device.name} on Wi-Fi." }
        }
        _lastStatus.value = hint
        LocalControlResult(false, hint)
    }

    /**
     * Launches YouTube, Netflix, Prime Video, or Hotstar on a Smart TV:
     * 1) Android TV Remote v2 `RemoteAppLinkLaunchRequest` if paired.
     * 2) DIAL HTTP POST (`http://<host>:8008/apps/<AppId>`) fallback (no PIN needed).
     */
    suspend fun launchTvApp(
        context: Context,
        device: LocalDevice,
        app: TvAppTarget
    ): LocalControlResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)

        if (device.host in _pairedHosts.value) {
            val res = sendAtvAppLaunch(appCtx, device.host, device.remotePort, app, device.name)
            if (res.succeeded) {
                _lastStatus.value = res.message
                return@withContext res
            }
        }

        // DIAL fallback (works on most Smart TVs without pairing)
        val dialRes = sendDialLaunch(appCtx, device.host, device.dialPort, app, device.name)
        _lastStatus.value = dialRes.message
        dialRes
    }

    /**
     * Casts a local HTTP stream URL or remote video/audio URL to a TV via:
     * 1) Chromecast CastV2 (port 8009 Default Media Receiver `CC1AD845`)
     * 2) DLNA AVTransport (`SetAVTransportURI` + `Play`) fallback.
     */
    suspend fun castMedia(
        context: Context,
        device: LocalDevice,
        mediaUrl: String,
        title: String = "Hasini Cast",
        mimeType: String = "video/mp4"
    ): LocalControlResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        // Try Chromecast V2 first if Cast port seems available
        val castRes = castMediaViaCastV2(
            context = appCtx,
            host = device.host,
            port = device.castPort,
            deviceName = device.name,
            mediaUrl = mediaUrl,
            title = title,
            mimeType = mimeType
        )
        if (castRes.succeeded) {
            _lastStatus.value = castRes.message
            return@withContext castRes
        }

        // Fallback to DLNA/UPnP AVTransport if URL exists
        if (device.avTransportUrl.isNotBlank()) {
            val discovered = DiscoveredLanDevice(
                name = device.name,
                host = device.host,
                port = device.port,
                type = device.type,
                serviceType = device.serviceType,
                source = device.discoveredVia,
                avTransportUrl = device.avTransportUrl
            )
            val dlnaRes = CastAndMirrorManager.castToDlnaTv(appCtx, discovered, mediaUrl, title, mimeType)
            _lastStatus.value = dlnaRes.message
            return@withContext dlnaRes
        }

        _lastStatus.value = castRes.message
        castRes
    }

    // -------------------------------------------------------------------------
    // Android TV Remote Protocol v2 (port 6466)
    // -------------------------------------------------------------------------

    private suspend fun sendAtvRemoteKey(
        context: Context,
        host: String,
        port: Int,
        keyCode: Int,
        label: String,
        deviceName: String
    ): LocalControlResult = remoteMutex.withLock {
        var socket: SSLSocket? = null
        try {
            val (clientCert, clientKey) = getOrCreateClientIdentity(context)
            val sslCtx = buildClientSslContext(clientCert, clientKey)
            val wifiNet = LocalDeviceController.findWifiNetwork(context)
            socket = openTlsSocket(sslCtx, wifiNet, host, port.coerceIn(1, 65535), 3_500)
            val out = DataOutputStream(socket.outputStream)
            val inp = DataInputStream(socket.inputStream)

            performAtvRemoteHandshake(out, inp)

            // RemoteKeyInject (field 10): key_code=1, direction=3 (SHORT press)
            val keyInject = ProtoWriter()
                .writeVarint(1, keyCode)
                .writeVarint(2, 3) // DIRECTION_SHORT
                .toByteArray()
            val msg = ProtoWriter().writeBytes(10, keyInject).toByteArray()
            writeVarintPrefixed(out, msg)
            out.flush()
            delay(80L)
            LocalControlResult(true, "$deviceName → $label sent via Android TV Remote.")
        } catch (e: Exception) {
            val reason = e.localizedMessage?.take(90) ?: e.javaClass.simpleName
            LocalControlResult(false, "Remote v2 error on $deviceName: $reason")
        } finally {
            runCatching { socket?.close() }
        }
    }

    private suspend fun sendAtvAppLaunch(
        context: Context,
        host: String,
        port: Int,
        app: TvAppTarget,
        deviceName: String
    ): LocalControlResult = remoteMutex.withLock {
        var socket: SSLSocket? = null
        try {
            val (clientCert, clientKey) = getOrCreateClientIdentity(context)
            val sslCtx = buildClientSslContext(clientCert, clientKey)
            val wifiNet = LocalDeviceController.findWifiNetwork(context)
            socket = openTlsSocket(sslCtx, wifiNet, host, port.coerceIn(1, 65535), 3_500)
            val out = DataOutputStream(socket.outputStream)
            val inp = DataInputStream(socket.inputStream)

            performAtvRemoteHandshake(out, inp)

            // RemoteAppLinkLaunchRequest (field 90): app_link = 1
            val body = ProtoWriter().writeString(1, app.deepLink).toByteArray()
            val msg = ProtoWriter().writeBytes(90, body).toByteArray()
            writeVarintPrefixed(out, msg)
            out.flush()
            delay(100L)
            LocalControlResult(true, "Opened ${app.label} on $deviceName.")
        } catch (e: Exception) {
            val reason = e.localizedMessage?.take(90) ?: e.javaClass.simpleName
            LocalControlResult(false, "App launch error on $deviceName: $reason")
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun performAtvRemoteHandshake(out: DataOutputStream, inp: DataInputStream) {
        // RemoteDeviceInfo inside RemoteConfigure (field 1)
        val devInfo = ProtoWriter()
            .writeString(1, "Hasini")
            .writeString(2, "OPPO")
            .writeVarint(3, 1) // unknown1 = 1
            .writeString(4, "1") // unknown2 = "1"
            .writeString(5, "hasini.voice.agent")
            .writeString(6, "2.0.0")
            .toByteArray()
        val cfg = ProtoWriter()
            .writeVarint(1, 622) // code1
            .writeBytes(2, devInfo)
            .toByteArray()
        writeVarintPrefixed(out, ProtoWriter().writeBytes(1, cfg).toByteArray())

        // Respond briefly to TV RemoteConfigure / RemoteSetActive / RemotePingRequest
        repeat(3) {
            val packet = runCatching { readVarintPrefixed(inp) }.getOrNull() ?: return@repeat
            val pingVal = extractSubMessageFieldVarint(packet, 8, 1) // remote_ping_request = 8
            if (pingVal != null) {
                val pong = ProtoWriter().writeVarint(1, pingVal.toInt()).toByteArray()
                writeVarintPrefixed(out, ProtoWriter().writeBytes(9, pong).toByteArray())
            }
            if (hasTopLevelField(packet, 2)) {
                val active = ProtoWriter().writeVarint(1, 622).toByteArray()
                writeVarintPrefixed(out, ProtoWriter().writeBytes(2, active).toByteArray())
                return
            }
        }
    }

    // -------------------------------------------------------------------------
    // Chromecast / Google Cast V2 (port 8009 TLS)
    // -------------------------------------------------------------------------

    private suspend fun castMediaViaCastV2(
        context: Context,
        host: String,
        port: Int,
        deviceName: String,
        mediaUrl: String,
        title: String,
        mimeType: String
    ): LocalControlResult = castMutex.withLock {
        var socket: SSLSocket? = null
        try {
            val sslCtx = buildTrustAllSslContext()
            val wifiNet = LocalDeviceController.findWifiNetwork(context)
            socket = openTlsSocket(sslCtx, wifiNet, host, port.coerceIn(1, 65535), 4_000)
            val out = DataOutputStream(socket.outputStream)
            val inp = DataInputStream(socket.inputStream)

            // 1) Connect to receiver-0
            sendCastMessage(out, "sender-0", "receiver-0", "urn:x-cast:com.google.cast.tp.connection", """{"type":"CONNECT"}""")
            // 2) Launch Default Media Receiver (CC1AD845)
            sendCastMessage(
                out, "sender-0", "receiver-0", "urn:x-cast:com.google.cast.receiver",
                """{"type":"LAUNCH","appId":"$DEFAULT_MEDIA_RECEIVER_APP_ID","requestId":1}"""
            )
            // Wait for RECEIVER_STATUS with transportId
            var transportId: String? = null
            val deadline = System.currentTimeMillis() + 5_000L
            while (System.currentTimeMillis() < deadline && transportId == null) {
                val resp = readCastMessage(inp) ?: break
                if (resp.contains("PING")) {
                    sendCastMessage(out, "sender-0", "receiver-0", "urn:x-cast:com.google.cast.tp.heartbeat", """{"type":"PONG"}""")
                }
                if (resp.contains("transportId") && resp.contains(DEFAULT_MEDIA_RECEIVER_APP_ID)) {
                    transportId = runCatching {
                        val json = JSONObject(resp)
                        val apps = json.optJSONObject("status")?.optJSONArray("applications")
                        var found: String? = null
                        if (apps != null) {
                            for (i in 0 until apps.length()) {
                                val app = apps.optJSONObject(i) ?: continue
                                if (app.optString("appId") == DEFAULT_MEDIA_RECEIVER_APP_ID) {
                                    found = app.optString("transportId").ifBlank { null }
                                    break
                                }
                            }
                        }
                        found
                    }.getOrNull()
                }
            }
            val tid = transportId ?: castTransportIds[host]
                ?: return@withLock LocalControlResult(false, "Cast receiver did not launch on $deviceName.")
            castTransportIds[host] = tid

            // 3) Connect to the launched app transportId
            sendCastMessage(out, "sender-0", tid, "urn:x-cast:com.google.cast.tp.connection", """{"type":"CONNECT"}""")
            // 4) LOAD media
            val safeTitle = JSONObject.quote(title.ifBlank { "Hasini Cast" })
            val safeUrl = JSONObject.quote(mediaUrl)
            val safeMime = JSONObject.quote(mimeType.ifBlank { "video/mp4" })
            val loadPayload = """{"type":"LOAD","requestId":2,"autoplay":true,"currentTime":0,"media":{"contentId":$safeUrl,"streamType":"BUFFERED","contentType":$safeMime,"metadata":{"metadataType":0,"title":$safeTitle}}}"""
            sendCastMessage(out, "sender-0", tid, "urn:x-cast:com.google.cast.media", loadPayload)

            // Briefly grab mediaSessionId
            val mediaDeadline = System.currentTimeMillis() + 2_500L
            while (System.currentTimeMillis() < mediaDeadline) {
                val resp = runCatching { readCastMessage(inp) }.getOrNull() ?: break
                if (resp.contains("mediaSessionId")) {
                    val msid = runCatching {
                        val status = JSONObject(resp).optJSONArray("status")
                        status?.optJSONObject(0)?.optInt("mediaSessionId", -1)?.takeIf { it >= 0 }
                    }.getOrNull()
                    if (msid != null) {
                        castMediaSessionIds[host] = msid
                        break
                    }
                }
            }
            LocalControlResult(true, "Casting \"$title\" to $deviceName via Chromecast.")
        } catch (e: Exception) {
            val reason = e.localizedMessage?.take(90) ?: e.javaClass.simpleName
            LocalControlResult(false, "Chromecast unavailable on $deviceName: $reason")
        } finally {
            runCatching { socket?.close() }
        }
    }

    private suspend fun sendCastControlCommand(
        context: Context,
        host: String,
        port: Int,
        deviceName: String,
        command: TvRemoteCommand
    ): LocalControlResult = castMutex.withLock {
        var socket: SSLSocket? = null
        try {
            val sslCtx = buildTrustAllSslContext()
            val wifiNet = LocalDeviceController.findWifiNetwork(context)
            socket = openTlsSocket(sslCtx, wifiNet, host, port.coerceIn(1, 65535), 2_200)
            val out = DataOutputStream(socket.outputStream)
            val inp = DataInputStream(socket.inputStream)

            sendCastMessage(out, "sender-0", "receiver-0", "urn:x-cast:com.google.cast.tp.connection", """{"type":"CONNECT"}""")

            when (command) {
                TvRemoteCommand.VOLUME_UP, TvRemoteCommand.VOLUME_DOWN, TvRemoteCommand.MUTE -> {
                    // Query current receiver status first if possible
                    sendCastMessage(out, "sender-0", "receiver-0", "urn:x-cast:com.google.cast.receiver", """{"type":"GET_STATUS","requestId":1}""")
                    var currentVol = castVolumes[host] ?: 0.5
                    var currentMuted = castMuted[host] ?: false
                    runCatching {
                        val resp = readCastMessage(inp)
                        if (resp != null && resp.contains("volume")) {
                            val volObj = JSONObject(resp).optJSONObject("status")?.optJSONObject("volume")
                            if (volObj != null) {
                                currentVol = volObj.optDouble("level", currentVol)
                                currentMuted = volObj.optBoolean("muted", currentMuted)
                            }
                        }
                    }
                    val payload = when (command) {
                        TvRemoteCommand.VOLUME_UP -> {
                            val next = (currentVol + 0.1).coerceIn(0.0, 1.0)
                            castVolumes[host] = next
                            castMuted[host] = false
                            """{"type":"SET_VOLUME","requestId":2,"volume":{"level":${String.format(Locale.US, "%.2f", next)},"muted":false}}"""
                        }
                        TvRemoteCommand.VOLUME_DOWN -> {
                            val next = (currentVol - 0.1).coerceIn(0.0, 1.0)
                            castVolumes[host] = next
                            """{"type":"SET_VOLUME","requestId":2,"volume":{"level":${String.format(Locale.US, "%.2f", next)}}}"""
                        }
                        else -> {
                            val nextMuted = !currentMuted
                            castMuted[host] = nextMuted
                            """{"type":"SET_VOLUME","requestId":2,"volume":{"muted":$nextMuted}}"""
                        }
                    }
                    sendCastMessage(out, "sender-0", "receiver-0", "urn:x-cast:com.google.cast.receiver", payload)
                    LocalControlResult(true, "$deviceName → ${command.label} sent via Chromecast.")
                }

                TvRemoteCommand.PLAY, TvRemoteCommand.PAUSE, TvRemoteCommand.PLAY_PAUSE,
                TvRemoteCommand.STOP, TvRemoteCommand.SEEK_FORWARD, TvRemoteCommand.SEEK_BACK -> {
                    val tid = castTransportIds[host]
                        ?: return@withLock LocalControlResult(false, "No active Cast session on $deviceName.")
                    val msid = castMediaSessionIds[host] ?: 1
                    sendCastMessage(out, "sender-0", tid, "urn:x-cast:com.google.cast.tp.connection", """{"type":"CONNECT"}""")
                    val typePayload = when (command) {
                        TvRemoteCommand.PLAY -> """{"type":"PLAY","mediaSessionId":$msid,"requestId":3}"""
                        TvRemoteCommand.PAUSE, TvRemoteCommand.PLAY_PAUSE -> """{"type":"PAUSE","mediaSessionId":$msid,"requestId":3}"""
                        TvRemoteCommand.STOP -> """{"type":"STOP","mediaSessionId":$msid,"requestId":3}"""
                        TvRemoteCommand.SEEK_FORWARD -> """{"type":"SEEK","mediaSessionId":$msid,"relativeTime":10,"requestId":3}"""
                        else -> """{"type":"SEEK","mediaSessionId":$msid,"relativeTime":-10,"requestId":3}"""
                    }
                    sendCastMessage(out, "sender-0", tid, "urn:x-cast:com.google.cast.media", typePayload)
                    LocalControlResult(true, "$deviceName → ${command.label} sent via Chromecast.")
                }

                else -> LocalControlResult(false, "${command.label} not supported over CastV2.")
            }
        } catch (e: Exception) {
            val reason = e.localizedMessage?.take(80) ?: e.javaClass.simpleName
            LocalControlResult(false, "CastV2 control failed: $reason")
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun sendCastMessage(
        out: DataOutputStream,
        sourceId: String,
        destinationId: String,
        namespace: String,
        payloadUtf8: String
    ) {
        val pb = ProtoWriter()
            .writeVarint(1, 0) // CASTV2_1_0
            .writeString(2, sourceId)
            .writeString(3, destinationId)
            .writeString(4, namespace)
            .writeVarint(5, 0) // payload_type = STRING
            .writeString(6, payloadUtf8)
            .toByteArray()
        out.writeInt(pb.size) // big-endian 4-byte length
        out.write(pb)
        out.flush()
    }

    private fun readCastMessage(inp: DataInputStream): String? {
        val len = inp.readInt()
        if (len <= 0 || len > 512 * 1024) return null
        val buf = ByteArray(len)
        inp.readFully(buf)
        return extractProtoString(buf, 6) // payload_utf8
    }

    // -------------------------------------------------------------------------
    // DLNA / UPnP SOAP + DIAL Fallback (No PIN Needed)
    // -------------------------------------------------------------------------

    private suspend fun sendDlnaCommandFallback(
        context: Context,
        device: LocalDevice,
        command: TvRemoteCommand
    ): LocalControlResult {
        val wifiNet = LocalDeviceController.findWifiNetwork(context)
        val rcUrl = device.renderingControlUrl.trim()
        val avUrl = device.avTransportUrl.trim()

        return when (command) {
            TvRemoteCommand.VOLUME_UP, TvRemoteCommand.VOLUME_DOWN -> {
                if (rcUrl.isBlank()) {
                    return LocalControlResult(false, "${device.name} has no DLNA volume endpoint.")
                }
                val current = queryDlnaVolume(wifiNet, rcUrl) ?: 35
                val next = if (command == TvRemoteCommand.VOLUME_UP) {
                    (current + 8).coerceAtMost(100)
                } else {
                    (current - 8).coerceAtLeast(0)
                }
                val body = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:SetVolume xmlns:u="urn:schemas-upnp-org:service:RenderingControl:1"><InstanceID>0</InstanceID><Channel>Master</Channel><DesiredVolume>$next</DesiredVolume></u:SetVolume></s:Body></s:Envelope>"""
                val res = postSoap(wifiNet, rcUrl, "urn:schemas-upnp-org:service:RenderingControl:1#SetVolume", body)
                if (res.succeeded) LocalControlResult(true, "${device.name} volume set to $next%.")
                else res
            }

            TvRemoteCommand.MUTE -> {
                if (rcUrl.isBlank()) {
                    return LocalControlResult(false, "${device.name} has no DLNA mute endpoint.")
                }
                val nextMute = !(castMuted[device.host] ?: false)
                castMuted[device.host] = nextMute
                val muteVal = if (nextMute) "1" else "0"
                val body = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:SetMute xmlns:u="urn:schemas-upnp-org:service:RenderingControl:1"><InstanceID>0</InstanceID><Channel>Master</Channel><DesiredMute>$muteVal</DesiredMute></u:SetMute></s:Body></s:Envelope>"""
                val res = postSoap(wifiNet, rcUrl, "urn:schemas-upnp-org:service:RenderingControl:1#SetMute", body)
                if (res.succeeded) LocalControlResult(true, "${device.name} ${if (nextMute) "muted" else "unmuted"}.")
                else res
            }

            TvRemoteCommand.PLAY, TvRemoteCommand.PLAY_PAUSE -> {
                if (avUrl.isBlank()) return LocalControlResult(false, "${device.name} has no DLNA Play endpoint.")
                val body = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:Play xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID><Speed>1</Speed></u:Play></s:Body></s:Envelope>"""
                postSoap(wifiNet, avUrl, "urn:schemas-upnp-org:service:AVTransport:1#Play", body)
            }

            TvRemoteCommand.PAUSE -> {
                if (avUrl.isBlank()) return LocalControlResult(false, "${device.name} has no DLNA Pause endpoint.")
                val body = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:Pause xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID></u:Pause></s:Body></s:Envelope>"""
                postSoap(wifiNet, avUrl, "urn:schemas-upnp-org:service:AVTransport:1#Pause", body)
            }

            TvRemoteCommand.STOP -> {
                if (avUrl.isBlank()) return LocalControlResult(false, "${device.name} has no DLNA Stop endpoint.")
                val body = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:Stop xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID></u:Stop></s:Body></s:Envelope>"""
                postSoap(wifiNet, avUrl, "urn:schemas-upnp-org:service:AVTransport:1#Stop", body)
            }

            else -> LocalControlResult(false, "${command.label} requires Android TV Remote pairing.")
        }
    }

    private fun queryDlnaVolume(wifiNet: Network?, rcUrl: String): Int? = runCatching {
        val body = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:GetVolume xmlns:u="urn:schemas-upnp-org:service:RenderingControl:1"><InstanceID>0</InstanceID><Channel>Master</Channel></u:GetVolume></s:Body></s:Envelope>"""
        val url = URL(rcUrl)
        val conn = (if (wifiNet != null) wifiNet.openConnection(url) else url.openConnection()) as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 2_000
        conn.readTimeout = 2_000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
        conn.setRequestProperty("SOAPACTION", "\"urn:schemas-upnp-org:service:RenderingControl:1#GetVolume\"")
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        Regex("""<CurrentVolume[^>]*>\s*(\d+)\s*</CurrentVolume>""", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.toIntOrNull()
    }.getOrNull()

    private fun postSoap(
        wifiNet: Network?,
        controlUrl: String,
        soapAction: String,
        xmlBody: String
    ): LocalControlResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(controlUrl)
            conn = (if (wifiNet != null) wifiNet.openConnection(url) else url.openConnection()) as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 2_500
            conn.readTimeout = 3_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            conn.setRequestProperty("SOAPACTION", "\"$soapAction\"")
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(xmlBody) }
            val code = conn.responseCode
            if (code in 200..299) {
                LocalControlResult(true, "DLNA command sent (HTTP $code).", code)
            } else {
                LocalControlResult(false, "TV returned HTTP $code for DLNA command.", code)
            }
        } catch (e: Exception) {
            LocalControlResult(false, "DLNA request failed: ${e.localizedMessage?.take(80) ?: e.javaClass.simpleName}")
        } finally {
            conn?.disconnect()
        }
    }

    private fun sendDialLaunch(
        context: Context,
        host: String,
        dialPort: Int,
        app: TvAppTarget,
        deviceName: String
    ): LocalControlResult {
        val wifiNet = LocalDeviceController.findWifiNetwork(context)
        val urlStr = "http://$host:${dialPort.coerceIn(1, 65535)}/apps/${app.dialAppId}"
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            conn = (if (wifiNet != null) wifiNet.openConnection(url) else url.openConnection()) as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 2_500
            conn.readTimeout = 3_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write("") }
            val code = conn.responseCode
            if (code in 200..299) {
                LocalControlResult(true, "Opened ${app.label} on $deviceName via DIAL.", code)
            } else {
                LocalControlResult(
                    false,
                    "${app.label} launch via DIAL returned HTTP $code on $deviceName. Pair TV PIN for full control.",
                    code
                )
            }
        } catch (e: Exception) {
            LocalControlResult(
                false,
                "Could not launch ${app.label} on $deviceName without pairing. Tap Pair PIN once to enable full remote."
            )
        } finally {
            conn?.disconnect()
        }
    }

    // -------------------------------------------------------------------------
    // TLS, Self-Signed Client Cert (pure Java/DER), Pairing Secret & Protobuf
    // -------------------------------------------------------------------------

    private fun closePairingSocket() {
        runCatching { pairingSocket?.close() }
        pairingSocket = null
    }

    private fun openTlsSocket(
        sslCtx: SSLContext,
        wifiNet: Network?,
        host: String,
        port: Int,
        timeoutMs: Int
    ): SSLSocket {
        val raw = if (wifiNet != null) wifiNet.socketFactory.createSocket() else Socket()
        raw.soTimeout = timeoutMs
        raw.connect(InetSocketAddress(host, port), timeoutMs)
        val sslSocket = sslCtx.socketFactory.createSocket(raw, host, port, true) as SSLSocket
        sslSocket.soTimeout = timeoutMs
        sslSocket.startHandshake()
        return sslSocket
    }

    private fun buildTrustAllSslContext(): SSLContext {
        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        })
        return SSLContext.getInstance("TLS").apply {
            init(null, trustAll, SecureRandom())
        }
    }

    private fun buildClientSslContext(cert: X509Certificate, privateKey: PrivateKey): SSLContext {
        val ks = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setKeyEntry("hasini_atv", privateKey, charArrayOf(), arrayOf(cert))
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(ks, charArrayOf())
        }
        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        })
        return SSLContext.getInstance("TLS").apply {
            init(kmf.keyManagers, trustAll, SecureRandom())
        }
    }

    private fun computePairingSecret(
        clientCert: X509Certificate,
        serverCert: X509Certificate,
        hexPin: String
    ): ByteArray {
        val clientKey = clientCert.publicKey as RSAPublicKey
        val serverKey = serverCert.publicKey as RSAPublicKey
        val md = MessageDigest.getInstance("SHA-256")
        md.update(stripLeadingZero(clientKey.modulus.toByteArray()))
        md.update(stripLeadingZero(clientKey.publicExponent.toByteArray()))
        md.update(stripLeadingZero(serverKey.modulus.toByteArray()))
        md.update(stripLeadingZero(serverKey.publicExponent.toByteArray()))
        val codeBytes = byteArrayOf(
            hexPin.substring(0, 2).toInt(16).toByte(),
            hexPin.substring(2, 4).toInt(16).toByte(),
            hexPin.substring(4, 6).toInt(16).toByte()
        )
        // Android TV Remote v2 expects bytes [1..2] of the hex code in SHA-256 secret
        md.update(byteArrayOf(codeBytes[1], codeBytes[2]))
        return md.digest()
    }

    private fun stripLeadingZero(bytes: ByteArray): ByteArray =
        if (bytes.size > 1 && bytes[0].toInt() == 0) bytes.copyOfRange(1, bytes.size) else bytes

    private fun getOrCreateClientIdentity(context: Context): Pair<X509Certificate, PrivateKey> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedCertB64 = prefs.getString(KEY_CLIENT_CERT_DER, null)
        val savedKeyB64 = prefs.getString(KEY_CLIENT_KEY_DER, null)
        if (!savedCertB64.isNullOrBlank() && !savedKeyB64.isNullOrBlank()) {
            val loaded = runCatching {
                val certBytes = Base64.decode(savedCertB64, Base64.NO_WRAP)
                val keyBytes = Base64.decode(savedKeyB64, Base64.NO_WRAP)
                val cert = CertificateFactory.getInstance("X.509")
                    .generateCertificate(certBytes.inputStream()) as X509Certificate
                val key = KeyFactory.getInstance("RSA")
                    .generatePrivate(PKCS8EncodedKeySpec(keyBytes))
                cert to key
            }.getOrNull()
            if (loaded != null) return loaded
        }

        // Generate fresh RSA-2048 key pair + minimal DER-encoded self-signed X.509 v3 cert
        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val pair = kpg.generateKeyPair()
        val certDer = buildSelfSignedX509Der(pair, "Hasini Voice Agent")
        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(certDer.inputStream()) as X509Certificate
        prefs.edit()
            .putString(KEY_CLIENT_CERT_DER, Base64.encodeToString(certDer, Base64.NO_WRAP))
            .putString(KEY_CLIENT_KEY_DER, Base64.encodeToString(pair.private.encoded, Base64.NO_WRAP))
            .apply()
        return cert to pair.private
    }

    /**
     * Minimal ASN.1 DER X.509 v3 self-signed certificate builder (zero external libraries).
     */
    private fun buildSelfSignedX509Der(keyPair: KeyPair, commonName: String): ByteArray {
        val sha256WithRsaAlgId = derSeq(
            derOid(byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)),
            byteArrayOf(0x05, 0x00) // NULL
        )
        val cnAttr = derSet(
            derSeq(
                derOid(byteArrayOf(0x55, 0x04, 0x03)), // commonName
                derUtf8String(commonName)
            )
        )
        val name = derSeq(cnAttr)
        val now = System.currentTimeMillis()
        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val notBefore = derUtcTime(fmt.format(Date(now - 86_400_000L)))
        val notAfter = derUtcTime(fmt.format(Date(now + 10L * 365L * 86_400_000L)))
        val validity = derSeq(notBefore, notAfter)
        val version = derExplicitTag(0, derInteger(BigInteger.valueOf(2))) // v3
        val serial = derInteger(BigInteger(64, SecureRandom()).abs().add(BigInteger.ONE))
        val spki = keyPair.public.encoded

        val tbs = derSeq(version, serial, sha256WithRsaAlgId, name, validity, name, spki)
        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(keyPair.private)
        signer.update(tbs)
        val sigBytes = signer.sign()
        val sigBitString = derBitString(sigBytes)
        return derSeq(tbs, sha256WithRsaAlgId, sigBitString)
    }

    private fun derSeq(vararg items: ByteArray): ByteArray = derWrap(0x30, concat(*items))
    private fun derSet(vararg items: ByteArray): ByteArray = derWrap(0x31, concat(*items))
    private fun derExplicitTag(tag: Int, content: ByteArray): ByteArray = derWrap(0xA0 + tag, content)
    private fun derOid(bytes: ByteArray): ByteArray = derWrap(0x06, bytes)
    private fun derUtf8String(s: String): ByteArray = derWrap(0x0C, s.toByteArray(Charsets.UTF_8))
    private fun derUtcTime(s: String): ByteArray = derWrap(0x17, s.toByteArray(Charsets.US_ASCII))
    private fun derInteger(v: BigInteger): ByteArray = derWrap(0x02, v.toByteArray())
    private fun derBitString(bytes: ByteArray): ByteArray = derWrap(0x03, byteArrayOf(0x00) + bytes)

    private fun derWrap(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = content.size
        when {
            len < 128 -> out.write(len)
            len < 256 -> {
                out.write(0x81)
                out.write(len)
            }
            len < 65536 -> {
                out.write(0x82)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            else -> {
                out.write(0x83)
                out.write((len shr 16) and 0xFF)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(content)
        return out.toByteArray()
    }

    private fun concat(vararg arrays: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        arrays.forEach { out.write(it) }
        return out.toByteArray()
    }

    private fun writeVarintPrefixed(out: DataOutputStream, payload: ByteArray) {
        var v = payload.size
        while ((v and 0x7F.inv()) != 0) {
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        out.write(v)
        out.write(payload)
        out.flush()
    }

    private fun readVarintPrefixed(inp: DataInputStream): ByteArray {
        var len = 0
        var shift = 0
        while (shift < 35) {
            val b = inp.readUnsignedByte()
            len = len or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) break
            shift += 7
        }
        if (len <= 0 || len > 128 * 1024) {
            throw IllegalStateException("Invalid protobuf frame length: $len")
        }
        val buf = ByteArray(len)
        inp.readFully(buf)
        return buf
    }

    private fun ensurePairingOk(frame: ByteArray, step: String) {
        val status = extractProtoVarint(frame, 2)
        if (status != null && status != 200L) {
            throw IllegalStateException("$step returned status $status")
        }
    }

    private class ProtoWriter {
        private val out = ByteArrayOutputStream()

        fun writeVarint(field: Int, value: Int): ProtoWriter {
            writeRawVarint((field shl 3) or 0)
            writeRawVarint(value)
            return this
        }

        fun writeBytes(field: Int, data: ByteArray): ProtoWriter {
            writeRawVarint((field shl 3) or 2)
            writeRawVarint(data.size)
            out.write(data)
            return this
        }

        fun writeString(field: Int, text: String): ProtoWriter =
            writeBytes(field, text.toByteArray(Charsets.UTF_8))

        fun toByteArray(): ByteArray = out.toByteArray()

        private fun writeRawVarint(value: Int) {
            var v = value
            while ((v and 0x7F.inv()) != 0) {
                out.write((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            out.write(v)
        }
    }

    private fun extractProtoVarint(data: ByteArray, targetField: Int): Long? {
        var pos = 0
        while (pos < data.size) {
            val (tag, next1) = readRawVarint(data, pos) ?: return null
            pos = next1
            val field = (tag ushr 3).toInt()
            val wire = (tag and 0x07).toInt()
            when (wire) {
                0 -> {
                    val (valLong, next2) = readRawVarint(data, pos) ?: return null
                    if (field == targetField) return valLong
                    pos = next2
                }
                2 -> {
                    val (len, next2) = readRawVarint(data, pos) ?: return null
                    pos = next2 + len.toInt()
                }
                5 -> pos += 4
                1 -> pos += 8
                else -> return null
            }
        }
        return null
    }

    private fun extractProtoString(data: ByteArray, targetField: Int): String? {
        val bytes = extractProtoBytes(data, targetField) ?: return null
        return String(bytes, Charsets.UTF_8)
    }

    private fun extractProtoBytes(data: ByteArray, targetField: Int): ByteArray? {
        var pos = 0
        while (pos < data.size) {
            val (tag, next1) = readRawVarint(data, pos) ?: return null
            pos = next1
            val field = (tag ushr 3).toInt()
            val wire = (tag and 0x07).toInt()
            when (wire) {
                0 -> {
                    val (_, next2) = readRawVarint(data, pos) ?: return null
                    pos = next2
                }
                2 -> {
                    val (len, next2) = readRawVarint(data, pos) ?: return null
                    val end = next2 + len.toInt()
                    if (end > data.size) return null
                    if (field == targetField) return data.copyOfRange(next2, end)
                    pos = end
                }
                5 -> pos += 4
                1 -> pos += 8
                else -> return null
            }
        }
        return null
    }

    private fun extractSubMessageFieldVarint(data: ByteArray, outerField: Int, innerField: Int): Long? {
        val sub = extractProtoBytes(data, outerField) ?: return null
        return extractProtoVarint(sub, innerField)
    }

    private fun hasTopLevelField(data: ByteArray, targetField: Int): Boolean {
        var pos = 0
        while (pos < data.size) {
            val (tag, next1) = readRawVarint(data, pos) ?: return false
            pos = next1
            val field = (tag ushr 3).toInt()
            if (field == targetField) return true
            val wire = (tag and 0x07).toInt()
            when (wire) {
                0 -> {
                    val (_, next2) = readRawVarint(data, pos) ?: return false
                    pos = next2
                }
                2 -> {
                    val (len, next2) = readRawVarint(data, pos) ?: return false
                    pos = next2 + len.toInt()
                }
                5 -> pos += 4
                1 -> pos += 8
                else -> return false
            }
        }
        return false
    }

    private fun readRawVarint(data: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var pos = start
        while (pos < data.size && shift < 64) {
            val b = data[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result to pos
            shift += 7
        }
        return null
    }
}
