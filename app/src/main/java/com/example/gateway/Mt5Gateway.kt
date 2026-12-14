package com.example.gateway

import com.example.core.model.AccountProfile
import com.example.core.model.AccountRuntimeInfo
import com.example.core.model.Candle
import com.example.core.model.MarketQuote
import com.example.core.model.OpenPosition
import com.example.core.model.SymbolSpec
import com.example.core.model.Timeframe
import com.example.core.model.TradeDirection

data class PendingOrder(
    val ticket: Long,
    val symbol: String,
    val volume: Double,
    val price: Double
)

data class BasketExecutionResult(
    val success: Boolean,
    val openedPositions: List<OpenPosition>,
    val errorMessage: String? = null
)

data class BridgeConnectionStatus(
    val status: String,
    val service: String,
    val port: Int,
    val mt5Initialized: Boolean,
    val mt5Connected: Boolean,
    val executionArmed: Boolean,
    val mode: String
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

    suspend fun connectAndVerify(
        profile: AccountProfile,
        decryptedPassword: String,
        decryptedApiToken: String
    ): Result<AccountRuntimeInfo>

    /**
     * Read the already verified bridge session without repeating MT5 login.
     * Remote implementations must not disarm as a side effect.
     */
    // Remote bridge refresh reads the existing verified session; it must not repeat login or clear ARM state.
    suspend fun refreshVerifiedAccount(): Result<AccountRuntimeInfo> =
        Result.failure(UnsupportedOperationException("Read-only bridge refresh is unavailable"))

    suspend fun testBridgeConnection(): Result<BridgeConnectionStatus> =
        Result.failure(UnsupportedOperationException("Bridge connection test is unavailable"))

    // A successful local authorization is not enough: remote bridges must acknowledge ARM.
    suspend fun armExecution(login: String, server: String, environment: String): Result<Unit> =
        Result.success(Unit)

    suspend fun disarmExecution(): Result<Unit> = Result.success(Unit)

    suspend fun executionIsArmed(): Result<Boolean> = Result.success(true)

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
