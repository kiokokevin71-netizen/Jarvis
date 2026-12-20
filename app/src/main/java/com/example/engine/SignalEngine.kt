package com.example.engine

import com.example.core.model.Candle
import com.example.core.model.ConfirmationCheck
import com.example.core.model.MarketQuote
import com.example.core.model.MarketRegime
import com.example.core.model.MarketStructure
import com.example.core.model.RiskConfig
import com.example.core.model.SignalEvaluation
import com.example.core.model.Timeframe
import com.example.core.model.TradeDirection
import com.example.core.model.VolatilityState
import kotlin.math.abs

class SignalEngine(
    private val indicatorEngine: IndicatorEngine = IndicatorEngine()
) {

    fun evaluate(
        quote: MarketQuote,
        m1Candles: List<Candle>,
        m5Candles: List<Candle>,
        m15Candles: List<Candle>,
        riskConfig: RiskConfig,
        nowMs: Long = System.currentTimeMillis()
    ): SignalEvaluation {
        val m1 = indicatorEngine.analyze(m1Candles, Timeframe.M1)
        val m5 = indicatorEngine.analyze(m5Candles, Timeframe.M5)
        val m15 = indicatorEngine.analyze(m15Candles, Timeframe.M15)

        val closedM1 = m1Candles.filter { it.isClosed }
        val lastClosed = closedM1.last()

        val checks = mutableListOf<ConfirmationCheck>()
        val rejectionReasons = mutableListOf<String>()

        // 1. Fresh market data check (tolerate small MT5/Windows forward clock skew and normalize seconds/ms)
        val normalizedQuoteTsMs = if (quote.timestampMs in 1L..9_999_999_999L) quote.timestampMs * 1000L else quote.timestampMs
        val quoteAgeMs = nowMs - normalizedQuoteTsMs
        val candleEpochSec = if (m1.closedCandleEpochSec > 9_999_999_999L) m1.closedCandleEpochSec / 1000L else m1.closedCandleEpochSec
        val candleAgeSec = (nowMs / 1000L) - candleEpochSec
        val dataFresh = quoteAgeMs in -5_000L..20_000L && candleAgeSec in -60L..360L
        checks.add(
            ConfirmationCheck(
                "Market Data Freshness",
                dataFresh,
                if (dataFresh) "Quote ${quoteAgeMs}ms old" else "Stale market feed (quoteAge=${quoteAgeMs}ms, candleAge=${candleAgeSec}s)"
            )
        )
        if (!dataFresh) rejectionReasons.add("Market data is stale")

        // 2. Spread check
        val spreadOk = quote.spreadPoints <= riskConfig.maxSpreadPoints
        checks.add(
            ConfirmationCheck(
                "Spread Limit",
                spreadOk,
                "${quote.spreadPoints} pts (max ${riskConfig.maxSpreadPoints} pts)"
            )
        )
        if (!spreadOk) rejectionReasons.add("Spread ${quote.spreadPoints} exceeds max ${riskConfig.maxSpreadPoints}")

        // 3. Volatility suitability
        val volatilityOk = m1.atr14 >= 0.12 && m1.atr14 <= m1.atrBaseline * 2.8 && m1.regime != MarketRegime.VOLATILE_CHOP
        checks.add(
            ConfirmationCheck(
                "ATR Volatility",
                volatilityOk,
                "ATR ${m1.atr14} (${m1.volatility.label})"
            )
        )
        if (!volatilityOk) rejectionReasons.add("Unsuitable volatility regime (${m1.volatility.label})")

        // Determine candidate direction from EMA alignment
        val bullishEma = m1.ema9 > m1.ema21 && m1.ema21 > m1.ema50
        val bearishEma = m1.ema9 < m1.ema21 && m1.ema21 < m1.ema50
        val candidateDirection = when {
            bullishEma -> TradeDirection.BUY
            bearishEma -> TradeDirection.SELL
            else -> null
        }

        checks.add(
            ConfirmationCheck(
                "EMA 9/21/50 Alignment",
                candidateDirection != null,
                when (candidateDirection) {
                    TradeDirection.BUY -> "Bullish stack (${m1.ema9} > ${m1.ema21} > ${m1.ema50})"
                    TradeDirection.SELL -> "Bearish stack (${m1.ema9} < ${m1.ema21} < ${m1.ema50})"
                    null -> "Tangled EMAs (${m1.ema9} / ${m1.ema21} / ${m1.ema50})"
                }
            )
        )
        if (candidateDirection == null) {
            rejectionReasons.add("EMAs not aligned for directional trend")
        }

        // 4. Higher timeframe alignment (M5 & M15)
        val htfOk = when (candidateDirection) {
            TradeDirection.BUY -> m5.regime != MarketRegime.TRENDING_BEARISH && m15.regime != MarketRegime.TRENDING_BEARISH
            TradeDirection.SELL -> m5.regime != MarketRegime.TRENDING_BULLISH && m15.regime != MarketRegime.TRENDING_BULLISH
            null -> false
        }
        checks.add(
            ConfirmationCheck(
                "M5 / M15 Context",
                htfOk,
                "M5=${m5.regime.label}, M15=${m15.regime.label}"
            )
        )
        if (candidateDirection != null && !htfOk) {
            rejectionReasons.add("Contradictory higher-timeframe condition (M5=${m5.regime.label}, M15=${m15.regime.label})")
        }

        // 5. RSI confirmation
        val rsiOk = when (candidateDirection) {
            TradeDirection.BUY -> m1.rsi14 in 50.0..73.0 && m1.rsi14 >= m1.previousRsi14 - 1.5
            TradeDirection.SELL -> m1.rsi14 in 27.0..50.0 && m1.rsi14 <= m1.previousRsi14 + 1.5
            null -> false
        }
        checks.add(
            ConfirmationCheck(
                "RSI 14 Momentum",
                rsiOk,
                "RSI ${m1.rsi14} (prev ${m1.previousRsi14})"
            )
        )
        if (candidateDirection != null && !rsiOk) {
            rejectionReasons.add("RSI ${m1.rsi14} lacks directional momentum or overbought/oversold")
        }

        // 6. Market structure & entry location (not overextended & room to opposing S/R)
        val structureOk = when (candidateDirection) {
            TradeDirection.BUY -> m1.structure != MarketStructure.LOWER_HIGHS_LOWER_LOWS
            TradeDirection.SELL -> m1.structure != MarketStructure.HIGHER_HIGHS_HIGHER_LOWS
            null -> false
        }
        val distanceFromEma21 = abs(lastClosed.close - m1.ema21)
        val notOverextended = distanceFromEma21 <= (m1.atr14 * 2.35).coerceAtLeast(0.45)
        val roomToOpposingSr = when (candidateDirection) {
            TradeDirection.BUY -> (m1.nearestResistance - lastClosed.close) >= (m1.atr14 * 0.65) || m1.breakoutDetected
            TradeDirection.SELL -> (lastClosed.close - m1.nearestSupport) >= (m1.atr14 * 0.65) || m1.breakoutDetected
            null -> false
        }
        val locationOk = structureOk && notOverextended && roomToOpposingSr
        checks.add(
            ConfirmationCheck(
                "Structure & Entry Location",
                locationOk,
                if (locationOk) "${m1.structure.label} (valid location)" else "Overextended or blocked by opposing S/R"
            )
        )
        if (candidateDirection != null && !structureOk) {
            rejectionReasons.add("Market structure contradicts ${candidateDirection.name}")
        }
        if (candidateDirection != null && !notOverextended) {
            rejectionReasons.add("Price excessively extended from EMA21")
        }
        if (candidateDirection != null && !roomToOpposingSr) {
            rejectionReasons.add("Entry too close to opposing support/resistance")
        }

        val passedCount = checks.count { it.passed }
        val heuristicScore = ((passedCount.toDouble() / checks.size) * 100.0).toInt().coerceIn(0, 100)
        val accepted = rejectionReasons.isEmpty() && candidateDirection != null
        val signalId = "XAUUSD_M1_${m1.closedCandleEpochSec}_${"%.2f".format(lastClosed.close)}_${candidateDirection?.name ?: "WAIT"}"

        val reasons = if (accepted) {
            listOf(
                "Accepted ${candidateDirection!!.name}: EMA9/21/50 aligned, M5/M15 supportive, RSI=${m1.rsi14}, ATR=${m1.atr14}, spread=${quote.spreadPoints} pts"
            )
        } else {
            rejectionReasons.distinct()
        }

        return SignalEvaluation(
            signalId = signalId,
            timestampMs = nowMs,
            direction = candidateDirection,
            accepted = accepted,
            heuristicAlignmentScore = heuristicScore,
            confirmations = checks,
            reasons = reasons,
            m1Snapshot = m1,
            m5Regime = m5.regime,
            m15Regime = m15.regime
        )
    }
}
