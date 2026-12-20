package com.example.alerts

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.core.model.AlertDispatchRecord
import com.example.core.model.AlertEventKind
import com.example.core.model.AlertFeedbackSettings
import com.example.core.model.AlertTonePreset
import com.example.core.model.HapticPatternPreset
import com.example.core.model.LogCategory
import com.example.core.model.LogLevel
import com.example.persistence.JarvisRepository
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

interface AudioCuePlayer {
    fun playTone(
        preset: AlertTonePreset,
        volumePct: Int,
        respectSystemSilentMode: Boolean,
        criticalOverride: Boolean
    ): Boolean

    fun shutdown()
}

interface HapticFeedbackPlayer {
    fun vibrate(
        preset: HapticPatternPreset,
        intensityPct: Int,
        isCritical: Boolean
    ): Boolean
}

class AndroidAudioCuePlayer(context: Context) : AudioCuePlayer {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()

    override fun playTone(
        preset: AlertTonePreset,
        volumePct: Int,
        respectSystemSilentMode: Boolean,
        criticalOverride: Boolean
    ): Boolean {
        if (preset == AlertTonePreset.SILENT || volumePct <= 0) return false
        val audioManager = runCatching {
            appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }.getOrNull()

        if (respectSystemSilentMode && !criticalOverride && audioManager != null) {
            if (audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                return false
            }
        }

        val clampedVol = volumePct.coerceIn(10, 100)
        val streamType = if (criticalOverride) AudioManager.STREAM_ALARM else AudioManager.STREAM_NOTIFICATION

        return runCatching {
            executor.execute {
                playSequenceSync(preset, clampedVol, streamType)
            }
            true
        }.getOrDefault(false)
    }

    private fun playSequenceSync(preset: AlertTonePreset, volume: Int, streamType: Int) {
        var generator: ToneGenerator? = null
        try {
            generator = ToneGenerator(streamType, volume)
            when (preset) {
                AlertTonePreset.TACTICAL_CHIME -> {
                    generator.startTone(ToneGenerator.TONE_PROP_ACK, 150)
                    Thread.sleep(170)
                    generator.startTone(ToneGenerator.TONE_PROP_BEEP2, 220)
                    Thread.sleep(240)
                }
                AlertTonePreset.DOUBLE_PULSE -> {
                    generator.startTone(ToneGenerator.TONE_SUP_PIP, 140)
                    Thread.sleep(190)
                    generator.startTone(ToneGenerator.TONE_SUP_PIP, 180)
                    Thread.sleep(200)
                }
                AlertTonePreset.SONAR_PING -> {
                    generator.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
                    Thread.sleep(200)
                }
                AlertTonePreset.URGENT_SIREN -> {
                    repeat(3) {
                        generator.startTone(ToneGenerator.TONE_SUP_ERROR, 180)
                        Thread.sleep(230)
                    }
                }
                AlertTonePreset.SILENT -> Unit
            }
        } catch (_: Throwable) {
            // Gracefully ignore when device audio hardware or stream is unavailable
        } finally {
            runCatching { generator?.release() }
        }
    }

    override fun shutdown() {
        runCatching { executor.shutdownNow() }
    }
}

class AndroidHapticFeedbackPlayer(context: Context) : HapticFeedbackPlayer {
    private val appContext = context.applicationContext

    private fun resolveVibrator(): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    override fun vibrate(
        preset: HapticPatternPreset,
        intensityPct: Int,
        isCritical: Boolean
    ): Boolean {
        if (preset == HapticPatternPreset.OFF || intensityPct <= 0) return false
        val vibrator = resolveVibrator() ?: return false
        if (!runCatching { vibrator.hasVibrator() }.getOrDefault(false)) return false

        val timings = when (preset) {
            HapticPatternPreset.SOFT_PULSE -> longArrayOf(0L, 45L)
            HapticPatternPreset.DOUBLE_TAP -> longArrayOf(0L, 60L, 70L, 95L)
            HapticPatternPreset.TRIPLE_BURST -> longArrayOf(0L, 85L, 65L, 85L, 65L, 120L)
            HapticPatternPreset.CRITICAL_SOS -> longArrayOf(0L, 140L, 60L, 140L, 60L, 220L, 80L, 140L)
            HapticPatternPreset.OFF -> return false
        }

        val amp = (255 * intensityPct.coerceIn(20, 100) / 100).coerceIn(1, 255)
        val amplitudes = IntArray(timings.size) { index ->
            if (index % 2 == 1) amp else 0
        }

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(if (isCritical) VibrationAttributes.USAGE_ALARM else VibrationAttributes.USAGE_NOTIFICATION)
                        .build()
                    vibrator.vibrate(effect, attrs)
                } else {
                    vibrator.vibrate(effect)
                }
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
            true
        }.getOrDefault(false)
    }
}

class JarvisAlertDispatcher(
    private val repository: JarvisRepository,
    private val audioPlayer: AudioCuePlayer,
    private val hapticPlayer: HapticFeedbackPlayer,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val lastDispatchByKind = ConcurrentHashMap<AlertEventKind, Long>()

    suspend fun dispatch(
        eventKind: AlertEventKind,
        summary: String,
        bypassCooldown: Boolean = false
    ): AlertDispatchRecord? {
        val settings = repository.getAlertFeedbackSettingsSnapshot()
        if (!isEventEnabled(eventKind, settings)) return null

        val now = nowProvider()
        val cooldownMs = cooldownFor(eventKind)
        if (!bypassCooldown && cooldownMs > 0L) {
            val prev = lastDispatchByKind[eventKind]
            if (prev != null && now - prev < cooldownMs) {
                return null
            }
        }

        val tonePreset = resolveTonePreset(eventKind, settings)
        val hapticPreset = resolveHapticPreset(eventKind, settings)
        val criticalOverride = eventKind.isCritical && settings.overrideSilentForCritical

        val audioPlayed = if (settings.audioAlertsEnabled && tonePreset != AlertTonePreset.SILENT) {
            runCatching {
                audioPlayer.playTone(
                    preset = tonePreset,
                    volumePct = settings.alertVolumePct,
                    respectSystemSilentMode = settings.respectSystemSilentMode,
                    criticalOverride = criticalOverride
                )
            }.getOrDefault(false)
        } else {
            false
        }

        val hapticTriggered = if (settings.hapticFeedbackEnabled && hapticPreset != HapticPatternPreset.OFF) {
            runCatching {
                hapticPlayer.vibrate(
                    preset = hapticPreset,
                    intensityPct = settings.hapticIntensityPct,
                    isCritical = eventKind.isCritical
                )
            }.getOrDefault(false)
        } else {
            false
        }

        lastDispatchByKind[eventKind] = now

        val record = AlertDispatchRecord(
            timestampMs = now,
            eventKind = eventKind,
            summary = summary,
            audioPlayed = audioPlayed,
            hapticTriggered = hapticTriggered,
            tonePreset = tonePreset,
            hapticPreset = hapticPreset
        )

        runCatching {
            repository.recordAlertDispatchEvent(record)
            repository.logEvent(
                category = if (eventKind.isCritical) LogCategory.RISK else LogCategory.SYSTEM,
                level = if (eventKind == AlertEventKind.EMERGENCY_DISARM || eventKind == AlertEventKind.MARGIN_WARNING) LogLevel.WARNING else LogLevel.INFO,
                message = "Alert [${eventKind.label}] (Audio=${if (audioPlayed) tonePreset.label else "Off"}, Haptic=${if (hapticTriggered) hapticPreset.label else "Off"})",
                details = summary,
                source = "JARVIS_ALERTS"
            )
        }
        return record
    }

    suspend fun testEventFeedback(eventKind: AlertEventKind): AlertDispatchRecord? {
        return dispatch(
            eventKind = eventKind,
            summary = "Operator diagnostic test for ${eventKind.label}",
            bypassCooldown = true
        )
    }

    fun shutdown() {
        audioPlayer.shutdown()
    }

    private fun isEventEnabled(kind: AlertEventKind, s: AlertFeedbackSettings): Boolean = when (kind) {
        AlertEventKind.BASKET_TAKE_PROFIT -> s.alertTakeProfitHit
        AlertEventKind.MARGIN_WARNING -> s.alertMarginWarning
        AlertEventKind.EMERGENCY_DISARM,
        AlertEventKind.BASKET_STOP_LOSS -> s.alertEmergencyDisarm
        AlertEventKind.TRAILING_FLOOR_LOCKED,
        AlertEventKind.EXECUTION_OPENED -> s.alertTrailingAndExecution
    }

    private fun resolveTonePreset(kind: AlertEventKind, s: AlertFeedbackSettings): AlertTonePreset = when (kind) {
        AlertEventKind.BASKET_TAKE_PROFIT -> s.takeProfitTone
        AlertEventKind.MARGIN_WARNING -> s.marginWarningTone
        AlertEventKind.EMERGENCY_DISARM,
        AlertEventKind.BASKET_STOP_LOSS -> s.emergencyDisarmTone
        AlertEventKind.TRAILING_FLOOR_LOCKED,
        AlertEventKind.EXECUTION_OPENED -> s.executionTone
    }

    private fun resolveHapticPreset(kind: AlertEventKind, s: AlertFeedbackSettings): HapticPatternPreset = when (kind) {
        AlertEventKind.BASKET_TAKE_PROFIT -> s.takeProfitHaptic
        AlertEventKind.MARGIN_WARNING -> s.marginWarningHaptic
        AlertEventKind.EMERGENCY_DISARM,
        AlertEventKind.BASKET_STOP_LOSS -> s.emergencyDisarmHaptic
        AlertEventKind.TRAILING_FLOOR_LOCKED,
        AlertEventKind.EXECUTION_OPENED -> s.executionHaptic
    }

    private fun cooldownFor(kind: AlertEventKind): Long = when (kind) {
        AlertEventKind.BASKET_TAKE_PROFIT,
        AlertEventKind.BASKET_STOP_LOSS,
        AlertEventKind.EMERGENCY_DISARM -> 0L
        AlertEventKind.MARGIN_WARNING -> 30_000L
        AlertEventKind.TRAILING_FLOOR_LOCKED,
        AlertEventKind.EXECUTION_OPENED -> 10_000L
    }
}
