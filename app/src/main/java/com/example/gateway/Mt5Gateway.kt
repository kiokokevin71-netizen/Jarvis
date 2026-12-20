package com.example.gateway

import com.example.core.model.AccountProfile
import com.example.core.model.AccountRuntimeInfo
import com.example.core.model.BridgeErrorCategory
import com.example.core.model.Candle
import com.example.core.model.MarketQuote
import com.example.core.model.OpenPosition
import com.example.core.model.SymbolSpec
import com.example.core.model.Timeframe
import com.example.core.model.TradeDirection
import com.example.core.model.TradingEnvironment

data class PendingOrder(
    val ticket: Long,
    val symbol: String,
    val volume: Double,
    val price: Double,
    val type: String = "PENDING",
    val openTimeMs: Long = 0L,
    val comment: String = ""
)

data class BridgeHealthInfo(
    val reachable: Boolean,
    val status: String,
    val service: String? = null,
    val port: Int? = null,
    val mt5Initialized: Boolean = false,
    val mt5Connected: Boolean = false,
    val executionArmed: Boolean = false,
    val mode: String? = null,
    val errorMessage: String? = null
)

data class BridgeExecutionStatus(
    val armed: Boolean,
    val environment: String? = null,
    val mode: String? = null,
    val login: Long? = null,
    val server: String? = null,
    val message: String? = null
)

data class BasketExecutionResult(
    val success: Boolean,
    val openedPositions: List<OpenPosition>,
    val errorMessage: String? = null,
    val requestedCount: Int = openedPositions.size,
    val openedCount: Int = openedPositions.size,
    val partial: Boolean = false,
    val rolledBack: Boolean = false,
    val rollbackAttempted: Boolean = false,
    val httpStatus: Int? = null,
    val bridgeStatus: String? = null,
    val errorCategory: BridgeErrorCategory? = null,
    val timedOut: Boolean = false
)

data class BasketCloseResult(
    val success: Boolean,
    val closedTickets: List<Long>,
    val averageExitPrice: Double,
    val totalRealizedPnl: Double,
    val totalCommission: Double,
    val totalSwap: Double,
    val remainingOpenCount: Int,
    val errorMessage: String? = null
)

interface Mt5Gateway {
    val isSimulated: Boolean

    suspend fun checkHealth(): Result<BridgeHealthInfo>

    suspend fun fetchBridgeStatus(): Result<BridgeHealthInfo>

    suspend fun connectAndVerify(
        profile: AccountProfile,
        decryptedPassword: String,
        decryptedApiToken: String
    ): Result<AccountRuntimeInfo>

    suspend fun fetchAccountStatus(profile: AccountProfile): Result<AccountRuntimeInfo>

    suspend fun armExecution(
        environment: TradingEnvironment,
        login: Long,
        server: String
    ): Result<BridgeExecutionStatus>

    suspend fun disarmExecution(): Result<BridgeExecutionStatus>

    suspend fun fetchExecutionStatus(): Result<BridgeExecutionStatus>

    suspend fun resolveGoldSymbol(preferredSymbol: String = "XAUUSD"): Result<SymbolSpec>

    suspend fun fetchQuote(symbol: String): Result<MarketQuote>

    suspend fun fetchCandles(
        symbol: String,
        timeframe: Timeframe,
        count: Int = 120
    ): Result<List<Candle>>

    suspend fun fetchOpenPositions(symbolFilter: String? = null): Result<List<OpenPosition>>

    suspend fun fetchPendingOrders(symbolFilter: String? = null): Result<List<PendingOrder>>

    suspend fun orderCalcProfit(
        direction: TradeDirection,
        symbol: String,
        volume: Double,
        openPrice: Double,
        closePrice: Double
    ): Result<Double>

    suspend fun openBasketPositions(
        basketId: String,
        symbol: String,
        direction: TradeDirection,
        positionCount: Int,
        lotPerPosition: Double,
        maxSlippagePoints: Int
    ): BasketExecutionResult

    suspend fun closeAllPositions(
        basketId: String? = null,
        maxSlippagePoints: Int = 20
    ): BasketCloseResult
}
