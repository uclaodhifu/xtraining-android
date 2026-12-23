package com.kaigreen.xtraining.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kaigreen.xtraining.MainActivity
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.model.Day
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID

/**
 * 有氧前台计时服务 + 独立常驻通知（PR 6.3）：
 * - 独立通知 ID = 4102（绝不与 RestTimerService 的 4101 互相覆盖！）
 * - 状态原子持久化到 SharedPreferences，锁屏、切走、进程被杀后恢复时间仍准确，暂停时间不算
 * - 通知栏提供「暂停 / 继续」与「结束」按钮；到目标时震动并单次提醒，继续计时
 */
class CardioTimerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel(this)
        when (intent?.action) {
            ACTION_START -> {
                val sport = CardioSportKind.fromId(intent.getStringExtra(EXTRA_SPORT))
                val mode = runCatching { CardioMode.valueOf(intent.getStringExtra(EXTRA_MODE) ?: "FREE") }
                    .getOrDefault(CardioMode.FREE)
                val goalMin = intent.getIntExtra(EXTRA_GOAL_MIN, 30).coerceAtLeast(1)
                val workSec = intent.getIntExtra(EXTRA_WORK_SEC, 60)
                val restSec = intent.getIntExtra(EXTRA_REST_SEC, 120)
                val rounds = intent.getIntExtra(EXTRA_ROUNDS, 6)
                val nowWall = System.currentTimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                val next = CardioSessionState(
                    active = true,
                    sessionId = UUID.randomUUID().toString(),
                    sport = sport,
                    mode = mode,
                    goalMinutes = goalMin,
                    interval = CardioIntervalConfig(workSec, restSec, rounds),
                    startedWallMs = nowWall,
                    startedElapsedMs = nowElapsed
                )
                persistAndPublish(this, next)
                saveLastUsedSport(this, sport)
                startForegroundWithNotification(next)
                startMonitorLoop()
            }

            ACTION_TOGGLE_PAUSE -> {
                // 只有通知栏按钮走这里；App 内的暂停已经改好状态，走 ACTION_REFRESH，避免切换两次
                val cur = restoreStateFromPrefs(this)
                if (cur.active) {
                    val next = toggled(cur)
                    persistAndPublish(this, next)
                    startForegroundWithNotification(next)
                    if (monitorJob?.isActive != true) startMonitorLoop()
                }
            }

            ACTION_REFRESH -> {
                val cur = restoreStateFromPrefs(this)
                if (cur.active) {
                    startForegroundWithNotification(cur)
                    if (monitorJob?.isActive != true) startMonitorLoop()
                }
            }

            ACTION_END_FROM_NOTIF -> {
                // 通知栏点「结束」：先把结果写进磁盘，界面在就立即存进训练，不在就等下次打开时补存
                val cur = restoreStateFromPrefs(this)
                if (cur.active) {
                    val nowWall = System.currentTimeMillis()
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val paused = if (cur.paused) cur else CardioMath.pause(cur, nowWall, nowElapsed)
                    val elapsedSec = CardioMath.activeElapsedSec(paused, nowWall, nowElapsed)
                    publishPendingFinish(
                        this,
                        CardioFinishRequest(
                            sessionId = paused.sessionId,
                            sport = paused.sport,
                            elapsedSec = elapsedSec,
                            day = Day.today
                        )
                    )
                }
                stopAndClear()
            }

            ACTION_STOP_CLEAR -> {
                stopAndClear()
            }

            else -> {
                val restored = restoreStateFromPrefs(this)
                if (restored.active) {
                    _state.value = restored
                    startForegroundWithNotification(restored)
                    startMonitorLoop()
                } else {
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    private fun startMonitorLoop() {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            while (isActive) {
                val cur = _state.value
                if (!cur.active) break
                if (!cur.paused) {
                    val nowWall = System.currentTimeMillis()
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val elapsedSec = CardioMath.activeElapsedSec(cur, nowWall, nowElapsed)
                    var updated = cur
                    var changed = false

                    // 间歇换段震动提示
                    if (cur.mode == CardioMode.INTERVALS) {
                        val st = CardioMath.intervalStatus(cur.interval, elapsedSec)
                        if (st.segmentIndex > cur.lastIntervalSegment) {
                            vibratePulse(longArrayOf(0, 120, 80, 120))
                            updated = updated.copy(lastIntervalSegment = st.segmentIndex)
                            changed = true
                        }
                    }

                    // 到目标单次提醒并继续计时
                    if (!updated.goalReachedNotified && CardioMath.hasReachedTarget(updated, elapsedSec)) {
                        vibratePulse(longArrayOf(0, 220, 120, 220, 120, 300))
                        updated = updated.copy(goalReachedNotified = true)
                        changed = true
                        postGoalReachedAlert(updated)
                    }

                    if (changed) {
                        persistAndPublish(this@CardioTimerService, updated)
                        startForegroundWithNotification(updated)
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun vibratePulse(pattern: LongArray) {
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vib?.vibrate(VibrationEffect.createWaveform(pattern, -1))
        }
    }

    private fun postGoalReachedAlert(s: CardioSessionState) {
        val isZh = Locale.getDefault().language.startsWith("zh")
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val title = if (isZh) "${s.sport.zhName}已达目标" else "${s.sport.enName} goal reached"
        val body = if (isZh) "计时仍在继续，可随时结束保存" else "Timer keeps running until you stop"
        val notif = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_GOAL_ALERT_ID, notif)
    }

    private fun startForegroundWithNotification(s: CardioSessionState) {
        val notif = buildNotification(this, s)
        runCatching {
            startForeground(NOTIF_ID, notif)
        }.onFailure {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, notif)
        }
    }

    private fun stopAndClear() {
        monitorJob?.cancel()
        persistAndPublish(this, CardioSessionState())
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIF_ID)
        nm.cancel(NOTIF_GOAL_ALERT_ID)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    @Serializable
    data class CardioFinishRequest(
        val sessionId: String,
        val sport: CardioSportKind,
        val elapsedSec: Int,
        val day: String
    )

    companion object {
        const val CHANNEL_ID = "xt_cardio_timer"
        const val CHANNEL_ALERT = "xt_cardio_goal_alert"
        /** 与 RestTimerService (4101) 完全分离，绝不互相覆盖 */
        const val NOTIF_ID = 4102
        const val NOTIF_GOAL_ALERT_ID = 4103

        private const val PREFS_NAME = "xt_cardio_session"
        private const val KEY_STATE = "state_json"
        private const val KEY_PENDING_FINISH = "pending_finish_json"
        private const val KEY_LAST_SPORT = "last_sport_id"

        const val ACTION_START = "com.kaigreen.xtraining.CARDIO_START"
        const val ACTION_TOGGLE_PAUSE = "com.kaigreen.xtraining.CARDIO_TOGGLE_PAUSE"
        const val ACTION_REFRESH = "com.kaigreen.xtraining.CARDIO_REFRESH"
        const val ACTION_END_FROM_NOTIF = "com.kaigreen.xtraining.CARDIO_END_NOTIF"
        const val ACTION_STOP_CLEAR = "com.kaigreen.xtraining.CARDIO_STOP_CLEAR"

        private const val EXTRA_SPORT = "sport"
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_GOAL_MIN = "goal_min"
        private const val EXTRA_WORK_SEC = "work_sec"
        private const val EXTRA_REST_SEC = "rest_sec"
        private const val EXTRA_ROUNDS = "rounds"

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        private val _state = MutableStateFlow(CardioSessionState())
        val state: StateFlow<CardioSessionState> = _state.asStateFlow()

        private val _pendingNotificationFinish = MutableStateFlow<CardioFinishRequest?>(null)
        val pendingNotificationFinish: StateFlow<CardioFinishRequest?> = _pendingNotificationFinish.asStateFlow()

        private fun prefs(context: Context) =
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        /** commit 而不是 apply：点完「结束」服务就停了，进程随时可能被杀 */
        private fun publishPendingFinish(context: Context, req: CardioFinishRequest) {
            prefs(context).edit().putString(KEY_PENDING_FINISH, json.encodeToString(req)).commit()
            _pendingNotificationFinish.value = req
        }

        private val claimedFinishIds = mutableSetOf<String>()

        /** 同一次有氧只让一个界面去存，避免重复入库；进程被杀后重新可领，磁盘待办仍在 */
        @Synchronized
        fun claimFinish(sessionId: String): Boolean = sessionId.isBlank() || claimedFinishIds.add(sessionId)

        @Synchronized
        fun releaseFinish(sessionId: String) {
            claimedFinishIds.remove(sessionId)
        }

        /** 存进训练之后才调用 */
        fun consumeNotificationFinish(context: Context) {
            prefs(context).edit().remove(KEY_PENDING_FINISH).commit()
            _pendingNotificationFinish.value = null
        }

        /** 单测专用：模拟进程被杀后内存状态清空 */
        internal fun forgetInMemoryForTest() {
            _state.value = CardioSessionState()
            _pendingNotificationFinish.value = null
            claimedFinishIds.clear()
        }

        private fun toggled(cur: CardioSessionState): CardioSessionState {
            val nowWall = System.currentTimeMillis()
            val nowElapsed = SystemClock.elapsedRealtime()
            return if (cur.paused) CardioMath.resume(cur, nowWall, nowElapsed)
            else CardioMath.pause(cur, nowWall, nowElapsed)
        }

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "有氧计时", NotificationManager.IMPORTANCE_LOW).apply {
                        setShowBadge(false)
                    }
                )
            }
            if (nm.getNotificationChannel(CHANNEL_ALERT) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ALERT, "有氧目标提醒", NotificationManager.IMPORTANCE_HIGH)
                )
            }
        }

        fun readLastUsedSport(context: Context): CardioSportKind {
            val id = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LAST_SPORT, null)
            return CardioSportKind.fromId(id)
        }

        fun saveLastUsedSport(context: Context, sport: CardioSportKind) {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_LAST_SPORT, sport.id).apply()
        }

        fun persistAndPublish(context: Context, state: CardioSessionState) {
            _state.value = state
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (state.active) {
                sp.edit().putString(KEY_STATE, json.encodeToString(state)).apply()
            } else {
                sp.edit().remove(KEY_STATE).apply()
            }
        }

        fun restoreStateFromPrefs(context: Context): CardioSessionState {
            val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_STATE, null) ?: return CardioSessionState()
            return runCatching { json.decodeFromString<CardioSessionState>(raw) }.getOrDefault(CardioSessionState())
        }

        fun restoreIfNeeded(context: Context): CardioSessionState {
            val restored = restoreStateFromPrefs(context)
            _state.value = restored
            if (_pendingNotificationFinish.value == null) {
                _pendingNotificationFinish.value = prefs(context).getString(KEY_PENDING_FINISH, null)?.let { raw ->
                    runCatching { json.decodeFromString<CardioFinishRequest>(raw) }.getOrNull()
                }
            }
            return restored
        }

        fun start(
            context: Context,
            sport: CardioSportKind,
            mode: CardioMode,
            goalMinutes: Int = 30,
            interval: CardioIntervalConfig = CardioIntervalConfig()
        ) {
            saveLastUsedSport(context, sport)
            val nowWall = System.currentTimeMillis()
            val nowElapsed = SystemClock.elapsedRealtime()
            val immediate = CardioSessionState(
                active = true,
                sessionId = UUID.randomUUID().toString(),
                sport = sport,
                mode = mode,
                goalMinutes = goalMinutes,
                interval = interval,
                startedWallMs = nowWall,
                startedElapsedMs = nowElapsed
            )
            persistAndPublish(context, immediate)
            val intent = Intent(context, CardioTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SPORT, sport.id)
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_GOAL_MIN, goalMinutes)
                putExtra(EXTRA_WORK_SEC, interval.safeWorkSec)
                putExtra(EXTRA_REST_SEC, interval.safeRestSec)
                putExtra(EXTRA_ROUNDS, interval.safeRounds)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun togglePause(context: Context) {
            val cur = _state.value.takeIf { it.active } ?: restoreStateFromPrefs(context)
            if (!cur.active) return
            persistAndPublish(context, toggled(cur))
            val intent = Intent(context, CardioTimerService::class.java).apply { action = ACTION_REFRESH }
            runCatching { context.startService(intent) }
        }

        /** 撤销「清空数据」时恢复被一起清掉的有氧计时（按原开始时刻继续） */
        fun resumeSession(context: Context, session: CardioSessionState) {
            if (!session.active || restoreStateFromPrefs(context).active) return
            persistAndPublish(context, session)
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, CardioTimerService::class.java))
            }
        }

        fun stopAndClear(context: Context) {
            persistAndPublish(context, CardioSessionState())
            val intent = Intent(context, CardioTimerService::class.java).apply { action = ACTION_STOP_CLEAR }
            runCatching { context.startService(intent) }
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIF_ID)
                nm.cancel(NOTIF_GOAL_ALERT_ID)
            }
        }

        fun buildNotification(context: Context, s: CardioSessionState): Notification {
            ensureChannel(context)
            val isZh = Locale.getDefault().language.startsWith("zh")
            val nowWall = System.currentTimeMillis()
            val nowElapsed = SystemClock.elapsedRealtime()
            val elapsedMs = CardioMath.activeElapsedMs(s, nowWall, nowElapsed)
            val elapsedSec = (elapsedMs / 1000L).toInt()

            val openIntent = PendingIntent.getActivity(
                context,
                420,
                Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val pausePi = PendingIntent.getService(
                context,
                421,
                Intent(context, CardioTimerService::class.java).apply { action = ACTION_TOGGLE_PAUSE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val endPi = PendingIntent.getService(
                context,
                422,
                Intent(context, CardioTimerService::class.java).apply { action = ACTION_END_FROM_NOTIF },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = if (s.paused) {
                if (isZh) "${s.sport.zhName} · 已暂停" else "${s.sport.enName} · Paused"
            } else {
                if (isZh) "${s.sport.zhName} · 进行中" else "${s.sport.enName} · Active"
            }
            val body = when (s.mode) {
                CardioMode.FREE -> if (isZh) "自由计时 · 已进行 ${CardioMath.formatClock(elapsedSec)}" else "Open · ${CardioMath.formatClock(elapsedSec)}"
                CardioMode.GOAL -> {
                    val left = (s.goalMinutes * 60 - elapsedSec).coerceAtLeast(0)
                    if (left == 0) {
                        if (isZh) "已达目标 ${s.goalMinutes} 分钟" else "Goal ${s.goalMinutes} min reached"
                    } else {
                        if (isZh) "目标 ${s.goalMinutes} 分钟 · 还剩 ${CardioMath.formatClock(left)}" else "Goal ${s.goalMinutes}m · ${CardioMath.formatClock(left)} left"
                    }
                }
                CardioMode.INTERVALS -> {
                    val st = CardioMath.intervalStatus(s.interval, elapsedSec)
                    val pLabel = when (st.phase) {
                        CardioIntervalPhase.WORK -> if (isZh) "快" else "Fast"
                        CardioIntervalPhase.REST -> if (isZh) "慢" else "Slow"
                        CardioIntervalPhase.FINISHED -> if (isZh) "已完成" else "Done"
                    }
                    if (isZh) "间歇 第 ${st.currentRound}/${st.totalRounds} 轮 · $pLabel"
                    else "Interval ${st.currentRound}/${st.totalRounds} · $pLabel"
                }
            }

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title)
                .setContentText(body)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openIntent)
                .setUsesChronometer(!s.paused)
                .setWhen(nowWall - elapsedMs)
                .addAction(
                    0,
                    if (s.paused) (if (isZh) "继续" else "Resume") else (if (isZh) "暂停" else "Pause"),
                    pausePi
                )
                .addAction(0, if (isZh) "结束" else "End", endPi)
                .build()
        }
    }
}
