package com.example.server

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class LiveReceiverAlbumItem(
    val caption: String,
    val imageUrl: String
)

data class LiveReceiverSnapshot(
    val sessionId: String = "",
    val sessionCode: String = "",
    val pairingMode: String = "DIRECT",
    val status: String = "ACTIVE",
    val receiverMode: String = "WEB",
    val keywords: List<String> = emptyList(),
    val matchedKeyword: String = "",
    val stickyMode: Boolean = true,
    val initialContent: String = "Stage Receiver Ready",
    val eventId: String = "",
    val effectName: String = "",
    val rawValue: String = "",
    val renderedOutput: String = "",
    val deliveryStatus: String = "SENT",
    val currentImageUrl: String = "",
    val albumTitle: String = "",
    val albumIndex: Int = 0,
    val albumItems: List<LiveReceiverAlbumItem> = emptyList(),
    val oneAheadEnabled: Boolean = false,
    val oneAheadBuffer: List<String> = emptyList(),
    val expiresAtEpochMs: Long = 0L,
    val performerCode: String = ""
)

data class WebReceiverServerState(
    val isRunning: Boolean = false,
    val hostIp: String = "127.0.0.1",
    val port: Int = 8765,
    val connectedBrowsers: Int = 0,
    val lastAckEventId: String = "",
    val lastBrowserConnectedAtMs: Long = 0L,
    val errorMessage: String? = null
) {
    val baseUrl: String
        get() = "http://$hostIp:$port"

    fun receiverUrlForSession(sessionCode: String?): String {
        val code = sessionCode?.trim().orEmpty()
        return if (code.isNotBlank()) "$baseUrl/r/$code" else "$baseUrl/"
    }

    fun transmitterUrlForPerformer(performerCode: String): String {
        val code = performerCode.trim().ifEmpty { "SEND" }
        return "$baseUrl/t/$code/SEND01"
    }

    val isLanReachable: Boolean
        get() = hostIp.isNotBlank() && hostIp != "127.0.0.1"
}

/**
 * Embedded zero-dependency HTTP/1.1 Live Web Receiver Server running directly on the performer's Android device.
 * Any second mobile phone (Android Chrome / iPhone Safari) on the same Wi-Fi or Mobile Hotspot can open
 * http://<device-ip>:<port>/r/<sessionCode> to pair with explicit consent, receive real-time transmissions,
 * render images/Web Albums/links, and send real HTTP delivery acknowledgements back to the Android app.
 */
class LocalWebReceiverServer(
    private val preferredPort: Int = 8765,
    private val assetProvider: (String) -> ByteArray? = { null },
    private val onBrowserConnected: (sessionId: String, matchedKeyword: String?) -> Unit = { _, _ -> },
    private val onDeliveryAcknowledged: (eventId: String) -> Unit = { _ -> },
    private val onRemoteTransmit: (value: String) -> Unit = { _ -> }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    @Volatile
    private var currentSnapshot: LiveReceiverSnapshot = LiveReceiverSnapshot()

    // Key: "sessionCode|clientId" -> lastSeenEpochMs
    private val authorizedClients = ConcurrentHashMap<String, Long>()
    private val acknowledgedEventIds = ConcurrentHashMap.newKeySet<String>()

    private val _state = MutableStateFlow(WebReceiverServerState())
    val state: StateFlow<WebReceiverServerState> = _state.asStateFlow()

    fun updateSnapshot(snapshot: LiveReceiverSnapshot) {
        val previousCode = currentSnapshot.sessionCode
        currentSnapshot = snapshot
        if (previousCode.isNotBlank() && previousCode != snapshot.sessionCode) {
            authorizedClients.clear()
            refreshClientCount()
        }
    }

    fun refreshNetworkAddress() {
        val ip = resolveLocalIpv4Address()
        _state.update { it.copy(hostIp = ip) }
    }

    fun start(): Boolean {
        if (_state.value.isRunning && serverSocket != null && serverSocket?.isClosed == false) {
            refreshNetworkAddress()
            return true
        }
        val socket = bindAvailableSocket(preferredPort)
        if (socket == null) {
            _state.update {
                it.copy(
                    isRunning = false,
                    errorMessage = "Could not bind local receiver port ($preferredPort)."
                )
            }
            return false
        }
        serverSocket = socket
        val localIp = resolveLocalIpv4Address()
        val actualPort = socket.localPort
        _state.value = WebReceiverServerState(
            isRunning = true,
            hostIp = localIp,
            port = actualPort,
            connectedBrowsers = 0,
            errorMessage = null
        )

        acceptJob?.cancel()
        acceptJob = scope.launch {
            while (isActive && !socket.isClosed) {
                try {
                    val client = socket.accept()
                    launch { handleClient(client) }
                } catch (_: SocketException) {
                    break
                } catch (_: Exception) {
                    // Keep server accepting subsequent connections
                }
            }
        }
        return true
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        authorizedClients.clear()
        _state.update { it.copy(isRunning = false, connectedBrowsers = 0) }
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun bindAvailableSocket(startPort: Int): ServerSocket? {
        if (startPort == 0) {
            return runCatching {
                ServerSocket(0, 50, InetAddress.getByName("0.0.0.0")).apply { reuseAddress = true }
            }.getOrNull()
        }
        for (port in startPort..(startPort + 10)) {
            val bound = runCatching {
                ServerSocket(port, 50, InetAddress.getByName("0.0.0.0")).apply { reuseAddress = true }
            }.getOrNull()
            if (bound != null) return bound
        }
        return null
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 5000
            val input = BufferedInputStream(sock.getInputStream())
            val output = BufferedOutputStream(sock.getOutputStream())

            val requestLine = readLineAscii(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                sendText(output, 400, "Bad Request", "text/plain", "Malformed HTTP request")
                return
            }
            val method = parts[0].uppercase(Locale.US)
            val rawTarget = parts[1]

            // Read headers to find Content-Length
            var contentLength = 0
            while (true) {
                val header = readLineAscii(input) ?: break
                if (header.isEmpty()) break
                if (header.lowercase(Locale.US).startsWith("content-length:")) {
                    contentLength = header.substringAfter(":").trim().toIntOrNull()?.coerceIn(0, 16_384) ?: 0
                }
            }

            // Drain optional POST body
            val bodyBytes = if (contentLength > 0) {
                val buf = ByteArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val r = input.read(buf, readTotal, contentLength - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
                buf.copyOf(readTotal)
            } else {
                ByteArray(0)
            }
            val bodyText = bodyBytes.toString(StandardCharsets.UTF_8)

            val path = rawTarget.substringBefore("?")
            val queryStr = rawTarget.substringAfter("?", "")
            val params = parseQueryParams(queryStr) + if (bodyText.contains("=")) parseQueryParams(bodyText) else emptyMap()

            if (method == "OPTIONS") {
                sendText(output, 204, "No Content", "text/plain", "")
                return
            }

            when {
                path == "/" || path == "/index.html" -> {
                    sendText(output, 200, "OK", "text/html; charset=utf-8", buildLandingHtml())
                }
                path.startsWith("/r/") -> {
                    val requestedCode = decodeUrl(path.removePrefix("/r/").trim('/'))
                    handleReceiverPage(output, requestedCode)
                }
                path == "/api/connect" && (method == "POST" || method == "GET") -> {
                    handleApiConnect(output, params)
                }
                path == "/api/state" && method == "GET" -> {
                    handleApiState(output, params)
                }
                path == "/api/ack" && (method == "POST" || method == "GET") -> {
                    handleApiAck(output, params)
                }
                path == "/api/disconnect" && (method == "POST" || method == "GET") -> {
                    handleApiDisconnect(output, params)
                }
                path.startsWith("/t/") -> {
                    handleRemoteTransmitter(output, path, params)
                }
                path.startsWith("/assets/") -> {
                    val assetKey = path.removePrefix("/assets/")
                    val bytes = assetProvider(assetKey)
                    if (bytes != null) {
                        sendBytes(output, 200, "OK", "image/jpeg", bytes)
                    } else {
                        sendText(output, 404, "Not Found", "text/plain", "Asset not found")
                    }
                }
                else -> {
                    sendText(output, 404, "Not Found", "application/json", """{"error":"Not found"}""")
                }
            }
        }
    }

    private fun handleReceiverPage(output: BufferedOutputStream, requestedCode: String) {
        val snap = currentSnapshot
        if (snap.sessionCode.isBlank() || !snap.sessionCode.equals(requestedCode, ignoreCase = true)) {
            sendText(
                output,
                403,
                "Forbidden",
                "text/html; charset=utf-8",
                buildErrorHtml(
                    "Invalid Session Link",
                    "Session code '${escapeHtml(requestedCode)}' is not active on this performer device. Ask the performer for the current live session URL."
                )
            )
            return
        }
        if (isSnapshotExpired(snap)) {
            sendText(
                output,
                410,
                "Gone",
                "text/html; charset=utf-8",
                buildErrorHtml(
                    "Session Expired",
                    "Session ${escapeHtml(snap.sessionCode)} has expired. Please request a fresh pairing link."
                )
            )
            return
        }
        sendText(output, 200, "OK", "text/html; charset=utf-8", buildReceiverHtml(snap))
    }

    private fun handleApiConnect(output: BufferedOutputStream, params: Map<String, String>) {
        val snap = currentSnapshot
        val code = params["code"].orEmpty().trim()
        val clientId = params["clientId"].orEmpty().trim()
        val keyword = params["keyword"].orEmpty().trim().lowercase(Locale.US)

        if (code.isBlank() || clientId.isBlank() || !snap.sessionCode.equals(code, ignoreCase = true)) {
            sendText(output, 403, "Forbidden", "application/json", """{"ok":false,"error":"Unauthorized session code."}""")
            return
        }
        if (isSnapshotExpired(snap)) {
            sendText(output, 410, "Gone", "application/json", """{"ok":false,"error":"Session expired."}""")
            return
        }

        var matchedKeyword: String? = null
        if (snap.pairingMode.equals("KEYWORD", ignoreCase = true)) {
            val allowed = snap.keywords.map { it.lowercase(Locale.US) }
            if (keyword.isBlank() || keyword !in allowed) {
                sendText(
                    output,
                    403,
                    "Forbidden",
                    "application/json",
                    """{"ok":false,"error":"Keyword does not match this authorized session."}"""
                )
                return
            }
            matchedKeyword = keyword
        }

        val now = System.currentTimeMillis()
        authorizedClients[clientKey(snap.sessionCode, clientId)] = now
        refreshClientCount()
        _state.update { it.copy(lastBrowserConnectedAtMs = now) }
        onBrowserConnected(snap.sessionId, matchedKeyword)

        sendText(
            output,
            200,
            "OK",
            "application/json",
            """{"ok":true,"sessionCode":"${escapeJson(snap.sessionCode)}","status":"CONNECTED","matchedKeyword":"${escapeJson(matchedKeyword.orEmpty())}"}"""
        )
    }

    private fun handleApiState(output: BufferedOutputStream, params: Map<String, String>) {
        val snap = currentSnapshot
        val code = params["code"].orEmpty().trim()
        val clientId = params["clientId"].orEmpty().trim()

        if (code.isBlank() || clientId.isBlank() || !snap.sessionCode.equals(code, ignoreCase = true)) {
            sendText(output, 403, "Forbidden", "application/json", """{"error":"Unauthorized session code"}""")
            return
        }
        val key = clientKey(snap.sessionCode, clientId)
        if (!authorizedClients.containsKey(key)) {
            sendText(output, 403, "Forbidden", "application/json", """{"error":"Consent pairing required"}""")
            return
        }
        authorizedClients[key] = System.currentTimeMillis()
        refreshClientCount()

        val effectiveStatus = if (isSnapshotExpired(snap)) "EXPIRED" else snap.status
        val json = buildStateJson(snap, effectiveStatus)
        sendText(output, 200, "OK", "application/json", json)
    }

    private fun handleApiAck(output: BufferedOutputStream, params: Map<String, String>) {
        val snap = currentSnapshot
        val code = params["code"].orEmpty().trim()
        val clientId = params["clientId"].orEmpty().trim()
        val eventId = params["eventId"].orEmpty().trim()

        if (code.isBlank() || clientId.isBlank() || !snap.sessionCode.equals(code, ignoreCase = true)) {
            sendText(output, 403, "Forbidden", "application/json", """{"ok":false,"error":"Unauthorized"}""")
            return
        }
        if (!authorizedClients.containsKey(clientKey(snap.sessionCode, clientId))) {
            sendText(output, 403, "Forbidden", "application/json", """{"ok":false,"error":"Client not paired"}""")
            return
        }
        if (eventId.isNotBlank() && acknowledgedEventIds.add(eventId)) {
            _state.update { it.copy(lastAckEventId = eventId) }
            onDeliveryAcknowledged(eventId)
        }
        sendText(output, 200, "OK", "application/json", """{"ok":true,"acknowledgedEventId":"${escapeJson(eventId)}"}""")
    }

    private fun handleApiDisconnect(output: BufferedOutputStream, params: Map<String, String>) {
        val code = params["code"].orEmpty().trim()
        val clientId = params["clientId"].orEmpty().trim()
        if (code.isNotBlank() && clientId.isNotBlank()) {
            authorizedClients.remove(clientKey(code, clientId))
            refreshClientCount()
        }
        sendText(output, 200, "OK", "application/json", """{"ok":true}""")
    }

    private fun handleRemoteTransmitter(
        output: BufferedOutputStream,
        path: String,
        params: Map<String, String>
    ) {
        val snap = currentSnapshot
        val segments = path.trim('/').split("/")
        val performerCode = segments.getOrNull(1).orEmpty()
        if (snap.performerCode.isBlank() || !snap.performerCode.equals(performerCode, ignoreCase = true)) {
            sendText(output, 403, "Forbidden", "application/json", """{"ok":false,"error":"Invalid transmitter endpoint"}""")
            return
        }
        val value = params["value"].orEmpty().trim()
        if (value.isNotEmpty()) {
            onRemoteTransmit(value)
            sendText(output, 200, "OK", "application/json", """{"ok":true,"transmitted":"${escapeJson(value)}"}""")
        } else {
            sendText(output, 200, "OK", "text/html; charset=utf-8", buildRemoteTransmitterHtml(performerCode))
        }
    }

    private fun isSnapshotExpired(snap: LiveReceiverSnapshot): Boolean {
        if (snap.status.equals("EXPIRED", ignoreCase = true)) return true
        return snap.expiresAtEpochMs > 0L && System.currentTimeMillis() >= snap.expiresAtEpochMs
    }

    private fun clientKey(code: String, clientId: String): String =
        "${code.uppercase(Locale.US)}|$clientId"

    private fun refreshClientCount() {
        val cutoff = System.currentTimeMillis() - 12_000L
        authorizedClients.entries.removeIf { it.value < cutoff }
        _state.update { it.copy(connectedBrowsers = authorizedClients.size) }
    }

    private fun rewriteAssetUrl(url: String): String = when {
        url.startsWith("drawable://img_reveal_cosmos") -> "/assets/cosmos.jpg"
        url.startsWith("drawable://img_reveal_esp") -> "/assets/esp.jpg"
        else -> url
    }

    private fun buildStateJson(snap: LiveReceiverSnapshot, effectiveStatus: String): String {
        val albumJson = snap.albumItems.joinToString(",") { item ->
            """{"caption":"${escapeJson(item.caption)}","imageUrl":"${escapeJson(rewriteAssetUrl(item.imageUrl))}"}"""
        }
        val bufferJson = snap.oneAheadBuffer.joinToString(",") { "\"${escapeJson(it)}\"" }
        return """{
            |"sessionCode":"${escapeJson(snap.sessionCode)}",
            |"status":"${escapeJson(effectiveStatus)}",
            |"pairingMode":"${escapeJson(snap.pairingMode)}",
            |"receiverMode":"${escapeJson(snap.receiverMode)}",
            |"effectName":"${escapeJson(snap.effectName)}",
            |"eventId":"${escapeJson(snap.eventId)}",
            |"rawValue":"${escapeJson(snap.rawValue)}",
            |"renderedOutput":"${escapeJson(snap.renderedOutput)}",
            |"deliveryStatus":"${escapeJson(snap.deliveryStatus)}",
            |"stickyMode":${snap.stickyMode},
            |"initialContent":"${escapeJson(snap.initialContent)}",
            |"currentImageUrl":"${escapeJson(rewriteAssetUrl(snap.currentImageUrl))}",
            |"albumTitle":"${escapeJson(snap.albumTitle)}",
            |"albumIndex":${snap.albumIndex},
            |"albumItems":[$albumJson],
            |"oneAheadEnabled":${snap.oneAheadEnabled},
            |"oneAheadBuffer":[$bufferJson],
            |"expiresAtEpochMs":${snap.expiresAtEpochMs},
            |"serverTimeMs":${System.currentTimeMillis()}
            |}""".trimMargin().replace("\n", "")
    }

    private fun buildLandingHtml(): String = """
        <!doctype html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1" />
          <title>Nexora Live Stage Receiver</title>
          <style>
            body{margin:0;min-height:100vh;background:#080B14;color:#F4F6FB;font-family:-apple-system,BlinkMacSystemFont,Segoe UI,Roboto,sans-serif;display:flex;align-items:center;justify-content:center;padding:20px;box-sizing:border-box}
            .card{width:100%;max-width:420px;background:#111728;border:1px solid rgba(212,175,55,.45);border-radius:22px;padding:24px;box-shadow:0 20px 50px rgba(0,0,0,.5)}
            h1{margin:0 0 8px;font-size:22px;color:#F3D683}
            p{margin:0 0 18px;font-size:14px;color:#A9B4CC;line-height:1.5}
            input{width:100%;padding:14px;border-radius:14px;border:1px solid #2A3656;background:#090D19;color:#fff;font-size:16px;box-sizing:border-box;margin-bottom:12px}
            button{width:100%;padding:14px;border:none;border-radius:14px;background:#2962FF;color:#fff;font-size:16px;font-weight:700;cursor:pointer}
          </style>
        </head>
        <body>
          <div class="card">
            <h1>NEXORA LIVE RECEIVER</h1>
            <p>Enter the session code shown on the performer's phone to join the live stage presentation.</p>
            <input id="code" placeholder="e.g. NX-4920" autocomplete="off" />
            <button onclick="go()">Open Session</button>
          </div>
          <script>
            function go(){
              var c = document.getElementById('code').value.trim();
              if(c){ window.location.href = '/r/' + encodeURIComponent(c); }
            }
          </script>
        </body>
        </html>
    """.trimIndent()

    private fun buildErrorHtml(title: String, message: String): String = """
        <!doctype html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1" />
          <title>$title — Nexora</title>
          <style>
            body{margin:0;min-height:100vh;background:#080B14;color:#F4F6FB;font-family:-apple-system,BlinkMacSystemFont,Segoe UI,Roboto,sans-serif;display:flex;align-items:center;justify-content:center;padding:20px;box-sizing:border-box}
            .card{width:100%;max-width:420px;background:#111728;border:1px solid rgba(255,82,82,.55);border-radius:22px;padding:24px;text-align:center}
            h1{margin:0 0 10px;font-size:21px;color:#FF7B7B}
            p{margin:0;font-size:14px;color:#C2CBE0;line-height:1.5}
          </style>
        </head>
        <body>
          <div class="card">
            <h1>$title</h1>
            <p>$message</p>
          </div>
        </body>
        </html>
    """.trimIndent()

    private fun buildRemoteTransmitterHtml(performerCode: String): String = """
        <!doctype html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1" />
          <title>Nexora Assistant Transmitter</title>
          <style>
            body{margin:0;min-height:100vh;background:#080B14;color:#F4F6FB;font-family:-apple-system,BlinkMacSystemFont,Segoe UI,Roboto,sans-serif;display:flex;align-items:center;justify-content:center;padding:20px;box-sizing:border-box}
            .card{width:100%;max-width:420px;background:#111728;border:1px solid rgba(212,175,55,.45);border-radius:22px;padding:24px}
            h1{margin:0 0 6px;font-size:20px;color:#F3D683}
            p{margin:0 0 14px;font-size:13px;color:#A9B4CC}
            input{width:100%;padding:14px;border-radius:14px;border:1px solid #2A3656;background:#090D19;color:#fff;font-size:16px;box-sizing:border-box;margin-bottom:12px}
            button{width:100%;padding:14px;border:none;border-radius:14px;background:#2962FF;color:#fff;font-size:16px;font-weight:700;cursor:pointer}
            #msg{margin-top:12px;font-size:13px;color:#34D399}
          </style>
        </head>
        <body>
          <div class="card">
            <h1>Assistant Thumper (${escapeHtml(performerCode)})</h1>
            <p>Send a value directly to the performer's Thump Monitor and paired Stage Receiver.</p>
            <input id="val" placeholder="Enter word, card, or URL..." />
            <button onclick="sendVal()">Transmit Now</button>
            <div id="msg"></div>
          </div>
          <script>
            async function sendVal(){
              var v = document.getElementById('val').value.trim();
              if(!v) return;
              var res = await fetch('/t/${escapeJson(performerCode)}/SEND01?value=' + encodeURIComponent(v), {method:'POST'});
              var data = await res.json();
              document.getElementById('msg').textContent = data.ok ? ('Sent: ' + data.transmitted) : ('Error: ' + data.error);
              if(data.ok) document.getElementById('val').value = '';
            }
          </script>
        </body>
        </html>
    """.trimIndent()

    private fun buildReceiverHtml(snap: LiveReceiverSnapshot): String {
        val isKeywordMode = snap.pairingMode.equals("KEYWORD", ignoreCase = true)
        val safeCode = escapeJson(snap.sessionCode)
        val htmlCode = escapeHtml(snap.sessionCode)
        return """
        <!doctype html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1" />
          <title>Nexora Stage Receiver • $htmlCode</title>
          <style>
            :root{--bg:#070A12;--card:#111728;--gold:#F3D683;--blue:#2962FF;--green:#2DD4BF;--red:#FF6B6B;--muted:#9CA8C2}
            *{box-sizing:border-box}
            body{margin:0;min-height:100vh;background:radial-gradient(circle at top,#142040,var(--bg) 60%);color:#F5F7FC;font-family:-apple-system,BlinkMacSystemFont,Segoe UI,Roboto,sans-serif;display:flex;align-items:center;justify-content:center;padding:18px}
            .wrap{width:100%;max-width:480px}
            .card{background:rgba(17,23,40,.92);border:1px solid rgba(243,214,131,.35);border-radius:24px;padding:24px;box-shadow:0 24px 60px rgba(0,0,0,.55)}
            .row{display:flex;align-items:center;justify-content:space-between;gap:10px}
            .pill{display:inline-flex;align-items:center;gap:6px;padding:6px 12px;border-radius:999px;font-size:12px;font-weight:700;background:rgba(45,212,191,.15);color:var(--green)}
            .pill.warn{background:rgba(255,107,107,.16);color:var(--red)}
            .label{font-size:11px;letter-spacing:1.3px;text-transform:uppercase;color:var(--gold);font-weight:700}
            h1{margin:10px 0 6px;font-size:28px;line-height:1.2}
            .sub{margin:0 0 16px;font-size:14px;color:var(--muted);line-height:1.5}
            input{width:100%;padding:14px;border-radius:14px;border:1px solid #2A3759;background:#090E1C;color:#fff;font-size:16px;margin-bottom:12px}
            .btn{width:100%;padding:15px;border:none;border-radius:15px;background:var(--blue);color:#fff;font-size:16px;font-weight:700;cursor:pointer;text-decoration:none;display:inline-block;text-align:center}
            .btn.sec{background:transparent;border:1px solid rgba(243,214,131,.45);color:var(--gold);margin-top:10px}
            .stage-val{margin:18px 0 12px;padding:22px 16px;border-radius:18px;background:#090D1A;border:1px solid rgba(41,98,255,.35);text-align:center}
            .stage-val .big{font-size:32px;font-weight:800;color:#FFFFFF;word-break:break-word}
            .stage-val .meta{margin-top:8px;font-size:12px;color:var(--gold)}
            .img-box{margin:14px 0;border-radius:18px;overflow:hidden;border:1px solid rgba(243,214,131,.3);background:#05070E;display:none}
            .img-box img{width:100%;max-height:360px;object-fit:cover;display:block}
            .img-cap{padding:10px 14px;font-size:13px;color:var(--gold);display:flex;justify-content:space-between}
            .ack{margin-top:12px;font-size:12px;color:var(--green);text-align:center;min-height:18px}
            .err{color:var(--red);font-size:13px;margin:8px 0 10px;min-height:18px}
            .toggle{display:flex;align-items:center;justify-content:space-between;margin-top:14px;padding-top:12px;border-top:1px solid rgba(255,255,255,.08);font-size:13px;color:var(--muted)}
            .hidden{display:none}
          </style>
        </head>
        <body>
          <div class="wrap">
            <!-- Step 1: Explicit Volunteer Consent Screen -->
            <div id="consentCard" class="card">
              <div class="label">NEXORA LIVE STAGE RECEIVER</div>
              <h1>Join Session $htmlCode</h1>
              <p class="sub">You are joining an authorized live theatrical performance receiver on your browser. Nothing hidden runs on your phone, and you can disconnect anytime.</p>
              ${if (isKeywordMode) """<input id="kwInput" placeholder="Enter Performer Keyword..." autocomplete="off" />""" else ""}
              <div id="consentErr" class="err"></div>
              <button class="btn" onclick="connectSession()">Consent &amp; Connect</button>
            </div>

            <!-- Step 2: Live Synchronized Receiver Stage -->
            <div id="stageCard" class="card hidden">
              <div class="row">
                <span class="label" id="modeBadge">LIVE RECEIVER</span>
                <span class="pill" id="statusPill">Connected</span>
              </div>

              <div class="stage-val">
                <div class="big" id="revealText">${escapeHtml(snap.initialContent.ifBlank { "Stage Ready" })}</div>
                <div class="meta" id="revealMeta">Waiting for performer transmission...</div>
              </div>

              <div class="img-box" id="imgBox">
                <img id="revealImg" alt="Stage visual reveal" />
                <div class="img-cap">
                  <span id="imgCaption"></span>
                  <span id="imgCounter"></span>
                </div>
              </div>

              <a id="openLinkBtn" class="btn hidden" target="_blank" rel="noopener noreferrer">Open Reveal Link</a>
              <div id="ackLabel" class="ack"></div>

              <div class="toggle">
                <span>Auto-open links on arrival</span>
                <input id="autoOpen" type="checkbox" style="width:auto;margin:0;transform:scale(1.2)" />
              </div>
              <button class="btn sec" onclick="disconnectSession()">Disconnect</button>
            </div>
          </div>

          <script>
            const SESSION_CODE = "$safeCode";
            const CLIENT_ID = "web_" + Math.random().toString(36).slice(2, 10);
            let pollTimer = null;
            let lastAckedEventId = "";
            let initialEventIdAtConnect = null;
            let lastOpenedEventId = "";

            async function connectSession() {
              const errEl = document.getElementById("consentErr");
              errEl.textContent = "";
              const kwEl = document.getElementById("kwInput");
              const kw = kwEl ? kwEl.value.trim() : "";
              try {
                const url = "/api/connect?code=" + encodeURIComponent(SESSION_CODE)
                  + "&clientId=" + encodeURIComponent(CLIENT_ID)
                  + (kw ? "&keyword=" + encodeURIComponent(kw) : "");
                const res = await fetch(url, { method: "POST" });
                const data = await res.json();
                if (!res.ok || !data.ok) {
                  errEl.textContent = data.error || "Unable to connect.";
                  return;
                }
                document.getElementById("consentCard").classList.add("hidden");
                document.getElementById("stageCard").classList.remove("hidden");
                pollState();
                pollTimer = setInterval(pollState, 600);
              } catch (e) {
                errEl.textContent = "Cannot reach performer phone. Check Wi-Fi / Hotspot connection.";
              }
            }

            async function pollState() {
              try {
                const res = await fetch("/api/state?code=" + encodeURIComponent(SESSION_CODE) + "&clientId=" + encodeURIComponent(CLIENT_ID));
                if (!res.ok) {
                  setPill("Disconnected", true);
                  return;
                }
                const st = await res.json();
                if (initialEventIdAtConnect === null) {
                  initialEventIdAtConnect = st.eventId || "";
                }

                document.getElementById("modeBadge").textContent = (st.receiverMode || "WEB") + " • " + (st.stickyMode ? "STICKY ON" : "STICKY OFF");

                if (st.status === "EXPIRED") {
                  setPill("Session Expired", true);
                  document.getElementById("revealText").textContent = "Session Expired";
                  document.getElementById("revealMeta").textContent = "3-minute session window ended.";
                  clearInterval(pollTimer);
                  return;
                }
                if (st.status === "DISCONNECTED") {
                  setPill("Disconnected", true);
                  document.getElementById("revealMeta").textContent = "Paused by performer — waiting to reconnect...";
                  return;
                }
                setPill("Connected • Live", false);

                const isNewLiveEvent = st.eventId && st.eventId !== initialEventIdAtConnect;
                const shouldShowReveal = st.stickyMode || isNewLiveEvent;

                const revealTextEl = document.getElementById("revealText");
                const revealMetaEl = document.getElementById("revealMeta");
                const imgBox = document.getElementById("imgBox");
                const revealImg = document.getElementById("revealImg");
                const imgCap = document.getElementById("imgCaption");
                const imgCounter = document.getElementById("imgCounter");
                const linkBtn = document.getElementById("openLinkBtn");

                if (!shouldShowReveal || (!st.rawValue && !st.currentImageUrl && !(st.albumItems && st.albumItems.length))) {
                  revealTextEl.textContent = st.initialContent || "Stage Receiver Ready";
                  revealMetaEl.textContent = st.stickyMode ? "Standing by for live reveal..." : "Non-Sticky Mode: ready for next transmission";
                  linkBtn.classList.add("hidden");
                  if (st.receiverMode === "ALBUM" && st.albumItems && st.albumItems.length > 0) {
                    const firstSlide = st.albumItems[0];
                    revealImg.src = firstSlide.imageUrl;
                    imgCap.textContent = firstSlide.caption;
                    imgCounter.textContent = "1 / " + st.albumItems.length;
                    imgBox.style.display = "block";
                  } else {
                    imgBox.style.display = "none";
                  }
                  return;
                }

                revealTextEl.textContent = st.rawValue || st.initialContent || "Live Reveal";
                revealMetaEl.textContent = (st.effectName ? st.effectName + " • " : "") + (st.oneAheadEnabled ? "One-Ahead Active" : "Synchronized in Real Time");

                // Album or Image Reveal
                if (st.receiverMode === "ALBUM" && st.albumItems && st.albumItems.length > 0) {
                  const idx = Math.max(0, Math.min(st.albumIndex || 0, st.albumItems.length - 1));
                  const slide = st.albumItems[idx];
                  revealImg.src = slide.imageUrl;
                  imgCap.textContent = slide.caption || st.albumTitle;
                  imgCounter.textContent = (idx + 1) + " / " + st.albumItems.length;
                  imgBox.style.display = "block";
                } else if (st.currentImageUrl) {
                  revealImg.src = st.currentImageUrl;
                  imgCap.textContent = st.rawValue || "Image Reveal";
                  imgCounter.textContent = "LIVE IMAGE";
                  imgBox.style.display = "block";
                } else {
                  imgBox.style.display = "none";
                }

                // Legitimate External Provider Link
                if (st.renderedOutput && (st.renderedOutput.startsWith("http://") || st.renderedOutput.startsWith("https://"))) {
                  linkBtn.href = st.renderedOutput;
                  linkBtn.textContent = "Open " + (st.receiverMode || "Web") + " Reveal";
                  linkBtn.classList.remove("hidden");
                  const autoOpen = document.getElementById("autoOpen").checked;
                  if (autoOpen && st.eventId && st.eventId !== lastOpenedEventId) {
                    lastOpenedEventId = st.eventId;
                    window.open(st.renderedOutput, "_blank", "noopener,noreferrer");
                  }
                } else {
                  linkBtn.classList.add("hidden");
                }

                // Send real delivery acknowledgement back to performer's Android device
                if (st.eventId && st.eventId !== lastAckedEventId) {
                  lastAckedEventId = st.eventId;
                  fetch("/api/ack?code=" + encodeURIComponent(SESSION_CODE)
                    + "&clientId=" + encodeURIComponent(CLIENT_ID)
                    + "&eventId=" + encodeURIComponent(st.eventId), { method: "POST" });
                  document.getElementById("ackLabel").textContent = "✓ Delivery acknowledged to performer";
                }
              } catch (e) {
                setPill("Reconnecting...", true);
              }
            }

            function setPill(text, isWarn) {
              const p = document.getElementById("statusPill");
              p.textContent = text;
              p.className = isWarn ? "pill warn" : "pill";
            }

            async function disconnectSession() {
              clearInterval(pollTimer);
              try {
                await fetch("/api/disconnect?code=" + encodeURIComponent(SESSION_CODE) + "&clientId=" + encodeURIComponent(CLIENT_ID), { method: "POST" });
              } catch (_) {}
              document.getElementById("stageCard").classList.add("hidden");
              document.getElementById("consentCard").classList.remove("hidden");
            }
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    private fun readLineAscii(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString(StandardCharsets.UTF_8.name())
            }
            if (b == '\n'.code) {
                val bytes = baos.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, StandardCharsets.UTF_8)
            }
            baos.write(b)
            prev = b
        }
    }

    private fun sendText(
        output: BufferedOutputStream,
        status: Int,
        reason: String,
        contentType: String,
        body: String
    ) {
        sendBytes(output, status, reason, contentType, body.toByteArray(StandardCharsets.UTF_8))
    }

    private fun sendBytes(
        output: BufferedOutputStream,
        status: Int,
        reason: String,
        contentType: String,
        bytes: ByteArray
    ) {
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store, no-cache, must-revalidate\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        if (bytes.isNotEmpty()) output.write(bytes)
        output.flush()
    }

    private fun parseQueryParams(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        raw.split("&").forEach { pair ->
            if (pair.isNotBlank()) {
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val k = decodeUrl(pair.substring(0, eq))
                    val v = decodeUrl(pair.substring(eq + 1))
                    result[k] = v
                }
            }
        }
        return result
    }

    private fun decodeUrl(s: String): String =
        runCatching { URLDecoder.decode(s, StandardCharsets.UTF_8.name()) }.getOrDefault(s)

    private fun escapeJson(s: String): String = buildString(s.length) {
        s.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun escapeHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    companion object {
        fun resolveLocalIpv4Address(): String {
            return try {
                val candidates = mutableListOf<Pair<Int, String>>()
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                for (iface in interfaces) {
                    if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                    val name = iface.name.lowercase(Locale.US)
                    val priority = when {
                        name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("softap") -> 0
                        name.startsWith("eth") || name.startsWith("en") || name.startsWith("rndis") -> 1
                        name.startsWith("rmnet") || name.startsWith("ccmni") -> 3
                        else -> 2
                    }
                    for (addr in iface.inetAddresses.toList()) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                            val host = addr.hostAddress ?: continue
                            candidates.add(priority to host)
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second ?: "127.0.0.1"
            } catch (_: Exception) {
                "127.0.0.1"
            }
        }
    }
}
