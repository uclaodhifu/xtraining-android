package com.kaigreen.xtraining.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kaigreen.xtraining.MainActivity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.max

data class RestTimerState(
    val running: Boolean = false,
    val totalSec: Int = 90,
    val remainingSec: Int = 0,
    val exerciseName: String = "",
    val endAtMs: Long = 0L
) {
    val urgent: Boolean get() = running && remainingSec in 1..10
    val progress: Float get() = if (totalSec <= 0) 0f else (remainingSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
    val formatted: String get() = String.format(Locale.US, "%d:%02d", remainingSec / 60, remainingSec % 60)
}

/**
 * 组间休息前台服务 + 常驻通知倒计时（替代 iOS 灵动岛），倒计时结束自动震动与提醒
 */
class RestTimerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        when (intent?.action) {
            ACTION_START -> {
                val sec = intent.getIntExtra(EXTRA_SECONDS, 90).coerceAtLeast(1)
                val ex = intent.getStringExtra(EXTRA_EXERCISE) ?: ""
                beginTimer(sec, ex)
            }
            ACTION_ADJUST -> {
                val delta = intent.getIntExtra(EXTRA_DELTA, 0)
                adjustTimer(delta)
            }
            ACTION_STOP -> {
                stopTimer()
            }
        }
        return START_NOT_STICKY
    }

    private fun beginTimer(sec: Int, exercise: String) {
        val endMs = System.currentTimeMillis() + sec * 1000L
        _state.value = RestTimerState(
            running = true,
            totalSec = sec,
            remainingSec = sec,
            exerciseName = exercise,
            endAtMs = endMs
        )
        runCatching { startForeground(NOTIF_ONGOING_ID, buildOngoingNotification(_state.value)) }
        startTicker()
    }

    private fun adjustTimer(deltaSec: Int) {
        val cur = _state.value
        if (!cur.running) return
        val now = System.currentTimeMillis()
        val newEnd = max(now + 1000L, cur.endAtMs + deltaSec * 1000L)
        val rem = ((newEnd - now + 999L) / 1000L).toInt().coerceAtLeast(1)
        val newTotal = max(cur.totalSec, rem)
        _state.value = cur.copy(endAtMs = newEnd, remainingSec = rem, totalSec = newTotal)
        updateNotification(_state.value)
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (isActive && _state.value.running) {
                val cur = _state.value
                val leftMs = cur.endAtMs - System.currentTimeMillis()
                if (leftMs <= 0L) {
                    finishTimer(cur.exerciseName)
                    break
                }
                val leftSec = ((leftMs + 999L) / 1000L).toInt()
                if (leftSec != cur.remainingSec) {
                    val updated = cur.copy(remainingSec = leftSec)
                    _state.value = updated
                    updateNotification(updated)
                }
                delay(400L)
            }
        }
    }

    private fun finishTimer(exercise: String) {
        tickJob?.cancel()
        _state.value = RestTimerState(running = false)
        vibrateDone()
        postFinishedNotification(exercise)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopTimer() {
        tickJob?.cancel()
        _state.value = RestTimerState(running = false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateNotification(st: RestTimerState) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { nm.notify(NOTIF_ONGOING_ID, buildOngoingNotification(st)) }
    }

    private fun buildOngoingNotification(st: RestTimerState): Notification {
        val isZh = Locale.getDefault().language.startsWith("zh")
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, RestTimerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val add15Intent = PendingIntent.getService(
            this, 2,
            Intent(this, RestTimerService::class.java).setAction(ACTION_ADJUST).putExtra(EXTRA_DELTA, 15),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (st.urgent) {
            if (isZh) "准备下一组 · ${st.formatted}" else "Get Ready · ${st.formatted}"
        } else {
            if (isZh) "组间休息 · ${st.formatted}" else "Rest Timer · ${st.formatted}"
        }
        val body = if (st.exerciseName.isNotBlank()) {
            st.exerciseName
        } else {
            if (isZh) "XTraining 倒计时进行中" else "XTraining rest countdown"
        }

        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(st.totalSec, st.remainingSec, false)
            .setContentIntent(openIntent)
            .addAction(0, "+15s", add15Intent)
            .addAction(0, if (isZh) "跳过" else "Skip", stopIntent)
            .build()
    }

    private fun postFinishedNotification(exercise: String) {
        val isZh = Locale.getDefault().language.startsWith("zh")
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val title = if (isZh) "休息结束" else "Rest Finished"
        val text = if (exercise.isNotBlank()) {
            if (isZh) "开始下一组：$exercise" else "Next set: $exercise"
        } else {
            if (isZh) "开始下一组" else "Time for your next set"
        }
        val notif = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIF_DONE_ID, notif) }
    }

    private fun vibrateDone() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 220, 120, 220), -1))
        }
    }

    override fun onDestroy() {
        tickJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ONGOING = "xt_rest_ongoing"
        const val CHANNEL_ALERT = "xt_rest_alert"
        const val NOTIF_ONGOING_ID = 4101
        const val NOTIF_DONE_ID = 4102

        const val ACTION_START = "com.kaigreen.xtraining.REST_START"
        const val ACTION_ADJUST = "com.kaigreen.xtraining.REST_ADJUST"
        const val ACTION_STOP = "com.kaigreen.xtraining.REST_STOP"
        const val EXTRA_SECONDS = "seconds"
        const val EXTRA_EXERCISE = "exercise"
        const val EXTRA_DELTA = "delta"

        private val _state = MutableStateFlow(RestTimerState())
        val state: StateFlow<RestTimerState> = _state.asStateFlow()

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val ongoing = NotificationChannel(
                CHANNEL_ONGOING,
                "组间休息倒计时",
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
            val alert = NotificationChannel(
                CHANNEL_ALERT,
                "休息结束提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { enableVibration(true) }
            nm.createNotificationChannel(ongoing)
            nm.createNotificationChannel(alert)
        }

        fun start(context: Context, seconds: Int, exerciseName: String = "") {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SECONDS, seconds)
                putExtra(EXTRA_EXERCISE, exerciseName)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure {
                    // 兜底：若通知/前台服务被系统拒绝，依然更新应用内状态避免闪退
                    val endMs = System.currentTimeMillis() + seconds * 1000L
                    _state.value = RestTimerState(true, seconds, seconds, exerciseName, endMs)
                }
        }

        fun adjust(context: Context, deltaSec: Int) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_ADJUST
                putExtra(EXTRA_DELTA, deltaSec)
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            _state.value = RestTimerState(running = false)
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
