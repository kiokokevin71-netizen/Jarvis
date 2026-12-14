package com.example.engine

import com.example.core.model.BasketOutcome
import com.example.core.model.ClosedBasket
import com.example.core.model.ConditionPerformance
import com.example.core.model.PerformanceSummary
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

class PerformanceCalculator {

    fun calculate(closedBaskets: List<ClosedBasket>): PerformanceSummary {
        if (closedBaskets.isEmpty()) return PerformanceSummary()

        val chronological = closedBaskets.sortedBy { it.closeTimeMs }
        val wins = chronological.filter { it.outcome == BasketOutcome.WIN }
        val losses = chronological.filter { it.outcome == BasketOutcome.LOSS }
        val breakevens = chronological.filter { it.outcome == BasketOutcome.BREAKEVEN }

        val netProfit = round2(chronological.sumOf { it.netRealizedPnl })
        val grossProfit = wins.sumOf { it.netRealizedPnl }
        val grossLoss = abs(losses.sumOf { it.netRealizedPnl })
        val tradingCosts = chronological.sumOf { abs(it.totalCommission) + abs(it.totalSwap) }
        val largestWinner = wins.maxOfOrNull { it.netRealizedPnl } ?: 0.0
        val largestLoser = abs(losses.minOfOrNull { it.netRealizedPnl } ?: 0.0)

        val winRate = (wins.size.toDouble() / chronological.size) * 100.0
        val avgWin = if (wins.isEmpty()) 0.0 else grossProfit / wins.size
        val avgLoss = if (losses.isEmpty()) 0.0 else -grossLoss / losses.size
        val profitFactor = when {
            grossLoss > 0.0 -> grossProfit / grossLoss
            grossProfit > 0.0 -> 99.99
            else -> 0.0
        }

        // Equity curve & max drawdown
        var cumulative = 0.0
        var peak = 0.0
        var maxDrawdown = 0.0
        val curve = mutableListOf(0.0)

        var curWinStreak = 0
        var maxWinStreak = 0
        var curLossStreak = 0
        var maxLossStreak = 0

        chronological.forEach { basket ->
            cumulative = round2(cumulative + basket.netRealizedPnl)
            curve.add(cumulative)
            if (cumulative > peak) peak = cumulative
            val dd = peak - cumulative
            if (dd > maxDrawdown) maxDrawdown = dd

            when (basket.outcome) {
                BasketOutcome.WIN -> {
                    curWinStreak++
                    maxWinStreak = max(maxWinStreak, curWinStreak)
                    curLossStreak = 0
                }
                BasketOutcome.LOSS -> {
                    curLossStreak++
                    maxLossStreak = max(maxLossStreak, curLossStreak)
                    curWinStreak = 0
                }
                BasketOutcome.BREAKEVEN -> {
                    curWinStreak = 0
                    curLossStreak = 0
                }
            }
        }

        val avgDurationSec = chronological
            .map { ((it.closeTimeMs - it.openTimeMs) / 1000L).coerceAtLeast(1L) }
            .average()
            .toLong()

        val byCondition = chronological
            .groupBy { it.marketCondition.ifBlank { "Unspecified" } }
            .map { (cond, items) ->
                ConditionPerformance(
                    condition = cond,
                    baskets = items.size,
                    wins = items.count { it.outcome == BasketOutcome.WIN },
                    netProfit = round2(items.sumOf { it.netRealizedPnl })
                )
            }
            .sortedByDescending { it.baskets }

        return PerformanceSummary(
            totalBaskets = chronological.size,
            winningBaskets = wins.size,
            losingBaskets = losses.size,
            breakevenBaskets = breakevens.size,
            winRatePct = round2(winRate),
            netProfit = netProfit,
            grossProfit = round2(grossProfit),
            grossLoss = round2(grossLoss),
            tradingCosts = round2(tradingCosts),
            averageWinningBasket = round2(avgWin),
            averageLosingBasket = round2(avgLoss),
            largestWinner = round2(largestWinner),
            largestLoser = round2(largestLoser),
            maxDrawdown = round2(maxDrawdown),
            profitFactor = round2(profitFactor),
            longestWinStreak = maxWinStreak,
            longestLossStreak = maxLossStreak,
            averageDurationSec = avgDurationSec,
            equityCurve = curve,
            byCondition = byCondition
        )
    }

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0
}
