package com.example.engine

import com.example.core.model.AccountIdentity
import com.example.core.model.AccountMarginMode
import com.example.core.model.AccountProfile
import com.example.core.model.ActiveBasket
import com.example.core.model.AuthorizationPreflightReport
import com.example.core.model.RiskConfig
import com.example.core.model.TradingEnvironment
import com.example.core.model.VerificationCheckItem
import com.example.core.model.VerificationReport
import com.example.gateway.Mt5Gateway
import com.example.persistence.JarvisRepository

sealed class EnvironmentSwitchResult {
    data class Success(val newEnv: TradingEnvironment, val report: VerificationReport) : EnvironmentSwitchResult()
    data class Blocked(val reason: String) : EnvironmentSwitchResult()
}

class AccountManager(
    private val repository: JarvisRepository
) {

    suspend fun verifyProfile(
        profile: AccountProfile,
        gateway: Mt5Gateway
    ): VerificationReport {
        val (password, token) = repository.getDecryptedCredentials(profile.environment)
        val checks = mutableListOf<VerificationCheckItem>()

        if (profile.login.isBlank() || profile.server.isBlank()) {
            checks.add(VerificationCheckItem("1. Credentials Present", false, "Login and server must be configured"))
            repository.updateVerificationResult(profile.environment, false, null, null, "Missing login or server")
            return VerificationReport(
                environment = profile.environment,
                passed = false,
                checks = checks,
                runtimeInfo = null,
                summaryMessage = "Configure broker, server, and login before verification.",
                verifiedAtMs = System.currentTimeMillis()
            )
        }

        val runtimeResult = gateway.connectAndVerify(profile, password, token)
        if (runtimeResult.isFailure) {
            val err = runtimeResult.exceptionOrNull()?.message ?: "MT5 verification failed"
            checks.add(VerificationCheckItem("1. Terminal Connectivity", false, err))
            repository.updateVerificationResult(profile.environment, false, null, null, err)
            return VerificationReport(
                environment = profile.environment,
                passed = false,
                checks = checks,
                runtimeInfo = null,
                summaryMessage = err,
                verifiedAtMs = System.currentTimeMillis()
            )
        }

        val info = runtimeResult.getOrThrow()
        val spec = info.symbolSpec

        val loginMatch = info.login.trim() == profile.login.trim()
        val brokerMatch = profile.broker.isBlank() ||
            info.broker.contains(profile.broker.trim().take(4), ignoreCase = true) ||
            profile.broker.contains(info.broker.trim().take(4), ignoreCase = true)
        val serverMatch = info.server.equals(profile.server.trim(), ignoreCase = true)
        val envMatch = when (profile.environment) {
            TradingEnvironment.DEMO -> !info.isRealAccount
            TradingEnvironment.LIVE -> info.isRealAccount
        }
        val hedgingOk = info.marginMode == AccountMarginMode.HEDGING
        val symbolOk = info.resolvedGoldSymbol != null && spec?.tradeAllowed == true
        val marketQuoteRes = if (symbolOk) gateway.fetchQuote(info.resolvedGoldSymbol!!) else Result.failure(IllegalStateException("No symbol"))
        val marketDataCurrent = marketQuoteRes.isSuccess &&
            (System.currentTimeMillis() - marketQuoteRes.getOrThrow().timestampMs) <= 20_000L

        checks.add(VerificationCheckItem("1. Terminal Available", info.terminalAvailable, if (info.terminalAvailable) "Ready" else "Unavailable"))
        checks.add(VerificationCheckItem("2. Terminal Connected", info.terminalConnected, if (info.terminalConnected) "Connected" else "Offline"))
        checks.add(VerificationCheckItem("3. Account Login", loginMatch, "${info.login} (expected ${profile.login})"))
        checks.add(VerificationCheckItem("4. Broker / Company", brokerMatch && info.broker.isNotBlank(), info.broker.ifBlank { "Unspecified" }))
        checks.add(VerificationCheckItem("5. Exact Server", serverMatch, "${info.server} (expected ${profile.server})"))
        checks.add(VerificationCheckItem("6. Account Currency", info.currency.isNotBlank(), info.currency))
        checks.add(VerificationCheckItem("7. Balance & Equity", info.balance >= 0.0 && info.equity >= 0.0, "Bal=${"%.2f".format(info.balance)} / Eq=${"%.2f".format(info.equity)} ${info.currency}"))
        checks.add(VerificationCheckItem("8. Margin Free & Level", info.freeMargin >= 0.0, "Free=${"%.2f".format(info.freeMargin)} ${info.currency}, Level=${"%.1f".format(info.marginLevelPct)}%"))
        checks.add(VerificationCheckItem("9. Leverage & Mode", info.leverage > 0 && hedgingOk, "1:${info.leverage} / ${info.marginMode.name}"))
        checks.add(VerificationCheckItem("10. Account Environment", envMatch, if (info.isRealAccount) "REAL Account" else "DEMO Account"))
        checks.add(VerificationCheckItem("11. Trade Permissions", info.tradeAllowed, if (info.tradeAllowed) "Permitted" else "Disabled"))
        checks.add(VerificationCheckItem("12. XAUUSD Symbol", symbolOk, info.resolvedGoldSymbol ?: "Gold symbol unavailable"))
        checks.add(VerificationCheckItem("13. Contract Specs", spec != null, if (spec != null) "CS=${spec.contractSize}, Step=${spec.volumeStep}, StopLvl=${spec.stopLevelPoints}, ${spec.executionMode}" else "Missing"))
        checks.add(VerificationCheckItem("14. Live Gold Quote", marketDataCurrent, if (marketDataCurrent) "Bid=${marketQuoteRes.getOrNull()?.bid} Spread=${marketQuoteRes.getOrNull()?.spreadPoints}pts" else "Stale or unavailable"))

        val allPassed = checks.all { it.passed }
        val summary = when {
            !info.terminalAvailable || !info.terminalConnected -> "Terminal offline or unavailable."
            !envMatch && profile.environment == TradingEnvironment.DEMO ->
                "Rejected: DEMO profile connected to a REAL account."
            !envMatch && profile.environment == TradingEnvironment.LIVE ->
                "Rejected: LIVE profile connected to a DEMO account."
            !loginMatch -> "Rejected: Connected login (${info.login}) does not match profile login (${profile.login})."
            !serverMatch -> "Rejected: Connected server (${info.server}) does not match profile server (${profile.server})."
            !hedgingOk -> "Rejected: Account uses NETTING mode; HEDGING is required for multi-position baskets."
            !allPassed -> "Verification failed: ${checks.first { !it.passed }.criterion}"
            else -> "Verified ${profile.environment.name} account ${info.login} @ ${info.broker} (${info.currency}, ${info.marginMode.name})"
        }

        repository.updateVerificationResult(
            environment = profile.environment,
            verified = allPassed,
            verifiedCurrency = info.currency,
            marginMode = info.marginMode,
            error = if (allPassed) null else summary,
            verifiedBroker = info.broker,
            verifiedServer = info.server
        )

        return VerificationReport(
            environment = profile.environment,
            passed = allPassed,
            checks = checks,
            runtimeInfo = info,
            summaryMessage = summary,
            verifiedAtMs = System.currentTimeMillis(),
            terminalAvailable = info.terminalAvailable,
            terminalConnected = info.terminalConnected,
            accountAuthenticated = info.terminalConnected && loginMatch,
            accountIdentityVerified = loginMatch && serverMatch && envMatch,
            brokerIdentityVerified = brokerMatch && info.broker.isNotBlank(),
            marketDataCurrent = marketDataCurrent,
            tradePermissionsVerified = info.tradeAllowed && hedgingOk && symbolOk
        )
    }

    /**
     * Runs steps 1..7 of the mandatory manual execution authorization sequence:
     * 1. Connect to MT5.
     * 2. Verify exact account login, broker, and server.
     * 3. Verify whether account is Demo or Live.
     * 4. Verify account trading permissions and market data.
     * 5. Validate risk settings and available margin.
     * 6. Reconcile existing positions and pending orders.
     * 7. Build account identity & execution risk summary for user confirmation.
     */
    suspend fun prepareAuthorizationPreflight(
        targetEnvironment: TradingEnvironment,
        profile: AccountProfile,
        riskConfig: RiskConfig,
        persistedActiveBasket: ActiveBasket?,
        gateway: Mt5Gateway,
        nowMs: Long = System.currentTimeMillis()
    ): AuthorizationPreflightReport {
        val steps = mutableListOf<VerificationCheckItem>()

        if (targetEnvironment == TradingEnvironment.LIVE && gateway.isSimulated) {
            steps.add(VerificationCheckItem("1. Connect to MT5", false, "LIVE real-money accounts require MT5 Bridge mode (cannot authorize Simulation for LIVE)."))
            return AuthorizationPreflightReport(
                environment = targetEnvironment,
                passed = false,
                verifiedIdentity = null,
                runtimeInfo = null,
                reconciledOpenPositionsCount = 0,
                reconciledPendingOrdersCount = 0,
                riskSummary = "Blocked: Switch gateway mode to MT5 BRIDGE for LIVE execution.",
                steps = steps,
                summaryMessage = "LIVE real-money authorization requires MT5 Bridge.",
                preparedAtMs = nowMs
            )
        }

        val report = verifyProfile(profile, gateway)
        val info = report.runtimeInfo

        val step1Connect = report.terminalAvailable && report.terminalConnected && info != null
        steps.add(
            VerificationCheckItem(
                "1. Connect to MT5",
                step1Connect,
                if (step1Connect) "Connected via ${if (gateway.isSimulated) "SIMULATION" else "MT5 BRIDGE"}" else report.summaryMessage
            )
        )

        val step2Identity = info != null &&
            report.accountAuthenticated &&
            report.brokerIdentityVerified &&
            info.server.equals(profile.server.trim(), ignoreCase = true)
        steps.add(
            VerificationCheckItem(
                "2. Account Login, Broker & Server",
                step2Identity,
                if (info != null) "${info.login} @ ${info.broker} / ${info.server}" else "Unverified"
            )
        )

        val step3Mode = info != null && when (targetEnvironment) {
            TradingEnvironment.DEMO -> !info.isRealAccount
            TradingEnvironment.LIVE -> info.isRealAccount
        }
        steps.add(
            VerificationCheckItem(
                "3. Demo vs Live Verification",
                step3Mode,
                if (info != null) {
                    if (info.isRealAccount) "REAL (Live) account confirmed" else "DEMO account confirmed"
                } else "Unverified"
            )
        )

        val step4PermissionsAndData = report.tradePermissionsVerified && report.marketDataCurrent
        steps.add(
            VerificationCheckItem(
                "4. Trade Permissions & Market Data",
                step4PermissionsAndData,
                if (step4PermissionsAndData) "Trading permitted (${info?.resolvedGoldSymbol}), Gold quote fresh"
                else report.checks.firstOrNull { !it.passed }?.detail ?: "Permissions or market data failed"
            )
        )

        val accountCurrency = info?.currency ?: profile.currency
        val effMinFreeMargin = CurrencyConverter.convert(riskConfig.minFreeMargin, riskConfig.riskReferenceCurrency, accountCurrency)
        val effEquityFloor = CurrencyConverter.convert(riskConfig.accountEquityFloor, riskConfig.riskReferenceCurrency, accountCurrency)
        val marginOk = info != null &&
            info.freeMargin >= effMinFreeMargin &&
            info.equity > effEquityFloor &&
            (info.margin <= 0.0 || info.marginLevelPct >= riskConfig.minMarginLevelPct)
        val riskSettingsOk = riskConfig.maxBasketLoss > 0.0 &&
            riskConfig.lotPerPosition > 0.0 &&
            riskConfig.maxAggregateLots >= riskConfig.lotPerPosition &&
            riskConfig.confirmedCurrency.equals(accountCurrency, ignoreCase = true)
        val step5RiskAndMargin = marginOk && riskSettingsOk
        steps.add(
            VerificationCheckItem(
                "5. Risk Settings & Available Margin",
                step5RiskAndMargin,
                when {
                    info == null -> "Account metrics unavailable"
                    !riskConfig.confirmedCurrency.equals(accountCurrency, ignoreCase = true) ->
                        "Confirm risk currency ($accountCurrency != ${riskConfig.confirmedCurrency})"
                    info.equity <= effEquityFloor ->
                        "Equity (${"%.2f".format(info.equity)} $accountCurrency) <= Floor (${"%.2f".format(effEquityFloor)})"
                    info.freeMargin < effMinFreeMargin ->
                        "Free margin (${"%.2f".format(info.freeMargin)} $accountCurrency) below minimum (${"%.2f".format(effMinFreeMargin)})"
                    !marginOk -> "Margin level (${"%.1f".format(info.marginLevelPct)}%) below ${riskConfig.minMarginLevelPct}%"
                    else -> "FreeMargin=${"%.2f".format(info.freeMargin)} $accountCurrency, MarginLvl=${"%.1f".format(info.marginLevelPct)}%"
                }
            )
        )

        val posRes = gateway.fetchOpenPositions()
        val ordRes = gateway.fetchPendingOrders()
        val brokerPositions = posRes.getOrNull().orEmpty()
        val pendingOrders = ordRes.getOrNull().orEmpty()
        val reconciliationConsistent = posRes.isSuccess && ordRes.isSuccess && when {
            persistedActiveBasket != null && brokerPositions.isEmpty() -> false
            persistedActiveBasket == null && brokerPositions.isNotEmpty() -> false
            persistedActiveBasket != null && persistedActiveBasket.environment != targetEnvironment -> false
            else -> true
        }
        steps.add(
            VerificationCheckItem(
                "6. Reconcile Positions & Pending Orders",
                reconciliationConsistent,
                when {
                    posRes.isFailure || ordRes.isFailure -> "Failed querying broker positions/orders"
                    persistedActiveBasket != null && persistedActiveBasket.environment != targetEnvironment ->
                        "Open ${persistedActiveBasket.environment.name} basket ${persistedActiveBasket.basketId} must be closed before switching to ${targetEnvironment.name}"
                    persistedActiveBasket == null && brokerPositions.isNotEmpty() ->
                        "Broker reports ${brokerPositions.size} unmanaged open position(s)"
                    persistedActiveBasket != null && brokerPositions.isEmpty() ->
                        "DB lists basket ${persistedActiveBasket.basketId} with 0 broker positions"
                    else -> "${brokerPositions.size} open pos / ${pendingOrders.size} pending orders reconciled"
                }
            )
        )

        val identity = if (info != null && step2Identity && step3Mode) {
            AccountIdentity(
                environment = targetEnvironment,
                login = info.login.trim(),
                broker = info.broker.trim(),
                server = info.server.trim(),
                isRealAccount = info.isRealAccount
            )
        } else null

        val effMaxLoss = CurrencyConverter.convert(riskConfig.maxBasketLoss, riskConfig.riskReferenceCurrency, accountCurrency)
        val effDailyLimit = CurrencyConverter.convert(riskConfig.dailyLossLimit, riskConfig.riskReferenceCurrency, accountCurrency)
        val riskSummary = "Env=${targetEnvironment.name} | Login=${info?.login ?: profile.login} @ ${info?.server ?: profile.server} | " +
            "Bal=${info?.let { "%.2f".format(it.balance) } ?: "-"} / Eq=${info?.let { "%.2f".format(it.equity) } ?: "-"} $accountCurrency | " +
            "MaxLoss=-${"%.2f".format(effMaxLoss)} $accountCurrency | DailyLimit=-${"%.2f".format(effDailyLimit)} $accountCurrency | " +
            "Lot=${riskConfig.lotPerPosition} (MaxAgg ${riskConfig.maxAggregateLots})"

        val allPassed = report.passed && steps.all { it.passed } && identity != null
        val summaryMsg = if (allPassed) {
            "Preflight verified for ${targetEnvironment.name} (${identity!!.login} @ ${identity.server}). User confirmation required."
        } else {
            steps.firstOrNull { !it.passed }?.detail ?: report.summaryMessage
        }

        return AuthorizationPreflightReport(
            environment = targetEnvironment,
            passed = allPassed,
            verifiedIdentity = identity,
            runtimeInfo = info,
            reconciledOpenPositionsCount = brokerPositions.size,
            reconciledPendingOrdersCount = pendingOrders.size,
            riskSummary = riskSummary,
            steps = steps,
            summaryMessage = summaryMsg,
            preparedAtMs = nowMs
        )
    }

    suspend fun canSwitchEnvironment(
        targetEnvironment: TradingEnvironment,
        activeBasket: ActiveBasket?,
        gateway: Mt5Gateway
    ): String? {
        if (activeBasket != null) {
            return "Environment switch blocked: Active basket ${activeBasket.basketId} (${activeBasket.positionCount} positions) is currently open."
        }
        val brokerPositions = gateway.fetchOpenPositions().getOrElse {
            return "Environment switch blocked: Unable to verify open broker positions (${it.message})."
        }
        if (brokerPositions.isNotEmpty()) {
            return "Environment switch blocked: ${brokerPositions.size} open position(s) exist on broker."
        }
        val pendingOrders = gateway.fetchPendingOrders().getOrElse {
            return "Environment switch blocked: Unable to verify pending orders (${it.message})."
        }
        if (pendingOrders.isNotEmpty()) {
            return "Environment switch blocked: ${pendingOrders.size} pending order(s) exist on broker."
        }
        if (targetEnvironment == TradingEnvironment.LIVE && gateway.isSimulated) {
            return "Environment switch blocked: LIVE real-money accounts require MT5 Bridge mode (SIMULATION cannot connect to Real accounts)."
        }
        return null
    }

    suspend fun executeEnvironmentSwitch(
        targetEnvironment: TradingEnvironment,
        activeBasket: ActiveBasket?,
        gateway: Mt5Gateway
    ): EnvironmentSwitchResult {
        val blockReason = canSwitchEnvironment(targetEnvironment, activeBasket, gateway)
        if (blockReason != null) {
            return EnvironmentSwitchResult.Blocked(blockReason)
        }
        val targetProfile = repository.getAccountProfile(targetEnvironment)
        val report = verifyProfile(targetProfile, gateway)
        if (!report.passed) {
            return EnvironmentSwitchResult.Blocked(report.summaryMessage)
        }
        repository.setActiveEnvironmentPersisted(
            targetEnvironment,
            "Switched to ${targetEnvironment.name} after 14-point verification & zero-exposure check (DISARMED)"
        )
        return EnvironmentSwitchResult.Success(targetEnvironment, report)
    }
}

