package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.ActiveBasket
import com.example.core.model.ClosedBasket
import com.example.core.model.ConnectionMode
import com.example.core.model.EngineStatus
import com.example.core.model.ExecutionLifecycleState
import com.example.core.model.MarketRegime
import com.example.core.model.PerformanceSummary
import com.example.core.model.TradeDirection
import com.example.engine.CurrencyConverter
import com.example.engine.TradingCoordinator.TrailingRatchetMode
import com.example.ui.JarvisUiState
import com.example.ui.components.AnimatedEngineWaveform
import com.example.ui.components.BasketProgressionChain
import com.example.ui.components.CylindricalActivityBarsRow
import com.example.ui.components.DailyActivityTube
import com.example.ui.components.EquityCurveCanvas
import com.example.ui.components.HourglassExposureVisual
import com.example.ui.components.JarvisPanelCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.LuminousSparklesVisual
import com.example.ui.components.MiniColumnBarsCanvas
import com.example.ui.components.MiniSparklineCanvas
import com.example.ui.components.Mt5OrbitalStatusVisual
import com.example.ui.components.PanelHeader
import com.example.ui.components.RecessedStatWell
import com.example.ui.components.RiskProtectionGaugeRow
import com.example.ui.components.StatusPill
import com.example.ui.components.TrailingFloorInteractiveVisualizer
import com.example.ui.theme.CyanBorderGlow
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.LiveOrange
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.ProfitBright
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.SapphireGlow
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletAccent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Exact Top Hero Band from reference layout:
 * Left: Real Connected Account Hero Balance / Equity / Live Floating P/L readout.
 * Right: 3 Frosted Mini Spark Cards (Free Margin, Active Exposure columns, Risk Status curve).
 */
@Composable
fun MonolithAccountHeroBand(
    uiState: JarvisUiState,
    loginText: String,
    currency: String,
    displayCurrency: String,
    liveFloatingPnl: Double
) {
    val runtime = uiState.runtime
    val account = runtime.accountRuntime
    val profile = uiState.profiles[runtime.activeEnvironment]
    val perf = uiState.performance
    val basket = uiState.activeBasket

    val brokerName = (account?.broker ?: profile?.broker).orEmpty().ifBlank { "Unconnected" }
    val serverName = (account?.server ?: profile?.server).orEmpty().ifBlank { "None" }
    val openCount = basket?.positionCount ?: runtime.synchronizedPositions.size
    val openLots = basket?.aggregateLots ?: runtime.synchronizedPositions.sumOf { it.lotSize }
    val liveEquity = account?.equity ?: account?.let { it.balance + liveFloatingPnl } ?: 0.0
    val liveBalance = account?.balance ?: 0.0
    val liveFreeMargin = account?.freeMargin ?: 0.0
    val liveMarginLevelPct = account?.marginLevelPct ?: 0.0

    val equityDisplay = "%.2f %s".format(liveEquity, currency)
    val balanceDisplay = "%.2f %s".format(liveBalance, currency)
    val floatPct = if (liveBalance > 0.0) {
        (liveFloatingPnl / liveBalance) * 100.0
    } else {
        0.0
    }
    val floatColor = when {
        liveFloatingPnl > 0.0 -> ProfitBright
        liveFloatingPnl < 0.0 -> LossCrimson
        else -> JarvisCyan
    }

    val freeMarginDisplay = "%.2f %s".format(liveFreeMargin, currency)
    val marginLvlDisplay = "Margin Lvl: %.1f%%".format(liveMarginLevelPct)
    val candleSpark = remember(runtime.chartSeries.candles) {
        runtime.chartSeries.candles.takeLast(16).map { it.close }
    }
    val exposureColumns = remember(basket?.positions, runtime.synchronizedPositions) {
        (basket?.positions ?: runtime.synchronizedPositions).map { it.netPnl }
    }
    val eqSpark = remember(perf.equityCurve) { perf.equityCurve.takeLast(14) }
    val ddPct = if (liveBalance > 0.0) {
        (perf.maxDrawdown / liveBalance) * 100.0
    } else {
        0.0
    }
    val riskHeadline = when {
        runtime.activeFaultMessage != null -> "Fault Halt"
        basket?.trailingActivated == true -> "Trailing"
        account == null -> "Standby"
        else -> "Balanced"
    }

    val heroLeft: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .testTag("overview_floating_pnl_strip"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "JARVIS Terminal • ${runtime.activeEnvironment.name} • $brokerName ($serverName)",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when {
                    runtime.connectionMode == ConnectionMode.SIMULATION ->
                        "Simulated Demo Account — Live XAUUSD Feed ($loginText)"
                    account != null ->
                        "Live Account Equity & Floating P/L ($loginText)"
                    else ->
                        "No account connected — awaiting real MT5 data"
                },
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("kpi_equity_floating_card")
            ) {
                Text(
                    text = equityDisplay,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StatusPill(
                    text = "Float %+.2f %s (%+.2f%%)".format(liveFloatingPnl, currency, floatPct),
                    color = floatColor
                )
            }
            Text(
                text = "Balance: $balanceDisplay  •  Daily Realized: %+.2f %s".format(uiState.dailyRealizedPnl, currency) +
                    if (currency != displayCurrency && liveEquity > 0.0) {
                        "  (≈ %.2f %s)".format(CurrencyConverter.convert(liveEquity, currency, displayCurrency), displayCurrency)
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.labelSmall,
                color = if (uiState.dailyRealizedPnl >= 0) ProfitEmerald else LossCrimson,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("kpi_balance_card")
            )
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overview_kpi_strip")
    ) {
        val w = maxWidth
        if (w >= 700.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                heroLeft(Modifier.weight(1.1f))
                Row(
                    modifier = Modifier.weight(1.35f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeroMiniSparkCard(
                        title = "Free Margin",
                        value = freeMarginDisplay,
                        subtitle = marginLvlDisplay,
                        icon = Icons.Filled.AccountBalanceWallet,
                        accent = ProfitEmerald,
                        modifier = Modifier.weight(1f).testTag("kpi_free_margin_card"),
                        visual = {
                            MiniSparklineCanvas(
                                values = candleSpark,
                                lineColor = ProfitEmerald,
                                modifier = Modifier.fillMaxWidth().height(32.dp)
                            )
                        }
                    )
                    HeroMiniSparkCard(
                        title = "Active exposure",
                        value = "$openCount Pos (${"%.2f".format(openLots)}L)",
                        subtitle = "Float %+.2f %s".format(liveFloatingPnl, currency),
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        accent = ElectricBlue,
                        modifier = Modifier.weight(1f).testTag("kpi_positions_card"),
                        visual = {
                            MiniColumnBarsCanvas(
                                values = exposureColumns,
                                accent = ElectricBlue,
                                modifier = Modifier.fillMaxWidth().height(32.dp)
                            )
                        }
                    )
                    HeroMiniSparkCard(
                        title = "Risk parity",
                        value = riskHeadline,
                        subtitle = "Max DD: %.2f%%".format(ddPct),
                        icon = Icons.Filled.Security,
                        accent = if (runtime.activeFaultMessage != null) LossCrimson else JarvisCyan,
                        modifier = Modifier.weight(1f).testTag("kpi_drawdown_card"),
                        visual = {
                            MiniSparklineCanvas(
                                values = eqSpark,
                                lineColor = if (runtime.activeFaultMessage != null) LossCrimson else JarvisCyan,
                                modifier = Modifier.fillMaxWidth().height(32.dp)
                            )
                        }
                    )
                }
            }
        } else if (w >= 380.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                heroLeft(Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroMiniSparkCard(
                        title = "Free Margin",
                        value = freeMarginDisplay,
                        subtitle = marginLvlDisplay,
                        icon = Icons.Filled.AccountBalanceWallet,
                        accent = ProfitEmerald,
                        modifier = Modifier.weight(1f).testTag("kpi_free_margin_card"),
                        visual = {
                            MiniSparklineCanvas(
                                values = candleSpark,
                                lineColor = ProfitEmerald,
                                modifier = Modifier.fillMaxWidth().height(26.dp)
                            )
                        }
                    )
                    HeroMiniSparkCard(
                        title = "Exposure",
                        value = "$openCount (${"%.2f".format(openLots)}L)",
                        subtitle = "%+.2f %s".format(liveFloatingPnl, currency),
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        accent = ElectricBlue,
                        modifier = Modifier.weight(1f).testTag("kpi_positions_card"),
                        visual = {
                            MiniColumnBarsCanvas(
                                values = exposureColumns,
                                accent = ElectricBlue,
                                modifier = Modifier.fillMaxWidth().height(26.dp)
                            )
                        }
                    )
                    HeroMiniSparkCard(
                        title = "Risk Status",
                        value = riskHeadline,
                        subtitle = "DD %.2f%%".format(ddPct),
                        icon = Icons.Filled.Security,
                        accent = if (runtime.activeFaultMessage != null) LossCrimson else JarvisCyan,
                        modifier = Modifier.weight(1f).testTag("kpi_drawdown_card"),
                        visual = {
                            MiniSparklineCanvas(
                                values = eqSpark,
                                lineColor = if (runtime.activeFaultMessage != null) LossCrimson else JarvisCyan,
                                modifier = Modifier.fillMaxWidth().height(26.dp)
                            )
                        }
                    )
                }
            }
        } else {
            // Narrow 320dp phone: clean vertical stack so nothing clips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                heroLeft(Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroMiniSparkCard(
                        title = "Free Margin",
                        value = freeMarginDisplay,
                        subtitle = marginLvlDisplay,
                        icon = Icons.Filled.AccountBalanceWallet,
                        accent = ProfitEmerald,
                        modifier = Modifier.weight(1f).testTag("kpi_free_margin_card"),
                        visual = {
                            MiniSparklineCanvas(candleSpark, ProfitEmerald, Modifier.fillMaxWidth().height(22.dp))
                        }
                    )
                    HeroMiniSparkCard(
                        title = "Exposure",
                        value = "$openCount (${"%.2f".format(openLots)}L)",
                        subtitle = "%+.2f %s".format(liveFloatingPnl, currency),
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        accent = ElectricBlue,
                        modifier = Modifier.weight(1f).testTag("kpi_positions_card"),
                        visual = {
                            MiniColumnBarsCanvas(exposureColumns, ElectricBlue, Modifier.fillMaxWidth().height(22.dp))
                        }
                    )
                }
                HeroMiniSparkCard(
                    title = "Risk parity",
                    value = riskHeadline,
                    subtitle = "Max Drawdown: %.2f%%".format(ddPct),
                    icon = Icons.Filled.Security,
                    accent = if (runtime.activeFaultMessage != null) LossCrimson else JarvisCyan,
                    modifier = Modifier.fillMaxWidth().testTag("kpi_drawdown_card"),
                    visual = {
                        MiniSparklineCanvas(eqSpark, JarvisCyan, Modifier.fillMaxWidth().height(22.dp))
                    }
                )
            }
        }
    }
}

@Composable
private fun HeroMiniSparkCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    visual: @Composable () -> Unit
) {
    JarvisPanelCard(
        modifier = modifier,
        borderColor = accent.copy(alpha = 0.45f),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(14.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        visual()
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Dedicated XAUUSD Live Price Feed Strip displaying real MT5 Bridge Bid, Ask, Spread,
 * Daily Change, feed connectivity state, and last quote timestamp. Defaults strictly to 0.00.
 */
@Composable
fun MonolithLivePriceFeedCard(
    uiState: JarvisUiState,
    resolvedSymbol: String,
    onToggleSimulationMode: (Boolean) -> Unit = {}
) {
    val runtime = uiState.runtime
    val quote = runtime.latestQuote
    val isSim = runtime.connectionMode == ConnectionMode.SIMULATION
    val isLive = runtime.isConnected && quote != null && (isSim || runtime.bridgeHealth?.reachable == true)
    val bid = quote?.bid ?: 0.0
    val ask = quote?.ask ?: 0.0
    val spreadPts = quote?.spreadPoints ?: 0
    val dailyChange = quote?.dailyChange ?: 0.0
    val dailyChangePct = quote?.dailyChangePct ?: 0.0
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val timeText = quote?.timestampMs?.takeIf { it > 0L }?.let { timeFmt.format(Date(it)) } ?: "--:--:--"
    val changeColor = when {
        dailyChange > 0.0 -> ProfitBright
        dailyChange < 0.0 -> LossCrimson
        else -> TextSecondary
    }
    val feedColor = when {
        isSim && isLive -> GoldAmber
        isLive -> ProfitBright
        quote != null -> GoldAmber
        else -> TextMuted
    }
    val feedLabel = when {
        isSim && isLive -> "SIMULATED LIVE"
        isLive -> "LIVE FEED"
        quote != null -> "CACHED"
        else -> "OFFLINE"
    }

    JarvisPanelCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overview_live_price_feed_card"),
        borderColor = if (isSim) GoldAmber.copy(alpha = 0.65f) else if (isLive) JarvisCyan.copy(alpha = 0.7f) else PanelBorder,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        PanelHeader(
            title = "$resolvedSymbol Live Price Feed",
            accent = feedColor,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill(text = feedLabel, color = feedColor)
                    if (isSim) {
                        OutlinedButton(
                            onClick = { onToggleSimulationMode(false) },
                            border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.75f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("stop_simulation_button")
                        ) {
                            Text("Exit Sim", style = MaterialTheme.typography.labelSmall, color = GoldAmber, fontWeight = FontWeight.Bold)
                        }
                    } else if (!isLive && runtime.activeEnvironment == com.example.core.model.TradingEnvironment.DEMO) {
                        OutlinedButton(
                            onClick = { onToggleSimulationMode(true) },
                            border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.8f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("start_simulation_button")
                        ) {
                            Text("Try Sim", style = MaterialTheme.typography.labelSmall, color = GoldAmber, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 560.dp
            if (wide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecessedStatWell(label = "Bid", value = "%.2f".format(bid), valueColor = TextPrimary, modifier = Modifier.weight(1f))
                    RecessedStatWell(label = "Ask", value = "%.2f".format(ask), valueColor = JarvisCyan, modifier = Modifier.weight(1f))
                    RecessedStatWell(label = "Spread", value = "$spreadPts pts", valueColor = if (spreadPts > uiState.riskConfig.maxSpreadPoints) LossCrimson else TextPrimary, modifier = Modifier.weight(1f))
                    RecessedStatWell(label = "Daily Chg", value = "%+.2f (%+.2f%%)".format(dailyChange, dailyChangePct), valueColor = changeColor, modifier = Modifier.weight(1.25f))
                    RecessedStatWell(label = "Updated", value = timeText, valueColor = TextSecondary, modifier = Modifier.weight(0.95f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecessedStatWell(label = "Bid", value = "%.2f".format(bid), valueColor = TextPrimary, modifier = Modifier.weight(1f))
                        RecessedStatWell(label = "Ask", value = "%.2f".format(ask), valueColor = JarvisCyan, modifier = Modifier.weight(1f))
                        RecessedStatWell(label = "Spread", value = "$spreadPts pts", valueColor = if (spreadPts > uiState.riskConfig.maxSpreadPoints) LossCrimson else TextPrimary, modifier = Modifier.weight(0.9f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecessedStatWell(label = "Daily Change", value = "%+.2f (%+.2f%%)".format(dailyChange, dailyChangePct), valueColor = changeColor, modifier = Modifier.weight(1.3f))
                        RecessedStatWell(label = "Last Tick", value = timeText, valueColor = TextSecondary, modifier = Modifier.weight(0.7f))
                    }
                }
            }
        }
    }
}

/**
 * Exact Left Middle Card from reference layout:
 * "Realized Net P/L" + Balance pill + 7 Cylindrical Glowing Glass Tubes built from real closed baskets & daily P/L.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonolithDailyActivityCard(
    uiState: JarvisUiState,
    currency: String,
    displayCurrency: String,
    liveFloatingPnl: Double
) {
    val account = uiState.runtime.accountRuntime
    val perf = uiState.performance
    val dayFmt = remember { SimpleDateFormat("EEE, dd", Locale.US) }
    val tubes = remember(uiState.closedBaskets, uiState.dailyRealizedPnl, liveFloatingPnl) {
        buildLast7DayTubes(uiState.closedBaskets, uiState.dailyRealizedPnl, liveFloatingPnl, dayFmt)
    }

    val balancePillText = "Balance: %.2f %s".format(account?.balance ?: 0.0, currency)

    JarvisPanelCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overview_equity_curve_card"),
        borderColor = CyanBorderGlow.copy(alpha = 0.55f)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column {
                Text(
                    text = "Realized Net Profit ($currency)",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "%+.2f %s".format(perf.netProfit, currency),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (perf.netProfit >= 0) TextPrimary else LossCrimson
                    )
                    Text(
                        text = "• ${"%.1f".format(perf.winRatePct)}% Win (${perf.totalBaskets} Baskets)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (perf.netProfit >= 0) ProfitEmerald else LossCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(SapphireGlow.copy(alpha = 0.35f), JarvisCyan.copy(alpha = 0.22f))
                        )
                    )
                    .border(1.dp, JarvisCyan.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = balancePillText,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        CylindricalActivityBarsRow(tubes = tubes)
        Spacer(Modifier.height(8.dp))
        EquityCurveCanvas(
            points = perf.equityCurve,
            modifier = Modifier.height(88.dp)
        )
    }
}

private fun buildLast7DayTubes(
    closedBaskets: List<ClosedBasket>,
    dailyRealizedPnl: Double,
    liveFloatingPnl: Double,
    dayFmt: SimpleDateFormat
): List<DailyActivityTube> {
    val nowMs = System.currentTimeMillis()
    val cal = Calendar.getInstance()
    val dayBuckets = (6 downTo 0).map { offset ->
        cal.timeInMillis = nowMs - offset * 86_400_000L
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        val end = start + 86_400_000L
        val sum = closedBaskets
            .filter { it.closeTimeMs in start until end }
            .sumOf { it.netRealizedPnl }
        val effectiveVal = if (offset == 0) {
            if (sum != 0.0) sum else if (dailyRealizedPnl != 0.0) dailyRealizedPnl else liveFloatingPnl
        } else {
            sum
        }
        Triple(dayFmt.format(Date(start)), effectiveVal, offset == 0)
    }
    val peakIdx = dayBuckets.indices.maxByOrNull { idx ->
        val (_, valAmt, isToday) = dayBuckets[idx]
        if (valAmt > 0.0) valAmt else if (isToday) 0.01 else -1.0
    } ?: 6

    return dayBuckets.mapIndexed { idx, (label, valAmt, _) ->
        val display = if (abs(valAmt) >= 0.01) {
            "%+.0f".format(valAmt)
        } else {
            "0"
        }
        DailyActivityTube(
            dayLabel = label,
            scoreValue = valAmt,
            displayLabel = display,
            isHighlighted = idx == peakIdx && valAmt > 0.0,
            isNegative = valAmt < 0.0
        )
    }
}

/**
 * Exact Right-Middle Card 1 from reference layout:
 * "Account Risk Exposure" with custom translucent Cyan Hourglass + Real Floating P/L, Profit Factor, Drawdown, Margin Level, and Emergency Close All.
 */
@Composable
fun MonolithGlobalRiskCard(
    uiState: JarvisUiState,
    currency: String,
    displayCurrency: String,
    liveFloatingPnl: Double,
    isArmed: Boolean,
    onEmergencyCloseAll: () -> Unit,
    onRatchetFloor: (TrailingRatchetMode) -> Unit = {},
    onOpenRiskManagement: () -> Unit = {}
) {
    val runtime = uiState.runtime
    val account = runtime.accountRuntime
    val perf = uiState.performance
    val basket = uiState.activeBasket
    val hasFault = runtime.activeFaultMessage != null

    val risk = uiState.riskConfig
    val openLots = basket?.aggregateLots ?: runtime.synchronizedPositions.sumOf { it.lotSize }
    val openCount = basket?.positionCount ?: runtime.synchronizedPositions.size
    val exposureRatio = if (risk.maxAggregateLots > 0.0 && openLots > 0.0) {
        (openLots / risk.maxAggregateLots).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val highWater = basket?.highWaterProfit ?: 0.0
    val protectedFloor = basket?.protectedFloor ?: 0.0
    val activeStopThreshold = basket?.activeStopThreshold ?: 0.0
    val trailingStatusText = when {
        basket == null -> "STANDBY"
        basket.trailingActivated -> "ACTIVE"
        else -> "ARMED @ +%.2f".format(basket.trailingActivationThreshold)
    }
    val trailingStatusColor = when {
        basket?.trailingActivated == true -> ProfitBright
        basket != null -> GoldAmber
        else -> TextMuted
    }
    val activeTarget = basket?.adaptiveTarget ?: 0.0

    JarvisPanelCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overview_basket_status_card"),
        borderColor = if (hasFault) LossCrimson else if (basket != null) JarvisCyan else CyanBorderGlow.copy(alpha = 0.5f)
    ) {
        PanelHeader(
            title = "Active Basket & Risk Exposure",
            accent = if (hasFault) LossCrimson else JarvisCyan,
            trailing = {
                StatusPill(
                    text = basket?.let { "${it.basketId} • ${it.status.label}" } ?: "STANDBY (0 Open)",
                    color = if (basket != null) JarvisCyan else TextMuted
                )
            }
        )
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HourglassExposureVisual(
                fillRatio = exposureRatio,
                isFaulted = hasFault,
                isArmed = isArmed,
                size = 82.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                KeyValueRow(
                    "Basket Status",
                    basket?.let { "${it.direction.name} • $openCount Pos (${"%.2f".format(openLots)}L)" }
                        ?: "0 Open (0.00L)",
                    if (basket != null) JarvisCyan else TextSecondary
                )
                KeyValueRow(
                    "Avg Entry Price",
                    "%.2f".format(basket?.averageEntryPrice ?: 0.0),
                    TextPrimary
                )
                KeyValueRow(
                    "Floating P/L",
                    CurrencyConverter.formatAmountWithEquivalent(liveFloatingPnl, currency, displayCurrency),
                    when {
                        liveFloatingPnl > 0.0 -> ProfitBright
                        liveFloatingPnl < 0.0 -> LossCrimson
                        else -> TextSecondary
                    }
                )
                KeyValueRow(
                    "Profit Factor",
                    "%.2f".format(perf.profitFactor),
                    ElectricBlue
                )
                KeyValueRow(
                    "Max Drawdown",
                    "-%.2f %s".format(perf.maxDrawdown, currency),
                    if (perf.maxDrawdown > 0) LossCrimson else TextSecondary
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = PanelBorder.copy(alpha = 0.55f))
        Spacer(Modifier.height(6.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("overview_risk_protection_section"),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Risk Protection Levels",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricBlue,
                    fontWeight = FontWeight.Bold
                )
                StatusPill(
                    text = if (hasFault) "FAULT HALT" else "PROTECTED",
                    color = if (hasFault) LossCrimson else ProfitEmerald
                )
            }
            Spacer(Modifier.height(2.dp))
            KeyValueRow("Max Basket Loss", "-%.2f %s".format(risk.maxBasketLoss, currency), LossCrimson)
            KeyValueRow("Daily Loss Limit", "-%.2f %s".format(risk.dailyLossLimit, currency), GoldAmber)
            KeyValueRow("Max Exposure", "%.2f / %.2f Lots".format(openLots, risk.maxAggregateLots), TextPrimary)
            KeyValueRow("Equity Floor", "%.2f %s".format(risk.accountEquityFloor, currency), TextSecondary)
            KeyValueRow(
                "Margin Level / Min",
                "%.1f%% / %.0f%%".format(account?.marginLevelPct ?: 0.0, risk.minMarginLevelPct),
                if (account != null && account.marginLevelPct > 0.0 && account.marginLevelPct < risk.minMarginLevelPct) LossCrimson else JarvisCyan
            )
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = PanelBorder.copy(alpha = 0.55f))
        Spacer(Modifier.height(6.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("overview_trailing_floor_section"),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Trailing Floor Metrics",
                    style = MaterialTheme.typography.labelMedium,
                    color = JarvisCyan,
                    fontWeight = FontWeight.Bold
                )
                StatusPill(text = trailingStatusText, color = trailingStatusColor)
            }
            Spacer(Modifier.height(2.dp))
            KeyValueRow("High-Water Profit", "%+.2f %s".format(highWater, currency), if (highWater > 0.0) ProfitBright else TextSecondary)
            KeyValueRow("Protected Floor", "%+.2f %s".format(protectedFloor, currency), if (basket?.trailingActivated == true) ProfitBright else TextSecondary)
            KeyValueRow("Active Stop Threshold", "%+.2f %s".format(activeStopThreshold, currency), if (activeStopThreshold < 0.0) LossCrimson else JarvisCyan)
            KeyValueRow("Activation / Distance", "+%.2f / %.2f %s".format(risk.trailingActivationProfit, risk.trailingDistance, currency), TextSecondary)
            KeyValueRow("Adaptive TP Target", "+%.2f %s".format(activeTarget, currency), if (activeTarget > 0.0) ProfitEmerald else TextSecondary)
            Spacer(Modifier.height(6.dp))
            TrailingFloorInteractiveVisualizer(
                liveFloatingPnl = liveFloatingPnl,
                basket = basket,
                riskConfig = risk,
                currency = currency,
                onRatchetFloor = onRatchetFloor
            )
            Spacer(Modifier.height(8.dp))
            RiskProtectionGaugeRow(
                liveFloatingPnl = liveFloatingPnl,
                dailyRealizedPnl = uiState.dailyRealizedPnl,
                openLots = openLots,
                marginLevelPct = account?.marginLevelPct ?: 0.0,
                riskConfig = risk,
                currency = currency
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onOpenRiskManagement,
                border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.7f)),
                modifier = Modifier.testTag("overview_tune_risk_button")
            ) {
                Text("Tune Risk", color = JarvisCyan, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onEmergencyCloseAll,
                colors = ButtonDefaults.buttonColors(containerColor = LossCrimson, contentColor = TextPrimary),
                modifier = Modifier
                    .weight(1f)
                    .testTag("emergency_close_all_button")
            ) {
                Icon(Icons.Filled.Dangerous, contentDescription = "Emergency close all", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Close All", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Exact Right-Middle Card 2 from reference layout:
 * "Active Strategy & Signal" (with radiant 4-point cyan sparkles + direct execution & Arm/Disarm controls).
 */
@Composable
fun MonolithActiveStrategyCard(
    uiState: JarvisUiState,
    isArmed: Boolean,
    currency: String,
    liveFloatingPnl: Double,
    onArmEngine: () -> Unit,
    onDisarmEngine: () -> Unit,
    onManualScan: () -> Unit,
    onToggleAutoExecution: (Boolean) -> Unit,
    onExecuteAcceptedSignal: () -> Unit,
    onCancelPendingSignal: () -> Unit
) {
    val runtime = uiState.runtime
    val signal = runtime.latestSignal
    val lifecycle = runtime.executionLifecycleState
    val symbol = runtime.accountRuntime?.resolvedGoldSymbol ?: runtime.latestQuote?.symbol ?: "XAUUSD"
    val hasPendingAcceptedSignal = runtime.activeSignalForExecution?.accepted == true &&
        lifecycle == ExecutionLifecycleState.ACCEPTED
    val lifecycleColor = when (lifecycle) {
        ExecutionLifecycleState.EXECUTED -> ProfitEmerald
        ExecutionLifecycleState.PARTIALLY_EXECUTED, ExecutionLifecycleState.SUBMITTING -> JarvisCyan
        ExecutionLifecycleState.FAILED, ExecutionLifecycleState.REJECTED -> LossCrimson
        ExecutionLifecycleState.ACCEPTED, ExecutionLifecycleState.VALIDATED, ExecutionLifecycleState.VALIDATING -> GoldAmber
        else -> TextMuted
    }

    JarvisPanelCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overview_quick_actions_card"),
        borderColor = if (isArmed) ProfitEmerald.copy(alpha = 0.7f) else CyanBorderGlow.copy(alpha = 0.55f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("overview_latest_signal_card"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "✦ Strategy: $symbol Basket",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "JARVIS_${runtime.activeEnvironment.name}_V4",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Signal: ${signal?.direction?.name ?: "WAIT"} • Align ${signal?.heuristicAlignmentScore ?: 0}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1
                )
                StatusPill(
                    text = "Pipeline: ${lifecycle.label}",
                    color = lifecycleColor,
                    modifier = Modifier.testTag("execution_lifecycle_pill")
                )
            }
            LuminousSparklesVisual(
                accent = if (isArmed) ProfitBright else JarvisCyan,
                size = 64.dp
            )
        }

        if (hasPendingAcceptedSignal) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onExecuteAcceptedSignal,
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisCyan, contentColor = ObsidianBg),
                    modifier = Modifier.weight(1f).testTag("manual_execute_signal_button")
                ) {
                    Text("Execute Signal", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onCancelPendingSignal,
                    border = BorderStroke(1.dp, GoldAmber),
                    modifier = Modifier.testTag("cancel_signal_button")
                ) {
                    Text("Cancel", color = GoldAmber)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianBg.copy(alpha = 0.8f))
                .border(1.dp, PanelBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Auto Execute on Arm",
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = runtime.autoExecutionEnabled,
                onCheckedChange = onToggleAutoExecution,
                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = ProfitEmerald),
                modifier = Modifier.testTag("auto_execution_switch")
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isArmed) {
                Button(
                    onClick = onDisarmEngine,
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAmber, contentColor = ObsidianBg),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("disarm_engine_button")
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = "Disarm engine", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Disarm", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onArmEngine,
                    colors = ButtonDefaults.buttonColors(containerColor = ProfitEmerald, contentColor = ObsidianBg),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("arm_engine_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Authorize auto execution", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Authorize Exec", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            OutlinedButton(
                onClick = onManualScan,
                border = BorderStroke(1.dp, JarvisCyan),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = SapphireGlow.copy(alpha = 0.14f)),
                modifier = Modifier.testTag("manual_scan_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Run manual scan cycle", tint = JarvisCyan, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * Exact Bottom Strip from reference layout:
 * "Multi Agent Decision Layer" — 4 equal frosted cards, each with icon + status pill + 2 recessed dark stat wells.
 * 100% real connected account & trading coordinator data.
 */
@Composable
fun MonolithMultiAgentLayer(
    uiState: JarvisUiState,
    currency: String,
    liveFloatingPnl: Double
) {
    val runtime = uiState.runtime
    val m1 = runtime.latestSignal?.m1Snapshot
    val signal = runtime.latestSignal
    val prog = uiState.progression
    val account = runtime.accountRuntime
    val basket = uiState.activeBasket
    val perf = uiState.performance
    val hasFault = runtime.activeFaultMessage != null

    val openCount = basket?.positionCount ?: runtime.synchronizedPositions.size
    val openLots = basket?.aggregateLots ?: runtime.synchronizedPositions.sumOf { it.lotSize }
    val ddPct = if (account != null && account.balance > 0.0) {
        (perf.maxDrawdown / account.balance) * 100.0
    } else {
        0.0
    }
    val regimePillText = when (m1?.regime) {
        MarketRegime.TRENDING_BULLISH -> "Bullish"
        MarketRegime.TRENDING_BEARISH -> "Bearish"
        MarketRegime.RANGING -> "Ranging"
        MarketRegime.VOLATILE_CHOP -> "Volatile"
        null -> "Scanning"
    }
    val regimePillColor = when (m1?.regime) {
        MarketRegime.TRENDING_BULLISH -> ProfitEmerald
        MarketRegime.TRENDING_BEARISH -> LossCrimson
        MarketRegime.RANGING, MarketRegime.VOLATILE_CHOP -> GoldAmber
        null -> TextMuted
    }

    val cards = listOf(
        AgentCardSpec(
            title = "Market Agent",
            subtitle = "Regime: ${m1?.regime?.label ?: "Analyzing candles..."}",
            pillText = regimePillText,
            pillColor = regimePillColor,
            icon = Icons.AutoMirrored.Filled.ShowChart,
            well1Label = "ATR (14)",
            well1Value = m1?.atr14?.toString() ?: "0.00",
            well2Label = "RSI (14)",
            well2Value = m1?.rsi14?.toString() ?: "0.0"
        ),
        AgentCardSpec(
            title = "Signal Agent",
            subtitle = "Dir: ${signal?.direction?.name ?: "WAIT"} • Align ${signal?.heuristicAlignmentScore ?: 0}%",
            pillText = if (signal?.accepted == true) "Active" else "Standby",
            pillColor = if (signal?.accepted == true) ProfitEmerald else JarvisCyan,
            icon = Icons.Filled.TrackChanges,
            well1Label = "EMA 9 / 21",
            well1Value = m1?.let { "${it.ema9} / ${it.ema21}" } ?: "0.00 / 0.00",
            well2Label = "Spread",
            well2Value = "${runtime.latestQuote?.spreadPoints ?: 0} pts"
        ),
        AgentCardSpec(
            title = "Basket Agent",
            subtitle = "Float: %+.2f %s".format(liveFloatingPnl, currency),
            pillText = if (openCount > 0) "$openCount Open" else "Next: ${prog.nextBasketSize}",
            pillColor = if (openCount > 0) ElectricBlue else VioletAccent,
            icon = Icons.Filled.Layers,
            well1Label = "Exposure",
            well1Value = "${"%.2f".format(openLots)} Lots",
            well2Label = "Streaks",
            well2Value = "${prog.consecutiveWins}W / ${prog.consecutiveLosses}L"
        ),
        AgentCardSpec(
            title = "Risk Control",
            subtitle = "Limit: ${"%.2f".format(openLots)} / ${"%.2f".format(uiState.riskConfig.maxAggregateLots)}L",
            pillText = if (hasFault) "Fault Halt" else "Nominal",
            pillColor = if (hasFault) LossCrimson else ProfitEmerald,
            icon = Icons.Filled.Shield,
            well1Label = "Drawdown",
            well1Value = "${"%.2f".format(ddPct)}%",
            well2Label = "Free Margin",
            well2Value = "%.2f %s".format(account?.freeMargin ?: 0.0, currency)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overview_decision_layer"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Multi Agent Decision Layer",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            fontWeight = FontWeight.Bold
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val w = maxWidth
            if (w >= 720.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    cards.forEach { card ->
                        MonolithAgentCard(spec = card, modifier = Modifier.weight(1f))
                    }
                }
            } else if (w >= 340.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MonolithAgentCard(spec = cards[0], modifier = Modifier.weight(1f))
                        MonolithAgentCard(spec = cards[1], modifier = Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MonolithAgentCard(spec = cards[2], modifier = Modifier.weight(1f))
                        MonolithAgentCard(spec = cards[3], modifier = Modifier.weight(1f))
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    cards.forEach { card ->
                        MonolithAgentCard(spec = card, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

private data class AgentCardSpec(
    val title: String,
    val subtitle: String,
    val pillText: String,
    val pillColor: Color,
    val icon: ImageVector,
    val well1Label: String,
    val well1Value: String,
    val well2Label: String,
    val well2Value: String
)

@Composable
private fun MonolithAgentCard(
    spec: AgentCardSpec,
    modifier: Modifier = Modifier
) {
    JarvisPanelCard(
        modifier = modifier,
        borderColor = spec.pillColor.copy(alpha = 0.45f),
        contentPadding = PaddingValues(11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianBg.copy(alpha = 0.85f))
                    .border(1.dp, PanelBorder, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(spec.icon, contentDescription = spec.title, tint = spec.pillColor, modifier = Modifier.size(16.dp))
            }
            StatusPill(text = spec.pillText, color = spec.pillColor)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = spec.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = spec.subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RecessedStatWell(
                label = spec.well1Label,
                value = spec.well1Value,
                modifier = Modifier.weight(1f)
            )
            RecessedStatWell(
                label = spec.well2Label,
                value = spec.well2Value,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Real MT5 Bridge & Terminal Orbital Verification Card placed cleanly below the primary Monolith fold.
 */
@Composable
fun ConnectionStatusOrbitalCard(
    uiState: JarvisUiState,
    loginText: String,
    isArmed: Boolean
) {
    val runtime = uiState.runtime
    val account = runtime.accountRuntime
    val profile = uiState.profiles[runtime.activeEnvironment]
    val isSim = runtime.connectionMode == ConnectionMode.SIMULATION
    val bridgeConnected = if (isSim) runtime.isConnected else runtime.bridgeHealth?.reachable == true
    val terminalConnected = if (isSim) runtime.isConnected else (runtime.bridgeHealth?.mt5Connected == true || account?.terminalConnected == true)
    val executionArmed = isArmed && (isSim || runtime.bridgeExecutionStatus?.armed != false)
    val accountVerified = runtime.isAccountVerified

    val allOnline = bridgeConnected && terminalConnected && executionArmed && accountVerified && runtime.activeFaultMessage == null
    val anyOnline = bridgeConnected || terminalConnected || accountVerified
    val statusPillColor = when {
        runtime.activeFaultMessage != null -> LossCrimson
        isSim && allOnline -> GoldAmber
        allOnline -> ProfitBright
        anyOnline -> GoldAmber
        else -> TextMuted
    }
    val statusPillLabel = when {
        runtime.activeFaultMessage != null -> "• Fault Halt"
        isSim && allOnline -> "• Sim Executing"
        allOnline -> "• All Systems Online"
        anyOnline -> "• ${runtime.operationalState.label}"
        else -> "• Disconnected"
    }
    val brokerText = (account?.broker ?: profile?.broker).orEmpty().ifBlank { "Unconfigured" }
    val serverText = (account?.server ?: profile?.server).orEmpty().ifBlank { "-" }

    JarvisPanelCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overview_connection_status_card"),
        borderColor = statusPillColor.copy(alpha = 0.6f)
    ) {
        PanelHeader(
            title = if (isSim) "Simulation Engine & Integrity" else "MT5 Connection & Integrity",
            accent = statusPillColor,
            trailing = { StatusPill(text = statusPillLabel, color = statusPillColor) }
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                ConnectionCheckRow(if (isSim) "Sim Gateway Live" else "Bridge Connected", bridgeConnected)
                ConnectionCheckRow(if (isSim) "Virtual Terminal" else "MT5 Terminal", terminalConnected)
                ConnectionCheckRow("Execution Armed", executionArmed)
                ConnectionCheckRow("Account Verified", accountVerified)
            }
            Spacer(Modifier.width(10.dp))
            Mt5OrbitalStatusVisual(
                label = if (isSim) "SIM" else "MT5",
                allOnline = allOnline,
                hasFault = runtime.activeFaultMessage != null,
                isConnectingOrPartial = anyOnline,
                size = 82.dp
            )
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = PanelBorder.copy(alpha = 0.7f))
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Server: $serverText   |   Broker: $brokerText   |   Login: $loginText",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ConnectionCheckRow(label: String, passed: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (passed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = "$label ${if (passed) "online" else "offline"}",
            tint = if (passed) ProfitBright else GoldAmber,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (passed) TextPrimary else TextSecondary,
            fontWeight = if (passed) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
