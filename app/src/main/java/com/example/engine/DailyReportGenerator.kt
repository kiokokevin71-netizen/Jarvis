package com.example.engine

import com.example.core.model.ActiveBasket
import com.example.core.model.BasketOutcome
import com.example.core.model.ClosedBasket
import com.example.core.model.DailyReport
import com.example.core.model.LogCategory
import com.example.core.model.LogLevel
import com.example.core.model.SystemLogEntry
import com.example.core.model.TradingEnvironment
import com.example.persistence.JarvisRepository
import com.example.persistence.ProcessedSignalEntity
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.roundToLong

class DailyReportGenerator(
    private val repository: JarvisRepository,
    val timezoneId: String = "Africa/Nairobi"
) {
    private data class CalendarDay(val year: Int, val monthZeroBased: Int, val dayOfMonth: Int) {
        fun isoString(): String = "%04d-%02d-%02d".format(Locale.US, year, monthZeroBased + 1, dayOfMonth)
    }

    private fun timeZone(): TimeZone {
        val requested = timezoneId.trim().ifBlank { "Africa/Nairobi" }
        return if (TimeZone.getAvailableIDs().contains(requested)) {
            TimeZone.getTimeZone(requested)
        } else {
            TimeZone.getTimeZone("Africa/Nairobi")
        }
    }

    private fun calendarDayFor(epochMs: Long, tz: TimeZone): CalendarDay {
        val cal = Calendar.getInstance(tz, Locale.US).apply { timeInMillis = epochMs }
        return CalendarDay(
            year = cal.get(Calendar.YEAR),
            monthZeroBased = cal.get(Calendar.MONTH),
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    private fun previousDay(day: CalendarDay, tz: TimeZone): CalendarDay {
        val cal = Calendar.getInstance(tz, Locale.US).apply {
            clear()
            set(day.year, day.monthZeroBased, day.dayOfMonth, 12, 0, 0)
            add(Calendar.DAY_OF_MONTH, -1)
        }
        return CalendarDay(
            year = cal.get(Calendar.YEAR),
            monthZeroBased = cal.get(Calendar.MONTH),
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    suspend fun evaluateScheduleAndRecover(
        nowMs: Long,
        environment: TradingEnvironment,
        accountLogin: String,
        accountCurrency: String,
        displayCurrency: String,
        activeBasket: ActiveBasket?,
        reconciliationStatus: String
    ): DailyReport? {
        val tz = timeZone()
        val today = calendarDayFor(nowMs, tz)
        val yesterday = previousDay(today, tz)

        // 1. Recover yesterday's missed 23:00 report if absent
        val yesterdayStr = yesterday.isoString()
        if (repository.getDailyReportForDate(yesterdayStr) == null) {
            val anyActivityYesterday = hasActivityOnDate(yesterday, tz)
            if (anyActivityYesterday) {
                val recovered = generateReportForDate(
                    date = yesterday,
                    nowMs = nowMs,
                    isRecoveredMissedReport = true,
                    environment = environment,
                    accountLogin = accountLogin,
                    accountCurrency = accountCurrency,
                    displayCurrency = displayCurrency,
                    activeBasket = null, // Yesterday's report captures closed activity
                    reconciliationStatus = reconciliationStatus
                )
                repository.saveDailyReport(recovered)
                return recovered
            }
        }

        // 2. Check today's 23:00 trigger
        val scheduled2300Ms = Calendar.getInstance(tz, Locale.US).apply {
            clear()
            set(today.year, today.monthZeroBased, today.dayOfMonth, 23, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        if (nowMs >= scheduled2300Ms) {
            val todayStr = today.isoString()
            if (repository.getDailyReportForDate(todayStr) == null) {
                val isLateRecovery = nowMs > scheduled2300Ms + 120_000L
                val report = generateReportForDate(
                    date = today,
                    nowMs = nowMs,
                    isRecoveredMissedReport = isLateRecovery,
                    environment = environment,
                    accountLogin = accountLogin,
                    accountCurrency = accountCurrency,
                    displayCurrency = displayCurrency,
                    activeBasket = activeBasket,
                    reconciliationStatus = reconciliationStatus
                )
                repository.saveDailyReport(report)
                return report
            }
        }
        return null
    }

    suspend fun generateManualOrScheduledNow(
        nowMs: Long,
        environment: TradingEnvironment,
        accountLogin: String,
        accountCurrency: String,
        displayCurrency: String,
        activeBasket: ActiveBasket?,
        reconciliationStatus: String,
        isRecovered: Boolean = false
    ): DailyReport {
        val today = calendarDayFor(nowMs, timeZone())
        val report = generateReportForDate(
            date = today,
            nowMs = nowMs,
            isRecoveredMissedReport = isRecovered,
            environment = environment,
            accountLogin = accountLogin,
            accountCurrency = accountCurrency,
            displayCurrency = displayCurrency,
            activeBasket = activeBasket,
            reconciliationStatus = reconciliationStatus
        )
        repository.saveDailyReport(report)
        return report
    }

    private suspend fun hasActivityOnDate(date: CalendarDay, tz: TimeZone): Boolean {
        val (startMs, endMs) = windowForDate(date, tz)
        return repository.getClosedBasketsInWindow(startMs, endMs).isNotEmpty() ||
            repository.getSignalsInWindow(startMs, endMs).isNotEmpty()
    }

    private fun windowForDate(date: CalendarDay, tz: TimeZone): Pair<Long, Long> {
        val cal = Calendar.getInstance(tz, Locale.US).apply {
            clear()
            set(date.year, date.monthZeroBased, date.dayOfMonth, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_MONTH, 1)
        val end = cal.timeInMillis - 1L
        return start to end
    }

    private suspend fun generateReportForDate(
        date: CalendarDay,
        nowMs: Long,
        isRecoveredMissedReport: Boolean,
        environment: TradingEnvironment,
        accountLogin: String,
        accountCurrency: String,
        displayCurrency: String,
        activeBasket: ActiveBasket?,
        reconciliationStatus: String
    ): DailyReport {
        val tz = timeZone()
        val (startMs, endMs) = windowForDate(date, tz)
        val closedBaskets = repository.getClosedBasketsInWindow(startMs, endMs)
            .sortedBy { it.closeTimeMs }
        val signals = repository.getSignalsInWindow(startMs, endMs)
        val logs = repository.getSystemLogsInWindow(startMs, endMs)

        return buildReport(
            reportDate = date.isoString(),
            timezoneId = tz.id,
            generatedAtMs = nowMs,
            isRecoveredMissedReport = isRecoveredMissedReport,
            environment = environment,
            accountLogin = accountLogin,
            accountCurrency = accountCurrency,
            displayCurrency = displayCurrency,
            closedBaskets = closedBaskets,
            signals = signals,
            logs = logs,
            activeBasket = activeBasket,
            reconciliationStatus = reconciliationStatus
        )
    }

    fun buildReport(
        reportDate: String,
        timezoneId: String,
        generatedAtMs: Long,
        isRecoveredMissedReport: Boolean,
        environment: TradingEnvironment,
        accountLogin: String,
        accountCurrency: String,
        displayCurrency: String,
        closedBaskets: List<ClosedBasket>,
        signals: List<ProcessedSignalEntity>,
        logs: List<SystemLogEntry>,
        activeBasket: ActiveBasket?,
        reconciliationStatus: String
    ): DailyReport {
        val totalBaskets = closedBaskets.size
        val totalPositions = closedBaskets.sumOf { it.positionCount }
        val wins = closedBaskets.filter { it.outcome == BasketOutcome.WIN }
        val losses = closedBaskets.filter { it.outcome == BasketOutcome.LOSS }
        val breakevens = closedBaskets.filter { it.outcome == BasketOutcome.BREAKEVEN }

        val winRate = if (totalBaskets == 0) 0.0 else (wins.size.toDouble() / totalBaskets) * 100.0
        val grossProfit = wins.sumOf { it.netRealizedPnl }
        val grossLoss = kotlin.math.abs(losses.sumOf { it.netRealizedPnl })
        val netRealizedPnl = closedBaskets.sumOf { it.netRealizedPnl }
        val tradingCosts = closedBaskets.sumOf { kotlin.math.abs(it.totalCommission) + kotlin.math.abs(it.totalSwap) }
        val unrealized = activeBasket?.netPnl ?: 0.0

        val avgWin = if (wins.isEmpty()) 0.0 else grossProfit / wins.size
        val avgLoss = if (losses.isEmpty()) 0.0 else grossLoss / losses.size
        val largestWin = wins.maxOfOrNull { it.netRealizedPnl } ?: 0.0
        val largestLoss = kotlin.math.abs(losses.minOfOrNull { it.netRealizedPnl } ?: 0.0)

        var runningEquity = 0.0
        var peakEquity = 0.0
        var maxDd = 0.0
        closedBaskets.forEach { b ->
            runningEquity += b.netRealizedPnl
            if (runningEquity > peakEquity) peakEquity = runningEquity
            val dd = peakEquity - runningEquity
            if (dd > maxDd) maxDd = dd
        }

        val maxExposureLots = max(
            closedBaskets.maxOfOrNull { it.aggregateLots } ?: 0.0,
            activeBasket?.aggregateLots ?: 0.0
        )

        val rejectedSignals = signals.count { !it.accepted }
        val executionFailures = logs.count { it.category == LogCategory.FAULT || (it.level == LogLevel.ERROR && it.category == LogCategory.TRADE) }
        val riskEvents = logs.count { it.category == LogCategory.RISK && it.level != LogLevel.INFO }

        val maskedLogin = if (accountLogin.length > 4) "****${accountLogin.takeLast(4)}" else accountLogin.ifBlank { "NONE" }

        val narrative = buildString {
            append("23:00 Session Report for $reportDate ($timezoneId)")
            if (isRecoveredMissedReport) append(" [Recovered Missed Report]")
            append(": $totalBaskets closed baskets ($totalPositions positions), ")
            append("${wins.size}W / ${losses.size}L / ${breakevens.size}BE (${"%.1f".format(winRate)}% win rate). ")
            append("Net realized P/L: ${"%+.2f".format(netRealizedPnl)} $accountCurrency. ")
            if (activeBasket != null) {
                append("Open basket ${activeBasket.basketId} remains active (NOT auto-closed at 23:00) with floating ${"%+.2f".format(unrealized)} $accountCurrency.")
            }
        }

        val observations = buildString {
            if (totalBaskets == 0) {
                append("Low setup conviction today ($rejectedSignals rejected signals). Capital preserved.")
            } else {
                if (maxDd > 0.0) append("Peak intraday drawdown reached ${"%.2f".format(maxDd)} $accountCurrency. ")
                if (executionFailures > 0) append("$executionFailures execution fault(s) recorded—verify bridge latency before next session. ")
                if (riskEvents > 0) append("$riskEvents risk gate trigger(s) enforced capital bounds. ")
                if (executionFailures == 0 && riskEvents == 0) append("Execution and risk gates operated cleanly within thresholds.")
            }
        }

        return DailyReport(
            reportDate = reportDate,
            timezoneId = timezoneId,
            generatedAtMs = generatedAtMs,
            isRecoveredMissedReport = isRecoveredMissedReport,
            environment = environment,
            accountLoginMasked = maskedLogin,
            accountCurrency = accountCurrency,
            displayCurrency = displayCurrency,
            totalBaskets = totalBaskets,
            totalPositions = totalPositions,
            winningBaskets = wins.size,
            losingBaskets = losses.size,
            breakevenBaskets = breakevens.size,
            winRatePct = r2(winRate),
            grossProfit = r2(grossProfit),
            grossLoss = r2(grossLoss),
            netRealizedPnl = r2(netRealizedPnl),
            unrealizedFloatingPnl = r2(unrealized),
            tradingCosts = r2(tradingCosts),
            averageWin = r2(avgWin),
            averageLoss = r2(avgLoss),
            largestWin = r2(largestWin),
            largestLoss = r2(largestLoss),
            maxIntradayDrawdown = r2(maxDd),
            maxExposureLots = r2(maxExposureLots),
            rejectedSignalsCount = rejectedSignals,
            executionFailuresCount = executionFailures,
            riskEventsCount = riskEvents,
            reconciliationStatus = reconciliationStatus,
            summaryNarrative = narrative,
            observationsAndRecommendations = observations
        )
    }

    private fun r2(v: Double): Double = (v * 100.0).roundToLong() / 100.0
}
