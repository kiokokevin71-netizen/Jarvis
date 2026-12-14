package com.example

import android.app.Application
import com.example.engine.DailyReportGenerator
import com.example.engine.TradingCoordinator
import com.example.persistence.JarvisDatabase
import com.example.persistence.JarvisRepository
import com.example.security.AndroidKeystoreCredentialCipher
import com.example.service.JarvisAutonomousService
import com.example.voice.AndroidTtsSpeechSynthesizer
import com.example.voice.JarvisVoiceAssistant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class JarvisAppContainer(application: Application) {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val database = JarvisDatabase.getInstance(application)
    private val cipher = AndroidKeystoreCredentialCipher()
    val repository = JarvisRepository(database.jarvisDao(), cipher)
    private val ttsSynthesizer = AndroidTtsSpeechSynthesizer(application)
    val voiceAssistant = JarvisVoiceAssistant(repository, ttsSynthesizer)
    val dailyReportGenerator = DailyReportGenerator(repository)

    val coordinator: TradingCoordinator = TradingCoordinator(
        repository = repository,
        dailyReportGenerator = dailyReportGenerator,
        voiceAssistant = voiceAssistant,
        onExecutionServiceStateChange = { authorizedActive, _, statusLabel ->
            applicationScope.launch {
                val hasOpenBasket = repository.getActiveBasketSnapshot() != null
                val shouldRun = authorizedActive || hasOpenBasket
                val label = if (authorizedActive) statusLabel else if (hasOpenBasket) "OPEN BASKET PROTECTION" else statusLabel
                JarvisAutonomousService.syncForegroundService(application, shouldRun, label)
            }
        }
    )

    @Volatile
    private var loopStarted = false

    fun startAutonomousEngineLoop() {
        if (loopStarted) return
        synchronized(this) {
            if (loopStarted) return
            loopStarted = true
            applicationScope.launch {
                coordinator.initializeOnStartup()
                while (isActive) {
                    val intervalSec = runCatching {
                        repository.riskConfig.first().scanIntervalSeconds
                    }.getOrDefault(5).coerceIn(2, 30)
                    delay(intervalSec * 1000L)
                    coordinator.runAutonomousCycle(advanceSimulatedMarket = true)
                }
            }
        }
    }
}

class JarvisApplication : Application() {
    val container: JarvisAppContainer by lazy { JarvisAppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container.startAutonomousEngineLoop()
    }
}
