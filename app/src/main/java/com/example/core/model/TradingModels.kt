package com.example.core.model

enum class TradingEnvironment {
    DEMO,
    LIVE
}

enum class ConnectionMode {
    SIMULATION,
    MT5_BRIDGE
}

enum class ConnectionHealthState(val label: String, val isHealthyForTrading: Boolean) {
    DISCONNECTED("DISCONNECTED", false),
    TERMINAL_AVAILABLE("TERMINAL_AVAILABLE", false),
    CONNECTING("CONNECTING", false),
    ACCOUNT_AUTHENTICATED("ACCOUNT_AUTHENTICATED", false),
    ACCOUNT_VERIFIED("ACCOUNT_VERIFIED", false),
    MARKET_DATA_VERIFIED("MARKET_DATA_VERIFIED", false),
    EXECUTION_READY("EXECUTION_READY", true),
    DEMO_ARMED("DEMO_ARMED", true),
    LIVE_VERIFIED("LIVE_VERIFIED", false),
    LIVE_ARMED("LIVE_ARMED", true),
    RECOVERING("RECOVERING", false),
    FAULTED("FAULTED", false)
}

enum class EngineStatus {
    DISARMED,
    ARMED_IDLE,
    ARMED_ACTIVE,
    FAULT_HALTED
}

enum class TradeDirection {
    BUY,
    SELL
}

enum class AccountMarginMode {
    HEDGING,
    NETTING
}

enum class Timeframe(val label: String, val durationSeconds: Long) {
    M1("M1", 60L),
    M5("M5", 300L),
    M15("M15", 900L)
}

enum class MarketRegime(val label: String) {
    TRENDING_BULLISH("Trending Bullish"),
    TRENDING_BEARISH("Trending Bearish"),
    RANGING("Consolidating"),
    VOLATILE_CHOP("High-Volatility Chop")
}

enum class VolatilityState(val label: String) {
    CONTRACTION("Contraction"),
    NORMAL("Moderate"),
    EXPANSION("Expansion")
}

enum class MarketStructure(val label: String) {
    HIGHER_HIGHS_HIGHER_LOWS("Higher Highs / Higher Lows"),
    LOWER_HIGHS_LOWER_LOWS("Lower Highs / Lower Lows"),
    CONSOLIDATION("Range / Consolidation"),
    TRANSITION("Structural Shift")
}

enum class ContinuationState(val label: String) {
    CONTINUATION_CONFIRMED("Continuation Confirmed"),
    CONTINUATION_WEAKENING("Continuation Weakening"),
    REVERSAL_DETECTED("Reversal Detected"),
    MARKET_UNCERTAINTY("Market Uncertainty")
}

enum class BasketStatus(val label: String) {
    OPEN("Open"),
    TRAILING_ACTIVE("Trailing Active"),
    ADAPTIVE_EVALUATION("Adaptive TP Evaluation"),
    ADAPTIVE_EXTENDED("Adaptive Target Extended"),
    CLOSING("Closing"),
    CLOSED("Closed")
}

enum class BasketOutcome {
    WIN,
    LOSS,
    BREAKEVEN
}

enum class LogCategory {
    TRADE,
    RISK,
    ACCOUNT,
    VOICE,
    REPORT,
    SYSTEM,
    FAULT
}

enum class LogLevel {
    INFO,
    WARNING,
    ERROR
}

enum class NavTab(val label: String) {
    OVERVIEW("Overview"),
    LIVE_TRADING("Live Trading"),
    MARKET_INTELLIGENCE("Market Intelligence"),
    BASKET_MANAGER("Basket Manager"),
    POSITION_HISTORY("Position History"),
    PERFORMANCE_ANALYTICS("Performance Analytics"),
    RISK_MANAGEMENT("Risk Management"),
    MT5_SERVER("MT5 Server"),
    SETTINGS("Settings"),
    SYSTEM_LOGS("System Logs"),
    VOICE_ASSISTANT("Voice Assistant")
}

enum class VoiceEventType(val label: String, val isCritical: Boolean) {
    MARKET_OPENING("Session Briefing", false),
    OPPORTUNITY_DETECTED("Opportunity Confirmed", false),
    EXECUTION_CONFIRMED("Execution Verified", false),
    BASKET_WIN("Winning Basket", false),
    BASKET_LOSS("Losing Basket", false),
    BASKET_BREAKEVEN("Breakeven Basket", false),
    CRITICAL_WARNING("Critical Safety Alert", true),
    RECOVERY_COMPLETE("Recovery & Reconciliation", true),
    DAILY_REPORT("23:00 Daily Recap", false)
}

enum class AlertTonePreset(val label: String) {
    TACTICAL_CHIME("Tactical Chime"),
    DOUBLE_PULSE("Double Pulse"),
    SONAR_PING("Sonar Ping"),
    URGENT_SIREN("Urgent Alarm"),
    SILENT("Silent")
}

enum class HapticPatternPreset(val label: String) {
    SOFT_PULSE("Soft Pulse"),
    DOUBLE_TAP("Double Tap"),
    TRIPLE_BURST("Triple Burst"),
    CRITICAL_SOS("Critical SOS"),
    OFF("Off")
}

enum class AlertEventKind(val label: String, val isCritical: Boolean) {
    BASKET_TAKE_PROFIT("Basket Take-Profit Hit", false),
    TRAILING_FLOOR_LOCKED("Trailing Floor Locked", false),
    BASKET_STOP_LOSS("Basket Stop-Loss Hit", true),
    MARGIN_WARNING("Margin / Drawdown Warning", true),
    EMERGENCY_DISARM("Emergency Disarm Trigger", true),
    EXECUTION_OPENED("Execution Opened", false)
}

enum class ExecutionLifecycleState(val label: String) {
    NONE("IDLE / NO SIGNAL"),
    DETECTED("DETECTED"),
    VALIDATING("VALIDATING"),
    VALIDATED("VALIDATED"),
    ACCEPTED("ACCEPTED (Not Executed)"),
    SUBMITTING("SUBMITTING TO MT5 BRIDGE"),
    EXECUTED("EXECUTED"),
    PARTIALLY_EXECUTED("PARTIALLY EXECUTED"),
    REJECTED("REJECTED"),
    FAILED("FAILED"),
    CANCELLED("CANCELLED")
}

enum class BridgeErrorCategory(val label: String) {
    NONE("None"),
    AUTH_MISSING("Authentication Token Missing"),
    AUTH_REJECTED("Invalid Authentication Token"),
    BRIDGE_UNREACHABLE("Bridge Unreachable"),
    TIMEOUT("Bridge Request Timeout"),
    EXECUTION_DISARMED("Bridge Execution Disarmed"),
    DEMO_ONLY_RESTRICTED("DEMO_ONLY Mode Restriction"),
    INVALID_SYMBOL("Invalid Symbol"),
    INVALID_VOLUME("Invalid Lot / Volume"),
    VALIDATION_ERROR("Bridge Request Validation Error"),
    MT5_ORDER_REJECTED("MT5 Order Rejected"),
    SERVER_ERROR("Bridge Server Error"),
    UNKNOWN("Execution Error")
}

data class ExecutionAttemptRecord(
    val id: Long = 0,
    val timestampMs: Long,
    val signalId: String,
    val basketId: String,
    val environment: TradingEnvironment,
    val symbol: String,
    val direction: TradeDirection,
    val requestedCount: Int,
    val openedCount: Int,
    val lotPerPosition: Double,
    val maxSlippagePoints: Int,
    val endpoint: String,
    val httpStatus: Int? = null,
    val lifecycleState: ExecutionLifecycleState,
    val bridgeResponseSummary: String,
    val errorCategory: String? = null,
    val errorReason: String? = null
)

data class CurrencyConversionQuote(
    val fromCurrency: String,
    val toCurrency: String,
    val rate: Double,
    val source: String,
    val timestampMs: Long
)

data class Candle(
    val openTimeSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long,
    val isClosed: Boolean = true
)

data class MarketQuote(
    val symbol: String,
    val bid: Double,
    val ask: Double,
    val spreadPoints: Int,
    val dailyChange: Double,
    val dailyChangePct: Double,
    val timestampMs: Long
) {
    val mid: Double get() = (bid + ask) / 2.0
}

data class SymbolSpec(
    val resolvedSymbol: String,
    val digits: Int,
    val point: Double,
    val contractSize: Double,
    val tickValue: Double,
    val tickSize: Double,
    val volumeMin: Double,
    val volumeStep: Double,
    val volumeMax: Double,
    val tradeAllowed: Boolean,
    val stopLevelPoints: Int = 0,
    val freezeLevelPoints: Int = 0,
    val executionMode: String = "MARKET"
)

data class IndicatorSnapshot(
    val timeframe: Timeframe,
    val ema9: Double,
    val ema21: Double,
    val ema50: Double,
    val rsi14: Double,
    val previousRsi14: Double,
    val atr14: Double,
    val atrBaseline: Double,
    val regime: MarketRegime,
    val volatility: VolatilityState,
    val structure: MarketStructure,
    val nearestSupport: Double,
    val nearestResistance: Double,
    val breakoutDetected: Boolean,
    val pullbackDetected: Boolean,
    val momentumDeteriorating: Boolean,
    val reversalRiskLevel: String,
    val closedCandleEpochSec: Long
)

data class ConfirmationCheck(
    val name: String,
    val passed: Boolean,
    val detail: String
)

data class SignalEvaluation(
    val signalId: String,
    val timestampMs: Long,
    val direction: TradeDirection?,
    val accepted: Boolean,
    val heuristicAlignmentScore: Int, // Deterministic heuristic alignment score, NOT a calibrated probability
    val confirmations: List<ConfirmationCheck>,
    val reasons: List<String>,
    val m1Snapshot: IndicatorSnapshot,
    val m5Regime: MarketRegime,
    val m15Regime: MarketRegime
)

data class OpenPosition(
    val ticket: Long,
    val basketId: String,
    val symbol: String,
    val direction: TradeDirection,
    val lotSize: Double,
    val openPrice: Double,
    val currentPrice: Double,
    val floatingProfit: Double,
    val swap: Double,
    val commission: Double,
    val fee: Double = 0.0,
    val openTimeMs: Long
) {
    val netPnl: Double get() = floatingProfit + swap + commission + fee
}

data class ActiveBasket(
    val basketId: String,
    val signalId: String,
    val environment: TradingEnvironment,
    val symbol: String,
    val direction: TradeDirection,
    val positions: List<OpenPosition>,
    val openedAtMs: Long,
    val initialStopLoss: Double,
    val trailingActivationThreshold: Double,
    val trailingDistance: Double,
    val trailingActivated: Boolean,
    val highWaterProfit: Double,
    val protectedFloor: Double,
    val adaptiveTarget: Double,
    val adaptiveExtensionsCount: Int,
    val continuationState: ContinuationState,
    val status: BasketStatus,
    val marketConditionAtEntry: String
) {
    val positionCount: Int get() = positions.size
    val aggregateLots: Double get() = positions.sumOf { it.lotSize }
    val averageEntryPrice: Double
        get() = if (positions.isEmpty()) 0.0 else positions.sumOf { it.openPrice * it.lotSize } / aggregateLots.coerceAtLeast(0.0001)
    val floatingProfit: Double get() = positions.sumOf { it.floatingProfit }
    val totalCommission: Double get() = positions.sumOf { it.commission }
    val totalSwap: Double get() = positions.sumOf { it.swap }
    val netPnl: Double get() = positions.sumOf { it.netPnl }
    val activeStopThreshold: Double get() = if (trailingActivated) protectedFloor else -kotlin.math.abs(initialStopLoss)
}

data class ClosedTrade(
    val ticket: Long,
    val basketId: String,
    val symbol: String,
    val direction: TradeDirection,
    val openTimeMs: Long,
    val closeTimeMs: Long,
    val entryPrice: Double,
    val exitPrice: Double,
    val lotSize: Double,
    val commission: Double,
    val swap: Double,
    val netRealizedResult: Double
)

data class ClosedBasket(
    val basketId: String,
    val environment: TradingEnvironment,
    val direction: TradeDirection,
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
    val outcome: BasketOutcome,
    val marketCondition: String,
    val trades: List<ClosedTrade>
)

data class AccountProfile(
    val environment: TradingEnvironment,
    val broker: String,
    val server: String,
    val login: String,
    val hasStoredPassword: Boolean,
    val hasStoredApiToken: Boolean,
    val bridgeUrl: String,
    val accountType: String,
    val currency: String,
    val displayCurrency: String,
    val isVerified: Boolean,
    val lastVerifiedMs: Long?,
    val marginMode: AccountMarginMode,
    val lastError: String?
)

data class AccountRuntimeInfo(
    val login: String,
    val broker: String,
    val server: String,
    val isRealAccount: Boolean,
    val currency: String,
    val balance: Double,
    val equity: Double,
    val margin: Double,
    val freeMargin: Double,
    val marginLevelPct: Double,
    val leverage: Int = 500,
    val marginMode: AccountMarginMode,
    val tradeAllowed: Boolean,
    val terminalAvailable: Boolean = true,
    val terminalConnected: Boolean,
    val resolvedGoldSymbol: String?,
    val symbolSpec: SymbolSpec?
)

enum class OperationalState(val label: String) {
    CONNECTED("CONNECTED"),
    ACCOUNT_VERIFIED("ACCOUNT VERIFIED"),
    DISARMED("DISARMED"),
    DEMO_AUTO_EXECUTING("DEMO AUTO EXECUTING"),
    LIVE_AUTO_EXECUTING("LIVE AUTO EXECUTING"),
    RECOVERING("RECOVERING"),
    FAULTED("FAULTED")
}

data class AccountIdentity(
    val environment: TradingEnvironment,
    val login: String,
    val broker: String,
    val server: String,
    val isRealAccount: Boolean
) {
    fun matches(other: AccountIdentity?): Boolean {
        if (other == null) return false
        return environment == other.environment &&
            login.trim() == other.login.trim() &&
            server.equals(other.server.trim(), ignoreCase = true) &&
            broker.equals(other.broker.trim(), ignoreCase = true) &&
            isRealAccount == other.isRealAccount
    }
}

data class AccountExecutionAuthorization(
    val environment: TradingEnvironment,
    val isAuthorized: Boolean = false,
    val authorizedIdentity: AccountIdentity? = null,
    val authorizedAtMs: Long? = null,
    val lastStatusNote: String = "DISARMED"
)

data class ProfileTelemetry(
    val environment: TradingEnvironment,
    val connectionLabel: String = "DISCONNECTED",
    val isConnected: Boolean = false,
    val verifiedIdentity: AccountIdentity? = null,
    val runtimeInfo: AccountRuntimeInfo? = null,
    val lastVerificationReport: VerificationReport? = null,
    val lastVerifiedMs: Long? = null,
    val authorization: AccountExecutionAuthorization = AccountExecutionAuthorization(environment)
)

data class AuthorizationPreflightReport(
    val environment: TradingEnvironment,
    val passed: Boolean,
    val verifiedIdentity: AccountIdentity?,
    val runtimeInfo: AccountRuntimeInfo?,
    val reconciledOpenPositionsCount: Int,
    val reconciledPendingOrdersCount: Int,
    val riskSummary: String,
    val steps: List<VerificationCheckItem>,
    val summaryMessage: String,
    val preparedAtMs: Long
)

data class VerificationCheckItem(
    val criterion: String,
    val passed: Boolean,
    val detail: String
)

data class VerificationReport(
    val environment: TradingEnvironment,
    val passed: Boolean,
    val checks: List<VerificationCheckItem>,
    val runtimeInfo: AccountRuntimeInfo?,
    val summaryMessage: String,
    val verifiedAtMs: Long,
    val terminalAvailable: Boolean = false,
    val terminalConnected: Boolean = false,
    val accountAuthenticated: Boolean = false,
    val accountIdentityVerified: Boolean = false,
    val brokerIdentityVerified: Boolean = false,
    val marketDataCurrent: Boolean = false,
    val tradePermissionsVerified: Boolean = false
)

data class RiskConfig(
    val maxBasketLoss: Double = 85.0,
    val trailingActivationProfit: Double = 250.0,
    val trailingDistance: Double = 85.0,
    val adaptiveTpThreshold: Double = 700.0,
    val riskReferenceCurrency: String = "USC",
    val maxSpreadPoints: Int = 35,
    val maxSlippagePoints: Int = 20,
    val maxAggregateLots: Double = 0.10,
    val maxConcurrentBaskets: Int = 1,
    val maxConcurrentPositions: Int = 7,
    val minMarginLevelPct: Double = 200.0,
    val minFreeMargin: Double = 50.0,
    val dailyLossLimit: Double = 350.0,
    val maxPeakToTroughDrawdown: Double = 500.0,
    val accountEquityFloor: Double = 200.0,
    val scanIntervalSeconds: Int = 5,
    val lotPerPosition: Double = 0.01,
    val confirmedCurrency: String = "USC"
)

data class RiskCheckResult(
    val allowed: Boolean,
    val gates: List<ConfirmationCheck>,
    val rejectionReasons: List<String>,
    val estimatedMaxLoss: Double?
)

data class ProgressionState(
    val nextBasketSize: Int = 7,
    val progressionWinCounter: Int = 0,
    val consecutiveWins: Int = 0,
    val consecutiveLosses: Int = 0,
    val maxWinStreak: Int = 0,
    val maxLossStreak: Int = 0,
    val historyNodes: List<Int> = listOf(7)
)

data class SystemLogEntry(
    val id: Long = 0,
    val timestampMs: Long,
    val category: LogCategory,
    val level: LogLevel,
    val message: String,
    val details: String = "",
    val source: String = "JARVIS"
)

data class SubsystemHeartbeat(
    val name: String,
    val healthy: Boolean,
    val lastUpdatedMs: Long,
    val statusDetail: String
)

data class VoiceSettings(
    val muted: Boolean = false,
    val speechRate: Float = 1.0f,
    val pitch: Float = 0.96f,
    val volume: Float = 0.95f,
    val announceSessionOpen: Boolean = true,
    val announceOpportunity: Boolean = true,
    val announceExecution: Boolean = true,
    val announceClosures: Boolean = true,
    val announceCriticalAlerts: Boolean = true,
    val announceDailyReport: Boolean = true
)

data class VoiceAnnouncementRecord(
    val id: Long = 0,
    val timestampMs: Long,
    val eventType: VoiceEventType,
    val spokenText: String,
    val deliveredViaTts: Boolean
)

data class AlertFeedbackSettings(
    val audioAlertsEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val respectSystemSilentMode: Boolean = true,
    val overrideSilentForCritical: Boolean = false,
    val alertVolumePct: Int = 85,
    val hapticIntensityPct: Int = 90,
    val alertTakeProfitHit: Boolean = true,
    val takeProfitTone: AlertTonePreset = AlertTonePreset.TACTICAL_CHIME,
    val takeProfitHaptic: HapticPatternPreset = HapticPatternPreset.DOUBLE_TAP,
    val alertMarginWarning: Boolean = true,
    val marginWarningTone: AlertTonePreset = AlertTonePreset.DOUBLE_PULSE,
    val marginWarningHaptic: HapticPatternPreset = HapticPatternPreset.TRIPLE_BURST,
    val alertEmergencyDisarm: Boolean = true,
    val emergencyDisarmTone: AlertTonePreset = AlertTonePreset.URGENT_SIREN,
    val emergencyDisarmHaptic: HapticPatternPreset = HapticPatternPreset.CRITICAL_SOS,
    val alertTrailingAndExecution: Boolean = true,
    val executionTone: AlertTonePreset = AlertTonePreset.SONAR_PING,
    val executionHaptic: HapticPatternPreset = HapticPatternPreset.SOFT_PULSE
)

data class AlertDispatchRecord(
    val id: Long = 0,
    val timestampMs: Long,
    val eventKind: AlertEventKind,
    val summary: String,
    val audioPlayed: Boolean,
    val hapticTriggered: Boolean,
    val tonePreset: AlertTonePreset,
    val hapticPreset: HapticPatternPreset
)

data class DailyReport(
    val reportDate: String, // YYYY-MM-DD in configured timezone
    val timezoneId: String,
    val generatedAtMs: Long,
    val isRecoveredMissedReport: Boolean,
    val environment: TradingEnvironment,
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

data class ConditionPerformance(
    val condition: String,
    val baskets: Int,
    val wins: Int,
    val netProfit: Double
) {
    val winRatePct: Double get() = if (baskets == 0) 0.0 else (wins.toDouble() / baskets) * 100.0
}

data class PerformanceSummary(
    val totalBaskets: Int = 0,
    val winningBaskets: Int = 0,
    val losingBaskets: Int = 0,
    val breakevenBaskets: Int = 0,
    val winRatePct: Double = 0.0,
    val netProfit: Double = 0.0,
    val grossProfit: Double = 0.0,
    val grossLoss: Double = 0.0,
    val tradingCosts: Double = 0.0,
    val averageWinningBasket: Double = 0.0,
    val averageLosingBasket: Double = 0.0,
    val largestWinner: Double = 0.0,
    val largestLoser: Double = 0.0,
    val maxDrawdown: Double = 0.0,
    val profitFactor: Double = 0.0,
    val longestWinStreak: Int = 0,
    val longestLossStreak: Int = 0,
    val averageDurationSec: Long = 0,
    val equityCurve: List<Double> = listOf(0.0),
    val byCondition: List<ConditionPerformance> = emptyList()
)
