package com.kaigreen.xtraining.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.kaigreen.xtraining.MainActivity
import com.kaigreen.xtraining.data.SettingsStore
import com.kaigreen.xtraining.model.Cycle
import com.kaigreen.xtraining.model.Day
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 按训练周期发送每日训练提醒（WorkManager）
 */
class CycleReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = SettingsStore(applicationContext).settingsFlow.first()
        if (!settings.reminderEnabled) return Result.success()

        val isZh = Locale.getDefault().language.startsWith("zh")
        val today = Day.today
        val step = if (settings.cycle.on) settings.cycle.stepFor(today) else emptyList()

        // 周期休息日不打扰
        if (settings.cycle.on && step.isEmpty()) return Result.success()

        val title = if (isZh) "今天该训练了" else "Time to Train"
        val body = if (settings.cycle.on && step.isNotEmpty()) {
            val partText = Cycle.stepName(step, isZh)
            if (isZh) "按周期今天安排：$partText" else "Today's cycle plan: $partText"
        } else {
            if (isZh) "打开 XTraining 记录今天的进步" else "Open XTraining to log today's workout"
        }

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return Result.success()
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "训练提醒", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val pi = PendingIntent.getActivity(
            applicationContext, 0,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(4201, notif) }
        return Result.success()
    }

    companion object {
        private const val CHANNEL_ID = "xt_cycle_reminder"
        private const val WORK_NAME = "xt_daily_cycle_reminder"

        fun schedule(context: Context, enabled: Boolean, hour: Int, minute: Int) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val now = LocalDateTime.now()
            var target = now.withHour(hour.coerceIn(0, 23)).withMinute(minute.coerceIn(0, 59)).withSecond(0)
            if (!target.isAfter(now)) {
                target = target.plusDays(1)
            }
            val delayMin = Duration.between(now, target).toMinutes().coerceAtLeast(1L)
            val req = PeriodicWorkRequestBuilder<CycleReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delayMin, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
