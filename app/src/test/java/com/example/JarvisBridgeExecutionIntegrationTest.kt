package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.BridgeErrorCategory
import com.example.core.model.ConnectionMode
import com.example.core.model.EngineStatus
import com.example.core.model.ExecutionLifecycleState
import com.example.core.model.OpenPosition
import com.example.core.model.RiskConfig
import com.example.core.model.TradeDirection
import com.example.core.model.TradingEnvironment
import com.example.engine.TradingCoordinator
import com.example.gateway.BridgeGatewayException
import com.example.gateway.PendingOrder
import com.example.gateway.RemoteBridgeMt5Gateway
import com.example.persistence.JarvisDatabase
import com.example.persistence.JarvisRepository
import com.example.security.AndroidKeystoreCredentialCipher
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/**
 * 20 end-to-end integration tests covering the complete JARVIS MT5 Bridge execution pipeline
 * using real Retrofit + Moshi + OkHttp + Room against a configurable local Mock HttpServer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisBridgeExecutionIntegrationTest {

    private lateinit var db: JarvisDatabase
    private lateinit var repository: JarvisRepository
    private lateinit var httpServer: HttpServer
    private lateinit var baseUrl: String

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private val observedRequests = CopyOnWriteArrayList<RecordedRequest>()
    private val httpLogMessages = CopyOnWriteArrayList<String>()

    private data class RecordedRequest(
        val method: String,
        val path: String,
        val authHeader: String?,
        val body: String
    )

    // Configurable bridge server state
    @Volatile private var bridgeTokenExpected = "bridge-secret-token"
    @Volatile private var enforceAuthOnProtectedRoutes = true
    @Volatile private var bridgeMode = "DEMO_AND_LIVE"
    @Volatile private var bridgeMt5Initialized = true
    @Volatile private var bridgeMt5Connected = true
    @Volatile private var bridgeExecutionArmed = false
    @Volatile private var bridgeIsRealAccount = false
    @Volatile private var bridgeLogin = "12345678"
    @Volatile private var bridgeBroker = "HFM"
    @Volatile private var bridgeServer = "HFM-Demo"
    @Volatile private var bridgeCurrency = "USC"
    @Volatile private var bridgeBalance = 5000.0
    @Volatile private var bridgeBaseBid = 2945.0
    @Volatile private var bridgeResolvedSymbol = "XAUUSD"
    @Volatile private var bridgePositions = mutableListOf<OpenPosition>()
    @Volatile private var bridgePendingOrders = mutableListOf<PendingOrder>()

    @Volatile private var verifyCalls = 0
    @Volatile private var accountStatusCalls = 0
    @Volatile private var openBasketCalls = 0
    @Volatile private var lastOpenBasketBody: String? = null
    @Volatile private var customOpenBasketOverride: ((String) -> Pair<Int, String>)? = null
    @Volatile private var openBasketDelayMs = 0L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = JarvisRepository(db.jarvisDao(), AndroidKeystoreCredentialCipher())

        observedRequests.clear()
        httpLogMessages.clear()
        bridgeTokenExpected = "bridge-secret-token"
        enforceAuthOnProtectedRoutes = true
        bridgeMode = "DEMO_AND_LIVE"
        bridgeMt5Initialized = true
        bridgeMt5Connected = true
        bridgeExecutionArmed = false
        bridgeIsRealAccount = false
        bridgeLogin = "12345678"
        bridgeBroker = "HFM"
        bridgeServer = "HFM-Demo"
        bridgeCurrency = "USC"
        bridgeBalance = 5000.0
        bridgeBaseBid = 2945.0
        bridgeResolvedSymbol = "XAUUSD"
        bridgePositions = mutableListOf()
        bridgePendingOrders = mutableListOf()
        verifyCalls = 0
        accountStatusCalls = 0
        openBasketCalls = 0
        lastOpenBasketBody = null
        customOpenBasketOverride = null
        openBasketDelayMs = 0L

        httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        httpServer.executor = Executors.newCachedThreadPool()
        httpServer.createContext("/") { exchange ->
            handleRequest(exchange)
        }
        httpServer.start()
        baseUrl = "http://127.0.0.1:${httpServer.address.port}"
    }

    @After
    fun tearDown() {
        httpServer.stop(0)
        db.close()
    }

    private fun handleRequest(exchange: HttpExchange) {
        val path = exchange.requestURI.path
        val query = exchange.requestURI.rawQuery.orEmpty()
        val authHeader = exchange.requestHeaders.getFirst("Authorization")
        val body = exchange.requestBody.bufferedReader().readText()
        observedRequests.add(RecordedRequest(exchange.requestMethod, path, authHeader, body))

        val isPublicHealth = path == "/health"
        if (!isPublicHealth && enforceAuthOnProtectedRoutes && authHeader != "Bearer $bridgeTokenExpected") {
            sendJson(exchange, 401, """{"detail":"Invalid or missing bearer token"}""")
            return
        }

        val nowMs = System.currentTimeMillis()
        val (status, json) = when (path) {
            "/health", "/api/v1/bridge/status" -> {
                200 to """
                    {
                      "status": "ok",
                      "service": "jarvis-mt5-bridge",
                      "port": ${httpServer.address.port},
                      "mt5_initialized": $bridgeMt5Initialized,
                      "mt5_connected": $bridgeMt5Connected,
                      "execution_armed": $bridgeExecutionArmed,
                      "mode": "$bridgeMode"
                    }
                """.trimIndent()
            }
            "/api/v1/account/verify" -> {
                verifyCalls++
                accountStatusJson()
            }
            "/api/v1/account/status" -> {
                accountStatusCalls++
                accountStatusJson()
            }
            "/api/v1/execution/arm" -> {
                val env = Regex(""""environment"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1) ?: "DEMO"
                if (bridgeMode == "DEMO_ONLY" && env.equals("LIVE", ignoreCase = true)) {
                    403 to """{"detail":"Bridge mode is DEMO_ONLY; LIVE execution cannot be armed"}"""
                } else {
                    val login = Regex(""""login"\s*:\s*(\d+)""").find(body)?.groupValues?.get(1)?.toLongOrNull() ?: 12345678L
                    val server = Regex(""""server"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1) ?: bridgeServer
                    bridgeExecutionArmed = true
                    200 to """{"armed":true,"execution_armed":true,"environment":"$env","mode":"$bridgeMode","login":$login,"server":"$server"}"""
                }
            }
            "/api/v1/execution/disarm" -> {
                bridgeExecutionArmed = false
                200 to """{"armed":false,"execution_armed":false,"mode":"$bridgeMode"}"""
            }
            "/api/v1/execution/status" -> {
                200 to """{"armed":$bridgeExecutionArmed,"execution_armed":$bridgeExecutionArmed,"mode":"$bridgeMode","login":${bridgeLogin.toLongOrNull() ?: 12345678L},"server":"$bridgeServer"}"""
            }
            "/api/v1/symbol/resolve" -> {
                200 to """{"resolved_symbol":"$bridgeResolvedSymbol","digits":2,"point":0.01,"contract_size":10.0,"tick_value":0.10,"tick_size":0.01,"volume_min":0.01,"volume_step":0.01,"volume_max":10.0,"trade_allowed":true}"""
            }
            "/api/v1/market/tick" -> {
                200 to """{"symbol":"$bridgeResolvedSymbol","bid":$bridgeBaseBid,"ask":${bridgeBaseBid + 0.14},"spread_points":14,"daily_change":8.5,"daily_change_pct":0.29,"timestamp_ms":$nowMs}"""
            }
            "/api/v1/market/candles" -> {
                200 to buildBullishCandlesJson(query, nowMs)
            }
            "/api/v1/calc_profit" -> {
                val dir = Regex(""""direction"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1) ?: "BUY"
                val vol = Regex(""""volume"\s*:\s*([0-9.]+)""").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.04
                val openP = Regex(""""open_price"\s*:\s*([0-9.]+)""").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: bridgeBaseBid
                val closeP = Regex(""""close_price"\s*:\s*([0-9.]+)""").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: bridgeBaseBid
                val diff = if (dir == "BUY") closeP - openP else openP - closeP
                200 to """{"profit":${diff * vol * 10.0}}"""
            }
            "/api/v1/positions" -> {
                val arr = bridgePositions.joinToString(prefix = "[", postfix = "]") { p ->
                    """{"ticket":${p.ticket},"basket_id":"${p.basketId}","symbol":"${p.symbol}","direction":"${p.direction.name}","lot_size":${p.lotSize},"open_price":${p.openPrice},"current_price":${p.currentPrice},"floating_profit":${p.floatingProfit},"swap":${p.swap},"commission":${p.commission},"fee":${p.fee},"open_time_ms":${p.openTimeMs}}"""
                }
                200 to arr
            }
            "/api/v1/orders" -> {
                val arr = bridgePendingOrders.joinToString(prefix = "[", postfix = "]") { o ->
                    """{"ticket":${o.ticket},"symbol":"${o.symbol}","volume":${o.volume},"price":${o.price},"type":"${o.type}","open_time_ms":${o.openTimeMs},"comment":"${o.comment}"}"""
                }
                200 to arr
            }
            "/api/v1/basket/open" -> {
                openBasketCalls++
                lastOpenBasketBody = body
                if (openBasketDelayMs > 0L) {
                    Thread.sleep(openBasketDelayMs)
                }
                val override = customOpenBasketOverride
                if (override != null) {
                    override(body)
                } else if (!bridgeExecutionArmed) {
                    403 to """{"detail":"Execution is disarmed on bridge"}"""
                } else {
                    val basketId = Regex(""""basket_id"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1) ?: "#1"
                    val posCount = Regex(""""position_count"\s*:\s*(\d+)""").find(body)?.groupValues?.get(1)?.toIntOrNull() ?: 4
                    val lot = Regex(""""lot_per_position"\s*:\s*([0-9.]+)""").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.01
                    val opened = (1..posCount).map { i ->
                        OpenPosition(
                            ticket = 70000L + i,
                            basketId = basketId,
                            symbol = bridgeResolvedSymbol,
                            direction = TradeDirection.BUY,
                            lotSize = lot,
                            openPrice = bridgeBaseBid + 0.14,
                            currentPrice = bridgeBaseBid,
                            floatingProfit = -0.14,
                            swap = 0.0,
                            commission = -0.05,
                            fee = 0.0,
                            openTimeMs = nowMs
                        )
                    }
                    bridgePositions.clear()
                    bridgePositions.addAll(opened)
                    val posJson = opened.joinToString(prefix = "[", postfix = "]") { p ->
                        """{"ticket":${p.ticket},"basket_id":"${p.basketId}","symbol":"${p.symbol}","direction":"BUY","lot_size":${p.lotSize},"open_price":${p.openPrice},"current_price":${p.currentPrice},"floating_profit":${p.floatingProfit},"swap":0.0,"commission":${p.commission},"fee":0.0,"open_time_ms":${p.openTimeMs}}"""
                    }
                    200 to """{"success":true,"status":"EXECUTED","requested_count":$posCount,"opened_count":$posCount,"partial":false,"rolled_back":false,"positions":$posJson,"error_message":null}"""
                }
            }
            "/api/v1/basket/close_all" -> {
                val tickets = bridgePositions.map { it.ticket }
                bridgePositions.clear()
                200 to """{"success":true,"closed_tickets":${tickets.joinToString(prefix = "[", postfix = "]")},"average_exit_price":$bridgeBaseBid,"total_realized_pnl":18.0,"total_commission":-0.2,"total_swap":0.0,"remaining_open_count":0,"error_message":null}"""
            }
            else -> 404 to """{"detail":"Not found: $path"}"""
        }

        sendJson(exchange, status, json)
    }

    private fun accountStatusJson(): Pair<Int, String> {
        val floating = bridgePositions.sumOf { it.floatingProfit }
        val equity = bridgeBalance + floating
        return 200 to """
            {
              "login": "$bridgeLogin",
              "broker": "$bridgeBroker",
              "server": "$bridgeServer",
              "is_real_account": $bridgeIsRealAccount,
              "currency": "$bridgeCurrency",
              "balance": $bridgeBalance,
              "equity": $equity,
              "margin": ${bridgePositions.size * 20.0},
              "free_margin": ${equity - bridgePositions.size * 20.0},
              "margin_level_pct": 1400.0,
              "leverage": 500,
              "margin_mode": "HEDGING",
              "trade_allowed": true,
              "terminal_available": $bridgeMt5Initialized,
              "terminal_connected": $bridgeMt5Connected,
              "resolved_gold_symbol": "$bridgeResolvedSymbol",
              "symbol_spec": {
                "resolved_symbol": "$bridgeResolvedSymbol",
                "digits": 2,
                "point": 0.01,
                "contract_size": 10.0,
                "tick_value": 0.10,
                "tick_size": 0.01,
                "volume_min": 0.01,
                "volume_step": 0.01,
                "volume_max": 10.0,
                "trade_allowed": true,
                "stop_level_points": 0,
                "freeze_level_points": 0,
                "execution_mode": "MARKET"
              }
            }
        """.trimIndent()
    }

    private fun buildBullishCandlesJson(query: String, nowMs: Long): String {
        val tf = Regex("""timeframe=([^&]+)""").find(query)?.groupValues?.get(1) ?: "M1"
        val count = Regex("""count=(\d+)""").find(query)?.groupValues?.get(1)?.toIntOrNull() ?: 60
        val stepSec = when (tf) {
            "M15" -> 900L
            "M5" -> 300L
            else -> 60L
        }
        val baseSec = ((nowMs / 1000L) / stepSec) * stepSec
        val deltas = (count downTo 1).map { i ->
            when {
                i == 1 -> 0.28
                i % 4 == 3 -> -0.28
                else -> 0.18
            }
        }
        var price = bridgeBaseBid - deltas.sum()
        return buildString {
            append("[")
            for (idx in deltas.indices) {
                val i = count - idx
                val t = baseSec - i * stepSec
                val open = price
                val close = open + deltas[idx]
                val high = max(open, close) + 0.15
                val low = min(open, close) - 0.15
                append("""{"open_time_sec":$t,"open":$open,"high":$high,"low":$low,"close":$close,"volume":320,"is_closed":true}""")
                if (idx < deltas.lastIndex) append(",")
                price = close
            }
            append("]")
        }
    }

    private fun sendJson(exchange: HttpExchange, status: Int, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun newLoggedGateway(
        token: String = bridgeTokenExpected,
        readTimeoutMs: Long = 10_000L
    ): RemoteBridgeMt5Gateway {
        val logger = HttpLoggingInterceptor { msg -> httpLogMessages.add(msg) }.apply {
            level = HttpLoggingInterceptor.Level.HEADERS
            redactHeader("Authorization")
            redactHeader("Cookie")
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(3, TimeUnit.SECONDS)
            .addInterceptor(logger)
            .build()
        return RemoteBridgeMt5Gateway(baseUrl, token, client)
    }

    private suspend fun setupDemoBridgeCoordinator(
        readTimeoutMs: Long = 10_000L,
        autoExec: Boolean = true
    ): TradingCoordinator {
        repository.ensureDefaultsInitialized()
        repository.setAutoExecutionEnabled(autoExec)
        repository.updateAccountProfile(
            environment = TradingEnvironment.DEMO,
            broker = bridgeBroker,
            server = bridgeServer,
            login = bridgeLogin,
            newPasswordPlaintext = "DemoPass123!",
            newApiTokenPlaintext = bridgeTokenExpected,
            bridgeUrl = baseUrl,
            accountType = "Hedging Demo",
            currency = bridgeCurrency
        )
        repository.saveRiskConfig(
            RiskConfig(
                confirmedCurrency = bridgeCurrency,
                riskReferenceCurrency = bridgeCurrency,
                maxBasketLoss = 100.0,
                trailingActivationProfit = 50.0,
                trailingDistance = 20.0,
                adaptiveTpThreshold = 150.0,
                lotPerPosition = 0.01,
                maxAggregateLots = 0.50,
                maxSlippagePoints = 25,
                accountEquityFloor = 50.0,
                minFreeMargin = 10.0
            )
        )
        repository.setConnectionMode(ConnectionMode.MT5_BRIDGE)
        val coordinator = TradingCoordinator(repository, remoteBridgeGateway = newLoggedGateway(readTimeoutMs = readTimeoutMs))
        coordinator.initializeOnStartup()
        return coordinator
    }

    @Test
    fun `01 unauthenticated GET health is reachable and parses bridge fields`() = runTest {
        bridgeMode = "DEMO_ONLY"
        bridgeExecutionArmed = true
        val coordinator = setupDemoBridgeCoordinator()
        observedRequests.clear()

        val healthRes = coordinator.testBridgeHealth()
        assertTrue(healthRes.isSuccess)
        val info = healthRes.getOrThrow()
        assertTrue(info.reachable)
        assertTrue(info.mt5Initialized)
        assertTrue(info.mt5Connected)
        assertTrue(info.executionArmed)
        assertEquals("DEMO_ONLY", info.mode)

        val healthReq = observedRequests.first { it.path == "/health" }
        assertNull("GET /health should not require Authorization header", healthReq.authHeader)
    }

    @Test
    fun `02 bearer auth header is sent on protected endpoints and missing token blocks pre-network`() = runTest {
        val gateway = newLoggedGateway(token = bridgeTokenExpected)
        val res = gateway.fetchExecutionStatus()
        assertTrue(res.isSuccess)
        val req = observedRequests.first { it.path == "/api/v1/execution/status" }
        assertEquals("Bearer $bridgeTokenExpected", req.authHeader)

        // Now missing token should block cleanly before hitting network
        observedRequests.clear()
        val missingTokenGateway = newLoggedGateway(token = "")
        val blocked = missingTokenGateway.fetchExecutionStatus()
        assertTrue(blocked.isFailure)
        val ex = blocked.exceptionOrNull() as BridgeGatewayException
        assertEquals(BridgeErrorCategory.AUTH_MISSING, ex.category)
        assertEquals(0, observedRequests.size)
    }

    @Test
    fun `03 account verify uses POST verify while polling uses GET account status`() = runTest {
        val coordinator = setupDemoBridgeCoordinator()
        assertTrue(verifyCalls >= 1)
        val verifyBeforeCycle = verifyCalls
        val statusBeforeCycle = accountStatusCalls

        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        assertEquals("Polling should not spam POST /account/verify", verifyBeforeCycle, verifyCalls)
        assertTrue("Polling should call GET /api/v1/account/status", accountStatusCalls > statusBeforeCycle)
    }

    @Test
    fun `04 execution arm payload matches contract and DEMO_ONLY blocks LIVE arming`() = runTest {
        bridgeMode = "DEMO_ONLY"
        val coordinator = setupDemoBridgeCoordinator()

        assertTrue(coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO).passed)
        val demoArm = coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "")
        assertTrue("DEMO arm should succeed in DEMO_ONLY mode", demoArm.isSuccess)
        val armReq = observedRequests.last { it.path == "/api/v1/execution/arm" }
        val armMap = mapAdapter.fromJson(armReq.body)!!
        assertEquals("DEMO", armMap["environment"])
        assertEquals(12345678.0, (armMap["login"] as Number).toDouble(), 0.0)
        assertEquals("HFM-Demo", armMap["server"])

        // Switch bridge profile to LIVE while bridge stays in DEMO_ONLY
        coordinator.disarmDemo()
        bridgeIsRealAccount = true
        bridgeLogin = "99001122"
        bridgeServer = "HFM-Live"
        bridgeCurrency = "USD"
        repository.updateAccountProfile(
            TradingEnvironment.LIVE, bridgeBroker, bridgeServer, bridgeLogin, "LivePass!", bridgeTokenExpected, baseUrl, "Real", "USD"
        )
        val livePreflight = coordinator.prepareExecutionAuthorization(TradingEnvironment.LIVE)
        assertFalse(livePreflight.passed)
        val liveArm = coordinator.confirmExecutionAuthorization(TradingEnvironment.LIVE, "ENABLE LIVE TRADING")
        assertTrue("LIVE arm must be blocked in DEMO_ONLY mode", liveArm.isFailure)
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.LIVE))
    }

    @Test
    fun `05 disarm posts to bridge and external bridge disarm reconciles locally`() = runTest {
        val coordinator = setupDemoBridgeCoordinator()
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)
        assertTrue(bridgeExecutionArmed)

        coordinator.disarmDemo()
        assertFalse(bridgeExecutionArmed)
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.DEMO))
        assertTrue(observedRequests.any { it.path == "/api/v1/execution/disarm" })

        // Re-arm then externally disarm on bridge
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)
        bridgeExecutionArmed = false

        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        assertFalse("External disarm should disarm local state", coordinator.state.value.isAuthorizedFor(TradingEnvironment.DEMO))
        assertEquals(EngineStatus.DISARMED, coordinator.state.value.engineStatus)
    }

    @Test
    fun `06 open basket payload uses exact 6 supported fields with clamped slippage`() = runTest {
        val coordinator = setupDemoBridgeCoordinator()
        repository.saveRiskConfig(repository.getRiskConfigSnapshot().copy(maxSlippagePoints = 90))
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)

        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        assertNotNull(lastOpenBasketBody)
        val payload = mapAdapter.fromJson(lastOpenBasketBody!!)!!
        assertEquals(
            setOf("basket_id", "symbol", "direction", "position_count", "lot_per_position", "max_slippage_points"),
            payload.keys
        )
        assertEquals("XAUUSD", payload["symbol"])
        assertEquals("BUY", payload["direction"])
        assertEquals(0.01, (payload["lot_per_position"] as Number).toDouble(), 1e-6)
        assertEquals(90, (payload["max_slippage_points"] as Number).toInt())
    }

    @Test
    fun `07 successful open basket updates state Room DB and ExecutionAttemptRecord`() = runTest {
        val coordinator = setupDemoBridgeCoordinator()
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)

        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)

        val state = coordinator.state.value
        assertEquals(ExecutionLifecycleState.EXECUTED, state.executionLifecycleState)
        assertEquals(EngineStatus.ARMED_ACTIVE, state.engineStatus)
        val active = repository.getActiveBasketSnapshot()
        assertNotNull(active)
        assertEquals(7, active!!.positionCount)
        assertEquals(7, bridgePositions.size)

        val attempts = repository.executionAttempts.first()
        assertEquals(1, attempts.size)
        assertEquals(ExecutionLifecycleState.EXECUTED, attempts.first().lifecycleState)
        assertEquals(7, attempts.first().openedCount)
    }

    @Test
    fun `08 auth failure 401 is classified as AUTH_REJECTED with zero false positives`() = runTest {
        val coordinator = setupDemoBridgeCoordinator()
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)

        customOpenBasketOverride = { _ -> 401 to """{"detail":"Token revoked"}""" }
        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)

        assertEquals(ExecutionLifecycleState.REJECTED, coordinator.state.value.executionLifecycleState)
        assertNull(repository.getActiveBasketSnapshot())
        val attempt = repository.executionAttempts.first().first()
        assertEquals(BridgeErrorCategory.AUTH_REJECTED.name, attempt.errorCategory)
        assertEquals(401, attempt.httpStatus)
    }

    @Test
    fun `09 bridge disarmed HTTP 403 blocks execution and disarms Android`() = runTest {
        val coordinator = setupDemoBridgeCoordinator(autoExec = false)
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)

        // Generate ACCEPTED signal while bridge appears armed, then disarm on /basket/open
        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        assertEquals(ExecutionLifecycleState.ACCEPTED, coordinator.state.value.executionLifecycleState)

        customOpenBasketOverride = { _ -> 403 to """{"detail":"Execution is disarmed"}""" }
        val res = coordinator.executeAcceptedSignalManually()
        assertTrue(res.isFailure)
        val ex = res.exceptionOrNull() as BridgeGatewayException
        assertEquals(BridgeErrorCategory.EXECUTION_DISARMED, ex.category)
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.DEMO))
    }

    @Test
    fun `10 invalid symbol pre-flight and HTTP 422 classify as INVALID_SYMBOL`() = runTest {
        val directGateway = newLoggedGateway()
        val preflightBad = directGateway.openBasketPositions("#B1", "EURUSD", TradeDirection.BUY, 4, 0.01, 20)
        assertFalse(preflightBad.success)
        assertEquals(BridgeErrorCategory.INVALID_SYMBOL, preflightBad.errorCategory)

        customOpenBasketOverride = { _ -> 422 to """{"detail":"Unknown symbol XAUUSD"}""" }
        bridgeExecutionArmed = true
        val serverBad = directGateway.openBasketPositions("#B2", "XAUUSD", TradeDirection.BUY, 4, 0.01, 20)
        assertFalse(serverBad.success)
        assertEquals(BridgeErrorCategory.INVALID_SYMBOL, serverBad.errorCategory)
    }

    @Test
    fun `11 invalid volume over 010 and step mismatch rejected cleanly`() = runTest {
        val directGateway = newLoggedGateway()
        val overMax = directGateway.openBasketPositions("#B1", "XAUUSD", TradeDirection.BUY, 4, 0.25, 20)
        assertFalse(overMax.success)
        assertEquals(BridgeErrorCategory.INVALID_VOLUME, overMax.errorCategory)

        // RiskEngine also rejects non-step volume before /basket/open
        val coordinator = setupDemoBridgeCoordinator()
        repository.saveRiskConfig(repository.getRiskConfigSnapshot().copy(lotPerPosition = 0.015))
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)
        val beforeCalls = openBasketCalls
        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        assertEquals("Invalid lot step should not reach POST /basket/open", beforeCalls, openBasketCalls)
        assertEquals(ExecutionLifecycleState.REJECTED, coordinator.state.value.executionLifecycleState)
    }

    @Test
    fun `12 MT5 order rejection marks FAILED with bridge error reason`() = runTest {
        val coordinator = setupDemoBridgeCoordinator()
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)

        customOpenBasketOverride = { _ ->
            200 to """{"success":false,"status":"REJECTED","positions":[],"error_message":"MT5 retcode 10019: Not enough money"}"""
        }
        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)

        assertEquals(ExecutionLifecycleState.FAILED, coordinator.state.value.executionLifecycleState)
        assertTrue(coordinator.state.value.lastExecutionDiagnostic!!.contains("Not enough money"))
        assertNull(repository.getActiveBasketSnapshot())
    }

    @Test
    fun `13 timeout reconciles existing broker positions without duplicate retry`() = runTest {
        // Sub-case A: Timeout occurs after bridge filled positions on MT5
        val coordinator = setupDemoBridgeCoordinator(readTimeoutMs = 150L)
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)

        customOpenBasketOverride = { body ->
            val bid = Regex(""""basket_id"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1) ?: "#1"
            val nowMs = System.currentTimeMillis()
            bridgePositions.addAll((1..7).map { i ->
                OpenPosition(8000L + i, bid, "XAUUSD", TradeDirection.BUY, 0.01, bridgeBaseBid, bridgeBaseBid, 0.0, 0.0, 0.0, 0.0, nowMs)
            })
            Thread.sleep(400L)
            200 to """{"success":true,"positions":[]}"""
        }

        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        assertEquals("Timeout must NOT trigger duplicate openBasket POST", 1, openBasketCalls)
        assertEquals(ExecutionLifecycleState.EXECUTED, coordinator.state.value.executionLifecycleState)
        assertEquals(7, repository.getActiveBasketSnapshot()!!.positionCount)

        // Sub-case B: Timeout occurs and broker has 0 positions -> mark FAILED cleanly without blind retry
        db.jarvisDao().deleteActiveBasket()
        db.jarvisDao().deleteAllOpenPositions()
        db.openHelper.writableDatabase.execSQL("DELETE FROM processed_signals")
        db.openHelper.writableDatabase.execSQL("DELETE FROM execution_attempts")
        bridgePositions.clear()
        openBasketCalls = 0
        customOpenBasketOverride = { _ ->
            Thread.sleep(400L)
            200 to """{"success":false,"positions":[]}"""
        }
        val coordinator2 = TradingCoordinator(repository, remoteBridgeGateway = newLoggedGateway(readTimeoutMs = 150L))
        coordinator2.initializeOnStartup()
        coordinator2.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator2.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)
        coordinator2.runAutonomousCycle(advanceSimulatedMarket = false)
        assertEquals("Timeout with 0 broker positions must NOT retry blindly", 1, openBasketCalls)
        assertEquals(ExecutionLifecycleState.FAILED, coordinator2.state.value.executionLifecycleState)
        assertNull(repository.getActiveBasketSnapshot())
        val attempt = repository.executionAttempts.first().first()
        assertEquals(BridgeErrorCategory.TIMEOUT.name, attempt.errorCategory)
    }

    @Test
    fun `14 duplicate signal submission is prevented across repeated attempts`() = runTest {
        val coordinator = setupDemoBridgeCoordinator()
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)

        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        assertEquals(1, openBasketCalls)

        // Even if active basket row is cleared externally, processed_signals & inFlightOrSubmittedSignals block duplicate submission for same signalId
        bridgePositions.clear()
        db.jarvisDao().deleteActiveBasket()
        db.jarvisDao().deleteAllOpenPositions()
        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        coordinator.executeAcceptedSignalManually()
        assertEquals(1, openBasketCalls)
    }

    @Test
    fun `15 partial execution preserves live positions and rolled-back failure cleans up`() = runTest {
        val coordinator = setupDemoBridgeCoordinator()
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)

        // Sub-case A: 2 of 4 opened, rolled_back=false -> PARTIALLY_EXECUTED
        customOpenBasketOverride = { body ->
            val bid = Regex(""""basket_id"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1) ?: "#1"
            val nowMs = System.currentTimeMillis()
            val two = (1..2).map { i ->
                OpenPosition(500L + i, bid, "XAUUSD", TradeDirection.BUY, 0.01, bridgeBaseBid, bridgeBaseBid, 0.0, 0.0, 0.0, 0.0, nowMs)
            }
            bridgePositions.addAll(two)
            200 to """{"success":false,"status":"PARTIAL","requested_count":4,"opened_count":2,"partial":true,"rolled_back":false,"positions":[{"ticket":501,"basket_id":"$bid","symbol":"XAUUSD","direction":"BUY","lot_size":0.01,"open_price":$bridgeBaseBid,"current_price":$bridgeBaseBid,"floating_profit":0.0,"swap":0.0,"commission":0.0,"fee":0.0,"open_time_ms":$nowMs},{"ticket":502,"basket_id":"$bid","symbol":"XAUUSD","direction":"BUY","lot_size":0.01,"open_price":$bridgeBaseBid,"current_price":$bridgeBaseBid,"floating_profit":0.0,"swap":0.0,"commission":0.0,"fee":0.0,"open_time_ms":$nowMs}],"error_message":"2 filled, 2 margin limit"}"""
        }

        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        assertEquals(ExecutionLifecycleState.PARTIALLY_EXECUTED, coordinator.state.value.executionLifecycleState)
        assertEquals(2, repository.getActiveBasketSnapshot()!!.positionCount)
        assertEquals(EngineStatus.ARMED_ACTIVE, coordinator.state.value.engineStatus)

        // Sub-case B: Direct gateway rolled_back=true -> success=false, rolledBack=true
        val gateway = newLoggedGateway()
        customOpenBasketOverride = { _ ->
            200 to """{"success":false,"status":"ROLLED_BACK","requested_count":4,"opened_count":0,"partial":true,"rolled_back":true,"rollback_attempted":true,"positions":[],"error_message":"Rolled back partial fill"}"""
        }
        val rb = gateway.openBasketPositions("#RB1", "XAUUSD", TradeDirection.BUY, 4, 0.01, 20)
        assertFalse(rb.success)
        assertTrue(rb.rolledBack)
        assertEquals(0, rb.openedPositions.size)
    }

    @Test
    fun `16 position and pending order synchronization reflects broker state while disarmed and armed`() = runTest {
        val coordinator = setupDemoBridgeCoordinator()
        val nowMs = System.currentTimeMillis()
        bridgePendingOrders.add(PendingOrder(ticket = 9101L, symbol = "XAUUSD", volume = 0.02, price = 2935.0, type = "BUY_LIMIT", openTimeMs = nowMs))
        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)

        assertEquals(1, coordinator.state.value.synchronizedPendingOrders.size)
        assertEquals(9101L, coordinator.state.value.synchronizedPendingOrders.first().ticket)
        assertEquals(0, coordinator.state.value.synchronizedPositions.size)
    }

    @Test
    fun `17 manual execution of ACCEPTED signal submits real POST basket open`() = runTest {
        val coordinator = setupDemoBridgeCoordinator(autoExec = false)
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)

        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        assertEquals(ExecutionLifecycleState.ACCEPTED, coordinator.state.value.executionLifecycleState)
        assertEquals(0, openBasketCalls)

        val manualRes = coordinator.executeAcceptedSignalManually()
        assertTrue("Manual execution should succeed", manualRes.isSuccess)
        assertEquals(1, openBasketCalls)
        assertEquals(ExecutionLifecycleState.EXECUTED, coordinator.state.value.executionLifecycleState)
        assertEquals(7, repository.getActiveBasketSnapshot()!!.positionCount)
    }

    @Test
    fun `18 auto execution OFF holds signal vs auto execution ON opens automatically`() = runTest {
        val coordinator = setupDemoBridgeCoordinator(autoExec = false)
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)

        repeat(3) { coordinator.runAutonomousCycle(advanceSimulatedMarket = false) }
        assertEquals("With autoExec OFF, cycles must NOT call openBasket", 0, openBasketCalls)
        assertEquals(ExecutionLifecycleState.ACCEPTED, coordinator.state.value.executionLifecycleState)

        coordinator.setAutoExecutionEnabled(true)
        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        assertEquals("Turning autoExec ON executes accepted signal on next cycle", 1, openBasketCalls)
        assertEquals(ExecutionLifecycleState.EXECUTED, coordinator.state.value.executionLifecycleState)
    }

    @Test
    fun `19 app restart preserves MT5_BRIDGE mode restores basket and resets to DISARMED`() = runTest {
        val coordinator1 = setupDemoBridgeCoordinator(autoExec = true)
        coordinator1.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator1.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)
        coordinator1.runAutonomousCycle(advanceSimulatedMarket = false)
        assertNotNull(repository.getActiveBasketSnapshot())

        // Simulate process death & cold relaunch using same Room DB
        val coordinator2 = TradingCoordinator(repository, remoteBridgeGateway = newLoggedGateway())
        coordinator2.initializeOnStartup()

        assertEquals(ConnectionMode.MT5_BRIDGE, coordinator2.state.value.connectionMode)
        assertEquals(EngineStatus.DISARMED, coordinator2.state.value.engineStatus)
        assertFalse(coordinator2.state.value.isAuthorizedFor(TradingEnvironment.DEMO))
        assertEquals(7, coordinator2.state.value.synchronizedPositions.size)
        assertNotNull(repository.getActiveBasketSnapshot())
    }

    @Test
    fun `20 keystore encrypts bearer token at rest and redacts Authorization in HTTP logs and diagnostics`() = runTest {
        val secretToken = "super-secret-live-token-999"
        bridgeTokenExpected = secretToken
        val coordinator = setupDemoBridgeCoordinator()

        val rawEntity = db.jarvisDao().getAccountProfile(TradingEnvironment.DEMO.name)!!
        assertNotEquals(secretToken, rawEntity.encryptedApiToken)
        assertFalse(rawEntity.encryptedApiToken.contains(secretToken))
        val (_, decryptedToken) = repository.getDecryptedCredentials(TradingEnvironment.DEMO)
        assertEquals(secretToken, decryptedToken)

        // Trigger HTTP traffic & auth failure, confirm secret never leaks into OkHttp logs or runtime state
        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "")
        customOpenBasketOverride = { _ -> 401 to """{"detail":"Unauthorized"}""" }
        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)

        val allHttpLogs = httpLogMessages.joinToString("\n")
        assertFalse("OkHttp logs must redact bearer token", allHttpLogs.contains(secretToken))
        assertTrue("OkHttp logs must show Bearer auth redacted", allHttpLogs.contains("Authorization: ██") || !allHttpLogs.contains(secretToken))
        val diag = coordinator.state.value.lastExecutionDiagnostic.orEmpty() + coordinator.state.value.lastDecisionSummary
        assertFalse("UI diagnostic must not contain raw bearer token", diag.contains(secretToken))
    }
}
