package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import com.example.R
import com.example.core.model.ConnectionMode
import com.example.core.model.MarketQuote
import com.example.core.model.NavTab
import com.example.core.model.OperationalState
import com.example.core.model.TradingEnvironment
import com.example.security.CredentialMasking
import com.example.ui.JarvisUiState
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DeepBlueTint
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.LiveOrange
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.ProfitBright
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.SlateCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopCommandHeader(
    uiState: JarvisUiState,
    onSelectEnvironment: (TradingEnvironment) -> Unit,
    onToggleLoginMask: () -> Unit,
    onEmergencyPanicKill: () -> Unit,
    onSelectTab: (NavTab) -> Unit
) {
    val runtime = uiState.runtime
    val isLive = runtime.activeEnvironment == TradingEnvironment.LIVE
    val activeProfile = uiState.profiles[runtime.activeEnvironment]
    val loginRaw = runtime.accountRuntime?.login ?: activeProfile?.login ?: ""
    val loginDisplay = if (uiState.showLoginUnmasked) loginRaw.ifBlank { "Not Set" } else CredentialMasking.maskLogin(loginRaw)
    val currency = runtime.accountRuntime?.currency ?: activeProfile?.currency ?: uiState.riskConfig.confirmedCurrency
    val displayCurr = activeProfile?.displayCurrency ?: currency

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
                    listOf(Color(0xFF0A1220), CharcoalSurface)
                )
            )
            .border(1.dp, PanelBorder.copy(alpha = 0.6f))
    ) {
        // Row 1: Brand + Live XAUUSD Gold Ticker + Operational State (responsive for narrow phones & tablets)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            val stackTickerBelow = maxWidth < 400.dp
            if (stackTickerBelow) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BrandIdentityBlock(
                        connectionMode = runtime.connectionMode,
                        opState = opState,
                        healthColor = healthColor,
                        isConnected = runtime.isConnected,
                        isAccountVerified = runtime.isAccountVerified
                    )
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
                    BrandIdentityBlock(
                        connectionMode = runtime.connectionMode,
                        opState = opState,
                        healthColor = healthColor,
                        isConnected = runtime.isConnected,
                        isAccountVerified = runtime.isAccountVerified,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    QuoteTickerColumn(
                        quote = runtime.latestQuote,
                        modifier = Modifier.testTag("live_xauusd_ticker")
                    )
                }
            }
        }

        // Row 2: Environment Selector + Account/Currency + Global Persistent Panic Kill-Switch
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EnvironmentChip(
                    label = "DEMO",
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
                Spacer(Modifier.width(4.dp))
                Button(
                    onClick = onEmergencyPanicKill,
                    colors = ButtonDefaults.buttonColors(containerColor = LossCrimson, contentColor = TextPrimary),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("panic_kill_switch_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Dangerous,
                        contentDescription = "Emergency panic kill switch",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "KILL SWITCH",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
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

        // Row 3: 10 Functional Navigation Tabs (including Voice Assistant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .background(ObsidianBg.copy(alpha = 0.7f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            NavTab.entries.forEach { tab ->
                val selected = uiState.selectedTab == tab
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectTab(tab) }
                        .testTag("tab_${tab.name.lowercase()}"),
                    color = if (selected) DeepBlueTint else SlateCard.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (selected) JarvisCyan else PanelBorder.copy(alpha = 0.6f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = iconForTab(tab),
                            contentDescription = tab.label,
                            tint = if (selected) JarvisCyan else TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) TextPrimary else TextSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandIdentityBlock(
    connectionMode: ConnectionMode,
    opState: OperationalState,
    healthColor: Color,
    isConnected: Boolean,
    isAccountVerified: Boolean,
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
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, JarvisCyan.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "JARVIS",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(Modifier.width(6.dp))
                if (connectionMode == ConnectionMode.SIMULATION) {
                    StatusPill(text = "SIMULATION", color = GoldAmber)
                } else {
                    StatusPill(text = "MT5 BRIDGE", color = JarvisCyan)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(healthColor)
                )
                Text(
                    text = opState.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = healthColor,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.testTag("header_operational_state")
                )
                if (isConnected) {
                    StatusPill(text = "CONNECTED", color = ProfitEmerald)
                }
                if (isAccountVerified) {
                    StatusPill(text = "ACCOUNT VERIFIED", color = JarvisCyan)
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
            quote?.let {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "SPR ${it.spreadPoints}pt",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
        Text(
            text = quote?.let { "%.2f / %.2f".format(it.bid, it.ask) } ?: "----.-- / ----.--",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        quote?.let {
            val deltaColor = if (it.dailyChange >= 0) ProfitEmerald else LossCrimson
            Text(
                text = "${"%+.2f".format(it.dailyChange)} (${"%+.2f".format(it.dailyChangePct)}%)",
                style = MaterialTheme.typography.labelSmall,
                color = deltaColor,
                maxLines = 1
            )
        }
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
            .background(ObsidianBg.copy(alpha = 0.72f))
            .border(1.dp, PanelBorder.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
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
                text = quote?.let { "%.2f / %.2f".format(it.bid, it.ask) } ?: "----.-- / ----.--",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            quote?.let {
                Text(
                    text = "SPR ${it.spreadPoints}pt",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Spacer(Modifier.width(6.dp))
                val deltaColor = if (it.dailyChange >= 0) ProfitEmerald else LossCrimson
                Text(
                    text = "${"%+.2f".format(it.dailyChangePct)}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = deltaColor,
                    fontWeight = FontWeight.Bold
                )
            }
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
    NavTab.SETTINGS -> Icons.Filled.Settings
    NavTab.SYSTEM_LOGS -> Icons.Filled.ListAlt
    NavTab.VOICE_ASSISTANT -> Icons.Filled.RecordVoiceOver
}
