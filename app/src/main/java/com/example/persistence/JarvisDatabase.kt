package com.example.persistence

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AccountProfileEntity::class,
        RiskConfigEntity::class,
        ProgressionStateEntity::class,
        ActiveBasketEntity::class,
        OpenPositionEntity::class,
        ClosedBasketEntity::class,
        ClosedTradeEntity::class,
        ProcessedSignalEntity::class,
        SystemLogEntity::class,
        AppStateEntity::class,
        DailyReportEntity::class,
        VoiceSettingsEntity::class,
        VoiceEventEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun jarvisDao(): JarvisDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE account_profiles ADD COLUMN displayCurrency TEXT NOT NULL DEFAULT 'USD'"
                )
                db.execSQL(
                    "ALTER TABLE risk_config ADD COLUMN riskReferenceCurrency TEXT NOT NULL DEFAULT 'USC'"
                )
                db.execSQL(
                    "ALTER TABLE risk_config ADD COLUMN minFreeMargin REAL NOT NULL DEFAULT 50.0"
                )
                db.execSQL(
                    "ALTER TABLE risk_config ADD COLUMN maxPeakToTroughDrawdown REAL NOT NULL DEFAULT 500.0"
                )
                db.execSQL(
                    "ALTER TABLE system_logs ADD COLUMN source TEXT NOT NULL DEFAULT 'JARVIS'"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS daily_reports (
                        reportDate TEXT NOT NULL PRIMARY KEY,
                        timezoneId TEXT NOT NULL,
                        generatedAtMs INTEGER NOT NULL,
                        isRecoveredMissedReport INTEGER NOT NULL,
                        environment TEXT NOT NULL,
                        accountLoginMasked TEXT NOT NULL,
                        accountCurrency TEXT NOT NULL,
                        displayCurrency TEXT NOT NULL,
                        totalBaskets INTEGER NOT NULL,
                        totalPositions INTEGER NOT NULL,
                        winningBaskets INTEGER NOT NULL,
                        losingBaskets INTEGER NOT NULL,
                        breakevenBaskets INTEGER NOT NULL,
                        winRatePct REAL NOT NULL,
                        grossProfit REAL NOT NULL,
                        grossLoss REAL NOT NULL,
                        netRealizedPnl REAL NOT NULL,
                        unrealizedFloatingPnl REAL NOT NULL,
                        tradingCosts REAL NOT NULL,
                        averageWin REAL NOT NULL,
                        averageLoss REAL NOT NULL,
                        largestWin REAL NOT NULL,
                        largestLoss REAL NOT NULL,
                        maxIntradayDrawdown REAL NOT NULL,
                        maxExposureLots REAL NOT NULL,
                        rejectedSignalsCount INTEGER NOT NULL,
                        executionFailuresCount INTEGER NOT NULL,
                        riskEventsCount INTEGER NOT NULL,
                        reconciliationStatus TEXT NOT NULL,
                        summaryNarrative TEXT NOT NULL,
                        observationsAndRecommendations TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS voice_settings (
                        id INTEGER NOT NULL PRIMARY KEY,
                        muted INTEGER NOT NULL,
                        speechRate REAL NOT NULL,
                        pitch REAL NOT NULL,
                        volume REAL NOT NULL,
                        announceSessionOpen INTEGER NOT NULL,
                        announceOpportunity INTEGER NOT NULL,
                        announceExecution INTEGER NOT NULL,
                        announceClosures INTEGER NOT NULL,
                        announceCriticalAlerts INTEGER NOT NULL,
                        announceDailyReport INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS voice_events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        timestampMs INTEGER NOT NULL,
                        eventType TEXT NOT NULL,
                        spokenText TEXT NOT NULL,
                        deliveredViaTts INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: JarvisDatabase? = null

        fun getInstance(context: Context): JarvisDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JarvisDatabase::class.java,
                    "jarvis_trading.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
