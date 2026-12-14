package com.lifebalance.data.workout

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
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationResult
import com.lifebalance.MainActivity
import com.lifebalance.R
import com.lifebalance.core.Fmt
import com.lifebalance.data.steps.StepRepository
import com.lifebalance.domain.RecStatus
import com.lifebalance.domain.RecordingState
import com.lifebalance.domain.WorkoutType
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class TrackingService : Service() {
    @Inject lateinit var recorder: WorkoutRecorder
    @Inject lateinit var locations: LocationSource
    @Inject lateinit var client: FusedLocationProviderClient
    @Inject lateinit var steps: StepRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var notifJob: Job? = null
    private var working = false

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.locations.forEach { recorder.onLocation(it) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Запись тренировки", NotificationManager.IMPORTANCE_LOW)
            nm().createNotificationChannel(ch)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (!enterForeground()) return START_NOT_STICKY
                val type = WorkoutType.from(intent.getStringExtra(EXTRA_TYPE))
                scope.launch {
                    if (recorder.state.value.status == RecStatus.IDLE) recorder.start(type)
                    beginWork()
                }
            }
            ACTION_RESTORE, null -> {
                if (!enterForeground()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                scope.launch { if (recorder.restore()) beginWork() else shutdown() }
            }
            ACTION_PAUSE -> scope.launch { recorder.pause() }
            ACTION_RESUME -> scope.launch { recorder.resume() }
            ACTION_STOP -> scope.launch { recorder.finish(); shutdown() }
            ACTION_DISCARD -> scope.launch { recorder.discard(); shutdown() }
        }
        return START_STICKY
    }

    private fun enterForeground(): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(recorder.state.value), type)
        true
    } catch (e: Exception) {
        false
    }

    @Suppress("MissingPermission")
    private fun beginWork() {
        if (working) return
        working = true
        steps.startListening()
        try {
            client.requestLocationUpdates(locations.request(), callback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            scope.launch { shutdown() }
            return
        }
        notifJob = scope.launch {
            recorder.state
                .distinctUntilChangedBy { it.status to (it.movingTimeMs / 1000) }
                .collect { nm().notify(NOTIF_ID, buildNotification(it)) }
        }
    }

    private fun shutdown() {
        if (working) {
            working = false
            client.removeLocationUpdates(callback)
            steps.stopListening()
        }
        notifJob?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (working) {
            client.removeLocationUpdates(callback)
            steps.stopListening()
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun nm() = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

    private fun servicePi(action: String, code: Int): PendingIntent = PendingIntent.getService(
        this, code,
        Intent(this, TrackingService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun buildNotification(st: RecordingState): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_RECORD, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val paused = st.status == RecStatus.PAUSED
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_tracking)
            .setContentTitle(if (paused) "Пауза · ${st.type.label}" else "Идёт запись · ${st.type.label}")
            .setContentText("${Fmt.duration(st.movingTimeMs)} · ${Fmt.km(st.distanceM)} км")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open)
            .addAction(0, if (paused) "Продолжить" else "Пауза", servicePi(if (paused) ACTION_RESUME else ACTION_PAUSE, 1))
            .addAction(0, "Стоп", servicePi(ACTION_STOP, 2))
            .build()
    }

    companion object {
        private const val CHANNEL = "tracking"
        private const val NOTIF_ID = 4101
        const val ACTION_START = "com.lifebalance.action.START"
        const val ACTION_RESTORE = "com.lifebalance.action.RESTORE"
        const val ACTION_PAUSE = "com.lifebalance.action.PAUSE"
        const val ACTION_RESUME = "com.lifebalance.action.RESUME"
        const val ACTION_STOP = "com.lifebalance.action.STOP"
        const val ACTION_DISCARD = "com.lifebalance.action.DISCARD"
        private const val EXTRA_TYPE = "type"

        fun start(ctx: Context, type: WorkoutType) {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, TrackingService::class.java).setAction(ACTION_START).putExtra(EXTRA_TYPE, type.name),
            )
        }

        /** Восстановление после убийства процесса (вызывается, когда приложение на экране). */
        fun restore(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, TrackingService::class.java).setAction(ACTION_RESTORE))
        }

        fun command(ctx: Context, action: String) {
            ctx.startService(Intent(ctx, TrackingService::class.java).setAction(action))
        }
    }
}
