package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.model.VoiceSettings
import com.example.ui.JarvisUiState
import com.example.ui.components.JarvisPanelCard
import com.example.ui.components.PanelHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JarvisCyan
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAssistantTab(
    uiState: JarvisUiState,
    onUpdateVoiceSettings: (VoiceSettings) -> Unit,
    onTestGreeting: () -> Unit,
    onSpeakDailyBriefing: () -> Unit
) {
    val settings = uiState.voiceSettings
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .testTag("voice_assistant_lazy_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                        Text("Greet Kevin", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onSpeakDailyBriefing,
                        border = BorderStroke(1.dp, GoldAmber),
                        modifier = Modifier.weight(1f).testTag("speak_daily_briefing_button")
                    ) {
                        Icon(Icons.Filled.Summarize, contentDescription = "Speak daily briefing", tint = GoldAmber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("23:00 Recap", color = GoldAmber, fontWeight = FontWeight.Bold)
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
private fun VoiceToggleRow(
    label: String,
    checked: Boolean,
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
            )
        )
    }
}
