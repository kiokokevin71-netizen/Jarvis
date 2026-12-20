package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.AlertEventKind
import com.example.core.model.AlertFeedbackSettings
import com.example.core.model.AlertTonePreset
import com.example.core.model.HapticPatternPreset
import com.example.core.model.VoiceSettings
import com.example.ui.JarvisUiState
import com.example.ui.components.JarvisPanelCard
import com.example.ui.components.PanelHeader
import com.example.ui.components.StatusPill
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
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAssistantTab(
    uiState: JarvisUiState,
    onUpdateVoiceSettings: (VoiceSettings) -> Unit,
    onUpdateAlertSettings: (AlertFeedbackSettings) -> Unit,
    onTestAlertFeedback: (AlertEventKind) -> Unit,
    onTestGreeting: () -> Unit,
    onSpeakDailyBriefing: () -> Unit
) {
    val settings = uiState.voiceSettings
    val alertSettings = uiState.alertSettings
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .testTag("voice_assistant_lazy_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Customizable Audio Alerts & Haptic Feedback Master Card
        item {
            JarvisPanelCard(
                modifier = Modifier.testTag("alerts_haptics_master_card"),
                borderColor = if (alertSettings.audioAlertsEnabled || alertSettings.hapticFeedbackEnabled) GoldAmber else PanelBorder
            ) {
                PanelHeader(
                    title = "Audio Alerts & Haptic Feedback",
                    accent = GoldAmber,
                    trailing = {
                        StatusPill(
                            text = when {
                                alertSettings.audioAlertsEnabled && alertSettings.hapticFeedbackEnabled -> "AUDIO + HAPTIC"
                                alertSettings.audioAlertsEnabled -> "AUDIO ONLY"
                                alertSettings.hapticFeedbackEnabled -> "HAPTIC ONLY"
                                else -> "SILENCED"
                            },
                            color = if (alertSettings.audioAlertsEnabled || alertSettings.hapticFeedbackEnabled) ProfitEmerald else GoldAmber
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Configure distinct tactile tones and haptic vibration patterns for Basket Take-Profit hits, Margin warnings, and Emergency Disarm triggers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(10.dp))

                AlertToggleRow(
                    icon = Icons.Filled.NotificationsActive,
                    label = "Audio Tone Alerts",
                    checked = alertSettings.audioAlertsEnabled,
                    accent = GoldAmber,
                    modifier = Modifier.testTag("audio_alerts_switch"),
                    onCheckedChange = { onUpdateAlertSettings(alertSettings.copy(audioAlertsEnabled = it)) }
                )
                AlertToggleRow(
                    icon = Icons.Filled.Vibration,
                    label = "Haptic Vibration Feedback",
                    checked = alertSettings.hapticFeedbackEnabled,
                    accent = JarvisCyan,
                    modifier = Modifier.testTag("haptic_feedback_switch"),
                    onCheckedChange = { onUpdateAlertSettings(alertSettings.copy(hapticFeedbackEnabled = it)) }
                )
                VoiceToggleRow(
                    label = "Respect System Silent / Vibrate Mode",
                    checked = alertSettings.respectSystemSilentMode,
                    modifier = Modifier.testTag("respect_silent_switch")
                ) {
                    onUpdateAlertSettings(alertSettings.copy(respectSystemSilentMode = it))
                }
                VoiceToggleRow(
                    label = "Override Silent Mode for Margin & Disarm",
                    checked = alertSettings.overrideSilentForCritical,
                    modifier = Modifier.testTag("override_critical_silent_switch")
                ) {
                    onUpdateAlertSettings(alertSettings.copy(overrideSilentForCritical = it))
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Alert Tone Volume: ${alertSettings.alertVolumePct}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary
                )
                Slider(
                    value = alertSettings.alertVolumePct.toFloat(),
                    onValueChange = {
                        onUpdateAlertSettings(alertSettings.copy(alertVolumePct = it.roundToInt().coerceIn(10, 100)))
                    },
                    valueRange = 10f..100f,
                    colors = SliderDefaults.colors(thumbColor = GoldAmber, activeTrackColor = GoldAmber)
                )

                Text(
                    text = "Haptic Intensity: ${alertSettings.hapticIntensityPct}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary
                )
                Slider(
                    value = alertSettings.hapticIntensityPct.toFloat(),
                    onValueChange = {
                        onUpdateAlertSettings(alertSettings.copy(hapticIntensityPct = it.roundToInt().coerceIn(20, 100)))
                    },
                    valueRange = 20f..100f,
                    colors = SliderDefaults.colors(thumbColor = JarvisCyan, activeTrackColor = JarvisCyan)
                )
            }
        }

        // Per-Event Tone & Haptic Customization Card
        item {
            JarvisPanelCard(modifier = Modifier.testTag("alert_rules_card")) {
                PanelHeader(title = "Critical Trading Event Profiles", accent = JarvisCyan)
                Spacer(Modifier.height(8.dp))

                AlertEventRuleSection(
                    title = "Basket Take-Profit Hit",
                    subtitle = "Trailing floor win or Adaptive TP profit close",
                    accent = ProfitEmerald,
                    enabled = alertSettings.alertTakeProfitHit,
                    selectedTone = alertSettings.takeProfitTone,
                    selectedHaptic = alertSettings.takeProfitHaptic,
                    switchTestTag = "alert_tp_switch",
                    testButtonTestTag = "test_alert_take_profit_button",
                    onToggleEnabled = { onUpdateAlertSettings(alertSettings.copy(alertTakeProfitHit = it)) },
                    onSelectTone = { onUpdateAlertSettings(alertSettings.copy(takeProfitTone = it)) },
                    onSelectHaptic = { onUpdateAlertSettings(alertSettings.copy(takeProfitHaptic = it)) },
                    onTest = { onTestAlertFeedback(AlertEventKind.BASKET_TAKE_PROFIT) }
                )

                HorizontalDivider(color = PanelBorder, modifier = Modifier.padding(vertical = 10.dp))

                AlertEventRuleSection(
                    title = "Margin & Drawdown Warning",
                    subtitle = "Low margin level, free margin drop, or equity floor risk",
                    accent = LiveOrange,
                    enabled = alertSettings.alertMarginWarning,
                    selectedTone = alertSettings.marginWarningTone,
                    selectedHaptic = alertSettings.marginWarningHaptic,
                    switchTestTag = "alert_margin_switch",
                    testButtonTestTag = "test_alert_margin_button",
                    onToggleEnabled = { onUpdateAlertSettings(alertSettings.copy(alertMarginWarning = it)) },
                    onSelectTone = { onUpdateAlertSettings(alertSettings.copy(marginWarningTone = it)) },
                    onSelectHaptic = { onUpdateAlertSettings(alertSettings.copy(marginWarningHaptic = it)) },
                    onTest = { onTestAlertFeedback(AlertEventKind.MARGIN_WARNING) }
                )

                HorizontalDivider(color = PanelBorder, modifier = Modifier.padding(vertical = 10.dp))

                AlertEventRuleSection(
                    title = "Emergency Disarm & Stop Trigger",
                    subtitle = "Panic kill-switch, fault halt, identity mismatch, or SL",
                    accent = LossCrimson,
                    enabled = alertSettings.alertEmergencyDisarm,
                    selectedTone = alertSettings.emergencyDisarmTone,
                    selectedHaptic = alertSettings.emergencyDisarmHaptic,
                    switchTestTag = "alert_disarm_switch",
                    testButtonTestTag = "test_alert_disarm_button",
                    onToggleEnabled = { onUpdateAlertSettings(alertSettings.copy(alertEmergencyDisarm = it)) },
                    onSelectTone = { onUpdateAlertSettings(alertSettings.copy(emergencyDisarmTone = it)) },
                    onSelectHaptic = { onUpdateAlertSettings(alertSettings.copy(emergencyDisarmHaptic = it)) },
                    onTest = { onTestAlertFeedback(AlertEventKind.EMERGENCY_DISARM) }
                )

                HorizontalDivider(color = PanelBorder, modifier = Modifier.padding(vertical = 10.dp))

                AlertEventRuleSection(
                    title = "Execution & Trailing Floor Lock",
                    subtitle = "Basket opened or trailing floor locked into profit",
                    accent = ElectricBlue,
                    enabled = alertSettings.alertTrailingAndExecution,
                    selectedTone = alertSettings.executionTone,
                    selectedHaptic = alertSettings.executionHaptic,
                    switchTestTag = "alert_execution_switch",
                    testButtonTestTag = "test_alert_execution_button",
                    onToggleEnabled = { onUpdateAlertSettings(alertSettings.copy(alertTrailingAndExecution = it)) },
                    onSelectTone = { onUpdateAlertSettings(alertSettings.copy(executionTone = it)) },
                    onSelectHaptic = { onUpdateAlertSettings(alertSettings.copy(executionHaptic = it)) },
                    onTest = { onTestAlertFeedback(AlertEventKind.EXECUTION_OPENED) }
                )
            }
        }

        // JARVIS Voice Assistant Card
        item {
            JarvisPanelCard(borderColor = if (settings.muted) GoldAmber else JarvisCyan) {
                PanelHeader(
                    title = "JARVIS Voice Assistant (Operator: Kevin)",
                    accent = if (settings.muted) GoldAmber else JarvisCyan,
                    trailing = {
                        StatusPill(
                            text = if (settings.muted) "MUTED" else "ACTIVE TTS",
                            color = if (settings.muted) GoldAmber else ProfitEmerald
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "JARVIS announces session briefings, confirmed Gold setups, basket executions, outcomes, critical safety warnings, and 23:00 daily recaps via Android TextToSpeech. Voice operations are isolated so TTS unavailability never interrupts trading.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (settings.muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                            contentDescription = "Voice mute state",
                            tint = if (settings.muted) GoldAmber else ProfitEmerald
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (settings.muted) "Voice Output Muted" else "Voice Output Enabled",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = !settings.muted,
                        onCheckedChange = { enabled -> onUpdateVoiceSettings(settings.copy(muted = !enabled)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBg,
                            checkedTrackColor = ProfitEmerald
                        ),
                        modifier = Modifier.testTag("voice_mute_switch")
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onTestGreeting,
                        colors = ButtonDefaults.buttonColors(containerColor = JarvisCyan, contentColor = ObsidianBg),
                        modifier = Modifier.weight(1f).testTag("test_voice_greeting_button")
                    ) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = "Test greeting", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Greet Kevin", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onSpeakDailyBriefing,
                        border = BorderStroke(1.dp, GoldAmber),
                        modifier = Modifier.weight(1f).testTag("speak_daily_briefing_button")
                    ) {
                        Icon(Icons.Filled.Summarize, contentDescription = "Speak daily briefing", tint = GoldAmber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("23:00 Recap", color = GoldAmber, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        item {
            JarvisPanelCard {
                PanelHeader(title = "Speech Calibration & Event Filters")
                Spacer(Modifier.height(8.dp))

                Text("Speech Rate: ${"%.2f".format(settings.speechRate)}x", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                Slider(
                    value = settings.speechRate,
                    onValueChange = { onUpdateVoiceSettings(settings.copy(speechRate = it)) },
                    valueRange = 0.6f..1.6f,
                    colors = SliderDefaults.colors(thumbColor = JarvisCyan, activeTrackColor = JarvisCyan)
                )

                Text("Pitch: ${"%.2f".format(settings.pitch)}x", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                Slider(
                    value = settings.pitch,
                    onValueChange = { onUpdateVoiceSettings(settings.copy(pitch = it)) },
                    valueRange = 0.7f..1.3f,
                    colors = SliderDefaults.colors(thumbColor = JarvisCyan, activeTrackColor = JarvisCyan)
                )

                Text("Volume: ${(settings.volume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                Slider(
                    value = settings.volume,
                    onValueChange = { onUpdateVoiceSettings(settings.copy(volume = it)) },
                    valueRange = 0.1f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = ProfitEmerald, activeTrackColor = ProfitEmerald)
                )

                Spacer(Modifier.height(8.dp))
                VoiceToggleRow("Session Opening Briefing", settings.announceSessionOpen) {
                    onUpdateVoiceSettings(settings.copy(announceSessionOpen = it))
                }
                VoiceToggleRow("Opportunity Confirmed Alerts", settings.announceOpportunity) {
                    onUpdateVoiceSettings(settings.copy(announceOpportunity = it))
                }
                VoiceToggleRow("Execution Verified Alerts", settings.announceExecution) {
                    onUpdateVoiceSettings(settings.copy(announceExecution = it))
                }
                VoiceToggleRow("Basket Closure Results (W/L/BE)", settings.announceClosures) {
                    onUpdateVoiceSettings(settings.copy(announceClosures = it))
                }
                VoiceToggleRow("Critical Safety & Recovery Alerts", settings.announceCriticalAlerts) {
                    onUpdateVoiceSettings(settings.copy(announceCriticalAlerts = it))
                }
                VoiceToggleRow("23:00 Daily Recap Summary", settings.announceDailyReport) {
                    onUpdateVoiceSettings(settings.copy(announceDailyReport = it))
                }
            }
        }

        // Recent Alert & Haptic Trigger Log
        item {
            PanelHeader(title = "Alert & Haptic Trigger History", accent = GoldAmber)
        }

        if (uiState.alertDispatchEvents.isEmpty()) {
            item {
                JarvisPanelCard {
                    Text(
                        text = "No tone or haptic alerts dispatched yet. Tap Test on any event rule above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        } else {
            items(uiState.alertDispatchEvents.take(15), key = { "alert_${it.id}_${it.timestampMs}" }) { alert ->
                val accent = when (alert.eventKind) {
                    AlertEventKind.BASKET_TAKE_PROFIT -> ProfitEmerald
                    AlertEventKind.MARGIN_WARNING -> LiveOrange
                    AlertEventKind.EMERGENCY_DISARM, AlertEventKind.BASKET_STOP_LOSS -> LossCrimson
                    AlertEventKind.TRAILING_FLOOR_LOCKED, AlertEventKind.EXECUTION_OPENED -> JarvisCyan
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianBg)
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            StatusPill(text = alert.eventKind.label, color = accent)
                            Text(
                                text = fmt.format(Date(alert.timestampMs)),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(alert.summary, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        Text(
                            text = "Audio: ${if (alert.audioPlayed) alert.tonePreset.label else "Muted/Skipped"} • Haptic: ${if (alert.hapticTriggered) alert.hapticPreset.label else "Off"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        item {
            PanelHeader(title = "Spoken Announcement History", accent = JarvisCyan)
        }

        if (uiState.voiceEvents.isEmpty()) {
            item {
                JarvisPanelCard {
                    Text("No voice announcements recorded yet. Tap 'Greet Kevin' to test.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        } else {
            items(uiState.voiceEvents, key = { "${it.id}_${it.timestampMs}" }) { evt ->
                val accent = if (evt.eventType.isCritical) LossCrimson else JarvisCyan
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianBg)
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Campaign, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            StatusPill(text = evt.eventType.label, color = accent)
                            Text(
                                text = "${fmt.format(Date(evt.timestampMs))} • ${if (evt.deliveredViaTts) "TTS Spoken" else "Logged"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(evt.spokenText, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    checked: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(icon, contentDescription = label, tint = if (checked) accent else TextMuted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = accent
            ),
            modifier = modifier
        )
    }
}

@Composable
private fun AlertEventRuleSection(
    title: String,
    subtitle: String,
    accent: Color,
    enabled: Boolean,
    selectedTone: AlertTonePreset,
    selectedHaptic: HapticPatternPreset,
    switchTestTag: String,
    testButtonTestTag: String,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectTone: (AlertTonePreset) -> Unit,
    onSelectHaptic: (HapticPatternPreset) -> Unit,
    onTest: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = accent, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onTest,
                border = BorderStroke(1.dp, accent),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(testButtonTestTag)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Test $title alert", tint = accent, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(3.dp))
                Text("Test", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
            Switch(
                checked = enabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = accent),
                modifier = Modifier.testTag(switchTestTag)
            )
        }

        if (enabled) {
            Text("Audio Tone Preset", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AlertTonePreset.entries.forEach { preset ->
                    PresetChip(
                        label = preset.label,
                        selected = selectedTone == preset,
                        accent = accent,
                        onClick = { onSelectTone(preset) }
                    )
                }
            }

            Text("Haptic Vibration Pattern", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HapticPatternPreset.entries.forEach { pattern ->
                    PresetChip(
                        label = pattern.label,
                        selected = selectedHaptic == pattern,
                        accent = JarvisCyan,
                        onClick = { onSelectHaptic(pattern) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        color = if (selected) DeepBlueTint else ObsidianBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (selected) accent else PanelBorder)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accent else TextSecondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun VoiceToggleRow(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = JarvisCyan
            ),
            modifier = modifier
        )
    }
}
