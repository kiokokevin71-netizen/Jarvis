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
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class VerifyRequestDto(
    val login: String,
    val password: String,
    val server: String,
    val broker: String,
    val expected_environment: String
)

@JsonClass(generateAdapter = true)
data class SymbolSpecDto(
    val resolved_symbol: String,
    val digits: Int,
    val point: Double,
    val contract_size: Double,
    val tick_value: Double,
    val tick_size: Double,
    val volume_min: Double,
    val volume_step: Double,
    val volume_max: Double,
    val trade_allowed: Boolean,
    val stop_level_points: Int = 0,
    val freeze_level_points: Int = 0,
    val execution_mode: String = "MARKET"
)

@JsonClass(generateAdapter = true)
data class VerifyResponseDto(
    val login: String,
    val broker: String,
    val server: String,
    val is_real_account: Boolean,
    val currency: String,
    val balance: Double,
    val equity: Double,
    val margin: Double,
    val free_margin: Double,
    val margin_level_pct: Double,
    val leverage: Int = 500,
    val margin_mode: String,
    val trade_allowed: Boolean,
    val terminal_available: Boolean = true,
    val terminal_connected: Boolean,
    val resolved_gold_symbol: String?,
    val symbol_spec: SymbolSpecDto?
)

@JsonClass(generateAdapter = true)
data class ExecutionArmRequestDto(
    val login: String,
    val server: String,
    val environment: String
)

@JsonClass(generateAdapter = true)
data class ExecutionStatusDto(
    val armed: Boolean,
    val environment: String,
    val login: String,
    val server: String
)

@JsonClass(generateAdapter = true)
data class BridgeStatusDto(
    val status: String,
    val service: String,
    val port: Int,
    val mt5_initialized: Boolean,
    val mt5_connected: Boolean,
    val execution_armed: Boolean,
    val mode: String,
    val timestamp_ms: Long
) {
    fun toDomain() = BridgeConnectionStatus(
        status = status,
        service = service,
        port = port,
        mt5Initialized = mt5_initialized,
        mt5Connected = mt5_connected,
        executionArmed = execution_armed,
        mode = mode
    )
}

@JsonClass(generateAdapter = true)
data class QuoteDto(
    val symbol: String,
    val bid: Double,
    val ask: Double,
    val spread_points: Int,
    val daily_change: Double,
    val daily_change_pct: Double,
    val timestamp_ms: Long
)

@JsonClass(generateAdapter = true)
data class CandleDto(
    val open_time_sec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long,
    val is_closed: Boolean
)

@JsonClass(generateAdapter = true)
data class PositionDto(
    val ticket: Long,
    val basket_id: String,
    val symbol: String,
    val direction: String,
    val lot_size: Double,
    val open_price: Double,
    val current_price: Double,
    val floating_profit: Double,
    val swap: Double,
    val commission: Double,
    val fee: Double,
    val open_time_ms: Long
)

@JsonClass(generateAdapter = true)
data class PendingOrderDto(
    val ticket: Long,
    val symbol: String,
    val volume: Double,
    val price: Double
)

@JsonClass(generateAdapter = true)
data class CalcProfitRequestDto(
    val direction: String,
    val symbol: String,
    val volume: Double,
    val open_price: Double,
    val close_price: Double
)

@JsonClass(generateAdapter = true)
data class CalcProfitResponseDto(
    val profit: Double
)

@JsonClass(generateAdapter = true)
data class OpenBasketRequestDto(
    val basket_id: String,
    val symbol: String,
    val direction: String,
    val position_count: Int,
    val lot_per_position: Double,
    val max_slippage_points: Int
)

@JsonClass(generateAdapter = true)
data class OpenBasketResponseDto(
    val success: Boolean,
    val positions: List<PositionDto>,
    val error_message: String?
)

@JsonClass(generateAdapter = true)
data class CloseAllRequestDto(
    val basket_id: String?,
    val max_slippage_points: Int
)

@JsonClass(generateAdapter = true)
data class CloseAllResponseDto(
    val success: Boolean,
    val closed_tickets: List<Long>,
    val average_exit_price: Double,
    val total_realized_pnl: Double,
    val total_commission: Double,
    val total_swap: Double,
    val remaining_open_count: Int,
    val error_message: String?
)

interface Mt5BridgeService {
    @GET("api/v1/bridge/status")
    suspend fun bridgeStatus(@Header("Authorization") auth: String): BridgeStatusDto

    @GET("api/v1/account/status")
    suspend fun accountStatus(@Header("Authorization") auth: String): VerifyResponseDto

    @POST("api/v1/execution/arm")
    suspend fun armExecution(
        @Header("Authorization") auth: String,
        @Body request: ExecutionArmRequestDto
    ): ExecutionStatusDto

    @POST("api/v1/execution/disarm")
    suspend fun disarmExecution(@Header("Authorization") auth: String): Map<String, Boolean>

    @GET("api/v1/execution/status")
    suspend fun executionStatus(@Header("Authorization") auth: String): ExecutionStatusDto

    @POST("api/v1/account/verify")
    suspend fun verifyAccount(
        @Header("Authorization") auth: String,
        @Body request: VerifyRequestDto
    ): VerifyResponseDto

    @GET("api/v1/symbol/resolve")
    suspend fun resolveGoldSymbol(
        @Header("Authorization") auth: String,
        @Query("preferred") preferred: String
    ): SymbolSpecDto

    @GET("api/v1/market/tick")
    suspend fun fetchQuote(
        @Header("Authorization") auth: String,
        @Query("symbol") symbol: String
    ): QuoteDto

    @GET("api/v1/market/candles")
    suspend fun fetchCandles(
        @Header("Authorization") auth: String,
        @Query("symbol") symbol: String,
        @Query("timeframe") timeframe: String,
        @Query("count") count: Int
    ): List<CandleDto>

    @GET("api/v1/positions")
    suspend fun fetchPositions(
        @Header("Authorization") auth: String,
        @Query("symbol") symbol: String?
    ): List<PositionDto>

    @GET("api/v1/orders")
    suspend fun fetchPendingOrders(
        @Header("Authorization") auth: String,
        @Query("symbol") symbol: String?
    ): List<PendingOrderDto>

    @POST("api/v1/calc_profit")
    suspend fun calcProfit(
        @Header("Authorization") auth: String,
        @Body request: CalcProfitRequestDto
    ): CalcProfitResponseDto

    @POST("api/v1/basket/open")
    suspend fun openBasket(
        @Header("Authorization") auth: String,
        @Body request: OpenBasketRequestDto
    ): OpenBasketResponseDto

    @POST("api/v1/basket/close_all")
    suspend fun closeAll(
        @Header("Authorization") auth: String,
        @Body request: CloseAllRequestDto
    ): CloseAllResponseDto
}

class RemoteBridgeMt5Gateway(
    private var baseUrl: String,
    private var apiToken: String
) : Mt5Gateway {

    override val isSimulated: Boolean = false

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
        )
        .build()

    @Volatile
    private var cachedService: Mt5BridgeService? = null

    @Volatile
    private var cachedBaseUrl: String = ""

    fun updateEndpoint(newBaseUrl: String, newApiToken: String) {
        baseUrl = newBaseUrl.trim().let { if (it.endsWith("/")) it else "$it/" }
        apiToken = newApiToken
        cachedService = null
    }

    private fun service(): Mt5BridgeService {
        val normalized = baseUrl.trim().let { if (it.endsWith("/")) it else "$it/" }
        val current = cachedService
        if (current != null && cachedBaseUrl == normalized) return current
        val retrofit = Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
        val created = retrofit.create(Mt5BridgeService::class.java)
        cachedService = created
        cachedBaseUrl = normalized
        return created
    }

    private fun authHeader(): String = "Bearer $apiToken"

    override suspend fun connectAndVerify(
        profile: AccountProfile,
        decryptedPassword: String,
        decryptedApiToken: String
    ): Result<AccountRuntimeInfo> = runCatching {
        updateEndpoint(profile.bridgeUrl, decryptedApiToken)
        val resp = service().verifyAccount(
            auth = authHeader(),
            request = VerifyRequestDto(
                login = profile.login,
                password = decryptedPassword,
                server = profile.server,
                broker = profile.broker,
                expected_environment = profile.environment.name
            )
        )
        resp.toRuntime()
    }

    override suspend fun refreshVerifiedAccount(): Result<AccountRuntimeInfo> = runCatching {
        service().accountStatus(authHeader()).toRuntime()
    }

    override suspend fun testBridgeConnection(): Result<BridgeConnectionStatus> = runCatching {
        service().bridgeStatus(authHeader()).toDomain()
    }

    override suspend fun armExecution(login: String, server: String, environment: String): Result<Unit> = runCatching {
        require(environment == "DEMO") { "This bridge build supports DEMO authorization only." }
        service().armExecution(authHeader(), ExecutionArmRequestDto(login, server, environment))
        val status = service().executionStatus(authHeader())
        check(status.armed && status.environment == "DEMO" && status.login == login && status.server == server) {
            "Bridge did not confirm the requested account is armed."
        }
    }

    override suspend fun disarmExecution(): Result<Unit> = runCatching {
        val response = service().disarmExecution(authHeader())
        check(response["armed"] == false) { "Bridge did not acknowledge DISARM." }
        // Read back DISARM when the verified session is still available.
        val readBack = runCatching { service().executionStatus(authHeader()) }.getOrNull()
        if (readBack != null) check(!readBack.armed) { "Bridge read-back still reports ARMED." }
    }

    override suspend fun executionIsArmed(): Result<Boolean> = runCatching {
        service().executionStatus(authHeader()).armed
    }

    private fun VerifyResponseDto.toRuntime() = AccountRuntimeInfo(
        login = login,
        broker = broker,
        server = server,
        isRealAccount = is_real_account,
        currency = currency,
        balance = balance,
        equity = equity,
        margin = margin,
        freeMargin = free_margin,
        marginLevelPct = margin_level_pct,
        leverage = leverage,
        marginMode = runCatching { AccountMarginMode.valueOf(margin_mode.uppercase()) }
            .getOrDefault(AccountMarginMode.HEDGING),
        tradeAllowed = trade_allowed,
        terminalAvailable = terminal_available,
        terminalConnected = terminal_connected,
        resolvedGoldSymbol = resolved_gold_symbol,
        symbolSpec = symbol_spec?.toDomain()
    )

    override suspend fun resolveGoldSymbol(preferredSymbol: String): Result<SymbolSpec> = runCatching {
        service().resolveGoldSymbol(authHeader(), preferredSymbol).toDomain()
    }

    override suspend fun fetchQuote(symbol: String): Result<MarketQuote> = runCatching {
        val dto = service().fetchQuote(authHeader(), symbol)
        MarketQuote(
            symbol = dto.symbol,
            bid = dto.bid,
            ask = dto.ask,
            spreadPoints = dto.spread_points,
            dailyChange = dto.daily_change,
            dailyChangePct = dto.daily_change_pct,
            timestampMs = dto.timestamp_ms
        )
    }

    override suspend fun fetchCandles(
        symbol: String,
        timeframe: Timeframe,
        count: Int
    ): Result<List<Candle>> = runCatching {
        service().fetchCandles(authHeader(), symbol, timeframe.label, count).map {
            Candle(
                openTimeSec = it.open_time_sec,
                open = it.open,
                high = it.high,
                low = it.low,
                close = it.close,
                volume = it.volume,
                isClosed = it.is_closed
            )
        }
    }

    override suspend fun fetchOpenPositions(symbolFilter: String?): Result<List<OpenPosition>> = runCatching {
        service().fetchPositions(authHeader(), symbolFilter).map { it.toDomain() }
    }

    override suspend fun fetchPendingOrders(symbolFilter: String?): Result<List<PendingOrder>> = runCatching {
        service().fetchPendingOrders(authHeader(), symbolFilter).map {
            PendingOrder(it.ticket, it.symbol, it.volume, it.price)
        }
    }

    override suspend fun orderCalcProfit(
        direction: TradeDirection,
        symbol: String,
        volume: Double,
        openPrice: Double,
        closePrice: Double
    ): Result<Double> = runCatching {
        service().calcProfit(
            authHeader(),
            CalcProfitRequestDto(direction.name, symbol, volume, openPrice, closePrice)
        ).profit
    }

    override suspend fun openBasketPositions(
        basketId: String,
        symbol: String,
        direction: TradeDirection,
        positionCount: Int,
        lotPerPosition: Double,
        maxSlippagePoints: Int
    ): BasketExecutionResult {
        return runCatching {
            val dto = service().openBasket(
                authHeader(),
                OpenBasketRequestDto(
                    basket_id = basketId,
                    symbol = symbol,
                    direction = direction.name,
                    position_count = positionCount,
                    lot_per_position = lotPerPosition,
                    max_slippage_points = maxSlippagePoints
                )
            )
            BasketExecutionResult(
                success = dto.success,
                openedPositions = dto.positions.map { it.toDomain() },
                errorMessage = dto.error_message
            )
        }.getOrElse { err ->
            BasketExecutionResult(false, emptyList(), err.message ?: "Bridge execution failed")
        }
    }

    override suspend fun closeAllPositions(
        basketId: String?,
        maxSlippagePoints: Int
    ): BasketCloseResult {
        return runCatching {
            val dto = service().closeAll(
                authHeader(),
                CloseAllRequestDto(basketId, maxSlippagePoints)
            )
            BasketCloseResult(
                success = dto.success,
                closedTickets = dto.closed_tickets,
                averageExitPrice = dto.average_exit_price,
                totalRealizedPnl = dto.total_realized_pnl,
                totalCommission = dto.total_commission,
                totalSwap = dto.total_swap,
                remainingOpenCount = dto.remaining_open_count,
                errorMessage = dto.error_message
            )
        }.getOrElse { err ->
            BasketCloseResult(
                success = false,
                closedTickets = emptyList(),
                averageExitPrice = 0.0,
                totalRealizedPnl = 0.0,
                totalCommission = 0.0,
                totalSwap = 0.0,
                remainingOpenCount = -1,
                errorMessage = err.message ?: "Bridge close-all failed"
            )
        }
    }

    private fun SymbolSpecDto.toDomain() = SymbolSpec(
        resolvedSymbol = resolved_symbol,
        digits = digits,
        point = point,
        contractSize = contract_size,
        tickValue = tick_value,
        tickSize = tick_size,
        volumeMin = volume_min,
        volumeStep = volume_step,
        volumeMax = volume_max,
        tradeAllowed = trade_allowed,
        stopLevelPoints = stop_level_points,
        freezeLevelPoints = freeze_level_points,
        executionMode = execution_mode
    )

    private fun PositionDto.toDomain() = OpenPosition(
        ticket = ticket,
        basketId = basket_id,
        symbol = symbol,
        direction = runCatching { TradeDirection.valueOf(direction.uppercase()) }.getOrDefault(TradeDirection.BUY),
        lotSize = lot_size,
        openPrice = open_price,
        currentPrice = current_price,
        floatingProfit = floating_profit,
        swap = swap,
        commission = commission,
        fee = fee,
        openTimeMs = open_time_ms
    )
}
