package com.example.service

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
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.PulseApplication
import com.example.R
import com.example.beeper.BeeperSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.ceil

class BeeperForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loopJob: Job? = null
    private var settingsJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var latestSettings: BeeperSettings = BeeperSettings()

    @Volatile
    private var nextTriggerElapsedMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val app = application as PulseApplication
        settingsJob = serviceScope.launch {
            app.preferencesRepository.settingsFlow.collectLatest { settings ->
                latestSettings = settings
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopBeeper()
                return START_NOT_STICKY
            }
            ACTION_RESET -> {
                resetCycle()
                return START_STICKY
            }
            ACTION_REFRESH_INTERVAL -> {
                val intervalSec = intent.getIntExtra(EXTRA_INTERVAL_SECONDS, latestSettings.intervalSeconds)
                latestSettings = latestSettings.copy(intervalSeconds = intervalSec)
                resetCycle(intervalSec)
                return START_STICKY
            }
            else -> {
                startBeeper()
                return START_STICKY
            }
        }
    }

    private fun startBeeper() {
        if (loopJob?.isActive == true) {
            return
        }
        val app = application as PulseApplication
        acquireWakeLock()

        loopJob = serviceScope.launch {
            val initialSettings = app.preferencesRepository.settingsFlow.first()
            latestSettings = initialSettings

            val intervalSec = initialSettings.intervalSeconds.coerceAtLeast(10)
            val intervalMs = intervalSec * 1000L
            val nowElapsed = SystemClock.elapsedRealtime()
            nextTriggerElapsedMs = nowElapsed + intervalMs
            val nextEpoch = System.currentTimeMillis() + intervalMs

            app.beeperController.markStarted(
                intervalSeconds = intervalSec,
                nextBeepEpochMillis = nextEpoch,
            )

            ServiceCompat.startForeground(
                this@BeeperForegroundService,
                NOTIFICATION_ID,
                buildNotification(intervalSec, intervalSec),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )

            var lastReportedSecond = intervalSec
            while (isActive) {
                val activeIntervalSec = latestSettings.intervalSeconds.coerceAtLeast(10)
                val activeIntervalMs = activeIntervalSec * 1000L
                val currentElapsed = SystemClock.elapsedRealtime()
                val remainingMs = nextTriggerElapsedMs - currentElapsed

                if (remainingMs <= 0L) {
                    val nowEpoch = System.currentTimeMillis()
                    // Keep cadence drift-free unless the device slept longer than an entire cycle
                    nextTriggerElapsedMs += activeIntervalMs
                    if (nextTriggerElapsedMs <= currentElapsed) {
                        nextTriggerElapsedMs = currentElapsed + activeIntervalMs
                    }
                    val upcomingEpoch = nowEpoch + (nextTriggerElapsedMs - currentElapsed)

                    app.beeperController.markBeepTriggered(
                        nowEpochMillis = nowEpoch,
                        nextBeepEpochMillis = upcomingEpoch,
                        intervalSeconds = activeIntervalSec,
                    )
                    lastReportedSecond = activeIntervalSec
                    updateNotificationIfPermitted(activeIntervalSec, activeIntervalSec)

                    val toneSettings = latestSettings
                    launch {
                        app.audioPlayer.playBeep(
                            tone = toneSettings.beepTone,
                            volume = toneSettings.volume,
                            vibrate = toneSettings.vibrateEnabled,
                        )
                        delay(700L)
                        app.beeperController.clearBeepingIndicator()
                    }
                } else {
                    val remainingSec = ceil(remainingMs / 1000.0).toInt().coerceIn(0, activeIntervalSec)
                    if (remainingSec != lastReportedSecond) {
                        lastReportedSecond = remainingSec
                        val upcomingEpoch = System.currentTimeMillis() + remainingMs
                        app.beeperController.updateCountdown(
                            remainingSeconds = remainingSec,
                            nextBeepEpochMillis = upcomingEpoch,
                            intervalSeconds = activeIntervalSec,
                        )
                        updateNotificationIfPermitted(remainingSec, activeIntervalSec)
                    }
                }

                delay(250L)
            }
        }
    }

    private fun resetCycle(overrideIntervalSec: Int? = null) {
        if (loopJob?.isActive != true) {
            return
        }
        val app = application as PulseApplication
        val intervalSec = (overrideIntervalSec ?: latestSettings.intervalSeconds).coerceAtLeast(10)
        val intervalMs = intervalSec * 1000L
        nextTriggerElapsedMs = SystemClock.elapsedRealtime() + intervalMs
        val nextEpoch = System.currentTimeMillis() + intervalMs
        app.beeperController.updateCountdown(
            remainingSeconds = intervalSec,
            nextBeepEpochMillis = nextEpoch,
            intervalSeconds = intervalSec,
        )
        updateNotificationIfPermitted(intervalSec, intervalSec)
    }

    private fun stopBeeper() {
        loopJob?.cancel()
        loopJob = null
        val app = application as PulseApplication
        app.beeperController.markStopped(latestSettings.intervalSeconds)
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        loopJob?.cancel()
        settingsJob?.cancel()
        releaseWakeLock()
        val app = application as PulseApplication
        app.beeperController.markStopped(latestSettings.intervalSeconds)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "PulseFive::BeeperWakeLock",
        ).apply {
            setReferenceCounted(false)
            acquire(12 * 60 * 60 * 1000L) // Safety cap of 12h, released explicitly on stop
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Throwable) {
        } finally {
            wakeLock = null
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateNotificationIfPermitted(remainingSec: Int, intervalSec: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(NOTIFICATION_ID, buildNotification(remainingSec, intervalSec))
        } catch (_: SecurityException) {
        }
    }

    private fun buildNotification(remainingSec: Int, intervalSec: Int): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, BeeperForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val formattedCountdown = formatMinSec(remainingSec)
        val intervalLabel = formatIntervalShort(intervalSec)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(getString(R.string.notification_title_active))
            .setContentText("Next beep in $formattedCountdown • Every $intervalLabel")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                0,
                getString(R.string.notification_action_turn_off),
                stopPendingIntent,
            )
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "pulse5_beeper_channel"
        private const val NOTIFICATION_ID = 5001

        const val ACTION_START = "com.example.service.ACTION_START"
        const val ACTION_STOP = "com.example.service.ACTION_STOP"
        const val ACTION_RESET = "com.example.service.ACTION_RESET"
        const val ACTION_REFRESH_INTERVAL = "com.example.service.ACTION_REFRESH_INTERVAL"
        const val EXTRA_INTERVAL_SECONDS = "extra_interval_seconds"

        fun start(context: Context) {
            val intent = Intent(context, BeeperForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, BeeperForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun reset(context: Context) {
            val intent = Intent(context, BeeperForegroundService::class.java).apply {
                action = ACTION_RESET
            }
            context.startService(intent)
        }

        fun refreshInterval(context: Context, intervalSeconds: Int) {
            val intent = Intent(context, BeeperForegroundService::class.java).apply {
                action = ACTION_REFRESH_INTERVAL
                putExtra(EXTRA_INTERVAL_SECONDS, intervalSeconds)
            }
            context.startService(intent)
        }

        internal fun formatMinSec(totalSeconds: Int): String {
            val safe = totalSeconds.coerceAtLeast(0)
            val mins = safe / 60
            val secs = safe % 60
            return "%02d:%02d".format(mins, secs)
        }

        internal fun formatIntervalShort(intervalSeconds: Int): String {
            return if (intervalSeconds % 60 == 0) {
                "${intervalSeconds / 60} min"
            } else {
                "${intervalSeconds}s"
            }
        }
    }
}
