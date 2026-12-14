package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.ConnectionMode
import com.example.core.model.EngineStatus
import com.example.core.model.Timeframe
import com.example.core.model.TradeDirection
import com.example.engine.CurrencyConverter
import com.example.security.CredentialMasking
import com.example.ui.JarvisUiState
import com.example.ui.components.AnimatedEngineWaveform
import com.example.ui.components.BasketProgressionChain
import com.example.ui.components.CandlestickChartCard
import com.example.ui.components.EquityCurveCanvas
import com.example.ui.components.GateBadgeRow
import com.example.ui.components.JarvisPanelCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.PanelHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.DeepBlueTint
import com.example.ui.theme.ElectricBlue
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
fun OverviewTab(
    uiState: JarvisUiState,
    onArmEngine: () -> Unit,
    onDisarmEngine: () -> Unit,
    onEmergencyCloseAll: () -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit,
    onManualScan: () -> Unit
) {
    val runtime = uiState.runtime
    val account = runtime.accountRuntime
    val profile = uiState.profiles[runtime.activeEnvironment]
    val currency = account?.currency ?: profile?.currency ?: uiState.riskConfig.confirmedCurrency
    val displayCurrency = profile?.displayCurrency ?: currency
    val basket = uiState.activeBasket
    val signal = runtime.latestSignal
    val m1 = signal?.m1Snapshot
    val perf = uiState.performance
    val isArmed = runtime.engineStatus == EngineStatus.ARMED_IDLE || runtime.engineStatus == EngineStatus.ARMED_ACTIVE
    val loginText = if (uiState.showLoginUnmasked) {
        (account?.login ?: profile?.login ?: "Not Set")
    } else {
        CredentialMasking.maskLogin(account?.login ?: profile?.login ?: "")
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 820.dp
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                .testTag("overview_lazy_list"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isWide) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AccountOverviewCard(uiState, loginText, currency, displayCurrency)
                            KeyMetricsOverviewCard(perf, uiState.progression, currency, displayCurrency)
                        }
                        Column(
                            modifier = Modifier.weight(1.75f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CandlestickChartCard(
                                symbol = runtime.latestQuote?.symbol ?: "XAUUSD",
                                chartSeries = runtime.chartSeries,
                                latestBid = runtime.latestQuote?.bid,
                                onSelectTimeframe = onSelectTimeframe
                            )
                            OverviewEquityCurveCard(perf, currency, displayCurrency)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(modifier = Modifier.weight(1f)) {
                                    ProgressionOverviewCard(uiState)
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    RiskStatusOverviewCard(uiState)
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1.1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TradingEngineControlCard(isArmed, runtime.operationalState.label, runtime.engineStatus, runtime.lastDecisionSummary, onArmEngine, onDisarmEngine, onManualScan)
                            CurrentBasketOverviewCard(basket, currency, displayCurrency, onEmergencyCloseAll)
                        }
                    }
                }
            } else {
                item { TradingEngineControlCard(isArmed, runtime.operationalState.label, runtime.engineStatus, runtime.lastDecisionSummary, onArmEngine, onDisarmEngine, onManualScan) }
                item { CurrentBasketOverviewCard(basket, currency, displayCurrency, onEmergencyCloseAll) }
                item {
                    CandlestickChartCard(
                        symbol = runtime.latestQuote?.symbol ?: "XAUUSD",
                        chartSeries = runtime.chartSeries,
                        latestBid = runtime.latestQuote?.bid,
                        onSelectTimeframe = onSelectTimeframe
                    )
                }
                item { OverviewEquityCurveCard(perf, currency, displayCurrency) }
                item { AccountOverviewCard(uiState, loginText, currency, displayCurrency) }
                item { ProgressionOverviewCard(uiState) }
                item { KeyMetricsOverviewCard(perf, uiState.progression, currency, displayCurrency) }
                item { RiskStatusOverviewCard(uiState) }
            }

            // Bottom summary strip (Market Intelligence + Indicators + Recent Activity)
            item {
                if (isWide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(modifier = Modifier.weight(1f)) { MarketIntelSummaryCard(m1, signal) }
                        Box(modifier = Modifier.weight(1f)) { LiveIndicatorsSummaryCard(m1, runtime.latestQuote?.spreadPoints) }
                        Box(modifier = Modifier.weight(1f)) { RecentActivityCard(uiState) }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MarketIntelSummaryCard(m1, signal)
                        LiveIndicatorsSummaryCard(m1, runtime.latestQuote?.spreadPoints)
                        RecentActivityCard(uiState)
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewEquityCurveCard(
    perf: com.example.core.model.PerformanceSummary,
    currency: String,
    displayCurrency: String
) {
    JarvisPanelCard(
        modifier = Modifier.testTag("overview_equity_curve_card"),
        borderColor = if (perf.netProfit >= 0) ProfitEmerald.copy(alpha = 0.55f) else LossCrimson.copy(alpha = 0.55f)
    ) {
        PanelHeader(
            title = "Equity Curve ($currency)",
            accent = if (perf.netProfit >= 0) ProfitEmerald else LossCrimson,
            trailing = {
                StatusPill(
                    text = CurrencyConverter.formatAmountWithEquivalent(perf.netProfit, currency, displayCurrency),
                    color = if (perf.netProfit >= 0) ProfitEmerald else LossCrimson
                )
            }
        )
        Spacer(Modifier.height(8.dp))
        EquityCurveCanvas(points = perf.equityCurve)
    }
}

@Composable
private fun AccountOverviewCard(
    uiState: JarvisUiState,
    loginText: String,
    currency: String,
    displayCurrency: String
) {
    val runtime = uiState.runtime
    val account = runtime.accountRuntime
    val profile = uiState.profiles[runtime.activeEnvironment]
    val basket = uiState.activeBasket
    val floating = basket?.netPnl ?: 0.0
    val fxQuote = CurrencyConverter.quote(currency, displayCurrency)

    JarvisPanelCard {
        PanelHeader(
            title = "Account Overview",
            trailing = {
                StatusPill(
                    text = runtime.activeEnvironment.name,
                    color = if (runtime.activeEnvironment.name == "LIVE") GoldAmber else ProfitEmerald
                )
            }
        )
        Spacer(Modifier.height(8.dp))
        KeyValueRow("Broker", (account?.broker ?: profile?.broker).orEmpty().ifBlank { "Unconfigured" })
        KeyValueRow("Server", (account?.server ?: profile?.server).orEmpty().ifBlank { "-" })
        KeyValueRow("Login", loginText)
        KeyValueRow("Broker Currency", currency, JarvisCyan)
        if (currency != displayCurrency) {
            KeyValueRow("Display Currency", "$displayCurrency (${fxQuote.source})", ElectricBlue)
        }
        KeyValueRow(
            "Balance",
            account?.let { CurrencyConverter.formatAmountWithEquivalent(it.balance, currency, displayCurrency) } ?: "Unverified"
        )
        KeyValueRow(
            "Equity",
            account?.let { CurrencyConverter.formatAmountWithEquivalent(it.equity, currency, displayCurrency) } ?: "Unverified"
        )
        KeyValueRow(
            "Floating P/L",
            CurrencyConverter.formatAmountWithEquivalent(floating, currency, displayCurrency),
            if (floating >= 0) ProfitEmerald else LossCrimson
        )
        KeyValueRow(
            "Daily Realized P/L",
            CurrencyConverter.formatAmountWithEquivalent(uiState.dailyRealizedPnl, currency, displayCurrency),
            if (uiState.dailyRealizedPnl >= 0) ProfitEmerald else LossCrimson
        )
        KeyValueRow(
            "Open Exposure",
            basket?.let { "%.2f Lots (%d pos)".format(it.aggregateLots, it.positionCount) } ?: "0.00 Lots"
        )
        KeyValueRow("Active Basket", basket?.basketId ?: "None", JarvisCyan)
        KeyValueRow(
            "Direction",
            basket?.direction?.name ?: "STANDBY",
            when (basket?.direction) {
                TradeDirection.BUY -> ProfitEmerald
                TradeDirection.SELL -> LossCrimson
                null -> TextSecondary
            }
        )
        KeyValueRow(
            "Market Condition",
            runtime.latestSignal?.m1Snapshot?.regime?.label ?: "Scanning..."
        )
        KeyValueRow(
            "Operational State",
            runtime.operationalState.label,
            if (runtime.isAuthorizedFor(runtime.activeEnvironment)) ProfitBright else GoldAmber
        )
    }
}

@Composable
private fun TradingEngineControlCard(
    isArmed: Boolean,
    operationalLabel: String,
    status: EngineStatus,
    lastDecision: String,
    onArmEngine: () -> Unit,
    onDisarmEngine: () -> Unit,
    onManualScan: () -> Unit
) {
    val statusColor = when (status) {
        EngineStatus.ARMED_ACTIVE, EngineStatus.ARMED_IDLE -> ProfitBright
        EngineStatus.FAULT_HALTED -> LossCrimson
        EngineStatus.DISARMED -> GoldAmber
    }
    JarvisPanelCard(borderColor = if (isArmed) ProfitEmerald else PanelBorder) {
        PanelHeader(
            title = "Trading Engine",
            accent = statusColor,
            trailing = { StatusPill(text = operationalLabel, color = statusColor) }
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (isArmed) operationalLabel else "DISARMED (SAFE STANDBY)",
            style = MaterialTheme.typography.titleMedium,
            color = statusColor,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        AnimatedEngineWaveform(isArmed = isArmed)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Last Decision: $lastDecision",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isArmed) {
                Button(
                    onClick = onDisarmEngine,
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAmber, contentColor = ObsidianBg),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("disarm_engine_button")
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = "Disarm engine", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Disarm", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onArmEngine,
                    colors = ButtonDefaults.buttonColors(containerColor = ProfitEmerald, contentColor = ObsidianBg),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("arm_engine_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Authorize auto execution", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Authorize Auto Exec", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            OutlinedButton(
                onClick = onManualScan,
                border = BorderStroke(1.dp, JarvisCyan),
                modifier = Modifier.testTag("manual_scan_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Run scan cycle", tint = JarvisCyan, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun CurrentBasketOverviewCard(
    basket: com.example.core.model.ActiveBasket?,
    currency: String,
    displayCurrency: String,
    onEmergencyCloseAll: () -> Unit
) {
    JarvisPanelCard(
        modifier = Modifier.testTag("overview_basket_status_card"),
        borderColor = if (basket != null) JarvisCyan else PanelBorder
    ) {
        PanelHeader(
            title = "Basket Status",
            trailing = {
                StatusPill(
                    text = basket?.let { "${it.basketId} • ${it.status.label}" } ?: "STANDBY (0 OPEN)",
                    color = if (basket != null) JarvisCyan else TextMuted
                )
            }
        )
        Spacer(Modifier.height(8.dp))
        if (basket == null) {
            Text(
                text = "No active Gold basket. Next basket size is governed by adaptive progression.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        } else {
            KeyValueRow("Positions / Lots", "${basket.positionCount} | ${"%.2f".format(basket.aggregateLots)}")
            KeyValueRow(
                "Direction",
                basket.direction.name,
                if (basket.direction == TradeDirection.BUY) ProfitEmerald else LossCrimson
            )
            KeyValueRow(
                "Net Floating P/L",
                CurrencyConverter.formatAmountWithEquivalent(basket.netPnl, currency, displayCurrency),
                if (basket.netPnl >= 0) ProfitEmerald else LossCrimson
            )
            KeyValueRow("High-Water Profit", "${"%+.2f".format(basket.highWaterProfit)} $currency", JarvisCyan)
            KeyValueRow(
                "Protected Floor",
                if (basket.trailingActivated) "${"%+.2f".format(basket.protectedFloor)} $currency" else "Trailing Armed @ +${"%.2f".format(basket.trailingActivationThreshold)}",
                if (basket.trailingActivated) ProfitBright else TextSecondary
            )
            KeyValueRow("Initial Stop", "-${"%.2f".format(basket.initialStopLoss)} $currency", LossCrimson)
            KeyValueRow("Adaptive Target", "+${"%.2f".format(basket.adaptiveTarget)} $currency", GoldAmber)
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onEmergencyCloseAll,
            colors = ButtonDefaults.buttonColors(containerColor = LossCrimson, contentColor = TextPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("emergency_close_all_button")
        ) {
            Icon(Icons.Filled.Dangerous, contentDescription = "Emergency close all", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Emergency Close All", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ProgressionOverviewCard(uiState: JarvisUiState) {
    val prog = uiState.progression
    JarvisPanelCard {
        PanelHeader(title = "Basket Progression")
        Spacer(Modifier.height(10.dp))
        BasketProgressionChain(nodes = prog.historyNodes, nextBasketSize = prog.nextBasketSize)
        Spacer(Modifier.height(8.dp))
        KeyValueRow("Current Basket Size", "${prog.nextBasketSize} positions (${"%.2f".format(prog.nextBasketSize * uiState.riskConfig.lotPerPosition)} lots)")
        KeyValueRow("Consecutive Wins", "${prog.consecutiveWins} (Recovery step ${prog.progressionWinCounter}/2)", ProfitEmerald)
        KeyValueRow("Consecutive Losses", "${prog.consecutiveLosses}", if (prog.consecutiveLosses > 0) LossCrimson else TextSecondary)
    }
}

@Composable
private fun KeyMetricsOverviewCard(
    perf: com.example.core.model.PerformanceSummary,
    prog: com.example.core.model.ProgressionState,
    currency: String,
    displayCurrency: String
) {
    JarvisPanelCard {
        PanelHeader(title = "Performance Snapshot", accent = GoldAmber)
        Spacer(Modifier.height(8.dp))
        KeyValueRow("Total Baskets", perf.totalBaskets.toString())
        KeyValueRow("Win Rate", "${"%.1f".format(perf.winRatePct)}%", JarvisCyan)
        KeyValueRow(
            "Net Realized Profit",
            CurrencyConverter.formatAmountWithEquivalent(perf.netProfit, currency, displayCurrency),
            if (perf.netProfit >= 0) ProfitEmerald else LossCrimson
        )
        KeyValueRow("Profit Factor", "${"%.2f".format(perf.profitFactor)}")
        KeyValueRow("Max Drawdown", "-${"%.2f".format(perf.maxDrawdown)} $currency", LossCrimson)
        KeyValueRow("Streaks (W / L)", "${prog.maxWinStreak} / ${prog.maxLossStreak}")
    }
}

@Composable
private fun RiskStatusOverviewCard(uiState: JarvisUiState) {
    val account = uiState.runtime.accountRuntime
    val hasFault = uiState.runtime.activeFaultMessage != null
    JarvisPanelCard(borderColor = if (hasFault) LossCrimson else ProfitEmerald.copy(alpha = 0.5f)) {
        PanelHeader(
            title = "Risk Status",
            accent = if (hasFault) LossCrimson else ProfitEmerald
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (hasFault) Icons.Filled.Dangerous else Icons.Filled.CheckCircle,
                contentDescription = "Risk status",
                tint = if (hasFault) LossCrimson else ProfitEmerald,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (hasFault) "FAULT HALT ACTIVE" else "Risk Within Configured Limits",
                style = MaterialTheme.typography.titleSmall,
                color = if (hasFault) LossCrimson else ProfitEmerald,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(6.dp))
        KeyValueRow("Margin Level", account?.let { "${"%.1f".format(it.marginLevelPct)}%" } ?: "-")
        KeyValueRow("Max Aggregate Lots", "${"%.2f".format(uiState.riskConfig.maxAggregateLots)} lots")
        KeyValueRow("Trailing Floor", uiState.activeBasket?.let {
            if (it.trailingActivated) "+${"%.2f".format(it.protectedFloor)}" else "Pending (+${"%.2f".format(it.trailingActivationThreshold)})"
        } ?: "No active basket")
    }
}

@Composable
private fun MarketIntelSummaryCard(
    m1: com.example.core.model.IndicatorSnapshot?,
    signal: com.example.core.model.SignalEvaluation?
) {
    JarvisPanelCard {
        PanelHeader(title = "Market Intelligence")
        Spacer(Modifier.height(6.dp))
        KeyValueRow("Trend", m1?.regime?.label ?: "-")
        KeyValueRow("Structure", m1?.structure?.label ?: "-")
        KeyValueRow("Volatility", m1?.volatility?.label ?: "-")
        KeyValueRow("Heuristic Alignment", signal?.let { "${it.heuristicAlignmentScore}% (Non-calibrated)" } ?: "-", JarvisCyan)
    }
}

@Composable
private fun LiveIndicatorsSummaryCard(
    m1: com.example.core.model.IndicatorSnapshot?,
    spreadPoints: Int?
) {
    JarvisPanelCard {
        PanelHeader(title = "Live Indicators (M1 Closed)")
        Spacer(Modifier.height(6.dp))
        KeyValueRow("EMA 9 / 21", m1?.let { "${it.ema9} / ${it.ema21}" } ?: "-")
        KeyValueRow("EMA 50", m1?.ema50?.toString() ?: "-")
        KeyValueRow("RSI (14)", m1?.rsi14?.toString() ?: "-")
        KeyValueRow("ATR (14) | Spread", "${m1?.atr14 ?: "-"} | ${spreadPoints ?: "-"} pts")
    }
}

@Composable
private fun RecentActivityCard(uiState: JarvisUiState) {
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    JarvisPanelCard {
        PanelHeader(title = "Recent Activity")
        Spacer(Modifier.height(6.dp))
        val recent = uiState.logs.take(4)
        if (recent.isEmpty()) {
            Text("Awaiting engine events...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        } else {
            recent.forEach { log ->
                Text(
                    text = "${fmt.format(Date(log.timestampMs))} [${log.source}] ${log.message}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun LiveTradingTab(
    uiState: JarvisUiState,
    onSelectTimeframe: (Timeframe) -> Unit,
    onSimulateImpulse: (Double) -> Unit
) {
    val runtime = uiState.runtime
    val quote = runtime.latestQuote
    val m1 = runtime.latestSignal?.m1Snapshot
    val basket = uiState.activeBasket
    val currency = runtime.accountRuntime?.currency ?: uiState.riskConfig.confirmedCurrency

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live Price & Spread Header
        item {
            JarvisPanelCard(borderColor = GoldAmber.copy(alpha = 0.6f)) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isNarrow = maxWidth < 330.dp
                    if (isNarrow) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column {
                                Text(
                                    text = quote?.symbol ?: "XAUUSD",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = GoldAmber
                                )
                                Text(
                                    text = quote?.let { "%.2f".format(it.bid) } ?: "----.--",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column {
                                KeyValueRow("Bid", quote?.let { "%.2f".format(it.bid) } ?: "-")
                                KeyValueRow("Ask", quote?.let { "%.2f".format(it.ask) } ?: "-")
                                KeyValueRow("Spread", quote?.let { "${it.spreadPoints} pts" } ?: "-", JarvisCyan)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = quote?.symbol ?: "XAUUSD",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = GoldAmber
                                )
                                Text(
                                    text = quote?.let { "%.2f".format(it.bid) } ?: "----.--",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(
                                horizontalAlignment = Alignment.End,
                                modifier = Modifier.width(150.dp)
                            ) {
                                KeyValueRow("Bid", quote?.let { "%.2f".format(it.bid) } ?: "-")
                                KeyValueRow("Ask", quote?.let { "%.2f".format(it.ask) } ?: "-")
                                KeyValueRow("Spread", quote?.let { "${it.spreadPoints} pts" } ?: "-", JarvisCyan)
                            }
                        }
                    }
                }
                if (runtime.connectionMode == ConnectionMode.SIMULATION) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "SIMULATION CONTROLS (Test Trailing & Adaptive TP Live)",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldAmber
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSimulateImpulse(1.50) },
                            border = BorderStroke(1.dp, ProfitEmerald),
                            modifier = Modifier.weight(1f).testTag("sim_impulse_up")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = "Simulate +1.50 impulse", tint = ProfitEmerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("+$1.50", color = ProfitEmerald, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onSimulateImpulse(-1.50) },
                            border = BorderStroke(1.dp, LossCrimson),
                            modifier = Modifier.weight(1f).testTag("sim_impulse_down")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.TrendingDown, contentDescription = "Simulate -1.50 impulse", tint = LossCrimson, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("-$1.50", color = LossCrimson, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Candlestick + EMA Chart
        item {
            CandlestickChartCard(
                symbol = quote?.symbol ?: "XAUUSD",
                chartSeries = runtime.chartSeries,
                latestBid = quote?.bid,
                onSelectTimeframe = onSelectTimeframe
            )
        }

        // Indicator Matrix
        item {
            JarvisPanelCard {
                PanelHeader(title = "Execution Indicators (${runtime.selectedChartTimeframe.label} / M1 Closed)")
                Spacer(Modifier.height(8.dp))
                KeyValueRow("EMA 9", m1?.ema9?.toString() ?: "-", JarvisCyan)
                KeyValueRow("EMA 21", m1?.ema21?.toString() ?: "-", GoldAmber)
                KeyValueRow("EMA 50", m1?.ema50?.toString() ?: "-", ElectricBlue)
                KeyValueRow("RSI (14)", m1?.rsi14?.toString() ?: "-")
                KeyValueRow("ATR (14)", m1?.atr14?.toString() ?: "-")
                KeyValueRow("Market Structure", m1?.structure?.label ?: "-")
                KeyValueRow("Heuristic Signal Score", runtime.latestSignal?.let { "${it.heuristicAlignmentScore} / 100" } ?: "-")
            }
        }

        // Basket Positions Live Feed
        item {
            JarvisPanelCard(borderColor = if (basket != null) JarvisCyan else PanelBorder) {
                PanelHeader(
                    title = "Active Basket Positions",
                    trailing = {
                        StatusPill(
                            text = basket?.let { "${it.positionCount} Open" } ?: "0 Open",
                            color = if (basket != null) ProfitEmerald else TextMuted
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                if (basket == null) {
                    Text("No open basket positions.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    KeyValueRow("Aggregate Basket P/L", "${"%+.2f".format(basket.netPnl)} $currency", if (basket.netPnl >= 0) ProfitEmerald else LossCrimson)
                    KeyValueRow("High-Water Profit", "${"%+.2f".format(basket.highWaterProfit)} $currency", JarvisCyan)
                    KeyValueRow("Active Stop Threshold", "${"%+.2f".format(basket.activeStopThreshold)} $currency", if (basket.trailingActivated) ProfitBright else LossCrimson)
                    KeyValueRow("Adaptive Target", "+${"%.2f".format(basket.adaptiveTarget)} $currency", GoldAmber)
                }
            }
        }

        if (basket != null) {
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
                    Column {
                        Text(
                            text = "#${pos.ticket}  ${pos.symbol}  ${pos.direction.name}",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${"%.2f".format(pos.lotSize)} lots @ ${"%.2f".format(pos.openPrice)} -> ${"%.2f".format(pos.currentPrice)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = "${"%+.2f".format(pos.netPnl)} $currency",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (pos.netPnl >= 0) ProfitEmerald else LossCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun MarketIntelligenceTab(uiState: JarvisUiState) {
    val signal = uiState.runtime.latestSignal
    val m1 = signal?.m1Snapshot
    val adaptive = uiState.runtime.lastAdaptiveAssessment

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            JarvisPanelCard(borderColor = JarvisCyan.copy(alpha = 0.6f)) {
                PanelHeader(
                    title = "Market Intelligence & Regime",
                    trailing = {
                        StatusPill(
                            text = signal?.direction?.name ?: "WAIT",
                            color = when (signal?.direction) {
                                TradeDirection.BUY -> ProfitEmerald
                                TradeDirection.SELL -> LossCrimson
                                null -> GoldAmber
                            }
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                KeyValueRow("M1 Trend Regime", m1?.regime?.label ?: "-")
                KeyValueRow("M5 Context", signal?.m5Regime?.label ?: "-")
                KeyValueRow("M15 Context", signal?.m15Regime?.label ?: "-")
                KeyValueRow("Momentum", m1?.let { if (it.momentumDeteriorating) "Deteriorating" else "Supportive (RSI ${it.rsi14})" } ?: "-")
                KeyValueRow("Volatility", m1?.let { "${it.volatility.label} (ATR ${it.atr14} / Base ${it.atrBaseline})" } ?: "-")
                KeyValueRow("Market Structure", m1?.structure?.label ?: "-")
                KeyValueRow("Breakout / Pullback", m1?.let { "Breakout=${it.breakoutDetected}, Pullback=${it.pullbackDetected}" } ?: "-")
                KeyValueRow("Reversal Risk", m1?.reversalRiskLevel ?: "-", if (m1?.reversalRiskLevel == "HIGH") LossCrimson else JarvisCyan)
                KeyValueRow("Nearest Support / Resistance", m1?.let { "${it.nearestSupport} / ${it.nearestResistance}" } ?: "-")
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(DeepBlueTint)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "Heuristic Alignment Score: ${signal?.heuristicAlignmentScore ?: 0}/100. Note: This is a deterministic rule-alignment heuristic, not a statistically calibrated probability.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlue
                    )
                }
            }
        }

        item {
            JarvisPanelCard {
                PanelHeader(title = "Signal Confirmation Breakdown")
                Spacer(Modifier.height(8.dp))
                if (signal == null) {
                    Text("Waiting for candle analysis...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    signal.confirmations.forEach { check ->
                        GateBadgeRow(name = check.name, passed = check.passed, detail = check.detail)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (signal.accepted) "DECISION: ACCEPTED" else "DECISION: REJECTED / WAIT",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (signal.accepted) ProfitEmerald else GoldAmber,
                        fontWeight = FontWeight.Bold
                    )
                    signal.reasons.forEach { reason ->
                        Text("• $reason", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }

        if (adaptive != null) {
            item {
                JarvisPanelCard(borderColor = GoldAmber) {
                    PanelHeader(title = "Latest Adaptive TP Evaluation (+700+)")
                    Spacer(Modifier.height(8.dp))
                    KeyValueRow("State", adaptive.state.label, JarvisCyan)
                    KeyValueRow("Principal Confirmations", "${adaptive.confirmationsPassed} / 4 (Need >= 3)")
                    adaptive.confirmations.forEach { c ->
                        GateBadgeRow(c.name, c.passed, c.detail)
                    }
                }
            }
        }

        item {
            JarvisPanelCard {
                PanelHeader(title = "Recent Signal Decisions")
                Spacer(Modifier.height(8.dp))
                if (uiState.recentSignals.isEmpty()) {
                    Text("No signals logged yet.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    uiState.recentSignals.take(12).forEach { sig ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${sig.direction} (${sig.heuristicScore}%)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sig.accepted) ProfitEmerald else TextPrimary
                                )
                                Text(
                                    text = sig.summaryReason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                text = if (sig.accepted) "ACCEPTED" else "REJECTED",
                                color = if (sig.accepted) ProfitEmerald else TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}
