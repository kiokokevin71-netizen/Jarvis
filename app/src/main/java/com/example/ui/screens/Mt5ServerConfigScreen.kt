package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import com.example.core.model.TradingEnvironment
import com.example.gateway.Mt5EndpointParser
import com.example.gateway.Mt5SocketAuthPhase
import com.example.gateway.Mt5SocketAuthSnapshot
import com.example.ui.JarvisUiState
import com.example.ui.components.GateBadgeRow
import com.example.ui.components.JarvisPanelCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.PanelHeader
import com.example.ui.components.RecessedStatWell
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanBorderGlow
import com.example.ui.theme.DeepBlueTint
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.LiveOrange
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.ProfitBright
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Mt5ServerConfigScreen(
    uiState: JarvisUiState,
    onProbeSocket: (TradingEnvironment, String, String, String, String) -> Unit,
    onSaveAndTest: (
        environment: TradingEnvironment,
        scheme: String,
        host: String,
        port: String,
        broker: String,
        tradeServer: String,
        login: String,
        passwordPlaintext: String,
        bearerTokenPlaintext: String,
        accountType: String,
        currency: String,
        displayCurrency: String
    ) -> Unit,
    onVerifyAccount: (TradingEnvironment) -> Unit
) {
    var selectedEnv by remember { mutableStateOf(uiState.runtime.activeEnvironment) }
    val profile = uiState.profiles[selectedEnv]
    val initialEndpoint = remember(profile?.environment, profile?.bridgeUrl) {
        Mt5EndpointParser.parseBridgeUrl(profile?.bridgeUrl.orEmpty())
    }

    var scheme by remember(selectedEnv) { mutableStateOf(initialEndpoint.scheme) }
    var host by remember(selectedEnv) { mutableStateOf(initialEndpoint.host) }
    var port by remember(selectedEnv) { mutableStateOf(initialEndpoint.port.toString()) }
    var broker by remember(selectedEnv) { mutableStateOf(profile?.broker.orEmpty()) }
    var tradeServer by remember(selectedEnv) { mutableStateOf(profile?.server.orEmpty()) }
    var login by remember(selectedEnv) { mutableStateOf(profile?.login.orEmpty()) }
    var password by remember(selectedEnv) { mutableStateOf("") }
    var bearerToken by remember(selectedEnv) { mutableStateOf("") }
    var accountType by remember(selectedEnv) { mutableStateOf(profile?.accountType.orEmpty()) }
    var currency by remember(selectedEnv) { mutableStateOf(profile?.currency?.ifBlank { "USD" } ?: "USD") }
    var displayCurrency by remember(selectedEnv) { mutableStateOf(profile?.displayCurrency?.ifBlank { "USD" } ?: "USD") }

    var showPassword by remember { mutableStateOf(false) }
    var showToken by remember { mutableStateOf(false) }
    var liveMonitorEnabled by remember { mutableStateOf(false) }

    LaunchedEffect(selectedEnv, profile?.bridgeUrl, profile?.broker, profile?.server, profile?.login) {
        val parsed = Mt5EndpointParser.parseBridgeUrl(profile?.bridgeUrl.orEmpty())
        scheme = parsed.scheme
        host = parsed.host
        port = parsed.port.toString()
        broker = profile?.broker.orEmpty()
        tradeServer = profile?.server.orEmpty()
        login = profile?.login.orEmpty()
        accountType = profile?.accountType.orEmpty()
        currency = profile?.currency?.ifBlank { "USD" } ?: "USD"
        displayCurrency = profile?.displayCurrency?.ifBlank { "USD" } ?: "USD"
        password = ""
        bearerToken = ""
    }

    LaunchedEffect(liveMonitorEnabled, selectedEnv, scheme, host, port, bearerToken) {
        while (liveMonitorEnabled && host.isNotBlank()) {
            onProbeSocket(selectedEnv, scheme, host, port, bearerToken)
            delay(4_000L)
        }
    }

    val portInt = port.trim().toIntOrNull()
    val portError = if (port.isNotBlank() && (portInt == null || portInt !in 1..65535)) {
        "Port must be 1–65535"
    } else null
    val endpointValidation = remember(scheme, host, port) {
        if (host.isBlank()) null else Mt5EndpointParser.validate(scheme, host, port)
    }
    val hostError = if (host.isNotBlank() && endpointValidation?.isFailure == true && portError == null) {
        endpointValidation.exceptionOrNull()?.message
    } else null

    val snapshot = uiState.socketAuthSnapshot
    val envAccent = if (selectedEnv == TradingEnvironment.LIVE) LiveOrange else ProfitEmerald

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .testTag("mt5_server_lazy_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card 1: Real-Time Socket Authentication Status
        item {
            Mt5SocketAuthStatusCard(
                snapshot = snapshot,
                liveMonitorEnabled = liveMonitorEnabled,
                onToggleLiveMonitor = { liveMonitorEnabled = it },
                onRefreshProbe = { onProbeSocket(selectedEnv, scheme, host, port, bearerToken) }
            )
        }

        // Card 2: Environment Selector (DEMO vs LIVE)
        item {
            JarvisPanelCard(borderColor = envAccent.copy(alpha = 0.5f)) {
                PanelHeader(
                    title = "Target MT5 Profile Environment",
                    accent = envAccent,
                    trailing = {
                        StatusPill(
                            text = if (selectedEnv == TradingEnvironment.LIVE) "REAL FUNDS" else "DEMO SAFE",
                            color = envAccent
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { selectedEnv = TradingEnvironment.DEMO },
                        border = BorderStroke(1.dp, if (selectedEnv == TradingEnvironment.DEMO) ProfitEmerald else PanelBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selectedEnv == TradingEnvironment.DEMO) ProfitEmerald.copy(alpha = 0.16f) else ObsidianBg
                        ),
                        modifier = Modifier.weight(1f).testTag("mt5_env_demo_button")
                    ) {
                        Text(
                            text = "DEMO PROFILE",
                            color = if (selectedEnv == TradingEnvironment.DEMO) ProfitEmerald else TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = { selectedEnv = TradingEnvironment.LIVE },
                        border = BorderStroke(1.dp, if (selectedEnv == TradingEnvironment.LIVE) LiveOrange else PanelBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selectedEnv == TradingEnvironment.LIVE) LiveOrange.copy(alpha = 0.16f) else ObsidianBg
                        ),
                        modifier = Modifier.weight(1f).testTag("mt5_env_live_button")
                    ) {
                        Text(
                            text = "LIVE PROFILE",
                            color = if (selectedEnv == TradingEnvironment.LIVE) LiveOrange else TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Card 3: Server Host, Port, Protocol & Login Credentials Form
        item {
            Mt5ServerEndpointAndCredentialsCard(
                environment = selectedEnv,
                profile = profile,
                scheme = scheme,
                onSchemeChange = { scheme = it },
                host = host,
                onHostChange = { host = it },
                hostError = hostError,
                port = port,
                onPortChange = { port = it.filter { ch -> ch.isDigit() }.take(5) },
                portError = portError,
                resolvedPreview = endpointValidation?.getOrNull()?.baseUrl,
                broker = broker,
                onBrokerChange = { broker = it },
                tradeServer = tradeServer,
                onTradeServerChange = { tradeServer = it },
                login = login,
                onLoginChange = { login = it.filter { ch -> ch.isDigit() } },
                password = password,
                onPasswordChange = { password = it },
                showPassword = showPassword,
                onToggleShowPassword = { showPassword = !showPassword },
                bearerToken = bearerToken,
                onBearerTokenChange = { bearerToken = it },
                showToken = showToken,
                onToggleShowToken = { showToken = !showToken },
                accountType = accountType,
                onAccountTypeChange = { accountType = it },
                currency = currency,
                onCurrencyChange = { currency = it.uppercase().take(6) },
                displayCurrency = displayCurrency,
                onDisplayCurrencyChange = { displayCurrency = it.uppercase().take(6) },
                onProbeOnly = { onProbeSocket(selectedEnv, scheme, host, port, bearerToken) },
                onSaveAndTest = {
                    onSaveAndTest(
                        selectedEnv, scheme, host, port, broker, tradeServer,
                        login, password, bearerToken, accountType, currency, displayCurrency
                    )
                },
                onVerifyAccount = { onVerifyAccount(selectedEnv) }
            )
        }

        // Card 4: Live 14-Point Verification Details (when available)
        uiState.runtime.lastVerificationReport?.takeIf { it.environment == selectedEnv }?.let { report ->
            item {
                JarvisPanelCard(borderColor = if (report.passed) ProfitEmerald else LossCrimson) {
                    PanelHeader(
                        title = "Account Verification Checks (${report.environment.name})",
                        accent = if (report.passed) ProfitEmerald else LossCrimson,
                        trailing = {
                            StatusPill(
                                text = if (report.passed) "PASSED" else "FAILED",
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
private fun Mt5SocketAuthStatusCard(
    snapshot: Mt5SocketAuthSnapshot,
    liveMonitorEnabled: Boolean,
    onToggleLiveMonitor: (Boolean) -> Unit,
    onRefreshProbe: () -> Unit
) {
    val phaseColor = when (snapshot.phase) {
        Mt5SocketAuthPhase.AUTHENTICATED -> ProfitBright
        Mt5SocketAuthPhase.TCP_CONNECTED, Mt5SocketAuthPhase.HANDSHAKING, Mt5SocketAuthPhase.TCP_CONNECTING -> JarvisCyan
        Mt5SocketAuthPhase.AUTH_FAILED, Mt5SocketAuthPhase.VALIDATION_ERROR -> GoldAmber
        Mt5SocketAuthPhase.UNREACHABLE -> LossCrimson
        Mt5SocketAuthPhase.IDLE -> TextMuted
    }
    val transition = rememberInfiniteTransition(label = "socket_pulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    val isProbing = snapshot.phase == Mt5SocketAuthPhase.TCP_CONNECTING ||
        snapshot.phase == Mt5SocketAuthPhase.HANDSHAKING
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    JarvisPanelCard(
        borderColor = phaseColor.copy(alpha = 0.7f),
        modifier = Modifier.testTag("mt5_socket_status_card")
    ) {
        PanelHeader(
            title = "Real-Time Socket Authentication",
            accent = phaseColor,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .alpha(if (isProbing || (liveMonitorEnabled && snapshot.authAccepted)) pulseAlpha else 1f)
                            .clip(CircleShape)
                            .background(phaseColor)
                    )
                    StatusPill(text = snapshot.phase.label, color = phaseColor)
                }
            }
        )
        Spacer(Modifier.height(8.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 560.dp
            val endpointLabel = snapshot.endpoint.ifBlank { "Not Set" }
            val latencyLabel = snapshot.latencyMs?.let { "$it ms" } ?: "-- ms"
            val mt5Label = when (snapshot.mt5Connected) {
                true -> "Connected"
                false -> "Offline"
                null -> "Unknown"
            }
            val authLabel = when {
                snapshot.authAccepted -> "Verified"
                snapshot.phase == Mt5SocketAuthPhase.AUTH_FAILED -> "Rejected"
                else -> "Pending"
            }
            if (wide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecessedStatWell(
                        label = "Socket Endpoint",
                        value = endpointLabel,
                        valueColor = TextPrimary,
                        modifier = Modifier.weight(1.3f)
                    )
                    RecessedStatWell(
                        label = "TCP Latency",
                        value = latencyLabel,
                        valueColor = if (snapshot.tcpReachable) JarvisCyan else TextMuted,
                        modifier = Modifier.weight(0.9f)
                    )
                    RecessedStatWell(
                        label = "MT5 Terminal",
                        value = mt5Label,
                        valueColor = if (snapshot.mt5Connected == true) ProfitBright else TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    RecessedStatWell(
                        label = "Auth Handshake",
                        value = authLabel,
                        valueColor = phaseColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecessedStatWell(
                            label = "Socket Endpoint",
                            value = endpointLabel,
                            valueColor = TextPrimary,
                            modifier = Modifier.weight(1.3f)
                        )
                        RecessedStatWell(
                            label = "TCP Latency",
                            value = latencyLabel,
                            valueColor = if (snapshot.tcpReachable) JarvisCyan else TextMuted,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecessedStatWell(
                            label = "MT5 Terminal",
                            value = mt5Label,
                            valueColor = if (snapshot.mt5Connected == true) ProfitBright else TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        RecessedStatWell(
                            label = "Auth Handshake",
                            value = authLabel,
                            valueColor = phaseColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = PanelBorder.copy(alpha = 0.6f))
        Spacer(Modifier.height(8.dp))

        SocketStageRow(
            title = "1. TCP Socket Connect",
            passed = snapshot.tcpReachable,
            detail = if (snapshot.tcpReachable) "${snapshot.endpoint} (${snapshot.latencyMs ?: 0} ms)" else "Awaiting reachable host:port"
        )
        SocketStageRow(
            title = "2. Bridge /health Service",
            passed = snapshot.healthOk,
            detail = if (snapshot.healthOk) {
                "init=${snapshot.mt5Initialized}, mt5=${snapshot.mt5Connected}, mode=${snapshot.bridgeMode ?: "STANDARD"}"
            } else {
                "Bridge health endpoint not confirmed"
            }
        )
        SocketStageRow(
            title = "3. Bearer Token Authentication",
            passed = snapshot.authAccepted,
            detail = when {
                snapshot.authAccepted -> "HTTP 200 • Authenticated session active"
                snapshot.httpStatus != null -> "Rejected (HTTP ${snapshot.httpStatus})"
                else -> "Pending authenticated /api/v1/bridge/status handshake"
            }
        )

        Spacer(Modifier.height(8.dp))
        Text(
            text = snapshot.statusMessage + (snapshot.lastCheckedMs?.let { "  (${fmt.format(Date(it))})" } ?: ""),
            style = MaterialTheme.typography.labelSmall,
            color = phaseColor
        )

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianBg.copy(alpha = 0.8f))
                .border(1.dp, PanelBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Live Monitor (Auto-probe every 4s)",
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = liveMonitorEnabled,
                onCheckedChange = onToggleLiveMonitor,
                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = JarvisCyan),
                modifier = Modifier.testTag("mt5_live_monitor_switch")
            )
            IconButton(
                onClick = onRefreshProbe,
                modifier = Modifier.testTag("mt5_refresh_probe_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Re-probe socket now", tint = JarvisCyan)
            }
        }
    }
}

@Composable
private fun SocketStageRow(title: String, passed: Boolean, detail: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (passed) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
            contentDescription = "$title ${if (passed) "passed" else "pending"}",
            tint = if (passed) ProfitBright else TextMuted,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = if (passed) TextPrimary else TextSecondary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = if (passed) JarvisCyan else TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun Mt5ServerEndpointAndCredentialsCard(
    environment: TradingEnvironment,
    profile: AccountProfile?,
    scheme: String,
    onSchemeChange: (String) -> Unit,
    host: String,
    onHostChange: (String) -> Unit,
    hostError: String?,
    port: String,
    onPortChange: (String) -> Unit,
    portError: String?,
    resolvedPreview: String?,
    broker: String,
    onBrokerChange: (String) -> Unit,
    tradeServer: String,
    onTradeServerChange: (String) -> Unit,
    login: String,
    onLoginChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    showPassword: Boolean,
    onToggleShowPassword: () -> Unit,
    bearerToken: String,
    onBearerTokenChange: (String) -> Unit,
    showToken: Boolean,
    onToggleShowToken: () -> Unit,
    accountType: String,
    onAccountTypeChange: (String) -> Unit,
    currency: String,
    onCurrencyChange: (String) -> Unit,
    displayCurrency: String,
    onDisplayCurrencyChange: (String) -> Unit,
    onProbeOnly: () -> Unit,
    onSaveAndTest: () -> Unit,
    onVerifyAccount: () -> Unit
) {
    JarvisPanelCard(
        borderColor = CyanBorderGlow.copy(alpha = 0.55f),
        modifier = Modifier.testTag("mt5_server_form_card")
    ) {
        PanelHeader(
            title = "MT5 Server Host, Port & Credentials",
            accent = JarvisCyan,
            trailing = {
                Icon(Icons.Filled.Dns, contentDescription = "MT5 Server Configuration", tint = JarvisCyan, modifier = Modifier.size(18.dp))
            }
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "All passwords and bearer tokens are encrypted at rest with Android Keystore and never logged.",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(10.dp))

        // Protocol Switcher (HTTP / HTTPS)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("http" to "HTTP (Tailscale/LAN)", "https" to "HTTPS (TLS)").forEach { (proto, label) ->
                val selected = scheme.equals(proto, ignoreCase = true)
                OutlinedButton(
                    onClick = { onSchemeChange(proto) },
                    border = BorderStroke(1.dp, if (selected) JarvisCyan else PanelBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selected) DeepBlueTint else ObsidianBg
                    ),
                    modifier = Modifier.weight(1f).testTag("mt5_scheme_${proto}_button")
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) JarvisCyan else TextSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = onHostChange,
                label = { Text("Host / IP / Tailscale DNS") },
                placeholder = { Text("zelha.tail566570.ts.net") },
                isError = hostError != null,
                supportingText = hostError?.let { msg -> { Text(msg, color = LossCrimson) } },
                singleLine = true,
                colors = mt5FieldColors(),
                modifier = Modifier.weight(1.7f).testTag("mt5_host_input")
            )
            OutlinedTextField(
                value = port,
                onValueChange = onPortChange,
                label = { Text("Port") },
                placeholder = { Text("8000") },
                isError = portError != null,
                supportingText = portError?.let { msg -> { Text(msg, color = LossCrimson) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = mt5FieldColors(),
                modifier = Modifier.weight(0.8f).testTag("mt5_port_input")
            )
        }

        if (resolvedPreview != null) {
            Spacer(Modifier.height(2.dp))
            KeyValueRow("Resolved Socket URL", resolvedPreview, ElectricBlue)
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = PanelBorder.copy(alpha = 0.55f))
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = broker,
            onValueChange = onBrokerChange,
            label = { Text("Broker Name") },
            singleLine = true,
            colors = mt5FieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("mt5_broker_input")
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = tradeServer,
            onValueChange = onTradeServerChange,
            label = { Text("MT5 Trade Server (e.g. Deriv-Demo)") },
            singleLine = true,
            colors = mt5FieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("mt5_trade_server_input")
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = login,
            onValueChange = onLoginChange,
            label = { Text("MT5 Account Login Number") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = mt5FieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("mt5_login_input")
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = password,
            onValueChange = onPasswordChange,
            label = {
                Text(
                    if (profile?.hasStoredPassword == true) "MT5 Password (Encrypted — enter to rotate)"
                    else "MT5 Investor / Trade Password"
                )
            },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = onToggleShowPassword) {
                    Icon(
                        imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = "Toggle password visibility",
                        tint = JarvisCyan
                    )
                }
            },
            colors = mt5FieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("mt5_password_input")
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = bearerToken,
            onValueChange = onBearerTokenChange,
            label = {
                Text(
                    if (profile?.hasStoredApiToken == true) "Bridge Bearer Token (Encrypted — enter to rotate)"
                    else "Bridge Bearer Token"
                )
            },
            singleLine = true,
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = onToggleShowToken) {
                    Icon(
                        imageVector = if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = "Toggle bearer token visibility",
                        tint = JarvisCyan
                    )
                }
            },
            colors = mt5FieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("mt5_bearer_token_input")
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = accountType,
            onValueChange = onAccountTypeChange,
            label = { Text("Account Type (e.g. Demo Cent Hedging)") },
            singleLine = true,
            colors = mt5FieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = currency,
                onValueChange = onCurrencyChange,
                label = { Text("Acct Currency") },
                singleLine = true,
                colors = mt5FieldColors(),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = displayCurrency,
                onValueChange = onDisplayCurrencyChange,
                label = { Text("Display Currency") },
                singleLine = true,
                colors = mt5FieldColors(),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onSaveAndTest,
            colors = ButtonDefaults.buttonColors(containerColor = ProfitEmerald, contentColor = ObsidianBg),
            modifier = Modifier.fillMaxWidth().testTag("mt5_save_and_test_button")
        ) {
            Icon(Icons.Filled.Save, contentDescription = "Save and authenticate", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Save & Test Socket Auth (${environment.name})", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onProbeOnly,
                border = BorderStroke(1.dp, JarvisCyan),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).testTag("mt5_probe_socket_button")
            ) {
                Icon(Icons.Filled.NetworkCheck, contentDescription = "Probe socket", tint = JarvisCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Probe Socket", color = JarvisCyan, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onVerifyAccount,
                border = BorderStroke(1.dp, ElectricBlue),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).testTag("mt5_verify_account_button")
            ) {
                Icon(Icons.Filled.VerifiedUser, contentDescription = "Verify account", tint = ElectricBlue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Verify Account", color = ElectricBlue, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun mt5FieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = JarvisCyan,
    unfocusedBorderColor = PanelBorder,
    focusedLabelColor = JarvisCyan,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = JarvisCyan,
    errorBorderColor = LossCrimson,
    errorLabelColor = LossCrimson
)
