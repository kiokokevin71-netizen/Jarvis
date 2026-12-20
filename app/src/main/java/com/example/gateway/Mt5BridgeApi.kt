package com.example.gateway

import com.example.core.model.AccountMarginMode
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
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.UnknownServiceException
import java.util.concurrent.TimeUnit

const val DEFAULT_TAILSCALE_BRIDGE_URL = "http://zelha.tail566570.ts.net:8000"
const val BRIDGE_DEFAULT_MAX_LOT_PER_POSITION = 0.10
const val BRIDGE_MAX_SLIPPAGE_POINTS = 100

@JsonClass(generateAdapter = true)
data class BridgeHealthDto(
    val status: String = "unknown",
    val service: String? = null,
    val port: Int? = null,
    val mt5_initialized: Boolean = false,
    val mt5_connected: Boolean = false,
    val execution_armed: Boolean = false,
    val mode: String? = null,
    val armed_environment: String? = null,
    val armed_login: Long? = null,
    val armed_server: String? = null,
    val detail: String? = null,
    val error_message: String? = null
)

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
    val digits: Int = 2,
    val point: Double = 0.01,
    val contract_size: Double = 100.0,
    val tick_value: Double = 1.0,
    val tick_size: Double = 0.01,
    val volume_min: Double = 0.01,
    val volume_step: Double = 0.01,
    val volume_max: Double = 10.0,
    val trade_allowed: Boolean = true,
    val stop_level_points: Int = 0,
    val freeze_level_points: Int = 0,
    val execution_mode: String = "MARKET"
)

@JsonClass(generateAdapter = true)
data class VerifyResponseDto(
    val login: String,
    val broker: String = "",
    val server: String = "",
    val is_real_account: Boolean = false,
    val currency: String = "USD",
    val balance: Double = 0.0,
    val equity: Double = 0.0,
    val margin: Double = 0.0,
    val free_margin: Double = 0.0,
    val margin_level_pct: Double = 0.0,
    val leverage: Int = 500,
    val margin_mode: String = "HEDGING",
    val trade_allowed: Boolean = true,
    val terminal_available: Boolean = true,
    val terminal_connected: Boolean = false,
    val resolved_gold_symbol: String? = null,
    val symbol_spec: SymbolSpecDto? = null
)

@JsonClass(generateAdapter = true)
data class ExecutionArmRequestDto(
    val environment: String,
    val login: Long,
    val server: String
)

@JsonClass(generateAdapter = true)
data class ExecutionStatusDto(
    val armed: Boolean? = null,
    val execution_armed: Boolean? = null,
    val environment: String? = null,
    val mode: String? = null,
    val login: Long? = null,
    val server: String? = null,
    val status: String? = null,
    val message: String? = null,
    val detail: String? = null,
    val error_message: String? = null
) {
    val isArmedEffective: Boolean get() = armed ?: execution_armed ?: false
}

@JsonClass(generateAdapter = true)
data class QuoteDto(
    val symbol: String,
    val bid: Double,
    val ask: Double,
    val spread_points: Int,
    val daily_change: Double = 0.0,
    val daily_change_pct: Double = 0.0,
    val timestamp_ms: Long
)

@JsonClass(generateAdapter = true)
data class CandleDto(
    val open_time_sec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long = 0L,
    val is_closed: Boolean = true
)

@JsonClass(generateAdapter = true)
data class PositionDto(
    val ticket: Long,
    val basket_id: String = "",
    val symbol: String,
    val direction: String,
    val lot_size: Double,
    val open_price: Double,
    val current_price: Double,
    val floating_profit: Double = 0.0,
    val swap: Double = 0.0,
    val commission: Double = 0.0,
    val fee: Double = 0.0,
    val open_time_ms: Long = 0L
)

@JsonClass(generateAdapter = true)
data class PendingOrderDto(
    val ticket: Long,
    val symbol: String,
    val volume: Double,
    val price: Double,
    val type: String = "PENDING",
    val open_time_ms: Long = 0L,
    val comment: String = ""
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
    val success: Boolean = false,
    val basket_id: String? = null,
    val status: String? = null,
    val requested_count: Int? = null,
    val opened_count: Int? = null,
    val partial: Boolean? = null,
    val rolled_back: Boolean? = null,
    val rollback_attempted: Boolean? = null,
    val positions: List<PositionDto> = emptyList(),
    val error_message: String? = null,
    val detail: String? = null
)

@JsonClass(generateAdapter = true)
data class CloseAllRequestDto(
    val basket_id: String?,
    val max_slippage_points: Int
)

@JsonClass(generateAdapter = true)
data class CloseAllResponseDto(
    val success: Boolean = false,
    val closed_tickets: List<Long> = emptyList(),
    val average_exit_price: Double = 0.0,
    val total_realized_pnl: Double = 0.0,
    val total_commission: Double = 0.0,
    val total_swap: Double = 0.0,
    val remaining_open_count: Int = 0,
    val error_message: String? = null,
    val detail: String? = null
)

interface Mt5BridgeService {
    @GET("health")
    suspend fun health(): BridgeHealthDto

    @GET("api/v1/bridge/status")
    suspend fun bridgeStatus(
        @Header("Authorization") auth: String
    ): BridgeHealthDto

    @POST("api/v1/account/verify")
    suspend fun verifyAccount(
        @Header("Authorization") auth: String,
        @Body request: VerifyRequestDto
    ): VerifyResponseDto

    @GET("api/v1/account/status")
    suspend fun accountStatus(
        @Header("Authorization") auth: String
    ): VerifyResponseDto

    @POST("api/v1/execution/arm")
    suspend fun armExecution(
        @Header("Authorization") auth: String,
        @Body request: ExecutionArmRequestDto
    ): ExecutionStatusDto

    @POST("api/v1/execution/disarm")
    suspend fun disarmExecution(
        @Header("Authorization") auth: String
    ): ExecutionStatusDto

    @GET("api/v1/execution/status")
    suspend fun executionStatus(
        @Header("Authorization") auth: String
    ): ExecutionStatusDto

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

class BridgeGatewayException(
    val category: BridgeErrorCategory,
    val httpStatus: Int? = null,
    override val message: String,
    cause: Throwable? = null
) : RuntimeException(message, cause)

object BridgeErrorClassifier {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun classify(error: Throwable, endpointHint: String = ""): BridgeGatewayException {
        if (error is BridgeGatewayException) return error

        return when (error) {
            is SocketTimeoutException -> BridgeGatewayException(
                category = BridgeErrorCategory.TIMEOUT,
                message = "Bridge request timed out (${error.message ?: "no response"}).",
                cause = error
            )
            is UnknownServiceException -> BridgeGatewayException(
                category = BridgeErrorCategory.BRIDGE_UNREACHABLE,
                message = "Cleartext HTTP blocked by Android network policy for $endpointHint. Verify Tailscale (.ts.net) or HTTPS endpoint.",
                cause = error
            )
            is UnknownHostException, is ConnectException, is NoRouteToHostException -> BridgeGatewayException(
                category = BridgeErrorCategory.BRIDGE_UNREACHABLE,
                message = "Bridge unreachable ($endpointHint): ${error.message ?: error.javaClass.simpleName}. Check Tailscale & Windows bridge status.",
                cause = error
            )
            is HttpException -> classifyHttp(error)
            is IOException -> BridgeGatewayException(
                category = BridgeErrorCategory.BRIDGE_UNREACHABLE,
                message = "Bridge network I/O error: ${error.message ?: error.javaClass.simpleName}",
                cause = error
            )
            else -> BridgeGatewayException(
                category = BridgeErrorCategory.UNKNOWN,
                message = error.message ?: "Bridge call failed (${error.javaClass.simpleName})",
                cause = error
            )
        }
    }

    private fun classifyHttp(httpEx: HttpException): BridgeGatewayException {
        val code = httpEx.code()
        val rawBody = runCatching { httpEx.response()?.errorBody()?.string().orEmpty() }.getOrDefault("")
        val detail = extractErrorDetail(rawBody).ifBlank { httpEx.message().orEmpty().ifBlank { "HTTP $code" } }
        val lower = detail.lowercase()

        val category = when {
            code == 401 -> BridgeErrorCategory.AUTH_REJECTED
            code == 403 && (lower.contains("disarm") || lower.contains("not armed") || lower.contains("execution_armed")) ->
                BridgeErrorCategory.EXECUTION_DISARMED
            code == 403 && (lower.contains("demo_only") || lower.contains("live")) ->
                BridgeErrorCategory.DEMO_ONLY_RESTRICTED
            code == 403 -> BridgeErrorCategory.AUTH_REJECTED
            code == 409 && (lower.contains("disarm") || lower.contains("armed")) ->
                BridgeErrorCategory.EXECUTION_DISARMED
            lower.contains("disarm") || lower.contains("not armed") || lower.contains("arm execution") ->
                BridgeErrorCategory.EXECUTION_DISARMED
            lower.contains("demo_only") || lower.contains("demo only") ->
                BridgeErrorCategory.DEMO_ONLY_RESTRICTED
            lower.contains("symbol") -> BridgeErrorCategory.INVALID_SYMBOL
            lower.contains("volume") || lower.contains("lot") -> BridgeErrorCategory.INVALID_VOLUME
            lower.contains("order") || lower.contains("retcode") || lower.contains("margin") || lower.contains("rejected") ->
                BridgeErrorCategory.MT5_ORDER_REJECTED
            code == 400 || code == 422 -> BridgeErrorCategory.VALIDATION_ERROR
            code >= 500 -> BridgeErrorCategory.SERVER_ERROR
            else -> BridgeErrorCategory.UNKNOWN
        }

        val prefix = when (category) {
            BridgeErrorCategory.AUTH_REJECTED -> "Invalid authentication token or access denied (HTTP $code)"
            BridgeErrorCategory.EXECUTION_DISARMED -> "Bridge execution is DISARMED (HTTP $code)"
            BridgeErrorCategory.DEMO_ONLY_RESTRICTED -> "Bridge is in DEMO_ONLY mode (HTTP $code)"
            BridgeErrorCategory.INVALID_SYMBOL -> "Invalid or unresolved symbol (HTTP $code)"
            BridgeErrorCategory.INVALID_VOLUME -> "Invalid lot size or volume (HTTP $code)"
            BridgeErrorCategory.MT5_ORDER_REJECTED -> "MT5 order rejected (HTTP $code)"
            BridgeErrorCategory.VALIDATION_ERROR -> "Bridge validation rejected request (HTTP $code)"
            BridgeErrorCategory.SERVER_ERROR -> "Bridge server error (HTTP $code)"
            else -> "Bridge HTTP $code"
        }
        return BridgeGatewayException(
            category = category,
            httpStatus = code,
            message = "$prefix: $detail",
            cause = httpEx
        )
    }

    fun extractErrorDetail(rawBody: String): String {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return ""
        val parsed = runCatching { mapAdapter.fromJson(trimmed) }.getOrNull()
        if (parsed != null) {
            val detailVal = parsed["detail"] ?: parsed["error_message"] ?: parsed["message"] ?: parsed["error"]
            when (detailVal) {
                is String -> return detailVal.take(300)
                is List<*> -> {
                    val joined = detailVal.mapNotNull { item ->
                        when (item) {
                            is Map<*, *> -> {
                                val msg = item["msg"]?.toString()
                                val loc = (item["loc"] as? List<*>)?.joinToString(".")
                                if (!msg.isNullOrBlank()) {
                                    if (!loc.isNullOrBlank()) "$loc: $msg" else msg
                                } else item.toString()
                            }
                            else -> item?.toString()
                        }
                    }.joinToString("; ")
                    if (joined.isNotBlank()) return joined.take(300)
                }
                else -> if (detailVal != null) return detailVal.toString().take(300)
            }
        }
        return trimmed.take(300)
    }
}

class RemoteBridgeMt5Gateway(
    private var baseUrl: String = DEFAULT_TAILSCALE_BRIDGE_URL,
    private var apiToken: String = "",
    customOkHttpClient: OkHttpClient? = null
) : Mt5Gateway {

    override val isSimulated: Boolean = false

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = customOkHttpClient ?: OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Authorization")
                redactHeader("Cookie")
            }
        )
        .build()

    @Volatile
    private var cachedService: Mt5BridgeService? = null

    @Volatile
    private var cachedBaseUrl: String = ""

    fun currentBaseUrl(): String = normalizeBridgeUrl(baseUrl)

    fun hasApiToken(): Boolean = apiToken.isNotBlank()

    fun updateEndpoint(newBaseUrl: String, newApiToken: String) {
        val candidate = newBaseUrl.trim().ifBlank { DEFAULT_TAILSCALE_BRIDGE_URL }
        val normalized = normalizeBridgeUrl(candidate)
        if (cachedBaseUrl != normalized) {
            cachedService = null
        }
        baseUrl = normalized
        apiToken = newApiToken.trim()
    }

    private fun normalizeBridgeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    private fun service(): Mt5BridgeService {
        val normalized = normalizeBridgeUrl(baseUrl)
        val parsed = normalized.toHttpUrlOrNull()
        if (parsed == null || (parsed.scheme != "http" && parsed.scheme != "https") || parsed.host.isBlank()) {
            throw BridgeGatewayException(
                category = BridgeErrorCategory.BRIDGE_UNREACHABLE,
                message = "Invalid bridge URL '${baseUrl.ifBlank { "<empty>" }}'. Expected e.g. $DEFAULT_TAILSCALE_BRIDGE_URL"
            )
        }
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

    private fun requireAuthHeader(): String {
        val tok = apiToken.trim()
        if (tok.isEmpty()) {
            throw BridgeGatewayException(
                category = BridgeErrorCategory.AUTH_MISSING,
                message = "Authentication token missing: configure the Bridge Bearer Token in Settings."
            )
        }
        return "Bearer $tok"
    }

    private inline fun <T> runClassified(block: () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (t: Throwable) {
            Result.failure(BridgeErrorClassifier.classify(t, baseUrl))
        }
    }

    override suspend fun checkHealth(): Result<BridgeHealthInfo> = runClassified {
        service().health().toDomain()
    }

    override suspend fun fetchBridgeStatus(): Result<BridgeHealthInfo> = runClassified {
        service().bridgeStatus(requireAuthHeader()).toDomain()
    }

    override suspend fun connectAndVerify(
        profile: AccountProfile,
        decryptedPassword: String,
        decryptedApiToken: String
    ): Result<AccountRuntimeInfo> {
        updateEndpoint(profile.bridgeUrl, decryptedApiToken)
        return runClassified {
            val auth = requireAuthHeader()
            service().verifyAccount(
                auth = auth,
                request = VerifyRequestDto(
                    login = profile.login.trim(),
                    password = decryptedPassword,
                    server = profile.server.trim(),
                    broker = profile.broker.trim(),
                    expected_environment = profile.environment.name
                )
            ).toDomain()
        }
    }

    override suspend fun fetchAccountStatus(profile: AccountProfile): Result<AccountRuntimeInfo> = runClassified {
        service().accountStatus(requireAuthHeader()).toDomain()
    }

    override suspend fun armExecution(
        environment: TradingEnvironment,
        login: Long,
        server: String
    ): Result<BridgeExecutionStatus> = runClassified {
        val dto = service().armExecution(
            auth = requireAuthHeader(),
            request = ExecutionArmRequestDto(
                environment = environment.name,
                login = login,
                server = server.trim()
            )
        )
        dto.toDomain()
    }

    override suspend fun disarmExecution(): Result<BridgeExecutionStatus> = runClassified {
        service().disarmExecution(requireAuthHeader()).toDomain()
    }

    override suspend fun fetchExecutionStatus(): Result<BridgeExecutionStatus> = runClassified {
        service().executionStatus(requireAuthHeader()).toDomain()
    }

    override suspend fun resolveGoldSymbol(preferredSymbol: String): Result<SymbolSpec> = runClassified {
        service().resolveGoldSymbol(requireAuthHeader(), preferredSymbol).toDomain()
    }

    override suspend fun fetchQuote(symbol: String): Result<MarketQuote> = runClassified {
        val dto = service().fetchQuote(requireAuthHeader(), symbol)
        val tsMs = if (dto.timestamp_ms in 1L..9_999_999_999L) dto.timestamp_ms * 1000L else dto.timestamp_ms
        MarketQuote(
            symbol = dto.symbol,
            bid = dto.bid,
            ask = dto.ask,
            spreadPoints = dto.spread_points,
            dailyChange = dto.daily_change,
            dailyChangePct = dto.daily_change_pct,
            timestampMs = tsMs
        )
    }

    override suspend fun fetchCandles(
        symbol: String,
        timeframe: Timeframe,
        count: Int
    ): Result<List<Candle>> = runClassified {
        service().fetchCandles(requireAuthHeader(), symbol, timeframe.label, count).map {
            val openSec = if (it.open_time_sec > 9_999_999_999L) it.open_time_sec / 1000L else it.open_time_sec
            Candle(
                openTimeSec = openSec,
                open = it.open,
                high = it.high,
                low = it.low,
                close = it.close,
                volume = it.volume,
                isClosed = it.is_closed
            )
        }
    }

    override suspend fun fetchOpenPositions(symbolFilter: String?): Result<List<OpenPosition>> = runClassified {
        service().fetchPositions(requireAuthHeader(), symbolFilter).map { it.toDomain() }
    }

    override suspend fun fetchPendingOrders(symbolFilter: String?): Result<List<PendingOrder>> = runClassified {
        service().fetchPendingOrders(requireAuthHeader(), symbolFilter).map {
            PendingOrder(
                ticket = it.ticket,
                symbol = it.symbol,
                volume = it.volume,
                price = it.price,
                type = it.type,
                openTimeMs = it.open_time_ms,
                comment = it.comment
            )
        }
    }

    override suspend fun orderCalcProfit(
        direction: TradeDirection,
        symbol: String,
        volume: Double,
        openPrice: Double,
        closePrice: Double
    ): Result<Double> = runClassified {
        service().calcProfit(
            requireAuthHeader(),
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
        if (basketId.isBlank()) {
            return BasketExecutionResult(
                success = false,
                openedPositions = emptyList(),
                errorMessage = "Invalid basket_id: must be non-blank",
                requestedCount = positionCount,
                openedCount = 0,
                errorCategory = BridgeErrorCategory.VALIDATION_ERROR
            )
        }
        if (symbol.isBlank() || (!symbol.uppercase().contains("XAU") && !symbol.uppercase().contains("GOLD"))) {
            return BasketExecutionResult(
                success = false,
                openedPositions = emptyList(),
                errorMessage = "Invalid gold symbol '$symbol'",
                requestedCount = positionCount,
                openedCount = 0,
                errorCategory = BridgeErrorCategory.INVALID_SYMBOL
            )
        }
        if (positionCount <= 0) {
            return BasketExecutionResult(
                success = false,
                openedPositions = emptyList(),
                errorMessage = "Invalid position_count=$positionCount (must be >= 1)",
                requestedCount = positionCount,
                openedCount = 0,
                errorCategory = BridgeErrorCategory.VALIDATION_ERROR
            )
        }
        if (lotPerPosition <= 0.0 || lotPerPosition > BRIDGE_DEFAULT_MAX_LOT_PER_POSITION + 1e-9) {
            return BasketExecutionResult(
                success = false,
                openedPositions = emptyList(),
                errorMessage = "Invalid lot_per_position=$lotPerPosition (must be > 0 and <= $BRIDGE_DEFAULT_MAX_LOT_PER_POSITION)",
                requestedCount = positionCount,
                openedCount = 0,
                errorCategory = BridgeErrorCategory.INVALID_VOLUME
            )
        }
        val boundedSlippage = maxSlippagePoints.coerceIn(1, BRIDGE_MAX_SLIPPAGE_POINTS)

        return try {
            val auth = requireAuthHeader()
            val dto = service().openBasket(
                auth = auth,
                request = OpenBasketRequestDto(
                    basket_id = basketId,
                    symbol = symbol,
                    direction = direction.name,
                    position_count = positionCount,
                    lot_per_position = lotPerPosition,
                    max_slippage_points = boundedSlippage
                )
            )
            val mappedPositions = dto.positions.map { it.toDomain() }
            val openedCount = dto.opened_count ?: mappedPositions.size
            val requestedCount = dto.requested_count ?: positionCount
            val isPartial = (dto.partial == true) ||
                (mappedPositions.isNotEmpty() && mappedPositions.size < requestedCount)
            val isRolledBack = dto.rolled_back == true
            val isSuccess = dto.success && mappedPositions.size == requestedCount && !isRolledBack && !isPartial
            val msg = dto.error_message ?: dto.detail
            val category = when {
                isSuccess -> BridgeErrorCategory.NONE
                msg?.lowercase()?.contains("disarm") == true -> BridgeErrorCategory.EXECUTION_DISARMED
                msg?.lowercase()?.contains("symbol") == true -> BridgeErrorCategory.INVALID_SYMBOL
                msg?.lowercase()?.contains("volume") == true || msg?.lowercase()?.contains("lot") == true ->
                    BridgeErrorCategory.INVALID_VOLUME
                else -> BridgeErrorCategory.MT5_ORDER_REJECTED
            }
            BasketExecutionResult(
                success = isSuccess,
                openedPositions = mappedPositions,
                errorMessage = msg ?: if (isPartial) "Partial fill: $openedCount of $requestedCount positions opened" else null,
                requestedCount = requestedCount,
                openedCount = openedCount,
                partial = isPartial,
                rolledBack = isRolledBack,
                rollbackAttempted = dto.rollback_attempted == true,
                httpStatus = 200,
                bridgeStatus = dto.status,
                errorCategory = category,
                timedOut = false
            )
        } catch (t: Throwable) {
            val classified = BridgeErrorClassifier.classify(t, baseUrl)
            BasketExecutionResult(
                success = false,
                openedPositions = emptyList(),
                errorMessage = classified.message,
                requestedCount = positionCount,
                openedCount = 0,
                httpStatus = classified.httpStatus,
                errorCategory = classified.category,
                timedOut = classified.category == BridgeErrorCategory.TIMEOUT
            )
        }
    }

    override suspend fun closeAllPositions(
        basketId: String?,
        maxSlippagePoints: Int
    ): BasketCloseResult {
        return try {
            val dto = service().closeAll(
                requireAuthHeader(),
                CloseAllRequestDto(basketId, maxSlippagePoints.coerceIn(1, BRIDGE_MAX_SLIPPAGE_POINTS))
            )
            BasketCloseResult(
                success = dto.success,
                closedTickets = dto.closed_tickets,
                averageExitPrice = dto.average_exit_price,
                totalRealizedPnl = dto.total_realized_pnl,
                totalCommission = dto.total_commission,
                totalSwap = dto.total_swap,
                remainingOpenCount = dto.remaining_open_count,
                errorMessage = dto.error_message ?: dto.detail
            )
        } catch (t: Throwable) {
            val classified = BridgeErrorClassifier.classify(t, baseUrl)
            BasketCloseResult(
                success = false,
                closedTickets = emptyList(),
                averageExitPrice = 0.0,
                totalRealizedPnl = 0.0,
                totalCommission = 0.0,
                totalSwap = 0.0,
                remainingOpenCount = -1,
                errorMessage = classified.message
            )
        }
    }

    private fun BridgeHealthDto.toDomain() = BridgeHealthInfo(
        reachable = status.equals("ok", ignoreCase = true) || status.equals("healthy", ignoreCase = true),
        status = status,
        service = service,
        port = port,
        mt5Initialized = mt5_initialized,
        mt5Connected = mt5_connected,
        executionArmed = execution_armed,
        mode = mode,
        errorMessage = error_message ?: detail
    )

    private fun ExecutionStatusDto.toDomain() = BridgeExecutionStatus(
        armed = isArmedEffective,
        environment = environment,
        mode = mode,
        login = login,
        server = server,
        message = message ?: error_message ?: detail ?: status
    )

    private fun VerifyResponseDto.toDomain() = AccountRuntimeInfo(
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
        openTimeMs = if (open_time_ms in 1L..9_999_999_999L) open_time_ms * 1000L else open_time_ms
    )
}
