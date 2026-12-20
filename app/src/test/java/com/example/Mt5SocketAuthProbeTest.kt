package com.example

import com.example.gateway.Mt5EndpointParser
import com.example.gateway.Mt5SocketAuthPhase
import com.example.gateway.Mt5SocketAuthProbe
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress

class Mt5SocketAuthProbeTest {

    private lateinit var server: HttpServer
    private var port: Int = 0
    @Volatile private var validToken = "secret-test-token"

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        port = server.address.port
        server.createContext("/health") { exchange ->
            val body = """{"status":"ok","service":"jarvis-mt5-bridge","port":$port,"mt5_initialized":true,"mt5_connected":true,"execution_armed":false,"mode":"DEMO_ONLY"}"""
            val bytes = body.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/api/v1/bridge/status") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization").orEmpty()
            val (code, body) = if (auth == "Bearer $validToken") {
                200 to """{"status":"ok","service":"jarvis-mt5-bridge","port":$port,"mt5_initialized":true,"mt5_connected":true,"execution_armed":false,"mode":"DEMO_ONLY"}"""
            } else {
                401 to """{"detail":"Invalid bearer token"}"""
            }
            val bytes = body.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun `endpoint parser validates host port and strips accidental scheme`() {
        val ok = Mt5EndpointParser.validate("http", "http://zelha.tail566570.ts.net/api", "8000").getOrThrow()
        assertEquals("http", ok.scheme)
        assertEquals("zelha.tail566570.ts.net", ok.host)
        assertEquals(8000, ok.port)
        assertEquals("http://zelha.tail566570.ts.net:8000", ok.baseUrl)

        assertTrue(Mt5EndpointParser.validate("http", "", "8000").isFailure)
        assertTrue(Mt5EndpointParser.validate("http", "bad host!", "8000").isFailure)
        assertTrue(Mt5EndpointParser.validate("http", "127.0.0.1", "0").isFailure)
        assertTrue(Mt5EndpointParser.validate("http", "127.0.0.1", "70000").isFailure)
        assertTrue(Mt5EndpointParser.validate("ftp", "127.0.0.1", "8000").isFailure)

        val parsed = Mt5EndpointParser.parseBridgeUrl("https://mt5.example.com:8443/")
        assertEquals("https", parsed.scheme)
        assertEquals("mt5.example.com", parsed.host)
        assertEquals(8443, parsed.port)
    }

    @Test
    fun `probe reports validation error and unreachable tcp socket accurately`() = runTest {
        val invalidProbe = Mt5SocketAuthProbe()
        val badSnap = invalidProbe.probe("http", "", "8000", "tok")
        assertEquals(Mt5SocketAuthPhase.VALIDATION_ERROR, badSnap.phase)
        assertFalse(badSnap.tcpReachable)

        val unreachableProbe = Mt5SocketAuthProbe(
            socketConnector = { _, _, _ -> throw IOException("Connection refused") }
        )
        val downSnap = unreachableProbe.probe("http", "127.0.0.1", "$port", validToken)
        assertEquals(Mt5SocketAuthPhase.UNREACHABLE, downSnap.phase)
        assertFalse(downSnap.tcpReachable)
        assertFalse(downSnap.authAccepted)
    }

    @Test
    fun `probe authenticates real local HTTP socket handshake and rejects missing or invalid bearer tokens`() = runTest {
        val probe = Mt5SocketAuthProbe()

        val missingTok = probe.probe("http", "127.0.0.1", "$port", "")
        assertEquals(Mt5SocketAuthPhase.AUTH_FAILED, missingTok.phase)
        assertTrue(missingTok.tcpReachable)
        assertTrue(missingTok.healthOk)
        assertFalse(missingTok.authAccepted)

        val wrongTok = probe.probe("http", "127.0.0.1", "$port", "wrong-token")
        assertEquals(Mt5SocketAuthPhase.AUTH_FAILED, wrongTok.phase)
        assertTrue(wrongTok.tcpReachable)
        assertTrue(wrongTok.healthOk)
        assertFalse(wrongTok.authAccepted)
        assertEquals(401, wrongTok.httpStatus)

        val authed = probe.probe("http", "127.0.0.1", "$port", validToken)
        assertEquals(Mt5SocketAuthPhase.AUTHENTICATED, authed.phase)
        assertTrue(authed.tcpReachable)
        assertTrue(authed.healthOk)
        assertTrue(authed.authAccepted)
        assertEquals(true, authed.mt5Connected)
        assertEquals("DEMO_ONLY", authed.bridgeMode)
        assertTrue((authed.latencyMs ?: 0L) >= 1L)
    }
}
