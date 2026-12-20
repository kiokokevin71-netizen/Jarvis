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
import androidx.compose.ui.unit.dp
import com.example.core.model.ConnectionMode
import com.example.core.model.EngineStatus
import com.example.core.model.ExecutionLifecycleState
import com.example.core.model.Timeframe
import com.example.core.model.TradeDirection
import com.example.engine.TradingCoordinator.TrailingRatchetMode
import com.example.security.CredentialMasking
import com.example.ui.JarvisUiState
import com.example.ui.components.ActivePositionsSnapshotCard
import com.example.ui.components.CandlestickChartCard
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
    onManualScan: () -> Unit,
    onToggleAutoExecution: (Boolean) -> Unit = {},
    onExecuteAcceptedSignal: () -> Unit = {},
    onCancelPendingSignal: () -> Unit = {},
    onToggleSimulationMode: (Boolean) -> Unit = {},
    onRatchetFloor: (TrailingRatchetMode) -> Unit = {},
    onOpenRiskManagement: () -> Unit = {},
    onOpenBasketManager: () -> Unit = {}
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
    val liveFloatingPnl = basket?.netPnl ?: runtime.synchronizedPositions.sumOf { it.netPnl }
    val resolvedSymbol = account?.resolvedGoldSymbol ?: runtime.latestQuote?.symbol ?: "XAUUSD"
    val isSim = runtime.connectionMode == ConnectionMode.SIMULATION
    val chartFeedBadge = when {
        isSim && runtime.latestQuote != null -> "Simulated Live"
        runtime.isConnected && runtime.latestQuote != null -> "Real-Time"
        runtime.latestQuote != null -> "Cached"
        else -> "Awaiting Feed"
    }
    val chartFeedColor = when {
        isSim && runtime.latestQuote != null -> GoldAmber
        runtime.isConnected && runtime.latestQuote != null -> ProfitEmerald
        runtime.latestQuote != null -> GoldAmber
        else -> TextMuted
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 700.dp
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                .testTag("overview_lazy_list"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section 1: Exact Hero Equity & Floating P/L + 3 Mini Spark Cards
            item {
                MonolithAccountHeroBand(
                    uiState = uiState,
                    loginText = loginText,
                    currency = currency,
                    displayCurrency = displayCurrency,
                    liveFloatingPnl = liveFloatingPnl
                )
            }

            // Section 1b: Dedicated XAUUSD Live Price Feed Strip (defaults to 0.00 until MT5 Bridge connects, or 1-tap Sim)
            item {
                MonolithLivePriceFeedCard(
                    uiState = uiState,
                    resolvedSymbol = resolvedSymbol,
                    onToggleSimulationMode = onToggleSimulationMode
                )
            }

            // Section 2: Exact Middle Split (Left 7-Day Activity Tubes & Equity | Right Risk Hourglass + Active Strategy Sparkles)
            if (isWide) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(modifier = Modifier.weight(1.38f)) {
                            MonolithDailyActivityCard(
                                uiState = uiState,
                                currency = currency,
                                displayCurrency = displayCurrency,
                                liveFloatingPnl = liveFloatingPnl
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MonolithGlobalRiskCard(
                                uiState = uiState,
                                currency = currency,
                                displayCurrency = displayCurrency,
                                liveFloatingPnl = liveFloatingPnl,
                                isArmed = isArmed,
                                onEmergencyCloseAll = onEmergencyCloseAll,
                                onRatchetFloor = onRatchetFloor,
                                onOpenRiskManagement = onOpenRiskManagement
                            )
                            MonolithActiveStrategyCard(
                                uiState = uiState,
                                isArmed = isArmed,
                                currency = currency,
                                liveFloatingPnl = liveFloatingPnl,
                                onArmEngine = onArmEngine,
                                onDisarmEngine = onDisarmEngine,
                                onManualScan = onManualScan,
                                onToggleAutoExecution = onToggleAutoExecution,
                                onExecuteAcceptedSignal = onExecuteAcceptedSignal,
                                onCancelPendingSignal = onCancelPendingSignal
                            )
                        }
                    }
                }
            } else {
                item {
                    MonolithDailyActivityCard(
                        uiState = uiState,
                        currency = currency,
                        displayCurrency = displayCurrency,
                        liveFloatingPnl = liveFloatingPnl
                    )
                }
                item {
                    MonolithGlobalRiskCard(
                        uiState = uiState,
                        currency = currency,
                        displayCurrency = displayCurrency,
                        liveFloatingPnl = liveFloatingPnl,
                        isArmed = isArmed,
                        onEmergencyCloseAll = onEmergencyCloseAll,
                        onRatchetFloor = onRatchetFloor,
                        onOpenRiskManagement = onOpenRiskManagement
                    )
                }
                item {
                    MonolithActiveStrategyCard(
                        uiState = uiState,
                        isArmed = isArmed,
                        currency = currency,
                        liveFloatingPnl = liveFloatingPnl,
                        onArmEngine = onArmEngine,
                        onDisarmEngine = onDisarmEngine,
                        onManualScan = onManualScan,
                        onToggleAutoExecution = onToggleAutoExecution,
                        onExecuteAcceptedSignal = onExecuteAcceptedSignal,
                        onCancelPendingSignal = onCancelPendingSignal
                    )
                }
            }

            // Section 2b: Active Trade Positions Snapshot Card (real MT5 open tickets)
            item {
                ActivePositionsSnapshotCard(
                    positions = basket?.positions ?: runtime.synchronizedPositions,
                    currency = currency,
                    liveFloatingPnl = liveFloatingPnl,
                    onOpenBasketManager = onOpenBasketManager
                )
            }

            // Section 3: Exact Multi-Agent Decision Layer (4 Frosted Agent Cards with Recessed Stat Wells)
            item {
                MonolithMultiAgentLayer(
                    uiState = uiState,
                    currency = currency,
                    liveFloatingPnl = liveFloatingPnl
                )
            }

            // Section 4: Live Gold Candlestick Chart & Real-Time MT5 Bridge Connection Matrix
            if (isWide) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(modifier = Modifier.weight(1.48f)) {
                            CandlestickChartCard(
                                symbol = resolvedSymbol,
                                chartSeries = runtime.chartSeries,
                                latestBid = runtime.latestQuote?.bid,
                                onSelectTimeframe = onSelectTimeframe,
                                feedBadgeText = chartFeedBadge,
                                feedBadgeColor = chartFeedColor
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            ConnectionStatusOrbitalCard(
                                uiState = uiState,
                                loginText = loginText,
                                isArmed = isArmed
                            )
                        }
                    }
                }
            } else {
                item {
                    CandlestickChartCard(
                        symbol = resolvedSymbol,
                        chartSeries = runtime.chartSeries,
                        latestBid = runtime.latestQuote?.bid,
                        onSelectTimeframe = onSelectTimeframe,
                        feedBadgeText = chartFeedBadge,
                        feedBadgeColor = chartFeedColor
                    )
                }
                item {
                    ConnectionStatusOrbitalCard(
                        uiState = uiState,
                        loginText = loginText,
                        isArmed = isArmed
                    )
                }
            }

            // Section 5: Market Intelligence, Live M1 Indicators & Execution Ledger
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
        KeyValueRow("Heuristic Alignment", signal?.let { "${it.heuristicAlignmentScore}% (Rule-based)" } ?: "-", JarvisCyan)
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
    onSimulateImpulse: (Double) -> Unit,
    onSetTrendBias: (Double) -> Unit = {},
    onToggleSpreadSpike: (Boolean) -> Unit = {},
    onResetSimulation: () -> Unit = {}
) {
    val runtime = uiState.runtime
    val quote = runtime.latestQuote
    val m1 = runtime.latestSignal?.m1Snapshot
    val basket = uiState.activeBasket
    val currency = runtime.accountRuntime?.currency ?: uiState.riskConfig.confirmedCurrency
    val liveFloatingPnl = basket?.netPnl ?: runtime.synchronizedPositions.sumOf { it.netPnl }
    val positions = basket?.positions ?: runtime.synchronizedPositions

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .testTag("live_trading_lazy_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live Price & Spread + Real Floating PnL Header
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
                                    text = quote?.let { "%.2f".format(it.bid) } ?: "0.00",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column {
                                KeyValueRow("Bid / Ask", quote?.let { "%.2f / %.2f".format(it.bid, it.ask) } ?: "0.00 / 0.00")
                                KeyValueRow("Spread", "${quote?.spreadPoints ?: 0} pts", JarvisCyan)
                                KeyValueRow(
                                    "Floating P/L",
                                    "${"%+.2f".format(liveFloatingPnl)} $currency",
                                    if (liveFloatingPnl >= 0) ProfitEmerald else LossCrimson
                                )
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
                                    text = quote?.let { "%.2f".format(it.bid) } ?: "0.00",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(
                                horizontalAlignment = Alignment.End,
                                modifier = Modifier.width(175.dp)
                            ) {
                                KeyValueRow("Bid / Ask", quote?.let { "%.2f / %.2f".format(it.bid, it.ask) } ?: "0.00 / 0.00")
                                KeyValueRow("Spread", "${quote?.spreadPoints ?: 0} pts", JarvisCyan)
                                KeyValueRow(
                                    "Floating P/L",
                                    "${"%+.2f".format(liveFloatingPnl)} $currency",
                                    if (liveFloatingPnl >= 0) ProfitEmerald else LossCrimson
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            CandlestickChartCard(
                symbol = quote?.symbol ?: "XAUUSD",
                chartSeries = runtime.chartSeries,
                latestBid = quote?.bid,
                onSelectTimeframe = onSelectTimeframe,
                feedBadgeText = if (runtime.connectionMode == ConnectionMode.SIMULATION) "Simulated Live" else "MT5 Feed",
                feedBadgeColor = if (runtime.connectionMode == ConnectionMode.SIMULATION) GoldAmber else ProfitEmerald
            )
        }

        if (runtime.connectionMode == ConnectionMode.SIMULATION) {
            item {
                JarvisPanelCard(
                    borderColor = GoldAmber.copy(alpha = 0.65f),
                    modifier = Modifier.testTag("simulation_controls_card")
                ) {
                    PanelHeader(
                        title = "Live Simulation Controls",
                        accent = GoldAmber,
                        trailing = { StatusPill(text = "DEMO ONLY", color = GoldAmber) }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Streaming live XAUUSD.c ticks every 1.5s. Trigger price moves, trend drifts, or spread spikes to test signals, trailing floors, and risk gates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSimulateImpulse(1.50) },
                            border = BorderStroke(1.dp, ProfitEmerald),
                            modifier = Modifier.weight(1f).testTag("sim_impulse_up_button")
                        ) {
                            Text("+$1.50 Rally", color = ProfitEmerald, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onSimulateImpulse(-1.50) },
                            border = BorderStroke(1.dp, LossCrimson),
                            modifier = Modifier.weight(1f).testTag("sim_impulse_down_button")
                        ) {
                            Text("-$1.50 Drop", color = LossCrimson, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSetTrendBias(0.22) },
                            border = BorderStroke(1.dp, JarvisCyan),
                            modifier = Modifier.weight(1f).testTag("sim_trend_bullish_button")
                        ) {
                            Text("Bull", color = JarvisCyan)
                        }
                        OutlinedButton(
                            onClick = { onSetTrendBias(-0.22) },
                            border = BorderStroke(1.dp, LossCrimson.copy(alpha = 0.8f)),
                            modifier = Modifier.weight(1f).testTag("sim_trend_bearish_button")
                        ) {
                            Text("Bear", color = LossCrimson)
                        }
                        OutlinedButton(
                            onClick = { onSetTrendBias(0.0) },
                            border = BorderStroke(1.dp, PanelBorder),
                            modifier = Modifier.weight(1f).testTag("sim_trend_flat_button")
                        ) {
                            Text("Chop", color = TextSecondary)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val spreadHigh = (quote?.spreadPoints ?: 0) > uiState.riskConfig.maxSpreadPoints
                        OutlinedButton(
                            onClick = { onToggleSpreadSpike(!spreadHigh) },
                            border = BorderStroke(1.dp, if (spreadHigh) ProfitEmerald else GoldAmber),
                            modifier = Modifier.weight(1f).testTag("sim_spread_spike_button")
                        ) {
                            Text(
                                if (spreadHigh) "Normalize Spread" else "Spread Spike",
                                color = if (spreadHigh) ProfitEmerald else GoldAmber
                            )
                        }
                        OutlinedButton(
                            onClick = onResetSimulation,
                            border = BorderStroke(1.dp, PanelBorder),
                            modifier = Modifier.weight(1f).testTag("sim_reset_button")
                        ) {
                            Text("Reset Sim", color = TextPrimary)
                        }
                    }
                }
            }
        }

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

        item {
            JarvisPanelCard(borderColor = if (positions.isNotEmpty()) JarvisCyan else PanelBorder) {
                PanelHeader(
                    title = "Active Positions & Floating P/L",
                    trailing = {
                        StatusPill(
                            text = "${positions.size} Open • ${"%+.2f".format(liveFloatingPnl)} $currency",
                            color = if (liveFloatingPnl >= 0 && positions.isNotEmpty()) ProfitEmerald else if (liveFloatingPnl < 0) LossCrimson else TextMuted
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                if (positions.isEmpty()) {
                    Text("No open positions on connected account.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else if (basket != null) {
                    KeyValueRow("Aggregate Basket Floating P/L", "${"%+.2f".format(basket.netPnl)} $currency", if (basket.netPnl >= 0) ProfitEmerald else LossCrimson)
                    KeyValueRow("High-Water Profit", "${"%+.2f".format(basket.highWaterProfit)} $currency", JarvisCyan)
                    KeyValueRow("Active Stop Threshold", "${"%+.2f".format(basket.activeStopThreshold)} $currency", if (basket.trailingActivated) ProfitBright else LossCrimson)
                    KeyValueRow("Adaptive Target", "+${"%.2f".format(basket.adaptiveTarget)} $currency", GoldAmber)
                } else {
                    KeyValueRow("Synchronized Floating P/L", "${"%+.2f".format(liveFloatingPnl)} $currency", if (liveFloatingPnl >= 0) ProfitEmerald else LossCrimson)
                }
            }
        }

        if (positions.isNotEmpty()) {
            items(positions, key = { it.ticket }) { pos ->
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
fun MarketIntelligenceTab(
    uiState: JarvisUiState,
    onExecuteAcceptedSignal: () -> Unit = {},
    onCancelPendingSignal: () -> Unit = {}
) {
    val runtime = uiState.runtime
    val signal = runtime.latestSignal
    val m1 = signal?.m1Snapshot
    val adaptive = runtime.lastAdaptiveAssessment
    val lifecycle = runtime.executionLifecycleState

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
                        text = "Heuristic Alignment Score: ${signal?.heuristicAlignmentScore ?: 0}/100. Deterministic rule-alignment indicator across M1/M5/M15.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlue
                    )
                }
            }
        }

        item {
            JarvisPanelCard {
                PanelHeader(title = "Signal Confirmation & Execution State")
                Spacer(Modifier.height(8.dp))
                if (signal == null) {
                    Text("Waiting for candle analysis...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    signal.confirmations.forEach { check ->
                        GateBadgeRow(name = check.name, passed = check.passed, detail = check.detail)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (signal.accepted) "SIGNAL: VALIDATED" else "SIGNAL: REJECTED / WAIT",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (signal.accepted) ProfitEmerald else GoldAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "EXECUTION STATUS: ${lifecycle.label}",
                        style = MaterialTheme.typography.labelLarge,
                        color = when (lifecycle) {
                            ExecutionLifecycleState.EXECUTED -> ProfitBright
                            ExecutionLifecycleState.PARTIALLY_EXECUTED, ExecutionLifecycleState.SUBMITTING -> JarvisCyan
                            ExecutionLifecycleState.FAILED, ExecutionLifecycleState.REJECTED -> LossCrimson
                            else -> GoldAmber
                        },
                        fontWeight = FontWeight.Bold
                    )
                    runtime.lastExecutionDiagnostic?.let { diag ->
                        Spacer(Modifier.height(4.dp))
                        Text("Diagnostic: $diag", style = MaterialTheme.typography.bodySmall, color = LossCrimson)
                    }
                    if (runtime.activeSignalForExecution?.accepted == true && lifecycle == ExecutionLifecycleState.ACCEPTED) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onExecuteAcceptedSignal,
                                colors = ButtonDefaults.buttonColors(containerColor = JarvisCyan, contentColor = ObsidianBg),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Execute in MT5", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onCancelPendingSignal,
                                border = BorderStroke(1.dp, GoldAmber)
                            ) {
                                Text("Cancel", color = GoldAmber)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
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
