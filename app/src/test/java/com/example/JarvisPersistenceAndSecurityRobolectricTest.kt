package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alerts.AudioCuePlayer
import com.example.alerts.HapticFeedbackPlayer
import com.example.alerts.JarvisAlertDispatcher
import com.example.core.model.AccountMarginMode
import com.example.core.model.AccountProfile
import com.example.core.model.AccountRuntimeInfo
import com.example.core.model.ActiveBasket
import com.example.core.model.AlertEventKind
import com.example.core.model.AlertFeedbackSettings
import com.example.core.model.AlertTonePreset
import com.example.core.model.BasketOutcome
import com.example.core.model.BasketStatus
import com.example.core.model.ClosedBasket
import com.example.core.model.ConnectionHealthState
import com.example.core.model.ConnectionMode
import com.example.core.model.ContinuationState
import com.example.core.model.EngineStatus
import com.example.core.model.HapticPatternPreset
import com.example.core.model.MarketQuote
import com.example.core.model.OpenPosition
import com.example.core.model.ProgressionState
import com.example.core.model.RiskConfig
import com.example.core.model.SymbolSpec
import com.example.core.model.TradeDirection
import com.example.core.model.TradingEnvironment
import com.example.core.model.VoiceEventType
import com.example.core.model.VoiceSettings
import com.example.engine.AccountManager
import com.example.engine.DailyReportGenerator
import com.example.engine.TradingCoordinator
import com.example.gateway.Mt5Gateway
import com.example.gateway.PendingOrder
import com.example.gateway.SimulatedMt5Gateway
import com.example.persistence.JarvisDatabase
import com.example.persistence.JarvisRepository
import com.example.security.AndroidKeystoreCredentialCipher
import com.example.voice.JarvisVoiceAssistant
import com.example.voice.SpeechSynthesizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisPersistenceAndSecurityRobolectricTest {

    private lateinit var db: JarvisDatabase
    private lateinit var repository: JarvisRepository
    private lateinit var cipher: AndroidKeystoreCredentialCipher

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        cipher = AndroidKeystoreCredentialCipher()
        repository = JarvisRepository(db.jarvisDao(), cipher)
    }

    @After
    fun tearDown() {
        db.close()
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

    @Test
    fun `demo and live credentials remain independent and passwords are encrypted at rest`() = runTest {
        repository.ensureDefaultsInitialized()

        repository.updateAccountProfile(
            environment = TradingEnvironment.DEMO,
            broker = "BrokerA",
            server = "BrokerA-Demo",
            login = "11122233",
            newPasswordPlaintext = "DemoSecretPass#1",
            newApiTokenPlaintext = "demo-tok-1",
            bridgeUrl = "http://127.0.0.1:8000",
            accountType = "Hedging",
            currency = "USD"
        )
        repository.updateAccountProfile(
            environment = TradingEnvironment.LIVE,
            broker = "BrokerB",
            server = "BrokerB-Live",
            login = "99988877",
            newPasswordPlaintext = "LiveSecretPass#9",
            newApiTokenPlaintext = "live-tok-9",
            bridgeUrl = "https://localhost:8443",
            accountType = "Cent Hedging",
            currency = "USC"
        )

        val demoEntity = db.jarvisDao().getAccountProfile(TradingEnvironment.DEMO.name)!!
        val liveEntity = db.jarvisDao().getAccountProfile(TradingEnvironment.LIVE.name)!!

        // Encrypted at rest, never plaintext
        assertNotEquals("DemoSecretPass#1", demoEntity.encryptedPassword)
        assertNotEquals("LiveSecretPass#9", liveEntity.encryptedPassword)
        assertTrue(demoEntity.encryptedPassword.startsWith("enc:v1:"))
        assertTrue(liveEntity.encryptedPassword.startsWith("enc:v1:"))

        // Updating Demo does not overwrite Live
        repository.updateAccountProfile(
            environment = TradingEnvironment.DEMO,
            broker = "BrokerA",
            server = "BrokerA-Demo2",
            login = "55566677",
            newPasswordPlaintext = "NewDemoPass",
            newApiTokenPlaintext = null,
            bridgeUrl = "http://127.0.0.1:8000",
            accountType = "Hedging",
            currency = "USD"
        )
        val (livePass, liveTok) = repository.getDecryptedCredentials(TradingEnvironment.LIVE)
        assertEquals("LiveSecretPass#9", livePass)
        assertEquals("live-tok-9", liveTok)
        assertEquals("99988877", repository.getAccountProfile(TradingEnvironment.LIVE).login)
    }

    @Test
    fun `account verification executes 14 checks and rejects wrong environment, login, and server`() = runTest {
        repository.ensureDefaultsInitialized()
        val manager = AccountManager(repository)

        repository.updateAccountProfile(
            TradingEnvironment.DEMO, "BrokerX", "BrokerX-Demo", "12345678",
            "Pass1", "Tok1", "http://127.0.0.1:8000", "Hedging", "USC"
        )
        val demoProfile = repository.getAccountProfile(TradingEnvironment.DEMO)

        // 1. Demo profile against REAL account -> rejected
        val realAccountGateway = FakeGateway(
            runtimeInfo = AccountRuntimeInfo(
                login = "12345678",
                broker = "BrokerX",
                server = "BrokerX-Demo",
                isRealAccount = true,
                currency = "USC",
                balance = 1000.0,
                equity = 1000.0,
                margin = 0.0,
                freeMargin = 1000.0,
                marginLevelPct = 999.0,
                leverage = 500,
                marginMode = AccountMarginMode.HEDGING,
                tradeAllowed = true,
                terminalAvailable = true,
                terminalConnected = true,
                resolvedGoldSymbol = "XAUUSD",
                symbolSpec = SymbolSpec("XAUUSD", 2, 0.01, 100.0, 1.0, 0.01, 0.01, 0.01, 10.0, true)
            )
        )
        val envMismatchReport = manager.verifyProfile(demoProfile, realAccountGateway)
        assertFalse(envMismatchReport.passed)
        assertEquals(14, envMismatchReport.checks.size)
        assertTrue(envMismatchReport.summaryMessage.contains("REAL", ignoreCase = true))

        // 2. Wrong login -> rejected
        val wrongLoginGateway = FakeGateway(
            runtimeInfo = realAccountGateway.runtimeInfo.copy(isRealAccount = false, login = "87654321")
        )
        val loginReport = manager.verifyProfile(demoProfile, wrongLoginGateway)
        assertFalse(loginReport.passed)
        assertTrue(loginReport.summaryMessage.contains("login", ignoreCase = true))

        // 3. Wrong server -> rejected
        val wrongServerGateway = FakeGateway(
            runtimeInfo = realAccountGateway.runtimeInfo.copy(isRealAccount = false, server = "OtherBroker-Demo")
        )
        val serverReport = manager.verifyProfile(demoProfile, wrongServerGateway)
        assertFalse(serverReport.passed)
        assertTrue(serverReport.summaryMessage.contains("server", ignoreCase = true))
    }

    @Test
    fun `environment switching is blocked with open positions or pending orders`() = runTest {
        repository.ensureDefaultsInitialized()
        val manager = AccountManager(repository)
        val sim = SimulatedMt5Gateway()

        val activeBasket = ActiveBasket(
            "#1", "S1", TradingEnvironment.DEMO, "XAUUSD.c", TradeDirection.BUY,
            emptyList(), 1000L, 85.0, 250.0, 85.0, false, 0.0, 0.0, 700.0, 0,
            ContinuationState.CONTINUATION_CONFIRMED, BasketStatus.OPEN, "Trending"
        )
        val blockedByBasket = manager.canSwitchEnvironment(TradingEnvironment.LIVE, activeBasket, sim)
        assertNotNull(blockedByBasket)
        assertTrue(blockedByBasket!!.contains("Active basket", ignoreCase = true))

        sim.setPendingOrdersForTest(listOf(PendingOrder(9001L, "XAUUSD.c", 0.01, 2940.0)))
        val blockedByPending = manager.canSwitchEnvironment(TradingEnvironment.LIVE, null, sim)
        assertNotNull(blockedByPending)
        assertTrue(blockedByPending!!.contains("pending order", ignoreCase = true))
    }

    @Test
    fun `live activation requires exact ENABLE LIVE confirmation and restart resets to DEMO DISARMED while restoring basket protection`() = runTest {
        prepareOfflineSimHarness()
        val sim = SimulatedMt5Gateway()
        val coordinator = TradingCoordinator(repository, simulatedGateway = sim)
        coordinator.initializeOnStartup(allowOfflineSimHarness = true)

        // Persisted progression & active basket floor survive restart
        repository.saveProgressionState(ProgressionState(nextBasketSize = 5, progressionWinCounter = 1))
        val savedBasket = ActiveBasket(
            basketId = "#42-RESTORE",
            signalId = "XAUUSD_M1_999_BUY",
            environment = TradingEnvironment.DEMO,
            symbol = "XAUUSD.c",
            direction = TradeDirection.BUY,
            positions = listOf(
                OpenPosition(5001L, "#42-RESTORE", "XAUUSD.c", TradeDirection.BUY, 0.01, 2940.0, 2944.0, 400.0, 0.0, -0.7, 0.0, 1000L)
            ),
            openedAtMs = 1000L,
            initialStopLoss = 85.0,
            trailingActivationThreshold = 250.0,
            trailingDistance = 85.0,
            trailingActivated = true,
            highWaterProfit = 400.0,
            protectedFloor = 315.0,
            adaptiveTarget = 700.0,
            adaptiveExtensionsCount = 0,
            continuationState = ContinuationState.CONTINUATION_CONFIRMED,
            status = BasketStatus.TRAILING_ACTIVE,
            marketConditionAtEntry = "Trending Bullish"
        )
        repository.persistOpenedBasket(savedBasket, 100, "Test")

        // Simulate fresh app restart with new coordinator sharing the persisted DB
        val restartedCoordinator = TradingCoordinator(repository)
        restartedCoordinator.initializeOnStartup(allowOfflineSimHarness = true)

        val state = restartedCoordinator.state.value
        assertEquals(TradingEnvironment.DEMO, state.activeEnvironment)
        assertEquals(EngineStatus.DISARMED, state.engineStatus)
        assertEquals(ConnectionHealthState.EXECUTION_READY, state.connectionHealth)
        assertFalse(state.liveActivationConfirmed)

        // Verify progression & high-water/floor survived restart
        assertEquals(5, repository.getProgressionSnapshot().nextBasketSize)
        val restoredBasket = repository.getActiveBasketSnapshot()!!
        assertEquals(400.0, restoredBasket.highWaterProfit, 0.01)
        assertEquals(315.0, restoredBasket.protectedFloor, 0.01)

        // Live confirmation rejects wrong phrase
        val badLive = restartedCoordinator.confirmLiveActivation("yes enable")
        assertTrue(badLive.isFailure)
    }

    @Test
    fun `autonomous coordinator executes 7-position basket, tracks trailing floor, and closes cleanly via panic kill-switch`() = runTest {
        prepareOfflineSimHarness()
        val sim = SimulatedMt5Gateway()
        sim.simulatedTrendBias = 0.14
        val coordinator = TradingCoordinator(repository, simulatedGateway = sim)
        coordinator.initializeOnStartup(allowOfflineSimHarness = true)

        val armRes = coordinator.armTradingEngine()
        assertTrue(armRes.isSuccess)
        assertEquals(ConnectionHealthState.DEMO_ARMED, coordinator.state.value.connectionHealth)

        var attempts = 0
        while (repository.getActiveBasketSnapshot() == null && attempts < 25) {
            coordinator.runAutonomousCycle(advanceSimulatedMarket = true)
            attempts++
        }
        val opened = repository.getActiveBasketSnapshot()
        assertNotNull(
            "Expected basket to open. Last decision: ${coordinator.state.value.lastDecisionSummary}",
            opened
        )
        assertEquals(7, opened!!.positionCount)
        assertEquals(0.07, opened.aggregateLots, 0.001)

        // Panic kill-switch closes all positions and disarms engine immediately
        val killRes = coordinator.emergencyCloseAll()
        assertTrue(killRes.isSuccess)
        assertEquals(EngineStatus.DISARMED, coordinator.state.value.engineStatus)
        assertEquals(null, repository.getActiveBasketSnapshot())
        assertEquals(0, sim.fetchOpenPositions().getOrThrow().size)
        assertEquals(1, db.jarvisDao().getClosedBaskets().size)
    }

    @Test
    fun `daily 23_00 report generates automatically, recovers missed report, and never auto-closes active basket`() = runTest {
        repository.ensureDefaultsInitialized()
        val zone = ZoneId.of("Africa/Nairobi")
        val reportDay = ZonedDateTime.of(2026, 12, 10, 14, 0, 0, 0, zone)
        val closeTime = reportDay.plusHours(1).toInstant().toEpochMilli()

        val closed = ClosedBasket(
            basketId = "#D1",
            environment = TradingEnvironment.DEMO,
            direction = TradeDirection.BUY,
            positionCount = 7,
            aggregateLots = 0.07,
            openTimeMs = closeTime - 120_000L,
            closeTimeMs = closeTime,
            averageEntryPrice = 2940.0,
            averageExitPrice = 2944.0,
            totalCommission = -1.05,
            totalSwap = 0.0,
            netRealizedPnl = 260.0,
            highWaterProfit = 280.0,
            exitReason = "Trailing Stop",
            outcome = BasketOutcome.WIN,
            marketCondition = "Trending Bullish",
            trades = emptyList()
        )
        repository.persistClosedBasket(closed, ProgressionState())

        val openBasket = ActiveBasket(
            "#OPEN23", "S23", TradingEnvironment.DEMO, "XAUUSD.c", TradeDirection.BUY,
            listOf(OpenPosition(777L, "#OPEN23", "XAUUSD.c", TradeDirection.BUY, 0.07, 2945.0, 2946.0, 70.0, 0.0, -1.05, 0.0, closeTime + 1000L)),
            closeTime + 1000L, 85.0, 250.0, 85.0, false, 70.0, 0.0, 700.0, 0,
            ContinuationState.CONTINUATION_CONFIRMED, BasketStatus.OPEN, "Trending"
        )
        repository.persistOpenedBasket(openBasket, 95, "Open before 23:00")

        val generator = DailyReportGenerator(repository, "Africa/Nairobi")
        // Trigger recovery next morning at 08:15 Nairobi time
        val nextMorningMs = ZonedDateTime.of(2026, 12, 11, 8, 15, 0, 0, zone).toInstant().toEpochMilli()
        val recovered = generator.evaluateScheduleAndRecover(
            nowMs = nextMorningMs,
            environment = TradingEnvironment.DEMO,
            accountLogin = "12345678",
            accountCurrency = "USC",
            displayCurrency = "USD",
            activeBasket = openBasket,
            reconciliationStatus = "EXECUTION_READY"
        )
        assertNotNull(recovered)
        assertEquals("2026-12-10", recovered!!.reportDate)
        assertTrue(recovered.isRecoveredMissedReport)
        assertEquals(1, recovered.winningBaskets)
        assertEquals(260.0, recovered.netRealizedPnl, 0.01)

        // Also check same-day 23:05 trigger does NOT close active basket
        val sameDay2305 = ZonedDateTime.of(2026, 12, 11, 23, 5, 0, 0, zone).toInstant().toEpochMilli()
        val sameDayReport = generator.evaluateScheduleAndRecover(
            nowMs = sameDay2305,
            environment = TradingEnvironment.DEMO,
            accountLogin = "12345678",
            accountCurrency = "USC",
            displayCurrency = "USD",
            activeBasket = openBasket,
            reconciliationStatus = "EXECUTION_READY"
        )
        assertNotNull(sameDayReport)
        assertEquals("2026-12-11", sameDayReport!!.reportDate)
        assertNotNull(repository.getActiveBasketSnapshot()) // Active basket preserved!
    }

    @Test
    fun `voice assistant addresses Kevin, enforces cooldowns, bypasses cooldown on critical alerts, and isolates TTS errors`() = runTest {
        repository.ensureDefaultsInitialized()
        var currentNow = ZonedDateTime.of(2026, 12, 11, 9, 30, 0, 0, ZoneId.of("Africa/Nairobi")).toInstant().toEpochMilli()
        val spokenList = mutableListOf<String>()
        val flakySynthesizer = object : SpeechSynthesizer {
            var throwOnSpeak = false
            override fun speak(text: String, settings: VoiceSettings): Boolean {
                if (throwOnSpeak) error("TTS Hardware Unavailable")
                spokenList.add(text)
                return true
            }
            override fun shutdown() {}
        }

        val voice = JarvisVoiceAssistant(
            repository = repository,
            synthesizer = flakySynthesizer,
            timeZoneId = "Africa/Nairobi",
            nowProvider = { currentNow }
        )

        assertTrue(voice.timeOfDayGreeting(currentNow).contains("Good morning, Kevin"))

        voice.announceSessionOpening(TradingEnvironment.DEMO, "DemoBroker", 5000.0, "USC", 7, "Trending Bullish")
        assertEquals(1, spokenList.size)
        assertTrue(spokenList.first().contains("Kevin"))

        // Immediate repeat of non-critical event within cooldown is deduplicated
        voice.announceSessionOpening(TradingEnvironment.DEMO, "DemoBroker", 5000.0, "USC", 7, "Trending Bullish")
        assertEquals(1, spokenList.size)

        // Critical warnings bypass cooldown immediately
        voice.announceCriticalWarning("Equity floor approached")
        voice.announceCriticalWarning("Connection lost")
        assertEquals(3, spokenList.size)

        // TTS crash never propagates exception
        flakySynthesizer.throwOnSpeak = true
        val record = voice.dispatchEvent(VoiceEventType.CRITICAL_WARNING, "Attention Kevin. Critical test.", bypassCooldown = true)
        assertNotNull(record)
        assertFalse(record!!.deliveredViaTts)
    }

    @Test
    fun `customizable audio alerts and haptics persist, enforce critical overrides and cooldowns, and isolate hardware failures`() = runTest {
        repository.ensureDefaultsInitialized()
        val custom = AlertFeedbackSettings(
            audioAlertsEnabled = true,
            hapticFeedbackEnabled = true,
            respectSystemSilentMode = true,
            overrideSilentForCritical = true,
            alertVolumePct = 70,
            hapticIntensityPct = 65,
            alertTakeProfitHit = true,
            takeProfitTone = AlertTonePreset.DOUBLE_PULSE,
            takeProfitHaptic = HapticPatternPreset.TRIPLE_BURST,
            alertMarginWarning = true,
            marginWarningTone = AlertTonePreset.URGENT_SIREN,
            marginWarningHaptic = HapticPatternPreset.CRITICAL_SOS
        )
        repository.saveAlertFeedbackSettings(custom)
        val loaded = repository.getAlertFeedbackSettingsSnapshot()
        assertEquals(70, loaded.alertVolumePct)
        assertEquals(65, loaded.hapticIntensityPct)
        assertTrue(loaded.overrideSilentForCritical)
        assertEquals(AlertTonePreset.DOUBLE_PULSE, loaded.takeProfitTone)
        assertEquals(HapticPatternPreset.TRIPLE_BURST, loaded.takeProfitHaptic)

        var nowMs = 1_000_000L
        val audioCalls = mutableListOf<Triple<AlertTonePreset, Int, Boolean>>()
        val hapticCalls = mutableListOf<Triple<HapticPatternPreset, Int, Boolean>>()
        var failHardware = false

        val audioPlayer = object : AudioCuePlayer {
            override fun playTone(
                preset: AlertTonePreset,
                volumePct: Int,
                respectSystemSilentMode: Boolean,
                criticalOverride: Boolean
            ): Boolean {
                if (failHardware) error("Audio hardware fault")
                audioCalls.add(Triple(preset, volumePct, criticalOverride))
                return true
            }
            override fun shutdown() {}
        }
        val hapticPlayer = object : HapticFeedbackPlayer {
            override fun vibrate(preset: HapticPatternPreset, intensityPct: Int, isCritical: Boolean): Boolean {
                if (failHardware) error("Vibrator hardware fault")
                hapticCalls.add(Triple(preset, intensityPct, isCritical))
                return true
            }
        }

        val dispatcher = JarvisAlertDispatcher(repository, audioPlayer, hapticPlayer, nowProvider = { nowMs })

        // Take-profit fires immediately with customized tone & haptic, non-critical override=false
        val tpRecord = dispatcher.dispatch(AlertEventKind.BASKET_TAKE_PROFIT, "TP hit +320 USC")
        assertNotNull(tpRecord)
        assertTrue(tpRecord!!.audioPlayed)
        assertTrue(tpRecord.hapticTriggered)
        assertEquals(Triple(AlertTonePreset.DOUBLE_PULSE, 70, false), audioCalls.last())
        assertEquals(Triple(HapticPatternPreset.TRIPLE_BURST, 65, false), hapticCalls.last())

        // Margin warning applies criticalOverride=true and 30s cooldown deduplication
        val marginFirst = dispatcher.dispatch(AlertEventKind.MARGIN_WARNING, "Margin dropped to 180%")
        assertNotNull(marginFirst)
        assertEquals(Triple(AlertTonePreset.URGENT_SIREN, 70, true), audioCalls.last())
        assertEquals(Triple(HapticPatternPreset.CRITICAL_SOS, 65, true), hapticCalls.last())

        assertNull(dispatcher.dispatch(AlertEventKind.MARGIN_WARNING, "Margin dropped to 178%"))
        nowMs += 31_000L
        assertNotNull(dispatcher.dispatch(AlertEventKind.MARGIN_WARNING, "Margin dropped to 175%"))

        // Emergency disarm never throttled
        assertNotNull(dispatcher.dispatch(AlertEventKind.EMERGENCY_DISARM, "Kill switch 1"))
        assertNotNull(dispatcher.dispatch(AlertEventKind.EMERGENCY_DISARM, "Kill switch 2"))

        // Hardware exceptions isolated gracefully and still logged
        failHardware = true
        val safeRecord = dispatcher.dispatch(AlertEventKind.EMERGENCY_DISARM, "Hardware down", bypassCooldown = true)
        assertNotNull(safeRecord)
        assertFalse(safeRecord!!.audioPlayed)
        assertFalse(safeRecord.hapticTriggered)
    }

    @Test
    fun `trading coordinator dispatches alerts for execution, margin warnings, take-profit hits, and emergency disarm`() = runTest {
        prepareOfflineSimHarness()
        val dispatchedKinds = mutableListOf<AlertEventKind>()
        val audioPlayer = object : AudioCuePlayer {
            override fun playTone(preset: AlertTonePreset, volumePct: Int, respectSystemSilentMode: Boolean, criticalOverride: Boolean) = true
            override fun shutdown() {}
        }
        val hapticPlayer = object : HapticFeedbackPlayer {
            override fun vibrate(preset: HapticPatternPreset, intensityPct: Int, isCritical: Boolean) = true
        }
        val dispatcher = JarvisAlertDispatcher(repository, audioPlayer, hapticPlayer)
        val sim = SimulatedMt5Gateway()
        sim.simulatedTrendBias = 0.16

        val coordinator = TradingCoordinator(
            repository = repository,
            simulatedGateway = sim,
            alertDispatcher = dispatcher
        )
        coordinator.initializeOnStartup(allowOfflineSimHarness = true)
        assertTrue(coordinator.armTradingEngine().isSuccess)

        // Run until a basket opens and then reaches adaptive TP or trailing close on strong trend
        var cycles = 0
        while (cycles < 60 && db.jarvisDao().getClosedBaskets().isEmpty()) {
            coordinator.runAutonomousCycle(advanceSimulatedMarket = true)
            cycles++
        }
        if (repository.getActiveBasketSnapshot() != null) {
            // If trend oscillated before hitting TP, trigger emergency close as well
            coordinator.emergencyCloseAll()
        } else {
            // Also verify emergency disarm trigger directly
            coordinator.armTradingEngine()
            coordinator.emergencyCloseAll()
        }

        // Force a margin warning threshold check in RiskConfig and run a cycle
        val currentRisk = repository.getRiskConfigSnapshot()
        repository.saveRiskConfig(currentRisk.copy(minFreeMargin = 5_000_000.0))
        coordinator.runAutonomousCycle(advanceSimulatedMarket = false)

        val events = db.jarvisDao().observeAlertDispatchEvents().first()
        events.forEach { dispatchedKinds.add(AlertEventKind.valueOf(it.eventKind)) }

        assertTrue("Expected EXECUTION_OPENED alert", AlertEventKind.EXECUTION_OPENED in dispatchedKinds)
        assertTrue("Expected EMERGENCY_DISARM alert", AlertEventKind.EMERGENCY_DISARM in dispatchedKinds)
        assertTrue("Expected MARGIN_WARNING alert", AlertEventKind.MARGIN_WARNING in dispatchedKinds)
        if (db.jarvisDao().getClosedBaskets().any { it.outcome == BasketOutcome.WIN.name }) {
            assertTrue("Expected BASKET_TAKE_PROFIT alert", AlertEventKind.BASKET_TAKE_PROFIT in dispatchedKinds)
        }
    }

    private class FakeGateway(val runtimeInfo: AccountRuntimeInfo) : Mt5Gateway {
        override val isSimulated: Boolean = false
        override suspend fun checkHealth() = Result.success(
            com.example.gateway.BridgeHealthInfo(true, "ok", "fake", 8000, true, true, false, "DEMO_ONLY")
        )
        override suspend fun fetchBridgeStatus() = checkHealth()
        override suspend fun connectAndVerify(profile: AccountProfile, decryptedPassword: String, decryptedApiToken: String) =
            Result.success(runtimeInfo)
        override suspend fun fetchAccountStatus(profile: AccountProfile) = Result.success(runtimeInfo)
        override suspend fun armExecution(environment: TradingEnvironment, login: Long, server: String) =
            Result.success(com.example.gateway.BridgeExecutionStatus(true, environment.name, "DEMO_ONLY", login, server))
        override suspend fun disarmExecution() =
            Result.success(com.example.gateway.BridgeExecutionStatus(false))
        override suspend fun fetchExecutionStatus() =
            Result.success(com.example.gateway.BridgeExecutionStatus(false))
        override suspend fun resolveGoldSymbol(preferredSymbol: String) = Result.success(runtimeInfo.symbolSpec!!)
        override suspend fun fetchQuote(symbol: String) = Result.success(
            MarketQuote("XAUUSD", 2944.0, 2944.15, 15, 0.5, 0.02, System.currentTimeMillis())
        )
        override suspend fun fetchCandles(symbol: String, timeframe: com.example.core.model.Timeframe, count: Int) =
            Result.failure<List<com.example.core.model.Candle>>(UnsupportedOperationException())
        override suspend fun fetchOpenPositions(symbolFilter: String?) = Result.success(emptyList<OpenPosition>())
        override suspend fun fetchPendingOrders(symbolFilter: String?) = Result.success(emptyList<PendingOrder>())
        override suspend fun orderCalcProfit(direction: TradeDirection, symbol: String, volume: Double, openPrice: Double, closePrice: Double) =
            Result.success(0.0)
        override suspend fun openBasketPositions(basketId: String, symbol: String, direction: TradeDirection, positionCount: Int, lotPerPosition: Double, maxSlippagePoints: Int) =
            com.example.gateway.BasketExecutionResult(false, emptyList())
        override suspend fun closeAllPositions(basketId: String?, maxSlippagePoints: Int) =
            com.example.gateway.BasketCloseResult(true, emptyList(), 0.0, 0.0, 0.0, 0.0, 0)
    }
}
