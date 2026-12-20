package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.model.BasketOutcome
import com.example.core.model.ClosedBasket
import com.example.core.model.DailyReport
import com.example.core.model.TradeDirection
import com.example.engine.CurrencyConverter
import com.example.engine.TradingCoordinator.TrailingRatchetMode
import com.example.ui.JarvisUiState
import com.example.ui.components.BasketProgressionChain
import com.example.ui.components.EquityCurveCanvas
import com.example.ui.components.JarvisPanelCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.PanelHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TrailingFloorInteractiveVisualizer
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.ProfitBright
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BasketManagerTab(
    uiState: JarvisUiState,
    onEmergencyCloseAll: () -> Unit,
    onRatchetFloor: (TrailingRatchetMode) -> Unit = {}
) {
    val basket = uiState.activeBasket
    val syncPositions = uiState.runtime.synchronizedPositions
    val liveFloatingPnl = basket?.netPnl ?: syncPositions.sumOf { it.netPnl }
    val currency = uiState.runtime.accountRuntime?.currency ?: uiState.riskConfig.confirmedCurrency

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            JarvisPanelCard(borderColor = if (basket != null || syncPositions.isNotEmpty()) JarvisCyan else PanelBorder) {
                PanelHeader(
                    title = "Active Basket Lifecycle",
                    trailing = {
                        StatusPill(
                            text = basket?.status?.label
                                ?: if (syncPositions.isNotEmpty()) "${syncPositions.size} SYNC POSITIONS" else "NO ACTIVE BASKET",
                            color = if (basket != null || syncPositions.isNotEmpty()) JarvisCyan else TextMuted
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                KeyValueRow(
                    "Live Floating P/L",
                    "${"%+.2f".format(liveFloatingPnl)} $currency",
                    when {
                        liveFloatingPnl > 0.0 -> ProfitEmerald
                        liveFloatingPnl < 0.0 -> LossCrimson
                        else -> TextSecondary
                    }
                )
                if (basket == null) {
                    Text(
                        text = if (syncPositions.isNotEmpty()) {
                            "Tracking ${syncPositions.size} open MT5 broker position(s) totaling ${"%.2f".format(syncPositions.sumOf { it.lotSize })} lots."
                        } else {
                            "No managed basket is currently open. When a valid Gold signal passes all risk gates, JARVIS will open ${uiState.progression.nextBasketSize} positions (${"%.2f".format(uiState.progression.nextBasketSize * uiState.riskConfig.lotPerPosition)} lots)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                } else {
                    KeyValueRow("Basket ID", basket.basketId, JarvisCyan)
                    KeyValueRow(
                        "Direction",
                        basket.direction.name,
                        if (basket.direction == TradeDirection.BUY) ProfitEmerald else LossCrimson
                    )
                    KeyValueRow("Position Count", "${basket.positionCount} individual positions")
                    KeyValueRow("Individual Lot Sizes", basket.positions.joinToString(", ") { "%.2f".format(it.lotSize) })
                    KeyValueRow("Aggregate Lots", "${"%.2f".format(basket.aggregateLots)} lots")
                    KeyValueRow("Average Entry Price", "%.2f".format(basket.averageEntryPrice))
                    KeyValueRow(
                        "Net Floating P/L (incl. Comm/Swap)",
                        "${"%+.2f".format(basket.netPnl)} $currency",
                        if (basket.netPnl >= 0) ProfitEmerald else LossCrimson
                    )
                    KeyValueRow("Initial Basket Stop", "-${"%.2f".format(basket.initialStopLoss)} $currency", LossCrimson)
                    KeyValueRow(
                        "Trailing Activation",
                        if (basket.trailingActivated) "ACTIVE (>= +${"%.2f".format(basket.trailingActivationThreshold)})" else "Waiting (+${"%.2f".format(basket.trailingActivationThreshold)})",
                        if (basket.trailingActivated) ProfitBright else GoldAmber
                    )
                    KeyValueRow("High-Water Profit", "${"%+.2f".format(basket.highWaterProfit)} $currency", JarvisCyan)
                    KeyValueRow(
                        "Current Protected Floor",
                        if (basket.trailingActivated) "${"%+.2f".format(basket.protectedFloor)} $currency" else "Not Yet Activated",
                        if (basket.trailingActivated) ProfitEmerald else TextMuted
                    )
                    KeyValueRow(
                        "Adaptive Target",
                        "+${"%.2f".format(basket.adaptiveTarget)} $currency (Ext: ${basket.adaptiveExtensionsCount})",
                        GoldAmber
                    )
                    KeyValueRow("Continuation State", basket.continuationState.label)
                }
                Spacer(Modifier.height(10.dp))
                TrailingFloorInteractiveVisualizer(
                    liveFloatingPnl = liveFloatingPnl,
                    basket = basket,
                    riskConfig = uiState.riskConfig,
                    currency = currency,
                    onRatchetFloor = onRatchetFloor
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onEmergencyCloseAll,
                    colors = ButtonDefaults.buttonColors(containerColor = LossCrimson, contentColor = TextPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("basket_emergency_close_button")
                ) {
                    Icon(Icons.Filled.Dangerous, contentDescription = "Emergency Close All", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Emergency Close-All Positions", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            JarvisPanelCard {
                PanelHeader(title = "Adaptive Position Progression")
                Spacer(Modifier.height(10.dp))
                BasketProgressionChain(
                    nodes = uiState.progression.historyNodes,
                    nextBasketSize = uiState.progression.nextBasketSize
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Loss steps down 7 -> 6 -> 5 -> 4. Two consecutive wins step up +1 up to 7. Breakeven resets win streak without resizing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        if (basket != null) {
            item {
                Text(
                    text = "Individual Entry Prices & Tickets",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            items(basket.positions, key = { it.ticket }) { pos ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianBg)
                        .border(1.dp, PanelBorder, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ticket #${pos.ticket} (${pos.direction.name})",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Lot: ${"%.2f".format(pos.lotSize)} | Entry: ${"%.2f".format(pos.openPrice)} | Comm: ${"%.2f".format(pos.commission)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${"%+.2f".format(pos.netPnl)} $currency",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (pos.netPnl >= 0) ProfitEmerald else LossCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        item {
            JarvisPanelCard {
                PanelHeader(
                    title = "Synchronized Broker State & Execution Trace",
                    trailing = {
                        StatusPill(
                            text = "${uiState.runtime.synchronizedPositions.size} Pos / ${uiState.runtime.synchronizedPendingOrders.size} Orders",
                            color = JarvisCyan
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                if (uiState.runtime.synchronizedPendingOrders.isEmpty()) {
                    Text("Pending Orders: None on MT5 broker.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    uiState.runtime.synchronizedPendingOrders.forEach { ord ->
                        KeyValueRow(
                            "#${ord.ticket} ${ord.symbol} ${ord.type}",
                            "${"%.2f".format(ord.volume)} lots @ ${"%.2f".format(ord.price)}",
                            GoldAmber
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = PanelBorder)
                Spacer(Modifier.height(8.dp))
                Text("Recent MT5 Execution Attempts", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                if (uiState.executionAttempts.isEmpty()) {
                    Text("No MT5 basket open requests recorded yet.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    uiState.executionAttempts.take(8).forEach { attempt ->
                        val attemptColor = when (attempt.lifecycleState) {
                            com.example.core.model.ExecutionLifecycleState.EXECUTED -> ProfitEmerald
                            com.example.core.model.ExecutionLifecycleState.PARTIALLY_EXECUTED -> JarvisCyan
                            com.example.core.model.ExecutionLifecycleState.FAILED,
                            com.example.core.model.ExecutionLifecycleState.REJECTED -> LossCrimson
                            else -> GoldAmber
                        }
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${attempt.basketId} ${attempt.direction.name} ${attempt.openedCount}/${attempt.requestedCount}x${"%.2f".format(attempt.lotPerPosition)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                StatusPill(text = attempt.lifecycleState.name, color = attemptColor)
                            }
                            Text(
                                text = attempt.errorReason ?: attempt.bridgeResponseSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (attempt.errorReason != null) LossCrimson else TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PositionHistoryTab(uiState: JarvisUiState) {
    val baskets = uiState.closedBaskets
    val currency = uiState.runtime.accountRuntime?.currency ?: uiState.riskConfig.confirmedCurrency

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (baskets.isEmpty()) {
            item {
                JarvisPanelCard {
                    PanelHeader(title = "Position History")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "No closed baskets recorded yet. Closed baskets and every individual executed trade will be persisted here with commissions, swaps, and exit reasons.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(baskets, key = { it.basketId }) { basket ->
                ClosedBasketCard(basket = basket, currency = currency)
            }
        }
    }
}

@Composable
private fun ClosedBasketCard(basket: ClosedBasket, currency: String) {
    var expanded by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.US) }
    val outcomeColor = when (basket.outcome) {
        BasketOutcome.WIN -> ProfitEmerald
        BasketOutcome.LOSS -> LossCrimson
        BasketOutcome.BREAKEVEN -> GoldAmber
    }

    JarvisPanelCard(
        modifier = Modifier.clickable { expanded = !expanded },
        borderColor = outcomeColor.copy(alpha = 0.55f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Basket ${basket.basketId}",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    StatusPill(text = basket.outcome.name, color = outcomeColor)
                }
                Text(
                    text = "${basket.direction.name} • ${basket.positionCount} pos (${"%.2f".format(basket.aggregateLots)} lots) • ${basket.environment.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${"%+.2f".format(basket.netRealizedPnl)} $currency",
                    style = MaterialTheme.typography.titleMedium,
                    color = outcomeColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = "Toggle trade details",
                    tint = TextSecondary
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        KeyValueRow("Opened", fmt.format(Date(basket.openTimeMs)))
        KeyValueRow("Closed", fmt.format(Date(basket.closeTimeMs)))
        KeyValueRow("Avg Entry -> Exit", "${"%.2f".format(basket.averageEntryPrice)} -> ${"%.2f".format(basket.averageExitPrice)}")
        KeyValueRow("Comm / Swap", "${"%.2f".format(basket.totalCommission)} / ${"%.2f".format(basket.totalSwap)} $currency")
        Text(
            text = "Exit Reason: ${basket.exitReason}",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                HorizontalDivider(color = PanelBorder)
                Spacer(Modifier.height(6.dp))
                Text("Individual Trades (${basket.trades.size})", style = MaterialTheme.typography.titleSmall, color = JarvisCyan)
                basket.trades.forEach { t ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#${t.ticket} ${"%.2f".format(t.lotSize)}L (${"%.2f".format(t.entryPrice)}->${"%.2f".format(t.exitPrice)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${"%+.2f".format(t.netRealizedResult)} $currency",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (t.netRealizedResult >= 0) ProfitEmerald else LossCrimson
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PerformanceAnalyticsTab(
    uiState: JarvisUiState,
    onGenerateDailyReportNow: () -> Unit
) {
    val perf = uiState.performance
    val account = uiState.runtime.accountRuntime
    val profile = uiState.profiles[uiState.runtime.activeEnvironment]
    val currency = account?.currency ?: profile?.currency ?: uiState.riskConfig.confirmedCurrency
    val displayCurrency = profile?.displayCurrency ?: currency

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            JarvisPanelCard {
                PanelHeader(title = "Cumulative Equity Curve ($currency)")
                Spacer(Modifier.height(10.dp))
                EquityCurveCanvas(points = perf.equityCurve)
            }
        }

        item {
            JarvisPanelCard {
                PanelHeader(title = "Basket Performance Metrics", accent = GoldAmber)
                Spacer(Modifier.height(8.dp))
                KeyValueRow("Total Baskets", perf.totalBaskets.toString())
                KeyValueRow("Winning / Losing / BE", "${perf.winningBaskets} / ${perf.losingBaskets} / ${perf.breakevenBaskets}")
                KeyValueRow("Win Rate", "${"%.1f".format(perf.winRatePct)}%", JarvisCyan)
                KeyValueRow("Gross Profit", "+${"%.2f".format(perf.grossProfit)} $currency", ProfitEmerald)
                KeyValueRow("Gross Loss", "-${"%.2f".format(perf.grossLoss)} $currency", LossCrimson)
                KeyValueRow("Trading Costs (Comm/Swap)", "${"%.2f".format(perf.tradingCosts)} $currency", TextSecondary)
                KeyValueRow(
                    "Net Profit (After Comm/Swap)",
                    CurrencyConverter.formatAmountWithEquivalent(perf.netProfit, currency, displayCurrency),
                    if (perf.netProfit >= 0) ProfitEmerald else LossCrimson
                )
                KeyValueRow("Average Winning Basket", "${"%+.2f".format(perf.averageWinningBasket)} $currency", ProfitEmerald)
                KeyValueRow("Average Losing Basket", "${"%.2f".format(perf.averageLosingBasket)} $currency", LossCrimson)
                KeyValueRow("Largest Winner / Loser", "+${"%.2f".format(perf.largestWinner)} / -${"%.2f".format(perf.largestLoser)} $currency")
                KeyValueRow("Maximum Drawdown", "-${"%.2f".format(perf.maxDrawdown)} $currency", LossCrimson)
                KeyValueRow("Profit Factor", "${"%.2f".format(perf.profitFactor)}", JarvisCyan)
                KeyValueRow("Longest Win / Loss Streak", "${perf.longestWinStreak} / ${perf.longestLossStreak}")
                KeyValueRow("Average Basket Duration", "${perf.averageDurationSec}s")
            }
        }

        item {
            JarvisPanelCard {
                PanelHeader(
                    title = "23:00 Daily Performance Reports",
                    accent = JarvisCyan,
                    trailing = {
                        OutlinedButton(
                            onClick = onGenerateDailyReportNow,
                            border = BorderStroke(1.dp, JarvisCyan),
                            modifier = Modifier.testTag("generate_daily_report_button")
                        ) {
                            Icon(Icons.Filled.Summarize, contentDescription = "Generate daily report", tint = JarvisCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Generate Now", style = MaterialTheme.typography.labelSmall, color = JarvisCyan)
                        }
                    }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Generated automatically at 23:00 (Africa/Nairobi) without force-closing open trades. Missed reports recover automatically on launch.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        if (uiState.dailyReports.isEmpty()) {
            item {
                JarvisPanelCard {
                    Text("No saved 23:00 daily reports yet.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        } else {
            items(uiState.dailyReports, key = { it.reportDate }) { report ->
                DailyReportCard(report)
            }
        }

        item {
            JarvisPanelCard {
                PanelHeader(title = "Performance by Market Condition")
                Spacer(Modifier.height(8.dp))
                if (perf.byCondition.isEmpty()) {
                    Text("No closed baskets yet.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    perf.byCondition.forEach { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(row.condition, style = MaterialTheme.typography.bodySmall, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                Text("${row.baskets} baskets • ${"%.0f".format(row.winRatePct)}% win rate", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${"%+.2f".format(row.netProfit)} $currency",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (row.netProfit >= 0) ProfitEmerald else LossCrimson,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyReportCard(report: DailyReport) {
    var expanded by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    val pnlColor = if (report.netRealizedPnl >= 0) ProfitEmerald else LossCrimson

    JarvisPanelCard(
        modifier = Modifier.clickable { expanded = !expanded },
        borderColor = pnlColor.copy(alpha = 0.5f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(report.reportDate, style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
                    if (report.isRecoveredMissedReport) {
                        Spacer(Modifier.width(6.dp))
                        StatusPill("RECOVERED", GoldAmber)
                    }
                }
                Text(
                    text = "${report.environment.name} • ${report.winningBaskets}W/${report.losingBaskets}L/${report.breakevenBaskets}BE • ${fmt.format(Date(report.generatedAtMs))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Text(
                text = "${"%+.2f".format(report.netRealizedPnl)} ${report.accountCurrency}",
                style = MaterialTheme.typography.titleSmall,
                color = pnlColor,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(report.summaryNarrative, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                HorizontalDivider(color = PanelBorder)
                Spacer(Modifier.height(6.dp))
                KeyValueRow("Total Baskets / Positions", "${report.totalBaskets} / ${report.totalPositions}")
                KeyValueRow("Gross Profit / Loss", "+${"%.2f".format(report.grossProfit)} / -${"%.2f".format(report.grossLoss)} ${report.accountCurrency}")
                KeyValueRow("Unrealized Floating", "${"%+.2f".format(report.unrealizedFloatingPnl)} ${report.accountCurrency}")
                KeyValueRow("Max Drawdown / Exposure", "-${"%.2f".format(report.maxIntradayDrawdown)} / ${"%.2f".format(report.maxExposureLots)} lots")
                KeyValueRow("Rejected Signals / Failures", "${report.rejectedSignalsCount} / ${report.executionFailuresCount}")
                KeyValueRow("Risk Events / Reconcile", "${report.riskEventsCount} / ${report.reconciliationStatus}")
                Text("Observations: ${report.observationsAndRecommendations}", style = MaterialTheme.typography.labelSmall, color = JarvisCyan)
            }
        }
    }
}
