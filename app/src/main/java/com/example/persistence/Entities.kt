package com.example.persistence

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "account_profiles")
data class AccountProfileEntity(
    @PrimaryKey val environment: String, // "DEMO" or "LIVE"
    val broker: String,
    val server: String,
    val login: String,
    val encryptedPassword: String,
    val encryptedApiToken: String,
    val bridgeUrl: String,
    val accountType: String,
    val currency: String,
    val displayCurrency: String,
    val isVerified: Boolean,
    val lastVerifiedMs: Long?,
    val marginMode: String,
    val lastError: String?
)

@Entity(tableName = "risk_config")
data class RiskConfigEntity(
    @PrimaryKey val id: Int = 1,
    val maxBasketLoss: Double,
    val trailingActivationProfit: Double,
    val trailingDistance: Double,
    val adaptiveTpThreshold: Double,
    val riskReferenceCurrency: String,
    val maxSpreadPoints: Int,
    val maxSlippagePoints: Int,
    val maxAggregateLots: Double,
    val maxConcurrentBaskets: Int,
    val maxConcurrentPositions: Int,
    val minMarginLevelPct: Double,
    val minFreeMargin: Double,
    val dailyLossLimit: Double,
    val maxPeakToTroughDrawdown: Double,
    val accountEquityFloor: Double,
    val scanIntervalSeconds: Int,
    val lotPerPosition: Double,
    val confirmedCurrency: String
)

@Entity(tableName = "progression_state")
data class ProgressionStateEntity(
    @PrimaryKey val id: Int = 1,
    val nextBasketSize: Int,
    val progressionWinCounter: Int,
    val consecutiveWins: Int,
    val consecutiveLosses: Int,
    val maxWinStreak: Int,
    val maxLossStreak: Int,
    val historyCsv: String
)

@Entity(tableName = "active_basket")
data class ActiveBasketEntity(
    @PrimaryKey val basketId: String,
    val signalId: String,
    val environment: String,
    val symbol: String,
    val direction: String,
    val openedAtMs: Long,
    val initialStopLoss: Double,
    val trailingActivationThreshold: Double,
    val trailingDistance: Double,
    val trailingActivated: Boolean,
    val highWaterProfit: Double,
    val protectedFloor: Double,
    val adaptiveTarget: Double,
    val adaptiveExtensionsCount: Int,
    val continuationState: String,
    val status: String,
    val marketConditionAtEntry: String
)

@Entity(tableName = "open_positions")
data class OpenPositionEntity(
    @PrimaryKey val ticket: Long,
    val basketId: String,
    val symbol: String,
    val direction: String,
    val lotSize: Double,
    val openPrice: Double,
    val currentPrice: Double,
    val floatingProfit: Double,
    val swap: Double,
    val commission: Double,
    val fee: Double,
    val openTimeMs: Long
)

@Entity(tableName = "closed_baskets")
data class ClosedBasketEntity(
    @PrimaryKey val basketId: String,
    val environment: String,
    val direction: String,
    val positionCount: Int,
    val aggregateLots: Double,
    val openTimeMs: Long,
    val closeTimeMs: Long,
    val averageEntryPrice: Double,
    val averageExitPrice: Double,
    val totalCommission: Double,
    val totalSwap: Double,
    val netRealizedPnl: Double,
    val highWaterProfit: Double,
    val exitReason: String,
    val outcome: String,
    val marketCondition: String
)

@Entity(tableName = "closed_trades")
data class ClosedTradeEntity(
    @PrimaryKey val ticket: Long,
    val basketId: String,
    val symbol: String,
    val direction: String,
    val openTimeMs: Long,
    val closeTimeMs: Long,
    val entryPrice: Double,
    val exitPrice: Double,
    val lotSize: Double,
    val commission: Double,
    val swap: Double,
    val netRealizedResult: Double
)

@Entity(tableName = "processed_signals")
data class ProcessedSignalEntity(
    @PrimaryKey val signalId: String,
    val timestampMs: Long,
    val direction: String,
    val accepted: Boolean,
    val heuristicScore: Int,
    val summaryReason: String
)

@Entity(tableName = "system_logs")
data class SystemLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val category: String,
    val level: String,
    val message: String,
    val details: String,
    val source: String = "JARVIS"
)

@Entity(tableName = "app_state")
data class AppStateEntity(
    @PrimaryKey val id: Int = 1,
    val activeEnvironment: String,
    val connectionMode: String,
    val lastReconciliationMs: Long?,
    val reconciliationSummary: String,
    val autoExecutionEnabled: Boolean = true
)

@Entity(tableName = "daily_reports")
data class DailyReportEntity(
    @PrimaryKey val reportDate: String,
    val timezoneId: String,
    val generatedAtMs: Long,
    val isRecoveredMissedReport: Boolean,
    val environment: String,
    val accountLoginMasked: String,
    val accountCurrency: String,
    val displayCurrency: String,
    val totalBaskets: Int,
    val totalPositions: Int,
    val winningBaskets: Int,
    val losingBaskets: Int,
    val breakevenBaskets: Int,
    val winRatePct: Double,
    val grossProfit: Double,
    val grossLoss: Double,
    val netRealizedPnl: Double,
    val unrealizedFloatingPnl: Double,
    val tradingCosts: Double,
    val averageWin: Double,
    val averageLoss: Double,
    val largestWin: Double,
    val largestLoss: Double,
    val maxIntradayDrawdown: Double,
    val maxExposureLots: Double,
    val rejectedSignalsCount: Int,
    val executionFailuresCount: Int,
    val riskEventsCount: Int,
    val reconciliationStatus: String,
    val summaryNarrative: String,
    val observationsAndRecommendations: String
)

@Entity(tableName = "voice_settings")
data class VoiceSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val muted: Boolean,
    val speechRate: Float,
    val pitch: Float,
    val volume: Float,
    val announceSessionOpen: Boolean,
    val announceOpportunity: Boolean,
    val announceExecution: Boolean,
    val announceClosures: Boolean,
    val announceCriticalAlerts: Boolean,
    val announceDailyReport: Boolean
)

@Entity(tableName = "voice_events")
data class VoiceEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val eventType: String,
    val spokenText: String,
    val deliveredViaTts: Boolean
)

@Entity(tableName = "alert_feedback_settings")
data class AlertFeedbackSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val audioAlertsEnabled: Boolean,
    val hapticFeedbackEnabled: Boolean,
    val respectSystemSilentMode: Boolean,
    val overrideSilentForCritical: Boolean,
    val alertVolumePct: Int,
    val hapticIntensityPct: Int,
    val alertTakeProfitHit: Boolean,
    val takeProfitTone: String,
    val takeProfitHaptic: String,
    val alertMarginWarning: Boolean,
    val marginWarningTone: String,
    val marginWarningHaptic: String,
    val alertEmergencyDisarm: Boolean,
    val emergencyDisarmTone: String,
    val emergencyDisarmHaptic: String,
    val alertTrailingAndExecution: Boolean,
    val executionTone: String,
    val executionHaptic: String
)

@Entity(tableName = "alert_dispatch_events")
data class AlertDispatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val eventKind: String,
    val summary: String,
    val audioPlayed: Boolean,
    val hapticTriggered: Boolean,
    val tonePreset: String,
    val hapticPreset: String
)

@Entity(tableName = "execution_attempts")
data class ExecutionAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val signalId: String,
    val basketId: String,
    val environment: String,
    val symbol: String,
    val direction: String,
    val requestedCount: Int,
    val openedCount: Int,
    val lotPerPosition: Double,
    val maxSlippagePoints: Int,
    val endpoint: String,
    val httpStatus: Int?,
    val lifecycleState: String,
    val bridgeResponseSummary: String,
    val errorCategory: String?,
    val errorReason: String?
)
