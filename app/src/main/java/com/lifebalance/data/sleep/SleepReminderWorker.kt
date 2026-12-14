package com.lifebalance.data.sleep

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lifebalance.MainActivity
import com.lifebalance.R
import com.lifebalance.core.Dates
import com.lifebalance.data.prefs.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Напоминание за час до целевого времени сна. Задача одноразовая и каждый раз планирует следующую:
 * точность WorkManager — несколько минут, этого достаточно (точный будильник не нужен).
 */
@HiltWorker
class SleepReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val settings: SettingsRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val s = settings.settings.first()
        if (s.sleepReminder) notifyIfTimely(s.bedtimeMin)
        schedule(applicationContext, s.bedtimeMin, s.sleepReminder)
        return Result.success()
    }

    private fun notifyIfTimely(bedtimeMin: Int) {
        val now = LocalTime.now(Dates.zone)
        val nowMin = now.hour * 60 + now.minute
        val left = (bedtimeMin - nowMin + 1440) % 1440
        // если задача запоздала и время сна уже прошло, left окажется почти суткой — не уведомляем
        if (left !in 20..90) return
        val ctx = applicationContext
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return

        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Напоминание о сне", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val hh = bedtimeMin / 60
        val mm = bedtimeMin % 60
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_tracking)
            .setContentTitle("Скоро время сна")
            .setContentText("Ты хотел ложиться в %02d:%02d. Хорошее время отложить телефон.".format(hh, mm))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        nm.notify(NOTIF_ID, n)
    }

    companion object {
        private const val NAME = "sleep_reminder"
        private const val CHANNEL = "sleep"
        private const val NOTIF_ID = 4201

        fun schedule(ctx: Context, bedtimeMin: Int, enabled: Boolean) {
            val wm = WorkManager.getInstance(ctx)
            if (!enabled) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val now = LocalDateTime.now(Dates.zone)
            val triggerMin = (bedtimeMin - 60 + 1440) % 1440
            var trigger = now.toLocalDate().atTime(LocalTime.of(triggerMin / 60, triggerMin % 60))
            if (!trigger.isAfter(now.plusMinutes(1))) trigger = trigger.plusDays(1)
            val delay = Duration.between(now, trigger).toMillis()
            val req = OneTimeWorkRequestBuilder<SleepReminderWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            wm.enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, req)
        }
    }
}
