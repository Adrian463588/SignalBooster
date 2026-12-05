package com.signalbooster.app.platform

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.signalbooster.app.MainActivity
import com.signalbooster.app.domain.interfaces.ConnectionStabilizer
import com.signalbooster.app.domain.models.KeepAliveStatus
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground Service for continuous connection signal stabilization.
 * Displays a user-visible notification with a direct Stop control and releases resources on destroy.
 */
@AndroidEntryPoint
class ConnectionStabilizerService : Service() {

    @Inject
    lateinit var connectionStabilizer: ConnectionStabilizer

    private val notificationId = 1002
    private val channelId = "signalbooster_stabilizer_channel"
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var observerJob: Job? = null

    companion object {
        const val ACTION_START_STABILIZER = "com.signalbooster.app.ACTION_START_STABILIZER"
        const val ACTION_STOP_STABILIZER = "com.signalbooster.app.ACTION_STOP_STABILIZER"

        fun startService(context: Context): Boolean {
            val intent = Intent(context, ConnectionStabilizerService::class.java).apply {
                action = ACTION_START_STABILIZER
            }
            return try {
                context.startForegroundService(intent)
                true
            } catch (_: Exception) {
                false
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, ConnectionStabilizerService::class.java).apply {
                action = ACTION_STOP_STABILIZER
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                context.stopService(Intent(context, ConnectionStabilizerService::class.java))
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_STABILIZER) {
            serviceScope.launch {
                connectionStabilizer.stopStabilizer()
            }
            observerJob?.cancel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(KeepAliveStatus.ACTIVE, null, 0)
        try {
            startForeground(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } catch (_: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        }

        serviceScope.launch {
            connectionStabilizer.startStabilizer(adaptive = true)
        }

        observerJob?.cancel()
        observerJob = serviceScope.launch {
            connectionStabilizer.lastPulse.collect { pulse ->
                if (!canPostNotifications()) return@collect
                val status = if (pulse?.isSuccess == true) KeepAliveStatus.ACTIVE else KeepAliveStatus.DEGRADED
                val latency = pulse?.latencyMs
                val count = pulse?.pulseCount ?: 0L
                val updatedNotification = buildNotification(status, latency, count)
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                manager?.notify(notificationId, updatedNotification)
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        observerJob?.cancel()
        serviceScope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            channelId,
            "Connection Signal Stabilizer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Displays live keep-alive status and adaptive radio stabilization metrics."
            setShowBadge(false)
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.createNotificationChannel(channel)
    }

    private fun buildNotification(status: KeepAliveStatus, latencyMs: Long?, pulseCount: Long): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, ConnectionStabilizerService::class.java).apply {
            action = ACTION_STOP_STABILIZER
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val contentText = when {
            latencyMs != null -> "Keep-Alive ${status.name} • Latency: ${latencyMs}ms • Pulses: $pulseCount"
            pulseCount > 0 -> "Keep-Alive ${status.name} • Pulses: $pulseCount"
            else -> "Maintaining active network keep-alive (${status.name})"
        }

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Connection Stabilizer Active")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentIntent(openAppPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Stabilizer", stopPendingIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }
}
