package com.example.persistence

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface JarvisDao {

    @Query("SELECT * FROM account_profiles")
    fun observeAccountProfiles(): Flow<List<AccountProfileEntity>>

    @Query("SELECT * FROM account_profiles WHERE environment = :environment LIMIT 1")
    suspend fun getAccountProfile(environment: String): AccountProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccountProfile(profile: AccountProfileEntity)

    @Query("SELECT * FROM risk_config WHERE id = 1")
    fun observeRiskConfig(): Flow<RiskConfigEntity?>

    @Query("SELECT * FROM risk_config WHERE id = 1")
    suspend fun getRiskConfig(): RiskConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRiskConfig(config: RiskConfigEntity)

    @Query("SELECT * FROM progression_state WHERE id = 1")
    fun observeProgressionState(): Flow<ProgressionStateEntity?>

    @Query("SELECT * FROM progression_state WHERE id = 1")
    suspend fun getProgressionState(): ProgressionStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgressionState(state: ProgressionStateEntity)

    @Query("SELECT * FROM active_basket LIMIT 1")
    fun observeActiveBasket(): Flow<ActiveBasketEntity?>

    @Query("SELECT * FROM active_basket LIMIT 1")
    suspend fun getActiveBasket(): ActiveBasketEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActiveBasket(basket: ActiveBasketEntity)

    @Query("DELETE FROM active_basket")
    suspend fun deleteActiveBasket()

    @Query("SELECT * FROM open_positions ORDER BY ticket ASC")
    fun observeOpenPositions(): Flow<List<OpenPositionEntity>>

    @Query("SELECT * FROM open_positions ORDER BY ticket ASC")
    suspend fun getOpenPositions(): List<OpenPositionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOpenPositions(positions: List<OpenPositionEntity>)

    @Query("DELETE FROM open_positions")
    suspend fun deleteAllOpenPositions()

    @Query("SELECT * FROM closed_baskets ORDER BY closeTimeMs DESC")
    fun observeClosedBaskets(): Flow<List<ClosedBasketEntity>>

    @Query("SELECT * FROM closed_baskets ORDER BY closeTimeMs DESC")
    suspend fun getClosedBaskets(): List<ClosedBasketEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClosedBasket(basket: ClosedBasketEntity)

    @Query("SELECT * FROM closed_trades WHERE basketId = :basketId ORDER BY ticket ASC")
    suspend fun getClosedTradesForBasket(basketId: String): List<ClosedTradeEntity>

    @Query("SELECT * FROM closed_trades ORDER BY closeTimeMs DESC")
    fun observeAllClosedTrades(): Flow<List<ClosedTradeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClosedTrades(trades: List<ClosedTradeEntity>)

    @Query("SELECT EXISTS(SELECT 1 FROM processed_signals WHERE signalId = :signalId)")
    suspend fun isSignalProcessed(signalId: String): Boolean

    @Query("SELECT * FROM processed_signals ORDER BY timestampMs DESC LIMIT 50")
    fun observeRecentSignals(): Flow<List<ProcessedSignalEntity>>

    @Query("SELECT * FROM processed_signals WHERE timestampMs >= :startMs AND timestampMs <= :endMs")
    suspend fun getSignalsInWindow(startMs: Long, endMs: Long): List<ProcessedSignalEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProcessedSignal(signal: ProcessedSignalEntity)

    @Query("SELECT * FROM system_logs ORDER BY timestampMs DESC, id DESC LIMIT 300")
    fun observeSystemLogs(): Flow<List<SystemLogEntity>>

    @Query("SELECT * FROM system_logs WHERE timestampMs >= :startMs AND timestampMs <= :endMs")
    suspend fun getSystemLogsInWindow(startMs: Long, endMs: Long): List<SystemLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSystemLog(log: SystemLogEntity)

    @Query("SELECT * FROM app_state WHERE id = 1")
    fun observeAppState(): Flow<AppStateEntity?>

    @Query("SELECT * FROM app_state WHERE id = 1")
    suspend fun getAppState(): AppStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppState(state: AppStateEntity)

    @Query("SELECT * FROM daily_reports ORDER BY reportDate DESC")
    fun observeDailyReports(): Flow<List<DailyReportEntity>>

    @Query("SELECT * FROM daily_reports WHERE reportDate = :reportDate LIMIT 1")
    suspend fun getDailyReportForDate(reportDate: String): DailyReportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailyReport(report: DailyReportEntity)

    @Query("SELECT * FROM voice_settings WHERE id = 1")
    fun observeVoiceSettings(): Flow<VoiceSettingsEntity?>

    @Query("SELECT * FROM voice_settings WHERE id = 1")
    suspend fun getVoiceSettings(): VoiceSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVoiceSettings(settings: VoiceSettingsEntity)

    @Query("SELECT * FROM voice_events ORDER BY timestampMs DESC, id DESC LIMIT 120")
    fun observeVoiceEvents(): Flow<List<VoiceEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVoiceEvent(event: VoiceEventEntity)

    @Query("SELECT * FROM alert_feedback_settings WHERE id = 1")
    fun observeAlertFeedbackSettings(): Flow<AlertFeedbackSettingsEntity?>

    @Query("SELECT * FROM alert_feedback_settings WHERE id = 1")
    suspend fun getAlertFeedbackSettings(): AlertFeedbackSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlertFeedbackSettings(settings: AlertFeedbackSettingsEntity)

    @Query("SELECT * FROM alert_dispatch_events ORDER BY timestampMs DESC, id DESC LIMIT 120")
    fun observeAlertDispatchEvents(): Flow<List<AlertDispatchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlertDispatchEvent(event: AlertDispatchEntity)

    @Query("SELECT * FROM execution_attempts ORDER BY timestampMs DESC, id DESC LIMIT 120")
    fun observeExecutionAttempts(): Flow<List<ExecutionAttemptEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExecutionAttempt(attempt: ExecutionAttemptEntity)

    @Query(
        "SELECT EXISTS(SELECT 1 FROM execution_attempts WHERE (signalId = :signalId OR basketId = :basketId) AND lifecycleState IN ('EXECUTED', 'PARTIALLY_EXECUTED', 'SUBMITTING'))"
    )
    suspend fun hasSuccessfulOrInFlightExecution(signalId: String, basketId: String): Boolean

    @Transaction
    suspend fun persistOpenedBasketTransaction(
        basket: ActiveBasketEntity,
        positions: List<OpenPositionEntity>,
        signal: ProcessedSignalEntity,
        log: SystemLogEntity
    ) {
        upsertActiveBasket(basket)
        deleteAllOpenPositions()
        upsertOpenPositions(positions)
        insertProcessedSignal(signal)
        insertSystemLog(log)
    }

    @Transaction
    suspend fun persistClosedBasketTransaction(
        closedBasket: ClosedBasketEntity,
        closedTrades: List<ClosedTradeEntity>,
        updatedProgression: ProgressionStateEntity,
        log: SystemLogEntity
    ) {
        deleteAllOpenPositions()
        deleteActiveBasket()
        insertClosedBasket(closedBasket)
        insertClosedTrades(closedTrades)
        upsertProgressionState(updatedProgression)
        insertSystemLog(log)
    }
}
