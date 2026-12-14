package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.core.model.TradingEnvironment
import com.example.ui.JarvisUiState
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.LiveOrange
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun JarvisAlertBanners(
    uiState: JarvisUiState,
    onDismissFeedback: () -> Unit,
    onConfirmCurrency: (String) -> Unit,
    onClearFault: () -> Unit
) {
    val runtime = uiState.runtime

    if (!runtime.currencyConfirmedForActiveSession && runtime.accountRuntime != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(GoldAmber.copy(alpha = 0.16f))
                .border(1.dp, GoldAmber)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Account currency (${runtime.accountRuntime.currency}) differs from risk currency (${uiState.riskConfig.confirmedCurrency}). Confirm intended monetary risk.",
                style = MaterialTheme.typography.labelSmall,
                color = GoldAmber,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { onConfirmCurrency(runtime.accountRuntime.currency) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GoldAmber, contentColor = ObsidianBg)
            ) {
                Text("Confirm ${runtime.accountRuntime.currency}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }

    runtime.activeFaultMessage?.let { fault ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LossCrimson.copy(alpha = 0.22f))
                .border(1.dp, LossCrimson)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "FAULT LOCK: $fault",
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onClearFault,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("Reconcile", style = MaterialTheme.typography.labelSmall, color = JarvisCyan)
            }
        }
    }

    uiState.feedbackBanner?.let { msg ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(CharcoalSurface)
                .border(1.dp, JarvisCyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onDismissFeedback,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("Dismiss", style = MaterialTheme.typography.labelSmall, color = JarvisCyan)
            }
        }
    }
}

@Composable
fun ExecutionAuthorizationDialog(
    uiState: JarvisUiState,
    onDismiss: () -> Unit,
    onConfirm: (TradingEnvironment, String) -> Unit
) {
    val preflight = uiState.pendingAuthorizationPreflight ?: return
    val isLive = preflight.environment == TradingEnvironment.LIVE
    var typed by remember(preflight.preparedAtMs) { mutableStateOf("") }
    val accent = if (isLive) LiveOrange else ProfitEmerald
    val canConfirm = preflight.passed && (!isLive || typed.trim() == "ENABLE LIVE TRADING")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalSurface,
        title = {
            Text(
                text = if (isLive) "Authorize LIVE Auto Execution" else "Authorize DEMO Auto Execution",
                color = accent,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Review verified account identity, reconciled positions, and risk limits before activating autonomous execution:",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                KeyValueRow("Target Environment", preflight.environment.name, accent)
                KeyValueRow("Verified Login", preflight.verifiedIdentity?.login ?: "Unverified")
                KeyValueRow("Broker / Server", preflight.verifiedIdentity?.let { "${it.broker} / ${it.server}" } ?: "Unverified")
                KeyValueRow("Account Mode", if (preflight.runtimeInfo?.isRealAccount == true) "REAL (Live)" else "DEMO")
                KeyValueRow("Reconciled Positions", "${preflight.reconciledOpenPositionsCount} open / ${preflight.reconciledPendingOrdersCount} pending")
                Spacer(Modifier.height(4.dp))
                preflight.steps.forEach { step ->
                    GateBadgeRow(step.criterion, step.passed, step.detail)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Execution Risk Summary: ${preflight.riskSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldAmber
                )
                if (!preflight.passed) {
                    Text(
                        text = "Blocked: ${preflight.summaryMessage}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LossCrimson,
                        fontWeight = FontWeight.Bold
                    )
                } else if (isLive) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        label = { Text("Type ENABLE LIVE TRADING to confirm") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LiveOrange,
                            unfocusedBorderColor = PanelBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("enable_live_trading_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(preflight.environment, typed) },
                enabled = canConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianBg),
                modifier = Modifier.testTag(
                    if (isLive) "confirm_enable_live_button" else "confirm_enable_demo_button"
                )
            ) {
                Text(
                    text = if (isLive) "ACTIVATE LIVE" else "ACTIVATE DEMO",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@Composable
fun EnvironmentSwitchDialog(
    target: TradingEnvironment?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    if (target == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalSurface,
        title = {
            Text("Switch to ${target.name} Environment?", color = if (target == TradingEnvironment.LIVE) LiveOrange else ProfitEmerald)
        },
        text = {
            Text(
                text = "JARVIS will load independent ${target.name} credentials, reconnect to MT5, verify the account matches ${target.name}, and keep the trading engine DISARMED.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (target == TradingEnvironment.LIVE) LiveOrange else ProfitEmerald,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier.testTag("confirm_env_switch_button")
            ) {
                Text("Verify & Switch", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@Composable
fun EmergencyCloseDialog(
    visible: Boolean,
    activeCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    if (!visible) return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalSurface,
        title = { Text("Emergency Close-All Confirmation", color = LossCrimson, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                text = "Close all $activeCount open position(s) immediately at market price, verify zero residual exposure, and disarm the trading engine?",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = LossCrimson, contentColor = TextPrimary),
                modifier = Modifier.testTag("confirm_emergency_close_button")
            ) {
                Text("CLOSE ALL NOW", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
