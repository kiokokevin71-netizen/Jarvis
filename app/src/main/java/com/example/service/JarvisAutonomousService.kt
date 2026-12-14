package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class JarvisAutonomousService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val statusLabel = intent?.getStringExtra(EXTRA_STATUS_LABEL) ?: "AUTONOMOUS PROTECTION"
        ensureChannel()
        val notification = buildNotification(statusLabel)
        val started = runCatching {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        }.isSuccess
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "JARVIS Autonomous Execution",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps XAUUSD signal scanning, execution, and basket trailing protection active."
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(statusLabel: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_jarvis)
            .setContentTitle("JARVIS Gold Agent — $statusLabel")
            .setContentText("Autonomous scanning & position protection running independently.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "jarvis_autonomous_channel"
        private const val NOTIFICATION_ID = 7001
        private const val EXTRA_STATUS_LABEL = "status_label"
        private const val ACTION_STOP = "com.example.service.STOP"

        fun syncForegroundService(context: Context, shouldRun: Boolean, statusLabel: String) {
            runCatching {
                if (shouldRun) {
                    val intent = Intent(context, JarvisAutonomousService::class.java).apply {
                        putExtra(EXTRA_STATUS_LABEL, statusLabel)
                    }
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.stopService(Intent(context, JarvisAutonomousService::class.java))
                }
            }
        }
    }
}
