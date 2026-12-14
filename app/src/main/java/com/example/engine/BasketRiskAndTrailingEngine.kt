package com.example.engine

import com.example.core.model.ActiveBasket
import com.example.core.model.BasketStatus
import com.example.core.model.ConfirmationCheck
import com.example.core.model.ContinuationState
import com.example.core.model.IndicatorSnapshot
import com.example.core.model.MarketStructure
import com.example.core.model.TradeDirection
import com.example.core.model.VolatilityState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

data class AdaptiveTpAssessment(
    val state: ContinuationState,
    val confirmations: List<ConfirmationCheck>,
    val confirmationsPassed: Int,
    val reversalDetected: Boolean,
    val volatilityExtensionDelta: Double
)

data class BasketEvaluationResult(
    val updatedBasket: ActiveBasket,
    val shouldClose: Boolean,
    val closeReason: String?,
    val adaptiveAssessment: AdaptiveTpAssessment?
)

class BasketRiskAndTrailingEngine {

    fun evaluate(
        basket: ActiveBasket,
        m1Snapshot: IndicatorSnapshot?
    ): BasketEvaluationResult {
        val netPnl = round2(basket.netPnl)
        val initialStopThreshold = -abs(basket.initialStopLoss)

        // 1. Check hard initial stop before trailing activates
        if (!basket.trailingActivated && netPnl <= initialStopThreshold) {
            return BasketEvaluationResult(
                updatedBasket = basket.copy(status = BasketStatus.CLOSING),
                shouldClose = true,
                closeReason = "Initial basket stop ($initialStopThreshold) reached (Net P/L: $netPnl)",
                adaptiveAssessment = null
            )
        }

        // 2. Trailing activation & monotonic high-water floor tracking
        var trailingActivated = basket.trailingActivated
        var highWater = basket.highWaterProfit
        var protectedFloor = basket.protectedFloor
        var status = basket.status

        if (!trailingActivated && netPnl >= basket.trailingActivationThreshold) {
            trailingActivated = true
            highWater = max(basket.trailingActivationThreshold, netPnl)
            val initialFloor = round2(basket.trailingActivationThreshold - basket.trailingDistance)
            protectedFloor = max(initialFloor, round2(highWater - basket.trailingDistance))
            status = BasketStatus.TRAILING_ACTIVE
        } else if (trailingActivated) {
            highWater = max(basket.highWaterProfit, netPnl)
            val candidateFloor = round2(highWater - basket.trailingDistance)
            protectedFloor = max(basket.protectedFloor, candidateFloor)
        }

        // 3. Check if current net P/L reached or fell below protected trailing floor
        if (trailingActivated && netPnl <= protectedFloor) {
            val updated = basket.copy(
                trailingActivated = true,
                highWaterProfit = highWater,
                protectedFloor = protectedFloor,
                status = BasketStatus.CLOSING
            )
            return BasketEvaluationResult(
                updatedBasket = updated,
                shouldClose = true,
                closeReason = "Protected trailing floor (+$protectedFloor) hit from high-water (+$highWater)",
                adaptiveAssessment = null
            )
        }

        // 4. Adaptive Take Profit evaluation at +700 (or extended target)
        var adaptiveTarget = basket.adaptiveTarget
        var extensionsCount = basket.adaptiveExtensionsCount
        var continuationState = basket.continuationState
        var assessment: AdaptiveTpAssessment? = null

        if (netPnl >= adaptiveTarget && m1Snapshot != null) {
            assessment = evaluateContinuation(basket.direction, m1Snapshot, basket.positions.firstOrNull()?.currentPrice ?: m1Snapshot.ema9)
            continuationState = assessment.state

            when (assessment.state) {
                ContinuationState.REVERSAL_DETECTED,
                ContinuationState.MARKET_UNCERTAINTY -> {
                    val updated = basket.copy(
                        trailingActivated = trailingActivated,
                        highWaterProfit = highWater,
                        protectedFloor = protectedFloor,
                        continuationState = assessment.state,
                        status = BasketStatus.CLOSING
                    )
                    return BasketEvaluationResult(
                        updatedBasket = updated,
                        shouldClose = true,
                        closeReason = "Adaptive TP exit: ${assessment.state.label} at +$netPnl",
                        adaptiveAssessment = assessment
                    )
                }
                ContinuationState.CONTINUATION_WEAKENING -> {
                    // Tighten protection deterministically without ever loosening floor; exit if momentum deteriorates
                    val tightenedFloor = max(protectedFloor, round2(netPnl - (basket.trailingDistance * 0.30)))
                    protectedFloor = tightenedFloor
                    if (m1Snapshot.momentumDeteriorating || netPnl <= tightenedFloor) {
                        val updated = basket.copy(
                            trailingActivated = true,
                            highWaterProfit = highWater,
                            protectedFloor = protectedFloor,
                            continuationState = ContinuationState.CONTINUATION_WEAKENING,
                            status = BasketStatus.CLOSING
                        )
                        return BasketEvaluationResult(
                            updatedBasket = updated,
                            shouldClose = true,
                            closeReason = "Adaptive TP exit: Continuation weakening with deteriorating momentum at +$netPnl",
                            adaptiveAssessment = assessment
                        )
                    }
                    status = BasketStatus.ADAPTIVE_EVALUATION
                }
                ContinuationState.CONTINUATION_CONFIRMED -> {
                    if (extensionsCount < MAX_ADAPTIVE_EXTENSIONS) {
                        adaptiveTarget = round2(adaptiveTarget + assessment.volatilityExtensionDelta)
                        extensionsCount += 1
                        status = BasketStatus.ADAPTIVE_EXTENDED
                    } else {
                        val updated = basket.copy(
                            trailingActivated = true,
                            highWaterProfit = highWater,
                            protectedFloor = protectedFloor,
                            continuationState = ContinuationState.CONTINUATION_CONFIRMED,
                            status = BasketStatus.CLOSING
                        )
                        return BasketEvaluationResult(
                            updatedBasket = updated,
                            shouldClose = true,
                            closeReason = "Adaptive TP max volatility extension reached (+$netPnl)",
                            adaptiveAssessment = assessment
                        )
                    }
                }
            }
        }

        val updated = basket.copy(
            trailingActivated = trailingActivated,
            highWaterProfit = highWater,
            protectedFloor = protectedFloor,
            adaptiveTarget = adaptiveTarget,
            adaptiveExtensionsCount = extensionsCount,
            continuationState = continuationState,
            status = status
        )
        return BasketEvaluationResult(
            updatedBasket = updated,
            shouldClose = false,
            closeReason = null,
            adaptiveAssessment = assessment
        )
    }

    fun evaluateContinuation(
        direction: TradeDirection,
        snapshot: IndicatorSnapshot,
        currentPrice: Double
    ): AdaptiveTpAssessment {
        val emaAligned = when (direction) {
            TradeDirection.BUY -> snapshot.ema9 > snapshot.ema21 && snapshot.ema21 > snapshot.ema50
            TradeDirection.SELL -> snapshot.ema9 < snapshot.ema21 && snapshot.ema21 < snapshot.ema50
        }
        val rsiHealthy = when (direction) {
            TradeDirection.BUY -> snapshot.rsi14 in 52.0..76.0 && snapshot.rsi14 >= snapshot.previousRsi14 - 1.0
            TradeDirection.SELL -> snapshot.rsi14 in 24.0..48.0 && snapshot.rsi14 <= snapshot.previousRsi14 + 1.0
        }
        val atrHealthy = snapshot.volatility != VolatilityState.CONTRACTION &&
            snapshot.atr14 <= snapshot.atrBaseline * 2.8

        val structureSupportive = when (direction) {
            TradeDirection.BUY -> snapshot.structure == MarketStructure.HIGHER_HIGHS_HIGHER_LOWS &&
                (snapshot.nearestResistance - currentPrice >= snapshot.atr14 * 0.4 || snapshot.breakoutDetected)
            TradeDirection.SELL -> snapshot.structure == MarketStructure.LOWER_HIGHS_LOWER_LOWS &&
                (currentPrice - snapshot.nearestSupport >= snapshot.atr14 * 0.4 || snapshot.breakoutDetected)
        }

        val confirmations = listOf(
            ConfirmationCheck("EMA Alignment", emaAligned, "EMA9=${snapshot.ema9}, EMA21=${snapshot.ema21}, EMA50=${snapshot.ema50}"),
            ConfirmationCheck("RSI Momentum", rsiHealthy, "RSI=${snapshot.rsi14} (prev ${snapshot.previousRsi14})"),
            ConfirmationCheck("ATR / Volatility", atrHealthy, "ATR=${snapshot.atr14} (${snapshot.volatility.label})"),
            ConfirmationCheck("Market Structure", structureSupportive, snapshot.structure.label)
        )

        val passed = confirmations.count { it.passed }
        val opposingStructure = when (direction) {
            TradeDirection.BUY -> snapshot.structure == MarketStructure.LOWER_HIGHS_LOWER_LOWS
            TradeDirection.SELL -> snapshot.structure == MarketStructure.HIGHER_HIGHS_HIGHER_LOWS
        }
        val reversalDetected = snapshot.reversalRiskLevel == "HIGH" ||
            (opposingStructure && !emaAligned) ||
            (snapshot.momentumDeteriorating && !rsiHealthy && !emaAligned)

        val state = when {
            reversalDetected -> ContinuationState.REVERSAL_DETECTED
            passed >= 3 -> ContinuationState.CONTINUATION_CONFIRMED
            passed == 2 -> ContinuationState.CONTINUATION_WEAKENING
            else -> ContinuationState.MARKET_UNCERTAINTY
        }

        // Bounded volatility-aware extension in account currency (150 to 350 USC)
        val rawExtension = (snapshot.atr14 * 160.0).coerceIn(150.0, 350.0)
        return AdaptiveTpAssessment(
            state = state,
            confirmations = confirmations,
            confirmationsPassed = passed,
            reversalDetected = reversalDetected,
            volatilityExtensionDelta = round2(rawExtension)
        )
    }

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0

    companion object {
        const val MAX_ADAPTIVE_EXTENSIONS = 4
    }
}
