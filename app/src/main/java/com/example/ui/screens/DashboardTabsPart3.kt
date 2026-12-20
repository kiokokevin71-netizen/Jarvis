package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.AccountProfile
import com.example.core.model.AlertFeedbackSettings
import com.example.core.model.ConnectionMode
import com.example.core.model.LogCategory
import com.example.core.model.LogLevel
import com.example.core.model.RiskConfig
import com.example.core.model.TradingEnvironment
import com.example.engine.CurrencyConverter
import com.example.engine.TradingCoordinator.TrailingRatchetMode
import com.example.ui.JarvisUiState
import com.example.ui.components.GateBadgeRow
import com.example.ui.components.JarvisPanelCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.PanelHeader
import com.example.ui.components.RiskProtectionGaugeRow
import com.example.ui.components.StatusPill
import com.example.ui.components.TrailingFloorInteractiveControlsCard
import com.example.ui.theme.DeepBlueTint
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.LiveOrange
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RiskManagementTab(
    uiState: JarvisUiState,
    onSaveRiskConfig: (RiskConfig) -> Unit,
    onEmergencyCloseAll: () -> Unit,
    onClearFault: () -> Unit,
    onRatchetFloor: (TrailingRatchetMode) -> Unit = {}
) {
    val cfg = uiState.riskConfig
    val account = uiState.runtime.accountRuntime
    val currency = account?.currency ?: cfg.confirmedCurrency

    var maxLoss by remember(cfg) { mutableStateOf(cfg.maxBasketLoss.toString()) }
    var trailAct by remember(cfg) { mutableStateOf(cfg.trailingActivationProfit.toString()) }
    var trailDist by remember(cfg) { mutableStateOf(cfg.trailingDistance.toString()) }
    var adaptiveTp by remember(cfg) { mutableStateOf(cfg.adaptiveTpThreshold.toString()) }
    var maxSpread by remember(cfg) { mutableStateOf(cfg.maxSpreadPoints.toString()) }
    var maxSlippage by remember(cfg) { mutableStateOf(cfg.maxSlippagePoints.toString()) }
    var maxLots by remember(cfg) { mutableStateOf(cfg.maxAggregateLots.toString()) }
    var minMargin by remember(cfg) { mutableStateOf(cfg.minMarginLevelPct.toString()) }
    var minFreeMargin by remember(cfg) { mutableStateOf(cfg.minFreeMargin.toString()) }
    var dailyLimit by remember(cfg) { mutableStateOf(cfg.dailyLossLimit.toString()) }
    var maxDrawdown by remember(cfg) { mutableStateOf(cfg.maxPeakToTroughDrawdown.toString()) }
    var equityFloor by remember(cfg) { mutableStateOf(cfg.accountEquityFloor.toString()) }
    var scanSec by remember(cfg) { mutableStateOf(cfg.scanIntervalSeconds.toString()) }
    var refCurrency by remember(cfg) { mutableStateOf(cfg.riskReferenceCurrency) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .testTag("risk_management_lazy_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val floating = uiState.activeBasket?.netPnl ?: uiState.runtime.synchronizedPositions.sumOf { it.netPnl }
            val openLots = uiState.activeBasket?.aggregateLots ?: uiState.runtime.synchronizedPositions.sumOf { it.lotSize }
            JarvisPanelCard(borderColor = if (uiState.runtime.activeFaultMessage != null) LossCrimson else JarvisCyan.copy(alpha = 0.55f)) {
                PanelHeader(
                    title = "Real-Time Risk Protection Gauges",
                    accent = if (uiState.runtime.activeFaultMessage != null) LossCrimson else JarvisCyan,
                    trailing = {
                        StatusPill(
                            text = if (uiState.runtime.activeFaultMessage != null) "FAULT HALT" else "ACTIVE",
                            color = if (uiState.runtime.activeFaultMessage != null) LossCrimson else ProfitEmerald
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                RiskProtectionGaugeRow(
                    liveFloatingPnl = floating,
                    dailyRealizedPnl = uiState.dailyRealizedPnl,
                    openLots = openLots,
                    marginLevelPct = account?.marginLevelPct ?: 0.0,
                    riskConfig = cfg,
                    currency = currency
                )
            }
        }
        item {
            val floating = uiState.activeBasket?.netPnl ?: uiState.runtime.synchronizedPositions.sumOf { it.netPnl }
            TrailingFloorInteractiveControlsCard(
                riskConfig = cfg,
                basket = uiState.activeBasket,
                liveFloatingPnl = floating,
                currency = currency,
                onApplyRiskConfig = onSaveRiskConfig,
                onRatchetFloor = onRatchetFloor
            )
        }
        item {
            JarvisPanelCard(borderColor = if (uiState.runtime.activeFaultMessage != null) LossCrimson else ProfitEmerald.copy(alpha = 0.6f)) {
                PanelHeader(title = "Risk Engine Live Telemetry")
                Spacer(Modifier.height(8.dp))
                val floating = uiState.activeBasket?.netPnl ?: uiState.runtime.synchronizedPositions.sumOf { it.netPnl }
                KeyValueRow("Account Equity", account?.let { "%.2f $currency".format(it.equity) } ?: "-")
                KeyValueRow(
                    "Live Floating P/L",
                    "${"%+.2f".format(floating)} $currency",
                    when {
                        floating > 0.0 -> ProfitEmerald
                        floating < 0.0 -> LossCrimson
                        else -> TextSecondary
                    }
                )
                KeyValueRow("Free Margin", account?.let { "%.2f $currency".format(it.freeMargin) } ?: "-")
                KeyValueRow("Margin Level", account?.let { "${"%.1f".format(it.marginLevelPct)}% (min ${cfg.minMarginLevelPct}%)" } ?: "-")
                KeyValueRow("Daily Realized P/L", "${"%+.2f".format(uiState.dailyRealizedPnl)} / -${cfg.dailyLossLimit} ${cfg.riskReferenceCurrency}")
                KeyValueRow("Fault Status", uiState.runtime.activeFaultMessage ?: "None (Nominal)", if (uiState.runtime.activeFaultMessage != null) LossCrimson else ProfitEmerald)
                if (uiState.runtime.activeFaultMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onClearFault,
                        border = BorderStroke(1.dp, JarvisCyan),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Attempt Safe Recovery & Reconcile", color = JarvisCyan)
                    }
                }
            }
        }

        if (uiState.runtime.lastRiskCheck != null) {
            item {
                JarvisPanelCard {
                    PanelHeader(
                        title = "Pre-Trade Risk Gate Matrix",
                        trailing = {
                            StatusPill(
                                text = if (uiState.runtime.lastRiskCheck.allowed) "CLEARED" else "BLOCKED",
                                color = if (uiState.runtime.lastRiskCheck.allowed) ProfitEmerald else GoldAmber
                            )
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    uiState.runtime.lastRiskCheck.gates.forEach { gate ->
                        GateBadgeRow(gate.name, gate.passed, gate.detail)
                    }
                }
            }
        }

        item {
            JarvisPanelCard {
                PanelHeader(title = "Configurable Risk Parameters (Ref: $refCurrency)")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Configured in $refCurrency and converted explicitly into broker account currency ($currency) at runtime. Software stops are subject to broker slippage, gaps, and commissions.",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldAmber
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CurrencyConverter.supportedCurrencies.forEach { c ->
                        FilterChipItem(c, refCurrency.equals(c, ignoreCase = true)) {
                            refCurrency = c
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RiskNumberField("Max Basket Loss", maxLoss, { maxLoss = it }, Modifier.weight(1f))
                    RiskNumberField("Trail Activation", trailAct, { trailAct = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RiskNumberField("Trailing Distance", trailDist, { trailDist = it }, Modifier.weight(1f))
                    RiskNumberField("Adaptive TP", adaptiveTp, { adaptiveTp = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RiskNumberField("Max Spread (pts)", maxSpread, { maxSpread = it }, Modifier.weight(1f))
                    RiskNumberField("Max Slippage (pts)", maxSlippage, { maxSlippage = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RiskNumberField("Max Agg. Lots", maxLots, { maxLots = it }, Modifier.weight(1f))
                    RiskNumberField("Min Margin %", minMargin, { minMargin = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RiskNumberField("Min Free Margin", minFreeMargin, { minFreeMargin = it }, Modifier.weight(1f))
                    RiskNumberField("Max Drawdown", maxDrawdown, { maxDrawdown = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RiskNumberField("Daily Loss Limit", dailyLimit, { dailyLimit = it }, Modifier.weight(1f))
                    RiskNumberField("Equity Floor", equityFloor, { equityFloor = it }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                RiskNumberField("Scan Interval (sec)", scanSec, { scanSec = it }, Modifier.fillMaxWidth())

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onSaveRiskConfig(
                                cfg.copy(
                                    maxBasketLoss = maxLoss.toDoubleOrNull()?.coerceAtLeast(0.5) ?: cfg.maxBasketLoss,
                                    trailingActivationProfit = trailAct.toDoubleOrNull()?.coerceAtLeast(1.0) ?: cfg.trailingActivationProfit,
                                    trailingDistance = trailDist.toDoubleOrNull()?.coerceAtLeast(0.5) ?: cfg.trailingDistance,
                                    adaptiveTpThreshold = adaptiveTp.toDoubleOrNull()?.coerceAtLeast(2.0) ?: cfg.adaptiveTpThreshold,
                                    riskReferenceCurrency = refCurrency.uppercase(),
                                    maxSpreadPoints = maxSpread.toIntOrNull()?.coerceIn(5, 200) ?: cfg.maxSpreadPoints,
                                    maxSlippagePoints = maxSlippage.toIntOrNull()?.coerceIn(1, 100) ?: cfg.maxSlippagePoints,
                                    maxAggregateLots = maxLots.toDoubleOrNull()?.coerceIn(0.01, 5.0) ?: cfg.maxAggregateLots,
                                    minMarginLevelPct = minMargin.toDoubleOrNull()?.coerceAtLeast(100.0) ?: cfg.minMarginLevelPct,
                                    minFreeMargin = minFreeMargin.toDoubleOrNull()?.coerceAtLeast(1.0) ?: cfg.minFreeMargin,
                                    dailyLossLimit = dailyLimit.toDoubleOrNull()?.coerceAtLeast(1.0) ?: cfg.dailyLossLimit,
                                    maxPeakToTroughDrawdown = maxDrawdown.toDoubleOrNull()?.coerceAtLeast(1.0) ?: cfg.maxPeakToTroughDrawdown,
                                    accountEquityFloor = equityFloor.toDoubleOrNull()?.coerceAtLeast(1.0) ?: cfg.accountEquityFloor,
                                    scanIntervalSeconds = scanSec.toIntOrNull()?.coerceIn(2, 60) ?: cfg.scanIntervalSeconds
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = JarvisCyan, contentColor = ObsidianBg),
                        modifier = Modifier.weight(1f).testTag("save_risk_config_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "Save risk limits", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Risk Limits", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onSaveRiskConfig(RiskConfig(confirmedCurrency = cfg.confirmedCurrency)) },
                        border = BorderStroke(1.dp, PanelBorder)
                    ) {
                        Text("Defaults", color = TextSecondary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onEmergencyCloseAll,
                    colors = ButtonDefaults.buttonColors(containerColor = LossCrimson, contentColor = TextPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Dangerous, contentDescription = "Emergency close all", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Emergency Close All", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun RiskNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = jarvisFieldColors(),
        modifier = modifier
    )
}

@Composable
fun SettingsTab(
    uiState: JarvisUiState,
    onSetConnectionMode: (ConnectionMode) -> Unit,
    onSaveProfile: (
        env: TradingEnvironment,
        broker: String,
        server: String,
        login: String,
        password: String,
        token: String,
        bridgeUrl: String,
        accountType: String,
        currency: String,
        displayCurrency: String
    ) -> Unit,
    onUpdateDisplayCurrency: (TradingEnvironment, String) -> Unit,
    onVerifyProfile: (TradingEnvironment) -> Unit,
    onTestBridgeHealth: () -> Unit = {},
    onOpenMt5ServerScreen: () -> Unit = {},
    onEnableAutoExecution: (TradingEnvironment) -> Unit,
    onDisarmDemo: () -> Unit,
    onDisarmLive: () -> Unit,
    onEmergencyCloseAll: () -> Unit,
    onUpdateAlertSettings: (AlertFeedbackSettings) -> Unit,
    onOpenAlertSettings: () -> Unit
) {
    var expandedCredentialEditor by remember { mutableStateOf<TradingEnvironment?>(null) }
    val activeProfile = uiState.profiles[uiState.runtime.activeEnvironment]
    val activeAccCurrency = uiState.runtime.accountRuntime?.currency ?: activeProfile?.currency ?: "USC"
    val activeDispCurrency = activeProfile?.displayCurrency ?: "USD"
    val fxQuote = CurrencyConverter.quote(activeAccCurrency, activeDispCurrency)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .testTag("settings_lazy_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Operational Status Indicators + Gateway Mode + Emergency Close All
        item {
            JarvisPanelCard(borderColor = JarvisCyan.copy(alpha = 0.65f)) {
                PanelHeader(
                    title = "Manual Execution Control & MT5 Gateway",
                    trailing = {
                        StatusPill(
                            text = uiState.runtime.operationalState.label,
                            color = when (uiState.runtime.operationalState) {
                                com.example.core.model.OperationalState.DEMO_AUTO_EXECUTING -> ProfitEmerald
                                com.example.core.model.OperationalState.LIVE_AUTO_EXECUTING -> LiveOrange
                                com.example.core.model.OperationalState.FAULTED -> LossCrimson
                                else -> GoldAmber
                            }
                        )
                    }
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill(
                        text = if (uiState.runtime.isConnected) "CONNECTED" else "DISCONNECTED",
                        color = if (uiState.runtime.isConnected) ProfitEmerald else GoldAmber
                    )
                    StatusPill(
                        text = if (uiState.runtime.isAccountVerified) "ACCOUNT VERIFIED" else "UNVERIFIED",
                        color = if (uiState.runtime.isAccountVerified) JarvisCyan else TextMuted
                    )
                    StatusPill(
                        text = uiState.runtime.operationalState.label,
                        color = if (uiState.runtime.isAuthorizedFor(uiState.runtime.activeEnvironment)) ProfitEmerald else GoldAmber
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Gateway Mode: Use MT5 BRIDGE for real broker accounts (LIVE trading requires MT5 BRIDGE). Use SIMULATION for a live-ticking DEMO XAUUSD session with realistic spreads, candles, P/L, trailing floors, and risk gates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isBridge = uiState.runtime.connectionMode == ConnectionMode.MT5_BRIDGE
                    val isSim = uiState.runtime.connectionMode == ConnectionMode.SIMULATION
                    OutlinedButton(
                        onClick = { onSetConnectionMode(ConnectionMode.MT5_BRIDGE) },
                        border = BorderStroke(1.dp, if (isBridge) JarvisCyan else PanelBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isBridge) DeepBlueTint else ObsidianBg
                        ),
                        modifier = Modifier.weight(1f).testTag("mode_mt5_bridge")
                    ) {
                        Text(
                            text = "MT5 BRIDGE",
                            color = if (isBridge) JarvisCyan else TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = { onSetConnectionMode(ConnectionMode.SIMULATION) },
                        border = BorderStroke(1.dp, if (isSim) GoldAmber else PanelBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isSim) GoldAmber.copy(alpha = 0.16f) else ObsidianBg
                        ),
                        modifier = Modifier.weight(1f).testTag("mode_simulation")
                    ) {
                        Text(
                            text = "SIMULATION",
                            color = if (isSim) GoldAmber else TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                uiState.runtime.bridgeHealth?.let { bh ->
                    KeyValueRow(
                        "Bridge /health",
                        if (bh.reachable) "OK (MT5 init=${bh.mt5Initialized}, conn=${bh.mt5Connected}, mode=${bh.mode ?: "STANDARD"})" else "UNREACHABLE (${bh.errorMessage ?: bh.status})",
                        if (bh.reachable && bh.mt5Connected) ProfitEmerald else GoldAmber
                    )
                }
                uiState.runtime.bridgeExecutionStatus?.let { bes ->
                    KeyValueRow(
                        "Bridge Armed Status",
                        if (bes.armed) "ARMED (${bes.environment ?: "?"} ${bes.login ?: ""})" else "DISARMED (${bes.mode ?: ""})",
                        if (bes.armed) ProfitEmerald else GoldAmber
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onTestBridgeHealth,
                    border = BorderStroke(1.dp, JarvisCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("test_bridge_health_button")
                ) {
                    Text("Test Bridge /health (${com.example.gateway.DEFAULT_TAILSCALE_BRIDGE_URL})", color = JarvisCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onOpenMt5ServerScreen,
                    border = BorderStroke(1.dp, ElectricBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_mt5_server_screen_button")
                ) {
                    Text("Open MT5 Server Host, Port & Socket Auth Screen", color = ElectricBlue, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onEmergencyCloseAll,
                    colors = ButtonDefaults.buttonColors(containerColor = LossCrimson, contentColor = TextPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("panic_kill_switch_button")
                ) {
                    Icon(Icons.Filled.Dangerous, contentDescription = "Panic kill switch", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("KILL SWITCH — EMERGENCY CLOSE ALL", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Independent Profile Card 1: DEMO ACCOUNT
        item {
            val demoProfile = uiState.profiles[TradingEnvironment.DEMO]
            val demoTelemetry = uiState.runtime.profileTelemetries[TradingEnvironment.DEMO]
            val demoAuth = uiState.runtime.authorizations[TradingEnvironment.DEMO]
            IndependentAccountProfileCard(
                title = "DEMO ACCOUNT",
                environment = TradingEnvironment.DEMO,
                profile = demoProfile,
                telemetry = demoTelemetry,
                isAuthorized = demoAuth?.isAuthorized == true,
                authorizedAtMs = demoAuth?.authorizedAtMs,
                isEditingCredentials = expandedCredentialEditor == TradingEnvironment.DEMO,
                onToggleEditCredentials = {
                    expandedCredentialEditor = if (expandedCredentialEditor == TradingEnvironment.DEMO) null else TradingEnvironment.DEMO
                },
                onVerify = { onVerifyProfile(TradingEnvironment.DEMO) },
                onEnableAutoExecution = { onEnableAutoExecution(TradingEnvironment.DEMO) },
                onDisarm = onDisarmDemo,
                onSaveProfile = { broker, server, login, pass, token, url, type, curr, dispCurr ->
                    onSaveProfile(TradingEnvironment.DEMO, broker, server, login, pass, token, url, type, curr, dispCurr)
                },
                enableButtonText = "ENABLE DEMO AUTO EXECUTION",
                disarmButtonText = "DISARM DEMO",
                cardTestTag = "demo_account_profile_card",
                enableButtonTestTag = "enable_demo_auto_execution_button",
                disarmButtonTestTag = "disarm_demo_button",
                verifyButtonTestTag = "verify_demo_button",
                editToggleTestTag = "edit_demo_credentials_button"
            )
        }

        // Independent Profile Card 2: LIVE ACCOUNT
        item {
            val liveProfile = uiState.profiles[TradingEnvironment.LIVE]
            val liveTelemetry = uiState.runtime.profileTelemetries[TradingEnvironment.LIVE]
            val liveAuth = uiState.runtime.authorizations[TradingEnvironment.LIVE]
            IndependentAccountProfileCard(
                title = "LIVE ACCOUNT",
                environment = TradingEnvironment.LIVE,
                profile = liveProfile,
                telemetry = liveTelemetry,
                isAuthorized = liveAuth?.isAuthorized == true,
                authorizedAtMs = liveAuth?.authorizedAtMs,
                isEditingCredentials = expandedCredentialEditor == TradingEnvironment.LIVE,
                onToggleEditCredentials = {
                    expandedCredentialEditor = if (expandedCredentialEditor == TradingEnvironment.LIVE) null else TradingEnvironment.LIVE
                },
                onVerify = { onVerifyProfile(TradingEnvironment.LIVE) },
                onEnableAutoExecution = { onEnableAutoExecution(TradingEnvironment.LIVE) },
                onDisarm = onDisarmLive,
                onSaveProfile = { broker, server, login, pass, token, url, type, curr, dispCurr ->
                    onSaveProfile(TradingEnvironment.LIVE, broker, server, login, pass, token, url, type, curr, dispCurr)
                },
                enableButtonText = "ENABLE LIVE AUTO EXECUTION",
                disarmButtonText = "DISARM LIVE",
                cardTestTag = "live_account_profile_card",
                enableButtonTestTag = "enable_live_auto_execution_button",
                disarmButtonTestTag = "disarm_live_button",
                verifyButtonTestTag = "verify_live_button",
                editToggleTestTag = "edit_live_credentials_button"
            )
        }

        // Audio Alerts & Haptic Feedback Quick Summary Card
        item {
            val a = uiState.alertSettings
            JarvisPanelCard(modifier = Modifier.testTag("settings_alerts_summary_card")) {
                PanelHeader(title = "Audio Alerts & Haptic Feedback", accent = GoldAmber)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Audio Tone Alerts (Vol ${a.alertVolumePct}%)", style = MaterialTheme.typography.bodySmall, color = TextPrimary, modifier = Modifier.weight(1f))
                    Switch(
                        checked = a.audioAlertsEnabled,
                        onCheckedChange = { onUpdateAlertSettings(a.copy(audioAlertsEnabled = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = GoldAmber)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Haptic Vibration Feedback (${a.hapticIntensityPct}%)", style = MaterialTheme.typography.bodySmall, color = TextPrimary, modifier = Modifier.weight(1f))
                    Switch(
                        checked = a.hapticFeedbackEnabled,
                        onCheckedChange = { onUpdateAlertSettings(a.copy(hapticFeedbackEnabled = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = JarvisCyan)
                    )
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onOpenAlertSettings,
                    border = BorderStroke(1.dp, GoldAmber),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_alerts_tab_button")
                ) {
                    Text("Customize Event Tones, Vibration Patterns & Test", color = GoldAmber, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Display Currency & FX Source Card
        item {
            JarvisPanelCard {
                PanelHeader(title = "Display Currency Preference")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Broker Currency: $activeAccCurrency | Active FX Rate: 1 $activeAccCurrency = ${"%.4f".format(fxQuote.rate)} $activeDispCurrency (${fxQuote.source})",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricBlue
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CurrencyConverter.supportedCurrencies.forEach { curr ->
                        FilterChipItem(curr, activeDispCurrency.equals(curr, ignoreCase = true)) {
                            onUpdateDisplayCurrency(uiState.runtime.activeEnvironment, curr)
                        }
                    }
                }
            }
        }

        // Subsystem Health Heartbeats
        if (uiState.runtime.subsystemHeartbeats.isNotEmpty()) {
            item {
                JarvisPanelCard {
                    PanelHeader(title = "System Health & Subsystem Heartbeats")
                    Spacer(Modifier.height(8.dp))
                    uiState.runtime.subsystemHeartbeats.values.forEach { hb ->
                        GateBadgeRow(hb.name, hb.healthy, hb.statusDetail)
                    }
                }
            }
        }

        // 14-Point Verification Report
        uiState.runtime.lastVerificationReport?.let { report ->
            item {
                JarvisPanelCard(borderColor = if (report.passed) ProfitEmerald else LossCrimson) {
                    PanelHeader(
                        title = "14-Point Verification Report (${report.environment.name})",
                        trailing = {
                            StatusPill(
                                text = if (report.passed) "VERIFIED" else "REJECTED",
                                color = if (report.passed) ProfitEmerald else LossCrimson
                            )
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(report.summaryMessage, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    report.checks.forEach { chk ->
                        GateBadgeRow(chk.criterion, chk.passed, chk.detail)
                    }
                }
            }
        }
    }
}

@Composable
private fun IndependentAccountProfileCard(
    title: String,
    environment: TradingEnvironment,
    profile: AccountProfile?,
    telemetry: com.example.core.model.ProfileTelemetry?,
    isAuthorized: Boolean,
    authorizedAtMs: Long?,
    isEditingCredentials: Boolean,
    onToggleEditCredentials: () -> Unit,
    onVerify: () -> Unit,
    onEnableAutoExecution: () -> Unit,
    onDisarm: () -> Unit,
    onSaveProfile: (String, String, String, String, String, String, String, String, String) -> Unit,
    enableButtonText: String,
    disarmButtonText: String,
    cardTestTag: String,
    enableButtonTestTag: String,
    disarmButtonTestTag: String,
    verifyButtonTestTag: String,
    editToggleTestTag: String
) {
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }
    val accent = if (environment == TradingEnvironment.LIVE) LiveOrange else ProfitEmerald
    val runtime = telemetry?.runtimeInfo
    val verifiedId = telemetry?.verifiedIdentity
    val connStatus = telemetry?.connectionLabel ?: "DISCONNECTED"
    val authStatusText = if (isAuthorized) {
        if (environment == TradingEnvironment.LIVE) "LIVE AUTO EXECUTING" else "DEMO AUTO EXECUTING"
    } else {
        "DISARMED"
    }
    val acctCurrency = runtime?.currency ?: profile?.currency ?: "-"
    val lastVerifiedTs = telemetry?.lastVerifiedMs ?: profile?.lastVerifiedMs

    JarvisPanelCard(
        modifier = Modifier.testTag(cardTestTag),
        borderColor = if (isAuthorized) accent else accent.copy(alpha = 0.45f)
    ) {
        PanelHeader(
            title = title,
            accent = accent,
            trailing = {
                StatusPill(
                    text = authStatusText,
                    color = if (isAuthorized) accent else GoldAmber
                )
            }
        )
        Spacer(Modifier.height(8.dp))
        KeyValueRow("Connection Status", connStatus, if (telemetry?.isConnected == true) ProfitEmerald else GoldAmber)
        KeyValueRow(
            "Verified Account Identity",
            verifiedId?.let { "${it.login} (${if (it.isRealAccount) "REAL" else "DEMO"})" }
                ?: profile?.login?.takeIf { it.isNotBlank() }?.let { "$it (Unverified)" }
                ?: "Not Configured",
            if (verifiedId != null) ProfitEmerald else GoldAmber
        )
        KeyValueRow(
            "Broker / Server",
            "${runtime?.broker ?: profile?.broker.orEmpty().ifBlank { "-" }} / ${runtime?.server ?: profile?.server.orEmpty().ifBlank { "-" }}"
        )
        KeyValueRow("Account Currency", acctCurrency, JarvisCyan)
        KeyValueRow(
            "Balance / Equity",
            if (runtime != null) "${"%.2f".format(runtime.balance)} / ${"%.2f".format(runtime.equity)} $acctCurrency" else "0.00 / 0.00 $acctCurrency"
        )
        val rtFloating = runtime?.let { it.equity - it.balance } ?: 0.0
        KeyValueRow(
            "Account Floating P/L",
            "${"%+.2f".format(rtFloating)} $acctCurrency",
            when {
                rtFloating > 0.0 -> ProfitEmerald
                rtFloating < 0.0 -> LossCrimson
                else -> TextSecondary
            }
        )
        KeyValueRow(
            "Execution Authorization",
            if (isAuthorized) "$authStatusText (${authorizedAtMs?.let { fmt.format(Date(it)) } ?: "Active"})" else "DISARMED (Manual Confirmation Required)",
            if (isAuthorized) accent else GoldAmber
        )
        KeyValueRow("Last Verification", lastVerifiedTs?.let { fmt.format(Date(it)) } ?: "Never")
        profile?.lastError?.takeIf { it.isNotBlank() && verifiedId == null }?.let { err ->
            Spacer(Modifier.height(4.dp))
            Text(text = "Verification Note: $err", style = MaterialTheme.typography.labelSmall, color = GoldAmber)
        }

        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onEnableAutoExecution,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianBg),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(enableButtonTestTag)
        ) {
            Icon(Icons.Filled.Lock, contentDescription = enableButtonText, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(enableButtonText, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onDisarm,
                border = BorderStroke(1.dp, GoldAmber),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag(disarmButtonTestTag)
            ) {
                Text(
                    text = disarmButtonText,
                    color = GoldAmber,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onVerify,
                border = BorderStroke(1.dp, JarvisCyan),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(0.75f)
                    .testTag(verifyButtonTestTag)
            ) {
                Icon(Icons.Filled.VerifiedUser, contentDescription = "Verify ${environment.name}", tint = JarvisCyan, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Verify", color = JarvisCyan, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }

        Spacer(Modifier.height(6.dp))
        OutlinedButton(
            onClick = onToggleEditCredentials,
            border = BorderStroke(1.dp, PanelBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(editToggleTestTag)
        ) {
            Text(
                text = if (isEditingCredentials) "Hide ${environment.name} Credentials Form" else "Configure ${environment.name} MT5 Credentials",
                color = TextSecondary
            )
        }

        if (isEditingCredentials && profile != null) {
            Spacer(Modifier.height(10.dp))
            ProfileEditorForm(profile = profile, onSave = onSaveProfile)
        }
    }
}

@Composable
private fun ProfileEditorForm(
    profile: AccountProfile,
    onSave: (String, String, String, String, String, String, String, String, String) -> Unit
) {
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    var broker by remember(profile.environment) { mutableStateOf(profile.broker) }
    var server by remember(profile.environment) { mutableStateOf(profile.server) }
    var login by remember(profile.environment) { mutableStateOf(profile.login) }
    var password by remember(profile.environment) { mutableStateOf("") }
    var apiToken by remember(profile.environment) { mutableStateOf("") }
    var bridgeUrl by remember(profile.environment) { mutableStateOf(profile.bridgeUrl) }
    var accountType by remember(profile.environment) { mutableStateOf(profile.accountType) }
    var currency by remember(profile.environment) { mutableStateOf(profile.currency) }
    var displayCurrency by remember(profile.environment) { mutableStateOf(profile.displayCurrency) }
    var showPassword by remember { mutableStateOf(false) }

    LaunchedEffect(profile) {
        broker = profile.broker
        server = profile.server
        login = profile.login
        bridgeUrl = profile.bridgeUrl
        accountType = profile.accountType
        currency = profile.currency
        displayCurrency = profile.displayCurrency
        password = ""
        apiToken = ""
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KeyValueRow("Verification Status", if (profile.isVerified) "VERIFIED (${profile.marginMode.name})" else "UNVERIFIED", if (profile.isVerified) ProfitEmerald else GoldAmber)
        KeyValueRow("Last Verified", profile.lastVerifiedMs?.let { fmt.format(Date(it)) } ?: "Never")
        profile.lastError?.let {
            Text(text = "Note: $it", style = MaterialTheme.typography.labelSmall, color = GoldAmber)
        }

        OutlinedTextField(
            value = broker,
            onValueChange = { broker = it },
            label = { Text("Broker Name") },
            singleLine = true,
            colors = jarvisFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("input_broker_${profile.environment.name.lowercase()}")
        )
        OutlinedTextField(
            value = server,
            onValueChange = { server = it },
            label = { Text("Exact MT5 Server") },
            singleLine = true,
            colors = jarvisFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("input_server_${profile.environment.name.lowercase()}")
        )
        OutlinedTextField(
            value = login,
            onValueChange = { login = it },
            label = { Text("MT5 Account Login") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = jarvisFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("input_login_${profile.environment.name.lowercase()}")
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = {
                Text(
                    if (profile.hasStoredPassword) "MT5 Password (Encrypted — enter to rotate)"
                    else "MT5 Password"
                )
            },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = "Toggle password visibility",
                        tint = JarvisCyan
                    )
                }
            },
            colors = jarvisFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("input_password_${profile.environment.name.lowercase()}")
        )
        OutlinedTextField(
            value = accountType,
            onValueChange = { accountType = it },
            label = { Text("Account Type") },
            singleLine = true,
            colors = jarvisFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = currency,
                onValueChange = { currency = it.uppercase() },
                label = { Text("Acct Curr", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                colors = jarvisFieldColors(),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = displayCurrency,
                onValueChange = { displayCurrency = it.uppercase() },
                label = { Text("Disp Curr", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                colors = jarvisFieldColors(),
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            value = bridgeUrl,
            onValueChange = { bridgeUrl = it },
            label = { Text("MT5 Bridge Endpoint URL (Local/VPS)") },
            singleLine = true,
            colors = jarvisFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("input_bridge_url_${profile.environment.name.lowercase()}")
        )
        OutlinedTextField(
            value = apiToken,
            onValueChange = { apiToken = it },
            label = {
                Text(
                    if (profile.hasStoredApiToken) "Bridge Bearer Token (Encrypted — enter to update)"
                    else "Bridge Bearer Token"
                )
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            colors = jarvisFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = { onSave(broker, server, login, password, apiToken, bridgeUrl, accountType, currency, displayCurrency) },
            colors = ButtonDefaults.buttonColors(containerColor = ProfitEmerald, contentColor = ObsidianBg),
            modifier = Modifier.fillMaxWidth().testTag("save_profile_${profile.environment.name.lowercase()}_button")
        ) {
            Icon(Icons.Filled.Save, contentDescription = "Save profile", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Save ${profile.environment.name} Credentials Securely", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SystemLogsTab(uiState: JarvisUiState) {
    var selectedCategory by remember { mutableStateOf<LogCategory?>(null) }
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val filtered = remember(uiState.logs, selectedCategory) {
        if (selectedCategory == null) uiState.logs else uiState.logs.filter { it.category == selectedCategory }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChipItem("ALL", selectedCategory == null) { selectedCategory = null }
            LogCategory.entries.forEach { cat ->
                FilterChipItem(cat.name, selectedCategory == cat) { selectedCategory = cat }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    JarvisPanelCard {
                        Text("No logs in this category.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
            } else {
                items(filtered, key = { "${it.id}_${it.timestampMs}" }) { log ->
                    val lvlColor = when (log.level) {
                        LogLevel.ERROR -> LossCrimson
                        LogLevel.WARNING -> GoldAmber
                        LogLevel.INFO -> JarvisCyan
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianBg)
                            .border(1.dp, PanelBorder.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusPill(text = log.category.name, color = lvlColor)
                            StatusPill(
                                text = log.source,
                                color = if (log.source == "BROKER") ProfitEmerald else TextMuted
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(log.message, style = MaterialTheme.typography.bodySmall, color = TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(6.dp))
                                Text(fmt.format(Date(log.timestampMs)), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                            if (log.details.isNotBlank()) {
                                Text(log.details, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipItem(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, if (selected) JarvisCyan else PanelBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) DeepBlueTint else ObsidianBg
        )
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) JarvisCyan else TextSecondary)
    }
}

@Composable
private fun jarvisFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = JarvisCyan,
    unfocusedBorderColor = PanelBorder,
    focusedLabelColor = JarvisCyan,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = JarvisCyan
)
