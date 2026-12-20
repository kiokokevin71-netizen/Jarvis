package com.example.gateway

import com.example.core.model.AccountMarginMode
import com.example.core.model.AccountProfile
import com.example.core.model.AccountRuntimeInfo
import com.example.core.model.Candle
import com.example.core.model.MarketQuote
import com.example.core.model.OpenPosition
import com.example.core.model.SymbolSpec
import com.example.core.model.Timeframe
import com.example.core.model.TradeDirection
import com.example.core.model.TradingEnvironment
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Simulated MT5 Demo Gateway (clearly labeled SIMULATION in the UI).
 * Models HFM Cent (USC) XAUUSD contract specifications, hedging multi-position baskets,
 * realistic M1/M5/M15 candle streams, spread, commission, and OrderCalcProfit math.
 * Strictly refuses LIVE environment requests (LIVE must always use RemoteBridgeMt5Gateway).
 */
class SimulatedMt5Gateway(
    initialPrice: Double = 2943.27,
    private val random: Random = Random(42)
) : Mt5Gateway {

    override val isSimulated: Boolean = true

    private var currentBid: Double = initialPrice
    private var dayOpenPrice: Double = initialPrice - 12.48
    private var currentSpreadPoints: Int = 14
    private var balance: Double = 5000.00 // 5,000 USC ($50 Cent account) by default
    private var activeCurrency: String = "USC"
    private var nextTicket: Long = 1004200L
    private var tickStepIndex: Long = 0L

    private val symbolSpec = SymbolSpec(
        resolvedSymbol = "XAUUSD.c",
        digits = 2,
        point = 0.01,
        contractSize = 10.0, // HFM Cent XAUUSD: 1 lot = 10 oz -> 0.01 lot = 0.10 oz -> $1 move = 10 USC (or $1.00 USD on standard scaling)
        tickValue = 0.10,
        tickSize = 0.01,
        volumeMin = 0.01,
        volumeStep = 0.01,
        volumeMax = 10.0,
        tradeAllowed = true
    )

    private val m1Candles = mutableListOf<Candle>()
    private val m5Candles = mutableListOf<Candle>()
    private val m15Candles = mutableListOf<Candle>()
    private val openPositions = mutableListOf<OpenPosition>()
    private val pendingOrders = mutableListOf<PendingOrder>()

    // Optional deterministic controls for testing / simulation scenarios
    var simulatedStaleTimestampMs: Long? = null
    var simulatedSpreadOverride: Int? = null
    var simulatedMarginMode: AccountMarginMode = AccountMarginMode.HEDGING
    var simulatedCurrencyOverride: String? = null
    var simulatedTradeAllowed: Boolean = true
    var simulatedForceExecutionFailure: Boolean = false
    var simulatedTrendBias: Double = 0.14 // gentle bullish drift initially
    var simulatedSpreadSpike: Boolean = false
    private var lastAutoRegimeShiftStep: Long = 0L

    init {
        seedInitialCandles()
    }

    private fun seedInitialCandles() {
        val nowSec = System.currentTimeMillis() / 1000L
        val m1Base = (nowSec / 60L) * 60L
        var price = currentBid - 9.50
        for (i in 120 downTo 1) {
            val t = m1Base - i * 60L
            val wave = sin(i * 0.18) * 0.45 + 0.08
            val noise = (random.nextDouble() - 0.46) * 0.55
            val open = round2(price)
            val close = round2(open + wave + noise)
            val high = round2(max(open, close) + random.nextDouble(0.12, 0.52))
            val low = round2(min(open, close) - random.nextDouble(0.10, 0.48))
            m1Candles.add(Candle(t, open, high, low, close, random.nextLong(120, 480), isClosed = true))
            price = close
        }
        currentBid = m1Candles.last().close
        rebuildHigherTimeframes()
    }

    private fun rebuildHigherTimeframes() {
        m5Candles.clear()
        m15Candles.clear()
        val m1List = m1Candles.toList()
        for (idx in m1List.indices step 5) {
            val slice = m1List.subList(idx, min(idx + 5, m1List.size))
            if (slice.size == 5) {
                m5Candles.add(
                    Candle(
                        openTimeSec = slice.first().openTimeSec,
                        open = slice.first().open,
                        high = slice.maxOf { it.high },
                        low = slice.minOf { it.low },
                        close = slice.last().close,
                        volume = slice.sumOf { it.volume },
                        isClosed = true
                    )
                )
            }
        }
        // Ensure at least 60 M5/M15 candles for indicator stability
        while (m5Candles.size < 65) {
            val first = m5Candles.first()
            val prevClose = round2(first.open - 0.45)
            m5Candles.add(
                0,
                Candle(
                    openTimeSec = first.openTimeSec - 300L,
                    open = round2(prevClose - 0.35),
                    high = round2(prevClose + 0.40),
                    low = round2(prevClose - 0.65),
                    close = prevClose,
                    volume = 950L,
                    isClosed = true
                )
            )
        }
        for (idx in m5Candles.indices step 3) {
            val slice = m5Candles.subList(idx, min(idx + 3, m5Candles.size))
            if (slice.size == 3) {
                m15Candles.add(
                    Candle(
                        openTimeSec = slice.first().openTimeSec,
                        open = slice.first().open,
                        high = slice.maxOf { it.high },
                        low = slice.minOf { it.low },
                        close = slice.last().close,
                        volume = slice.sumOf { it.volume },
                        isClosed = true
                    )
                )
            }
        }
        while (m15Candles.size < 60) {
            val first = m15Candles.first()
            val prevClose = round2(first.open - 0.60)
            m15Candles.add(
                0,
                Candle(
                    openTimeSec = first.openTimeSec - 900L,
                    open = round2(prevClose - 0.45),
                    high = round2(prevClose + 0.55),
                    low = round2(prevClose - 0.85),
                    close = prevClose,
                    volume = 2400L,
                    isClosed = true
                )
            )
        }
    }

    /**
     * Advances the simulated market by one tick & optionally appends a new closed M1 candle.
     */
    fun stepMarket(deltaBid: Double? = null, emitNewClosedCandle: Boolean = true) {
        tickStepIndex++
        val drift = deltaBid ?: run {
            val wave = sin(tickStepIndex * 2 * PI / 24.0) * 0.32
            val noise = (random.nextDouble() - 0.48) * 0.42
            simulatedTrendBias + wave + noise
        }
        val prevBid = currentBid
        currentBid = round2((currentBid + drift).coerceIn(2200.0, 3800.0))
        currentSpreadPoints = simulatedSpreadOverride ?: if (simulatedSpreadSpike) {
            58 + random.nextInt(0, 22)
        } else {
            11 + random.nextInt(0, 11)
        }

        if (emitNewClosedCandle) {
            val nowSec = System.currentTimeMillis() / 1000L
            val candidateTime = (m1Candles.lastOrNull()?.openTimeSec ?: (nowSec - 60L)) + 60L
            val nextTime = if (candidateTime > nowSec - 60L) {
                // Fast-forward simulation: shift window back by 60s so newest closed candle stays <= nowSec
                val shift = candidateTime - (nowSec - 60L)
                for (i in m1Candles.indices) {
                    val c = m1Candles[i]
                    m1Candles[i] = c.copy(openTimeSec = c.openTimeSec - shift)
                }
                nowSec - 60L
            } else {
                candidateTime
            }
            val open = round2(prevBid)
            val close = currentBid
            val high = round2(max(open, close) + random.nextDouble(0.08, 0.38))
            val low = round2(min(open, close) - random.nextDouble(0.08, 0.36))
            m1Candles.add(Candle(nextTime, open, high, low, close, random.nextLong(140, 520), isClosed = true))
            if (m1Candles.size > 240) {
                m1Candles.removeAt(0)
            }
            rebuildHigherTimeframes()
        } else if (m1Candles.isNotEmpty()) {
            val last = m1Candles.last()
            m1Candles[m1Candles.lastIndex] = last.copy(
                close = currentBid,
                high = max(last.high, currentBid),
                low = min(last.low, currentBid),
                volume = last.volume + random.nextLong(12, 48)
            )
        }
        repriceOpenPositions()
    }

    /**
     * Shifts price immediately by [priceDelta] without altering strategy history artificially except via a new candle.
     */
    fun applyPriceImpulse(priceDelta: Double) {
        stepMarket(deltaBid = priceDelta, emitNewClosedCandle = true)
    }

    fun resetSession(currency: String = activeCurrency) {
        openPositions.clear()
        pendingOrders.clear()
        simulatedArmed = false
        simulatedSpreadSpike = false
        simulatedSpreadOverride = null
        simulatedTrendBias = 0.14
        activeCurrency = currency.uppercase()
        balance = if (activeCurrency == "USC") 5000.00 else 500.00
        tickStepIndex = 0L
        lastAutoRegimeShiftStep = 0L
        m1Candles.clear()
        currentBid = 2943.27
        dayOpenPrice = currentBid - 12.48
        seedInitialCandles()
    }

    private fun pnlCurrencyMultiplier(): Double =
        if (activeCurrency.equals("USC", ignoreCase = true)) 100.0 else 1.0

    private fun commissionPerLot(): Double =
        if (activeCurrency.equals("USC", ignoreCase = true)) 15.0 else 0.70

    private fun repriceOpenPositions() {
        val ask = currentAsk()
        val mult = pnlCurrencyMultiplier()
        val updated = openPositions.map { pos ->
            val mark = if (pos.direction == TradeDirection.BUY) currentBid else ask
            val diff = if (pos.direction == TradeDirection.BUY) {
                mark - pos.openPrice
            } else {
                pos.openPrice - mark
            }
            val floating = round2(diff * pos.lotSize * symbolSpec.contractSize * mult)
            pos.copy(
                currentPrice = mark,
                floatingProfit = floating
            )
        }
        openPositions.clear()
        openPositions.addAll(updated)
    }

    private var simulatedArmed: Boolean = false
    private var simulatedArmedLogin: Long? = null
    private var simulatedArmedServer: String? = null

    private fun currentAsk(): Double = round2(currentBid + currentSpreadPoints * symbolSpec.point)

    override suspend fun checkHealth(): Result<BridgeHealthInfo> {
        return Result.success(
            BridgeHealthInfo(
                reachable = true,
                status = "ok",
                service = "jarvis-sim-gateway",
                port = 0,
                mt5Initialized = true,
                mt5Connected = true,
                executionArmed = simulatedArmed,
                mode = "DEMO_ONLY"
            )
        )
    }

    override suspend fun fetchBridgeStatus(): Result<BridgeHealthInfo> = checkHealth()

    override suspend fun armExecution(
        environment: TradingEnvironment,
        login: Long,
        server: String
    ): Result<BridgeExecutionStatus> {
        if (environment == TradingEnvironment.LIVE) {
            return Result.failure(IllegalStateException("Simulation gateway is DEMO_ONLY"))
        }
        simulatedArmed = true
        simulatedArmedLogin = login
        simulatedArmedServer = server
        return Result.success(
            BridgeExecutionStatus(
                armed = true,
                environment = environment.name,
                mode = "DEMO_ONLY",
                login = login,
                server = server,
                message = "Simulated execution armed"
            )
        )
    }

    override suspend fun disarmExecution(): Result<BridgeExecutionStatus> {
        simulatedArmed = false
        return Result.success(
            BridgeExecutionStatus(
                armed = false,
                environment = TradingEnvironment.DEMO.name,
                mode = "DEMO_ONLY",
                login = simulatedArmedLogin,
                server = simulatedArmedServer,
                message = "Simulated execution disarmed"
            )
        )
    }

    override suspend fun fetchExecutionStatus(): Result<BridgeExecutionStatus> {
        return Result.success(
            BridgeExecutionStatus(
                armed = simulatedArmed,
                environment = TradingEnvironment.DEMO.name,
                mode = "DEMO_ONLY",
                login = simulatedArmedLogin,
                server = simulatedArmedServer,
                message = if (simulatedArmed) "ARMED" else "DISARMED"
            )
        )
    }

    override suspend fun connectAndVerify(
        profile: AccountProfile,
        decryptedPassword: String,
        decryptedApiToken: String
    ): Result<AccountRuntimeInfo> {
        if (profile.environment == TradingEnvironment.LIVE) {
            return Result.failure(
                IllegalStateException("Simulation gateway cannot verify LIVE real-money accounts. Switch to MT5 Bridge mode.")
            )
        }
        val resolvedCurrency = (simulatedCurrencyOverride ?: profile.currency.ifBlank { "USC" }).uppercase()
        if (resolvedCurrency != activeCurrency && openPositions.isEmpty()) {
            activeCurrency = resolvedCurrency
            balance = if (activeCurrency == "USC") 5000.00 else 500.00
        }
        val equity = round2(balance + openPositions.sumOf { it.netPnl })
        val marginPerLot = if (activeCurrency == "USC") 290.0 else 58.0
        val usedMargin = round2(openPositions.sumOf { it.lotSize } * marginPerLot)
        val freeMargin = round2(equity - usedMargin)
        val marginLevel = if (usedMargin <= 0.0) 999.9 else round2((equity / usedMargin) * 100.0)

        return Result.success(
            AccountRuntimeInfo(
                login = profile.login.ifBlank { "12345678" },
                broker = profile.broker.ifBlank { "Demo MT5 Broker (Sim)" },
                server = profile.server.ifBlank { "Demo-Server-01" },
                isRealAccount = false,
                currency = resolvedCurrency,
                balance = balance,
                equity = equity,
                margin = usedMargin,
                freeMargin = freeMargin,
                marginLevelPct = marginLevel,
                leverage = 500,
                marginMode = simulatedMarginMode,
                tradeAllowed = simulatedTradeAllowed,
                terminalAvailable = true,
                terminalConnected = true,
                resolvedGoldSymbol = symbolSpec.resolvedSymbol,
                symbolSpec = symbolSpec
            )
        )
    }

    override suspend fun fetchAccountStatus(profile: AccountProfile): Result<AccountRuntimeInfo> =
        connectAndVerify(profile, "", "")

    override suspend fun resolveGoldSymbol(preferredSymbol: String): Result<SymbolSpec> {
        if (!preferredSymbol.uppercase().contains("XAU") && !preferredSymbol.uppercase().contains("GOLD")) {
            return Result.failure(IllegalArgumentException("Only Gold (XAUUSD) symbols are permitted"))
        }
        return Result.success(symbolSpec)
    }

    override suspend fun fetchQuote(symbol: String): Result<MarketQuote> {
        if (!symbol.uppercase().contains("XAU")) {
            return Result.failure(IllegalArgumentException("Unsupported symbol: $symbol"))
        }
        val ask = currentAsk()
        val delta = round2(currentBid - dayOpenPrice)
        val deltaPct = round2((delta / dayOpenPrice) * 100.0)
        return Result.success(
            MarketQuote(
                symbol = symbolSpec.resolvedSymbol,
                bid = currentBid,
                ask = ask,
                spreadPoints = simulatedSpreadOverride ?: currentSpreadPoints,
                dailyChange = delta,
                dailyChangePct = deltaPct,
                timestampMs = simulatedStaleTimestampMs ?: System.currentTimeMillis()
            )
        )
    }

    override suspend fun fetchCandles(
        symbol: String,
        timeframe: Timeframe,
        count: Int
    ): Result<List<Candle>> {
        val list = when (timeframe) {
            Timeframe.M1 -> m1Candles
            Timeframe.M5 -> m5Candles
            Timeframe.M15 -> m15Candles
        }
        return Result.success(list.takeLast(count))
    }

    override suspend fun fetchOpenPositions(symbolFilter: String?): Result<List<OpenPosition>> {
        repriceOpenPositions()
        val filtered = if (symbolFilter == null) openPositions.toList() else openPositions.filter { it.symbol == symbolFilter }
        return Result.success(filtered)
    }

    override suspend fun fetchPendingOrders(symbolFilter: String?): Result<List<PendingOrder>> {
        val filtered = if (symbolFilter == null) pendingOrders.toList() else pendingOrders.filter { it.symbol == symbolFilter }
        return Result.success(filtered)
    }

    fun setPendingOrdersForTest(orders: List<PendingOrder>) {
        pendingOrders.clear()
        pendingOrders.addAll(orders)
    }

    fun seedRestoredPositions(positions: List<OpenPosition>) {
        openPositions.clear()
        openPositions.addAll(positions)
        repriceOpenPositions()
    }

    override suspend fun orderCalcProfit(
        direction: TradeDirection,
        symbol: String,
        volume: Double,
        openPrice: Double,
        closePrice: Double
    ): Result<Double> {
        if (!symbol.uppercase().contains("XAU")) {
            return Result.failure(IllegalArgumentException("Invalid symbol $symbol"))
        }
        val diff = if (direction == TradeDirection.BUY) closePrice - openPrice else openPrice - closePrice
        val profit = round2(diff * volume * symbolSpec.contractSize * pnlCurrencyMultiplier())
        return Result.success(profit)
    }

    override suspend fun openBasketPositions(
        basketId: String,
        symbol: String,
        direction: TradeDirection,
        positionCount: Int,
        lotPerPosition: Double,
        maxSlippagePoints: Int
    ): BasketExecutionResult {
        if (simulatedForceExecutionFailure) {
            return BasketExecutionResult(false, emptyList(), "Simulated broker execution rejection")
        }
        if (simulatedMarginMode == AccountMarginMode.NETTING) {
            return BasketExecutionResult(false, emptyList(), "Netting account mode does not support separate multi-position baskets")
        }
        val entryPrice = if (direction == TradeDirection.BUY) currentAsk() else currentBid
        val nowMs = System.currentTimeMillis()
        val created = mutableListOf<OpenPosition>()
        repeat(positionCount) {
            val ticket = nextTicket++
            val pos = OpenPosition(
                ticket = ticket,
                basketId = basketId,
                symbol = symbolSpec.resolvedSymbol,
                direction = direction,
                lotSize = lotPerPosition,
                openPrice = entryPrice,
                currentPrice = if (direction == TradeDirection.BUY) currentBid else currentAsk(),
                floatingProfit = 0.0,
                swap = 0.0,
                commission = -round2(lotPerPosition * commissionPerLot()),
                fee = 0.0,
                openTimeMs = nowMs
            )
            created.add(pos)
        }
        openPositions.addAll(created)
        repriceOpenPositions()
        return BasketExecutionResult(
            success = true,
            openedPositions = openPositions.filter { it.basketId == basketId }
        )
    }

    override suspend fun closeAllPositions(
        basketId: String?,
        maxSlippagePoints: Int
    ): BasketCloseResult {
        repriceOpenPositions()
        val targets = if (basketId == null) openPositions.toList() else openPositions.filter { it.basketId == basketId }
        if (targets.isEmpty()) {
            return BasketCloseResult(
                success = true,
                closedTickets = emptyList(),
                averageExitPrice = currentBid,
                totalRealizedPnl = 0.0,
                totalCommission = 0.0,
                totalSwap = 0.0,
                remainingOpenCount = openPositions.size
            )
        }
        val avgExit = targets.map { it.currentPrice }.average()
        val totalPnl = round2(targets.sumOf { it.netPnl })
        val totalComm = round2(targets.sumOf { it.commission })
        val totalSwap = round2(targets.sumOf { it.swap })
        val tickets = targets.map { it.ticket }

        openPositions.removeAll { it.ticket in tickets }
        balance = round2(balance + totalPnl)

        return BasketCloseResult(
            success = true,
            closedTickets = tickets,
            averageExitPrice = round2(avgExit),
            totalRealizedPnl = totalPnl,
            totalCommission = totalComm,
            totalSwap = totalSwap,
            remainingOpenCount = openPositions.size
        )
    }

    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0
}
