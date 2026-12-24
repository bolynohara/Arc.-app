package com.example.core.fitness

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Foreground service keeping GPS location updates and the elapsed workout timer
 * alive when the user leaves the app or turns off the screen.
 */
class ActivityTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var notificationUpdateJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTrackingForeground()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                ActivityTrackerEngine.pauseSession()
                updateNotification()
                return START_STICKY
            }
            ACTION_RESUME -> {
                ActivityTrackerEngine.resumeSession(applicationContext, hasLocationPermission(applicationContext))
                updateNotification()
                return START_STICKY
            }
            ACTION_UPDATE -> {
                if (ActivityTrackerEngine.state.value.isTracking) {
                    ensureForegroundStarted()
                    updateNotification()
                } else {
                    stopTrackingForeground()
                }
                return START_STICKY
            }
            else -> {
                if (!ActivityTrackerEngine.state.value.isTracking) {
                    stopTrackingForeground()
                    return START_NOT_STICKY
                }
                ensureForegroundStarted()
                acquireWakeLock()
                startNotificationTicker()
                return START_STICKY
            }
        }
    }

    private fun ensureForegroundStarted() {
        NotificationHelper.createChannels(applicationContext)
        val notification = buildNotification(ActivityTrackerEngine.state.value)
        val wantsLocation = ActivityTrackerEngine.state.value.sportType.usesGpsByDefault &&
            hasLocationPermission(applicationContext)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val fgType = if (wantsLocation && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                } else if (wantsLocation) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                } else {
                    0
                }
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            runCatching { startForeground(NOTIFICATION_ID, notification) }
        }
    }

    private fun startNotificationTicker() {
        notificationUpdateJob?.cancel()
        notificationUpdateJob = serviceScope.launch {
            while (ActivityTrackerEngine.state.value.isTracking) {
                updateNotification()
                delay(2_000L)
            }
            stopTrackingForeground()
        }
    }

    private fun updateNotification() {
        val state = ActivityTrackerEngine.state.value
        if (!state.isTracking) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching {
            nm.notify(NOTIFICATION_ID, buildNotification(state))
        }
    }

    private fun buildNotification(state: TrackingSessionState): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusLabel = when {
            state.isPaused -> "Dijeda"
            state.isAutoPaused -> "Auto-Pause"
            else -> "Merekam"
        }
        val distanceText = "${ActivityTrackerEngine.formatDistanceKm(state.distanceMeters)} km"
        val timeText = ActivityTrackerEngine.formatDuration(state.activeDurationSec)
        val metricText = if (state.sportType.prefersSpeedOverPace) {
            "${ActivityTrackerEngine.formatSpeedKmh(state.avgSpeedKmh)} km/j"
        } else {
            "${ActivityTrackerEngine.formatPace(state.avgPaceSecPerKm)} /km"
        }

        val toggleActionIntent = Intent(this, ActivityTrackingService::class.java).apply {
            action = if (state.isPaused) ACTION_RESUME else ACTION_PAUSE
        }
        val togglePending = PendingIntent.getService(
            this,
            NOTIFICATION_ID + 1,
            toggleActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_ACTIVITY_TRACKING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$statusLabel • ${state.sportType.label}")
            .setContentText("$distanceText • $timeText • $metricText")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPending)
            .addAction(
                if (state.isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                if (state.isPaused) "Lanjut" else "Jeda",
                togglePending
            )
            .build()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Arc:ActivityTrackingWakeLock").apply {
            setReferenceCounted(false)
            // Safety cap of 6 hours so wake lock can never leak indefinitely
            acquire(6 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun stopTrackingForeground() {
        notificationUpdateJob?.cancel()
        notificationUpdateJob = null
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        notificationUpdateJob?.cancel()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 8842
        const val ACTION_START = "com.example.action.ACTIVITY_START"
        const val ACTION_UPDATE = "com.example.action.ACTIVITY_UPDATE"
        const val ACTION_PAUSE = "com.example.action.ACTIVITY_PAUSE"
        const val ACTION_RESUME = "com.example.action.ACTIVITY_RESUME"
        const val ACTION_STOP = "com.example.action.ACTIVITY_STOP"

        fun hasLocationPermission(context: Context): Boolean {
            val fine = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            return fine || coarse
        }

        fun start(context: Context) {
            val intent = Intent(context.applicationContext, ActivityTrackingService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }
        }

        fun notifyUpdate(context: Context) {
            if (!ActivityTrackerEngine.state.value.isTracking) return
            val intent = Intent(context.applicationContext, ActivityTrackingService::class.java).apply {
                action = ACTION_UPDATE
            }
            runCatching { context.applicationContext.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context.applicationContext, ActivityTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.applicationContext.stopService(intent) }
        }
    }
}
