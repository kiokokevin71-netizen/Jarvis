package com.example.ui.components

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
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.TradingEnvironment
import com.example.ui.JarvisUiState
import com.example.ui.theme.CyanBorderGlow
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

/**
 * Prominent master 'JARVIS Auto-Pilot' switch card for arming or disarming
 * autonomous basket execution and risk protection routines instantly.
 * Toggling ON runs the full safety preflight & authorization flow;
 * toggling OFF immediately disarms new entries while keeping open-basket protection active.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JarvisAutoPilotCard(
    uiState: JarvisUiState,
    isArmed: Boolean,
    onToggleAutoPilot: (Boolean) -> Unit,
    onClearFault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val runtime = uiState.runtime
    val hasFault = runtime.activeFaultMessage != null
    val env = runtime.activeEnvironment
    val basket = uiState.activeBasket

    val accent = when {
        hasFault -> LossCrimson
        isArmed && env == TradingEnvironment.LIVE -> LiveOrange
        isArmed -> ProfitBright
        runtime.autoExecutionEnabled -> GoldAmber
        else -> CyanBorderGlow
    }

    val transition = rememberInfiniteTransition(label = "autopilot_beacon")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beacon_alpha"
    )

    val statusText = when {
        hasFault -> "FAULT HALT"
        isArmed -> "AUTO-PILOT ON"
        runtime.autoExecutionEnabled -> "AWAITING ARM"
        else -> "DISARMED"
    }

    val subtitle = when {
        hasFault -> runtime.activeFaultMessage ?: "Resolve fault condition before re-arming Auto-Pilot."
        isArmed -> "Autonomous ${env.name} basket execution & live risk protection routines are armed."
        basket != null -> "New entries disarmed. Open basket ${basket.basketId} remains actively protected."
        else -> "Toggle ON to run safety verification & arm autonomous basket execution and risk protection."
    }

    JarvisPanelCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("jarvis_autopilot_card"),
        borderColor = accent.copy(alpha = if (isArmed || hasFault) 0.8f else 0.52f),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(accent.copy(alpha = 0.28f), ObsidianBg)
                        )
                    )
                    .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PowerSettingsNew,
                    contentDescription = "JARVIS Auto-Pilot master control",
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .alpha(if (isArmed) pulseAlpha else 1f)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = "JARVIS Auto-Pilot",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = if (hasFault) LossCrimson else TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = isArmed,
                onCheckedChange = onToggleAutoPilot,
                enabled = !hasFault,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianBg,
                    checkedTrackColor = if (env == TradingEnvironment.LIVE) LiveOrange else ProfitBright,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = ObsidianBg,
                    uncheckedBorderColor = PanelBorder
                ),
                modifier = Modifier.testTag("jarvis_autopilot_switch")
            )
        }

        Spacer(Modifier.height(8.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusPill(text = statusText, color = accent)
            StatusPill(
                text = "Exec: ${if (isArmed && runtime.autoExecutionEnabled) "AUTO" else "MANUAL"}",
                color = if (isArmed && runtime.autoExecutionEnabled) ProfitEmerald else GoldAmber
            )
            StatusPill(
                text = "Risk Shield: ${if (hasFault) "HALT" else "ACTIVE"}",
                color = if (hasFault) LossCrimson else JarvisCyan
            )
            StatusPill(
                text = "Trail: ${if (basket?.trailingActivated == true) "LOCKED" else "ARMED"}",
                color = if (basket?.trailingActivated == true) ProfitBright else TextMuted
            )
            StatusPill(
                text = env.name,
                color = if (env == TradingEnvironment.LIVE) LiveOrange else ProfitEmerald
            )
            if (hasFault) {
                OutlinedButton(
                    onClick = onClearFault,
                    border = BorderStroke(1.dp, JarvisCyan),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("autopilot_clear_fault_button")
                ) {
                    Icon(Icons.Filled.Security, contentDescription = "Reset fault", tint = JarvisCyan, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset Fault", style = MaterialTheme.typography.labelSmall, color = JarvisCyan, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Compact master Auto-Pilot strip tailored for the extendable top-right menu bar.
 */
@Composable
fun JarvisAutoPilotMenuStrip(
    uiState: JarvisUiState,
    isArmed: Boolean,
    onToggleAutoPilot: (Boolean) -> Unit,
    onClearFault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val runtime = uiState.runtime
    val hasFault = runtime.activeFaultMessage != null
    val env = runtime.activeEnvironment
    val accent = when {
        hasFault -> LossCrimson
        isArmed && env == TradingEnvironment.LIVE -> LiveOrange
        isArmed -> ProfitBright
        runtime.autoExecutionEnabled -> GoldAmber
        else -> CyanBorderGlow
    }
    val stateLabel = when {
        hasFault -> "FAULT HALT"
        isArmed -> "ON • ${env.name}"
        runtime.autoExecutionEnabled -> "AWAITING ARM"
        else -> "DISARMED"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(ObsidianBg.copy(alpha = 0.86f))
            .border(1.dp, accent.copy(alpha = if (isArmed || hasFault) 0.78f else 0.48f), RoundedCornerShape(11.dp))
            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
            .testTag("jarvis_autopilot_card"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.PowerSettingsNew,
                contentDescription = "JARVIS Auto-Pilot",
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto-Pilot",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Switch(
                checked = isArmed,
                onCheckedChange = onToggleAutoPilot,
                enabled = !hasFault,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianBg,
                    checkedTrackColor = if (env == TradingEnvironment.LIVE) LiveOrange else ProfitBright,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = ObsidianBg,
                    uncheckedBorderColor = PanelBorder
                ),
                modifier = Modifier.testTag("jarvis_autopilot_switch")
            )
        }
        if (hasFault) {
            OutlinedButton(
                onClick = onClearFault,
                border = BorderStroke(1.dp, JarvisCyan),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("autopilot_clear_fault_button")
            ) {
                Icon(Icons.Filled.Security, contentDescription = "Reset fault", tint = JarvisCyan, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset Fault", style = MaterialTheme.typography.labelSmall, color = JarvisCyan, fontWeight = FontWeight.Bold)
            }
        }
    }
}
