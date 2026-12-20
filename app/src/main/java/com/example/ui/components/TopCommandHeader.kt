package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.ConnectionMode
import com.example.core.model.EngineStatus
import com.example.core.model.ExecutionLifecycleState
import com.example.core.model.MarketQuote
import com.example.core.model.NavTab
import com.example.core.model.OperationalState
import com.example.core.model.Timeframe
import com.example.core.model.TradingEnvironment
import com.example.security.CredentialMasking
import com.example.ui.JarvisUiState
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CyanBorderGlow
import com.example.ui.theme.GlassBottomSurface
import com.example.ui.theme.GlassTopSurface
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

/**
 * Extendable vertical menu anchored to the top-right corner.
 * Collapsed by default to give maximum unobstructed viewport space to the dashboard.
 * When expanded, lists all tabs vertically from top to bottom.
 */
@Composable
fun JarvisExtendableTopRightMenu(
    visible: Boolean,
    uiState: JarvisUiState,
    onSelectTab: (NavTab) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleAutoPilot: (Boolean) -> Unit = {},
    onClearFault: () -> Unit = {}
) {
    val runtime = uiState.runtime
    val activeProfile = uiState.profiles[runtime.activeEnvironment]
    val account = runtime.accountRuntime
    val loginRaw = account?.login ?: activeProfile?.login ?: ""
    val loginDisplay = if (uiState.showLoginUnmasked) loginRaw.ifBlank { "Not Set" } else CredentialMasking.maskLogin(loginRaw)
    val serverText = (account?.server ?: activeProfile?.server).orEmpty().ifBlank { "Standby" }
    val isConnected = runtime.isConnected
    val sparkPoints = runtime.chartSeries.candles.takeLast(14).map { it.close }
    val statusDotColor = when {
        runtime.activeFaultMessage != null -> LossCrimson
        runtime.isAuthorizedFor(runtime.activeEnvironment) -> ProfitBright
        isConnected -> ProfitEmerald
        else -> GoldAmber
    }

    val tradingTabs = listOf(
        NavTab.OVERVIEW,
        NavTab.LIVE_TRADING,
        NavTab.MARKET_INTELLIGENCE,
        NavTab.BASKET_MANAGER,
        NavTab.POSITION_HISTORY,
        NavTab.PERFORMANCE_ANALYTICS,
        NavTab.RISK_MANAGEMENT,
        NavTab.SYSTEM_LOGS
    )
    val systemTabs = listOf(
        NavTab.MT5_SERVER,
        NavTab.SETTINGS,
        NavTab.VOICE_ASSISTANT
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .then(
                        if (visible) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss
                            )
                        } else {
                            Modifier
                        }
                    )
            )

            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 12.dp)
                    .widthIn(min = 244.dp, max = 288.dp)
                    .heightIn(max = 660.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                GlassTopSurface.copy(alpha = 0.97f),
                                GlassBottomSurface.copy(alpha = 0.99f)
                            )
                        )
                    )
                    .border(1.dp, CyanBorderGlow.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
                    .padding(12.dp)
                    .testTag("extendable_nav_menu")
            ) {
                // Connected Operator / Account Header + Collapse button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(ObsidianBg.copy(alpha = 0.72f))
                        .border(1.dp, PanelBorder.copy(alpha = 0.65f), RoundedCornerShape(11.dp))
                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.jarvis_launcher_icon_1797220640489),
                        contentDescription = "JARVIS emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .border(1.2.dp, statusDotColor, CircleShape)
                    )
                    Spacer(Modifier.width(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "JARVIS Menu",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = "$loginDisplay • $serverText",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("nav_menu_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Collapse navigation menu",
                            tint = JarvisCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                val isArmed = runtime.engineStatus == EngineStatus.ARMED_IDLE ||
                    runtime.engineStatus == EngineStatus.ARMED_ACTIVE
                JarvisAutoPilotMenuStrip(
                    uiState = uiState,
                    isArmed = isArmed,
                    onToggleAutoPilot = { enable ->
                        onToggleAutoPilot(enable)
                        if (enable) onDismiss()
                    },
                    onClearFault = onClearFault
                )

                Spacer(Modifier.height(8.dp))

                // Vertical Top-to-Bottom Navigation Tabs
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Trading",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                    tradingTabs.forEach { tab ->
                        SidebarNavPill(
                            tab = tab,
                            selected = uiState.selectedTab == tab,
                            onSelect = {
                                onSelectTab(tab)
                                onDismiss()
                            }
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = PanelBorder.copy(alpha = 0.5f))
                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = "System",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                    systemTabs.forEach { tab ->
                        SidebarNavPill(
                            tab = tab,
                            selected = uiState.selectedTab == tab,
                            onSelect = {
                                onSelectTab(tab)
                                onDismiss()
                            }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Compact live MT5 telemetry sparkline footer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianBg.copy(alpha = 0.78f))
                        .border(1.dp, statusDotColor.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(statusDotColor)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isConnected) "MT5 Online" else "Standby",
                                style = MaterialTheme.typography.labelSmall,
                                color = statusDotColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = runtime.activeEnvironment.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (runtime.activeEnvironment == TradingEnvironment.LIVE) LiveOrange else ProfitEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    MiniSparklineCanvas(
                        values = sparkPoints,
                        lineColor = statusDotColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarNavPill(
    tab: NavTab,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) {
                    Brush.horizontalGradient(
                        listOf(
                            JarvisCyan.copy(alpha = 0.25f),
                            SapphireGlow.copy(alpha = 0.14f)
                        )
                    )
                } else {
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                }
            )
            .border(
                1.dp,
                if (selected) JarvisCyan.copy(alpha = 0.78f) else Color.Transparent,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("tab_${tab.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = iconForTab(tab),
            contentDescription = tab.label,
            tint = if (selected) JarvisCyan else TextSecondary,
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = if (selected) TextPrimary else TextSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopCommandHeader(
    uiState: JarvisUiState,
    isMenuExpanded: Boolean,
    onToggleMenu: () -> Unit,
    onSelectEnvironment: (TradingEnvironment) -> Unit,
    onToggleLoginMask: () -> Unit,
    onSelectTab: (NavTab) -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit = {}
) {
    val runtime = uiState.runtime
    val isLive = runtime.activeEnvironment == TradingEnvironment.LIVE
    val activeProfile = uiState.profiles[runtime.activeEnvironment]
    val loginRaw = runtime.accountRuntime?.login ?: activeProfile?.login ?: ""
    val loginDisplay = if (uiState.showLoginUnmasked) loginRaw.ifBlank { "Not Set" } else CredentialMasking.maskLogin(loginRaw)
    val currency = runtime.accountRuntime?.currency ?: activeProfile?.currency ?: uiState.riskConfig.confirmedCurrency
    val displayCurr = activeProfile?.displayCurrency ?: currency
    val liveFloatingPnl = uiState.activeBasket?.netPnl ?: runtime.synchronizedPositions.sumOf { it.netPnl }
    val alertCount = uiState.alertDispatchEvents.size

    val opState = runtime.operationalState
    val healthColor = when (opState) {
        OperationalState.DEMO_AUTO_EXECUTING -> ProfitBright
        OperationalState.LIVE_AUTO_EXECUTING -> LiveOrange
        OperationalState.CONNECTED,
        OperationalState.ACCOUNT_VERIFIED -> ProfitEmerald
        OperationalState.DISARMED,
        OperationalState.RECOVERING -> GoldAmber
        OperationalState.FAULTED -> LossCrimson
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(GlassTopSurface.copy(alpha = 0.88f), CharcoalSurface.copy(alpha = 0.94f))
                )
            )
            .border(1.dp, CyanBorderGlow.copy(alpha = 0.28f))
    ) {
        // Row 1: Brand/Active Section + Wide Pipeline/Timeframe + Live XAUUSD Ticker + Top-right extendable Menu Trigger
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            val stackTickerBelow = maxWidth < 400.dp
            val isWideHeader = maxWidth >= 700.dp

            if (stackTickerBelow) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BrandIdentityBlock(
                            selectedTab = uiState.selectedTab,
                            connectionMode = runtime.connectionMode,
                            opState = opState,
                            healthColor = healthColor,
                            isConnected = runtime.isConnected,
                            isAccountVerified = runtime.isAccountVerified,
                            floatingPnl = liveFloatingPnl,
                            currency = currency,
                            modifier = Modifier.weight(1f)
                        )
                        TopRightMenuButton(
                            expanded = isMenuExpanded,
                            onClick = onToggleMenu
                        )
                    }
                    CompactQuoteTickerBar(
                        quote = runtime.latestQuote,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_xauusd_ticker")
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BrandIdentityBlock(
                            selectedTab = uiState.selectedTab,
                            connectionMode = runtime.connectionMode,
                            opState = opState,
                            healthColor = healthColor,
                            isConnected = runtime.isConnected,
                            isAccountVerified = runtime.isAccountVerified,
                            floatingPnl = liveFloatingPnl,
                            currency = currency
                        )
                        if (isWideHeader) {
                            Spacer(Modifier.width(6.dp))
                            ExpandedPipelineTopBar(
                                uiState = uiState,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (isWideHeader) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianBg.copy(alpha = 0.78f))
                                .border(1.dp, PanelBorder, RoundedCornerShape(10.dp))
                                .padding(4.dp)
                        ) {
                            Timeframe.entries.forEach { tf ->
                                val selected = runtime.selectedChartTimeframe == tf
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (selected) JarvisCyan.copy(alpha = 0.25f) else Color.Transparent)
                                        .border(1.dp, if (selected) JarvisCyan else Color.Transparent, RoundedCornerShape(7.dp))
                                        .clickable { onSelectTimeframe(tf) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                        .testTag("header_tf_${tf.label.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = tf.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) JarvisCyan else TextSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(8.dp))
                    QuoteTickerColumn(
                        quote = runtime.latestQuote,
                        modifier = Modifier.testTag("live_xauusd_ticker")
                    )
                    Spacer(Modifier.width(8.dp))
                    TopRightMenuButton(
                        expanded = isMenuExpanded,
                        onClick = onToggleMenu
                    )
                }
            }
        }

        // Row 2: Clean Account Environment & Telemetry Strip (Kill Switch relocated to Settings tab)
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .padding(bottom = 7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EnvironmentChip(
                    label = if (!isLive) "DEMO MODE" else "DEMO",
                    selected = !isLive,
                    activeColor = ProfitEmerald,
                    modifier = Modifier.testTag("env_demo_button"),
                    onClick = { onSelectEnvironment(TradingEnvironment.DEMO) }
                )
                EnvironmentChip(
                    label = if (isLive) "LIVE REAL" else "LIVE",
                    selected = isLive,
                    activeColor = LiveOrange,
                    modifier = Modifier.testTag("env_live_button"),
                    onClick = { onSelectEnvironment(TradingEnvironment.LIVE) }
                )
                StatusPill(
                    text = opState.label,
                    color = healthColor,
                    modifier = Modifier.testTag("header_operational_state")
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Acct: $loginDisplay",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (currency == displayCurr) "Curr: $currency" else "$currency -> $displayCurr",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onToggleLoginMask,
                    modifier = Modifier.testTag("toggle_login_mask_button")
                ) {
                    Icon(
                        imageVector = if (uiState.showLoginUnmasked) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (uiState.showLoginUnmasked) "Mask account login" else "Reveal account login",
                        tint = JarvisCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { onSelectTab(NavTab.VOICE_ASSISTANT) },
                    modifier = Modifier.testTag("header_alerts_button")
                ) {
                    Box {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = "Audio alerts and notifications",
                            tint = if (alertCount > 0) GoldAmber else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        if (alertCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(LossCrimson)
                            )
                        }
                    }
                }
            }
        }

        // Permanent LIVE mode warning strip when operating in Real mode
        if (isLive) {
            val liveAuth = runtime.isAuthorizedFor(TradingEnvironment.LIVE)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LiveOrange.copy(alpha = 0.22f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "LIVE REAL ACCOUNT — ${runtime.accountRuntime?.server ?: "Unverified"} — ${if (liveAuth) "LIVE AUTO EXECUTING" else "DISARMED (AUTHORIZATION REQUIRED)"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldAmber,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TopRightMenuButton(
    expanded: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("nav_menu_toggle_button"),
        shape = RoundedCornerShape(10.dp),
        color = if (expanded) JarvisCyan.copy(alpha = 0.2f) else ObsidianBg.copy(alpha = 0.8f),
        border = BorderStroke(
            1.dp,
            if (expanded) JarvisCyan else CyanBorderGlow.copy(alpha = 0.5f)
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (expanded) Icons.Filled.Close else Icons.Filled.Menu,
                contentDescription = if (expanded) "Close navigation menu" else "Open navigation menu",
                tint = JarvisCyan,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ExpandedPipelineTopBar(
    uiState: JarvisUiState,
    modifier: Modifier = Modifier
) {
    val runtime = uiState.runtime
    val feedOk = runtime.isConnected
    val signalsOk = runtime.latestSignal != null
    val basketOk = uiState.activeBasket != null
    val execOk = runtime.executionLifecycleState == ExecutionLifecycleState.EXECUTED ||
        runtime.isAuthorizedFor(runtime.activeEnvironment)

    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PipelineStageChip("Feed", feedOk)
        PipelineStageChip("Signals", signalsOk)
        PipelineStageChip("Basket", basketOk)
        PipelineStageChip("Execute", execOk)
    }
}

@Composable
private fun PipelineStageChip(label: String, active: Boolean) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(ObsidianBg.copy(alpha = 0.72f))
            .border(1.dp, if (active) JarvisCyan.copy(alpha = 0.5f) else PanelBorder.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (active) JarvisCyan else TextMuted)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) TextPrimary else TextSecondary,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun BrandIdentityBlock(
    selectedTab: NavTab,
    connectionMode: ConnectionMode,
    opState: OperationalState,
    healthColor: Color,
    isConnected: Boolean,
    isAccountVerified: Boolean,
    floatingPnl: Double,
    currency: String,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Image(
            painter = painterResource(id = R.drawable.jarvis_launcher_icon_1797220640489),
            contentDescription = "JARVIS emblem",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .border(1.dp, JarvisCyan.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "JARVIS",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1
                )
                StatusPill(text = selectedTab.label, color = JarvisCyan)
                val isSimMode = connectionMode == ConnectionMode.SIMULATION
                StatusPill(
                    text = if (isSimMode) "SIMULATION" else "MT5 BRIDGE",
                    color = when {
                        isSimMode -> GoldAmber
                        isConnected -> ProfitEmerald
                        else -> TextMuted
                    }
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(healthColor)
                )
                Text(
                    text = "FLOAT ${"%+.2f".format(floatingPnl)} $currency",
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        floatingPnl > 0.0 -> ProfitEmerald
                        floatingPnl < 0.0 -> LossCrimson
                        else -> TextSecondary
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                if (isConnected) {
                    StatusPill(text = "CONNECTED", color = ProfitEmerald)
                }
                if (isAccountVerified) {
                    StatusPill(text = "VERIFIED", color = JarvisCyan)
                }
            }
        }
    }
}

@Composable
private fun QuoteTickerColumn(
    quote: MarketQuote?,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.End,
        modifier = modifier
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = quote?.symbol ?: "XAUUSD",
                style = MaterialTheme.typography.labelSmall,
                color = GoldAmber,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "SPR ${quote?.spreadPoints ?: 0}pt",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        Text(
            text = quote?.let { "%.2f / %.2f".format(it.bid, it.ask) } ?: "0.00 / 0.00",
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        val delta = quote?.dailyChange ?: 0.0
        val deltaPct = quote?.dailyChangePct ?: 0.0
        val deltaColor = when {
            delta > 0.0 -> ProfitEmerald
            delta < 0.0 -> LossCrimson
            else -> TextSecondary
        }
        Text(
            text = "${"%+.2f".format(delta)} (${"%+.2f".format(deltaPct)}%)",
            style = MaterialTheme.typography.labelSmall,
            color = deltaColor,
            maxLines = 1
        )
    }
}

@Composable
private fun CompactQuoteTickerBar(
    quote: MarketQuote?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ObsidianBg.copy(alpha = 0.78f))
            .border(1.dp, CyanBorderGlow.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = quote?.symbol ?: "XAUUSD",
                style = MaterialTheme.typography.labelSmall,
                color = GoldAmber,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = quote?.let { "%.2f / %.2f".format(it.bid, it.ask) } ?: "0.00 / 0.00",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "SPR ${quote?.spreadPoints ?: 0}pt",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Spacer(Modifier.width(6.dp))
            val deltaPct = quote?.dailyChangePct ?: 0.0
            val deltaColor = when {
                deltaPct > 0.0 -> ProfitEmerald
                deltaPct < 0.0 -> LossCrimson
                else -> TextSecondary
            }
            Text(
                text = "${"%+.2f".format(deltaPct)}%",
                style = MaterialTheme.typography.labelSmall,
                color = deltaColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun EnvironmentChip(
    label: String,
    selected: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        color = if (selected) activeColor.copy(alpha = 0.22f) else ObsidianBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (selected) activeColor else PanelBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (selected) activeColor else TextMuted)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) activeColor else TextSecondary,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

private fun iconForTab(tab: NavTab): ImageVector = when (tab) {
    NavTab.OVERVIEW -> Icons.Filled.Home
    NavTab.LIVE_TRADING -> Icons.Filled.Bolt
    NavTab.MARKET_INTELLIGENCE -> Icons.Filled.Psychology
    NavTab.BASKET_MANAGER -> Icons.Filled.Inventory2
    NavTab.POSITION_HISTORY -> Icons.Filled.History
    NavTab.PERFORMANCE_ANALYTICS -> Icons.Filled.Analytics
    NavTab.RISK_MANAGEMENT -> Icons.Filled.Shield
    NavTab.MT5_SERVER -> Icons.Filled.Dns
    NavTab.SETTINGS -> Icons.Filled.Settings
    NavTab.SYSTEM_LOGS -> Icons.AutoMirrored.Filled.ListAlt
    NavTab.VOICE_ASSISTANT -> Icons.Filled.RecordVoiceOver
}
