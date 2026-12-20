package com.example.persistence

import com.example.core.model.AccountMarginMode
import com.example.core.model.AccountProfile
import com.example.core.model.ActiveBasket
import com.example.core.model.AlertDispatchRecord
import com.example.core.model.AlertEventKind
import com.example.core.model.AlertFeedbackSettings
import com.example.core.model.AlertTonePreset
import com.example.core.model.BasketOutcome
import com.example.core.model.BasketStatus
import com.example.core.model.ClosedBasket
import com.example.core.model.ClosedTrade
import com.example.core.model.ConnectionMode
import com.example.core.model.ContinuationState
import com.example.core.model.DailyReport
import com.example.core.model.ExecutionAttemptRecord
import com.example.core.model.ExecutionLifecycleState
import com.example.core.model.HapticPatternPreset
import com.example.core.model.LogCategory
import com.example.core.model.LogLevel
import com.example.core.model.OpenPosition
import com.example.core.model.ProgressionState
import com.example.core.model.RiskConfig
import com.example.core.model.SystemLogEntry
import com.example.core.model.TradeDirection
import com.example.core.model.TradingEnvironment
import com.example.core.model.VoiceAnnouncementRecord
import com.example.core.model.VoiceEventType
import com.example.core.model.VoiceSettings
import com.example.gateway.DEFAULT_TAILSCALE_BRIDGE_URL
import com.example.security.CredentialCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class JarvisRepository(
    private val dao: JarvisDao,
    private val cipher: CredentialCipher
) {

    val accountProfiles: Flow<Map<TradingEnvironment, AccountProfile>> =
        dao.observeAccountProfiles().map { list ->
            val mapped = list.associate { entity ->
                val env = TradingEnvironment.valueOf(entity.environment)
                env to entity.toDomain()
            }.toMutableMap()
            TradingEnvironment.entries.forEach { env ->
                if (!mapped.containsKey(env)) {
                    mapped[env] = defaultProfile(env)
                }
            }
            mapped.toMap()
        }

    val riskConfig: Flow<RiskConfig> =
        dao.observeRiskConfig().map { it?.toDomain() ?: RiskConfig() }

    val progressionState: Flow<ProgressionState> =
        dao.observeProgressionState().map { it?.toDomain() ?: ProgressionState() }

    val activeBasket: Flow<ActiveBasket?> =
        combine(dao.observeActiveBasket(), dao.observeOpenPositions()) { basket, positions ->
            basket?.toDomain(positions.map { it.toDomain() })
        }

    val closedBaskets: Flow<List<ClosedBasket>> =
        combine(dao.observeClosedBaskets(), dao.observeAllClosedTrades()) { baskets, trades ->
            val tradesByBasket = trades.groupBy { it.basketId }
            baskets.map { b ->
                b.toDomain(tradesByBasket[b.basketId].orEmpty().map { it.toDomain() })
            }
        }

    val systemLogs: Flow<List<SystemLogEntry>> =
        dao.observeSystemLogs().map { logs -> logs.map { it.toDomain() } }

    val recentSignals: Flow<List<ProcessedSignalEntity>> = dao.observeRecentSignals()

    val dailyReports: Flow<List<DailyReport>> =
        dao.observeDailyReports().map { list -> list.map { it.toDomain() } }

    val voiceSettings: Flow<VoiceSettings> =
        dao.observeVoiceSettings().map { it?.toDomain() ?: VoiceSettings() }

    val voiceEvents: Flow<List<VoiceAnnouncementRecord>> =
        dao.observeVoiceEvents().map { list -> list.map { it.toDomain() } }

    val alertFeedbackSettings: Flow<AlertFeedbackSettings> =
        dao.observeAlertFeedbackSettings().map { it?.toDomain() ?: AlertFeedbackSettings() }

    val alertDispatchEvents: Flow<List<AlertDispatchRecord>> =
        dao.observeAlertDispatchEvents().map { list -> list.map { it.toDomain() } }

    val executionAttempts: Flow<List<ExecutionAttemptRecord>> =
        dao.observeExecutionAttempts().map { list -> list.map { it.toDomain() } }

    val autoExecutionEnabled: Flow<Boolean> =
        dao.observeAppState().map { it?.autoExecutionEnabled ?: true }

    val connectionMode: Flow<ConnectionMode> =
        dao.observeAppState().map { state ->
            state?.connectionMode?.let { runCatching { ConnectionMode.valueOf(it) }.getOrNull() }
                ?: ConnectionMode.MT5_BRIDGE
        }

    suspend fun ensureDefaultsInitialized(forceRealBridgeMode: Boolean = true) {
        TradingEnvironment.entries.forEach { env ->
            val existing = dao.getAccountProfile(env.name)
            if (existing == null) {
                dao.upsertAccountProfile(defaultProfileEntity(env))
            } else if (
                env == TradingEnvironment.DEMO &&
                !existing.isVerified &&
                existing.encryptedPassword.isEmpty() &&
                existing.encryptedApiToken.isEmpty() &&
                existing.broker == "Demo MT5 Broker (Sim)" &&
                existing.server == "Demo-Server-01" &&
                existing.login == "12345678"
            ) {
                // Scrub previously seeded fake simulation account credentials
                dao.upsertAccountProfile(defaultProfileEntity(env))
            }
        }
        if (dao.getRiskConfig() == null) {
            dao.upsertRiskConfig(RiskConfig().toEntity())
        }
        if (dao.getProgressionState() == null) {
            dao.upsertProgressionState(ProgressionState().toEntity())
        }
        if (dao.getVoiceSettings() == null) {
            dao.upsertVoiceSettings(VoiceSettings().toEntity())
        }
        if (dao.getAlertFeedbackSettings() == null) {
            dao.upsertAlertFeedbackSettings(AlertFeedbackSettings().toEntity())
        }
        if (dao.getAppState() == null) {
            dao.upsertAppState(
                AppStateEntity(
                    id = 1,
                    activeEnvironment = TradingEnvironment.DEMO.name,
                    connectionMode = ConnectionMode.MT5_BRIDGE.name,
                    lastReconciliationMs = null,
                    reconciliationSummary = "Initialized in MT5_BRIDGE mode (DISARMED — awaiting real account connection)"
                )
            )
        } else {
            // Mandatory safety rule: Always start in DEMO mode and real MT5_BRIDGE mode in production
            val current = dao.getAppState()!!
            val updated = current.copy(
                activeEnvironment = TradingEnvironment.DEMO.name,
                connectionMode = if (forceRealBridgeMode) ConnectionMode.MT5_BRIDGE.name else current.connectionMode
            )
            if (updated != current) {
                dao.upsertAppState(updated)
            }
        }
    }

    suspend fun getAccountProfile(env: TradingEnvironment): AccountProfile {
        return dao.getAccountProfile(env.name)?.toDomain() ?: defaultProfile(env)
    }

    suspend fun updateAccountProfile(
        environment: TradingEnvironment,
        broker: String,
        server: String,
        login: String,
        newPasswordPlaintext: String?,
        newApiTokenPlaintext: String?,
        bridgeUrl: String,
        accountType: String,
        currency: String,
        displayCurrency: String? = null
    ) {
        val existing = dao.getAccountProfile(environment.name) ?: defaultProfileEntity(environment)
        val encPass = when {
            newPasswordPlaintext == null -> existing.encryptedPassword
            newPasswordPlaintext.isBlank() -> existing.encryptedPassword
            else -> cipher.encrypt(newPasswordPlaintext)
        }
        val encToken = when {
            newApiTokenPlaintext == null -> existing.encryptedApiToken
            newApiTokenPlaintext.isBlank() -> existing.encryptedApiToken
            else -> cipher.encrypt(newApiTokenPlaintext)
        }
        val credentialsChanged = existing.login != login.trim() ||
            existing.server != server.trim() ||
            existing.broker != broker.trim() ||
            existing.bridgeUrl != bridgeUrl.trim() ||
            !newPasswordPlaintext.isNullOrBlank() ||
            !newApiTokenPlaintext.isNullOrBlank()

        dao.upsertAccountProfile(
            existing.copy(
                broker = broker.trim(),
                server = server.trim(),
                login = login.trim(),
                encryptedPassword = encPass,
                encryptedApiToken = encToken,
                bridgeUrl = bridgeUrl.trim(),
                accountType = accountType.trim(),
                currency = currency.trim().uppercase(),
                displayCurrency = displayCurrency?.trim()?.uppercase() ?: existing.displayCurrency,
                isVerified = if (credentialsChanged) false else existing.isVerified,
                lastVerifiedMs = if (credentialsChanged) null else existing.lastVerifiedMs,
                lastError = if (credentialsChanged) "Re-verification required after credential update" else existing.lastError
            )
        )
        logEvent(
            category = LogCategory.ACCOUNT,
            level = LogLevel.INFO,
            message = "${environment.name} account profile updated",
            details = "Login updated; credentials encrypted via Android Keystore AES-256-GCM",
            source = "JARVIS"
        )
    }

    suspend fun updateDisplayCurrency(environment: TradingEnvironment, displayCurrency: String) {
        val existing = dao.getAccountProfile(environment.name) ?: defaultProfileEntity(environment)
        dao.upsertAccountProfile(existing.copy(displayCurrency = displayCurrency.trim().uppercase()))
    }

    suspend fun updateVerificationResult(
        environment: TradingEnvironment,
        verified: Boolean,
        verifiedCurrency: String?,
        marginMode: AccountMarginMode?,
        error: String?,
        verifiedBroker: String? = null,
        verifiedServer: String? = null
    ) {
        val existing = dao.getAccountProfile(environment.name) ?: defaultProfileEntity(environment)
        dao.upsertAccountProfile(
            existing.copy(
                broker = verifiedBroker?.takeIf { it.isNotBlank() } ?: existing.broker,
                server = verifiedServer?.takeIf { it.isNotBlank() } ?: existing.server,
                isVerified = verified,
                lastVerifiedMs = if (verified) System.currentTimeMillis() else existing.lastVerifiedMs,
                currency = verifiedCurrency ?: existing.currency,
                marginMode = marginMode?.name ?: existing.marginMode,
                lastError = error
            )
        )
    }

    suspend fun getDecryptedCredentials(environment: TradingEnvironment): Pair<String, String> {
        val entity = dao.getAccountProfile(environment.name) ?: return "" to ""
        val pass = if (entity.encryptedPassword.isNotEmpty()) cipher.decrypt(entity.encryptedPassword) else ""
        val token = if (entity.encryptedApiToken.isNotEmpty()) cipher.decrypt(entity.encryptedApiToken) else ""
        return pass to token
    }

    suspend fun saveRiskConfig(config: RiskConfig) {
        dao.upsertRiskConfig(config.toEntity())
        logEvent(
            category = LogCategory.RISK,
            level = LogLevel.INFO,
            message = "Risk limits updated",
            details = "MaxLoss=${config.maxBasketLoss} ${config.riskReferenceCurrency}, TrailAct=${config.trailingActivationProfit}, AdaptiveTP=${config.adaptiveTpThreshold}, MinFreeMargin=${config.minFreeMargin}",
            source = "JARVIS"
        )
    }

    suspend fun getRiskConfigSnapshot(): RiskConfig {
        return dao.getRiskConfig()?.toDomain() ?: RiskConfig()
    }

    suspend fun getProgressionSnapshot(): ProgressionState {
        return dao.getProgressionState()?.toDomain() ?: ProgressionState()
    }

    suspend fun saveProgressionState(state: ProgressionState) {
        dao.upsertProgressionState(state.toEntity())
    }

    suspend fun getActiveBasketSnapshot(): ActiveBasket? {
        val basket = dao.getActiveBasket() ?: return null
        val positions = dao.getOpenPositions().map { it.toDomain() }
        return basket.toDomain(positions)
    }

    suspend fun getClosedBasketsSnapshot(): List<ClosedBasket> {
        val baskets = dao.getClosedBaskets()
        return baskets.map { entity ->
            val trades = dao.getClosedTradesForBasket(entity.basketId).map { it.toDomain() }
            entity.toDomain(trades)
        }
    }

    suspend fun getClosedBasketsInWindow(startMs: Long, endMs: Long): List<ClosedBasket> {
        return getClosedBasketsSnapshot().filter { it.closeTimeMs in startMs..endMs }
    }

    suspend fun getSignalsInWindow(startMs: Long, endMs: Long): List<ProcessedSignalEntity> {
        return dao.getSignalsInWindow(startMs, endMs)
    }

    suspend fun getSystemLogsInWindow(startMs: Long, endMs: Long): List<SystemLogEntry> {
        return dao.getSystemLogsInWindow(startMs, endMs).map { it.toDomain() }
    }

    suspend fun getTodayRealizedPnl(): Double {
        val now = System.currentTimeMillis()
        val startOfDayMs = now - (now % 86_400_000L)
        return dao.getClosedBaskets()
            .filter { it.closeTimeMs >= startOfDayMs }
            .sumOf { it.netRealizedPnl }
    }

    suspend fun updateActiveBasketState(basket: ActiveBasket) {
        dao.upsertActiveBasket(basket.toEntity())
        dao.upsertOpenPositions(basket.positions.map { it.toEntity() })
    }

    suspend fun clearActiveBasket() {
        dao.deleteAllOpenPositions()
        dao.deleteActiveBasket()
    }

    suspend fun isSignalAlreadyProcessed(signalId: String): Boolean {
        return dao.isSignalProcessed(signalId)
    }

    suspend fun recordRejectedSignal(signalId: String, direction: String, score: Int, reason: String) {
        dao.insertProcessedSignal(
            ProcessedSignalEntity(
                signalId = signalId,
                timestampMs = System.currentTimeMillis(),
                direction = direction,
                accepted = false,
                heuristicScore = score,
                summaryReason = reason
            )
        )
    }

    suspend fun persistOpenedBasket(
        basket: ActiveBasket,
        heuristicScore: Int,
        reason: String,
        source: String = "BROKER"
    ) {
        dao.persistOpenedBasketTransaction(
            basket = basket.toEntity(),
            positions = basket.positions.map { it.toEntity() },
            signal = ProcessedSignalEntity(
                signalId = basket.signalId,
                timestampMs = basket.openedAtMs,
                direction = basket.direction.name,
                accepted = true,
                heuristicScore = heuristicScore,
                summaryReason = reason
            ),
            log = SystemLogEntity(
                timestampMs = System.currentTimeMillis(),
                category = LogCategory.TRADE.name,
                level = LogLevel.INFO.name,
                message = "Basket ${basket.basketId} opened (${basket.direction.name}, ${basket.positionCount} pos, ${"%.2f".format(basket.aggregateLots)} lots)",
                details = reason,
                source = source
            )
        )
    }

    suspend fun persistClosedBasket(
        closedBasket: ClosedBasket,
        updatedProgression: ProgressionState,
        source: String = "BROKER"
    ) {
        dao.persistClosedBasketTransaction(
            closedBasket = closedBasket.toEntity(),
            closedTrades = closedBasket.trades.map { it.toEntity() },
            updatedProgression = updatedProgression.toEntity(),
            log = SystemLogEntity(
                timestampMs = System.currentTimeMillis(),
                category = LogCategory.TRADE.name,
                level = if (closedBasket.outcome == BasketOutcome.LOSS) LogLevel.WARNING.name else LogLevel.INFO.name,
                message = "Basket ${closedBasket.basketId} closed [${closedBasket.outcome.name}] P/L: ${"%+.2f".format(closedBasket.netRealizedPnl)} | Next size: ${updatedProgression.nextBasketSize}",
                details = closedBasket.exitReason,
                source = source
            )
        )
    }

    suspend fun getConnectionModeSnapshot(): ConnectionMode {
        val raw = dao.getAppState()?.connectionMode ?: return ConnectionMode.MT5_BRIDGE
        return runCatching { ConnectionMode.valueOf(raw) }.getOrDefault(ConnectionMode.MT5_BRIDGE)
    }

    suspend fun setConnectionMode(mode: ConnectionMode) {
        val current = dao.getAppState()
        dao.upsertAppState(
            (current ?: AppStateEntity(1, TradingEnvironment.DEMO.name, mode.name, null, "")).copy(
                connectionMode = mode.name
            )
        )
    }

    suspend fun getAutoExecutionEnabledSnapshot(): Boolean {
        return dao.getAppState()?.autoExecutionEnabled ?: true
    }

    suspend fun setAutoExecutionEnabled(enabled: Boolean) {
        val current = dao.getAppState()
        dao.upsertAppState(
            (current ?: AppStateEntity(1, TradingEnvironment.DEMO.name, ConnectionMode.MT5_BRIDGE.name, null, "", enabled))
                .copy(autoExecutionEnabled = enabled)
        )
    }

    suspend fun recordExecutionAttempt(record: ExecutionAttemptRecord) {
        dao.insertExecutionAttempt(record.toEntity())
    }

    suspend fun hasSuccessfulOrInFlightExecution(signalId: String, basketId: String): Boolean {
        return dao.hasSuccessfulOrInFlightExecution(signalId, basketId)
    }

    suspend fun setActiveEnvironmentPersisted(env: TradingEnvironment, summary: String) {
        val current = dao.getAppState()
        dao.upsertAppState(
            (current ?: AppStateEntity(1, env.name, ConnectionMode.MT5_BRIDGE.name, null, summary)).copy(
                activeEnvironment = env.name,
                lastReconciliationMs = System.currentTimeMillis(),
                reconciliationSummary = summary
            )
        )
    }

    suspend fun getDailyReportForDate(reportDate: String): DailyReport? {
        return dao.getDailyReportForDate(reportDate)?.toDomain()
    }

    suspend fun saveDailyReport(report: DailyReport) {
        dao.insertDailyReport(report.toEntity())
        logEvent(
            category = LogCategory.REPORT,
            level = LogLevel.INFO,
            message = "23:00 Daily Report saved (${report.reportDate})${if (report.isRecoveredMissedReport) " [RECOVERED]" else ""}",
            details = "Baskets=${report.totalBaskets} | Net=${"%+.2f".format(report.netRealizedPnl)} ${report.accountCurrency} | WinRate=${"%.1f".format(report.winRatePct)}%",
            source = "JARVIS"
        )
    }

    suspend fun getVoiceSettingsSnapshot(): VoiceSettings {
        return dao.getVoiceSettings()?.toDomain() ?: VoiceSettings()
    }

    suspend fun saveVoiceSettings(settings: VoiceSettings) {
        dao.upsertVoiceSettings(settings.toEntity())
    }

    suspend fun recordVoiceEvent(record: VoiceAnnouncementRecord) {
        dao.insertVoiceEvent(
            VoiceEventEntity(
                timestampMs = record.timestampMs,
                eventType = record.eventType.name,
                spokenText = record.spokenText,
                deliveredViaTts = record.deliveredViaTts
            )
        )
    }

    suspend fun getAlertFeedbackSettingsSnapshot(): AlertFeedbackSettings {
        return dao.getAlertFeedbackSettings()?.toDomain() ?: AlertFeedbackSettings()
    }

    suspend fun saveAlertFeedbackSettings(settings: AlertFeedbackSettings) {
        dao.upsertAlertFeedbackSettings(settings.toEntity())
    }

    suspend fun recordAlertDispatchEvent(record: AlertDispatchRecord) {
        dao.insertAlertDispatchEvent(
            AlertDispatchEntity(
                timestampMs = record.timestampMs,
                eventKind = record.eventKind.name,
                summary = record.summary,
                audioPlayed = record.audioPlayed,
                hapticTriggered = record.hapticTriggered,
                tonePreset = record.tonePreset.name,
                hapticPreset = record.hapticPreset.name
            )
        )
    }

    suspend fun logEvent(
        category: LogCategory,
        level: LogLevel,
        message: String,
        details: String = "",
        source: String = "JARVIS"
    ) {
        dao.insertSystemLog(
            SystemLogEntity(
                timestampMs = System.currentTimeMillis(),
                category = category.name,
                level = level.name,
                message = message,
                details = details,
                source = source
            )
        )
    }

    private fun defaultProfile(env: TradingEnvironment): AccountProfile = when (env) {
        TradingEnvironment.DEMO -> AccountProfile(
            environment = TradingEnvironment.DEMO,
            broker = "",
            server = "",
            login = "",
            hasStoredPassword = false,
            hasStoredApiToken = false,
            bridgeUrl = DEFAULT_TAILSCALE_BRIDGE_URL,
            accountType = "Hedging Demo",
            currency = "USD",
            displayCurrency = "USD",
            isVerified = false,
            lastVerifiedMs = null,
            marginMode = AccountMarginMode.HEDGING,
            lastError = "Enter broker, server, login & API token to connect via MT5 Bridge"
        )
        TradingEnvironment.LIVE -> AccountProfile(
            environment = TradingEnvironment.LIVE,
            broker = "",
            server = "",
            login = "",
            hasStoredPassword = false,
            hasStoredApiToken = false,
            bridgeUrl = "https://localhost:8443",
            accountType = "Standard / Cent Hedging",
            currency = "USD",
            displayCurrency = "USD",
            isVerified = false,
            lastVerifiedMs = null,
            marginMode = AccountMarginMode.HEDGING,
            lastError = "Enter broker, server, login, password & verify via MT5 Bridge"
        )
    }

    private fun defaultProfileEntity(env: TradingEnvironment): AccountProfileEntity {
        val d = defaultProfile(env)
        return AccountProfileEntity(
            environment = env.name,
            broker = d.broker,
            server = d.server,
            login = d.login,
            encryptedPassword = "",
            encryptedApiToken = "",
            bridgeUrl = d.bridgeUrl,
            accountType = d.accountType,
            currency = d.currency,
            displayCurrency = d.displayCurrency,
            isVerified = false,
            lastVerifiedMs = null,
            marginMode = d.marginMode.name,
            lastError = d.lastError
        )
    }

    private fun AccountProfileEntity.toDomain() = AccountProfile(
        environment = TradingEnvironment.valueOf(environment),
        broker = broker,
        server = server,
        login = login,
        hasStoredPassword = encryptedPassword.isNotEmpty(),
        hasStoredApiToken = encryptedApiToken.isNotEmpty(),
        bridgeUrl = bridgeUrl,
        accountType = accountType,
        currency = currency,
        displayCurrency = displayCurrency,
        isVerified = isVerified,
        lastVerifiedMs = lastVerifiedMs,
        marginMode = runCatching { AccountMarginMode.valueOf(marginMode) }.getOrDefault(AccountMarginMode.HEDGING),
        lastError = lastError
    )

    private fun RiskConfigEntity.toDomain() = RiskConfig(
        maxBasketLoss = maxBasketLoss,
        trailingActivationProfit = trailingActivationProfit,
        trailingDistance = trailingDistance,
        adaptiveTpThreshold = adaptiveTpThreshold,
        riskReferenceCurrency = riskReferenceCurrency,
        maxSpreadPoints = maxSpreadPoints,
        maxSlippagePoints = maxSlippagePoints,
        maxAggregateLots = maxAggregateLots,
        maxConcurrentBaskets = maxConcurrentBaskets,
        maxConcurrentPositions = maxConcurrentPositions,
        minMarginLevelPct = minMarginLevelPct,
        minFreeMargin = minFreeMargin,
        dailyLossLimit = dailyLossLimit,
        maxPeakToTroughDrawdown = maxPeakToTroughDrawdown,
        accountEquityFloor = accountEquityFloor,
        scanIntervalSeconds = scanIntervalSeconds,
        lotPerPosition = lotPerPosition,
        confirmedCurrency = confirmedCurrency
    )

    private fun RiskConfig.toEntity() = RiskConfigEntity(
        id = 1,
        maxBasketLoss = maxBasketLoss,
        trailingActivationProfit = trailingActivationProfit,
        trailingDistance = trailingDistance,
        adaptiveTpThreshold = adaptiveTpThreshold,
        riskReferenceCurrency = riskReferenceCurrency,
        maxSpreadPoints = maxSpreadPoints,
        maxSlippagePoints = maxSlippagePoints,
        maxAggregateLots = maxAggregateLots,
        maxConcurrentBaskets = maxConcurrentBaskets,
        maxConcurrentPositions = maxConcurrentPositions,
        minMarginLevelPct = minMarginLevelPct,
        minFreeMargin = minFreeMargin,
        dailyLossLimit = dailyLossLimit,
        maxPeakToTroughDrawdown = maxPeakToTroughDrawdown,
        accountEquityFloor = accountEquityFloor,
        scanIntervalSeconds = scanIntervalSeconds,
        lotPerPosition = lotPerPosition,
        confirmedCurrency = confirmedCurrency
    )

    private fun ProgressionStateEntity.toDomain() = ProgressionState(
        nextBasketSize = nextBasketSize,
        progressionWinCounter = progressionWinCounter,
        consecutiveWins = consecutiveWins,
        consecutiveLosses = consecutiveLosses,
        maxWinStreak = maxWinStreak,
        maxLossStreak = maxLossStreak,
        historyNodes = historyCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.ifEmpty { listOf(7) }
    )

    private fun ProgressionState.toEntity() = ProgressionStateEntity(
        id = 1,
        nextBasketSize = nextBasketSize,
        progressionWinCounter = progressionWinCounter,
        consecutiveWins = consecutiveWins,
        consecutiveLosses = consecutiveLosses,
        maxWinStreak = maxWinStreak,
        maxLossStreak = maxLossStreak,
        historyCsv = historyNodes.takeLast(14).joinToString(",")
    )

    private fun ActiveBasketEntity.toDomain(positions: List<OpenPosition>) = ActiveBasket(
        basketId = basketId,
        signalId = signalId,
        environment = TradingEnvironment.valueOf(environment),
        symbol = symbol,
        direction = TradeDirection.valueOf(direction),
        positions = positions,
        openedAtMs = openedAtMs,
        initialStopLoss = initialStopLoss,
        trailingActivationThreshold = trailingActivationThreshold,
        trailingDistance = trailingDistance,
        trailingActivated = trailingActivated,
        highWaterProfit = highWaterProfit,
        protectedFloor = protectedFloor,
        adaptiveTarget = adaptiveTarget,
        adaptiveExtensionsCount = adaptiveExtensionsCount,
        continuationState = ContinuationState.valueOf(continuationState),
        status = BasketStatus.valueOf(status),
        marketConditionAtEntry = marketConditionAtEntry
    )

    private fun ActiveBasket.toEntity() = ActiveBasketEntity(
        basketId = basketId,
        signalId = signalId,
        environment = environment.name,
        symbol = symbol,
        direction = direction.name,
        openedAtMs = openedAtMs,
        initialStopLoss = initialStopLoss,
        trailingActivationThreshold = trailingActivationThreshold,
        trailingDistance = trailingDistance,
        trailingActivated = trailingActivated,
        highWaterProfit = highWaterProfit,
        protectedFloor = protectedFloor,
        adaptiveTarget = adaptiveTarget,
        adaptiveExtensionsCount = adaptiveExtensionsCount,
        continuationState = continuationState.name,
        status = status.name,
        marketConditionAtEntry = marketConditionAtEntry
    )

    private fun OpenPositionEntity.toDomain() = OpenPosition(
        ticket = ticket,
        basketId = basketId,
        symbol = symbol,
        direction = TradeDirection.valueOf(direction),
        lotSize = lotSize,
        openPrice = openPrice,
        currentPrice = currentPrice,
        floatingProfit = floatingProfit,
        swap = swap,
        commission = commission,
        fee = fee,
        openTimeMs = openTimeMs
    )

    private fun OpenPosition.toEntity() = OpenPositionEntity(
        ticket = ticket,
        basketId = basketId,
        symbol = symbol,
        direction = direction.name,
        lotSize = lotSize,
        openPrice = openPrice,
        currentPrice = currentPrice,
        floatingProfit = floatingProfit,
        swap = swap,
        commission = commission,
        fee = fee,
        openTimeMs = openTimeMs
    )

    private fun ClosedBasketEntity.toDomain(trades: List<ClosedTrade>) = ClosedBasket(
        basketId = basketId,
        environment = TradingEnvironment.valueOf(environment),
        direction = TradeDirection.valueOf(direction),
        positionCount = positionCount,
        aggregateLots = aggregateLots,
        openTimeMs = openTimeMs,
        closeTimeMs = closeTimeMs,
        averageEntryPrice = averageEntryPrice,
        averageExitPrice = averageExitPrice,
        totalCommission = totalCommission,
        totalSwap = totalSwap,
        netRealizedPnl = netRealizedPnl,
        highWaterProfit = highWaterProfit,
        exitReason = exitReason,
        outcome = BasketOutcome.valueOf(outcome),
        marketCondition = marketCondition,
        trades = trades
    )

    private fun ClosedBasket.toEntity() = ClosedBasketEntity(
        basketId = basketId,
        environment = environment.name,
        direction = direction.name,
        positionCount = positionCount,
        aggregateLots = aggregateLots,
        openTimeMs = openTimeMs,
        closeTimeMs = closeTimeMs,
        averageEntryPrice = averageEntryPrice,
        averageExitPrice = averageExitPrice,
        totalCommission = totalCommission,
        totalSwap = totalSwap,
        netRealizedPnl = netRealizedPnl,
        highWaterProfit = highWaterProfit,
        exitReason = exitReason,
        outcome = outcome.name,
        marketCondition = marketCondition
    )

    private fun ClosedTradeEntity.toDomain() = ClosedTrade(
        ticket = ticket,
        basketId = basketId,
        symbol = symbol,
        direction = TradeDirection.valueOf(direction),
        openTimeMs = openTimeMs,
        closeTimeMs = closeTimeMs,
        entryPrice = entryPrice,
        exitPrice = exitPrice,
        lotSize = lotSize,
        commission = commission,
        swap = swap,
        netRealizedResult = netRealizedResult
    )

    private fun ClosedTrade.toEntity() = ClosedTradeEntity(
        ticket = ticket,
        basketId = basketId,
        symbol = symbol,
        direction = direction.name,
        openTimeMs = openTimeMs,
        closeTimeMs = closeTimeMs,
        entryPrice = entryPrice,
        exitPrice = exitPrice,
        lotSize = lotSize,
        commission = commission,
        swap = swap,
        netRealizedResult = netRealizedResult
    )

    private fun SystemLogEntity.toDomain() = SystemLogEntry(
        id = id,
        timestampMs = timestampMs,
        category = runCatching { LogCategory.valueOf(category) }.getOrDefault(LogCategory.SYSTEM),
        level = runCatching { LogLevel.valueOf(level) }.getOrDefault(LogLevel.INFO),
        message = message,
        details = details,
        source = source
    )

    private fun DailyReportEntity.toDomain() = DailyReport(
        reportDate = reportDate,
        timezoneId = timezoneId,
        generatedAtMs = generatedAtMs,
        isRecoveredMissedReport = isRecoveredMissedReport,
        environment = runCatching { TradingEnvironment.valueOf(environment) }.getOrDefault(TradingEnvironment.DEMO),
        accountLoginMasked = accountLoginMasked,
        accountCurrency = accountCurrency,
        displayCurrency = displayCurrency,
        totalBaskets = totalBaskets,
        totalPositions = totalPositions,
        winningBaskets = winningBaskets,
        losingBaskets = losingBaskets,
        breakevenBaskets = breakevenBaskets,
        winRatePct = winRatePct,
        grossProfit = grossProfit,
        grossLoss = grossLoss,
        netRealizedPnl = netRealizedPnl,
        unrealizedFloatingPnl = unrealizedFloatingPnl,
        tradingCosts = tradingCosts,
        averageWin = averageWin,
        averageLoss = averageLoss,
        largestWin = largestWin,
        largestLoss = largestLoss,
        maxIntradayDrawdown = maxIntradayDrawdown,
        maxExposureLots = maxExposureLots,
        rejectedSignalsCount = rejectedSignalsCount,
        executionFailuresCount = executionFailuresCount,
        riskEventsCount = riskEventsCount,
        reconciliationStatus = reconciliationStatus,
        summaryNarrative = summaryNarrative,
        observationsAndRecommendations = observationsAndRecommendations
    )

    private fun DailyReport.toEntity() = DailyReportEntity(
        reportDate = reportDate,
        timezoneId = timezoneId,
        generatedAtMs = generatedAtMs,
        isRecoveredMissedReport = isRecoveredMissedReport,
        environment = environment.name,
        accountLoginMasked = accountLoginMasked,
        accountCurrency = accountCurrency,
        displayCurrency = displayCurrency,
        totalBaskets = totalBaskets,
        totalPositions = totalPositions,
        winningBaskets = winningBaskets,
        losingBaskets = losingBaskets,
        breakevenBaskets = breakevenBaskets,
        winRatePct = winRatePct,
        grossProfit = grossProfit,
        grossLoss = grossLoss,
        netRealizedPnl = netRealizedPnl,
        unrealizedFloatingPnl = unrealizedFloatingPnl,
        tradingCosts = tradingCosts,
        averageWin = averageWin,
        averageLoss = averageLoss,
        largestWin = largestWin,
        largestLoss = largestLoss,
        maxIntradayDrawdown = maxIntradayDrawdown,
        maxExposureLots = maxExposureLots,
        rejectedSignalsCount = rejectedSignalsCount,
        executionFailuresCount = executionFailuresCount,
        riskEventsCount = riskEventsCount,
        reconciliationStatus = reconciliationStatus,
        summaryNarrative = summaryNarrative,
        observationsAndRecommendations = observationsAndRecommendations
    )

    private fun VoiceSettingsEntity.toDomain() = VoiceSettings(
        muted = muted,
        speechRate = speechRate,
        pitch = pitch,
        volume = volume,
        announceSessionOpen = announceSessionOpen,
        announceOpportunity = announceOpportunity,
        announceExecution = announceExecution,
        announceClosures = announceClosures,
        announceCriticalAlerts = announceCriticalAlerts,
        announceDailyReport = announceDailyReport
    )

    private fun VoiceSettings.toEntity() = VoiceSettingsEntity(
        id = 1,
        muted = muted,
        speechRate = speechRate,
        pitch = pitch,
        volume = volume,
        announceSessionOpen = announceSessionOpen,
        announceOpportunity = announceOpportunity,
        announceExecution = announceExecution,
        announceClosures = announceClosures,
        announceCriticalAlerts = announceCriticalAlerts,
        announceDailyReport = announceDailyReport
    )

    private fun VoiceEventEntity.toDomain() = VoiceAnnouncementRecord(
        id = id,
        timestampMs = timestampMs,
        eventType = runCatching { VoiceEventType.valueOf(eventType) }.getOrDefault(VoiceEventType.CRITICAL_WARNING),
        spokenText = spokenText,
        deliveredViaTts = deliveredViaTts
    )

    private fun AlertFeedbackSettingsEntity.toDomain() = AlertFeedbackSettings(
        audioAlertsEnabled = audioAlertsEnabled,
        hapticFeedbackEnabled = hapticFeedbackEnabled,
        respectSystemSilentMode = respectSystemSilentMode,
        overrideSilentForCritical = overrideSilentForCritical,
        alertVolumePct = alertVolumePct,
        hapticIntensityPct = hapticIntensityPct,
        alertTakeProfitHit = alertTakeProfitHit,
        takeProfitTone = runCatching { AlertTonePreset.valueOf(takeProfitTone) }.getOrDefault(AlertTonePreset.TACTICAL_CHIME),
        takeProfitHaptic = runCatching { HapticPatternPreset.valueOf(takeProfitHaptic) }.getOrDefault(HapticPatternPreset.DOUBLE_TAP),
        alertMarginWarning = alertMarginWarning,
        marginWarningTone = runCatching { AlertTonePreset.valueOf(marginWarningTone) }.getOrDefault(AlertTonePreset.DOUBLE_PULSE),
        marginWarningHaptic = runCatching { HapticPatternPreset.valueOf(marginWarningHaptic) }.getOrDefault(HapticPatternPreset.TRIPLE_BURST),
        alertEmergencyDisarm = alertEmergencyDisarm,
        emergencyDisarmTone = runCatching { AlertTonePreset.valueOf(emergencyDisarmTone) }.getOrDefault(AlertTonePreset.URGENT_SIREN),
        emergencyDisarmHaptic = runCatching { HapticPatternPreset.valueOf(emergencyDisarmHaptic) }.getOrDefault(HapticPatternPreset.CRITICAL_SOS),
        alertTrailingAndExecution = alertTrailingAndExecution,
        executionTone = runCatching { AlertTonePreset.valueOf(executionTone) }.getOrDefault(AlertTonePreset.SONAR_PING),
        executionHaptic = runCatching { HapticPatternPreset.valueOf(executionHaptic) }.getOrDefault(HapticPatternPreset.SOFT_PULSE)
    )

    private fun AlertFeedbackSettings.toEntity() = AlertFeedbackSettingsEntity(
        id = 1,
        audioAlertsEnabled = audioAlertsEnabled,
        hapticFeedbackEnabled = hapticFeedbackEnabled,
        respectSystemSilentMode = respectSystemSilentMode,
        overrideSilentForCritical = overrideSilentForCritical,
        alertVolumePct = alertVolumePct,
        hapticIntensityPct = hapticIntensityPct,
        alertTakeProfitHit = alertTakeProfitHit,
        takeProfitTone = takeProfitTone.name,
        takeProfitHaptic = takeProfitHaptic.name,
        alertMarginWarning = alertMarginWarning,
        marginWarningTone = marginWarningTone.name,
        marginWarningHaptic = marginWarningHaptic.name,
        alertEmergencyDisarm = alertEmergencyDisarm,
        emergencyDisarmTone = emergencyDisarmTone.name,
        emergencyDisarmHaptic = emergencyDisarmHaptic.name,
        alertTrailingAndExecution = alertTrailingAndExecution,
        executionTone = executionTone.name,
        executionHaptic = executionHaptic.name
    )

    private fun AlertDispatchEntity.toDomain() = AlertDispatchRecord(
        id = id,
        timestampMs = timestampMs,
        eventKind = runCatching { AlertEventKind.valueOf(eventKind) }.getOrDefault(AlertEventKind.EMERGENCY_DISARM),
        summary = summary,
        audioPlayed = audioPlayed,
        hapticTriggered = hapticTriggered,
        tonePreset = runCatching { AlertTonePreset.valueOf(tonePreset) }.getOrDefault(AlertTonePreset.TACTICAL_CHIME),
        hapticPreset = runCatching { HapticPatternPreset.valueOf(hapticPreset) }.getOrDefault(HapticPatternPreset.DOUBLE_TAP)
    )

    private fun ExecutionAttemptEntity.toDomain() = ExecutionAttemptRecord(
        id = id,
        timestampMs = timestampMs,
        signalId = signalId,
        basketId = basketId,
        environment = runCatching { TradingEnvironment.valueOf(environment) }.getOrDefault(TradingEnvironment.DEMO),
        symbol = symbol,
        direction = runCatching { TradeDirection.valueOf(direction) }.getOrDefault(TradeDirection.BUY),
        requestedCount = requestedCount,
        openedCount = openedCount,
        lotPerPosition = lotPerPosition,
        maxSlippagePoints = maxSlippagePoints,
        endpoint = endpoint,
        httpStatus = httpStatus,
        lifecycleState = runCatching { ExecutionLifecycleState.valueOf(lifecycleState) }.getOrDefault(ExecutionLifecycleState.FAILED),
        bridgeResponseSummary = bridgeResponseSummary,
        errorCategory = errorCategory,
        errorReason = errorReason
    )

    private fun ExecutionAttemptRecord.toEntity() = ExecutionAttemptEntity(
        id = id,
        timestampMs = timestampMs,
        signalId = signalId,
        basketId = basketId,
        environment = environment.name,
        symbol = symbol,
        direction = direction.name,
        requestedCount = requestedCount,
        openedCount = openedCount,
        lotPerPosition = lotPerPosition,
        maxSlippagePoints = maxSlippagePoints,
        endpoint = endpoint,
        httpStatus = httpStatus,
        lifecycleState = lifecycleState.name,
        bridgeResponseSummary = bridgeResponseSummary,
        errorCategory = errorCategory,
        errorReason = errorReason
    )
}
