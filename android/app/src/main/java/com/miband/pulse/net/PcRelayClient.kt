package com.miband.pulse.net

import android.content.Context
import com.miband.pulse.model.OverlayStyle
import com.miband.pulse.model.PcRelayStatus
import com.miband.pulse.model.PulseJson
import com.miband.pulse.model.PulseSnapshot
import com.miband.pulse.model.intVal
import com.miband.pulse.model.str
import com.miband.pulse.server.WebSocketFrameCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64

/**
 * Outbound bidirectional relay client (Phone -> PC `preview-server.mjs`) that works even when
 * phone VPN or router AP isolation blocks inbound LAN traffic on port 3030.
 */
class PcRelayClient(
    context: Context,
    private val snapshotFlow: StateFlow<PulseSnapshot>,
    private val styleFlow: StateFlow<OverlayStyle>,
    private val onRemoteStyle: (OverlayStyle) -> Unit,
    private val onMockCommand: (Boolean?, Int?) -> Unit,
    private val onLog: (String, String, Boolean) -> Unit
) {
    companion object {
        private const val PREFS_NAME = "miband_pulse_prefs"
        private const val KEY_PC_TARGET = "pc_relay_target"
        private const val KEY_PC_ENABLED = "pc_relay_enabled"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rng = SecureRandom()

    private val _target = MutableStateFlow(prefs.getString(KEY_PC_TARGET, "") ?: "")
    val target: StateFlow<String> = _target.asStateFlow()

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_PC_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _status = MutableStateFlow(PcRelayStatus.OFF)
    val status: StateFlow<PcRelayStatus> = _status.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var workerJob: Job? = null

    init {
        if (_enabled.value && _target.value.isNotBlank()) {
            start()
        }
    }

    fun configure(rawTarget: String, enable: Boolean) {
        val clean = normalizeTarget(rawTarget)
        prefs.edit()
            .putString(KEY_PC_TARGET, clean)
            .putBoolean(KEY_PC_ENABLED, enable)
            .apply()
        _target.value = clean
        _enabled.value = enable
        if (enable && clean.isNotBlank()) {
            start()
        } else {
            stop()
        }
    }

    fun start() {
        val hostPort = parseHostPort(_target.value)
        if (hostPort == null) {
            _status.value = PcRelayStatus.ERROR
            _lastError.value = "请输入电脑 IP:端口（如 192.168.5.67:3030）"
            return
        }
        workerJob?.cancel()
        _lastError.value = null
        workerJob = scope.launch {
            while (isActive && _enabled.value) {
                val hp = parseHostPort(_target.value) ?: break
                _status.value = PcRelayStatus.CONNECTING
                val wsOk = runCatching { runBidirectionalWsSession(hp.first, hp.second) }
                    .onFailure { err ->
                        _lastError.value = err.message ?: "连接电脑失败"
                        onLog("PC", "反向推流连接断开 (${hp.first}:${hp.second}): ${err.message}", true)
                    }
                    .getOrDefault(false)

                if (!wsOk && isActive && _enabled.value) {
                    // Quick HTTP POST fallback check before retrying WS
                    runCatching { pushSnapshotHttp(hp.first, hp.second, snapshotFlow.value) }
                }
                if (isActive && _enabled.value) {
                    delay(2_500L)
                }
            }
            _status.value = PcRelayStatus.OFF
        }
    }

    fun stop() {
        workerJob?.cancel()
        workerJob = null
        _status.value = PcRelayStatus.OFF
        _lastError.value = null
    }

    fun destroy() {
        stop()
        scope.cancel()
    }

    private suspend fun runBidirectionalWsSession(host: String, port: Int): Boolean {
        val socket = Socket()
        socket.tcpNoDelay = true
        socket.connect(InetSocketAddress(host, port), 4_000)
        try {
            val input = socket.getInputStream()
            val output = socket.getOutputStream()
            val keyBytes = ByteArray(16).also { rng.nextBytes(it) }
            val secKey = Base64.getEncoder().encodeToString(keyBytes)
            val expectedAccept = WebSocketFrameCodec.computeAcceptKey(secKey)

            val handshake = buildString {
                append("GET /ws-relay HTTP/1.1\r\n")
                append("Host: ").append(host).append(':').append(port).append("\r\n")
                append("Upgrade: websocket\r\n")
                append("Connection: Upgrade\r\n")
                append("Sec-WebSocket-Key: ").append(secKey).append("\r\n")
                append("Sec-WebSocket-Version: 13\r\n\r\n")
            }
            output.write(handshake.toByteArray(StandardCharsets.US_ASCII))
            output.flush()

            val respHeaders = readHttpHeaderBlock(input)
            if (!respHeaders.startsWith("HTTP/1.1 101") || !respHeaders.contains(expectedAccept)) {
                error("WebSocket 握手失败")
            }

            val writeLock = Any()
            fun sendMaskedText(json: String) {
                synchronized(writeLock) {
                    output.write(WebSocketFrameCodec.encodeClientText(json))
                    output.flush()
                }
            }

            _status.value = PcRelayStatus.CONNECTED_WS
            _lastError.value = null
            onLog("PC", "已双向直连电脑 $host:$port (WebSocket)", false)

            // Push initial snapshot & current style immediately
            sendMaskedText("{\"type\":\"snapshot\",\"data\":${snapshotFlow.value.toJson()}}")
            sendMaskedText(styleFlow.value.toEnvelopeJson())

            val pushJob = scope.launch {
                var lastSeq = snapshotFlow.value.seq
                snapshotFlow.collect { snap ->
                    if (snap.seq != lastSeq) {
                        lastSeq = snap.seq
                        runCatching {
                            sendMaskedText("{\"type\":\"snapshot\",\"data\":${snap.toJson()}}")
                        }.onFailure { runCatching { socket.close() } }
                    }
                }
            }

            val stylePushJob = scope.launch {
                var lastStyle = styleFlow.value
                styleFlow.collect { style ->
                    if (style != lastStyle) {
                        lastStyle = style
                        runCatching { sendMaskedText(style.toEnvelopeJson()) }
                            .onFailure { runCatching { socket.close() } }
                    }
                }
            }

            val pingJob = scope.launch {
                while (isActive && !socket.isClosed) {
                    delay(8_000L)
                    runCatching {
                        synchronized(writeLock) {
                            output.write(WebSocketFrameCodec.encodeClientFrame(WebSocketFrameCodec.OPCODE_PING, ByteArray(0)))
                            output.flush()
                        }
                    }.onFailure { runCatching { socket.close() } }
                }
            }

            try {
                while (scope.isActive && !socket.isClosed) {
                    val frame = WebSocketFrameCodec.readFrame(input)
                    when (frame.opcode) {
                        WebSocketFrameCodec.OPCODE_TEXT -> handleIncomingPcMessage(frame.text())
                        WebSocketFrameCodec.OPCODE_PING -> {
                            synchronized(writeLock) {
                                output.write(WebSocketFrameCodec.encodeClientPong(frame.payload))
                                output.flush()
                            }
                        }
                        WebSocketFrameCodec.OPCODE_CLOSE -> {
                            runCatching {
                                synchronized(writeLock) {
                                    output.write(WebSocketFrameCodec.encodeClientClose())
                                    output.flush()
                                }
                            }
                            break
                        }
                    }
                }
            } finally {
                pushJob.cancel()
                stylePushJob.cancel()
                pingJob.cancel()
            }
            return true
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun handleIncomingPcMessage(rawText: String) {
        val root = runCatching { PulseJson.parseObject(rawText) }.getOrNull() ?: return
        when (root.str("type")) {
            "style" -> {
                val parsed = OverlayStyle.fromEnvelopeOrRaw(rawText, styleFlow.value) ?: return
                if (parsed != styleFlow.value) {
                    onRemoteStyle(parsed)
                }
            }
            "command" -> {
                if (root.str("action") == "mock") {
                    val enable = root["enable"] as? Boolean
                    val bpm = if (root["bpm"] is Number) root.intVal("bpm") else null
                    onMockCommand(enable, bpm)
                }
            }
        }
    }

    private fun pushSnapshotHttp(host: String, port: Int, snap: PulseSnapshot) {
        val conn = (URL("http://$host:$port/api/push").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 3_000
            readTimeout = 3_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            conn.outputStream.use { it.write(snap.toJson().toByteArray(StandardCharsets.UTF_8)) }
            if (conn.responseCode in 200..299) {
                _status.value = PcRelayStatus.CONNECTED_HTTP
                _lastError.value = null
                val body = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                val map = runCatching { PulseJson.parseObject(body) }.getOrNull()
                val remoteStyleMap = map?.get("style") as? Map<String, Any?>
                if (remoteStyleMap != null) {
                    @Suppress("UNCHECKED_CAST")
                    val parsed = OverlayStyle.fromMap(remoteStyleMap, styleFlow.value)
                    if (parsed != styleFlow.value) onRemoteStyle(parsed)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun readHttpHeaderBlock(input: InputStream): String {
        val buf = ByteArrayOutputStream(256)
        var state = 0
        while (buf.size() < 8_192) {
            val b = input.read()
            if (b == -1) break
            buf.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> 4
                b == '\r'.code -> 1
                else -> 0
            }
            if (state == 4) break
        }
        return String(buf.toByteArray(), StandardCharsets.US_ASCII)
    }

    private fun normalizeTarget(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .removePrefix("ws://")
            .removePrefix("wss://")
            .substringBefore('/')
            .trim()
        if (cleaned.isEmpty()) return ""
        return if (':' in cleaned) cleaned else "$cleaned:3030"
    }

    private fun parseHostPort(target: String): Pair<String, Int>? {
        val clean = normalizeTarget(target)
        if (clean.isEmpty()) return null
        val idx = clean.lastIndexOf(':')
        if (idx <= 0) return null
        val host = clean.substring(0, idx).trim()
        val port = clean.substring(idx + 1).trim().toIntOrNull() ?: return null
        if (host.isEmpty() || port !in 1..65535) return null
        return host to port
    }
}
