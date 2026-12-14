package com.example.engine

import com.example.core.model.BasketOutcome
import com.example.core.model.ProgressionState
import kotlin.math.max
import kotlin.math.min

class ProgressionEngine {

    fun classifyOutcome(netRealizedPnl: Double, breakevenTolerance: Double = 1.50): BasketOutcome {
        return when {
            netRealizedPnl > breakevenTolerance -> BasketOutcome.WIN
            netRealizedPnl < -breakevenTolerance -> BasketOutcome.LOSS
            else -> BasketOutcome.BREAKEVEN
        }
    }

    fun applyOutcome(current: ProgressionState, outcome: BasketOutcome): ProgressionState {
        return when (outcome) {
            BasketOutcome.LOSS -> {
                val nextSize = max(MIN_BASKET_SIZE, current.nextBasketSize - 1)
                val newLosses = current.consecutiveLosses + 1
                current.copy(
                    nextBasketSize = nextSize,
                    progressionWinCounter = 0,
                    consecutiveWins = 0,
                    consecutiveLosses = newLosses,
                    maxLossStreak = max(current.maxLossStreak, newLosses),
                    historyNodes = (current.historyNodes + nextSize).takeLast(14)
                )
            }
            BasketOutcome.WIN -> {
                val newWins = current.consecutiveWins + 1
                val rawCounter = current.progressionWinCounter + 1
                val (nextSize, resetCounter) = if (rawCounter >= 2) {
                    min(MAX_BASKET_SIZE, current.nextBasketSize + 1) to 0
                } else {
                    current.nextBasketSize to rawCounter
                }
                current.copy(
                    nextBasketSize = nextSize,
                    progressionWinCounter = resetCounter,
                    consecutiveWins = newWins,
                    consecutiveLosses = 0,
                    maxWinStreak = max(current.maxWinStreak, newWins),
                    historyNodes = (current.historyNodes + nextSize).takeLast(14)
                )
            }
            BasketOutcome.BREAKEVEN -> {
                current.copy(
                    nextBasketSize = current.nextBasketSize,
                    progressionWinCounter = 0,
                    consecutiveWins = 0,
                    consecutiveLosses = 0,
                    historyNodes = (current.historyNodes + current.nextBasketSize).takeLast(14)
                )
            }
        }
    }

    companion object {
        const val MIN_BASKET_SIZE = 4
        const val MAX_BASKET_SIZE = 7
    }
}
