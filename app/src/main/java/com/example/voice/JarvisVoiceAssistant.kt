package com.example.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import com.example.core.model.BasketOutcome
import com.example.core.model.ClosedBasket
import com.example.core.model.DailyReport
import com.example.core.model.LogCategory
import com.example.core.model.LogLevel
import com.example.core.model.TradeDirection
import com.example.core.model.TradingEnvironment
import com.example.core.model.VoiceAnnouncementRecord
import com.example.core.model.VoiceEventType
import com.example.core.model.VoiceSettings
import com.example.persistence.JarvisRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

interface SpeechSynthesizer {
    fun speak(text: String, settings: VoiceSettings): Boolean
    fun shutdown()
}

class AndroidTtsSpeechSynthesizer(context: Context) : SpeechSynthesizer {
    @Volatile
    private var ready = false
    private var tts: TextToSpeech? = null

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    runCatching {
                        tts?.language = Locale.US
                        ready = true
                    }
                }
            }
        }
    }

    override fun speak(text: String, settings: VoiceSettings): Boolean {
        if (!ready) return false
        return runCatching {
            val engine = tts ?: return false
            engine.setSpeechRate(settings.speechRate.coerceIn(0.6f, 1.8f))
            engine.setPitch(settings.pitch.coerceIn(0.6f, 1.5f))
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, settings.volume.coerceIn(0f, 1f))
            }
            val res = engine.speak(text, TextToSpeech.QUEUE_ADD, params, "jarvis_${System.nanoTime()}")
            res == TextToSpeech.SUCCESS
        }.getOrDefault(false)
    }

    override fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
    }
}

class JarvisVoiceAssistant(
    private val repository: JarvisRepository,
    private val synthesizer: SpeechSynthesizer,
    private val timeZoneId: String = "Africa/Nairobi",
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val lastEventTimeMs = ConcurrentHashMap<VoiceEventType, Long>()
    private val lastExactTexts = ConcurrentHashMap<String, Long>()
    private val cooldownMs = 25_000L

    fun timeOfDayGreeting(nowMs: Long = nowProvider()): String {
        val tz = if (TimeZone.getAvailableIDs().contains(timeZoneId)) {
            TimeZone.getTimeZone(timeZoneId)
        } else {
            TimeZone.getDefault()
        }
        val hour = Calendar.getInstance(tz, Locale.US).apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
        return when {
            hour in 5..11 -> "Good morning, Kevin."
            hour in 12..16 -> "Good afternoon, Kevin."
            else -> "Good evening, Kevin."
        }
    }

    suspend fun announceSessionOpening(
        environment: TradingEnvironment,
        brokerName: String,
        equity: Double,
        currency: String,
        nextBasketSize: Int,
        marketSummary: String
    ) {
        val text = "${timeOfDayGreeting()} JARVIS online and monitoring Gold on ${environment.name} " +
            "via ${brokerName.ifBlank { "selected broker" }}. Equity is ${"%.2f".format(equity)} $currency, " +
            "next basket size is $nextBasketSize, and market structure shows $marketSummary. " +
            "Risk limits are verified and active."
        dispatchEvent(VoiceEventType.MARKET_OPENING, text)
    }

    suspend fun announceOpportunityDetected(
        direction: TradeDirection,
        basketSize: Int,
        lotPerPos: Double,
        maxLoss: Double,
        currency: String,
        environment: TradingEnvironment
    ) {
        val totalLots = basketSize * lotPerPos
        val dirLabel = if (direction == TradeDirection.BUY) "buy" else "sell"
        val text = "Kevin, I have confirmed a high-probability $dirLabel setup on Gold. " +
            "Preparing a $basketSize position basket at ${"%.2f".format(totalLots)} total lots on " +
            "${environment.name}. Risk checks passed with max basket risk at ${"%.2f".format(maxLoss)} $currency."
        dispatchEvent(VoiceEventType.OPPORTUNITY_DETECTED, text)
    }

    suspend fun announceExecutionConfirmed(
        direction: TradeDirection,
        positionCount: Int,
        totalLots: Double,
        avgEntryPrice: Double,
        environment: TradingEnvironment
    ) {
        val dirLabel = if (direction == TradeDirection.BUY) "buy" else "sell"
        val text = "Execution confirmed, Kevin. Opened $positionCount $dirLabel positions on Gold at an " +
            "average entry of ${"%.2f".format(avgEntryPrice)}, total exposure ${"%.2f".format(totalLots)} lots " +
            "on ${environment.name}. Protection and trailing rules are armed."
        dispatchEvent(VoiceEventType.EXECUTION_CONFIRMED, text)
    }

    suspend fun announceBasketClosed(
        closed: ClosedBasket,
        currency: String,
        nextBasketSize: Int
    ) {
        val absPnl = kotlin.math.abs(closed.netRealizedPnl)
        when (closed.outcome) {
            BasketOutcome.WIN -> {
                val text = "Basket closed in profit, Kevin. Realized gain is ${"%.2f".format(absPnl)} $currency " +
                    "after commission and swap. Next basket size adjusts to $nextBasketSize."
                dispatchEvent(VoiceEventType.BASKET_WIN, text)
            }
            BasketOutcome.LOSS -> {
                val text = "Protection stop triggered, Kevin. Basket closed with a controlled loss of " +
                    "${"%.2f".format(absPnl)} $currency. Risk contained within limits. " +
                    "Next basket resets to $nextBasketSize."
                dispatchEvent(VoiceEventType.BASKET_LOSS, text)
            }
            BasketOutcome.BREAKEVEN -> {
                val text = "Basket closed at breakeven, Kevin. Capital preserved with net result " +
                    "${"%+.2f".format(closed.netRealizedPnl)} $currency. Progression remains at $nextBasketSize."
                dispatchEvent(VoiceEventType.BASKET_BREAKEVEN, text)
            }
        }
    }

    suspend fun announceCriticalWarning(reason: String) {
        val text = "Attention Kevin. Critical alert: $reason Trading is paused until resolved."
        dispatchEvent(VoiceEventType.CRITICAL_WARNING, text)
    }

    suspend fun announceRecoveryComplete(openPositions: Int, detail: String) {
        val text = "Connection restored and account state reconciled, Kevin. " +
            "$openPositions open positions tracked. $detail"
        dispatchEvent(VoiceEventType.RECOVERY_COMPLETE, text)
    }

    suspend fun announceDailyReport(report: DailyReport) {
        val signWord = if (report.netRealizedPnl >= 0.0) "gain" else "loss"
        val text = "${timeOfDayGreeting()} Your daily performance report is ready. " +
            "Today JARVIS executed ${report.totalBaskets} baskets with a ${"%.1f".format(report.winRatePct)} percent " +
            "win rate and a net $signWord of ${"%.2f".format(kotlin.math.abs(report.netRealizedPnl))} " +
            "${report.accountCurrency}. All risk gates closed reconciled."
        dispatchEvent(VoiceEventType.DAILY_REPORT, text)
    }

    fun speakCustomTest(customText: String) {
        scope.launch {
            dispatchEvent(VoiceEventType.MARKET_OPENING, customText, bypassCooldown = true)
        }
    }

    suspend fun dispatchEvent(
        type: VoiceEventType,
        text: String,
        bypassCooldown: Boolean = false
    ): VoiceAnnouncementRecord? {
        val settings = repository.getVoiceSettingsSnapshot()
        if (!isEnabledForEvent(type, settings)) return null

        val now = nowProvider()
        if (!type.isCritical && !bypassCooldown) {
            val prevTypeMs = lastEventTimeMs[type]
            if (prevTypeMs != null && now - prevTypeMs < cooldownMs) {
                return null
            }
            val prevExactMs = lastExactTexts[text]
            if (prevExactMs != null && now - prevExactMs < cooldownMs * 2) {
                return null
            }
        }

        val delivered = if (settings.muted) {
            false
        } else {
            runCatching { synthesizer.speak(text, settings) }.getOrDefault(false)
        }

        lastEventTimeMs[type] = now
        lastExactTexts[text] = now

        val record = VoiceAnnouncementRecord(
            timestampMs = now,
            eventType = type,
            spokenText = text,
            deliveredViaTts = delivered
        )
        runCatching {
            repository.recordVoiceEvent(record)
            repository.logEvent(
                category = LogCategory.VOICE,
                level = LogLevel.INFO,
                message = "Voice [${type.label}]${if (settings.muted) " (Muted)" else if (!delivered) " (Queued/Silent TTS)" else ""}",
                details = text,
                source = "JARVIS_VOICE"
            )
        }
        return record
    }

    private fun isEnabledForEvent(type: VoiceEventType, s: VoiceSettings): Boolean = when (type) {
        VoiceEventType.MARKET_OPENING -> s.announceSessionOpen
        VoiceEventType.OPPORTUNITY_DETECTED -> s.announceOpportunity
        VoiceEventType.EXECUTION_CONFIRMED -> s.announceExecution
        VoiceEventType.BASKET_WIN,
        VoiceEventType.BASKET_LOSS,
        VoiceEventType.BASKET_BREAKEVEN -> s.announceClosures
        VoiceEventType.CRITICAL_WARNING,
        VoiceEventType.RECOVERY_COMPLETE -> s.announceCriticalAlerts
        VoiceEventType.DAILY_REPORT -> s.announceDailyReport
    }

    fun shutdown() {
        synthesizer.shutdown()
    }
}
