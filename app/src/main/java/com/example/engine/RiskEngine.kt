package com.example.engine

import com.example.core.model.AccountMarginMode
import com.example.core.model.AccountRuntimeInfo
import com.example.core.model.ActiveBasket
import com.example.core.model.ConfirmationCheck
import com.example.core.model.MarketQuote
import com.example.core.model.RiskCheckResult
import com.example.core.model.RiskConfig
import com.example.core.model.SignalEvaluation
import com.example.core.model.TradingEnvironment
import com.example.gateway.Mt5Gateway
import kotlin.math.abs

class RiskEngine {

    suspend fun validatePreTrade(
        environment: TradingEnvironment,
        accountInfo: AccountRuntimeInfo?,
        quote: MarketQuote?,
        signal: SignalEvaluation,
        riskConfig: RiskConfig,
        requestedPositionCount: Int,
        activeBasket: ActiveBasket?,
        dailyRealizedPnl: Double,
        currentPeakToTroughDrawdown: Double = 0.0,
        alreadyProcessedSignal: Boolean,
        hasActiveFault: Boolean,
        gateway: Mt5Gateway
    ): RiskCheckResult {
        val gates = mutableListOf<ConfirmationCheck>()
        val rejections = mutableListOf<String>()

        // 1. Fault lock
        val noFault = !hasActiveFault
        gates.add(ConfirmationCheck("System Fault Lock", noFault, if (noFault) "Clear" else "Fault active"))
        if (!noFault) rejections.add("Trading blocked due to active system fault")

        // 2. Account verification & terminal connectivity
        val accountReady = accountInfo != null && accountInfo.terminalAvailable && accountInfo.terminalConnected && accountInfo.tradeAllowed
        gates.add(
            ConfirmationCheck(
                "Account & Connectivity",
                accountReady,
                if (accountReady) "${accountInfo!!.login} connected" else "Account unverified or disconnected"
            )
        )
        if (!accountReady) rejections.add("Account verification or terminal connectivity failed")

        // 3. Environment alignment
        val envMatches = accountInfo != null && when (environment) {
            TradingEnvironment.DEMO -> !accountInfo.isRealAccount
            TradingEnvironment.LIVE -> accountInfo.isRealAccount
        }
        gates.add(ConfirmationCheck("Environment Integrity", envMatches, "${environment.name} verified"))
        if (!envMatches) rejections.add("Environment mismatch detected")

        // 4. Hedging mode check
        val hedgingOk = accountInfo?.marginMode == AccountMarginMode.HEDGING
        gates.add(
            ConfirmationCheck(
                "Hedging Mode",
                hedgingOk,
                accountInfo?.marginMode?.name ?: "UNKNOWN"
            )
        )
        if (!hedgingOk) rejections.add("Netting mode detected; hedging required for multi-position baskets")

        // 5. Account currency verification
        val currencyOk = accountInfo != null &&
            accountInfo.currency.equals(riskConfig.confirmedCurrency, ignoreCase = true)
        gates.add(
            ConfirmationCheck(
                "Currency Alignment",
                currencyOk,
                "Account=${accountInfo?.currency ?: "?"}, Confirmed=${riskConfig.confirmedCurrency}, Ref=${riskConfig.riskReferenceCurrency}"
            )
        )
        if (!currencyOk) {
            rejections.add("Account currency ${accountInfo?.currency} does not match confirmed risk currency ${riskConfig.confirmedCurrency}")
        }

        // Convert configured risk limits from riskReferenceCurrency to account currency if different
        val targetAccCurrency = accountInfo?.currency ?: riskConfig.confirmedCurrency
        val effectiveMaxBasketLoss = CurrencyConverter.convert(
            riskConfig.maxBasketLoss,
            riskConfig.riskReferenceCurrency,
            targetAccCurrency
        )
        val effectiveDailyLossLimit = CurrencyConverter.convert(
            riskConfig.dailyLossLimit,
            riskConfig.riskReferenceCurrency,
            targetAccCurrency
        )
        val effectiveMaxDrawdown = CurrencyConverter.convert(
            riskConfig.maxPeakToTroughDrawdown,
            riskConfig.riskReferenceCurrency,
            targetAccCurrency
        )
        val effectiveEquityFloor = CurrencyConverter.convert(
            riskConfig.accountEquityFloor,
            riskConfig.riskReferenceCurrency,
            targetAccCurrency
        )
        val effectiveMinFreeMargin = CurrencyConverter.convert(
            riskConfig.minFreeMargin,
            riskConfig.riskReferenceCurrency,
            targetAccCurrency
        )

        // 6. Gold symbol verification
        val resolvedSymbol = accountInfo?.resolvedGoldSymbol
        val symbolValid = resolvedSymbol != null &&
            (resolvedSymbol.uppercase().contains("XAU") || resolvedSymbol.uppercase().contains("GOLD"))
        gates.add(ConfirmationCheck("Instrument Verification", symbolValid, resolvedSymbol ?: "Unresolved"))
        if (!symbolValid) rejections.add("Gold symbol not verified on broker")

        // 7. Duplicate signal prevention
        val uniqueSignal = !alreadyProcessedSignal
        gates.add(ConfirmationCheck("Signal Idempotency", uniqueSignal, signal.signalId))
        if (!uniqueSignal) rejections.add("Duplicate signal rejected (${signal.signalId})")

        // 8. Signal acceptance & direction
        val signalValid = signal.accepted && signal.direction != null
        gates.add(
            ConfirmationCheck(
                "Signal Quality",
                signalValid,
                if (signalValid) "${signal.direction} (Score ${signal.heuristicAlignmentScore})" else signal.reasons.firstOrNull() ?: "No setup"
            )
        )
        if (!signalValid) rejections.addAll(signal.reasons)

        // 9. Spread limit
        val spreadOk = quote != null && quote.spreadPoints <= riskConfig.maxSpreadPoints
        gates.add(
            ConfirmationCheck(
                "Max Spread",
                spreadOk,
                "${quote?.spreadPoints ?: -1} / ${riskConfig.maxSpreadPoints} pts"
            )
        )
        if (!spreadOk) rejections.add("Spread exceeds maximum limit")

        // 10. Concurrent baskets & positions
        val basketSlotFree = activeBasket == null && riskConfig.maxConcurrentBaskets >= 1 &&
            requestedPositionCount <= riskConfig.maxConcurrentPositions
        gates.add(
            ConfirmationCheck(
                "Concurrent Limits",
                basketSlotFree,
                "Requested $requestedPositionCount / max ${riskConfig.maxConcurrentPositions}"
            )
        )
        if (!basketSlotFree) rejections.add("Active basket or position count limit reached")

        // 11. Aggregate lot size & broker/bridge volume constraints
        val spec = accountInfo?.symbolSpec
        val effectiveMaxLotPerPos = minOf(spec?.volumeMax ?: 10.0, 0.10)
        val minLotPerPos = spec?.volumeMin ?: 0.01
        val stepLot = (spec?.volumeStep ?: 0.01).coerceAtLeast(0.001)
        val remainder = kotlin.math.abs((riskConfig.lotPerPosition - minLotPerPos) / stepLot - kotlin.math.round((riskConfig.lotPerPosition - minLotPerPos) / stepLot))
        val lotPerPosValid = riskConfig.lotPerPosition >= minLotPerPos - 1e-6 &&
            riskConfig.lotPerPosition <= effectiveMaxLotPerPos + 1e-6 &&
            remainder <= 1e-4
        val slippageValid = riskConfig.maxSlippagePoints in 1..100
        val aggregateLots = requestedPositionCount * riskConfig.lotPerPosition
        val lotsOk = aggregateLots <= riskConfig.maxAggregateLots + 1e-6 && lotPerPosValid && slippageValid
        gates.add(
            ConfirmationCheck(
                "Max Aggregate Lots",
                lotsOk,
                "${"%.2f".format(aggregateLots)} / ${"%.2f".format(riskConfig.maxAggregateLots)} lots (pos=${"%.2f".format(riskConfig.lotPerPosition)}, step=$stepLot, maxPosLot=${"%.2f".format(effectiveMaxLotPerPos)}, slip=${riskConfig.maxSlippagePoints})"
            )
        )
        if (!lotPerPosValid) rejections.add("Lot per position (${riskConfig.lotPerPosition}) violates broker/bridge bounds [$minLotPerPos..$effectiveMaxLotPerPos step $stepLot]")
        if (!slippageValid) rejections.add("Max slippage (${riskConfig.maxSlippagePoints} pts) outside bridge bounds [1..100]")
        if (aggregateLots > riskConfig.maxAggregateLots + 1e-6) rejections.add("Aggregate lot size ${"%.2f".format(aggregateLots)} exceeds limit")

        // 12. Equity floor, daily loss limit, peak-to-trough drawdown, and margin floor
        val equityOk = accountInfo != null && accountInfo.equity > effectiveEquityFloor
        val dailyLossOk = dailyRealizedPnl > -abs(effectiveDailyLossLimit)
        val drawdownOk = currentPeakToTroughDrawdown < abs(effectiveMaxDrawdown)
        val marginOk = accountInfo != null &&
            accountInfo.marginLevelPct >= riskConfig.minMarginLevelPct &&
            accountInfo.freeMargin >= effectiveMinFreeMargin

        gates.add(
            ConfirmationCheck(
                "Equity & Daily Loss",
                equityOk && dailyLossOk && drawdownOk,
                "Eq=${"%.2f".format(accountInfo?.equity ?: 0.0)}, Daily=${"%.2f".format(dailyRealizedPnl)}, DD=${"%.2f".format(currentPeakToTroughDrawdown)} $targetAccCurrency"
            )
        )
        gates.add(
            ConfirmationCheck(
                "Margin Level & Free",
                marginOk,
                "${"%.1f".format(accountInfo?.marginLevelPct ?: 0.0)}% (min ${riskConfig.minMarginLevelPct}%), Free=${"%.2f".format(accountInfo?.freeMargin ?: 0.0)} $targetAccCurrency"
            )
        )
        if (!equityOk) rejections.add("Account equity below configured floor ($effectiveEquityFloor $targetAccCurrency)")
        if (!dailyLossOk) rejections.add("Daily realized loss limit reached ($effectiveDailyLossLimit $targetAccCurrency)")
        if (!drawdownOk) rejections.add("Peak-to-trough drawdown exceeds limit ($effectiveMaxDrawdown $targetAccCurrency)")
        if (!marginOk) rejections.add("Insufficient free margin or margin level below ${riskConfig.minMarginLevelPct}%")

        // 13. Contract-spec potential loss verification via OrderCalcProfit
        var estimatedPotentialLoss: Double? = null
        if (symbolValid && quote != null && signal.direction != null) {
            val point = accountInfo?.symbolSpec?.point ?: 0.01
            val stressMove = (point * 10.0).coerceAtLeast(0.05) // 10-point adverse stress move
            val entry = if (signal.direction == com.example.core.model.TradeDirection.BUY) quote.ask else quote.bid
            val stopPrice = if (signal.direction == com.example.core.model.TradeDirection.BUY) entry - stressMove else entry + stressMove
            val calc = gateway.orderCalcProfit(
                direction = signal.direction,
                symbol = resolvedSymbol!!,
                volume = aggregateLots,
                openPrice = entry,
                closePrice = stopPrice
            )
            if (calc.isSuccess) {
                val estLoss = abs(calc.getOrThrow())
                estimatedPotentialLoss = estLoss
                val budgetOk = estLoss <= effectiveMaxBasketLoss * 1.25
                gates.add(
                    ConfirmationCheck(
                        "OrderCalcProfit Stress",
                        budgetOk,
                        "Est. stop-move loss ${"%.2f".format(estLoss)} / budget ${"%.2f".format(effectiveMaxBasketLoss)} $targetAccCurrency"
                    )
                )
                if (!budgetOk) {
                    rejections.add("Contract-spec potential loss (${"%.2f".format(estLoss)} $targetAccCurrency) exceeds basket risk budget (${"%.2f".format(effectiveMaxBasketLoss)} $targetAccCurrency)")
                }
            } else {
                gates.add(ConfirmationCheck("OrderCalcProfit Stress", false, "Calculation unavailable"))
                rejections.add("Risk calculation failed: ${calc.exceptionOrNull()?.message}")
            }
        }

        return RiskCheckResult(
            allowed = rejections.isEmpty(),
            gates = gates,
            rejectionReasons = rejections.distinct(),
            estimatedMaxLoss = estimatedPotentialLoss
        )
    }
}
