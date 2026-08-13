package com.dmcdev.yama.record

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dmcdev.yama.MainActivity
import com.dmcdev.yama.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class RouteRecordingForegroundService : Service() {
    private val session = RouteRecordingRuntime.session
    private lateinit var recorder: RouteRecorder
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var isForegroundRunning = false

    @SuppressLint("MissingPermission")
    override fun onCreate() {
        super.onCreate()
        recorder = RouteRecordingRuntime.recorder(this)
        createNotificationChannel()
        serviceScope.launch {
            session.state.collectLatest { snapshot ->
                if (isForegroundRunning && hasRouteRecordingNotificationPermission(this@RouteRecordingForegroundService)) {
                    NotificationManagerCompat.from(this@RouteRecordingForegroundService)
                        .notify(NOTIFICATION_ID, buildNotification(snapshot))
                }
            }
        }
        serviceScope.launch {
            while (isActive) {
                delay(LOCATION_HEALTH_CHECK_INTERVAL_MILLIS.milliseconds)
                recorder.checkLocationHealth()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val snapshot = session.currentState()
        if (intent?.action == null) {
            val restartResolution = resolveServiceRestart(
                snapshot = snapshot,
                hasNotificationPermission = hasRouteRecordingNotificationPermission(this),
            )
            if (restartResolution.shouldEnterForeground) {
                startForegroundCompat(buildNotification(snapshot))
            }
            if (restartResolution.shouldSyncWithSession) {
                recorder.syncWithSession()
            }
            if (restartResolution.shouldStopSelf) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                isForegroundRunning = false
                stopSelf()
                return START_NOT_STICKY
            }
            return START_STICKY
        }

        when (intent.action) {
            RouteRecordingServiceController.ACTION_STOP -> {
                recorder.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                isForegroundRunning = false
                stopSelf()
                return START_NOT_STICKY
            }

            RouteRecordingServiceController.ACTION_PAUSE -> {
                recorder.pause()
                val pausedSnapshot = session.currentState()
                if (pausedSnapshot.hasDraft && hasRouteRecordingNotificationPermission(this)) {
                    startForegroundCompat(buildNotification(pausedSnapshot))
                }
                return START_STICKY
            }
        }

        if (!hasRouteRecordingNotificationPermission(this)) {
            recorder.pause()
            session.pause(
                nowElapsedRealtimeMillis = android.os.SystemClock.elapsedRealtime(),
                interruptionReason = RouteRecordingInterruptionReason.NOTIFICATION_PERMISSION_REQUIRED,
                interruptionMessageRes = R.string.route_recording_interruption_notification_permission_required,
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForegroundRunning = false
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundCompat(buildNotification(snapshot))

        when (intent.action) {
            RouteRecordingServiceController.ACTION_START -> recorder.start()
            RouteRecordingServiceController.ACTION_RESUME -> recorder.resume()
            else -> recorder.syncWithSession()
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(snapshot: RouteRecordingSessionSnapshot): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val pauseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, RouteRecordingForegroundService::class.java).apply {
                action = RouteRecordingServiceController.ACTION_PAUSE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val resumeIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, RouteRecordingForegroundService::class.java).apply {
                action = if (snapshot.points.isEmpty()) {
                    RouteRecordingServiceController.ACTION_START
                } else {
                    RouteRecordingServiceController.ACTION_RESUME
                }
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.iconrecord)
            .setContentTitle(getString(R.string.route_recording_notification_title))
            .setContentText(getString(routeRecordingNotificationContentTextRes(snapshot)))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                if (snapshot.status == RouteRecordingStatus.RECORDING) {
                    NotificationCompat.Action(
                        0,
                        getString(R.string.route_recording_action_pause),
                        pauseIntent,
                    )
                } else {
                    NotificationCompat.Action(
                        0,
                        getString(routeRecordingPrimaryActionLabelRes(snapshot)),
                        resumeIntent,
                    )
                }
            )
            .build()
    }

    private fun startForegroundCompat(notification: Notification) {
        isForegroundRunning = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val notificationManager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.route_recording_notification_title),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.route_recording_notification_channel_description)
        }
        notificationManager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "route_recording"
        private const val NOTIFICATION_ID = 9001
        private const val LOCATION_HEALTH_CHECK_INTERVAL_MILLIS = 10_000L
    }
}
