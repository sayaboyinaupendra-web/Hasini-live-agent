package com.example.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Network
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.FileInputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.Locale

data class CastStatusSnapshot(
    val isServerRunning: Boolean = false,
    val isPlaying: Boolean = false,
    val servingUrl: String = "",
    val mediaTitle: String = "",
    val activeTargetName: String = "",
    val statusMessage: String? = null,
    val isError: Boolean = false
)

/**
 * Rock-solid Screen Mirroring & High-Quality Direct Video Casting helper.
 *
 * - Screen Mirroring: tries ColorOS / OPPO / OnePlus / Realme Screencast first, then Android
 *   [Settings.ACTION_CAST_SETTINGS], then `android.settings.WIFI_DISPLAY_SETTINGS`, then Wi-Fi settings.
 * - Direct Original-Quality Casting: runs a lightweight HTTP/1.1 byte-range server with full DLNA
 *   headers (`Accept-Ranges: bytes`, `206 Partial Content`, `transferMode.dlna.org: Streaming`,
 *   `contentFeatures.dlna.org`) and real file extensions (`/video.mp4`, `/video.mkv`, etc.) so
 *   Samsung/LG/Sony/Android TVs accept the stream natively without re-encoding.
 * - Full SOAP remote control (`SetAVTransportURI`, `Play`, `Pause`, `Stop`) bound directly to the
 *   active Wi-Fi [Network] so dual-SIM 5G never interrupts LAN TV casting.
 */
object CastAndMirrorManager {

    private const val TAG = "CastAndMirrorManager"
    private const val COPY_BUFFER_BYTES = 64 * 1024

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var serverJob: Job? = null

    @Volatile
    private var hostedUri: Uri? = null

    @Volatile
    private var hostedMimeType: String = "video/mp4"

    @Volatile
    private var hostedSizeBytes: Long = -1L

    @Volatile
    private var activeAvTransportUrl: String = ""

    private val _state = MutableStateFlow(CastStatusSnapshot())
    val state: StateFlow<CastStatusSnapshot> = _state.asStateFlow()

    /**
     * Launches native Wireless Display / Screencast Settings across OPPO/Realme/OnePlus (ColorOS)
     * and stock Android devices.
     */
    fun openScreenMirroringSettings(context: Context): LocalControlResult {
        val candidates = listOf(
            Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent("android.settings.WIFI_DISPLAY_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent().apply {
                component = ComponentName(
                    "com.coloros.wirelesssettings",
                    "com.coloros.wirelesssettings.WirelessSettingsActivity"
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )

        for ((index, intent) in candidates.withIndex()) {
            val opened = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (opened) {
                val msg = if (index <= 1) {
                    "Opened Wireless Display / Cast Settings for zero-lag screen mirroring."
                } else {
                    "Opened Wireless Settings — tap Screencast / Multi-Screen Connect."
                }
                _state.value = _state.value.copy(statusMessage = msg, isError = false)
                return LocalControlResult(true, msg)
            }
        }

        val msg = "Could not open Cast Settings on this device."
        _state.value = _state.value.copy(statusMessage = msg, isError = true)
        return LocalControlResult(false, msg)
    }

    /**
     * Copies the active LAN stream URL to the clipboard for instant pasting into VLC / TV browser.
     */
    fun copyStreamUrl(context: Context): Boolean {
        val url = _state.value.servingUrl
        if (url.isBlank()) return false
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Hasini Cast Stream URL", url))
            _state.value = _state.value.copy(
                statusMessage = "Copied stream URL! Open it on TV / VLC for 100% original quality.",
                isError = false
            )
            true
        }.getOrDefault(false)
    }

    /**
     * Hosts a picked local video URI over LAN with HTTP `Accept-Ranges: bytes` + DLNA headers
     * and a MIME-matched extension (`/video.mp4`, `/video.mkv`, etc.).
     */
    suspend fun startLocalVideoServer(context: Context, videoUri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            val localIp = LocalDeviceController.getLocalIpv4Address(appCtx)
                ?: return@withContext Result.failure(
                    IllegalStateException("Connect to the same Wi-Fi network as your TV first.")
                )

            stopLocalServer()

            val mime = appCtx.contentResolver.getType(videoUri)
                ?.takeIf { it.startsWith("video/") || it.startsWith("audio/") }
                ?: "video/mp4"
            val title = queryDisplayName(appCtx, videoUri) ?: "Local Video"
            val ext = extensionForMime(mime, title)
            val fileLength = queryFileLength(appCtx, videoUri)

            return@withContext try {
                val socket = ServerSocket().apply {
                    reuseAddress = true
                    bind(java.net.InetSocketAddress("0.0.0.0", 0))
                }
                val port = socket.localPort
                hostedUri = videoUri
                hostedMimeType = mime
                hostedSizeBytes = fileLength
                serverSocket = socket

                val streamUrl = "http://$localIp:$port/video$ext"
                serverJob = scope.launch {
                    runAcceptLoop(appCtx, socket)
                }

                _state.value = CastStatusSnapshot(
                    isServerRunning = true,
                    isPlaying = false,
                    servingUrl = streamUrl,
                    mediaTitle = title,
                    statusMessage = "Streaming \"$title\" at original quality on $streamUrl",
                    isError = false
                )
                Result.success(streamUrl)
            } catch (e: Exception) {
                stopLocalServer()
                val msg = "Could not start local media server: ${e.localizedMessage ?: "error"}"
                _state.value = _state.value.copy(statusMessage = msg, isError = true)
                Result.failure(e)
            }
        }

    fun stopLocalServer() {
        serverJob?.cancel()
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        hostedUri = null
        hostedSizeBytes = -1L
        _state.value = _state.value.copy(
            isServerRunning = false,
            isPlaying = false,
            servingUrl = "",
            statusMessage = "Local cast server stopped.",
            isError = false
        )
    }

    /**
     * Casts either a local picked video URI (served via built-in HTTP range server) or a direct
     * video URL to a discovered DLNA/UPnP Smart TV (`AVTransport:SetAVTransportURI` + `Play`).
     */
    suspend fun castToDlnaTv(
        context: Context,
        target: DiscoveredLanDevice,
        videoUrl: String,
        title: String = "Hasini Cast Video",
        mimeType: String = "video/mp4"
    ): LocalControlResult = withContext(Dispatchers.IO) {
        val avUrl = target.avTransportUrl.trim()
        if (avUrl.isBlank()) {
            val msg = "${target.name} doesn't expose DLNA AVTransport. Copy the stream URL or tap Open Screen Mirroring."
            _state.value = _state.value.copy(statusMessage = msg, isError = true)
            return@withContext LocalControlResult(false, msg)
        }
        val cleanMediaUrl = videoUrl.trim()
        if (!cleanMediaUrl.startsWith("http://", ignoreCase = true) &&
            !cleanMediaUrl.startsWith("https://", ignoreCase = true)
        ) {
            val msg = "Please select a local video or enter a valid http/https video URL."
            _state.value = _state.value.copy(statusMessage = msg, isError = true)
            return@withContext LocalControlResult(false, msg)
        }

        val wifiNetwork = LocalDeviceController.findWifiNetwork(context)
        val escapedTitle = escapeXml(title.ifBlank { "Video" })
        val escapedUrl = escapeXml(cleanMediaUrl)
        val dlnaFeatures = "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
        val didl = """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="-1" restricted="1"><dc:title>$escapedTitle</dc:title><upnp:class>object.item.videoItem</upnp:class><res protocolInfo="http-get:*:$mimeType:$dlnaFeatures">$escapedUrl</res></item></DIDL-Lite>"""
        val escapedDidl = escapeXml(didl)

        val setUriBody = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:SetAVTransportURI xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID><CurrentURI>$escapedUrl</CurrentURI><CurrentURIMetaData>$escapedDidl</CurrentURIMetaData></u:SetAVTransportURI></s:Body></s:Envelope>"""
        val setRes = sendSoapAction(
            wifiNetwork = wifiNetwork,
            controlUrl = avUrl,
            serviceAction = "urn:schemas-upnp-org:service:AVTransport:1#SetAVTransportURI",
            soapXml = setUriBody
        )
        if (!setRes.succeeded) {
            val msg = "TV rejected stream (${setRes.message}). Tap Screen Mirroring or Copy URL for VLC."
            _state.value = _state.value.copy(statusMessage = msg, isError = true)
            return@withContext LocalControlResult(false, msg, setRes.statusCode)
        }

        val playBody = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:Play xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID><Speed>1</Speed></u:Play></s:Body></s:Envelope>"""
        val playRes = sendSoapAction(
            wifiNetwork = wifiNetwork,
            controlUrl = avUrl,
            serviceAction = "urn:schemas-upnp-org:service:AVTransport:1#Play",
            soapXml = playBody
        )
        if (playRes.succeeded) {
            activeAvTransportUrl = avUrl
            val msg = "Playing \"$title\" on ${target.name} at original quality!"
            _state.value = _state.value.copy(
                activeTargetName = target.name,
                mediaTitle = title,
                isPlaying = true,
                statusMessage = msg,
                isError = false
            )
            LocalControlResult(true, msg, playRes.statusCode)
        } else {
            activeAvTransportUrl = avUrl
            val msg = "Loaded on ${target.name}, but Play failed (${playRes.message}). Try Play button."
            _state.value = _state.value.copy(
                activeTargetName = target.name,
                mediaTitle = title,
                isPlaying = false,
                statusMessage = msg,
                isError = true
            )
            LocalControlResult(false, msg, playRes.statusCode)
        }
    }

    suspend fun pauseCasting(context: Context): LocalControlResult = withContext(Dispatchers.IO) {
        val avUrl = activeAvTransportUrl
        if (avUrl.isBlank()) return@withContext LocalControlResult(false, "No active DLNA TV session.")
        val body = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:Pause xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID></u:Pause></s:Body></s:Envelope>"""
        val res = sendSoapAction(
            wifiNetwork = LocalDeviceController.findWifiNetwork(context),
            controlUrl = avUrl,
            serviceAction = "urn:schemas-upnp-org:service:AVTransport:1#Pause",
            soapXml = body
        )
        if (res.succeeded) {
            _state.value = _state.value.copy(isPlaying = false, statusMessage = "Paused on TV.", isError = false)
        }
        res
    }

    suspend fun resumeCasting(context: Context): LocalControlResult = withContext(Dispatchers.IO) {
        val avUrl = activeAvTransportUrl
        if (avUrl.isBlank()) return@withContext LocalControlResult(false, "No active DLNA TV session.")
        val body = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:Play xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID><Speed>1</Speed></u:Play></s:Body></s:Envelope>"""
        val res = sendSoapAction(
            wifiNetwork = LocalDeviceController.findWifiNetwork(context),
            controlUrl = avUrl,
            serviceAction = "urn:schemas-upnp-org:service:AVTransport:1#Play",
            soapXml = body
        )
        if (res.succeeded) {
            _state.value = _state.value.copy(isPlaying = true, statusMessage = "Resumed playback on TV.", isError = false)
        }
        res
    }

    suspend fun stopCasting(context: Context? = null): LocalControlResult = withContext(Dispatchers.IO) {
        val avUrl = activeAvTransportUrl
        activeAvTransportUrl = ""
        if (avUrl.isNotBlank()) {
            val stopBody = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:Stop xmlns:u="urn:schemas-upnp-org:service:AVTransport:1"><InstanceID>0</InstanceID></u:Stop></s:Body></s:Envelope>"""
            runCatching {
                sendSoapAction(
                    wifiNetwork = context?.let { LocalDeviceController.findWifiNetwork(it) },
                    controlUrl = avUrl,
                    serviceAction = "urn:schemas-upnp-org:service:AVTransport:1#Stop",
                    soapXml = stopBody
                )
            }
        }
        stopLocalServer()
        val msg = "Stopped TV casting and local stream server."
        _state.value = _state.value.copy(activeTargetName = "", isPlaying = false, statusMessage = msg, isError = false)
        LocalControlResult(true, msg)
    }

    private suspend fun runAcceptLoop(context: Context, socket: ServerSocket) {
        while (scope.isActive && !socket.isClosed) {
            try {
                val client = socket.accept()
                scope.launch {
                    handleHttpClient(context, client)
                }
            } catch (_: Exception) {
                break
            }
        }
    }

    private fun handleHttpClient(context: Context, client: Socket) {
        client.use { sock ->
            try {
                sock.soTimeout = 12_000
                sock.tcpNoDelay = true
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.US_ASCII))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                val method = parts.getOrNull(0).orEmpty().uppercase(Locale.ROOT)
                val headers = HashMap<String, String>()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase(Locale.ROOT)] =
                            line.substring(idx + 1).trim()
                    }
                }

                val uri = hostedUri
                val out = BufferedOutputStream(sock.getOutputStream(), COPY_BUFFER_BYTES)
                if (uri == null) {
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    out.flush()
                    return
                }

                val totalLen = if (hostedSizeBytes >= 0L) hostedSizeBytes else queryFileLength(context, uri)
                val mime = hostedMimeType
                val rangeHeader = headers["range"]

                var start = 0L
                var end = if (totalLen > 0L) totalLen - 1L else -1L
                var isPartial = false

                if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=", ignoreCase = true) && totalLen > 0L) {
                    val spec = rangeHeader.substringAfter("=").substringBefore(",").trim()
                    val dash = spec.indexOf('-')
                    if (dash >= 0) {
                        val sStr = spec.substring(0, dash).trim()
                        val eStr = spec.substring(dash + 1).trim()
                        val parsedStart = sStr.toLongOrNull()
                        val parsedEnd = eStr.toLongOrNull()
                        if (parsedStart != null) {
                            start = parsedStart.coerceIn(0L, totalLen - 1L)
                            end = (parsedEnd ?: (totalLen - 1L)).coerceIn(start, totalLen - 1L)
                            isPartial = true
                        } else if (parsedEnd != null) {
                            val count = parsedEnd.coerceAtMost(totalLen)
                            start = (totalLen - count).coerceAtLeast(0L)
                            end = totalLen - 1L
                            isPartial = true
                        }
                    }
                }

                val contentLength = if (totalLen > 0L && end >= start) (end - start + 1L) else -1L
                val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
                val responseHeaders = buildString {
                    append("$statusLine\r\n")
                    append("Server: HasiniDLNA/1.1 Android\r\n")
                    append("Content-Type: $mime\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("transferMode.dlna.org: Streaming\r\n")
                    append("contentFeatures.dlna.org: DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\r\n")
                    append("realTimeInfo.dlna.org: DLNA.ORG_TLAG=*\r\n")
                    append("Access-Control-Allow-Origin: *\r\n")
                    if (isPartial && totalLen > 0L) {
                        append("Content-Range: bytes $start-$end/$totalLen\r\n")
                    }
                    if (contentLength >= 0L) {
                        append("Content-Length: $contentLength\r\n")
                    }
                    append("Connection: close\r\n\r\n")
                }
                out.write(responseHeaders.toByteArray(Charsets.US_ASCII))
                out.flush()

                if (method == "HEAD") return

                val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return
                pfd.use { fd ->
                    FileInputStream(fd.fileDescriptor).use { fis ->
                        val channel = fis.channel
                        if (start > 0L) {
                            channel.position(start)
                        }
                        val buf = ByteArray(COPY_BUFFER_BYTES)
                        var remaining = if (contentLength >= 0L) contentLength else Long.MAX_VALUE
                        while (remaining > 0L) {
                            val toRead = if (remaining < buf.size) remaining.toInt() else buf.size
                            val read = fis.read(buf, 0, toRead)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            if (remaining != Long.MAX_VALUE) remaining -= read
                        }
                        out.flush()
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Stream client closed: ${e.javaClass.simpleName}")
            }
        }
    }

    private fun sendSoapAction(
        wifiNetwork: Network?,
        controlUrl: String,
        serviceAction: String,
        soapXml: String
    ): LocalControlResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(controlUrl)
            val rawConn = if (wifiNetwork != null) {
                runCatching { wifiNetwork.openConnection(url) }.getOrElse { url.openConnection() }
            } else {
                url.openConnection()
            }
            conn = (rawConn as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 4_000
                readTimeout = 5_000
                doOutput = true
                useCaches = false
                setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
                setRequestProperty("SOAPAction", "\"$serviceAction\"")
                OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(soapXml)
                    writer.flush()
                }
            }
            val code = conn.responseCode
            val ok = code in 200..299
            LocalControlResult(ok, if (ok) "OK" else "HTTP $code", code)
        } catch (e: Exception) {
            LocalControlResult(false, e.localizedMessage ?: e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    private fun extensionForMime(mime: String, title: String): String {
        val lowerTitle = title.lowercase(Locale.ROOT)
        return when {
            lowerTitle.endsWith(".mkv") || mime.contains("matroska") -> ".mkv"
            lowerTitle.endsWith(".webm") || mime.contains("webm") -> ".webm"
            lowerTitle.endsWith(".mov") || mime.contains("quicktime") -> ".mov"
            lowerTitle.endsWith(".avi") || mime.contains("avi") -> ".avi"
            lowerTitle.endsWith(".mp3") || mime.contains("mpeg") -> ".mp3"
            else -> ".mp4"
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    }.getOrNull()

    private fun queryFileLength(context: Context, uri: Uri): Long = runCatching {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    }.getOrDefault(-1L)

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
