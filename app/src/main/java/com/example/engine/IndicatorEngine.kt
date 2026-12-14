package com.example.engine

import com.example.core.model.Candle
import com.example.core.model.IndicatorSnapshot
import com.example.core.model.MarketRegime
import com.example.core.model.MarketStructure
import com.example.core.model.Timeframe
import com.example.core.model.VolatilityState
import kotlin.math.abs
import kotlin.math.max

class IndicatorEngine {

    fun computeEmaSeries(closes: List<Double>, period: Int): List<Double> {
        if (closes.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1.0)
        val result = MutableList(closes.size) { closes.first() }
        if (closes.size < period) {
            var ema = closes.first()
            for (i in closes.indices) {
                ema = if (i == 0) closes[0] else (closes[i] - ema) * k + ema
                result[i] = ema
            }
            return result
        }
        var sma = 0.0
        for (i in 0 until period) sma += closes[i]
        var ema = sma / period
        for (i in 0 until period) result[i] = ema
        for (i in period until closes.size) {
            ema = (closes[i] - ema) * k + ema
            result[i] = ema
        }
        return result
    }

    fun computeRsiSeries(closes: List<Double>, period: Int = 14): List<Double> {
        if (closes.size <= period) return List(closes.size) { 50.0 }
        val result = MutableList(closes.size) { 50.0 }
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val change = closes[i] - closes[i - 1]
            if (change > 0) gainSum += change else lossSum += abs(change)
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        result[period] = rsiFromAvgs(avgGain, avgLoss)
        for (i in (period + 1) until closes.size) {
            val change = closes[i] - closes[i - 1]
            val gain = if (change > 0) change else 0.0
            val loss = if (change < 0) abs(change) else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
            result[i] = rsiFromAvgs(avgGain, avgLoss)
        }
        return result
    }

    private fun rsiFromAvgs(avgGain: Double, avgLoss: Double): Double {
        if (avgLoss == 0.0) return if (avgGain == 0.0) 50.0 else 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    fun computeAtrSeries(candles: List<Candle>, period: Int = 14): List<Double> {
        if (candles.size < 2) return List(candles.size) { 0.0 }
        val tr = MutableList(candles.size) { candles[0].high - candles[0].low }
        for (i in 1 until candles.size) {
            val cur = candles[i]
            val prevClose = candles[i - 1].close
            tr[i] = max(
                cur.high - cur.low,
                max(abs(cur.high - prevClose), abs(cur.low - prevClose))
            )
        }
        val atr = MutableList(candles.size) { tr[0] }
        if (candles.size <= period) return atr
        var sum = 0.0
        for (i in 1..period) sum += tr[i]
        var curAtr = sum / period
        for (i in 0..period) atr[i] = curAtr
        for (i in (period + 1) until candles.size) {
            curAtr = ((curAtr * (period - 1)) + tr[i]) / period
            atr[i] = curAtr
        }
        return atr
    }

    fun analyze(candles: List<Candle>, timeframe: Timeframe): IndicatorSnapshot {
        val closed = candles.filter { it.isClosed }
        require(closed.size >= 55) { "At least 55 closed candles required for EMA50 + ATR/RSI analysis" }

        val closes = closed.map { it.close }
        val ema9Series = computeEmaSeries(closes, 9)
        val ema21Series = computeEmaSeries(closes, 21)
        val ema50Series = computeEmaSeries(closes, 50)
        val rsiSeries = computeRsiSeries(closes, 14)
        val atrSeries = computeAtrSeries(closed, 14)

        val ema9 = ema9Series.last()
        val ema21 = ema21Series.last()
        val ema50 = ema50Series.last()
        val rsi = rsiSeries.last()
        val prevRsi = rsiSeries[rsiSeries.lastIndex - 1]
        val atr = atrSeries.last()
        val atrBaseline = atrSeries.takeLast(30).average().coerceAtLeast(0.01)

        val volatility = when {
            atr < atrBaseline * 0.72 -> VolatilityState.CONTRACTION
            atr > atrBaseline * 1.45 -> VolatilityState.EXPANSION
            else -> VolatilityState.NORMAL
        }

        val swingHighs = mutableListOf<Double>()
        val swingLows = mutableListOf<Double>()
        val recentWindow = closed.takeLast(50)
        for (i in 2 until recentWindow.size - 2) {
            val c = recentWindow[i]
            if (c.high >= recentWindow[i - 1].high &&
                c.high >= recentWindow[i - 2].high &&
                c.high >= recentWindow[i + 1].high &&
                c.high >= recentWindow[i + 2].high
            ) {
                swingHighs.add(c.high)
            }
            if (c.low <= recentWindow[i - 1].low &&
                c.low <= recentWindow[i - 2].low &&
                c.low <= recentWindow[i + 1].low &&
                c.low <= recentWindow[i + 2].low
            ) {
                swingLows.add(c.low)
            }
        }

        val lastClose = closed.last().close
        val prevClose = closed[closed.lastIndex - 1].close
        val nearestResistance = swingHighs.filter { it > lastClose }.minOrNull()
            ?: round2(lastClose + atr * 2.0)
        val nearestSupport = swingLows.filter { it < lastClose }.maxOrNull()
            ?: round2(lastClose - atr * 2.0)

        val hasHhHl = swingHighs.size >= 2 && swingLows.size >= 2 &&
            swingHighs.last() > swingHighs[swingHighs.lastIndex - 1] &&
            swingLows.last() > swingLows[swingLows.lastIndex - 1]

        val hasLhLl = swingHighs.size >= 2 && swingLows.size >= 2 &&
            swingHighs.last() < swingHighs[swingHighs.lastIndex - 1] &&
            swingLows.last() < swingLows[swingLows.lastIndex - 1]

        val structure = when {
            hasHhHl -> MarketStructure.HIGHER_HIGHS_HIGHER_LOWS
            hasLhLl -> MarketStructure.LOWER_HIGHS_LOWER_LOWS
            ema9 > ema21 && ema21 > ema50 -> MarketStructure.HIGHER_HIGHS_HIGHER_LOWS
            ema9 < ema21 && ema21 < ema50 -> MarketStructure.LOWER_HIGHS_LOWER_LOWS
            abs(ema9 - ema50) < atr * 0.45 -> MarketStructure.CONSOLIDATION
            else -> MarketStructure.TRANSITION
        }

        val regime = when {
            volatility == VolatilityState.EXPANSION && structure == MarketStructure.CONSOLIDATION -> MarketRegime.VOLATILE_CHOP
            ema9 > ema21 && ema21 > ema50 && structure != MarketStructure.LOWER_HIGHS_LOWER_LOWS -> MarketRegime.TRENDING_BULLISH
            ema9 < ema21 && ema21 < ema50 && structure != MarketStructure.HIGHER_HIGHS_HIGHER_LOWS -> MarketRegime.TRENDING_BEARISH
            else -> MarketRegime.RANGING
        }

        val recentRangeHigh = recentWindow.dropLast(1).takeLast(12).maxOf { it.high }
        val recentRangeLow = recentWindow.dropLast(1).takeLast(12).minOf { it.low }
        val breakoutDetected = (lastClose > recentRangeHigh && prevClose <= recentRangeHigh) ||
            (lastClose < recentRangeLow && prevClose >= recentRangeLow)

        val pullbackDetected = (ema9 > ema21 && closed.last().low <= ema9 && lastClose > ema21) ||
            (ema9 < ema21 && closed.last().high >= ema9 && lastClose < ema21)

        val momentumDeteriorating = (ema9 > ema21 && rsi < prevRsi - 3.5) ||
            (ema9 < ema21 && rsi > prevRsi + 3.5) ||
            (rsi > 76.0 || rsi < 24.0)

        val reversalRisk = when {
            (ema9 > ema21 && rsi > 74.0 && rsi < prevRsi) ||
                (ema9 < ema21 && rsi < 26.0 && rsi > prevRsi) -> "HIGH"
            momentumDeteriorating || structure == MarketStructure.TRANSITION -> "MODERATE"
            else -> "LOW"
        }

        return IndicatorSnapshot(
            timeframe = timeframe,
            ema9 = round2(ema9),
            ema21 = round2(ema21),
            ema50 = round2(ema50),
            rsi14 = round2(rsi),
            previousRsi14 = round2(prevRsi),
            atr14 = round2(atr),
            atrBaseline = round2(atrBaseline),
            regime = regime,
            volatility = volatility,
            structure = structure,
            nearestSupport = round2(nearestSupport),
            nearestResistance = round2(nearestResistance),
            breakoutDetected = breakoutDetected,
            pullbackDetected = pullbackDetected,
            momentumDeteriorating = momentumDeteriorating,
            reversalRiskLevel = reversalRisk,
            closedCandleEpochSec = closed.last().openTimeSec
        )
    }

    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0
}
