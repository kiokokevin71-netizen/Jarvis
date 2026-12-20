package com.example.gateway

import com.example.core.model.BridgeErrorCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.InetSocketAddress
import java.net.Socket

enum class Mt5SocketAuthPhase(val label: String) {
    IDLE("IDLE"),
    TCP_CONNECTING("CONNECTING"),
    TCP_CONNECTED("TCP CONNECTED"),
    HANDSHAKING("AUTHENTICATING"),
    AUTHENTICATED("AUTHENTICATED"),
    AUTH_FAILED("AUTH FAILED"),
    UNREACHABLE("UNREACHABLE"),
    VALIDATION_ERROR("INVALID INPUT")
}

data class ParsedBridgeEndpoint(
    val scheme: String,
    val host: String,
    val port: Int
) {
    val hostPort: String get() = if (host.contains(":") && !host.startsWith("[")) "[$host]:$port" else "$host:$port"
    val baseUrl: String get() = "$scheme://$hostPort"
}

data class Mt5SocketAuthSnapshot(
    val phase: Mt5SocketAuthPhase = Mt5SocketAuthPhase.IDLE,
    val endpoint: String = "",
    val resolvedUrl: String = "",
    val tcpReachable: Boolean = false,
    val latencyMs: Long? = null,
    val healthOk: Boolean = false,
    val mt5Initialized: Boolean? = null,
    val mt5Connected: Boolean? = null,
    val executionArmed: Boolean? = null,
    val bridgeMode: String? = null,
    val authAccepted: Boolean = false,
    val httpStatus: Int? = null,
    val lastCheckedMs: Long? = null,
    val statusMessage: String = "Enter host, port, and credentials to test real-time socket authentication."
)

object Mt5EndpointParser {
    private val hostRegex = Regex("^[A-Za-z0-9._:\\[\\]-]+$")

    fun parseBridgeUrl(rawUrl: String): ParsedBridgeEndpoint {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return ParsedBridgeEndpoint(scheme = "http", host = "", port = 8000)
        }
        val candidate = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "http://$trimmed"
        }
        val parsed = candidate.toHttpUrlOrNull()
        if (parsed != null) {
            return ParsedBridgeEndpoint(
                scheme = parsed.scheme.lowercase(),
                host = parsed.host,
                port = parsed.port
            )
        }
        val noScheme = trimmed.removePrefix("https://").removePrefix("http://").substringBefore("/")
        val hasPort = noScheme.contains(":") && !noScheme.endsWith("]")
        val host = if (hasPort) noScheme.substringBeforeLast(":") else noScheme
        val port = if (hasPort) noScheme.substringAfterLast(":").toIntOrNull() ?: 8000 else 8000
        val scheme = if (trimmed.startsWith("https://", true)) "https" else "http"
        return ParsedBridgeEndpoint(scheme = scheme, host = host.trim(), port = port.coerceIn(1, 65535))
    }

    fun validate(scheme: String, hostInput: String, portInput: String): Result<ParsedBridgeEndpoint> {
        val normalizedScheme = scheme.trim().lowercase()
        if (normalizedScheme != "http" && normalizedScheme != "https") {
            return Result.failure(IllegalArgumentException("Protocol must be http or https."))
        }
        var cleanHost = hostInput.trim()
        if (cleanHost.startsWith("http://", true)) cleanHost = cleanHost.removePrefix("http://").removePrefix("HTTP://")
        if (cleanHost.startsWith("https://", true)) cleanHost = cleanHost.removePrefix("https://").removePrefix("HTTPS://")
        cleanHost = cleanHost.substringBefore("/").substringBefore("?").substringBefore("#").trim()

        if (cleanHost.isEmpty()) {
            return Result.failure(IllegalArgumentException("Host or IP address is required."))
        }
        if (cleanHost.contains(" ") || !hostRegex.matches(cleanHost)) {
            return Result.failure(IllegalArgumentException("Host contains invalid characters."))
        }
        val portTrimmed = portInput.trim()
        val port = portTrimmed.toIntOrNull()
            ?: return Result.failure(IllegalArgumentException("Port must be a number between 1 and 65535."))
        if (port !in 1..65535) {
            return Result.failure(IllegalArgumentException("Port must be between 1 and 65535."))
        }
        val built = "$normalizedScheme://${if (cleanHost.contains(":") && !cleanHost.startsWith("[")) "[$cleanHost]" else cleanHost}:$port"
        val httpUrl = built.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid endpoint address: $built"))
        return Result.success(ParsedBridgeEndpoint(httpUrl.scheme, httpUrl.host, httpUrl.port))
    }
}

class Mt5SocketAuthProbe(
    private val tcpTimeoutMs: Int = 4_000,
    private val socketConnector: (String, Int, Int) -> Long = ::defaultTcpConnectLatencyMs,
    private val gatewayFactory: (String, String) -> RemoteBridgeMt5Gateway = { url, token ->
        RemoteBridgeMt5Gateway(baseUrl = url, apiToken = token)
    }
) {

    suspend fun probe(
        scheme: String,
        hostInput: String,
        portInput: String,
        bearerToken: String,
        onProgress: (Mt5SocketAuthSnapshot) -> Unit = {}
    ): Mt5SocketAuthSnapshot = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val validated = Mt5EndpointParser.validate(scheme, hostInput, portInput)
        if (validated.isFailure) {
            val err = validated.exceptionOrNull()?.message ?: "Invalid host or port."
            return@withContext Mt5SocketAuthSnapshot(
                phase = Mt5SocketAuthPhase.VALIDATION_ERROR,
                endpoint = "${hostInput.trim()}:${portInput.trim()}",
                lastCheckedMs = nowMs,
                statusMessage = err
            ).also(onProgress)
        }

        val ep = validated.getOrThrow()
        onProgress(
            Mt5SocketAuthSnapshot(
                phase = Mt5SocketAuthPhase.TCP_CONNECTING,
                endpoint = ep.hostPort,
                resolvedUrl = ep.baseUrl,
                lastCheckedMs = nowMs,
                statusMessage = "Opening TCP socket to ${ep.hostPort}…"
            )
        )

        // Stage 1: Real TCP Socket Connectivity & Latency Measurement
        val latencyMs = try {
            socketConnector(ep.host, ep.port, tcpTimeoutMs)
        } catch (t: Throwable) {
            val msg = t.message?.take(140) ?: t::class.java.simpleName
            return@withContext Mt5SocketAuthSnapshot(
                phase = Mt5SocketAuthPhase.UNREACHABLE,
                endpoint = ep.hostPort,
                resolvedUrl = ep.baseUrl,
                tcpReachable = false,
                lastCheckedMs = System.currentTimeMillis(),
                statusMessage = "TCP socket unreachable at ${ep.hostPort}: $msg"
            ).also(onProgress)
        }

        onProgress(
            Mt5SocketAuthSnapshot(
                phase = Mt5SocketAuthPhase.TCP_CONNECTED,
                endpoint = ep.hostPort,
                resolvedUrl = ep.baseUrl,
                tcpReachable = true,
                latencyMs = latencyMs,
                lastCheckedMs = System.currentTimeMillis(),
                statusMessage = "TCP socket connected (${latencyMs}ms). Checking /health…"
            )
        )

        // Stage 2: Bridge /health Handshake
        val probeGateway = gatewayFactory(ep.baseUrl, bearerToken.trim())
        val healthRes = probeGateway.checkHealth()
        if (healthRes.isFailure) {
            val err = healthRes.exceptionOrNull()
            val status = (err as? BridgeGatewayException)?.httpStatus
            return@withContext Mt5SocketAuthSnapshot(
                phase = Mt5SocketAuthPhase.UNREACHABLE,
                endpoint = ep.hostPort,
                resolvedUrl = ep.baseUrl,
                tcpReachable = true,
                latencyMs = latencyMs,
                healthOk = false,
                httpStatus = status,
                lastCheckedMs = System.currentTimeMillis(),
                statusMessage = "TCP OK (${latencyMs}ms), but /health failed: ${err?.message ?: "No HTTP response"}"
            ).also(onProgress)
        }

        val health = healthRes.getOrThrow()
        onProgress(
            Mt5SocketAuthSnapshot(
                phase = Mt5SocketAuthPhase.HANDSHAKING,
                endpoint = ep.hostPort,
                resolvedUrl = ep.baseUrl,
                tcpReachable = true,
                latencyMs = latencyMs,
                healthOk = health.reachable,
                mt5Initialized = health.mt5Initialized,
                mt5Connected = health.mt5Connected,
                executionArmed = health.executionArmed,
                bridgeMode = health.mode,
                lastCheckedMs = System.currentTimeMillis(),
                statusMessage = "/health OK (${latencyMs}ms). Authenticating bearer token…"
            )
        )

        // Stage 3: Authenticated Socket Handshake via GET /api/v1/bridge/status
        if (bearerToken.isBlank()) {
            return@withContext Mt5SocketAuthSnapshot(
                phase = Mt5SocketAuthPhase.AUTH_FAILED,
                endpoint = ep.hostPort,
                resolvedUrl = ep.baseUrl,
                tcpReachable = true,
                latencyMs = latencyMs,
                healthOk = health.reachable,
                mt5Initialized = health.mt5Initialized,
                mt5Connected = health.mt5Connected,
                executionArmed = health.executionArmed,
                bridgeMode = health.mode,
                authAccepted = false,
                lastCheckedMs = System.currentTimeMillis(),
                statusMessage = "Socket OK (${latencyMs}ms) & MT5 ${if (health.mt5Connected) "connected" else "offline"} — enter Bearer Token to authenticate."
            ).also(onProgress)
        }

        val authRes = probeGateway.fetchBridgeStatus()
        if (authRes.isSuccess) {
            val status = authRes.getOrThrow()
            return@withContext Mt5SocketAuthSnapshot(
                phase = Mt5SocketAuthPhase.AUTHENTICATED,
                endpoint = ep.hostPort,
                resolvedUrl = ep.baseUrl,
                tcpReachable = true,
                latencyMs = latencyMs,
                healthOk = true,
                mt5Initialized = status.mt5Initialized,
                mt5Connected = status.mt5Connected,
                executionArmed = status.executionArmed,
                bridgeMode = status.mode ?: health.mode,
                authAccepted = true,
                httpStatus = 200,
                lastCheckedMs = System.currentTimeMillis(),
                statusMessage = "Authenticated (${latencyMs}ms) • MT5 ${if (status.mt5Connected) "connected" else "disconnected"} • ${status.mode ?: "STANDARD"}"
            ).also(onProgress)
        }

        val err = authRes.exceptionOrNull()
        val bridgeEx = err as? BridgeGatewayException
        val authCode = bridgeEx?.httpStatus
        val detail = when (bridgeEx?.category) {
            BridgeErrorCategory.AUTH_REJECTED -> "Bearer token rejected (HTTP ${authCode ?: 401})."
            BridgeErrorCategory.AUTH_MISSING -> "Bearer token missing."
            else -> err?.message ?: "Authentication handshake failed."
        }
        return@withContext Mt5SocketAuthSnapshot(
            phase = Mt5SocketAuthPhase.AUTH_FAILED,
            endpoint = ep.hostPort,
            resolvedUrl = ep.baseUrl,
            tcpReachable = true,
            latencyMs = latencyMs,
            healthOk = true,
            mt5Initialized = health.mt5Initialized,
            mt5Connected = health.mt5Connected,
            executionArmed = health.executionArmed,
            bridgeMode = health.mode,
            authAccepted = false,
            httpStatus = authCode,
            lastCheckedMs = System.currentTimeMillis(),
            statusMessage = "TCP OK (${latencyMs}ms) • $detail"
        ).also(onProgress)
    }

    companion object {
        fun defaultTcpConnectLatencyMs(host: String, port: Int, timeoutMs: Int): Long {
            val startNs = System.nanoTime()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            return ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        }
    }
}
