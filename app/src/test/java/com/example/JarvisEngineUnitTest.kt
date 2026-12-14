package com.example

import com.example.core.model.AccountMarginMode
import com.example.core.model.AccountRuntimeInfo
import com.example.core.model.ActiveBasket
import com.example.core.model.BasketOutcome
import com.example.core.model.BasketStatus
import com.example.core.model.Candle
import com.example.core.model.ClosedBasket
import com.example.core.model.ConfirmationCheck
import com.example.core.model.ContinuationState
import com.example.core.model.IndicatorSnapshot
import com.example.core.model.MarketQuote
import com.example.core.model.MarketRegime
import com.example.core.model.MarketStructure
import com.example.core.model.OpenPosition
import com.example.core.model.ProgressionState
import com.example.core.model.RiskConfig
import com.example.core.model.SignalEvaluation
import com.example.core.model.SymbolSpec
import com.example.core.model.Timeframe
import com.example.core.model.TradeDirection
import com.example.core.model.TradingEnvironment
import com.example.core.model.VolatilityState
import com.example.engine.BasketRiskAndTrailingEngine
import com.example.engine.CurrencyConverter
import com.example.engine.PerformanceCalculator
import com.example.engine.ProgressionEngine
import com.example.engine.RiskEngine
import com.example.engine.SignalEngine
import com.example.gateway.SimulatedMt5Gateway
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisEngineUnitTest {

    private val progressionEngine = ProgressionEngine()
    private val trailingEngine = BasketRiskAndTrailingEngine()
    private val riskEngine = RiskEngine()
    private val signalEngine = SignalEngine()
    private val performanceCalculator = PerformanceCalculator()

    @Test
    fun `basket progression follows exact 7-6-5-4 and 2-win recovery rules`() {
        var state = ProgressionState()
        assertEquals(7, state.nextBasketSize)

        // 1 loss -> 6, 2 losses -> 5, 3 losses -> 4, 4th loss stays at 4
        state = progressionEngine.applyOutcome(state, BasketOutcome.LOSS)
        assertEquals(6, state.nextBasketSize)
        state = progressionEngine.applyOutcome(state, BasketOutcome.LOSS)
        assertEquals(5, state.nextBasketSize)
        state = progressionEngine.applyOutcome(state, BasketOutcome.LOSS)
        assertEquals(4, state.nextBasketSize)
        state = progressionEngine.applyOutcome(state, BasketOutcome.LOSS)
        assertEquals(4, state.nextBasketSize)

        // 1 win does not increase
        state = progressionEngine.applyOutcome(state, BasketOutcome.WIN)
        assertEquals(4, state.nextBasketSize)
        assertEquals(1, state.progressionWinCounter)

        // 2 consecutive wins -> 5, counter resets
        state = progressionEngine.applyOutcome(state, BasketOutcome.WIN)
        assertEquals(5, state.nextBasketSize)
        assertEquals(0, state.progressionWinCounter)

        // 1 additional win -> stays 5; breakeven resets win streak without changing count
        state = progressionEngine.applyOutcome(state, BasketOutcome.WIN)
        assertEquals(5, state.nextBasketSize)
        state = progressionEngine.applyOutcome(state, BasketOutcome.BREAKEVEN)
        assertEquals(5, state.nextBasketSize)
        assertEquals(0, state.progressionWinCounter)

        // Two sets of 2 consecutive wins -> 6 -> 7, capped at 7
        repeat(2) { state = progressionEngine.applyOutcome(state, BasketOutcome.WIN) }
        assertEquals(6, state.nextBasketSize)
        repeat(2) { state = progressionEngine.applyOutcome(state, BasketOutcome.WIN) }
        assertEquals(7, state.nextBasketSize)
        repeat(3) { state = progressionEngine.applyOutcome(state, BasketOutcome.WIN) }
        assertEquals(7, state.nextBasketSize)
    }

    @Test
    fun `trailing activates at +250 with +165 floor and never decreases`() {
        val initialBasket = createBasketWithNetPnl(250.0)
        val res1 = trailingEngine.evaluate(initialBasket, null)
        assertTrue(res1.updatedBasket.trailingActivated)
        assertEquals(250.0, res1.updatedBasket.highWaterProfit, 0.01)
        assertEquals(165.0, res1.updatedBasket.protectedFloor, 0.01)
        assertFalse(res1.shouldClose)

        // Climb to +400 -> floor becomes +315
        val climb400 = res1.updatedBasket.withNetPnl(400.0)
        val res2 = trailingEngine.evaluate(climb400, null)
        assertEquals(400.0, res2.updatedBasket.highWaterProfit, 0.01)
        assertEquals(315.0, res2.updatedBasket.protectedFloor, 0.01)

        // Pullback to +330 -> floor stays +315 (never decreases)
        val pull330 = res2.updatedBasket.withNetPnl(330.0)
        val res3 = trailingEngine.evaluate(pull330, null)
        assertEquals(315.0, res3.updatedBasket.protectedFloor, 0.01)
        assertFalse(res3.shouldClose)

        // Hit floor at +315 -> closes basket
        val hit315 = res3.updatedBasket.withNetPnl(315.0)
        val res4 = trailingEngine.evaluate(hit315, null)
        assertTrue(res4.shouldClose)
        assertEquals(315.0, res4.updatedBasket.protectedFloor, 0.01)
    }

    @Test
    fun `initial basket stop triggers at -85`() {
        val basket = createBasketWithNetPnl(-85.0)
        val res = trailingEngine.evaluate(basket, null)
        assertTrue(res.shouldClose)
    }

    @Test
    fun `adaptive take profit extends on 3-of-4 confirmations and keeps trailing active`() {
        val basket = createBasketWithNetPnl(705.0).copy(
            trailingActivated = true,
            highWaterProfit = 705.0,
            protectedFloor = 620.0
        )
        val strongBullishSnapshot = IndicatorSnapshot(
            timeframe = Timeframe.M1,
            ema9 = 2950.0,
            ema21 = 2948.0,
            ema50 = 2944.0,
            rsi14 = 62.0,
            previousRsi14 = 59.0,
            atr14 = 1.25,
            atrBaseline = 1.0,
            regime = MarketRegime.TRENDING_BULLISH,
            volatility = VolatilityState.NORMAL,
            structure = MarketStructure.HIGHER_HIGHS_HIGHER_LOWS,
            nearestSupport = 2945.0,
            nearestResistance = 2955.0,
            breakoutDetected = false,
            pullbackDetected = false,
            momentumDeteriorating = false,
            reversalRiskLevel = "LOW",
            closedCandleEpochSec = 1_700_000_000L
        )

        val res = trailingEngine.evaluate(basket, strongBullishSnapshot)
        assertFalse(res.shouldClose)
        assertTrue(res.updatedBasket.adaptiveTarget > 700.0)
        assertTrue(res.updatedBasket.trailingActivated)
        assertEquals(620.0, res.updatedBasket.protectedFloor, 0.01)
        assertEquals(ContinuationState.CONTINUATION_CONFIRMED, res.updatedBasket.continuationState)
    }

    @Test
    fun `adaptive take profit exits on reversal or weakening momentum`() {
        val basket = createBasketWithNetPnl(705.0).copy(
            trailingActivated = true,
            highWaterProfit = 705.0,
            protectedFloor = 620.0
        )
        val reversalSnapshot = IndicatorSnapshot(
            timeframe = Timeframe.M1,
            ema9 = 2947.0,
            ema21 = 2948.0,
            ema50 = 2945.0,
            rsi14 = 75.5,
            previousRsi14 = 78.0,
            atr14 = 1.1,
            atrBaseline = 1.0,
            regime = MarketRegime.RANGING,
            volatility = VolatilityState.CONTRACTION,
            structure = MarketStructure.LOWER_HIGHS_LOWER_LOWS,
            nearestSupport = 2944.0,
            nearestResistance = 2948.0,
            breakoutDetected = false,
            pullbackDetected = false,
            momentumDeteriorating = true,
            reversalRiskLevel = "HIGH",
            closedCandleEpochSec = 1_700_000_000L
        )

        val res = trailingEngine.evaluate(basket, reversalSnapshot)
        assertTrue(res.shouldClose)
        assertEquals(ContinuationState.REVERSAL_DETECTED, res.updatedBasket.continuationState)
    }

    @Test
    fun `risk engine rejects duplicate signals, invalid symbols, excessive spread, and insufficient margin`() = runTest {
        val gateway = SimulatedMt5Gateway()
        val nowMs = System.currentTimeMillis()
        val validSnapshot = IndicatorSnapshot(
            Timeframe.M1, 2944.0, 2942.0, 2939.0, 60.0, 58.0, 0.8, 0.8,
            MarketRegime.TRENDING_BULLISH, VolatilityState.NORMAL, MarketStructure.HIGHER_HIGHS_HIGHER_LOWS,
            2938.0, 2950.0, false, false, false, "LOW", nowMs / 1000L
        )
        val signal = SignalEvaluation(
            signalId = "XAUUSD_M1_123_BUY",
            timestampMs = nowMs,
            direction = TradeDirection.BUY,
            accepted = true,
            heuristicAlignmentScore = 100,
            confirmations = listOf(ConfirmationCheck("All", true, "OK")),
            reasons = listOf("Accepted"),
            m1Snapshot = validSnapshot,
            m5Regime = MarketRegime.TRENDING_BULLISH,
            m15Regime = MarketRegime.TRENDING_BULLISH
        )
        val spec = SymbolSpec("XAUUSD.c", 2, 0.01, 100.0, 1.0, 0.01, 0.01, 0.01, 10.0, true)
        val goodAccount = AccountRuntimeInfo(
            login = "12345678",
            broker = "Demo MT5 Broker",
            server = "Demo-Server-01",
            isRealAccount = false,
            currency = "USC",
            balance = 5000.0,
            equity = 5000.0,
            margin = 10.0,
            freeMargin = 4990.0,
            marginLevelPct = 500.0,
            leverage = 500,
            marginMode = AccountMarginMode.HEDGING,
            tradeAllowed = true,
            terminalAvailable = true,
            terminalConnected = true,
            resolvedGoldSymbol = "XAUUSD.c",
            symbolSpec = spec
        )
        val goodQuote = MarketQuote("XAUUSD.c", 2944.0, 2944.15, 15, 1.0, 0.03, nowMs)

        // Duplicate signal rejected
        val dup = riskEngine.validatePreTrade(
            TradingEnvironment.DEMO, goodAccount, goodQuote, signal, RiskConfig(),
            7, null, 0.0, alreadyProcessedSignal = true, hasActiveFault = false, gateway = gateway
        )
        assertFalse(dup.allowed)
        assertTrue(dup.rejectionReasons.any { it.contains("Duplicate", ignoreCase = true) })

        // Invalid symbol rejected
        val badSymbolAcc = goodAccount.copy(resolvedGoldSymbol = "EURUSD")
        val badSym = riskEngine.validatePreTrade(
            TradingEnvironment.DEMO, badSymbolAcc, goodQuote, signal, RiskConfig(),
            7, null, 0.0, alreadyProcessedSignal = false, hasActiveFault = false, gateway = gateway
        )
        assertFalse(badSym.allowed)
        assertTrue(badSym.rejectionReasons.any { it.contains("Gold symbol", ignoreCase = true) })

        // Excessive spread rejected
        val wideQuote = goodQuote.copy(spreadPoints = 75)
        val badSpread = riskEngine.validatePreTrade(
            TradingEnvironment.DEMO, goodAccount, wideQuote, signal, RiskConfig(maxSpreadPoints = 35),
            7, null, 0.0, alreadyProcessedSignal = false, hasActiveFault = false, gateway = gateway
        )
        assertFalse(badSpread.allowed)
        assertTrue(badSpread.rejectionReasons.any { it.contains("Spread", ignoreCase = true) })

        // Insufficient margin & peak-to-trough drawdown rejected
        val lowMarginAcc = goodAccount.copy(marginLevelPct = 95.0, freeMargin = 10.0)
        val badMargin = riskEngine.validatePreTrade(
            TradingEnvironment.DEMO, lowMarginAcc, goodQuote, signal, RiskConfig(minMarginLevelPct = 200.0, minFreeMargin = 50.0),
            7, null, 0.0, currentPeakToTroughDrawdown = 600.0, alreadyProcessedSignal = false, hasActiveFault = false, gateway = gateway
        )
        assertFalse(badMargin.allowed)
        assertTrue(badMargin.rejectionReasons.any { it.contains("margin", ignoreCase = true) })
        assertTrue(badMargin.rejectionReasons.any { it.contains("drawdown", ignoreCase = true) })
    }

    @Test
    fun `currency converter never conflates USC with USD and converts thresholds accurately`() {
        assertEquals(2.50, CurrencyConverter.convert(250.0, "USC", "USD"), 0.001)
        assertEquals(0.85, CurrencyConverter.convert(85.0, "USC", "USD"), 0.001)
        assertEquals(500.0, CurrencyConverter.convert(5.0, "USD", "USC"), 0.001)
        val eqText = CurrencyConverter.formatAmountWithEquivalent(250.0, "USC", "USD")
        assertTrue(eqText.contains("250.00 USC"))
        assertTrue(eqText.contains("2.50 USD eq."))
    }

    @Test
    fun `performance calculator computes gross profit, gross loss, trading costs, and extremes`() {
        val baskets = listOf(
            ClosedBasket("#1", TradingEnvironment.DEMO, TradeDirection.BUY, 7, 0.07, 1000L, 2000L, 2940.0, 2944.0, -1.05, -0.10, 260.0, 275.0, "Trailing", BasketOutcome.WIN, "Trending Bullish", emptyList()),
            ClosedBasket("#2", TradingEnvironment.DEMO, TradeDirection.SELL, 7, 0.07, 3000L, 4000L, 2944.0, 2945.2, -1.05, 0.0, -85.0, 12.0, "Stop", BasketOutcome.LOSS, "Ranging", emptyList()),
            ClosedBasket("#3", TradingEnvironment.DEMO, TradeDirection.BUY, 6, 0.06, 5000L, 6000L, 2942.0, 2946.0, -0.90, -0.05, 310.0, 320.0, "Adaptive", BasketOutcome.WIN, "Trending Bullish", emptyList())
        )
        val summary = performanceCalculator.calculate(baskets)
        assertEquals(570.0, summary.grossProfit, 0.01)
        assertEquals(85.0, summary.grossLoss, 0.01)
        assertEquals(485.0, summary.netProfit, 0.01)
        assertEquals(3.15, summary.tradingCosts, 0.01)
        assertEquals(310.0, summary.largestWinner, 0.01)
        assertEquals(85.0, summary.largestLoser, 0.01)
    }

    @Test
    fun `stale market data is rejected by signal engine`() {
        val nowMs = System.currentTimeMillis()
        val oldSec = (nowMs / 1000L) - 1000L
        val candles = (0 until 70).map { idx ->
            val p = 2930.0 + idx * 0.2
            Candle(oldSec - (70 - idx) * 60L, p, p + 0.4, p - 0.2, p + 0.1, 200L, isClosed = true)
        }
        val staleQuote = MarketQuote("XAUUSD.c", 2944.0, 2944.15, 15, 0.0, 0.0, nowMs - 60_000L)
        val eval = signalEngine.evaluate(staleQuote, candles, candles, candles, RiskConfig(), nowMs)
        assertFalse(eval.accepted)
        assertTrue(eval.reasons.any { it.contains("stale", ignoreCase = true) })
    }

    private fun createBasketWithNetPnl(netPnl: Double): ActiveBasket {
        val pos = OpenPosition(
            ticket = 1001L,
            basketId = "#1-TEST",
            symbol = "XAUUSD.c",
            direction = TradeDirection.BUY,
            lotSize = 0.07,
            openPrice = 2940.0,
            currentPrice = 2941.0,
            floatingProfit = netPnl,
            swap = 0.0,
            commission = 0.0,
            fee = 0.0,
            openTimeMs = 1_700_000_000_000L
        )
        return ActiveBasket(
            basketId = "#1-TEST",
            signalId = "SIG-1",
            environment = TradingEnvironment.DEMO,
            symbol = "XAUUSD.c",
            direction = TradeDirection.BUY,
            positions = listOf(pos),
            openedAtMs = 1_700_000_000_000L,
            initialStopLoss = 85.0,
            trailingActivationThreshold = 250.0,
            trailingDistance = 85.0,
            trailingActivated = false,
            highWaterProfit = 0.0,
            protectedFloor = 0.0,
            adaptiveTarget = 700.0,
            adaptiveExtensionsCount = 0,
            continuationState = ContinuationState.CONTINUATION_CONFIRMED,
            status = BasketStatus.OPEN,
            marketConditionAtEntry = "Trending Bullish"
        )
    }

    private fun ActiveBasket.withNetPnl(newNet: Double): ActiveBasket {
        val updatedPos = positions.mapIndexed { idx, p ->
            if (idx == 0) p.copy(floatingProfit = newNet, swap = 0.0, commission = 0.0, fee = 0.0)
            else p.copy(floatingProfit = 0.0, swap = 0.0, commission = 0.0, fee = 0.0)
        }
        return copy(positions = updatedPos)
    }
}
