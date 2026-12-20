package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.JarvisApplication
import com.example.core.model.AccountProfile
import com.example.core.model.ActiveBasket
import com.example.core.model.AlertDispatchRecord
import com.example.core.model.AlertEventKind
import com.example.core.model.AlertFeedbackSettings
import com.example.core.model.AuthorizationPreflightReport
import com.example.core.model.ClosedBasket
import com.example.core.model.ConnectionMode
import com.example.core.model.DailyReport
import com.example.core.model.ExecutionAttemptRecord
import com.example.core.model.NavTab
import com.example.core.model.PerformanceSummary
import com.example.core.model.ProgressionState
import com.example.core.model.RiskConfig
import com.example.core.model.SystemLogEntry
import com.example.core.model.Timeframe
import com.example.core.model.TradingEnvironment
import com.example.core.model.VoiceAnnouncementRecord
import com.example.core.model.VoiceSettings
import com.example.engine.CoordinatorRuntimeState
import com.example.engine.EnvironmentSwitchResult
import com.example.engine.PerformanceCalculator
import com.example.gateway.Mt5EndpointParser
import com.example.gateway.Mt5SocketAuthProbe
import com.example.gateway.Mt5SocketAuthSnapshot
import com.example.persistence.ProcessedSignalEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class JarvisUiState(
    val selectedTab: NavTab = NavTab.OVERVIEW,
    val runtime: CoordinatorRuntimeState = CoordinatorRuntimeState(),
    val profiles: Map<TradingEnvironment, AccountProfile> = emptyMap(),
    val riskConfig: RiskConfig = RiskConfig(),
    val progression: ProgressionState = ProgressionState(),
    val activeBasket: ActiveBasket? = null,
    val closedBaskets: List<ClosedBasket> = emptyList(),
    val performance: PerformanceSummary = PerformanceSummary(),
    val logs: List<SystemLogEntry> = emptyList(),
    val recentSignals: List<ProcessedSignalEntity> = emptyList(),
    val executionAttempts: List<ExecutionAttemptRecord> = emptyList(),
    val dailyReports: List<DailyReport> = emptyList(),
    val voiceSettings: VoiceSettings = VoiceSettings(),
    val voiceEvents: List<VoiceAnnouncementRecord> = emptyList(),
    val alertSettings: AlertFeedbackSettings = AlertFeedbackSettings(),
    val alertDispatchEvents: List<AlertDispatchRecord> = emptyList(),
    val dailyRealizedPnl: Double = 0.0,
    val showLoginUnmasked: Boolean = false,
    val feedbackBanner: String? = null,
    val pendingAuthorizationPreflight: AuthorizationPreflightReport? = null,
    val pendingEnvSwitchTarget: TradingEnvironment? = null,
    val showEmergencyCloseDialog: Boolean = false,
    val socketAuthSnapshot: Mt5SocketAuthSnapshot = Mt5SocketAuthSnapshot()
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as JarvisApplication).container
    val repository = container.repository
    val voiceAssistant = container.voiceAssistant
    val alertDispatcher = container.alertDispatcher
    val coordinator = container.coordinator
    private val performanceCalculator = PerformanceCalculator()

    private val localUiState = MutableStateFlow(LocalUiControls())

    private val socketAuthProbe = Mt5SocketAuthProbe()

    private data class LocalUiControls(
        val selectedTab: NavTab = NavTab.OVERVIEW,
        val showLoginUnmasked: Boolean = false,
        val feedbackBanner: String? = null,
        val pendingEnvSwitchTarget: TradingEnvironment? = null,
        val showEmergencyCloseDialog: Boolean = false,
        val socketAuthSnapshot: Mt5SocketAuthSnapshot = Mt5SocketAuthSnapshot()
    )

    private val dataFlow = combine(
        coordinator.state,
        repository.accountProfiles,
        repository.riskConfig,
        repository.progressionState,
        repository.activeBasket
    ) { runtime, profiles, risk, prog, active ->
        DataSlice(runtime, profiles, risk, prog, active)
    }

    private val historyFlow = combine(
        repository.closedBaskets,
        repository.systemLogs,
        repository.recentSignals,
        repository.dailyReports,
        repository.executionAttempts
    ) { closed, logs, signals, reports, attempts ->
        HistorySlice(closed, logs, signals, reports, attempts)
    }

    private val voiceAndUiFlow = combine(
        repository.voiceSettings,
        repository.voiceEvents,
        repository.alertFeedbackSettings,
        repository.alertDispatchEvents,
        localUiState
    ) { vSettings, vEvents, aSettings, aEvents, local ->
        VoiceAndUiSlice(vSettings, vEvents, aSettings, aEvents, local)
    }

    val uiState: StateFlow<JarvisUiState> = combine(dataFlow, historyFlow, voiceAndUiFlow) { d, h, v ->
        val now = System.currentTimeMillis()
        val startOfDayMs = now - (now % 86_400_000L)
        val dailyPnl = h.closed.filter { it.closeTimeMs >= startOfDayMs }.sumOf { it.netRealizedPnl }
        val perf = performanceCalculator.calculate(h.closed)

        JarvisUiState(
            selectedTab = v.local.selectedTab,
            runtime = d.runtime,
            profiles = d.profiles,
            riskConfig = d.risk,
            progression = d.prog,
            activeBasket = d.active,
            closedBaskets = h.closed,
            performance = perf,
            logs = h.logs,
            recentSignals = h.signals,
            executionAttempts = h.attempts,
            dailyReports = h.reports,
            voiceSettings = v.voiceSettings,
            voiceEvents = v.voiceEvents,
            alertSettings = v.alertSettings,
            alertDispatchEvents = v.alertEvents,
            dailyRealizedPnl = dailyPnl,
            showLoginUnmasked = v.local.showLoginUnmasked,
            feedbackBanner = v.local.feedbackBanner,
            pendingAuthorizationPreflight = d.runtime.pendingAuthorizationPreflight,
            pendingEnvSwitchTarget = v.local.pendingEnvSwitchTarget,
            showEmergencyCloseDialog = v.local.showEmergencyCloseDialog,
            socketAuthSnapshot = v.local.socketAuthSnapshot
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = JarvisUiState()
        )

    private data class DataSlice(
        val runtime: CoordinatorRuntimeState,
        val profiles: Map<TradingEnvironment, AccountProfile>,
        val risk: RiskConfig,
        val prog: ProgressionState,
        val active: ActiveBasket?
    )

    private data class HistorySlice(
        val closed: List<ClosedBasket>,
        val logs: List<SystemLogEntry>,
        val signals: List<ProcessedSignalEntity>,
        val reports: List<DailyReport>,
        val attempts: List<ExecutionAttemptRecord>
    )

    private data class VoiceAndUiSlice(
        val voiceSettings: VoiceSettings,
        val voiceEvents: List<VoiceAnnouncementRecord>,
        val alertSettings: AlertFeedbackSettings,
        val alertEvents: List<AlertDispatchRecord>,
        val local: LocalUiControls
    )

    init {
        container.startAutonomousEngineLoop()
    }

    fun selectTab(tab: NavTab) {
        localUiState.value = localUiState.value.copy(selectedTab = tab)
    }

    fun toggleLoginMask() {
        localUiState.value = localUiState.value.copy(showLoginUnmasked = !localUiState.value.showLoginUnmasked)
    }

    fun dismissBanner() {
        localUiState.value = localUiState.value.copy(feedbackBanner = null)
    }

    fun selectChartTimeframe(timeframe: Timeframe) {
        viewModelScope.launch { coordinator.selectChartTimeframe(timeframe) }
    }

    fun setConnectionMode(mode: ConnectionMode) {
        viewModelScope.launch { coordinator.setConnectionMode(mode) }
    }

    fun verifyProfile(environment: TradingEnvironment) {
        viewModelScope.launch {
            val report = coordinator.verifyProfile(environment)
            localUiState.value = localUiState.value.copy(feedbackBanner = report.summaryMessage)
        }
    }

    fun verifyActiveProfile() {
        verifyProfile(uiState.value.runtime.activeEnvironment)
    }

    fun saveAccountProfile(
        environment: TradingEnvironment,
        broker: String,
        server: String,
        login: String,
        passwordPlaintext: String,
        apiTokenPlaintext: String,
        bridgeUrl: String,
        accountType: String,
        currency: String,
        displayCurrency: String
    ) {
        viewModelScope.launch {
            repository.updateAccountProfile(
                environment = environment,
                broker = broker,
                server = server,
                login = login,
                newPasswordPlaintext = passwordPlaintext.takeIf { it.isNotBlank() },
                newApiTokenPlaintext = apiTokenPlaintext.takeIf { it.isNotBlank() },
                bridgeUrl = bridgeUrl,
                accountType = accountType,
                currency = currency,
                displayCurrency = displayCurrency
            )
            coordinator.invalidateAuthorizationOnProfileChange(environment)
            localUiState.value = localUiState.value.copy(
                feedbackBanner = "${environment.name} credentials saved securely. Re-verify & authorize execution before trading."
            )
        }
    }

    fun probeMt5Socket(
        environment: TradingEnvironment,
        scheme: String,
        host: String,
        port: String,
        bearerTokenInput: String
    ) {
        viewModelScope.launch {
            val tokenToUse = bearerTokenInput.trim().ifBlank {
                repository.getDecryptedCredentials(environment).second
            }
            socketAuthProbe.probe(
                scheme = scheme,
                hostInput = host,
                portInput = port,
                bearerToken = tokenToUse,
                onProgress = { snap ->
                    localUiState.value = localUiState.value.copy(socketAuthSnapshot = snap)
                }
            )
        }
    }

    fun saveAndTestMt5ServerConfig(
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
    ) {
        viewModelScope.launch {
            val parsed = Mt5EndpointParser.validate(scheme, host, port)
            if (parsed.isFailure) {
                val err = parsed.exceptionOrNull()?.message ?: "Invalid host or port."
                localUiState.value = localUiState.value.copy(
                    socketAuthSnapshot = Mt5SocketAuthSnapshot(
                        phase = com.example.gateway.Mt5SocketAuthPhase.VALIDATION_ERROR,
                        endpoint = "${host.trim()}:${port.trim()}",
                        lastCheckedMs = System.currentTimeMillis(),
                        statusMessage = err
                    ),
                    feedbackBanner = err
                )
                return@launch
            }
            val endpoint = parsed.getOrThrow()
            val storedCreds = repository.getDecryptedCredentials(environment)
            val tokenToUse = bearerTokenPlaintext.trim().ifBlank { storedCreds.second }

            repository.updateAccountProfile(
                environment = environment,
                broker = broker.trim(),
                server = tradeServer.trim(),
                login = login.trim(),
                newPasswordPlaintext = passwordPlaintext.takeIf { it.isNotBlank() },
                newApiTokenPlaintext = bearerTokenPlaintext.takeIf { it.isNotBlank() },
                bridgeUrl = endpoint.baseUrl,
                accountType = accountType.trim(),
                currency = currency.trim().uppercase().ifBlank { "USD" },
                displayCurrency = displayCurrency.trim().uppercase().ifBlank { "USD" }
            )
            coordinator.invalidateAuthorizationOnProfileChange(environment)

            val snap = socketAuthProbe.probe(
                scheme = endpoint.scheme,
                hostInput = endpoint.host,
                portInput = endpoint.port.toString(),
                bearerToken = tokenToUse,
                onProgress = { progressSnap ->
                    localUiState.value = localUiState.value.copy(socketAuthSnapshot = progressSnap)
                }
            )
            if (snap.authAccepted) {
                val report = coordinator.verifyProfile(environment)
                localUiState.value = localUiState.value.copy(
                    feedbackBanner = report.summaryMessage
                )
            } else {
                localUiState.value = localUiState.value.copy(
                    feedbackBanner = snap.statusMessage
                )
            }
        }
    }

    fun updateDisplayCurrency(environment: TradingEnvironment, currency: String) {
        viewModelScope.launch {
            repository.updateDisplayCurrency(environment, currency)
            localUiState.value = localUiState.value.copy(feedbackBanner = "Display currency updated to ${currency.uppercase()}")
        }
    }

    fun requestEnvironmentSwitch(target: TradingEnvironment) {
        viewModelScope.launch {
            if (target == uiState.value.runtime.activeEnvironment) return@launch
            val blockReason = coordinator.checkEnvironmentSwitchEligibility(target)
            if (blockReason != null) {
                localUiState.value = localUiState.value.copy(feedbackBanner = blockReason)
            } else {
                localUiState.value = localUiState.value.copy(pendingEnvSwitchTarget = target)
            }
        }
    }

    fun cancelEnvironmentSwitch() {
        localUiState.value = localUiState.value.copy(pendingEnvSwitchTarget = null)
    }

    fun confirmEnvironmentSwitch() {
        val target = localUiState.value.pendingEnvSwitchTarget ?: return
        viewModelScope.launch {
            localUiState.value = localUiState.value.copy(pendingEnvSwitchTarget = null)
            when (val res = coordinator.switchEnvironment(target)) {
                is EnvironmentSwitchResult.Blocked -> {
                    localUiState.value = localUiState.value.copy(feedbackBanner = res.reason)
                }
                is EnvironmentSwitchResult.Success -> {
                    localUiState.value = localUiState.value.copy(
                        feedbackBanner = "Switched to ${target.name} (DISARMED). Explicit authorization required to execute."
                    )
                }
            }
        }
    }

    fun requestEnableAutoExecution(targetEnvironment: TradingEnvironment) {
        viewModelScope.launch {
            val report = coordinator.prepareExecutionAuthorization(targetEnvironment)
            localUiState.value = localUiState.value.copy(
                feedbackBanner = report.summaryMessage
            )
        }
    }

    fun dismissAuthorizationModal() {
        coordinator.dismissPendingAuthorizationPreflight()
    }

    fun confirmExecutionAuthorization(targetEnvironment: TradingEnvironment, typedConfirmation: String) {
        viewModelScope.launch {
            val res = coordinator.confirmExecutionAuthorization(targetEnvironment, typedConfirmation)
            localUiState.value = localUiState.value.copy(
                feedbackBanner = if (res.isSuccess) {
                    "${targetEnvironment.name} AUTO EXECUTING activated for ${res.getOrThrow().authorizedIdentity?.login}."
                } else {
                    res.exceptionOrNull()?.message ?: "${targetEnvironment.name} authorization failed"
                }
            )
        }
    }

    fun disarmDemo() {
        viewModelScope.launch {
            coordinator.disarmDemo()
            localUiState.value = localUiState.value.copy(feedbackBanner = "DEMO DISARMED. New entries blocked; open positions remain protected.")
        }
    }

    fun disarmLive() {
        viewModelScope.launch {
            coordinator.disarmLive()
            localUiState.value = localUiState.value.copy(feedbackBanner = "LIVE DISARMED. New entries blocked; open positions remain protected.")
        }
    }

    fun armEngine() {
        requestEnableAutoExecution(uiState.value.runtime.activeEnvironment)
    }

    fun disarmEngine() {
        viewModelScope.launch { coordinator.disarmTradingEngine() }
    }

    fun setAutoPilotEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                coordinator.setAutoExecutionEnabled(true)
                val report = coordinator.prepareExecutionAuthorization(uiState.value.runtime.activeEnvironment)
                localUiState.value = localUiState.value.copy(
                    feedbackBanner = if (report.passed) {
                        "Auto-Pilot preflight passed — confirm authorization to arm ${uiState.value.runtime.activeEnvironment.name}."
                    } else {
                        "Auto-Pilot blocked: ${report.summaryMessage}"
                    }
                )
            } else {
                coordinator.setAutoExecutionEnabled(false)
                coordinator.disarmTradingEngine()
                localUiState.value = localUiState.value.copy(
                    feedbackBanner = "JARVIS Auto-Pilot DISARMED. Autonomous entries paused; risk protection remains active for open baskets."
                )
            }
        }
    }

    fun confirmCurrency(currency: String) {
        viewModelScope.launch { coordinator.confirmAccountCurrency(currency) }
    }

    fun saveRiskConfig(config: RiskConfig) {
        viewModelScope.launch {
            val message = coordinator.applyRiskConfigLive(config)
            localUiState.value = localUiState.value.copy(feedbackBanner = message)
        }
    }

    fun ratchetTrailingFloor(mode: com.example.engine.TradingCoordinator.TrailingRatchetMode) {
        viewModelScope.launch {
            val res = coordinator.ratchetTrailingFloor(mode)
            val currency = uiState.value.runtime.accountRuntime?.currency ?: uiState.value.riskConfig.confirmedCurrency
            localUiState.value = localUiState.value.copy(
                feedbackBanner = if (res.isSuccess) {
                    val b = res.getOrThrow()
                    "Trailing floor locked at +${"%.2f".format(b.protectedFloor)} $currency (${mode.label})."
                } else {
                    res.exceptionOrNull()?.message ?: "Could not ratchet trailing floor."
                }
            )
        }
    }

    fun requestEmergencyCloseAll() {
        localUiState.value = localUiState.value.copy(showEmergencyCloseDialog = true)
    }

    fun dismissEmergencyCloseDialog() {
        localUiState.value = localUiState.value.copy(showEmergencyCloseDialog = false)
    }

    fun confirmEmergencyCloseAll() {
        viewModelScope.launch {
            localUiState.value = localUiState.value.copy(showEmergencyCloseDialog = false)
            val res = coordinator.emergencyCloseAll()
            localUiState.value = localUiState.value.copy(
                feedbackBanner = if (res.isSuccess) {
                    "EMERGENCY CLOSE ALL verified: 0 residual open MT5 positions."
                } else {
                    res.exceptionOrNull()?.message ?: "Emergency Close-All failed"
                }
            )
        }
    }

    fun clearFaultAndReconcile() {
        viewModelScope.launch { coordinator.clearFaultAndReconcile() }
    }

    fun runManualScanCycle() {
        viewModelScope.launch {
            val isSim = coordinator.state.value.connectionMode == ConnectionMode.SIMULATION
            coordinator.runAutonomousCycle(advanceSimulatedMarket = isSim)
        }
    }

    fun setAutoExecutionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            coordinator.setAutoExecutionEnabled(enabled)
            localUiState.value = localUiState.value.copy(
                feedbackBanner = if (enabled) {
                    "Auto Execution ENABLED when ARMED."
                } else {
                    "Auto Execution PAUSED. Signals remain ACCEPTED until you tap Execute Signal."
                }
            )
        }
    }

    fun executeAcceptedSignalManually() {
        viewModelScope.launch {
            val res = coordinator.executeAcceptedSignalManually()
            localUiState.value = localUiState.value.copy(
                feedbackBanner = if (res.isSuccess) {
                    val b = res.getOrThrow()
                    "MT5 Bridge opened ${b.openedCount}/${b.requestedCount} positions."
                } else {
                    res.exceptionOrNull()?.message ?: "Manual execution failed"
                }
            )
        }
    }

    fun cancelPendingSignal() {
        viewModelScope.launch {
            coordinator.cancelPendingSignal()
            localUiState.value = localUiState.value.copy(
                feedbackBanner = "Accepted signal cancelled before bridge submission."
            )
        }
    }

    fun testBridgeHealth() {
        viewModelScope.launch {
            val res = coordinator.testBridgeHealth()
            localUiState.value = localUiState.value.copy(
                feedbackBanner = if (res.isSuccess) {
                    val h = res.getOrThrow()
                    "Bridge /health OK | MT5 conn=${h.mt5Connected} | armed=${h.executionArmed} | mode=${h.mode ?: "STANDARD"}"
                } else {
                    res.exceptionOrNull()?.message ?: "Bridge health check failed"
                }
            )
        }
    }

    fun applySimulatedImpulse(deltaPrice: Double) {
        viewModelScope.launch {
            coordinator.applySimulatedPriceImpulse(deltaPrice)
            coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        }
    }

    fun setSimulatedTrendBias(bias: Double) {
        viewModelScope.launch { coordinator.setSimulatedTrendBias(bias) }
    }

    fun setSimulatedSpreadSpike(enabled: Boolean) {
        viewModelScope.launch {
            coordinator.setSimulatedSpreadSpike(enabled)
            coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
        }
    }

    fun resetSimulationSession() {
        viewModelScope.launch {
            coordinator.resetSimulationSession()
            localUiState.value = localUiState.value.copy(
                feedbackBanner = "Simulation account reset to fresh XAUUSD demo session."
            )
        }
    }

    fun generateDailyReportNow() {
        viewModelScope.launch {
            val report = coordinator.generateDailyReportNow()
            localUiState.value = localUiState.value.copy(
                feedbackBanner = "23:00 Daily Performance Report generated (${report.reportDate})."
            )
        }
    }

    fun updateVoiceSettings(settings: VoiceSettings) {
        viewModelScope.launch {
            repository.saveVoiceSettings(settings)
        }
    }

    fun updateAlertFeedbackSettings(settings: AlertFeedbackSettings) {
        viewModelScope.launch {
            repository.saveAlertFeedbackSettings(settings)
        }
    }

    fun testAlertFeedback(kind: AlertEventKind) {
        viewModelScope.launch {
            val record = alertDispatcher.testEventFeedback(kind)
            localUiState.value = localUiState.value.copy(
                feedbackBanner = if (record != null) {
                    "Tested ${kind.label}: Audio=${if (record.audioPlayed) record.tonePreset.label else "Off/Silent"}, Haptic=${if (record.hapticTriggered) record.hapticPreset.label else "Off"}."
                } else {
                    "${kind.label} alert is currently disabled."
                }
            )
        }
    }

    fun testVoiceGreeting() {
        viewModelScope.launch {
            val cur = uiState.value
            val info = cur.runtime.accountRuntime
            voiceAssistant.announceSessionOpening(
                environment = cur.runtime.activeEnvironment,
                brokerName = info?.broker ?: "MT5 Broker",
                equity = info?.equity ?: 0.0,
                currency = info?.currency ?: cur.riskConfig.confirmedCurrency,
                nextBasketSize = cur.progression.nextBasketSize,
                marketSummary = cur.runtime.latestSignal?.m1Snapshot?.regime?.label ?: "Monitoring Gold"
            )
        }
    }

    fun speakDailyRecap() {
        viewModelScope.launch {
            val latest = uiState.value.dailyReports.firstOrNull() ?: coordinator.generateDailyReportNow()
            voiceAssistant.announceDailyReport(latest)
        }
    }
}
