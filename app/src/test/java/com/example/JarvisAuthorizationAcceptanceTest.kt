package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.ConnectionMode
import com.example.core.model.EngineStatus
import com.example.core.model.OpenPosition
import com.example.core.model.OperationalState
import com.example.core.model.RiskConfig
import com.example.core.model.TradeDirection
import com.example.core.model.TradingEnvironment
import com.example.engine.TradingCoordinator
import com.example.gateway.RemoteBridgeMt5Gateway
import com.example.gateway.SimulatedMt5Gateway
import com.example.persistence.JarvisDatabase
import com.example.persistence.JarvisRepository
import com.example.security.AndroidKeystoreCredentialCipher
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import kotlin.math.max
import kotlin.math.min

/**
 * Mandatory 10 Acceptance Tests for Settings Manual Autonomous Execution Authorization & Account Isolation.
 * Uses a real local HTTP server backed by JDK HttpServer to exercise RemoteBridgeMt5Gateway end-to-end.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisAuthorizationAcceptanceTest {

    private lateinit var db: JarvisDatabase
    private lateinit var repository: JarvisRepository
    private lateinit var httpServer: HttpServer
    private lateinit var baseUrl: String

    @Volatile
    private var bridgeIsRealAccount = true
    @Volatile
    private var bridgeLogin = "88001122"
    @Volatile
    private var bridgeBroker = "BrokerLive"
    @Volatile
    private var bridgeServer = "BrokerLive-Real01"
    @Volatile
    private var bridgeCurrency = "USD"
    @Volatile
    private var bridgeBalance = 10000.0
    @Volatile
    private var bridgeBaseBid = 2945.0
    @Volatile
    private var bridgePositions = mutableListOf<OpenPosition>()
    @Volatile
    private var bridgeRefuseCloseLeaveResidual = false
    @Volatile
    private var bridgeOpenCalls = 0
    @Volatile
    private var bridgeExecutionArmed = false
    @Volatile
    private var bridgeMode = "DEMO_AND_LIVE"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = JarvisRepository(db.jarvisDao(), AndroidKeystoreCredentialCipher())

        bridgeIsRealAccount = true
        bridgeLogin = "88001122"
        bridgeBroker = "BrokerLive"
        bridgeServer = "BrokerLive-Real01"
        bridgeCurrency = "USD"
        bridgeBalance = 10000.0
        bridgeBaseBid = 2945.0
        bridgePositions = mutableListOf()
        bridgeRefuseCloseLeaveResidual = false
        bridgeOpenCalls = 0
        bridgeExecutionArmed = false
        bridgeMode = "DEMO_AND_LIVE"

        httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        httpServer.createContext("/") { exchange ->
            handleBridgeRequest(exchange)
        }
        httpServer.start()
        baseUrl = "http://127.0.0.1:${httpServer.address.port}/"
    }

    @After
    fun tearDown() {
        httpServer.stop(0)
        db.close()
    }

    private fun handleBridgeRequest(exchange: HttpExchange) {
        val path = exchange.requestURI.path
        val query = exchange.requestURI.rawQuery.orEmpty()
        val body = exchange.requestBody.bufferedReader().readText()
        val nowMs = System.currentTimeMillis()

        val (status, json) = when (path) {
            "/health", "/api/v1/bridge/status" -> {
                200 to """{"status":"ok","service":"jarvis-mt5-bridge","port":8000,"mt5_initialized":true,"mt5_connected":true,"execution_armed":$bridgeExecutionArmed,"mode":"$bridgeMode"}"""
            }
            "/api/v1/execution/arm" -> {
                val env = Regex(""""environment"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1) ?: "DEMO"
                val login = Regex(""""login"\s*:\s*(\d+)""").find(body)?.groupValues?.get(1)?.toLongOrNull() ?: 88001122L
                val server = Regex(""""server"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1) ?: bridgeServer
                bridgeExecutionArmed = true
                200 to """{"armed":true,"execution_armed":true,"environment":"$env","mode":"$bridgeMode","login":$login,"server":"$server"}"""
            }
            "/api/v1/execution/disarm" -> {
                bridgeExecutionArmed = false
                200 to """{"armed":false,"execution_armed":false,"mode":"$bridgeMode"}"""
            }
            "/api/v1/execution/status" -> {
                200 to """{"armed":$bridgeExecutionArmed,"execution_armed":$bridgeExecutionArmed,"mode":"$bridgeMode"}"""
            }
            "/api/v1/account/verify", "/api/v1/account/status" -> {
                val floating = bridgePositions.sumOf { it.floatingProfit }
                val equity = bridgeBalance + floating
                200 to """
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
                      "margin_level_pct": 1200.0,
                      "leverage": 500,
                      "margin_mode": "HEDGING",
                      "trade_allowed": true,
                      "terminal_available": true,
                      "terminal_connected": true,
                      "resolved_gold_symbol": "XAUUSD",
                      "symbol_spec": {
                        "resolved_symbol": "XAUUSD",
                        "digits": 2,
                        "point": 0.01,
                        "contract_size": 100.0,
                        "tick_value": 1.0,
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
            "/api/v1/market/tick" -> {
                200 to """
                    {
                      "symbol": "XAUUSD",
                      "bid": $bridgeBaseBid,
                      "ask": ${bridgeBaseBid + 0.14},
                      "spread_points": 14,
                      "daily_change": 12.5,
                      "daily_change_pct": 0.42,
                      "timestamp_ms": $nowMs
                    }
                """.trimIndent()
            }
            "/api/v1/market/candles" -> {
                val tf = Regex("""timeframe=([^&]+)""").find(query)?.groupValues?.get(1) ?: "M1"
                val count = Regex("""count=(\d+)""").find(query)?.groupValues?.get(1)?.toIntOrNull() ?: 60
                val stepSec = when (tf) {
                    "M15" -> 900L
                    "M5" -> 300L
                    else -> 60L
                }
                val baseSec = ((nowMs / 1000L) / stepSec) * stepSec
                // Build non-monotonic bullish stair-step deltas anchored to bridgeBaseBid:
                // 3 up (+0.18) and 1 pullback (-0.28) => EMA9 > EMA21 > EMA50, RSI ~ 65 (in 50..73), ATR > 0.12
                // Last closed candle (i == 1) gains +0.28 so it breaks recent range high cleanly.
                val deltas = (count downTo 1).map { i ->
                    when {
                        i == 1 -> 0.28
                        i % 4 == 3 -> -0.28
                        else -> 0.18
                    }
                }
                var price = bridgeBaseBid - deltas.sum()
                val candlesJson = buildString {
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
                200 to candlesJson
            }
            "/api/v1/calc_profit" -> {
                val dir = Regex(""""direction":"([^"]+)"""").find(body)?.groupValues?.get(1) ?: "BUY"
                val vol = Regex(""""volume":([0-9.]+)""").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.07
                val openP = Regex(""""open_price":([0-9.]+)""").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: bridgeBaseBid
                val closeP = Regex(""""close_price":([0-9.]+)""").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: bridgeBaseBid
                val diff = if (dir == "BUY") closeP - openP else openP - closeP
                val profit = diff * vol * 100.0
                200 to """{"profit":$profit}"""
            }
            "/api/v1/positions" -> {
                val positionsJson = bridgePositions.joinToString(prefix = "[", postfix = "]") { pos ->
                    """
                    {
                      "ticket": ${pos.ticket},
                      "basket_id": "${pos.basketId}",
                      "symbol": "${pos.symbol}",
                      "direction": "${pos.direction.name}",
                      "lot_size": ${pos.lotSize},
                      "open_price": ${pos.openPrice},
                      "current_price": $bridgeBaseBid,
                      "floating_profit": ${(bridgeBaseBid - pos.openPrice) * pos.lotSize * 100.0},
                      "swap": ${pos.swap},
                      "commission": ${pos.commission},
                      "fee": ${pos.fee},
                      "open_time_ms": ${pos.openTimeMs}
                    }
                    """.trimIndent()
                }
                200 to positionsJson
            }
            "/api/v1/orders" -> 200 to "[]"
            "/api/v1/basket/open" -> {
                bridgeOpenCalls++
                val basketId = Regex(""""basket_id":"([^"]+)"""").find(body)?.groupValues?.get(1) ?: "#LIVE1"
                val posCount = Regex(""""position_count":(\d+)""").find(body)?.groupValues?.get(1)?.toIntOrNull() ?: 7
                val lot = Regex(""""lot_per_position":([0-9.]+)""").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.01
                val opened = (1..posCount).map { idx ->
                    OpenPosition(
                        ticket = 90000L + idx,
                        basketId = basketId,
                        symbol = "XAUUSD",
                        direction = TradeDirection.BUY,
                        lotSize = lot,
                        openPrice = bridgeBaseBid + 0.14,
                        currentPrice = bridgeBaseBid,
                        floatingProfit = -0.14,
                        swap = 0.0,
                        commission = -0.07,
                        fee = 0.0,
                        openTimeMs = nowMs
                    )
                }
                bridgePositions.clear()
                bridgePositions.addAll(opened)
                val posJson = opened.joinToString(prefix = "[", postfix = "]") { pos ->
                    """{"ticket":${pos.ticket},"basket_id":"${pos.basketId}","symbol":"XAUUSD","direction":"BUY","lot_size":${pos.lotSize},"open_price":${pos.openPrice},"current_price":${pos.currentPrice},"floating_profit":${pos.floatingProfit},"swap":0.0,"commission":${pos.commission},"fee":0.0,"open_time_ms":${pos.openTimeMs}}"""
                }
                200 to """{"success":true,"positions":$posJson,"error_message":null}"""
            }
            "/api/v1/basket/close_all" -> {
                if (bridgeRefuseCloseLeaveResidual) {
                    if (bridgePositions.size > 1) {
                        bridgePositions = mutableListOf(bridgePositions.first())
                    }
                    200 to """{"success":true,"closed_tickets":[],"average_exit_price":$bridgeBaseBid,"total_realized_pnl":0.0,"total_commission":0.0,"total_swap":0.0,"remaining_open_count":0,"error_message":null}"""
                } else {
                    val tickets = bridgePositions.map { it.ticket }
                    bridgePositions.clear()
                    200 to """{"success":true,"closed_tickets":${tickets.joinToString(prefix = "[", postfix = "]")},"average_exit_price":$bridgeBaseBid,"total_realized_pnl":15.0,"total_commission":-0.5,"total_swap":0.0,"remaining_open_count":0,"error_message":null}"""
                }
            }
            else -> 404 to """{"error":"not_found"}"""
        }

        val bytes = json.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun newRemoteBridgeGateway(): RemoteBridgeMt5Gateway =
        RemoteBridgeMt5Gateway(baseUrl, "test-bearer-token")

    private suspend fun configureLiveProfile() {
        repository.saveRiskConfig(
            RiskConfig(
                confirmedCurrency = "USD",
                riskReferenceCurrency = "USD",
                maxBasketLoss = 50.0,
                trailingActivationProfit = 20.0,
                trailingDistance = 8.0,
                adaptiveTpThreshold = 60.0,
                accountEquityFloor = 20.0,
                minFreeMargin = 5.0
            )
        )
        repository.updateAccountProfile(
            environment = TradingEnvironment.LIVE,
            broker = bridgeBroker,
            server = bridgeServer,
            login = bridgeLogin,
            newPasswordPlaintext = "LivePass123!",
            newApiTokenPlaintext = "test-bearer-token",
            bridgeUrl = baseUrl,
            accountType = "Real Standard Hedging",
            currency = "USD"
        )
    }

    private suspend fun prepareOfflineSimHarness() {
        repository.ensureDefaultsInitialized()
        repository.setConnectionMode(ConnectionMode.SIMULATION)
        repository.updateAccountProfile(
            environment = TradingEnvironment.DEMO,
            broker = "Demo MT5 Broker (Sim)",
            server = "Demo-Server-01",
            login = "12345678",
            newPasswordPlaintext = "SimPass123!",
            newApiTokenPlaintext = "",
            bridgeUrl = "",
            accountType = "Demo Cent Hedging",
            currency = "USC"
        )
    }

    // Acceptance Test 1: Demo connection without authorization cannot execute trades.
    @Test
    fun `AT1 demo connection without authorization cannot execute trades`() = runTest {
        prepareOfflineSimHarness()
        val sim = SimulatedMt5Gateway().apply { simulatedTrendBias = 0.25 }
        val coordinator = TradingCoordinator(repository, simulatedGateway = sim)
        coordinator.initializeOnStartup(allowOfflineSimHarness = true)

        assertTrue(coordinator.state.value.isConnected)
        assertTrue(coordinator.state.value.isAccountVerified)
        assertEquals(OperationalState.DISARMED, coordinator.state.value.operationalState)
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.DEMO))

        repeat(20) { coordinator.runAutonomousCycle(advanceSimulatedMarket = true) }

        assertNull(repository.getActiveBasketSnapshot())
        assertEquals(0, sim.fetchOpenPositions().getOrThrow().size)
    }

    // Acceptance Test 2: Explicit Demo authorization enables autonomous execution.
    @Test
    fun `AT2 explicit demo authorization enables autonomous execution`() = runTest {
        prepareOfflineSimHarness()
        val sim = SimulatedMt5Gateway().apply { simulatedTrendBias = 0.14 }
        val coordinator = TradingCoordinator(repository, simulatedGateway = sim)
        coordinator.initializeOnStartup(allowOfflineSimHarness = true)

        val preflight = coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue("Preflight failed: ${preflight.summaryMessage}", preflight.passed)
        assertEquals(6, preflight.steps.size)
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.DEMO))

        val authRes = coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "")
        assertTrue(authRes.isSuccess)
        assertTrue(coordinator.state.value.isAuthorizedFor(TradingEnvironment.DEMO))
        assertEquals(OperationalState.DEMO_AUTO_EXECUTING, coordinator.state.value.operationalState)

        var cycles = 0
        while (repository.getActiveBasketSnapshot() == null && cycles < 25) {
            coordinator.runAutonomousCycle(advanceSimulatedMarket = true)
            cycles++
        }
        assertNotNull(
            "Expected authorized DEMO engine to open a basket. Last decision: ${coordinator.state.value.lastDecisionSummary}",
            repository.getActiveBasketSnapshot()
        )
    }

    // Acceptance Test 3: Live connection without authorization cannot execute trades.
    @Test
    fun `AT3 live connection without authorization cannot execute trades`() = runTest {
        repository.ensureDefaultsInitialized()
        configureLiveProfile()
        val coordinator = TradingCoordinator(repository, remoteBridgeGateway = newRemoteBridgeGateway())
        coordinator.initializeOnStartup()

        coordinator.switchEnvironment(TradingEnvironment.LIVE)
        assertEquals(TradingEnvironment.LIVE, coordinator.state.value.activeEnvironment)
        assertEquals(OperationalState.DISARMED, coordinator.state.value.operationalState)
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.LIVE))

        val preflight = coordinator.prepareExecutionAuthorization(TradingEnvironment.LIVE)
        assertTrue(preflight.passed)
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.LIVE))

        repeat(5) { coordinator.runAutonomousCycle(advanceSimulatedMarket = false) }
        assertEquals(0, bridgeOpenCalls)
        assertNull(repository.getActiveBasketSnapshot())
    }

    // Acceptance Test 4: Explicit Live authorization enables autonomous execution.
    @Test
    fun `AT4 explicit live authorization requires ENABLE LIVE TRADING and enables autonomous execution`() = runTest {
        repository.ensureDefaultsInitialized()
        configureLiveProfile()
        val coordinator = TradingCoordinator(repository, remoteBridgeGateway = newRemoteBridgeGateway())
        coordinator.initializeOnStartup()

        val preflight = coordinator.prepareExecutionAuthorization(TradingEnvironment.LIVE)
        assertTrue(preflight.passed)

        val wrongPhrase = coordinator.confirmExecutionAuthorization(TradingEnvironment.LIVE, "ENABLE LIVE")
        assertTrue(wrongPhrase.isFailure)
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.LIVE))
        assertEquals(OperationalState.DISARMED, coordinator.state.value.operationalState)

        val ok = coordinator.confirmExecutionAuthorization(TradingEnvironment.LIVE, "ENABLE LIVE TRADING")
        assertTrue(ok.isSuccess)
        assertTrue(coordinator.state.value.isAuthorizedFor(TradingEnvironment.LIVE))
        assertEquals(OperationalState.LIVE_AUTO_EXECUTING, coordinator.state.value.operationalState)

        var cycles = 0
        while (repository.getActiveBasketSnapshot() == null && cycles < 5) {
            bridgeBaseBid += 0.25
            coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
            cycles++
        }
        assertTrue(
            "Expected real MT5 Bridge open calls > 0. Last decision: ${coordinator.state.value.lastDecisionSummary}",
            bridgeOpenCalls > 0
        )
        assertNotNull(repository.getActiveBasketSnapshot())
    }

    // Acceptance Test 5: Demo authorization cannot enable Live execution.
    @Test
    fun `AT5 demo authorization cannot enable live execution`() = runTest {
        prepareOfflineSimHarness()
        configureLiveProfile()
        val sim = SimulatedMt5Gateway().apply { simulatedTrendBias = 0.14 }
        val coordinator = TradingCoordinator(repository, simulatedGateway = sim, remoteBridgeGateway = newRemoteBridgeGateway())
        coordinator.initializeOnStartup(allowOfflineSimHarness = true)

        coordinator.confirmAccountCurrency("USC")
        val demoPreflight = coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue("Demo preflight failed: ${demoPreflight.summaryMessage}", demoPreflight.passed)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)
        assertTrue(coordinator.state.value.isAuthorizedFor(TradingEnvironment.DEMO))
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.LIVE))

        coordinator.disarmDemo()
        coordinator.confirmAccountCurrency("USD")
        val switchRes = coordinator.switchEnvironment(TradingEnvironment.LIVE)
        assertTrue("Expected switch to LIVE to succeed", switchRes is com.example.engine.EnvironmentSwitchResult.Success)
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.LIVE))
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.DEMO))
        assertEquals(OperationalState.DISARMED, coordinator.state.value.operationalState)

        repeat(5) { coordinator.runAutonomousCycle(advanceSimulatedMarket = false) }
        assertEquals(0, bridgeOpenCalls)
    }

    // Acceptance Test 6: Changing accounts invalidates authorization.
    @Test
    fun `AT6 changing account credentials or runtime identity invalidates authorization immediately`() = runTest {
        repository.ensureDefaultsInitialized()
        configureLiveProfile()
        val coordinator = TradingCoordinator(repository, remoteBridgeGateway = newRemoteBridgeGateway())
        coordinator.initializeOnStartup()

        coordinator.prepareExecutionAuthorization(TradingEnvironment.LIVE)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.LIVE, "ENABLE LIVE TRADING").isSuccess)
        assertEquals(OperationalState.LIVE_AUTO_EXECUTING, coordinator.state.value.operationalState)

        repository.updateAccountProfile(
            TradingEnvironment.LIVE, bridgeBroker, bridgeServer, "99999999",
            "NewPass", "test-bearer-token", baseUrl, "Real", "USD"
        )
        coordinator.invalidateAuthorizationOnProfileChange(TradingEnvironment.LIVE)
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.LIVE))
        assertEquals(EngineStatus.DISARMED, coordinator.state.value.engineStatus)
        assertEquals(OperationalState.DISARMED, coordinator.state.value.operationalState)

        bridgeLogin = "99999999"
        coordinator.prepareExecutionAuthorization(TradingEnvironment.LIVE)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.LIVE, "ENABLE LIVE TRADING").isSuccess)
        assertEquals(OperationalState.LIVE_AUTO_EXECUTING, coordinator.state.value.operationalState)

        // Broker returns unexpected login mid-session!
        bridgeLogin = "77777777"
        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.LIVE))
        assertEquals(EngineStatus.DISARMED, coordinator.state.value.engineStatus)
        assertEquals(OperationalState.DISARMED, coordinator.state.value.operationalState)
        assertEquals(0, bridgeOpenCalls)
    }

    // Acceptance Test 7: Restart requires fresh verification and authorization.
    @Test
    fun `AT7 restart clears prior authorization and requires fresh verification and explicit confirmation`() = runTest {
        repository.ensureDefaultsInitialized()
        configureLiveProfile()
        val coordinator1 = TradingCoordinator(repository, remoteBridgeGateway = newRemoteBridgeGateway())
        coordinator1.initializeOnStartup()
        coordinator1.prepareExecutionAuthorization(TradingEnvironment.LIVE)
        assertTrue(coordinator1.confirmExecutionAuthorization(TradingEnvironment.LIVE, "ENABLE LIVE TRADING").isSuccess)
        assertEquals(OperationalState.LIVE_AUTO_EXECUTING, coordinator1.state.value.operationalState)

        val restartedCoordinator = TradingCoordinator(repository, remoteBridgeGateway = newRemoteBridgeGateway())
        restartedCoordinator.initializeOnStartup()

        assertEquals(TradingEnvironment.DEMO, restartedCoordinator.state.value.activeEnvironment)
        assertEquals(EngineStatus.DISARMED, restartedCoordinator.state.value.engineStatus)
        assertEquals(OperationalState.DISARMED, restartedCoordinator.state.value.operationalState)
        assertFalse(restartedCoordinator.state.value.isAuthorizedFor(TradingEnvironment.DEMO))
        assertFalse(restartedCoordinator.state.value.isAuthorizedFor(TradingEnvironment.LIVE))
        assertFalse(restartedCoordinator.state.value.liveActivationConfirmed)
    }

    // Acceptance Test 8: Disarming prevents new entries.
    @Test
    fun `AT8 disarming prevents any new autonomous entries`() = runTest {
        prepareOfflineSimHarness()
        val sim = SimulatedMt5Gateway().apply { simulatedTrendBias = 0.25 }
        val coordinator = TradingCoordinator(repository, simulatedGateway = sim)
        coordinator.initializeOnStartup(allowOfflineSimHarness = true)

        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)
        assertEquals(OperationalState.DEMO_AUTO_EXECUTING, coordinator.state.value.operationalState)

        coordinator.disarmDemo()
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.DEMO))
        assertEquals(OperationalState.DISARMED, coordinator.state.value.operationalState)

        repeat(20) { coordinator.runAutonomousCycle(advanceSimulatedMarket = true) }
        assertNull(repository.getActiveBasketSnapshot())
        assertEquals(0, sim.fetchOpenPositions().getOrThrow().size)
    }

    // Acceptance Test 9: Existing positions remain protected after disarming.
    @Test
    fun `AT9 existing positions remain open and trailing-protected after disarming`() = runTest {
        prepareOfflineSimHarness()
        val sim = SimulatedMt5Gateway().apply { simulatedTrendBias = 0.14 }
        val coordinator = TradingCoordinator(repository, simulatedGateway = sim)
        coordinator.initializeOnStartup(allowOfflineSimHarness = true)

        coordinator.prepareExecutionAuthorization(TradingEnvironment.DEMO)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.DEMO, "").isSuccess)

        var cycles = 0
        while (repository.getActiveBasketSnapshot() == null && cycles < 25) {
            coordinator.runAutonomousCycle(advanceSimulatedMarket = true)
            cycles++
        }
        val opened = repository.getActiveBasketSnapshot()
        assertNotNull("Expected basket to open. Last decision: ${coordinator.state.value.lastDecisionSummary}", opened)

        coordinator.disarmDemo()
        assertEquals(OperationalState.DISARMED, coordinator.state.value.operationalState)
        assertNotNull(repository.getActiveBasketSnapshot())
        assertTrue(sim.fetchOpenPositions().getOrThrow().isNotEmpty())

        val step = if (opened!!.direction == TradeDirection.BUY) 4.5 else -4.5
        sim.applyPriceImpulse(step)
        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        val trailingActiveBasket = repository.getActiveBasketSnapshot()!!
        assertTrue("Expected trailing floor to engage while DISARMED", trailingActiveBasket.trailingActivated)
        assertTrue(trailingActiveBasket.protectedFloor > 0.0)

        val pullback = if (opened.direction == TradeDirection.BUY) -1.8 else 1.8
        sim.applyPriceImpulse(pullback)
        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        assertNull(repository.getActiveBasketSnapshot())
        assertEquals(0, sim.fetchOpenPositions().getOrThrow().size)
    }

    // Acceptance Test 10: Emergency closure is verified against actual MT5 positions.
    @Test
    fun `AT10 emergency close all independently verifies broker positions and fails if residual positions remain`() = runTest {
        repository.ensureDefaultsInitialized()
        configureLiveProfile()
        val coordinator = TradingCoordinator(repository, remoteBridgeGateway = newRemoteBridgeGateway())
        coordinator.initializeOnStartup()

        coordinator.prepareExecutionAuthorization(TradingEnvironment.LIVE)
        assertTrue(coordinator.confirmExecutionAuthorization(TradingEnvironment.LIVE, "ENABLE LIVE TRADING").isSuccess)

        var cycles = 0
        while (repository.getActiveBasketSnapshot() == null && cycles < 5) {
            bridgeBaseBid += 0.25
            coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
            cycles++
        }
        assertNotNull(
            "Expected LIVE basket to open. Last decision: ${coordinator.state.value.lastDecisionSummary}",
            repository.getActiveBasketSnapshot()
        )
        assertTrue(bridgePositions.isNotEmpty())

        // Broker returns success on close_all, yet independent positions query still shows a residual position
        bridgeRefuseCloseLeaveResidual = true
        val failedEmergency = coordinator.emergencyCloseAll()
        assertTrue("Emergency close MUST fail when broker still holds residual position", failedEmergency.isFailure)
        assertEquals(OperationalState.FAULTED, coordinator.state.value.operationalState)
        assertNotNull(coordinator.state.value.activeFaultMessage)

        bridgeRefuseCloseLeaveResidual = false
        val okEmergency = coordinator.emergencyCloseAll()
        assertTrue("Emergency close succeeds once broker confirms 0 residual positions", okEmergency.isSuccess)
        assertEquals(0, bridgePositions.size)
        assertNull(repository.getActiveBasketSnapshot())
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.LIVE))
        assertFalse(coordinator.state.value.isAuthorizedFor(TradingEnvironment.DEMO))
    }
}
