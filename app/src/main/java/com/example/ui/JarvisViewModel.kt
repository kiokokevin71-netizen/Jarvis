package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.JarvisApplication
import com.example.core.model.AccountProfile
import com.example.core.model.ActiveBasket
import com.example.core.model.AuthorizationPreflightReport
import com.example.core.model.ClosedBasket
import com.example.core.model.ConnectionMode
import com.example.core.model.DailyReport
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
    val dailyReports: List<DailyReport> = emptyList(),
    val voiceSettings: VoiceSettings = VoiceSettings(),
    val voiceEvents: List<VoiceAnnouncementRecord> = emptyList(),
    val dailyRealizedPnl: Double = 0.0,
    val showLoginUnmasked: Boolean = false,
    val feedbackBanner: String? = null,
    val pendingAuthorizationPreflight: AuthorizationPreflightReport? = null,
    val pendingEnvSwitchTarget: TradingEnvironment? = null,
    val showEmergencyCloseDialog: Boolean = false
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as JarvisApplication).container
    val repository = container.repository
    val voiceAssistant = container.voiceAssistant
    val coordinator = container.coordinator
    private val performanceCalculator = PerformanceCalculator()

    private val localUiState = MutableStateFlow(LocalUiControls())

    private data class LocalUiControls(
        val selectedTab: NavTab = NavTab.OVERVIEW,
        val showLoginUnmasked: Boolean = false,
        val feedbackBanner: String? = null,
        val pendingEnvSwitchTarget: TradingEnvironment? = null,
        val showEmergencyCloseDialog: Boolean = false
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
        repository.dailyReports
    ) { closed, logs, signals, reports ->
        HistorySlice(closed, logs, signals, reports)
    }

    private val voiceAndUiFlow = combine(
        repository.voiceSettings,
        repository.voiceEvents,
        localUiState
    ) { vSettings, vEvents, local ->
        VoiceAndUiSlice(vSettings, vEvents, local)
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
            dailyReports = h.reports,
            voiceSettings = v.voiceSettings,
            voiceEvents = v.voiceEvents,
            dailyRealizedPnl = dailyPnl,
            showLoginUnmasked = v.local.showLoginUnmasked,
            feedbackBanner = v.local.feedbackBanner,
            pendingAuthorizationPreflight = d.runtime.pendingAuthorizationPreflight,
            pendingEnvSwitchTarget = v.local.pendingEnvSwitchTarget,
            showEmergencyCloseDialog = v.local.showEmergencyCloseDialog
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
        val reports: List<DailyReport>
    )

    private data class VoiceAndUiSlice(
        val voiceSettings: VoiceSettings,
        val voiceEvents: List<VoiceAnnouncementRecord>,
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

    fun testBridgeConnection(environment: TradingEnvironment) {
        viewModelScope.launch {
            val result = coordinator.testBridgeConnection(environment)
            localUiState.value = localUiState.value.copy(
                feedbackBanner = result.fold(
                    { status ->
                        "Bridge reachable (${status.service}:${status.port}). MT5 initialized=${status.mt5Initialized}, connected=${status.mt5Connected}, execution armed=${status.executionArmed}, mode=${status.mode}."
                    },
                    { error -> "Bridge connection test failed: ${error.message ?: "Unknown error"}" }
                )
            )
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

    fun confirmCurrency(currency: String) {
        viewModelScope.launch { coordinator.confirmAccountCurrency(currency) }
    }

    fun saveRiskConfig(config: RiskConfig) {
        viewModelScope.launch {
            repository.saveRiskConfig(config)
            localUiState.value = localUiState.value.copy(feedbackBanner = "Risk configuration saved.")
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
        viewModelScope.launch { coordinator.runAutonomousCycle(advanceSimulatedMarket = true) }
    }

    fun applySimulatedImpulse(deltaPrice: Double) {
        viewModelScope.launch {
            coordinator.applySimulatedPriceImpulse(deltaPrice)
            coordinator.runAutonomousCycle(advanceSimulatedMarket = false)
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
