package com.example.engine

import com.example.alerts.JarvisAlertDispatcher
import com.example.core.model.AccountExecutionAuthorization
import com.example.core.model.AccountIdentity
import com.example.core.model.AccountProfile
import com.example.core.model.AccountRuntimeInfo
import com.example.core.model.ActiveBasket
import com.example.core.model.AlertEventKind
import com.example.core.model.AuthorizationPreflightReport
import com.example.core.model.BasketOutcome
import com.example.core.model.BasketStatus
import com.example.core.model.BridgeErrorCategory
import com.example.core.model.Candle
import com.example.core.model.ClosedBasket
import com.example.core.model.ClosedTrade
import com.example.core.model.ConnectionHealthState
import com.example.core.model.ConnectionMode
import com.example.core.model.ContinuationState
import com.example.core.model.DailyReport
import com.example.core.model.EngineStatus
import com.example.core.model.ExecutionAttemptRecord
import com.example.core.model.ExecutionLifecycleState
import com.example.core.model.LogCategory
import com.example.core.model.LogLevel
import com.example.core.model.MarketQuote
import com.example.core.model.OpenPosition
import com.example.core.model.OperationalState
import com.example.core.model.ProfileTelemetry
import com.example.core.model.RiskCheckResult
import com.example.core.model.RiskConfig
import com.example.core.model.SignalEvaluation
import com.example.core.model.SubsystemHeartbeat
import com.example.core.model.Timeframe
import com.example.core.model.TradingEnvironment
import com.example.core.model.VerificationReport
import com.example.gateway.BRIDGE_DEFAULT_MAX_LOT_PER_POSITION
import com.example.gateway.BRIDGE_MAX_SLIPPAGE_POINTS
import com.example.gateway.BasketExecutionResult
import com.example.gateway.BridgeExecutionStatus
import com.example.gateway.BridgeGatewayException
import com.example.gateway.BridgeHealthInfo
import com.example.gateway.DEFAULT_TAILSCALE_BRIDGE_URL
import com.example.gateway.Mt5Gateway
import com.example.gateway.PendingOrder
import com.example.gateway.RemoteBridgeMt5Gateway
import com.example.gateway.SimulatedMt5Gateway
import com.example.persistence.JarvisRepository
import com.example.voice.JarvisVoiceAssistant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlin.math.abs
import kotlin.math.round

data class ChartSeries(
    val timeframe: Timeframe = Timeframe.M1,
    val candles: List<Candle> = emptyList(),
    val ema9: List<Double> = emptyList(),
    val ema21: List<Double> = emptyList(),
    val ema50: List<Double> = emptyList()
)

data class CoordinatorRuntimeState(
    val activeEnvironment: TradingEnvironment = TradingEnvironment.DEMO,
    val connectionMode: ConnectionMode = ConnectionMode.MT5_BRIDGE,
    val connectionHealth: ConnectionHealthState = ConnectionHealthState.DISCONNECTED,
    val operationalState: OperationalState = OperationalState.DISARMED,
    val engineStatus: EngineStatus = EngineStatus.DISARMED,
    val autoExecutionEnabled: Boolean = true,
    val executionLifecycleState: ExecutionLifecycleState = ExecutionLifecycleState.NONE,
    val activeSignalForExecution: SignalEvaluation? = null,
    val isConnected: Boolean = false,
    val isAccountVerified: Boolean = false,
    val liveActivationConfirmed: Boolean = false,
    val authorizations: Map<TradingEnvironment, AccountExecutionAuthorization> = defaultAuthorizations(),
    val profileTelemetries: Map<TradingEnvironment, ProfileTelemetry> = defaultProfileTelemetries(),
    val accountRuntime: AccountRuntimeInfo? = null,
    val bridgeHealth: BridgeHealthInfo? = null,
    val bridgeExecutionStatus: BridgeExecutionStatus? = null,
    val synchronizedPositions: List<OpenPosition> = emptyList(),
    val synchronizedPendingOrders: List<PendingOrder> = emptyList(),
    val lastVerificationReport: VerificationReport? = null,
    val pendingAuthorizationPreflight: AuthorizationPreflightReport? = null,
    val latestQuote: MarketQuote? = null,
    val latestSignal: SignalEvaluation? = null,
    val lastRiskCheck: RiskCheckResult? = null,
    val lastAdaptiveAssessment: AdaptiveTpAssessment? = null,
    val selectedChartTimeframe: Timeframe = Timeframe.M1,
    val chartSeries: ChartSeries = ChartSeries(),
    val lastDecisionSummary: String = "Engine initialized (DISARMED). Verify account and confirm authorization before trading.",
    val lastExecutionDiagnostic: String? = null,
    val activeFaultMessage: String? = null,
    val currencyConfirmedForActiveSession: Boolean = true,
    val consecutiveExecutionFailures: Int = 0,
    val subsystemHeartbeats: Map<String, SubsystemHeartbeat> = emptyMap(),
    val latestDailyReport: DailyReport? = null
) {
    fun isAuthorizedFor(env: TradingEnvironment): Boolean =
        authorizations[env]?.isAuthorized == true

    companion object {
        fun defaultAuthorizations(): Map<TradingEnvironment, AccountExecutionAuthorization> = mapOf(
            TradingEnvironment.DEMO to AccountExecutionAuthorization(TradingEnvironment.DEMO, isAuthorized = false),
            TradingEnvironment.LIVE to AccountExecutionAuthorization(TradingEnvironment.LIVE, isAuthorized = false)
        )

        fun defaultProfileTelemetries(): Map<TradingEnvironment, ProfileTelemetry> = mapOf(
            TradingEnvironment.DEMO to ProfileTelemetry(TradingEnvironment.DEMO),
            TradingEnvironment.LIVE to ProfileTelemetry(TradingEnvironment.LIVE)
        )
    }
}

class TradingCoordinator(
    private val repository: JarvisRepository,
    val simulatedGateway: SimulatedMt5Gateway = SimulatedMt5Gateway(),
    val remoteBridgeGateway: RemoteBridgeMt5Gateway = RemoteBridgeMt5Gateway(DEFAULT_TAILSCALE_BRIDGE_URL, ""),
    private val indicatorEngine: IndicatorEngine = IndicatorEngine(),
    private val signalEngine: SignalEngine = SignalEngine(indicatorEngine),
    private val progressionEngine: ProgressionEngine = ProgressionEngine(),
    private val trailingEngine: BasketRiskAndTrailingEngine = BasketRiskAndTrailingEngine(),
    private val riskEngine: RiskEngine = RiskEngine(),
    private val accountManager: AccountManager = AccountManager(repository),
    private val performanceCalculator: PerformanceCalculator = PerformanceCalculator(),
    private val dailyReportGenerator: DailyReportGenerator = DailyReportGenerator(repository),
    private val voiceAssistant: JarvisVoiceAssistant? = null,
    private val alertDispatcher: JarvisAlertDispatcher? = null,
    private val timeProviderMs: () -> Long = { System.currentTimeMillis() },
    private val onExecutionServiceStateChange: ((Boolean, TradingEnvironment, String) -> Unit)? = null
) {
    private val cycleMutex = Mutex()
    private val _state = MutableStateFlow(CoordinatorRuntimeState())
    val state: StateFlow<CoordinatorRuntimeState> = _state.asStateFlow()

    private val pendingPreflights = mutableMapOf<TradingEnvironment, AuthorizationPreflightReport>()
    private val inFlightOrSubmittedSignals = mutableSetOf<String>()
    private var basketSequenceNumber: Int = 1

    fun activeGateway(): Mt5Gateway = when (_state.value.connectionMode) {
        ConnectionMode.SIMULATION -> simulatedGateway
        ConnectionMode.MT5_BRIDGE -> remoteBridgeGateway
    }

    private fun gatewayForProfileVerify(env: TradingEnvironment): Mt5Gateway {
        return if (_state.value.connectionMode == ConnectionMode.MT5_BRIDGE) {
            remoteBridgeGateway
        } else if (env == TradingEnvironment.LIVE) {
            // LIVE real accounts never execute through Simulation
            remoteBridgeGateway
        } else {
            simulatedGateway
        }
    }

    private suspend fun syncRemoteBridgeEndpoint(env: TradingEnvironment) {
        val profile = repository.getAccountProfile(env)
        val (_, token) = repository.getDecryptedCredentials(env)
        val effectiveUrl = profile.bridgeUrl.ifBlank { DEFAULT_TAILSCALE_BRIDGE_URL }
        if (token.isNotBlank() || (!remoteBridgeGateway.hasApiToken() && remoteBridgeGateway.currentBaseUrl().isBlank())) {
            remoteBridgeGateway.updateEndpoint(effectiveUrl, token)
        } else if (token.isNotBlank() || !remoteBridgeGateway.hasApiToken()) {
            remoteBridgeGateway.updateEndpoint(effectiveUrl, token)
        }
    }

    suspend fun initializeOnStartup(allowOfflineSimHarness: Boolean = false) = cycleMutex.withLock {
        repository.ensureDefaultsInitialized(forceRealBridgeMode = !allowOfflineSimHarness)
        val now = timeProviderMs()
        pendingPreflights.clear()
        inFlightOrSubmittedSignals.clear()
        val restoredMode = repository.getConnectionModeSnapshot()
        val restoredAutoExec = repository.getAutoExecutionEnabledSnapshot()
        val demoProfile = repository.getAccountProfile(TradingEnvironment.DEMO)
        val persistedBasket = repository.getActiveBasketSnapshot()
        val effectiveStartupMode = restoredMode
        if (effectiveStartupMode == ConnectionMode.MT5_BRIDGE) {
            syncRemoteBridgeEndpoint(TradingEnvironment.DEMO)
        }

        // Mandatory safety rule on restart: clear all prior authorizations and stay DISARMED
        val clearedAuths = CoordinatorRuntimeState.defaultAuthorizations()
        _state.update {
            it.copy(
                activeEnvironment = TradingEnvironment.DEMO,
                connectionMode = effectiveStartupMode,
                autoExecutionEnabled = restoredAutoExec,
                engineStatus = EngineStatus.DISARMED,
                operationalState = OperationalState.RECOVERING,
                isConnected = false,
                isAccountVerified = false,
                liveActivationConfirmed = false,
                authorizations = clearedAuths,
                connectionHealth = ConnectionHealthState.CONNECTING,
                pendingAuthorizationPreflight = null
            )
        }

        val gateway = activeGateway()
        val healthInfo = gateway.checkHealth().getOrNull()
        val execStatus = gateway.fetchExecutionStatus().getOrNull()
        val report = accountManager.verifyProfile(demoProfile, gateway)
        val riskConfig = repository.getRiskConfigSnapshot()

        val reconciliationGateway: Mt5Gateway = if (persistedBasket?.environment == TradingEnvironment.LIVE) {
            val liveProfile = repository.getAccountProfile(TradingEnvironment.LIVE)
            val (livePass, liveTok) = repository.getDecryptedCredentials(TradingEnvironment.LIVE)
            remoteBridgeGateway.connectAndVerify(liveProfile, livePass, liveTok)
            remoteBridgeGateway
        } else {
            gateway
        }
        val brokerPositionsRes = reconciliationGateway.fetchOpenPositions()
        val pendingOrdersRes = reconciliationGateway.fetchPendingOrders()
        var faultMsg: String? = null
        var decision = report.summaryMessage
        var recoveredPositionsCount = 0
        val brokerPositions = brokerPositionsRes.getOrNull().orEmpty()
        val pendingOrders = pendingOrdersRes.getOrNull().orEmpty()

        if (brokerPositionsRes.isFailure) {
            faultMsg = "Startup reconciliation failed: ${brokerPositionsRes.exceptionOrNull()?.message}"
        } else {
            if (persistedBasket != null && brokerPositions.isEmpty()) {
                if (reconciliationGateway.isSimulated && persistedBasket.positions.isNotEmpty()) {
                    simulatedGateway.seedRestoredPositions(persistedBasket.positions)
                    recoveredPositionsCount = persistedBasket.positions.size
                    decision = "Restored active basket ${persistedBasket.basketId} (Floor: ${persistedBasket.protectedFloor}, HWM: ${persistedBasket.highWaterProfit}) — DISARMED"
                } else {
                    faultMsg = "Reconciliation mismatch: DB lists basket ${persistedBasket.basketId} but broker has 0 open positions."
                }
            } else if (persistedBasket == null && brokerPositions.isNotEmpty()) {
                faultMsg = "Reconciliation mismatch: Broker has ${brokerPositions.size} unmanaged open position(s)."
            } else if (persistedBasket != null) {
                val refreshed = persistedBasket.copy(positions = brokerPositions)
                repository.updateActiveBasketState(refreshed)
                recoveredPositionsCount = brokerPositions.size
                decision = "Reconciled active basket ${persistedBasket.basketId} (Floor: ${persistedBasket.protectedFloor}) — DISARMED, protection active"
            }
        }

        val currencyAligned = report.runtimeInfo?.currency?.equals(riskConfig.confirmedCurrency, ignoreCase = true) ?: false
        val newEngineStatus = if (faultMsg != null) EngineStatus.FAULT_HALTED else EngineStatus.DISARMED
        val health = resolveHealthState(report, TradingEnvironment.DEMO, newEngineStatus, faultMsg, isRecovering = false)
        val opState = resolveOperationalState(
            env = TradingEnvironment.DEMO,
            engineStatus = newEngineStatus,
            auths = clearedAuths,
            report = report,
            faultMsg = faultMsg,
            isRecovering = false
        )

        val updatedTelemetries = updateProfileTelemetryMap(
            currentMap = _state.value.profileTelemetries,
            env = TradingEnvironment.DEMO,
            report = report,
            auth = clearedAuths[TradingEnvironment.DEMO]!!,
            gatewayIsSimulated = gateway.isSimulated
        )

        _state.update {
            it.copy(
                connectionHealth = health,
                operationalState = opState,
                engineStatus = newEngineStatus,
                isConnected = report.terminalConnected,
                isAccountVerified = report.passed,
                liveActivationConfirmed = false,
                authorizations = clearedAuths,
                profileTelemetries = updatedTelemetries,
                accountRuntime = report.runtimeInfo,
                bridgeHealth = healthInfo,
                bridgeExecutionStatus = execStatus,
                synchronizedPositions = brokerPositions,
                synchronizedPendingOrders = pendingOrders,
                lastVerificationReport = report,
                activeFaultMessage = faultMsg,
                currencyConfirmedForActiveSession = currencyAligned,
                lastDecisionSummary = faultMsg ?: decision
            )
        }
        updateHeartbeats(now)
        notifyServiceState()

        repository.logEvent(
            category = if (faultMsg != null) LogCategory.FAULT else LogCategory.SYSTEM,
            level = if (faultMsg != null) LogLevel.ERROR else LogLevel.INFO,
            message = "Startup reconciliation completed (DEMO, DISARMED — fresh authorization required)",
            details = faultMsg ?: decision,
            source = "JARVIS"
        )

        refreshMarketSnapshotInternal(emitStep = false)
        evaluateDailyReportInternal(now)

        if (faultMsg != null) {
            voiceAssistant?.announceCriticalWarning(faultMsg)
        } else if (recoveredPositionsCount > 0) {
            voiceAssistant?.announceRecoveryComplete(recoveredPositionsCount, decision)
        } else if (report.passed && report.runtimeInfo != null) {
            val info = report.runtimeInfo
            val prog = repository.getProgressionSnapshot()
            val mktDesc = _state.value.latestSignal?.m1Snapshot?.regime?.label ?: "Normal Monitoring"
            voiceAssistant?.announceSessionOpening(
                environment = TradingEnvironment.DEMO,
                brokerName = info.broker,
                equity = info.equity,
                currency = info.currency,
                nextBasketSize = prog.nextBasketSize,
                marketSummary = mktDesc
            )
        }
    }

    suspend fun setConnectionMode(mode: ConnectionMode) = cycleMutex.withLock {
        if (_state.value.engineStatus == EngineStatus.ARMED_ACTIVE || _state.value.engineStatus == EngineStatus.ARMED_IDLE) {
            _state.update { it.copy(lastDecisionSummary = "Disarm trading engine before changing gateway mode.") }
            return@withLock
        }
        if (mode == ConnectionMode.SIMULATION && _state.value.activeEnvironment == TradingEnvironment.LIVE) {
            _state.update { it.copy(lastDecisionSummary = "Cannot use Simulation mode while LIVE environment is active.") }
            return@withLock
        }

        // Changing gateway mode invalidates all previous authorizations
        pendingPreflights.clear()
        val clearedAuths = CoordinatorRuntimeState.defaultAuthorizations()
        repository.setConnectionMode(mode)
        _state.update {
            it.copy(
                connectionMode = mode,
                connectionHealth = ConnectionHealthState.CONNECTING,
                operationalState = OperationalState.DISARMED,
                engineStatus = EngineStatus.DISARMED,
                isConnected = false,
                isAccountVerified = false,
                liveActivationConfirmed = false,
                authorizations = clearedAuths,
                accountRuntime = null,
                lastVerificationReport = null,
                pendingAuthorizationPreflight = null,
                activeFaultMessage = null,
                lastDecisionSummary = "Switched gateway mode to ${mode.name} (DISARMED). Verify account before authorizing execution."
            )
        }

        val env = _state.value.activeEnvironment
        val profile = repository.getAccountProfile(env)
        if (mode == ConnectionMode.MT5_BRIDGE) {
            syncRemoteBridgeEndpoint(env)
        }
        val gateway = activeGateway()
        val healthInfo = gateway.checkHealth().getOrNull()
        val report = accountManager.verifyProfile(profile, gateway)
        val riskConfig = repository.getRiskConfigSnapshot()
        val currencyAligned = report.runtimeInfo?.currency?.equals(riskConfig.confirmedCurrency, ignoreCase = true) ?: false
        val health = resolveHealthState(report, env, EngineStatus.DISARMED, null, isRecovering = false)
        val opState = resolveOperationalState(env, EngineStatus.DISARMED, clearedAuths, report, null, false)
        val updatedTelemetries = updateProfileTelemetryMap(
            currentMap = _state.value.profileTelemetries,
            env = env,
            report = report,
            auth = clearedAuths[env]!!,
            gatewayIsSimulated = gateway.isSimulated
        )
        _state.update {
            it.copy(
                connectionHealth = health,
                operationalState = opState,
                isConnected = report.terminalConnected,
                isAccountVerified = report.passed,
                profileTelemetries = updatedTelemetries,
                accountRuntime = report.runtimeInfo,
                bridgeHealth = healthInfo,
                lastVerificationReport = report,
                currencyConfirmedForActiveSession = currencyAligned,
                lastDecisionSummary = report.summaryMessage
            )
        }
        updateHeartbeats(timeProviderMs())
        refreshMarketSnapshotInternal(emitStep = (mode == ConnectionMode.SIMULATION))
        notifyServiceState()
    }

    suspend fun testBridgeHealth(targetEnv: TradingEnvironment = _state.value.activeEnvironment): Result<BridgeHealthInfo> = cycleMutex.withLock {
        syncRemoteBridgeEndpoint(targetEnv)
        val healthRes = remoteBridgeGateway.checkHealth()
        if (healthRes.isSuccess) {
            val h = healthRes.getOrThrow()
            val statusRes = if (remoteBridgeGateway.hasApiToken()) remoteBridgeGateway.fetchBridgeStatus().getOrNull() else null
            val merged = statusRes ?: h
            _state.update {
                it.copy(
                    bridgeHealth = merged,
                    lastDecisionSummary = "Bridge /health OK (MT5 init=${merged.mt5Initialized}, conn=${merged.mt5Connected}, armed=${merged.executionArmed}, mode=${merged.mode ?: "STANDARD"})",
                    lastExecutionDiagnostic = null
                )
            }
            Result.success(merged)
        } else {
            val errMsg = healthRes.exceptionOrNull()?.message ?: "Bridge health check failed"
            _state.update {
                it.copy(
                    bridgeHealth = BridgeHealthInfo(reachable = false, status = "unreachable", errorMessage = errMsg),
                    lastExecutionDiagnostic = errMsg,
                    lastDecisionSummary = errMsg
                )
            }
            Result.failure(healthRes.exceptionOrNull() ?: IllegalStateException(errMsg))
        }
    }

    suspend fun setAutoExecutionEnabled(enabled: Boolean) = cycleMutex.withLock {
        repository.setAutoExecutionEnabled(enabled)
        _state.update {
            it.copy(
                autoExecutionEnabled = enabled,
                lastDecisionSummary = if (enabled) {
                    "Automatic trade execution ENABLED (executes automatically when ARMED)."
                } else {
                    "Automatic trade execution PAUSED (signals remain ACCEPTED until you manually execute or cancel)."
                }
            )
        }
        repository.logEvent(
            category = LogCategory.SYSTEM,
            level = LogLevel.INFO,
            message = if (enabled) "Auto execution ENABLED" else "Auto execution DISABLED (Manual mode)",
            details = "Signals will ${if (enabled) "execute automatically when armed" else "await explicit manual execution click"}",
            source = "OPERATOR"
        )
    }

    /**
     * Verifies either DEMO or LIVE account independently without changing execution authorization.
     */
    suspend fun verifyProfile(targetEnv: TradingEnvironment = _state.value.activeEnvironment): VerificationReport = cycleMutex.withLock {
        val profile = repository.getAccountProfile(targetEnv)
        val gateway = if (targetEnv == _state.value.activeEnvironment) activeGateway() else gatewayForProfileVerify(targetEnv)
        if (!gateway.isSimulated) {
            syncRemoteBridgeEndpoint(targetEnv)
        }
        val healthInfo = gateway.checkHealth().getOrNull()
        val report = accountManager.verifyProfile(profile, gateway)
        val riskConfig = repository.getRiskConfigSnapshot()
        val now = timeProviderMs()

        var auths = _state.value.authorizations
        val existingAuth = auths[targetEnv]
        var engineStatus = _state.value.engineStatus
        var faultMsg = _state.value.activeFaultMessage

        // Account isolation: if verification failed or identity changed on an authorized profile, immediately disarm!
        if (existingAuth?.isAuthorized == true) {
            val currentIdentity = report.runtimeInfo?.toIdentity(targetEnv)
            if (!report.passed || currentIdentity == null || !currentIdentity.matches(existingAuth.authorizedIdentity)) {
                auths = auths.toMutableMap().apply {
                    put(
                        targetEnv,
                        AccountExecutionAuthorization(
                            environment = targetEnv,
                            isAuthorized = false,
                            authorizedIdentity = null,
                            authorizedAtMs = null,
                            lastStatusNote = "DISARMED: Verification failed or identity changed"
                        )
                    )
                }
                if (targetEnv == _state.value.activeEnvironment) {
                    engineStatus = EngineStatus.DISARMED
                }
                repository.logEvent(
                    category = LogCategory.ACCOUNT,
                    level = LogLevel.WARNING,
                    message = "${targetEnv.name} auto-disarmed during verification",
                    details = report.summaryMessage,
                    source = "JARVIS"
                )
                alertDispatcher?.dispatch(
                    AlertEventKind.EMERGENCY_DISARM,
                    "${targetEnv.name} auto-disarmed during verification: ${report.summaryMessage}"
                )
            }
        }

        if (targetEnv == _state.value.activeEnvironment) {
            faultMsg = if (report.passed) null else report.summaryMessage
            if (!report.passed) {
                engineStatus = EngineStatus.FAULT_HALTED
            } else if (engineStatus == EngineStatus.FAULT_HALTED) {
                engineStatus = EngineStatus.DISARMED
            }
        }

        val updatedTelemetries = updateProfileTelemetryMap(
            currentMap = _state.value.profileTelemetries,
            env = targetEnv,
            report = report,
            auth = auths[targetEnv]!!,
            gatewayIsSimulated = gateway.isSimulated
        )

        if (targetEnv == _state.value.activeEnvironment) {
            val currencyAligned = report.runtimeInfo?.currency?.equals(riskConfig.confirmedCurrency, ignoreCase = true) ?: false
            val health = resolveHealthState(report, targetEnv, engineStatus, faultMsg, isRecovering = false)
            val opState = resolveOperationalState(targetEnv, engineStatus, auths, report, faultMsg, false)
            _state.update {
                it.copy(
                    connectionHealth = health,
                    operationalState = opState,
                    engineStatus = engineStatus,
                    isConnected = report.terminalConnected,
                    isAccountVerified = report.passed,
                    liveActivationConfirmed = auths[TradingEnvironment.LIVE]?.isAuthorized == true,
                    authorizations = auths,
                    profileTelemetries = updatedTelemetries,
                    accountRuntime = report.runtimeInfo,
                    lastVerificationReport = report,
                    currencyConfirmedForActiveSession = currencyAligned,
                    activeFaultMessage = faultMsg,
                    lastDecisionSummary = report.summaryMessage
                )
            }
        } else {
            _state.update {
                it.copy(
                    authorizations = auths,
                    liveActivationConfirmed = auths[TradingEnvironment.LIVE]?.isAuthorized == true,
                    profileTelemetries = updatedTelemetries,
                    lastDecisionSummary = "${targetEnv.name} profile check: ${report.summaryMessage}"
                )
            }
        }

        updateHeartbeats(now)
        notifyServiceState()
        repository.logEvent(
            category = LogCategory.ACCOUNT,
            level = if (report.passed) LogLevel.INFO else LogLevel.ERROR,
            message = "Account verification (${targetEnv.name}): ${if (report.passed) "PASSED" else "FAILED"}",
            details = report.summaryMessage,
            source = "BROKER"
        )
        return@withLock report
    }

    suspend fun verifyActiveProfile(): VerificationReport = verifyProfile(_state.value.activeEnvironment)

    /**
     * Called whenever profile login/server/broker/password are modified so stale authorization is invalidated immediately.
     */
    suspend fun invalidateAuthorizationOnProfileChange(environment: TradingEnvironment) = cycleMutex.withLock {
        pendingPreflights.remove(environment)
        val cur = _state.value
        val updatedAuths = cur.authorizations.toMutableMap().apply {
            put(
                environment,
                AccountExecutionAuthorization(
                    environment = environment,
                    isAuthorized = false,
                    authorizedIdentity = null,
                    authorizedAtMs = null,
                    lastStatusNote = "DISARMED: Account profile modified — fresh verification & authorization required"
                )
            )
        }
        val resetTelemetry = cur.profileTelemetries.toMutableMap().apply {
            val prev = get(environment) ?: ProfileTelemetry(environment)
            put(
                environment,
                prev.copy(
                    verifiedIdentity = null,
                    lastVerificationReport = null,
                    authorization = updatedAuths[environment]!!
                )
            )
        }
        val shouldDisarmEngine = cur.activeEnvironment == environment
        val nextEngineStatus = if (shouldDisarmEngine) EngineStatus.DISARMED else cur.engineStatus
        val nextOpState = if (shouldDisarmEngine) {
            resolveOperationalState(cur.activeEnvironment, nextEngineStatus, updatedAuths, null, cur.activeFaultMessage, false)
        } else {
            cur.operationalState
        }
        _state.update {
            it.copy(
                engineStatus = nextEngineStatus,
                operationalState = nextOpState,
                isAccountVerified = if (shouldDisarmEngine) false else it.isAccountVerified,
                liveActivationConfirmed = updatedAuths[TradingEnvironment.LIVE]?.isAuthorized == true,
                authorizations = updatedAuths,
                profileTelemetries = resetTelemetry,
                lastVerificationReport = if (shouldDisarmEngine) null else it.lastVerificationReport,
                pendingAuthorizationPreflight = null,
                lastDecisionSummary = "${environment.name} account credentials updated — execution DISARMED until re-verified & authorized."
            )
        }
        notifyServiceState()
    }

    /**
     * Manual Execution Control Steps 1..7:
     * Connects to MT5, verifies exact login/broker/server, verifies Demo vs Live, checks trading permissions
     * & market data, validates risk settings & margin, reconciles existing positions & pending orders,
     * and builds the risk/identity summary for explicit operator confirmation.
     * Does NOT authorize execution yet!
     */
    suspend fun prepareExecutionAuthorization(targetEnvironment: TradingEnvironment): AuthorizationPreflightReport = cycleMutex.withLock {
        val profile = repository.getAccountProfile(targetEnvironment)
        val riskConfig = repository.getRiskConfigSnapshot()
        val persistedBasket = repository.getActiveBasketSnapshot()
        val gateway = if (targetEnvironment == TradingEnvironment.LIVE) remoteBridgeGateway else activeGateway()

        val preflight = accountManager.prepareAuthorizationPreflight(
            targetEnvironment = targetEnvironment,
            profile = profile,
            riskConfig = riskConfig,
            persistedActiveBasket = persistedBasket,
            gateway = gateway,
            nowMs = timeProviderMs()
        )
        pendingPreflights[targetEnvironment] = preflight

        val cur = _state.value
        val authForTarget = cur.authorizations[targetEnvironment] ?: AccountExecutionAuthorization(targetEnvironment)
        val verifiedReport = if (preflight.runtimeInfo != null) {
            VerificationReport(
                environment = targetEnvironment,
                passed = preflight.passed,
                checks = preflight.steps,
                runtimeInfo = preflight.runtimeInfo,
                summaryMessage = preflight.summaryMessage,
                verifiedAtMs = preflight.preparedAtMs,
                terminalAvailable = preflight.runtimeInfo.terminalAvailable,
                terminalConnected = preflight.runtimeInfo.terminalConnected,
                accountAuthenticated = preflight.verifiedIdentity != null,
                accountIdentityVerified = preflight.verifiedIdentity != null,
                brokerIdentityVerified = preflight.verifiedIdentity != null,
                marketDataCurrent = preflight.steps.getOrNull(3)?.passed == true,
                tradePermissionsVerified = preflight.steps.getOrNull(3)?.passed == true
            )
        } else null

        val updatedTelemetries = cur.profileTelemetries.toMutableMap().apply {
            put(
                targetEnvironment,
                ProfileTelemetry(
                    environment = targetEnvironment,
                    connectionLabel = if (preflight.runtimeInfo?.terminalConnected == true) "CONNECTED" else "DISCONNECTED",
                    isConnected = preflight.runtimeInfo?.terminalConnected == true,
                    verifiedIdentity = preflight.verifiedIdentity,
                    runtimeInfo = preflight.runtimeInfo,
                    lastVerificationReport = verifiedReport ?: get(targetEnvironment)?.lastVerificationReport,
                    lastVerifiedMs = if (preflight.passed) preflight.preparedAtMs else get(targetEnvironment)?.lastVerifiedMs,
                    authorization = authForTarget
                )
            )
        }

        _state.update {
            it.copy(
                profileTelemetries = updatedTelemetries,
                pendingAuthorizationPreflight = preflight,
                lastDecisionSummary = preflight.summaryMessage
            )
        }
        return@withLock preflight
    }

    fun dismissPendingAuthorizationPreflight() {
        _state.update { it.copy(pendingAuthorizationPreflight = null) }
    }

    /**
     * Manual Execution Control Steps 8..9:
     * Requires prior passing 7-step preflight + explicit operator confirmation
     * (and exact typed "ENABLE LIVE TRADING" for LIVE).
     * Activates autonomous execution ONLY for the selected, verified account identity.
     */
    suspend fun confirmExecutionAuthorization(
        targetEnvironment: TradingEnvironment,
        typedConfirmation: String = ""
    ): Result<AccountExecutionAuthorization> = cycleMutex.withLock {
        if (targetEnvironment == TradingEnvironment.LIVE && typedConfirmation.trim() != "ENABLE LIVE TRADING") {
            return@withLock Result.failure(
                IllegalArgumentException("Confirmation text must match 'ENABLE LIVE TRADING' exactly.")
            )
        }

        val profile = repository.getAccountProfile(targetEnvironment)
        val riskConfig = repository.getRiskConfigSnapshot()
        val activeBasket = repository.getActiveBasketSnapshot()
        val gateway = if (targetEnvironment == TradingEnvironment.LIVE) remoteBridgeGateway else activeGateway()

        // Re-verify fresh state right before arming (never rely on stale preflight alone)
        val freshPreflight = accountManager.prepareAuthorizationPreflight(
            targetEnvironment = targetEnvironment,
            profile = profile,
            riskConfig = riskConfig,
            persistedActiveBasket = activeBasket,
            gateway = gateway,
            nowMs = timeProviderMs()
        )
        if (!freshPreflight.passed || freshPreflight.verifiedIdentity == null || freshPreflight.runtimeInfo == null) {
            // Stay disarmed if verification fails
            val disarmedAuth = AccountExecutionAuthorization(
                environment = targetEnvironment,
                isAuthorized = false,
                lastStatusNote = "DISARMED: ${freshPreflight.summaryMessage}"
            )
            _state.update { cur ->
                val map = cur.authorizations.toMutableMap().apply { put(targetEnvironment, disarmedAuth) }
                cur.copy(
                    authorizations = map,
                    engineStatus = EngineStatus.DISARMED,
                    operationalState = OperationalState.DISARMED,
                    pendingAuthorizationPreflight = freshPreflight,
                    lastDecisionSummary = "Authorization blocked: ${freshPreflight.summaryMessage}"
                )
            }
            return@withLock Result.failure(IllegalStateException(freshPreflight.summaryMessage))
        }

        // Verify previously prepared identity matches fresh identity (prevent silent mid-flow account swap)
        val priorPreflight = pendingPreflights[targetEnvironment]
        if (priorPreflight?.verifiedIdentity != null && !priorPreflight.verifiedIdentity.matches(freshPreflight.verifiedIdentity)) {
            val mismatchMsg = "Account identity changed during authorization flow (${priorPreflight.verifiedIdentity.login} -> ${freshPreflight.verifiedIdentity.login}). Remaining DISARMED."
            _state.update {
                it.copy(
                    engineStatus = EngineStatus.DISARMED,
                    operationalState = OperationalState.DISARMED,
                    pendingAuthorizationPreflight = null,
                    lastDecisionSummary = mismatchMsg
                )
            }
            return@withLock Result.failure(IllegalStateException(mismatchMsg))
        }

        // Enforce environment isolation when activating target
        val otherEnv = if (targetEnvironment == TradingEnvironment.DEMO) TradingEnvironment.LIVE else TradingEnvironment.DEMO
        if (activeBasket != null && activeBasket.environment != targetEnvironment) {
            return@withLock Result.failure(
                IllegalStateException("Open ${activeBasket.environment.name} basket ${activeBasket.basketId} prevents authorizing ${targetEnvironment.name}.")
            )
        }

        // Synchronize arming with Windows MT5 Bridge via POST /api/v1/execution/arm
        var latestBridgeStatus: BridgeExecutionStatus? = null
        var latestBridgeHealth: BridgeHealthInfo? = null
        if (!gateway.isSimulated) {
            syncRemoteBridgeEndpoint(targetEnvironment)
            val healthRes = gateway.checkHealth()
            if (healthRes.isFailure) {
                val msg = "Bridge health check failed before arming: ${healthRes.exceptionOrNull()?.message}"
                _state.update { it.copy(lastDecisionSummary = msg, lastExecutionDiagnostic = msg) }
                return@withLock Result.failure(IllegalStateException(msg))
            }
            val bridgeHealth = healthRes.getOrThrow()
            latestBridgeHealth = bridgeHealth
            if (!bridgeHealth.reachable || !bridgeHealth.mt5Initialized || !bridgeHealth.mt5Connected) {
                val msg = "Bridge terminal is not ready (status=${bridgeHealth.status}, init=${bridgeHealth.mt5Initialized}, conn=${bridgeHealth.mt5Connected})."
                _state.update { it.copy(bridgeHealth = bridgeHealth, lastDecisionSummary = msg, lastExecutionDiagnostic = msg) }
                return@withLock Result.failure(IllegalStateException(msg))
            }
            if (bridgeHealth.mode.equals("DEMO_ONLY", ignoreCase = true) && targetEnvironment == TradingEnvironment.LIVE) {
                val msg = "Bridge is running in DEMO_ONLY mode; LIVE trading authorization is blocked."
                _state.update { it.copy(bridgeHealth = bridgeHealth, lastDecisionSummary = msg, lastExecutionDiagnostic = msg) }
                return@withLock Result.failure(IllegalStateException(msg))
            }
            val loginLong = freshPreflight.verifiedIdentity.login.trim().toLongOrNull()
                ?: return@withLock Result.failure(
                    IllegalArgumentException("MT5 login '${freshPreflight.verifiedIdentity.login}' must be numeric to arm bridge execution.")
                )
            val armRes = gateway.armExecution(
                environment = targetEnvironment,
                login = loginLong,
                server = freshPreflight.verifiedIdentity.server
            )
            if (armRes.isFailure) {
                val msg = "Bridge /api/v1/execution/arm rejected: ${armRes.exceptionOrNull()?.message}"
                _state.update { it.copy(bridgeHealth = bridgeHealth, lastDecisionSummary = msg, lastExecutionDiagnostic = msg) }
                return@withLock Result.failure(IllegalStateException(msg))
            }
            val armStatus = armRes.getOrThrow()
            if (!armStatus.armed) {
                val msg = "Bridge refused to arm execution: ${armStatus.message ?: "execution_armed=false"}"
                _state.update { it.copy(bridgeHealth = bridgeHealth, bridgeExecutionStatus = armStatus, lastDecisionSummary = msg, lastExecutionDiagnostic = msg) }
                return@withLock Result.failure(IllegalStateException(msg))
            }
            latestBridgeStatus = gateway.fetchExecutionStatus().getOrNull() ?: armStatus
            if (latestBridgeStatus.mode.equals("DEMO_ONLY", ignoreCase = true) && targetEnvironment == TradingEnvironment.LIVE) {
                gateway.disarmExecution()
                val msg = "Bridge confirmed DEMO_ONLY mode; LIVE trading cannot remain armed."
                return@withLock Result.failure(IllegalStateException(msg))
            }
            if (!latestBridgeStatus.armed) {
                val msg = "Bridge /api/v1/execution/status returned DISARMED immediately after arm request."
                _state.update { it.copy(bridgeExecutionStatus = latestBridgeStatus, lastDecisionSummary = msg, lastExecutionDiagnostic = msg) }
                return@withLock Result.failure(IllegalStateException(msg))
            }
        } else {
            val loginLong = freshPreflight.verifiedIdentity.login.trim().toLongOrNull() ?: 12345678L
            latestBridgeStatus = gateway.armExecution(targetEnvironment, loginLong, freshPreflight.verifiedIdentity.server).getOrNull()
        }

        val now = timeProviderMs()
        val nextConnectionMode = if (targetEnvironment == TradingEnvironment.LIVE) {
            ConnectionMode.MT5_BRIDGE
        } else {
            _state.value.connectionMode
        }
        if (nextConnectionMode != _state.value.connectionMode) {
            repository.setConnectionMode(nextConnectionMode)
        }
        repository.setActiveEnvironmentPersisted(
            targetEnvironment,
            "Authorized ${targetEnvironment.name} auto execution for ${freshPreflight.verifiedIdentity.login} @ ${freshPreflight.verifiedIdentity.server}"
        )

        val grantedAuth = AccountExecutionAuthorization(
            environment = targetEnvironment,
            isAuthorized = true,
            authorizedIdentity = freshPreflight.verifiedIdentity,
            authorizedAtMs = now,
            lastStatusNote = if (targetEnvironment == TradingEnvironment.LIVE) "LIVE AUTO EXECUTING" else "DEMO AUTO EXECUTING"
        )
        val clearedOtherAuth = AccountExecutionAuthorization(
            environment = otherEnv,
            isAuthorized = false,
            authorizedIdentity = null,
            authorizedAtMs = null,
            lastStatusNote = "DISARMED (Isolated from ${targetEnvironment.name})"
        )
        val newAuths = mapOf(
            targetEnvironment to grantedAuth,
            otherEnv to clearedOtherAuth
        )

        val armedStatus = if (activeBasket != null) EngineStatus.ARMED_ACTIVE else EngineStatus.ARMED_IDLE
        val opState = if (targetEnvironment == TradingEnvironment.LIVE) {
            OperationalState.LIVE_AUTO_EXECUTING
        } else {
            OperationalState.DEMO_AUTO_EXECUTING
        }
        val report = VerificationReport(
            environment = targetEnvironment,
            passed = true,
            checks = freshPreflight.steps,
            runtimeInfo = freshPreflight.runtimeInfo,
            summaryMessage = "Verified & Authorized: ${freshPreflight.verifiedIdentity.login} @ ${freshPreflight.verifiedIdentity.server}",
            verifiedAtMs = now,
            terminalAvailable = freshPreflight.runtimeInfo.terminalAvailable,
            terminalConnected = freshPreflight.runtimeInfo.terminalConnected,
            accountAuthenticated = true,
            accountIdentityVerified = true,
            brokerIdentityVerified = true,
            marketDataCurrent = true,
            tradePermissionsVerified = true
        )

        val updatedTelemetries = _state.value.profileTelemetries.toMutableMap().apply {
            put(
                targetEnvironment,
                ProfileTelemetry(
                    environment = targetEnvironment,
                    connectionLabel = "CONNECTED",
                    isConnected = true,
                    verifiedIdentity = freshPreflight.verifiedIdentity,
                    runtimeInfo = freshPreflight.runtimeInfo,
                    lastVerificationReport = report,
                    lastVerifiedMs = now,
                    authorization = grantedAuth
                )
            )
            val otherPrev = get(otherEnv) ?: ProfileTelemetry(otherEnv)
            put(otherEnv, otherPrev.copy(authorization = clearedOtherAuth))
        }

        pendingPreflights.remove(targetEnvironment)
        val health = resolveHealthState(report, targetEnvironment, armedStatus, null, isRecovering = false)
        _state.update {
            it.copy(
                activeEnvironment = targetEnvironment,
                connectionMode = nextConnectionMode,
                connectionHealth = health,
                operationalState = opState,
                engineStatus = armedStatus,
                isConnected = true,
                isAccountVerified = true,
                liveActivationConfirmed = targetEnvironment == TradingEnvironment.LIVE,
                authorizations = newAuths,
                profileTelemetries = updatedTelemetries,
                accountRuntime = freshPreflight.runtimeInfo,
                bridgeHealth = latestBridgeHealth ?: it.bridgeHealth,
                bridgeExecutionStatus = latestBridgeStatus ?: it.bridgeExecutionStatus,
                lastVerificationReport = report,
                pendingAuthorizationPreflight = null,
                activeFaultMessage = null,
                lastExecutionDiagnostic = null,
                lastDecisionSummary = "${opState.label} authorized for ${freshPreflight.verifiedIdentity.login} @ ${freshPreflight.verifiedIdentity.server}."
            )
        }
        updateHeartbeats(now)
        notifyServiceState()

        repository.logEvent(
            category = LogCategory.ACCOUNT,
            level = if (targetEnvironment == TradingEnvironment.LIVE) LogLevel.WARNING else LogLevel.INFO,
            message = "${opState.label} authorized by operator",
            details = "Login=${freshPreflight.verifiedIdentity.login}, Broker=${freshPreflight.verifiedIdentity.broker}, Server=${freshPreflight.verifiedIdentity.server}",
            source = "OPERATOR"
        )
        return@withLock Result.success(grantedAuth)
    }

    /**
     * Independent DISARM control for DEMO or LIVE.
     * Prevents new entries immediately, does NOT close existing open positions,
     * and preserves SL / trailing / adaptive protection on existing positions.
     */
    suspend fun disarmEnvironment(
        targetEnvironment: TradingEnvironment,
        reason: String = "Operator triggered DISARM ${targetEnvironment.name}"
    ) = cycleMutex.withLock {
        val cur = _state.value
        val now = timeProviderMs()
        val gateway = if (targetEnvironment == cur.activeEnvironment) activeGateway() else gatewayForProfileVerify(targetEnvironment)
        if (!gateway.isSimulated) {
            syncRemoteBridgeEndpoint(targetEnvironment)
        }
        val bridgeDisarmStatus = gateway.disarmExecution().getOrNull()

        val disarmedAuth = AccountExecutionAuthorization(
            environment = targetEnvironment,
            isAuthorized = false,
            authorizedIdentity = null,
            authorizedAtMs = null,
            lastStatusNote = "DISARMED"
        )
        val updatedAuths = cur.authorizations.toMutableMap().apply { put(targetEnvironment, disarmedAuth) }
        val updatedTelemetries = cur.profileTelemetries.toMutableMap().apply {
            val prev = get(targetEnvironment) ?: ProfileTelemetry(targetEnvironment)
            put(targetEnvironment, prev.copy(authorization = disarmedAuth))
        }

        val affectsActive = cur.activeEnvironment == targetEnvironment
        val nextEngineStatus = if (affectsActive) EngineStatus.DISARMED else cur.engineStatus
        val nextHealth = if (affectsActive) {
            resolveHealthState(cur.lastVerificationReport, targetEnvironment, EngineStatus.DISARMED, cur.activeFaultMessage, false)
        } else cur.connectionHealth
        val nextOpState = if (affectsActive) {
            resolveOperationalState(targetEnvironment, EngineStatus.DISARMED, updatedAuths, cur.lastVerificationReport, cur.activeFaultMessage, false)
        } else cur.operationalState

        val activeBasket = repository.getActiveBasketSnapshot()
        val openNote = if (activeBasket != null && activeBasket.environment == targetEnvironment) {
            " Existing basket ${activeBasket.basketId} remains protected."
        } else ""

        _state.update {
            it.copy(
                engineStatus = nextEngineStatus,
                connectionHealth = nextHealth,
                operationalState = nextOpState,
                liveActivationConfirmed = updatedAuths[TradingEnvironment.LIVE]?.isAuthorized == true,
                authorizations = updatedAuths,
                profileTelemetries = updatedTelemetries,
                bridgeExecutionStatus = bridgeDisarmStatus ?: it.bridgeExecutionStatus?.copy(armed = false),
                lastDecisionSummary = "${targetEnvironment.name} DISARMED: New entries blocked immediately.$openNote"
            )
        }
        updateHeartbeats(now)
        notifyServiceState()
        val wasAuthorized = cur.isAuthorizedFor(targetEnvironment)
        repository.logEvent(
            category = LogCategory.SYSTEM,
            level = LogLevel.INFO,
            message = "DISARM ${targetEnvironment.name} executed",
            details = "$reason.$openNote",
            source = "OPERATOR"
        )
        if (wasAuthorized) {
            alertDispatcher?.dispatch(
                AlertEventKind.EMERGENCY_DISARM,
                "${targetEnvironment.name} execution disarmed: $reason.$openNote"
            )
        }
    }

    suspend fun disarmDemo() = disarmEnvironment(TradingEnvironment.DEMO, "Operator clicked DISARM DEMO")

    suspend fun disarmLive() = disarmEnvironment(TradingEnvironment.LIVE, "Operator clicked DISARM LIVE")

    suspend fun disarmTradingEngine() = disarmEnvironment(_state.value.activeEnvironment, "Operator disarmed active environment")

    suspend fun confirmAccountCurrency(currency: String) = cycleMutex.withLock {
        val current = repository.getRiskConfigSnapshot()
        repository.saveRiskConfig(current.copy(confirmedCurrency = currency.uppercase()))
        _state.update {
            it.copy(
                currencyConfirmedForActiveSession = true,
                lastDecisionSummary = "Risk limits aligned with broker account currency ${currency.uppercase()}"
            )
        }
    }

    suspend fun checkEnvironmentSwitchEligibility(target: TradingEnvironment): String? {
        val activeBasket = repository.getActiveBasketSnapshot()
        val gateway = if (target == TradingEnvironment.LIVE) remoteBridgeGateway else activeGateway()
        return accountManager.canSwitchEnvironment(target, activeBasket, gateway)
    }

    /**
     * Switches active viewed/connected environment after zero-exposure verification.
     * NEVER automatically authorizes execution (always invalidates prior authorization & stays DISARMED).
     */
    suspend fun switchEnvironment(target: TradingEnvironment): EnvironmentSwitchResult = cycleMutex.withLock {
        if (_state.value.engineStatus == EngineStatus.ARMED_ACTIVE || _state.value.engineStatus == EngineStatus.ARMED_IDLE) {
            return@withLock EnvironmentSwitchResult.Blocked("Disarm the trading engine before switching environments.")
        }
        val activeBasket = repository.getActiveBasketSnapshot()
        val targetGateway = if (target == TradingEnvironment.LIVE) remoteBridgeGateway else activeGateway()
        val result = accountManager.executeEnvironmentSwitch(target, activeBasket, targetGateway)

        // Switching accounts/environments ALWAYS invalidates previous authorizations
        val clearedAuths = CoordinatorRuntimeState.defaultAuthorizations()
        pendingPreflights.clear()

        when (result) {
            is EnvironmentSwitchResult.Blocked -> {
                repository.logEvent(LogCategory.ACCOUNT, LogLevel.WARNING, "Environment switch blocked", result.reason, "JARVIS")
                _state.update {
                    it.copy(
                        authorizations = clearedAuths,
                        liveActivationConfirmed = false,
                        lastDecisionSummary = result.reason
                    )
                }
            }
            is EnvironmentSwitchResult.Success -> {
                val riskConfig = repository.getRiskConfigSnapshot()
                val currencyAligned = result.report.runtimeInfo?.currency?.equals(riskConfig.confirmedCurrency, ignoreCase = true) ?: false
                val nextMode = if (target == TradingEnvironment.LIVE) ConnectionMode.MT5_BRIDGE else _state.value.connectionMode
                if (nextMode != _state.value.connectionMode) {
                    repository.setConnectionMode(nextMode)
                }
                val health = resolveHealthState(result.report, target, EngineStatus.DISARMED, null, isRecovering = false)
                val opState = resolveOperationalState(target, EngineStatus.DISARMED, clearedAuths, result.report, null, false)
                val updatedTelemetries = updateProfileTelemetryMap(
                    currentMap = _state.value.profileTelemetries,
                    env = target,
                    report = result.report,
                    auth = clearedAuths[target]!!,
                    gatewayIsSimulated = targetGateway.isSimulated
                )
                _state.update {
                    it.copy(
                        activeEnvironment = target,
                        connectionMode = nextMode,
                        engineStatus = EngineStatus.DISARMED,
                        operationalState = opState,
                        isConnected = result.report.terminalConnected,
                        isAccountVerified = result.report.passed,
                        liveActivationConfirmed = false,
                        authorizations = clearedAuths,
                        profileTelemetries = updatedTelemetries,
                        connectionHealth = health,
                        accountRuntime = result.report.runtimeInfo,
                        lastVerificationReport = result.report,
                        pendingAuthorizationPreflight = null,
                        currencyConfirmedForActiveSession = currencyAligned,
                        activeFaultMessage = null,
                        lastDecisionSummary = "Switched to ${target.name} (DISARMED). Explicit authorization required to execute."
                    )
                }
                repository.logEvent(
                    LogCategory.ACCOUNT,
                    LogLevel.INFO,
                    "Environment switched to ${target.name} (DISARMED)",
                    result.report.summaryMessage,
                    "BROKER"
                )
            }
        }
        updateHeartbeats(timeProviderMs())
        notifyServiceState()
        return@withLock result
    }

    /**
     * Convenience wrapper enforcing the exact 9-step Live authorization flow with "ENABLE LIVE TRADING".
     */
    suspend fun confirmLiveActivation(typedConfirmation: String): Result<Unit> {
        prepareExecutionAuthorization(TradingEnvironment.LIVE)
        return confirmExecutionAuthorization(TradingEnvironment.LIVE, typedConfirmation).map { Unit }
    }

    /**
     * Legacy Overview Arm button: enforces 9-step authorization (for DEMO confirms directly after 7-step preflight;
     * for LIVE rejects unless explicit "ENABLE LIVE TRADING" modal confirmation is completed).
     */
    suspend fun armTradingEngine(): Result<Unit> {
        val activeEnv = _state.value.activeEnvironment
        if (activeEnv == TradingEnvironment.LIVE && !_state.value.isAuthorizedFor(TradingEnvironment.LIVE)) {
            return Result.failure(IllegalStateException("Use ENABLE LIVE AUTO EXECUTION in Settings and type 'ENABLE LIVE TRADING'."))
        }
        val preflight = prepareExecutionAuthorization(activeEnv)
        if (!preflight.passed) {
            return Result.failure(IllegalStateException(preflight.summaryMessage))
        }
        return confirmExecutionAuthorization(activeEnv, "").map { Unit }
    }

    suspend fun selectChartTimeframe(timeframe: Timeframe) = cycleMutex.withLock {
        _state.update { it.copy(selectedChartTimeframe = timeframe) }
        refreshMarketSnapshotInternal(emitStep = false)
    }

    suspend fun clearFaultAndReconcile() = cycleMutex.withLock {
        _state.update {
            it.copy(
                activeFaultMessage = null,
                consecutiveExecutionFailures = 0,
                connectionHealth = ConnectionHealthState.RECOVERING,
                operationalState = OperationalState.RECOVERING
            )
        }
        initializeOnStartupInternal()
    }

    private suspend fun initializeOnStartupInternal() {
        val env = _state.value.activeEnvironment
        val profile = repository.getAccountProfile(env)
        val gateway = activeGateway()
        val report = accountManager.verifyProfile(profile, gateway)
        val clearedAuths = CoordinatorRuntimeState.defaultAuthorizations()
        val newEngineStatus = if (report.passed) EngineStatus.DISARMED else EngineStatus.FAULT_HALTED
        val faultMsg = if (report.passed) null else report.summaryMessage
        val health = resolveHealthState(report, env, newEngineStatus, faultMsg, isRecovering = false)
        val opState = resolveOperationalState(env, newEngineStatus, clearedAuths, report, faultMsg, false)
        val updatedTelemetries = updateProfileTelemetryMap(
            currentMap = _state.value.profileTelemetries,
            env = env,
            report = report,
            auth = clearedAuths[env]!!,
            gatewayIsSimulated = gateway.isSimulated
        )
        _state.update {
            it.copy(
                connectionHealth = health,
                operationalState = opState,
                engineStatus = newEngineStatus,
                isConnected = report.terminalConnected,
                isAccountVerified = report.passed,
                liveActivationConfirmed = false,
                authorizations = clearedAuths,
                profileTelemetries = updatedTelemetries,
                accountRuntime = report.runtimeInfo,
                lastVerificationReport = report,
                activeFaultMessage = faultMsg,
                lastDecisionSummary = report.summaryMessage
            )
        }
        notifyServiceState()
        val activePositions = repository.getActiveBasketSnapshot()?.positionCount ?: 0
        if (report.passed) {
            voiceAssistant?.announceRecoveryComplete(activePositions, "Fault cleared and state synchronized (DISARMED).")
        }
    }

    suspend fun generateDailyReportNow(): DailyReport = cycleMutex.withLock {
        val cur = _state.value
        val profile = repository.getAccountProfile(cur.activeEnvironment)
        val activeBasket = repository.getActiveBasketSnapshot()
        val report = dailyReportGenerator.generateManualOrScheduledNow(
            nowMs = timeProviderMs(),
            environment = cur.activeEnvironment,
            accountLogin = cur.accountRuntime?.login ?: profile.login,
            accountCurrency = cur.accountRuntime?.currency ?: profile.currency,
            displayCurrency = profile.displayCurrency,
            activeBasket = activeBasket,
            reconciliationStatus = cur.operationalState.label,
            isRecovered = false
        )
        _state.update { it.copy(latestDailyReport = report) }
        voiceAssistant?.announceDailyReport(report)
        return@withLock report
    }

    suspend fun runAutonomousCycle(advanceSimulatedMarket: Boolean = true) = cycleMutex.withLock {
        val now = timeProviderMs()
        refreshMarketSnapshotInternal(emitStep = advanceSimulatedMarket)
        evaluateDailyReportInternal(now)

        // Account Isolation Check: verify runtime account identity has not shifted unexpectedly
        val curAfterRefresh = _state.value
        val activeEnv = curAfterRefresh.activeEnvironment
        val activeAuth = curAfterRefresh.authorizations[activeEnv]
        val currentIdentity = curAfterRefresh.accountRuntime?.toIdentity(activeEnv)

        if (activeAuth?.isAuthorized == true) {
            val identityValid = currentIdentity != null &&
                activeAuth.authorizedIdentity != null &&
                activeAuth.environment == activeEnv &&
                currentIdentity.matches(activeAuth.authorizedIdentity) &&
                when (activeEnv) {
                    TradingEnvironment.DEMO -> !currentIdentity.isRealAccount
                    TradingEnvironment.LIVE -> currentIdentity.isRealAccount
                }

            if (!identityValid) {
                val mismatchDetail = "Account identity mismatch or verification lost on ${activeEnv.name} " +
                    "(Expected ${activeAuth.authorizedIdentity?.login}@${activeAuth.authorizedIdentity?.server}, " +
                    "Observed ${currentIdentity?.login}@${currentIdentity?.server}). Execution DISARMED immediately."
                forceDisarmOnIdentityChange(mismatchDetail, now)
                return@withLock
            }
        }

        val cur = _state.value
        val gateway = activeGateway()
        val symbol = cur.accountRuntime?.resolvedGoldSymbol ?: "XAUUSD"
        val accountCurrency = cur.accountRuntime?.currency ?: "USC"
        val riskConfig = repository.getRiskConfigSnapshot()
        val activeBasket = repository.getActiveBasketSnapshot()

        // Always sync live pending orders and open positions with the broker (even while DISARMED)
        val pendingOrdersRes = gateway.fetchPendingOrders(symbol)
        if (pendingOrdersRes.isSuccess) {
            _state.update { it.copy(synchronizedPendingOrders = pendingOrdersRes.getOrThrow()) }
        }

        cur.accountRuntime?.let { acct ->
            val effMinFreeMargin = CurrencyConverter.convert(riskConfig.minFreeMargin, riskConfig.riskReferenceCurrency, accountCurrency)
            val lowMarginLevel = acct.margin > 0.0 && acct.marginLevelPct < riskConfig.minMarginLevelPct * 1.25
            val lowFreeMargin = acct.freeMargin < effMinFreeMargin
            if (lowMarginLevel || lowFreeMargin) {
                alertDispatcher?.dispatch(
                    eventKind = AlertEventKind.MARGIN_WARNING,
                    summary = "Margin warning on ${activeEnv.name}: Level=${"%.1f".format(acct.marginLevelPct)}% (min ${riskConfig.minMarginLevelPct}%), Free=${"%.2f".format(acct.freeMargin)} $accountCurrency"
                )
            }
        }

        // Always protect and manage an existing open basket even when DISARMED (protection never sleeps!)
        if (activeBasket != null) {
            val posRes = gateway.fetchOpenPositions(symbol)
            if (posRes.isFailure) {
                triggerFault("Lost position feed while managing basket ${activeBasket.basketId}: ${posRes.exceptionOrNull()?.message}")
                return@withLock
            }
            val allPositions = posRes.getOrThrow()
            _state.update { it.copy(synchronizedPositions = allPositions) }
            val livePositions = allPositions.filter { it.basketId == activeBasket.basketId || it.symbol == activeBasket.symbol }
            if (livePositions.isEmpty()) {
                triggerFault("Reconciliation fault: Basket ${activeBasket.basketId} has 0 broker positions.")
                return@withLock
            }

            val updatedFromBroker = activeBasket.copy(positions = livePositions)
            val eval = trailingEngine.evaluate(updatedFromBroker, cur.latestSignal?.m1Snapshot)

            if (eval.adaptiveAssessment != null) {
                _state.update { it.copy(lastAdaptiveAssessment = eval.adaptiveAssessment) }
            }

            if (eval.shouldClose) {
                closeBasketInternal(
                    basket = eval.updatedBasket,
                    reason = eval.closeReason ?: "Exit rule triggered",
                    gateway = gateway
                )
            } else {
                repository.updateActiveBasketState(eval.updatedBasket)
                val statusLabel = when {
                    eval.updatedBasket.adaptiveExtensionsCount > activeBasket.adaptiveExtensionsCount ->
                        "Adaptive TP extended to +${"%.2f".format(eval.updatedBasket.adaptiveTarget)} $accountCurrency"
                    eval.updatedBasket.trailingActivated && !activeBasket.trailingActivated ->
                        "Trailing activated at +${"%.2f".format(eval.updatedBasket.highWaterProfit)} (Floor: +${"%.2f".format(eval.updatedBasket.protectedFloor)})"
                    eval.updatedBasket.trailingActivated ->
                        "Managing ${eval.updatedBasket.basketId} | Net: ${"%+.2f".format(eval.updatedBasket.netPnl)} $accountCurrency | Floor: +${"%.2f".format(eval.updatedBasket.protectedFloor)}"
                    else ->
                        "Managing ${eval.updatedBasket.basketId} | Net: ${"%+.2f".format(eval.updatedBasket.netPnl)} $accountCurrency | Stop: ${"%.2f".format(eval.updatedBasket.activeStopThreshold)}"
                }
                if (eval.updatedBasket.trailingActivated && !activeBasket.trailingActivated) {
                    alertDispatcher?.dispatch(
                        AlertEventKind.TRAILING_FLOOR_LOCKED,
                        "Basket ${eval.updatedBasket.basketId} trailing activated at +${"%.2f".format(eval.updatedBasket.highWaterProfit)} $accountCurrency (Floor +${"%.2f".format(eval.updatedBasket.protectedFloor)})"
                    )
                }
                val prefix = if (cur.isAuthorizedFor(activeEnv)) "" else "[DISARMED PROTECTION] "
                _state.update {
                    it.copy(
                        engineStatus = if (it.engineStatus == EngineStatus.ARMED_IDLE && it.isAuthorizedFor(activeEnv)) EngineStatus.ARMED_ACTIVE else it.engineStatus,
                        lastDecisionSummary = "$prefix$statusLabel"
                    )
                }
            }
            updateHeartbeats(now)
            return@withLock
        } else {
            val idlePosRes = gateway.fetchOpenPositions(symbol)
            if (idlePosRes.isSuccess) {
                _state.update { it.copy(synchronizedPositions = idlePosRes.getOrThrow()) }
            }
        }

        val signal = cur.latestSignal
        val quote = cur.latestQuote
        if (signal == null || quote == null) {
            updateHeartbeats(now)
            return@withLock
        }

        val alreadyFinalForSignal = cur.activeSignalForExecution?.signalId == signal.signalId &&
            cur.executionLifecycleState in setOf(
                ExecutionLifecycleState.EXECUTED,
                ExecutionLifecycleState.PARTIALLY_EXECUTED,
                ExecutionLifecycleState.CANCELLED,
                ExecutionLifecycleState.SUBMITTING
            )
        if (alreadyFinalForSignal) {
            updateHeartbeats(now)
            return@withLock
        }

        val progression = repository.getProgressionSnapshot()
        val alreadyProcessed = repository.isSignalAlreadyProcessed(signal.signalId) ||
            signal.signalId in inFlightOrSubmittedSignals
        val dailyPnl = computeTodayRealizedPnl()
        val closedHistory = repository.getClosedBasketsSnapshot()
        val perf = performanceCalculator.calculate(closedHistory)

        // Track explicit signal lifecycle progression before checking authorization/auto-execution
        if (signal.accepted && signal.direction != null) {
            _state.update {
                it.copy(
                    executionLifecycleState = ExecutionLifecycleState.VALIDATING,
                    activeSignalForExecution = signal
                )
            }
        }

        val riskResult = riskEngine.validatePreTrade(
            environment = cur.activeEnvironment,
            accountInfo = cur.accountRuntime,
            quote = quote,
            signal = signal,
            riskConfig = riskConfig,
            requestedPositionCount = progression.nextBasketSize,
            activeBasket = null,
            dailyRealizedPnl = dailyPnl,
            currentPeakToTroughDrawdown = perf.maxDrawdown,
            alreadyProcessedSignal = alreadyProcessed,
            hasActiveFault = cur.activeFaultMessage != null,
            gateway = gateway
        )
        _state.update { it.copy(lastRiskCheck = riskResult) }

        if (!riskResult.allowed || signal.direction == null) {
            if (!alreadyProcessed && !signal.accepted) {
                repository.recordRejectedSignal(
                    signalId = signal.signalId,
                    direction = signal.direction?.name ?: "WAIT",
                    score = signal.heuristicAlignmentScore,
                    reason = riskResult.rejectionReasons.firstOrNull() ?: "Waiting for valid setup"
                )
            }
            val marginOrDrawdownBlocked = riskResult.rejectionReasons.any {
                it.contains("margin", ignoreCase = true) ||
                    it.contains("equity", ignoreCase = true) ||
                    it.contains("drawdown", ignoreCase = true)
            }
            if (marginOrDrawdownBlocked) {
                alertDispatcher?.dispatch(
                    AlertEventKind.MARGIN_WARNING,
                    riskResult.rejectionReasons.firstOrNull {
                        it.contains("margin", ignoreCase = true) ||
                            it.contains("equity", ignoreCase = true) ||
                            it.contains("drawdown", ignoreCase = true)
                    } ?: "Margin or drawdown limit warning"
                )
            }
            val nextLifecycle = when {
                alreadyProcessed -> cur.executionLifecycleState
                signal.accepted && signal.direction != null -> ExecutionLifecycleState.REJECTED
                else -> ExecutionLifecycleState.NONE
            }
            _state.update {
                it.copy(
                    executionLifecycleState = nextLifecycle,
                    activeSignalForExecution = if (signal.accepted) signal else null,
                    engineStatus = if (it.isAuthorizedFor(activeEnv) && it.activeFaultMessage == null) EngineStatus.ARMED_IDLE else it.engineStatus,
                    lastDecisionSummary = riskResult.rejectionReasons.firstOrNull() ?: "Scanning Gold market — waiting"
                )
            }
            updateHeartbeats(now)
            return@withLock
        }

        // Signal passed all risk checks -> explicitly VALIDATED & ACCEPTED (Not Executed yet)
        _state.update {
            it.copy(
                executionLifecycleState = ExecutionLifecycleState.ACCEPTED,
                activeSignalForExecution = signal
            )
        }

        // Strict execution isolation check before submitting ANY order to MT5:
        // Must have explicit authorization for active environment AND matching verified identity AND ARMED engine status AND zero faults.
        val auth = cur.authorizations[activeEnv]
        val isAuthorizedForActive = auth != null &&
            auth.isAuthorized &&
            auth.environment == activeEnv &&
            currentIdentity != null &&
            auth.authorizedIdentity?.matches(currentIdentity) == true
        val armed = cur.engineStatus == EngineStatus.ARMED_IDLE || cur.engineStatus == EngineStatus.ARMED_ACTIVE
        val bridgeArmedOk = gateway.isSimulated || cur.bridgeExecutionStatus?.armed != false
        if (!isAuthorizedForActive || !armed || cur.activeFaultMessage != null || !bridgeArmedOk) {
            val holdReason = when {
                cur.activeFaultMessage != null -> "Signal ACCEPTED (Not Executed) — System fault halted"
                !bridgeArmedOk -> "Signal ACCEPTED (Not Executed) — MT5 bridge is DISARMED"
                else -> "Signal ACCEPTED (Not Executed) — ${activeEnv.name} execution DISARMED. Arm in Settings to execute."
            }
            _state.update { it.copy(lastDecisionSummary = holdReason) }
            updateHeartbeats(now)
            return@withLock
        }

        if (!cur.autoExecutionEnabled) {
            _state.update {
                it.copy(
                    executionLifecycleState = ExecutionLifecycleState.ACCEPTED,
                    activeSignalForExecution = signal,
                    lastDecisionSummary = "Signal ACCEPTED (${signal.direction.name}, Score ${signal.heuristicAlignmentScore}) — Auto-execution PAUSED. Tap Execute Signal to submit."
                )
            }
            updateHeartbeats(now)
            return@withLock
        }

        submitBasketForSignalInternal(
            signal = signal,
            quote = quote,
            activeEnv = activeEnv,
            symbol = symbol,
            accountCurrency = accountCurrency,
            riskConfig = riskConfig,
            positionCount = progression.nextBasketSize,
            gateway = gateway,
            triggerMode = "AUTO"
        )
    }

    /**
     * Explicit manual trigger to submit the currently ACCEPTED signal to MT5 Bridge.
     * Uses the exact same bridge pipeline, duplicate guard, and risk checks as Auto Execution.
     */
    suspend fun executeAcceptedSignalManually(): Result<BasketExecutionResult> = cycleMutex.withLock {
        val now = timeProviderMs()
        val cur = _state.value
        val activeEnv = cur.activeEnvironment
        val gateway = activeGateway()
        val signal = cur.activeSignalForExecution ?: cur.latestSignal
        if (signal == null || !signal.accepted || signal.direction == null) {
            val msg = "No accepted Gold trade signal is currently ready for manual execution."
            _state.update { it.copy(lastExecutionDiagnostic = msg, lastDecisionSummary = msg) }
            return@withLock Result.failure(IllegalStateException(msg))
        }

        val activeBasket = repository.getActiveBasketSnapshot()
        if (activeBasket != null) {
            val msg = "Cannot execute ${signal.signalId}: Basket ${activeBasket.basketId} is already active."
            _state.update { it.copy(lastExecutionDiagnostic = msg, lastDecisionSummary = msg) }
            return@withLock Result.failure(IllegalStateException(msg))
        }

        val auth = cur.authorizations[activeEnv]
        val currentIdentity = cur.accountRuntime?.toIdentity(activeEnv)
        val isAuthorizedForActive = auth != null &&
            auth.isAuthorized &&
            auth.environment == activeEnv &&
            currentIdentity != null &&
            auth.authorizedIdentity?.matches(currentIdentity) == true
        val armed = cur.engineStatus == EngineStatus.ARMED_IDLE || cur.engineStatus == EngineStatus.ARMED_ACTIVE
        if (!isAuthorizedForActive || !armed || cur.activeFaultMessage != null) {
            val msg = "Cannot execute signal: ${activeEnv.name} execution is DISARMED or faulted. Arm execution first."
            _state.update {
                it.copy(
                    executionLifecycleState = ExecutionLifecycleState.REJECTED,
                    lastExecutionDiagnostic = msg,
                    lastDecisionSummary = msg
                )
            }
            return@withLock Result.failure(BridgeGatewayException(BridgeErrorCategory.EXECUTION_DISARMED, null, msg))
        }

        if (!gateway.isSimulated) {
            syncRemoteBridgeEndpoint(activeEnv)
            val statusRes = gateway.fetchExecutionStatus()
            val bridgeStatus = statusRes.getOrNull()
            if (bridgeStatus != null) {
                _state.update { it.copy(bridgeExecutionStatus = bridgeStatus) }
                if (!bridgeStatus.armed) {
                    val msg = "Execution blocked: MT5 bridge reports DISARMED. Re-arm ${activeEnv.name} in Settings."
                    disarmLocallyOnBridgeDisarm(activeEnv, msg, now)
                    return@withLock Result.failure(BridgeGatewayException(BridgeErrorCategory.EXECUTION_DISARMED, 403, msg))
                }
            }
        }

        val riskConfig = repository.getRiskConfigSnapshot()
        val progression = repository.getProgressionSnapshot()
        val symbol = cur.accountRuntime?.resolvedGoldSymbol ?: "XAUUSD"
        val accountCurrency = cur.accountRuntime?.currency ?: "USC"
        val quote = cur.latestQuote
        val alreadyProcessed = repository.isSignalAlreadyProcessed(signal.signalId) ||
            signal.signalId in inFlightOrSubmittedSignals
        val dailyPnl = computeTodayRealizedPnl()
        val perf = performanceCalculator.calculate(repository.getClosedBasketsSnapshot())

        val riskResult = riskEngine.validatePreTrade(
            environment = activeEnv,
            accountInfo = cur.accountRuntime,
            quote = quote,
            signal = signal,
            riskConfig = riskConfig,
            requestedPositionCount = progression.nextBasketSize,
            activeBasket = null,
            dailyRealizedPnl = dailyPnl,
            currentPeakToTroughDrawdown = perf.maxDrawdown,
            alreadyProcessedSignal = alreadyProcessed,
            hasActiveFault = cur.activeFaultMessage != null,
            gateway = gateway
        )
        _state.update { it.copy(lastRiskCheck = riskResult) }
        if (!riskResult.allowed) {
            val msg = riskResult.rejectionReasons.firstOrNull() ?: "Pre-trade risk validation rejected manual execution."
            _state.update {
                it.copy(
                    executionLifecycleState = ExecutionLifecycleState.REJECTED,
                    lastExecutionDiagnostic = msg,
                    lastDecisionSummary = "Manual execution blocked: $msg"
                )
            }
            return@withLock Result.failure(IllegalStateException(msg))
        }

        val execResult = submitBasketForSignalInternal(
            signal = signal,
            quote = quote,
            activeEnv = activeEnv,
            symbol = symbol,
            accountCurrency = accountCurrency,
            riskConfig = riskConfig,
            positionCount = progression.nextBasketSize,
            gateway = gateway,
            triggerMode = "MANUAL"
        )
        return@withLock if (execResult.success || (execResult.partial && !execResult.rolledBack && execResult.openedPositions.isNotEmpty())) {
            Result.success(execResult)
        } else {
            Result.failure(
                BridgeGatewayException(
                    category = execResult.errorCategory ?: BridgeErrorCategory.UNKNOWN,
                    httpStatus = execResult.httpStatus,
                    message = execResult.errorMessage ?: "Execution failed"
                )
            )
        }
    }

    suspend fun cancelPendingSignal() = cycleMutex.withLock {
        val signal = _state.value.activeSignalForExecution ?: _state.value.latestSignal ?: return@withLock
        inFlightOrSubmittedSignals.add(signal.signalId)
        repository.recordRejectedSignal(
            signalId = signal.signalId,
            direction = signal.direction?.name ?: "WAIT",
            score = signal.heuristicAlignmentScore,
            reason = "Cancelled by operator before MT5 submission"
        )
        _state.update {
            it.copy(
                executionLifecycleState = ExecutionLifecycleState.CANCELLED,
                activeSignalForExecution = null,
                lastExecutionDiagnostic = null,
                lastDecisionSummary = "Signal ${signal.signalId} cancelled locally by operator (not sent to MT5)."
            )
        }
        repository.logEvent(
            category = LogCategory.TRADE,
            level = LogLevel.INFO,
            message = "Pending signal ${signal.signalId} cancelled",
            details = "Operator cancelled accepted signal before bridge order submission",
            source = "OPERATOR"
        )
    }

    private suspend fun submitBasketForSignalInternal(
        signal: SignalEvaluation,
        quote: MarketQuote?,
        activeEnv: TradingEnvironment,
        symbol: String,
        accountCurrency: String,
        riskConfig: RiskConfig,
        positionCount: Int,
        gateway: Mt5Gateway,
        triggerMode: String
    ): BasketExecutionResult {
        val now = timeProviderMs()
        val direction = signal.direction ?: return BasketExecutionResult(
            success = false,
            openedPositions = emptyList(),
            errorMessage = "Signal has no direction",
            requestedCount = positionCount,
            openedCount = 0,
            errorCategory = BridgeErrorCategory.VALIDATION_ERROR
        )

        val basketId = "#${basketSequenceNumber++}-${UUID.randomUUID().toString().take(4).uppercase()}"
        if (signal.signalId in inFlightOrSubmittedSignals ||
            repository.isSignalAlreadyProcessed(signal.signalId) ||
            repository.hasSuccessfulOrInFlightExecution(signal.signalId, basketId)
        ) {
            val dupMsg = "Duplicate execution blocked for signal ${signal.signalId}"
            _state.update {
                it.copy(
                    executionLifecycleState = ExecutionLifecycleState.REJECTED,
                    lastExecutionDiagnostic = dupMsg,
                    lastDecisionSummary = dupMsg
                )
            }
            return BasketExecutionResult(
                success = false,
                openedPositions = emptyList(),
                errorMessage = dupMsg,
                requestedCount = positionCount,
                openedCount = 0,
                errorCategory = BridgeErrorCategory.VALIDATION_ERROR
            )
        }

        // Symbol & volume pre-flight payload sanitization against broker + bridge limits
        val cur = _state.value
        val spec = cur.accountRuntime?.symbolSpec
        val minLot = spec?.volumeMin ?: 0.01
        val maxLot = minOf(spec?.volumeMax ?: 10.0, BRIDGE_DEFAULT_MAX_LOT_PER_POSITION)
        val stepLot = (spec?.volumeStep ?: 0.01).coerceAtLeast(0.001)
        val quantizedSteps = round((riskConfig.lotPerPosition - minLot) / stepLot)
        val quantizedLot = ((minLot + quantizedSteps * stepLot) * 1000.0).let { round(it) / 1000.0 }
        val stepMismatch = abs(quantizedLot - riskConfig.lotPerPosition) > 1e-4

        if (symbol.isBlank() || (!symbol.uppercase().contains("XAU") && !symbol.uppercase().contains("GOLD"))) {
            val errMsg = "Invalid gold symbol '$symbol' for MT5 execution"
            recordAndFailExecution(
                now = now,
                signal = signal,
                basketId = basketId,
                activeEnv = activeEnv,
                symbol = symbol,
                direction = direction,
                positionCount = positionCount,
                lotSize = riskConfig.lotPerPosition,
                slippage = riskConfig.maxSlippagePoints,
                lifecycle = ExecutionLifecycleState.REJECTED,
                summary = errMsg,
                category = BridgeErrorCategory.INVALID_SYMBOL
            )
            return BasketExecutionResult(
                success = false,
                openedPositions = emptyList(),
                errorMessage = errMsg,
                requestedCount = positionCount,
                openedCount = 0,
                errorCategory = BridgeErrorCategory.INVALID_SYMBOL
            )
        }

        if (riskConfig.lotPerPosition < minLot - 1e-6 ||
            riskConfig.lotPerPosition > maxLot + 1e-6 ||
            stepMismatch
        ) {
            val errMsg = "Lot size ${riskConfig.lotPerPosition} outside valid step bounds [$minLot..$maxLot step $stepLot]"
            recordAndFailExecution(
                now = now,
                signal = signal,
                basketId = basketId,
                activeEnv = activeEnv,
                symbol = symbol,
                direction = direction,
                positionCount = positionCount,
                lotSize = riskConfig.lotPerPosition,
                slippage = riskConfig.maxSlippagePoints,
                lifecycle = ExecutionLifecycleState.REJECTED,
                summary = errMsg,
                category = BridgeErrorCategory.INVALID_VOLUME
            )
            return BasketExecutionResult(
                success = false,
                openedPositions = emptyList(),
                errorMessage = errMsg,
                requestedCount = positionCount,
                openedCount = 0,
                errorCategory = BridgeErrorCategory.INVALID_VOLUME
            )
        }

        val clampedSlippage = riskConfig.maxSlippagePoints.coerceIn(1, BRIDGE_MAX_SLIPPAGE_POINTS)
        if (!gateway.isSimulated) {
            syncRemoteBridgeEndpoint(activeEnv)
        }

        // Mark signal as in-flight BEFORE sending the network request to guarantee at-most-once POST per signalId
        inFlightOrSubmittedSignals.add(signal.signalId)

        val effMaxLoss = CurrencyConverter.convert(riskConfig.maxBasketLoss, riskConfig.riskReferenceCurrency, accountCurrency)
        val effTrailAct = CurrencyConverter.convert(riskConfig.trailingActivationProfit, riskConfig.riskReferenceCurrency, accountCurrency)
        val effTrailDist = CurrencyConverter.convert(riskConfig.trailingDistance, riskConfig.riskReferenceCurrency, accountCurrency)
        val effAdaptiveTp = CurrencyConverter.convert(riskConfig.adaptiveTpThreshold, riskConfig.riskReferenceCurrency, accountCurrency)

        voiceAssistant?.announceOpportunityDetected(
            direction = direction,
            basketSize = positionCount,
            lotPerPos = quantizedLot,
            maxLoss = effMaxLoss,
            currency = accountCurrency,
            environment = activeEnv
        )

        _state.update {
            it.copy(
                executionLifecycleState = ExecutionLifecycleState.SUBMITTING,
                activeSignalForExecution = signal,
                lastExecutionDiagnostic = null,
                lastDecisionSummary = "Submitting $basketId [$triggerMode] (${direction.name} ${positionCount}x${"%.2f".format(quantizedLot)} $symbol) to MT5 Bridge..."
            )
        }

        val endpointLabel = if (gateway.isSimulated) "SIMULATION://basket/open" else "POST /api/v1/basket/open"
        var exec = gateway.openBasketPositions(
            basketId = basketId,
            symbol = symbol,
            direction = direction,
            positionCount = positionCount,
            lotPerPosition = quantizedLot,
            maxSlippagePoints = clampedSlippage
        )

        // Timeout reconciliation: inspect live broker positions for this basket before concluding failure; never blindly retry!
        if (exec.timedOut && exec.openedPositions.isEmpty()) {
            val reconcileRes = gateway.fetchOpenPositions(symbol)
            if (reconcileRes.isSuccess) {
                val recoveredForBasket = reconcileRes.getOrThrow().filter { it.basketId == basketId }
                if (recoveredForBasket.isNotEmpty()) {
                    val isPartialRecovery = recoveredForBasket.size < positionCount
                    exec = BasketExecutionResult(
                        success = !isPartialRecovery,
                        openedPositions = recoveredForBasket,
                        errorMessage = if (isPartialRecovery) {
                            "Timeout recovered partial fill: ${recoveredForBasket.size}/$positionCount positions live on broker"
                        } else {
                            "Timeout reconciled: all ${recoveredForBasket.size} positions confirmed live on MT5"
                        },
                        requestedCount = positionCount,
                        openedCount = recoveredForBasket.size,
                        partial = isPartialRecovery,
                        rolledBack = false,
                        httpStatus = exec.httpStatus,
                        bridgeStatus = "RECONCILED_AFTER_TIMEOUT",
                        errorCategory = if (isPartialRecovery) BridgeErrorCategory.NONE else BridgeErrorCategory.NONE,
                        timedOut = true
                    )
                }
            }
        }

        // Rolled back by bridge -> no live positions remain -> FAILED
        if (exec.rolledBack || exec.openedPositions.isEmpty()) {
            val category = exec.errorCategory ?: BridgeErrorCategory.MT5_ORDER_REJECTED
            val failureLifecycle = when (category) {
                BridgeErrorCategory.EXECUTION_DISARMED,
                BridgeErrorCategory.DEMO_ONLY_RESTRICTED,
                BridgeErrorCategory.INVALID_SYMBOL,
                BridgeErrorCategory.INVALID_VOLUME,
                BridgeErrorCategory.AUTH_MISSING,
                BridgeErrorCategory.AUTH_REJECTED,
                BridgeErrorCategory.VALIDATION_ERROR -> ExecutionLifecycleState.REJECTED
                else -> ExecutionLifecycleState.FAILED
            }
            val failures = cur.consecutiveExecutionFailures + 1
            val diagnostic = buildString {
                if (exec.rolledBack) append("Bridge rolled back partial fill: ")
                append(exec.errorMessage ?: "MT5 execution failed (${category.label})")
                if (quote != null) append(" [Bid=${quote.bid}/Ask=${quote.ask}]")
            }

            repository.recordExecutionAttempt(
                ExecutionAttemptRecord(
                    timestampMs = now,
                    signalId = signal.signalId,
                    basketId = basketId,
                    environment = activeEnv,
                    symbol = symbol,
                    direction = direction,
                    requestedCount = positionCount,
                    openedCount = 0,
                    lotPerPosition = quantizedLot,
                    maxSlippagePoints = clampedSlippage,
                    endpoint = endpointLabel,
                    httpStatus = exec.httpStatus,
                    lifecycleState = failureLifecycle,
                    bridgeResponseSummary = exec.bridgeStatus ?: failureLifecycle.label,
                    errorCategory = category.name,
                    errorReason = diagnostic
                )
            )
            repository.logEvent(
                category = LogCategory.FAULT,
                level = LogLevel.ERROR,
                message = "Basket execution ${failureLifecycle.name} ($failures) [${category.label}]",
                details = diagnostic,
                source = "BROKER"
            )

            if (category == BridgeErrorCategory.EXECUTION_DISARMED) {
                disarmLocallyOnBridgeDisarm(activeEnv, diagnostic, now)
            }

            if (failures >= 3 && !exec.timedOut) {
                triggerFault("Repeated broker execution rejections ($failures): $diagnostic")
            } else {
                _state.update {
                    it.copy(
                        executionLifecycleState = failureLifecycle,
                        consecutiveExecutionFailures = failures,
                        lastExecutionDiagnostic = diagnostic,
                        lastDecisionSummary = "${failureLifecycle.label}: $diagnostic"
                    )
                }
            }
            updateHeartbeats(now)
            return exec
        }

        // At least 1 real position is OPEN on MT5 (either full or non-rolled-back partial fill)
        val isPartial = exec.partial || exec.openedPositions.size < positionCount
        val targetLifecycle = if (isPartial) {
            ExecutionLifecycleState.PARTIALLY_EXECUTED
        } else {
            ExecutionLifecycleState.EXECUTED
        }

        val newBasket = ActiveBasket(
            basketId = basketId,
            signalId = signal.signalId,
            environment = activeEnv,
            symbol = symbol,
            direction = direction,
            positions = exec.openedPositions,
            openedAtMs = now,
            initialStopLoss = effMaxLoss,
            trailingActivationThreshold = effTrailAct,
            trailingDistance = effTrailDist,
            trailingActivated = false,
            highWaterProfit = 0.0,
            protectedFloor = 0.0,
            adaptiveTarget = effAdaptiveTp,
            adaptiveExtensionsCount = 0,
            continuationState = ContinuationState.CONTINUATION_CONFIRMED,
            status = BasketStatus.OPEN,
            marketConditionAtEntry = signal.m1Snapshot.regime.label
        )

        repository.persistOpenedBasket(
            basket = newBasket,
            heuristicScore = signal.heuristicAlignmentScore,
            reason = signal.reasons.firstOrNull() ?: "Confirmed setup ($triggerMode)",
            source = "BROKER"
        )
        repository.recordExecutionAttempt(
            ExecutionAttemptRecord(
                timestampMs = now,
                signalId = signal.signalId,
                basketId = basketId,
                environment = activeEnv,
                symbol = symbol,
                direction = direction,
                requestedCount = positionCount,
                openedCount = exec.openedPositions.size,
                lotPerPosition = quantizedLot,
                maxSlippagePoints = clampedSlippage,
                endpoint = endpointLabel,
                httpStatus = exec.httpStatus ?: 200,
                lifecycleState = targetLifecycle,
                bridgeResponseSummary = exec.bridgeStatus ?: if (isPartial) {
                    "PARTIAL (${exec.openedPositions.size}/$positionCount)"
                } else {
                    "OPENED (${exec.openedPositions.size}/$positionCount)"
                },
                errorCategory = if (isPartial) BridgeErrorCategory.NONE.name else null,
                errorReason = if (isPartial) exec.errorMessage else null
            )
        )

        refreshAccountRuntimeSnapshot()
        val afterRefresh = _state.value
        val health = resolveHealthState(afterRefresh.lastVerificationReport, activeEnv, EngineStatus.ARMED_ACTIVE, afterRefresh.activeFaultMessage, isRecovering = false)
        val opState = resolveOperationalState(activeEnv, EngineStatus.ARMED_ACTIVE, afterRefresh.authorizations, afterRefresh.lastVerificationReport, afterRefresh.activeFaultMessage, false)
        val diag = if (isPartial) {
            "Partial fill: ${exec.openedPositions.size}/$positionCount positions opened in MT5 (${exec.errorMessage ?: "broker fill partial"}). Active protection running."
        } else null
        val summaryText = if (isPartial) {
            "PARTIALLY EXECUTED Basket $basketId (${direction.name}, ${exec.openedPositions.size}/$positionCount positions) — protection active"
        } else {
            "EXECUTED Basket $basketId (${direction.name}, ${exec.openedPositions.size} positions @ ${"%.2f".format(newBasket.averageEntryPrice)})"
        }

        _state.update {
            it.copy(
                engineStatus = if (afterRefresh.activeFaultMessage != null) it.engineStatus else EngineStatus.ARMED_ACTIVE,
                connectionHealth = health,
                operationalState = opState,
                executionLifecycleState = targetLifecycle,
                activeSignalForExecution = null,
                synchronizedPositions = exec.openedPositions,
                consecutiveExecutionFailures = 0,
                lastExecutionDiagnostic = diag,
                lastDecisionSummary = summaryText
            )
        }
        updateHeartbeats(now)
        voiceAssistant?.announceExecutionConfirmed(
            direction = direction,
            positionCount = exec.openedPositions.size,
            totalLots = newBasket.aggregateLots,
            avgEntryPrice = newBasket.averageEntryPrice,
            environment = activeEnv
        )
        alertDispatcher?.dispatch(
            AlertEventKind.EXECUTION_OPENED,
            summaryText
        )
        return exec
    }

    private suspend fun recordAndFailExecution(
        now: Long,
        signal: SignalEvaluation,
        basketId: String,
        activeEnv: TradingEnvironment,
        symbol: String,
        direction: com.example.core.model.TradeDirection,
        positionCount: Int,
        lotSize: Double,
        slippage: Int,
        lifecycle: ExecutionLifecycleState,
        summary: String,
        category: BridgeErrorCategory
    ) {
        repository.recordExecutionAttempt(
            ExecutionAttemptRecord(
                timestampMs = now,
                signalId = signal.signalId,
                basketId = basketId,
                environment = activeEnv,
                symbol = symbol,
                direction = direction,
                requestedCount = positionCount,
                openedCount = 0,
                lotPerPosition = lotSize,
                maxSlippagePoints = slippage,
                endpoint = if (activeGateway().isSimulated) "SIMULATION://basket/open" else "POST /api/v1/basket/open",
                httpStatus = null,
                lifecycleState = lifecycle,
                bridgeResponseSummary = lifecycle.label,
                errorCategory = category.name,
                errorReason = summary
            )
        )
        _state.update {
            it.copy(
                executionLifecycleState = lifecycle,
                lastExecutionDiagnostic = summary,
                lastDecisionSummary = "${lifecycle.label}: $summary"
            )
        }
    }

    /**
     * EMERGENCY CLOSE ALL:
     * 1. Immediately disarms BOTH DEMO and LIVE authorizations (and MT5 Bridge) so no new trades can fire.
     * 2. Submits market close instructions to MT5.
     * 3. Independently queries `gateway.fetchOpenPositions()` AFTER closure to verify 0 remaining broker positions.
     * Never reports success without verified zero open broker positions.
     */
    suspend fun emergencyCloseAll(): Result<Unit> = cycleMutex.withLock {
        val gateway = activeGateway()
        val clearedAuths = CoordinatorRuntimeState.defaultAuthorizations()
        val activeBasket = repository.getActiveBasketSnapshot()

        if (!gateway.isSimulated) {
            syncRemoteBridgeEndpoint(_state.value.activeEnvironment)
            gateway.disarmExecution()
        }

        // Immediately revoke authorizations before closing
        _state.update {
            it.copy(
                authorizations = clearedAuths,
                liveActivationConfirmed = false,
                engineStatus = EngineStatus.DISARMED,
                bridgeExecutionStatus = it.bridgeExecutionStatus?.copy(armed = false)
            )
        }

        if (activeBasket != null) {
            val ok = closeBasketInternal(activeBasket, "EMERGENCY CLOSE ALL triggered by operator", gateway)
            if (!ok) {
                notifyServiceState()
                return@withLock Result.failure(IllegalStateException(_state.value.activeFaultMessage ?: "Basket close failed"))
            }
        } else {
            val res = gateway.closeAllPositions(null, 30)
            if (!res.success || res.remainingOpenCount > 0) {
                triggerFault("Emergency Close All failed: ${res.errorMessage ?: "Remaining count=${res.remainingOpenCount}"}")
                notifyServiceState()
                return@withLock Result.failure(IllegalStateException(_state.value.activeFaultMessage))
            }
        }

        // Independent broker verification after close instructions
        val verifyPositionsRes = gateway.fetchOpenPositions(null)
        if (verifyPositionsRes.isFailure) {
            val msg = "Emergency Close All could not independently verify MT5 positions: ${verifyPositionsRes.exceptionOrNull()?.message}"
            triggerFault(msg)
            notifyServiceState()
            return@withLock Result.failure(IllegalStateException(msg))
        }
        val residualPositions = verifyPositionsRes.getOrThrow()
        if (residualPositions.isNotEmpty()) {
            _state.update { it.copy(synchronizedPositions = residualPositions) }
            val msg = "Emergency Close All incomplete: ${residualPositions.size} open position(s) still present on broker."
            triggerFault(msg)
            notifyServiceState()
            return@withLock Result.failure(IllegalStateException(msg))
        }

        val cur = _state.value
        val health = resolveHealthState(cur.lastVerificationReport, cur.activeEnvironment, EngineStatus.DISARMED, cur.activeFaultMessage, false)
        val opState = resolveOperationalState(cur.activeEnvironment, EngineStatus.DISARMED, clearedAuths, cur.lastVerificationReport, cur.activeFaultMessage, false)
        val updatedTelemetries = cur.profileTelemetries.mapValues { (env, telemetry) ->
            telemetry.copy(authorization = clearedAuths[env]!!)
        }
        _state.update {
            it.copy(
                engineStatus = EngineStatus.DISARMED,
                connectionHealth = health,
                operationalState = opState,
                authorizations = clearedAuths,
                profileTelemetries = updatedTelemetries,
                synchronizedPositions = emptyList(),
                liveActivationConfirmed = false,
                lastDecisionSummary = "EMERGENCY CLOSE ALL verified: 0 open MT5 positions remaining. Demo & Live DISARMED."
            )
        }
        notifyServiceState()
        repository.logEvent(
            category = LogCategory.RISK,
            level = LogLevel.WARNING,
            message = "EMERGENCY CLOSE ALL verified (0 open positions)",
            details = "Independently verified against broker position list; both Demo and Live disarmed.",
            source = "OPERATOR"
        )
        voiceAssistant?.announceCriticalWarning("Emergency close all confirmed. Zero open positions verified and execution disarmed.")
        alertDispatcher?.dispatch(
            AlertEventKind.EMERGENCY_DISARM,
            "EMERGENCY CLOSE ALL verified (0 open positions); Demo & Live execution DISARMED."
        )
        return@withLock Result.success(Unit)
    }

    suspend fun applySimulatedPriceImpulse(deltaPrice: Double) = cycleMutex.withLock {
        if (_state.value.connectionMode != ConnectionMode.SIMULATION) return@withLock
        simulatedGateway.applyPriceImpulse(deltaPrice)
        refreshMarketSnapshotInternal(emitStep = false)
    }

    suspend fun setSimulatedTrendBias(bias: Double) = cycleMutex.withLock {
        if (_state.value.connectionMode != ConnectionMode.SIMULATION) return@withLock
        simulatedGateway.simulatedTrendBias = bias
        _state.update {
            val label = when {
                bias > 0.05 -> "Bullish"
                bias < -0.05 -> "Bearish"
                else -> "Balanced"
            }
            it.copy(lastDecisionSummary = "Simulation drift set to $label (${"%+.2f".format(bias)}/tick)")
        }
    }

    suspend fun setSimulatedSpreadSpike(enabled: Boolean) = cycleMutex.withLock {
        if (_state.value.connectionMode != ConnectionMode.SIMULATION) return@withLock
        simulatedGateway.simulatedSpreadSpike = enabled
        simulatedGateway.stepMarket(deltaBid = 0.0, emitNewClosedCandle = false)
        refreshMarketSnapshotInternal(emitStep = false)
    }

    suspend fun resetSimulationSession() = cycleMutex.withLock {
        if (_state.value.connectionMode != ConnectionMode.SIMULATION) return@withLock
        val env = _state.value.activeEnvironment
        val currency = _state.value.accountRuntime?.currency ?: "USC"
        simulatedGateway.resetSession(currency)
        repository.clearActiveBasket()
        val clearedAuths = CoordinatorRuntimeState.defaultAuthorizations()
        val profile = repository.getAccountProfile(env)
        val report = accountManager.verifyProfile(profile, simulatedGateway)
        _state.update {
            it.copy(
                engineStatus = EngineStatus.DISARMED,
                operationalState = OperationalState.DISARMED,
                authorizations = clearedAuths,
                accountRuntime = report.runtimeInfo,
                lastVerificationReport = report,
                activeFaultMessage = null,
                synchronizedPositions = emptyList(),
                synchronizedPendingOrders = emptyList(),
                lastDecisionSummary = "Simulation session reset (${report.runtimeInfo?.balance ?: 0.0} $currency)"
            )
        }
        refreshMarketSnapshotInternal(emitStep = true)
        notifyServiceState()
    }

    private suspend fun closeBasketInternal(
        basket: ActiveBasket,
        reason: String,
        gateway: Mt5Gateway
    ): Boolean {
        val closeRes = gateway.closeAllPositions(basket.basketId, 25)
        if (!closeRes.success || closeRes.remainingOpenCount > 0) {
            triggerFault("Close verification failed (${closeRes.remainingOpenCount} residual positions): ${closeRes.errorMessage}")
            return false
        }
        // Independent post-close position verification for this basket
        val verifyRes = gateway.fetchOpenPositions(null)
        if (verifyRes.isFailure) {
            triggerFault("Close verification query failed: ${verifyRes.exceptionOrNull()?.message}")
            return false
        }
        val remainingForBasket = verifyRes.getOrThrow().filter { it.basketId == basket.basketId }
        if (remainingForBasket.isNotEmpty()) {
            triggerFault("Close verification failed: ${remainingForBasket.size} basket position(s) remain open on broker.")
            return false
        }

        val closeTime = timeProviderMs()
        val closedTrades = basket.positions.map { pos ->
            ClosedTrade(
                ticket = pos.ticket,
                basketId = basket.basketId,
                symbol = pos.symbol,
                direction = pos.direction,
                openTimeMs = pos.openTimeMs,
                closeTimeMs = closeTime,
                entryPrice = pos.openPrice,
                exitPrice = closeRes.averageExitPrice,
                lotSize = pos.lotSize,
                commission = pos.commission,
                swap = pos.swap,
                netRealizedResult = pos.netPnl
            )
        }
        val outcome = progressionEngine.classifyOutcome(closeRes.totalRealizedPnl)
        val currentProg = repository.getProgressionSnapshot()
        val updatedProg = progressionEngine.applyOutcome(currentProg, outcome)

        val closedBasket = ClosedBasket(
            basketId = basket.basketId,
            environment = basket.environment,
            direction = basket.direction,
            positionCount = basket.positionCount,
            aggregateLots = basket.aggregateLots,
            openTimeMs = basket.openedAtMs,
            closeTimeMs = closeTime,
            averageEntryPrice = basket.averageEntryPrice,
            averageExitPrice = closeRes.averageExitPrice,
            totalCommission = closeRes.totalCommission,
            totalSwap = closeRes.totalSwap,
            netRealizedPnl = closeRes.totalRealizedPnl,
            highWaterProfit = basket.highWaterProfit,
            exitReason = reason,
            outcome = outcome,
            marketCondition = basket.marketConditionAtEntry,
            trades = closedTrades
        )

        repository.persistClosedBasket(closedBasket, updatedProg, source = "BROKER")
        refreshAccountRuntimeSnapshot()
        val cur = _state.value
        val stillAuthorized = cur.isAuthorizedFor(cur.activeEnvironment)
        val nextEngine = if (stillAuthorized && cur.engineStatus == EngineStatus.ARMED_ACTIVE) {
            EngineStatus.ARMED_IDLE
        } else if (!stillAuthorized) {
            EngineStatus.DISARMED
        } else {
            cur.engineStatus
        }
        val health = resolveHealthState(cur.lastVerificationReport, cur.activeEnvironment, nextEngine, cur.activeFaultMessage, false)
        val opState = resolveOperationalState(cur.activeEnvironment, nextEngine, cur.authorizations, cur.lastVerificationReport, cur.activeFaultMessage, false)
        _state.update {
            it.copy(
                engineStatus = nextEngine,
                connectionHealth = health,
                operationalState = opState,
                lastDecisionSummary = "Closed ${basket.basketId} [${outcome.name}] ${"%+.2f".format(closeRes.totalRealizedPnl)} | Next size: ${updatedProg.nextBasketSize}"
            )
        }
        notifyServiceState()
        voiceAssistant?.announceBasketClosed(
            closed = closedBasket,
            currency = cur.accountRuntime?.currency ?: "USC",
            nextBasketSize = updatedProg.nextBasketSize
        )
        val currencyLabel = cur.accountRuntime?.currency ?: "USC"
        if (outcome == BasketOutcome.WIN) {
            alertDispatcher?.dispatch(
                AlertEventKind.BASKET_TAKE_PROFIT,
                "Take-profit hit on ${basket.basketId}: ${"%+.2f".format(closedBasket.netRealizedPnl)} $currencyLabel ($reason)"
            )
        } else if (outcome == BasketOutcome.LOSS && !reason.contains("EMERGENCY CLOSE ALL", ignoreCase = true)) {
            alertDispatcher?.dispatch(
                AlertEventKind.BASKET_STOP_LOSS,
                "Stop-loss hit on ${basket.basketId}: ${"%+.2f".format(closedBasket.netRealizedPnl)} $currencyLabel ($reason)"
            )
        }
        return true
    }

    private suspend fun refreshMarketSnapshotInternal(emitStep: Boolean) {
        val gateway = activeGateway()
        if (emitStep && gateway is SimulatedMt5Gateway) {
            gateway.stepMarket()
        }
        val symbol = _state.value.accountRuntime?.resolvedGoldSymbol ?: "XAUUSD"
        val quoteRes = gateway.fetchQuote(symbol)
        val m1Res = gateway.fetchCandles(symbol, Timeframe.M1, 120)
        val m5Res = gateway.fetchCandles(symbol, Timeframe.M5, 90)
        val m15Res = gateway.fetchCandles(symbol, Timeframe.M15, 70)

        if (quoteRes.isFailure || m1Res.isFailure || m5Res.isFailure || m15Res.isFailure) {
            _state.update {
                it.copy(
                    connectionHealth = ConnectionHealthState.FAULTED,
                    operationalState = OperationalState.FAULTED,
                    isConnected = false,
                    lastDecisionSummary = "Market feed error: ${quoteRes.exceptionOrNull()?.message ?: "Candles unavailable"}"
                )
            }
            return
        }

        val quote = quoteRes.getOrThrow()
        val m1 = m1Res.getOrThrow()
        val m5 = m5Res.getOrThrow()
        val m15 = m15Res.getOrThrow()
        val riskConfig = repository.getRiskConfigSnapshot()
        val eval = signalEngine.evaluate(quote, m1, m5, m15, riskConfig)

        val selectedTf = _state.value.selectedChartTimeframe
        val chartCandles = when (selectedTf) {
            Timeframe.M1 -> m1
            Timeframe.M5 -> m5
            Timeframe.M15 -> m15
        }.takeLast(60)
        val closes = chartCandles.map { it.close }
        val chartSeries = ChartSeries(
            timeframe = selectedTf,
            candles = chartCandles,
            ema9 = indicatorEngine.computeEmaSeries(closes, 9),
            ema21 = indicatorEngine.computeEmaSeries(closes, 21),
            ema50 = indicatorEngine.computeEmaSeries(closes, 50)
        )

        refreshAccountRuntimeSnapshot()
        val cur = _state.value
        val health = resolveHealthState(cur.lastVerificationReport, cur.activeEnvironment, cur.engineStatus, cur.activeFaultMessage, false)
        val opState = resolveOperationalState(cur.activeEnvironment, cur.engineStatus, cur.authorizations, cur.lastVerificationReport, cur.activeFaultMessage, false)
        _state.update {
            it.copy(
                connectionHealth = health,
                operationalState = opState,
                latestQuote = quote,
                latestSignal = eval,
                chartSeries = chartSeries
            )
        }
    }

    private suspend fun refreshAccountRuntimeSnapshot() {
        val env = _state.value.activeEnvironment
        val profile = repository.getAccountProfile(env)
        val gateway = activeGateway()
        if (!gateway.isSimulated) {
            syncRemoteBridgeEndpoint(env)
        }

        val healthRes = gateway.checkHealth()
        val execStatusRes = gateway.fetchExecutionStatus()
        val acctRes = if (!gateway.isSimulated) {
            val statusCall = gateway.fetchAccountStatus(profile)
            if (statusCall.isFailure && (statusCall.exceptionOrNull() as? BridgeGatewayException)?.httpStatus == 404) {
                val (pass, token) = repository.getDecryptedCredentials(env)
                gateway.connectAndVerify(profile, pass, token)
            } else {
                statusCall
            }
        } else {
            val (pass, token) = repository.getDecryptedCredentials(env)
            gateway.connectAndVerify(profile, pass, token)
        }

        val execStatus = execStatusRes.getOrNull()
        val bridgeHealthInfo = healthRes.getOrNull()
        if (!gateway.isSimulated && execStatus != null && !execStatus.armed && _state.value.isAuthorizedFor(env)) {
            disarmLocallyOnBridgeDisarm(
                env = env,
                reason = "Bridge execution status changed to DISARMED (${execStatus.message ?: "remote disarm"})",
                nowMs = timeProviderMs()
            )
        }

        if (acctRes.isSuccess) {
            val runtime = acctRes.getOrThrow()
            _state.update { cur ->
                val prevTel = cur.profileTelemetries[env] ?: ProfileTelemetry(env)
                val updatedMap = cur.profileTelemetries.toMutableMap().apply {
                    put(
                        env,
                        prevTel.copy(
                            connectionLabel = if (runtime.terminalConnected) "CONNECTED" else "DISCONNECTED",
                            isConnected = runtime.terminalConnected,
                            runtimeInfo = runtime
                        )
                    )
                }
                cur.copy(
                    accountRuntime = runtime,
                    isConnected = runtime.terminalConnected,
                    bridgeHealth = bridgeHealthInfo ?: cur.bridgeHealth,
                    bridgeExecutionStatus = execStatus ?: cur.bridgeExecutionStatus,
                    profileTelemetries = updatedMap
                )
            }
        } else {
            _state.update { cur ->
                val prevTel = cur.profileTelemetries[env] ?: ProfileTelemetry(env)
                val updatedMap = cur.profileTelemetries.toMutableMap().apply {
                    put(env, prevTel.copy(connectionLabel = "FAULTED", isConnected = false))
                }
                cur.copy(
                    accountRuntime = null,
                    isConnected = false,
                    bridgeHealth = bridgeHealthInfo ?: cur.bridgeHealth,
                    bridgeExecutionStatus = execStatus ?: cur.bridgeExecutionStatus,
                    profileTelemetries = updatedMap
                )
            }
        }
    }

    private suspend fun disarmLocallyOnBridgeDisarm(env: TradingEnvironment, reason: String, nowMs: Long) {
        val cur = _state.value
        val disarmedAuth = AccountExecutionAuthorization(
            environment = env,
            isAuthorized = false,
            authorizedIdentity = null,
            authorizedAtMs = null,
            lastStatusNote = "DISARMED ($reason)"
        )
        val updatedAuths = cur.authorizations.toMutableMap().apply { put(env, disarmedAuth) }
        val updatedTelemetries = cur.profileTelemetries.toMutableMap().apply {
            val prev = get(env) ?: ProfileTelemetry(env)
            put(env, prev.copy(authorization = disarmedAuth))
        }
        val nextEngineStatus = if (cur.activeEnvironment == env) EngineStatus.DISARMED else cur.engineStatus
        val nextOpState = resolveOperationalState(
            cur.activeEnvironment,
            nextEngineStatus,
            updatedAuths,
            cur.lastVerificationReport,
            cur.activeFaultMessage,
            false
        )
        _state.update {
            it.copy(
                engineStatus = nextEngineStatus,
                operationalState = nextOpState,
                liveActivationConfirmed = updatedAuths[TradingEnvironment.LIVE]?.isAuthorized == true,
                authorizations = updatedAuths,
                profileTelemetries = updatedTelemetries,
                bridgeExecutionStatus = it.bridgeExecutionStatus?.copy(armed = false),
                lastDecisionSummary = reason
            )
        }
        updateHeartbeats(nowMs)
        notifyServiceState()
        repository.logEvent(
            category = LogCategory.ACCOUNT,
            level = LogLevel.WARNING,
            message = "${env.name} execution synced to DISARMED",
            details = reason,
            source = "BRIDGE"
        )
    }

    private suspend fun forceDisarmOnIdentityChange(reason: String, nowMs: Long) {
        val clearedAuths = CoordinatorRuntimeState.defaultAuthorizations()
        repository.logEvent(LogCategory.FAULT, LogLevel.ERROR, "Account identity isolation disarm", reason, "JARVIS")
        _state.update { cur ->
            val updatedTelemetries = cur.profileTelemetries.mapValues { (env, tel) ->
                tel.copy(
                    verifiedIdentity = null,
                    authorization = clearedAuths[env]!!
                )
            }
            cur.copy(
                authorizations = clearedAuths,
                profileTelemetries = updatedTelemetries,
                liveActivationConfirmed = false,
                isAccountVerified = false,
                engineStatus = EngineStatus.DISARMED,
                operationalState = OperationalState.DISARMED,
                connectionHealth = ConnectionHealthState.RECOVERING,
                lastDecisionSummary = reason
            )
        }
        updateHeartbeats(nowMs)
        notifyServiceState()
        voiceAssistant?.announceCriticalWarning(reason)
        alertDispatcher?.dispatch(AlertEventKind.EMERGENCY_DISARM, reason)
    }

    private suspend fun evaluateDailyReportInternal(nowMs: Long) {
        val cur = _state.value
        val profile = repository.getAccountProfile(cur.activeEnvironment)
        val activeBasket = repository.getActiveBasketSnapshot()
        val generated = dailyReportGenerator.evaluateScheduleAndRecover(
            nowMs = nowMs,
            environment = cur.activeEnvironment,
            accountLogin = cur.accountRuntime?.login ?: profile.login,
            accountCurrency = cur.accountRuntime?.currency ?: profile.currency,
            displayCurrency = profile.displayCurrency,
            activeBasket = activeBasket,
            reconciliationStatus = cur.operationalState.label
        )
        if (generated != null) {
            _state.update { it.copy(latestDailyReport = generated) }
            voiceAssistant?.announceDailyReport(generated)
        }
    }

    private suspend fun computeTodayRealizedPnl(): Double {
        return repository.getTodayRealizedPnl()
    }

    private suspend fun triggerFault(message: String) {
        val clearedAuths = CoordinatorRuntimeState.defaultAuthorizations()
        repository.logEvent(LogCategory.FAULT, LogLevel.ERROR, "System fault halt", message, "JARVIS")
        _state.update { cur ->
            val updatedTelemetries = cur.profileTelemetries.mapValues { (env, tel) ->
                tel.copy(authorization = clearedAuths[env]!!)
            }
            cur.copy(
                engineStatus = EngineStatus.FAULT_HALTED,
                connectionHealth = ConnectionHealthState.FAULTED,
                operationalState = OperationalState.FAULTED,
                authorizations = clearedAuths,
                profileTelemetries = updatedTelemetries,
                liveActivationConfirmed = false,
                activeFaultMessage = message,
                lastDecisionSummary = "FAULT: $message"
            )
        }
        updateHeartbeats(timeProviderMs())
        notifyServiceState()
        voiceAssistant?.announceCriticalWarning(message)
        alertDispatcher?.dispatch(AlertEventKind.EMERGENCY_DISARM, "Fault halt emergency disarm: $message")
    }

    private fun updateHeartbeats(nowMs: Long) {
        val cur = _state.value
        val report = cur.lastVerificationReport
        val map = mapOf(
            "MT5 Gateway" to SubsystemHeartbeat(
                "MT5 Gateway",
                report?.terminalConnected == true,
                nowMs,
                cur.operationalState.label
            ),
            "Market Feed" to SubsystemHeartbeat(
                "Market Feed",
                cur.latestQuote != null && (report?.marketDataCurrent != false),
                nowMs,
                cur.latestQuote?.let { "${it.symbol} Bid=${it.bid}" } ?: "Awaiting ticks"
            ),
            "Signal Engine" to SubsystemHeartbeat(
                "Signal Engine",
                cur.latestSignal != null,
                nowMs,
                cur.latestSignal?.m1Snapshot?.regime?.label ?: "Initializing"
            ),
            "Risk & Trailing" to SubsystemHeartbeat(
                "Risk & Trailing",
                cur.activeFaultMessage == null,
                nowMs,
                if (cur.activeFaultMessage == null) "All gates nominal" else "Fault Halt"
            ),
            "Daily Reporter" to SubsystemHeartbeat(
                "Daily Reporter",
                true,
                nowMs,
                "23:00 ${dailyReportGenerator.timezoneId}"
            ),
            "Voice Assistant" to SubsystemHeartbeat(
                "Voice Assistant",
                voiceAssistant != null,
                nowMs,
                if (voiceAssistant != null) "Active (Kevin)" else "Headless/Disabled"
            )
        )
        _state.update { it.copy(subsystemHeartbeats = map) }
    }

    private fun updateProfileTelemetryMap(
        currentMap: Map<TradingEnvironment, ProfileTelemetry>,
        env: TradingEnvironment,
        report: VerificationReport,
        auth: AccountExecutionAuthorization,
        gatewayIsSimulated: Boolean
    ): Map<TradingEnvironment, ProfileTelemetry> {
        val info = report.runtimeInfo
        val identity = if (report.passed && info != null) info.toIdentity(env) else null
        val connLabel = when {
            info == null || !report.terminalConnected -> "DISCONNECTED"
            gatewayIsSimulated -> "CONNECTED (SIM)"
            else -> "CONNECTED"
        }
        return currentMap.toMutableMap().apply {
            put(
                env,
                ProfileTelemetry(
                    environment = env,
                    connectionLabel = connLabel,
                    isConnected = report.terminalConnected,
                    verifiedIdentity = identity,
                    runtimeInfo = info,
                    lastVerificationReport = report,
                    lastVerifiedMs = if (report.passed) report.verifiedAtMs else get(env)?.lastVerifiedMs,
                    authorization = auth
                )
            )
        }
    }

    private fun AccountRuntimeInfo.toIdentity(env: TradingEnvironment) = AccountIdentity(
        environment = env,
        login = login.trim(),
        broker = broker.trim(),
        server = server.trim(),
        isRealAccount = isRealAccount
    )

    private fun resolveOperationalState(
        env: TradingEnvironment,
        engineStatus: EngineStatus,
        auths: Map<TradingEnvironment, AccountExecutionAuthorization>,
        report: VerificationReport?,
        faultMsg: String?,
        isRecovering: Boolean
    ): OperationalState {
        if (faultMsg != null || engineStatus == EngineStatus.FAULT_HALTED) return OperationalState.FAULTED
        if (isRecovering) return OperationalState.RECOVERING
        val auth = auths[env]
        val armed = engineStatus == EngineStatus.ARMED_IDLE || engineStatus == EngineStatus.ARMED_ACTIVE
        val identityMatches = report?.passed == true &&
            report.runtimeInfo != null &&
            auth?.isAuthorized == true &&
            auth.environment == env &&
            auth.authorizedIdentity?.matches(report.runtimeInfo.toIdentity(env)) == true
        if (armed && identityMatches) {
            return if (env == TradingEnvironment.LIVE) {
                OperationalState.LIVE_AUTO_EXECUTING
            } else {
                OperationalState.DEMO_AUTO_EXECUTING
            }
        }
        return OperationalState.DISARMED
    }

    private fun resolveHealthState(
        report: VerificationReport?,
        env: TradingEnvironment,
        engineStatus: EngineStatus,
        faultMsg: String?,
        isRecovering: Boolean
    ): ConnectionHealthState {
        if (faultMsg != null || engineStatus == EngineStatus.FAULT_HALTED) return ConnectionHealthState.FAULTED
        if (isRecovering) return ConnectionHealthState.RECOVERING
        if (report == null) return ConnectionHealthState.DISCONNECTED
        if (!report.terminalAvailable) return ConnectionHealthState.DISCONNECTED
        if (!report.terminalConnected) return ConnectionHealthState.TERMINAL_AVAILABLE
        if (!report.accountAuthenticated) return ConnectionHealthState.CONNECTING
        if (!report.accountIdentityVerified) return ConnectionHealthState.ACCOUNT_AUTHENTICATED
        if (!report.marketDataCurrent) return ConnectionHealthState.ACCOUNT_VERIFIED
        if (!report.tradePermissionsVerified || !report.passed) return ConnectionHealthState.MARKET_DATA_VERIFIED
        return when (env) {
            TradingEnvironment.LIVE -> {
                if (engineStatus == EngineStatus.ARMED_IDLE || engineStatus == EngineStatus.ARMED_ACTIVE) {
                    ConnectionHealthState.LIVE_ARMED
                } else {
                    ConnectionHealthState.LIVE_VERIFIED
                }
            }
            TradingEnvironment.DEMO -> {
                if (engineStatus == EngineStatus.ARMED_IDLE || engineStatus == EngineStatus.ARMED_ACTIVE) {
                    ConnectionHealthState.DEMO_ARMED
                } else {
                    ConnectionHealthState.EXECUTION_READY
                }
            }
        }
    }

    enum class TrailingRatchetMode(val label: String) {
        LOCK_BREAKEVEN("Lock Breakeven"),
        LOCK_HALF_PROFIT("Lock 50% Profit"),
        TIGHTEN_CUSHION("Tighten Floor")
    }

    suspend fun applyRiskConfigLive(newConfig: RiskConfig): String = cycleMutex.withLock {
        val sanitized = newConfig.copy(
            maxBasketLoss = newConfig.maxBasketLoss.coerceAtLeast(0.5),
            trailingActivationProfit = newConfig.trailingActivationProfit.coerceAtLeast(1.0),
            trailingDistance = newConfig.trailingDistance.coerceAtLeast(0.5),
            adaptiveTpThreshold = newConfig.adaptiveTpThreshold.coerceAtLeast(2.0),
            maxSpreadPoints = newConfig.maxSpreadPoints.coerceIn(5, 200),
            maxSlippagePoints = newConfig.maxSlippagePoints.coerceIn(1, 100),
            maxAggregateLots = newConfig.maxAggregateLots.coerceIn(0.01, 5.0),
            minMarginLevelPct = newConfig.minMarginLevelPct.coerceAtLeast(100.0),
            minFreeMargin = newConfig.minFreeMargin.coerceAtLeast(1.0),
            dailyLossLimit = newConfig.dailyLossLimit.coerceAtLeast(1.0),
            maxPeakToTroughDrawdown = newConfig.maxPeakToTroughDrawdown.coerceAtLeast(1.0),
            accountEquityFloor = newConfig.accountEquityFloor.coerceAtLeast(1.0),
            scanIntervalSeconds = newConfig.scanIntervalSeconds.coerceIn(2, 60)
        )
        repository.saveRiskConfig(sanitized)

        val activeBasket = repository.getActiveBasketSnapshot()
        if (activeBasket != null) {
            val accountCurrency = _state.value.accountRuntime?.currency ?: sanitized.confirmedCurrency
            val effMaxLoss = CurrencyConverter.convert(sanitized.maxBasketLoss, sanitized.riskReferenceCurrency, accountCurrency)
            val effTrailAct = CurrencyConverter.convert(sanitized.trailingActivationProfit, sanitized.riskReferenceCurrency, accountCurrency)
            val effTrailDist = CurrencyConverter.convert(sanitized.trailingDistance, sanitized.riskReferenceCurrency, accountCurrency)
            val effAdaptiveTp = CurrencyConverter.convert(sanitized.adaptiveTpThreshold, sanitized.riskReferenceCurrency, accountCurrency)

            // Safety invariant: never loosen an already-locked trailing floor.
            val nextFloor = if (activeBasket.trailingActivated) {
                kotlin.math.max(activeBasket.protectedFloor, activeBasket.highWaterProfit - effTrailDist)
            } else {
                activeBasket.protectedFloor
            }
            val updated = activeBasket.copy(
                initialStopLoss = effMaxLoss,
                trailingActivationThreshold = effTrailAct,
                trailingDistance = effTrailDist,
                adaptiveTarget = kotlin.math.max(effAdaptiveTp, activeBasket.adaptiveTarget.takeIf { activeBasket.adaptiveExtensionsCount > 0 } ?: effAdaptiveTp),
                protectedFloor = kotlin.math.round(nextFloor * 100.0) / 100.0
            )
            repository.updateActiveBasketState(updated)
            return@withLock "Saved & applied live to ${updated.basketId} (Stop -${"%.2f".format(effMaxLoss)}, Trail +${"%.2f".format(effTrailAct)}, Dist ${"%.2f".format(effTrailDist)} $accountCurrency)."
        }
        return@withLock "Risk protection & trailing floor thresholds saved."
    }

    suspend fun ratchetTrailingFloor(mode: TrailingRatchetMode): Result<ActiveBasket> = cycleMutex.withLock {
        val activeBasket = repository.getActiveBasketSnapshot()
            ?: return@withLock Result.failure(IllegalStateException("No active basket open to ratchet trailing floor."))
        val netPnl = kotlin.math.round(activeBasket.netPnl * 100.0) / 100.0
        val accountCurrency = _state.value.accountRuntime?.currency ?: repository.getRiskConfigSnapshot().confirmedCurrency
        if (netPnl <= 0.0) {
            return@withLock Result.failure(IllegalStateException("Basket P/L (${"%+.2f".format(netPnl)} $accountCurrency) must be positive before locking profit floor."))
        }

        val rawCandidate = when (mode) {
            TrailingRatchetMode.LOCK_BREAKEVEN -> 0.0
            TrailingRatchetMode.LOCK_HALF_PROFIT -> kotlin.math.round((netPnl * 0.50) * 100.0) / 100.0
            TrailingRatchetMode.TIGHTEN_CUSHION -> {
                val tightCushion = (activeBasket.trailingDistance * 0.30).coerceAtLeast(0.5)
                kotlin.math.round((netPnl - tightCushion) * 100.0) / 100.0
            }
        }
        val cappedCandidate = rawCandidate.coerceAtMost(kotlin.math.round((netPnl - 0.10).coerceAtLeast(0.0) * 100.0) / 100.0)
        val monotonicFloor = kotlin.math.max(
            if (activeBasket.trailingActivated) activeBasket.protectedFloor else 0.0,
            cappedCandidate
        )
        if (activeBasket.trailingActivated && monotonicFloor <= activeBasket.protectedFloor) {
            return@withLock Result.failure(
                IllegalStateException("Floor already locked at +${"%.2f".format(activeBasket.protectedFloor)} $accountCurrency (cannot loosen).")
            )
        }

        val updated = activeBasket.copy(
            trailingActivated = true,
            highWaterProfit = kotlin.math.max(activeBasket.highWaterProfit, netPnl),
            protectedFloor = kotlin.math.round(monotonicFloor * 100.0) / 100.0,
            status = BasketStatus.TRAILING_ACTIVE
        )
        repository.updateActiveBasketState(updated)
        repository.logEvent(
            category = LogCategory.RISK,
            level = LogLevel.INFO,
            message = "Manual trailing ratchet: ${mode.label}",
            details = "${updated.basketId} floor locked at +${"%.2f".format(updated.protectedFloor)} $accountCurrency (Net P/L: ${"%+.2f".format(netPnl)})",
            source = "OPERATOR"
        )
        alertDispatcher?.dispatch(
            AlertEventKind.TRAILING_FLOOR_LOCKED,
            "Basket ${updated.basketId} floor manually locked at +${"%.2f".format(updated.protectedFloor)} $accountCurrency"
        )
        _state.update {
            it.copy(lastDecisionSummary = "Floor ratcheted (${mode.label}): +${"%.2f".format(updated.protectedFloor)} $accountCurrency")
        }
        return@withLock Result.success(updated)
    }

    private fun notifyServiceState() {
        val cur = _state.value
        val activeAuthorized = cur.isAuthorizedFor(cur.activeEnvironment)
        onExecutionServiceStateChange?.invoke(activeAuthorized, cur.activeEnvironment, cur.operationalState.label)
    }
}
