package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.model.NavTab
import com.example.ui.JarvisUiState
import com.example.ui.JarvisViewModel
import com.example.ui.components.CyberObsidianBackdrop
import com.example.ui.components.EmergencyCloseDialog
import com.example.ui.components.EnvironmentSwitchDialog
import com.example.ui.components.ExecutionAuthorizationDialog
import com.example.ui.components.JarvisAlertBanners
import com.example.ui.components.JarvisExtendableTopRightMenu
import com.example.ui.components.TopCommandHeader
import com.example.ui.screens.BasketManagerTab
import com.example.ui.screens.LiveTradingTab
import com.example.ui.screens.Mt5ServerConfigScreen
import com.example.ui.screens.MarketIntelligenceTab
import com.example.ui.screens.OverviewTab
import com.example.ui.screens.PerformanceAnalyticsTab
import com.example.ui.screens.PositionHistoryTab
import com.example.ui.screens.RiskManagementTab
import com.example.ui.screens.SettingsTab
import com.example.ui.screens.SystemLogsTab
import com.example.ui.screens.VoiceAssistantTab
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.ObsidianDeep

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JarvisTheme {
                val vm: JarvisViewModel = viewModel()
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                JarvisAppRoot(uiState = uiState, vm = vm)
            }
        }
    }
}

@Composable
fun JarvisAppRoot(
    uiState: JarvisUiState,
    vm: JarvisViewModel
) {
    val context = LocalContext.current
    var askedNotificationPermission by remember { mutableStateOf(false) }
    var isMenuExpanded by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val shouldOfferNotificationPermission =
        uiState.pendingAuthorizationPreflight != null ||
            uiState.runtime.isAuthorizedFor(uiState.runtime.activeEnvironment) ||
            uiState.activeBasket != null

    LaunchedEffect(shouldOfferNotificationPermission) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            shouldOfferNotificationPermission &&
            !askedNotificationPermission &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askedNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    if (isMenuExpanded) {
        BackHandler { isMenuExpanded = false }
    } else if (uiState.selectedTab != NavTab.OVERVIEW) {
        BackHandler { vm.selectTab(NavTab.OVERVIEW) }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = ObsidianDeep,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        CyberObsidianBackdrop(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            val tabContent: @Composable () -> Unit = {
                Crossfade(targetState = uiState.selectedTab, label = "jarvis_tab_crossfade") { tab ->
                    when (tab) {
                        NavTab.OVERVIEW -> OverviewTab(
                            uiState = uiState,
                            onArmEngine = { vm.armEngine() },
                            onDisarmEngine = { vm.disarmEngine() },
                            onEmergencyCloseAll = { vm.requestEmergencyCloseAll() },
                            onSelectTimeframe = { vm.selectChartTimeframe(it) },
                            onManualScan = { vm.runManualScanCycle() },
                            onToggleAutoExecution = { vm.setAutoExecutionEnabled(it) },
                            onExecuteAcceptedSignal = { vm.executeAcceptedSignalManually() },
                            onCancelPendingSignal = { vm.cancelPendingSignal() },
                            onToggleSimulationMode = { enable ->
                                vm.setConnectionMode(
                                    if (enable) com.example.core.model.ConnectionMode.SIMULATION
                                    else com.example.core.model.ConnectionMode.MT5_BRIDGE
                                )
                            },
                            onRatchetFloor = { vm.ratchetTrailingFloor(it) },
                            onOpenRiskManagement = { vm.selectTab(NavTab.RISK_MANAGEMENT) },
                            onOpenBasketManager = { vm.selectTab(NavTab.BASKET_MANAGER) }
                        )
                        NavTab.LIVE_TRADING -> LiveTradingTab(
                            uiState = uiState,
                            onSelectTimeframe = { vm.selectChartTimeframe(it) },
                            onSimulateImpulse = { vm.applySimulatedImpulse(it) },
                            onSetTrendBias = { vm.setSimulatedTrendBias(it) },
                            onToggleSpreadSpike = { vm.setSimulatedSpreadSpike(it) },
                            onResetSimulation = { vm.resetSimulationSession() }
                        )
                        NavTab.MARKET_INTELLIGENCE -> MarketIntelligenceTab(
                            uiState = uiState,
                            onExecuteAcceptedSignal = { vm.executeAcceptedSignalManually() },
                            onCancelPendingSignal = { vm.cancelPendingSignal() }
                        )
                        NavTab.BASKET_MANAGER -> BasketManagerTab(
                            uiState = uiState,
                            onEmergencyCloseAll = { vm.requestEmergencyCloseAll() },
                            onRatchetFloor = { vm.ratchetTrailingFloor(it) }
                        )
                        NavTab.POSITION_HISTORY -> PositionHistoryTab(uiState = uiState)
                        NavTab.PERFORMANCE_ANALYTICS -> PerformanceAnalyticsTab(
                            uiState = uiState,
                            onGenerateDailyReportNow = { vm.generateDailyReportNow() }
                        )
                        NavTab.RISK_MANAGEMENT -> RiskManagementTab(
                            uiState = uiState,
                            onSaveRiskConfig = { vm.saveRiskConfig(it) },
                            onEmergencyCloseAll = { vm.requestEmergencyCloseAll() },
                            onClearFault = { vm.clearFaultAndReconcile() },
                            onRatchetFloor = { vm.ratchetTrailingFloor(it) }
                        )
                        NavTab.MT5_SERVER -> Mt5ServerConfigScreen(
                            uiState = uiState,
                            onProbeSocket = { env, scheme, host, port, token ->
                                vm.probeMt5Socket(env, scheme, host, port, token)
                            },
                            onSaveAndTest = { env, scheme, host, port, broker, server, login, pass, token, type, curr, dispCurr ->
                                vm.saveAndTestMt5ServerConfig(env, scheme, host, port, broker, server, login, pass, token, type, curr, dispCurr)
                            },
                            onVerifyAccount = { env -> vm.verifyProfile(env) }
                        )
                        NavTab.SETTINGS -> SettingsTab(
                            uiState = uiState,
                            onSetConnectionMode = { vm.setConnectionMode(it) },
                            onSaveProfile = { env, broker, server, login, pass, token, url, type, curr, dispCurr ->
                                vm.saveAccountProfile(env, broker, server, login, pass, token, url, type, curr, dispCurr)
                            },
                            onUpdateDisplayCurrency = { env, dispCurr -> vm.updateDisplayCurrency(env, dispCurr) },
                            onVerifyProfile = { env -> vm.verifyProfile(env) },
                            onTestBridgeHealth = { vm.testBridgeHealth() },
                            onEnableAutoExecution = { env -> vm.requestEnableAutoExecution(env) },
                            onDisarmDemo = { vm.disarmDemo() },
                            onDisarmLive = { vm.disarmLive() },
                            onEmergencyCloseAll = { vm.requestEmergencyCloseAll() },
                            onUpdateAlertSettings = { vm.updateAlertFeedbackSettings(it) },
                            onOpenAlertSettings = { vm.selectTab(NavTab.VOICE_ASSISTANT) },
                            onOpenMt5ServerScreen = { vm.selectTab(NavTab.MT5_SERVER) }
                        )
                        NavTab.SYSTEM_LOGS -> SystemLogsTab(uiState = uiState)
                        NavTab.VOICE_ASSISTANT -> VoiceAssistantTab(
                            uiState = uiState,
                            onUpdateVoiceSettings = { vm.updateVoiceSettings(it) },
                            onUpdateAlertSettings = { vm.updateAlertFeedbackSettings(it) },
                            onTestAlertFeedback = { vm.testAlertFeedback(it) },
                            onTestGreeting = { vm.testVoiceGreeting() },
                            onSpeakDailyBriefing = { vm.speakDailyRecap() }
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    TopCommandHeader(
                        uiState = uiState,
                        isMenuExpanded = isMenuExpanded,
                        onToggleMenu = { isMenuExpanded = !isMenuExpanded },
                        onSelectEnvironment = { vm.requestEnvironmentSwitch(it) },
                        onToggleLoginMask = { vm.toggleLoginMask() },
                        onSelectTab = {
                            isMenuExpanded = false
                            vm.selectTab(it)
                        },
                        onSelectTimeframe = { vm.selectChartTimeframe(it) }
                    )
                    JarvisAlertBanners(
                        uiState = uiState,
                        onDismissFeedback = { vm.dismissBanner() },
                        onConfirmCurrency = { vm.confirmCurrency(it) },
                        onClearFault = { vm.clearFaultAndReconcile() }
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        tabContent()
                    }
                }

                JarvisExtendableTopRightMenu(
                    visible = isMenuExpanded,
                    uiState = uiState,
                    onSelectTab = { vm.selectTab(it) },
                    onDismiss = { isMenuExpanded = false },
                    onToggleAutoPilot = { vm.setAutoPilotEnabled(it) },
                    onClearFault = { vm.clearFaultAndReconcile() }
                )
            }
        }

        ExecutionAuthorizationDialog(
            uiState = uiState,
            onDismiss = { vm.dismissAuthorizationModal() },
            onConfirm = { env, typed -> vm.confirmExecutionAuthorization(env, typed) }
        )

        EnvironmentSwitchDialog(
            target = uiState.pendingEnvSwitchTarget,
            onDismiss = { vm.cancelEnvironmentSwitch() },
            onConfirm = { vm.confirmEnvironmentSwitch() }
        )

        EmergencyCloseDialog(
            visible = uiState.showEmergencyCloseDialog,
            activeCount = uiState.activeBasket?.positionCount ?: 0,
            onDismiss = { vm.dismissEmergencyCloseDialog() },
            onConfirm = { vm.confirmEmergencyCloseAll() }
        )
    }
}
