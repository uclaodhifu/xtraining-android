package com.kaigreen.xtraining.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kaigreen.xtraining.MainActivity
import com.kaigreen.xtraining.data.ActiveWorkoutRepository
import com.kaigreen.xtraining.data.AppDatabase
import com.kaigreen.xtraining.data.AutoRest
import com.kaigreen.xtraining.data.SettingsStore
import com.kaigreen.xtraining.data.TimedExercise
import com.kaigreen.xtraining.data.toModel
import com.kaigreen.xtraining.model.Day
import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.SetRow
import com.kaigreen.xtraining.model.WU
import com.kaigreen.xtraining.ui.log.EntryFlowLogic
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.max

data class RestTimerState(
    val running: Boolean = false,
    val inSet: Boolean = false,
    val inSetSinceMs: Long = 0L,
    val timedRunning: Boolean = false,
    val timedStartedAtMs: Long = 0L,
    val timedTargetSec: Int = 60,
    val timedExerciseName: String = "",
    val totalSec: Int = 90,
    val remainingSec: Int = 0,
    val exerciseName: String = "",
    val endAtMs: Long = 0L,
    val fromTrigger: Boolean = false,
    val nextExerciseId: String? = null,
    val nextSetId: String? = null,
    val nextExercise: String? = null,      // 换到另一个动作时非空，同动作时为 null
    val displayExercise: String = "",      // 下一组所属动作名（用于通知标题）
    val nextSetLabel: String? = null,
    val nextIndex: Int? = null,
    val nextTotal: Int? = null,
    val nextWeight: String? = null,
    val nextWeightKg: String = "",
    val nextReps: Int? = null,
    val allSetsDone: Boolean = false,
    val pendingUncheckedSetId: String? = null
) {
    val urgent: Boolean get() = running && remainingSec in 1..10
    val progress: Float get() = if (totalSec <= 0) 0f else (remainingSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
    val formatted: String get() = String.format(Locale.US, "%d:%02d", remainingSec / 60, remainingSec % 60)
    val active: Boolean get() = running || inSet || timedRunning

    fun nextInfo(): EntryFlowLogic.NextRestInfo = EntryFlowLogic.NextRestInfo(
        nextExerciseId = nextExerciseId,
        nextSetId = nextSetId,
        nextExercise = nextExercise,
        displayExercise = displayExercise.ifBlank { nextExercise ?: exerciseName },
        nextSetLabel = nextSetLabel,
        nextIndex = nextIndex,
        nextTotal = nextTotal,
        nextWeight = nextWeight,
        nextWeightKg = nextWeightKg,
        nextReps = nextReps,
        allSetsDone = allSetsDone
    )
}

/**
 * 组间休息前台服务 + 常驻通知（代替 iOS 锁屏实时活动）：
 * - 休息中：系统自带 Chronometer 倒计时（不每秒重发通知），显示下一组动作/组号/重量×次数，按钮 +15s、跳过
 * - 休息结束后通知不消失：切换为「第 N 组进行中」+ 正计时 Chronometer + 「完成这组」按钮（全练完不显示按钮）
 * - 点「完成这组」经全 App 共用的 ActiveWorkoutRepository 加锁落盘（即使界面已被回收也能正确打勾并开启下一轮休息）
 * - 锁屏持有带超时的 PARTIAL_WAKE_LOCK 准时播报/震动；跳过不响不震；最后操作 2 小时后自动结束
 */
class RestTimerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null
    private var inactivityJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var alertPlayer: RestAlertPlayer

    override fun onCreate() {
        super.onCreate()
        alertPlayer = RestAlertPlayer(applicationContext)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        when (intent?.action) {
            ACTION_START -> {
                val sec = intent.getIntExtra(EXTRA_SECONDS, 90).coerceAtLeast(1)
                val ex = intent.getStringExtra(EXTRA_EXERCISE) ?: ""
                val fromTrigger = intent.getBooleanExtra(EXTRA_FROM_TRIGGER, false)
                val nextInfo = EntryFlowLogic.NextRestInfo(
                    nextExerciseId = intent.getStringExtra(EXTRA_NEXT_EX_ID),
                    nextSetId = intent.getStringExtra(EXTRA_NEXT_SET_ID),
                    nextExercise = intent.getStringExtra(EXTRA_NEXT_EX),
                    displayExercise = intent.getStringExtra(EXTRA_DISPLAY_EX) ?: ex,
                    nextSetLabel = intent.getStringExtra(EXTRA_NEXT_LABEL),
                    nextIndex = intent.getIntExtra(EXTRA_NEXT_INDEX, -1).takeIf { it > 0 },
                    nextTotal = intent.getIntExtra(EXTRA_NEXT_TOTAL, -1).takeIf { it > 0 },
                    nextWeight = intent.getStringExtra(EXTRA_NEXT_WEIGHT),
                    nextWeightKg = intent.getStringExtra(EXTRA_NEXT_WEIGHT_KG) ?: "",
                    nextReps = intent.getIntExtra(EXTRA_NEXT_REPS, -1).takeIf { it > 0 },
                    allSetsDone = intent.getBooleanExtra(EXTRA_ALL_DONE, false)
                )
                val pendingSetId = intent.getStringExtra(EXTRA_PENDING_SET_ID)
                beginTimer(sec, ex, fromTrigger, nextInfo, pendingSetId)
            }
            ACTION_ADJUST -> {
                val delta = intent.getIntExtra(EXTRA_DELTA, 0)
                adjustTimer(delta)
            }
            ACTION_UPDATE_NEXT -> {
                val cur = _state.value
                if (cur.active && cur.fromTrigger) {
                    val updated = cur.copy(
                        nextExerciseId = intent.getStringExtra(EXTRA_NEXT_EX_ID),
                        nextSetId = intent.getStringExtra(EXTRA_NEXT_SET_ID),
                        nextExercise = intent.getStringExtra(EXTRA_NEXT_EX),
                        displayExercise = intent.getStringExtra(EXTRA_DISPLAY_EX) ?: cur.displayExercise,
                        nextSetLabel = intent.getStringExtra(EXTRA_NEXT_LABEL),
                        nextIndex = intent.getIntExtra(EXTRA_NEXT_INDEX, -1).takeIf { it > 0 },
                        nextTotal = intent.getIntExtra(EXTRA_NEXT_TOTAL, -1).takeIf { it > 0 },
                        nextWeight = intent.getStringExtra(EXTRA_NEXT_WEIGHT),
                        nextWeightKg = intent.getStringExtra(EXTRA_NEXT_WEIGHT_KG) ?: "",
                        nextReps = intent.getIntExtra(EXTRA_NEXT_REPS, -1).takeIf { it > 0 },
                        allSetsDone = intent.getBooleanExtra(EXTRA_ALL_DONE, false),
                        pendingUncheckedSetId = intent.getStringExtra(EXTRA_PENDING_SET_ID)
                    )
                    // updateNext() 已先改过 _state，这里不能拿「有没有变化」判断，否则通知永远停在旧重量
                    _state.value = updated
                    updateNotification(updated)
                }
            }
            ACTION_REFRESH -> {
                val cur = _state.value
                if (cur.active) updateNotification(cur)
            }
            ACTION_STOP -> {
                // 手动跳过：不响不震；若来自训练组触发则直接进入「进行中」，手动休息则直接结束
                skipTimerSilently()
            }
            ACTION_COMPLETE_SET -> {
                handleCompleteSetFromNotification()
            }
            ACTION_START_TIMED -> {
                val exName = intent.getStringExtra(EXTRA_EXERCISE) ?: ""
                val targetSec = intent.getIntExtra(EXTRA_SECONDS, 60).coerceAtLeast(1)
                val startedAtMs = intent.getLongExtra(EXTRA_TIMED_STARTED_MS, System.currentTimeMillis())
                beginTimedSetNotification(exName, targetSec, startedAtMs)
            }
            ACTION_STOP_TIMED_SET -> {
                handleStopTimedSetFromNotification()
            }
            ACTION_END_SESSION -> {
                endSessionAndStop()
            }
        }
        return START_NOT_STICKY
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        releaseWakeLock()
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "xtraining:RestTimerWakeLock")
            wl.setReferenceCounted(false)
            wl.acquire(timeoutMs.coerceAtLeast(5_000L))
            wakeLock = wl
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
        wakeLock = null
    }

    private fun scheduleInactivityTimeout() {
        inactivityJob?.cancel()
        inactivityJob = scope.launch {
            delay(INACTIVITY_TIMEOUT_MS)
            endSessionAndStop()
        }
    }

    private fun beginTimer(
        sec: Int,
        exercise: String,
        fromTrigger: Boolean,
        nextInfo: EntryFlowLogic.NextRestInfo,
        pendingSetId: String?
    ) {
        val now = System.currentTimeMillis()
        val endMs = now + sec * 1000L
        val nextState = RestTimerState(
            running = true,
            inSet = false,
            inSetSinceMs = 0L,
            totalSec = sec,
            remainingSec = sec,
            exerciseName = exercise,
            endAtMs = endMs,
            fromTrigger = fromTrigger,
            nextExerciseId = nextInfo.nextExerciseId,
            nextSetId = nextInfo.nextSetId,
            nextExercise = nextInfo.nextExercise,
            displayExercise = nextInfo.displayExercise.ifBlank { nextInfo.nextExercise ?: exercise },
            nextSetLabel = nextInfo.nextSetLabel,
            nextIndex = nextInfo.nextIndex,
            nextTotal = nextInfo.nextTotal,
            nextWeight = nextInfo.nextWeight,
            nextWeightKg = nextInfo.nextWeightKg,
            nextReps = nextInfo.nextReps,
            allSetsDone = nextInfo.allSetsDone,
            pendingUncheckedSetId = pendingSetId
        )
        _state.value = nextState
        acquireWakeLock((sec + 30) * 1000L)
        scheduleInactivityTimeout()
        runCatching { startForeground(NOTIF_ONGOING_ID, buildNotification(nextState)) }
        startTicker()
    }

    private fun adjustTimer(deltaSec: Int) {
        val cur = _state.value
        if (!cur.running) return
        val now = System.currentTimeMillis()
        val newEnd = max(now + 1000L, cur.endAtMs + deltaSec * 1000L)
        val rem = ((newEnd - now + 999L) / 1000L).toInt().coerceAtLeast(1)
        val newTotal = max(cur.totalSec, rem)
        val updated = cur.copy(endAtMs = newEnd, remainingSec = rem, totalSec = newTotal)
        _state.value = updated
        acquireWakeLock((rem + 30) * 1000L)
        scheduleInactivityTimeout()
        // 仅在调整时间时刷新一次通知以同步 Chronometer 目标时刻
        updateNotification(updated)
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = scope.launch {
            var lastCountdownSec = -1
            while (isActive && _state.value.running) {
                val cur = _state.value
                val leftMs = cur.endAtMs - System.currentTimeMillis()
                if (leftMs <= 0L) {
                    finishTimer(cur)
                    break
                }
                val leftSec = ((leftMs + 999L) / 1000L).toInt()
                if (leftSec != cur.remainingSec) {
                    _state.value = cur.copy(remainingSec = leftSec)
                    // 最后 3 秒轻震 + 「嘀」（绝不每秒重发通知！）
                    if (leftSec in 1..3 && leftSec != lastCountdownSec) {
                        lastCountdownSec = leftSec
                        alertPlayer.onCountdownTick(
                            vibrateOn = SettingsStore.readRestVibrate(applicationContext),
                            voiceMode = SettingsStore.readRestVoiceMode(applicationContext)
                        )
                    }
                }
                delay(250L)
            }
        }
    }

    private fun finishTimer(cur: RestTimerState) {
        tickJob?.cancel()
        releaseWakeLock()
        val spokenEx = cur.nextExercise?.takeIf { it.isNotBlank() }
            ?: cur.displayExercise.takeIf { it.isNotBlank() }
            ?: cur.exerciseName
        alertPlayer.onRestFinished(
            exercise = spokenEx,
            nextWeight = cur.nextWeight,
            nextReps = cur.nextReps,
            allSetsDone = cur.allSetsDone,
            vibrateOn = SettingsStore.readRestVibrate(applicationContext),
            voiceMode = SettingsStore.readRestVoiceMode(applicationContext)
        )

        if (!cur.fromTrigger) {
            // 手动计时结束后清掉通知
            endSessionAndStop()
            return
        }

        // 休息结束后通知不消失，变成「第 N 组进行中」+ 正计时 Chronometer + 「完成这组」按钮
        val inSetState = cur.copy(
            running = false,
            inSet = true,
            inSetSinceMs = System.currentTimeMillis(),
            remainingSec = 0
        )
        _state.value = inSetState
        scheduleInactivityTimeout()
        updateNotification(inSetState)
    }

    /** 手动跳过：不响不震 */
    private fun skipTimerSilently() {
        tickJob?.cancel()
        releaseWakeLock()
        val cur = _state.value
        if (cur.fromTrigger && !cur.allSetsDone) {
            val inSetState = cur.copy(
                running = false,
                inSet = true,
                inSetSinceMs = System.currentTimeMillis(),
                remainingSec = 0
            )
            _state.value = inSetState
            scheduleInactivityTimeout()
            updateNotification(inSetState)
        } else {
            endSessionAndStop()
        }
    }

    private fun beginTimedSetNotification(exName: String, targetSec: Int, startedAtMs: Long) {
        tickJob?.cancel()
        releaseWakeLock()
        val st = RestTimerState(
            running = false,
            inSet = false,
            timedRunning = true,
            timedStartedAtMs = startedAtMs,
            timedTargetSec = targetSec,
            timedExerciseName = exName,
            exerciseName = exName,
            displayExercise = exName,
            fromTrigger = true
        )
        _state.value = st
        scheduleInactivityTimeout()
        runCatching { startForeground(NOTIF_ONGOING_ID, buildNotification(st)) }
    }

    private fun handleStopTimedSetFromNotification() {
        scope.launch {
            val completed = withContext(Dispatchers.IO) {
                val repo = ActiveWorkoutRepository.get(applicationContext)
                val db = AppDatabase.get(applicationContext)
                val allWorkouts = runCatching { db.dao().getAllWorkouts().mapNotNull { it.toModel() } }
                    .getOrDefault(emptyList())
                val today = Day.today
                val customPartMap = SettingsStore.readCustomPartMap(applicationContext)
                val timedMap = SettingsStore.readTimedMap(applicationContext)
                val globalLb = SettingsStore.readGlobalLb(applicationContext)
                val perEx = SettingsStore.readPerExerciseUnit(applicationContext)
                val exUnits = SettingsStore.readExerciseUnits(applicationContext)
                val isZh = Locale.getDefault().language.startsWith("zh")
                val historyLookup: (String) -> List<SetRow>? = { name ->
                    AutoRest.previousSets(allWorkouts, name, beforeDay = today, customPartMap = customPartMap)
                }
                repo.stopTimedRunAndComplete(
                    today = today,
                    customPartMap = customPartMap,
                    historyPrevSets = historyLookup,
                    isLbFor = { exName -> WU.isLbForExercise(exName, globalLb, perEx, exUnits) },
                    timedFormatter = buildTimedFormatter(customPartMap, timedMap, historyLookup, isZh)
                )
            } ?: return@launch

            val presetSec = SettingsStore.readRestPresetSec(applicationContext)
            beginTimer(
                sec = presetSec,
                exercise = completed.completedExerciseName,
                fromTrigger = true,
                nextInfo = completed.nextInfo,
                pendingSetId = null
            )
        }
    }

    private fun buildTimedFormatter(
        customPartMap: Map<String, String>,
        timedMap: Map<String, Boolean>,
        historyLookup: (String) -> List<SetRow>?,
        isZh: Boolean
    ): (Exercise, Int, EntryFlowLogic.ResolvedSetTarget) -> String? = { ex, si, resolved ->
        if (!TimedExercise.isTimed(ex.name, timedMap, customPartMap)) {
            null
        } else {
            val sec = EntryFlowLogic.timedTargetSeconds(ex, si, historyLookup(ex.name))
            TimedExercise.restDisplay(sec, resolved.weightDisplay, isZh)
        }
    }

    private fun handleCompleteSetFromNotification() {
        val cur = _state.value
        if (cur.timedRunning) {
            handleStopTimedSetFromNotification()
            return
        }
        if (cur.allSetsDone) return
        scope.launch {
            val completed = withContext(Dispatchers.IO) {
                val repo = ActiveWorkoutRepository.get(applicationContext)
                val db = AppDatabase.get(applicationContext)
                val allWorkouts = runCatching { db.dao().getAllWorkouts().mapNotNull { it.toModel() } }
                    .getOrDefault(emptyList())
                val today = Day.today
                val customPartMap = SettingsStore.readCustomPartMap(applicationContext)
                val timedMap = SettingsStore.readTimedMap(applicationContext)
                val globalLb = SettingsStore.readGlobalLb(applicationContext)
                val perEx = SettingsStore.readPerExerciseUnit(applicationContext)
                val exUnits = SettingsStore.readExerciseUnits(applicationContext)
                val isZh = Locale.getDefault().language.startsWith("zh")
                val historyLookup: (String) -> List<SetRow>? = { name ->
                    AutoRest.previousSets(allWorkouts, name, beforeDay = today, customPartMap = customPartMap)
                }
                repo.completeSetFromNotification(
                    expectedExerciseId = cur.nextExerciseId,
                    expectedSetId = cur.nextSetId,
                    pendingUncheckedSetId = cur.pendingUncheckedSetId,
                    fallbackWeightKg = cur.nextWeightKg.takeIf { it.isNotBlank() },
                    fallbackReps = cur.nextReps,
                    today = today,
                    customPartMap = customPartMap,
                    historyPrevSets = historyLookup,
                    isLbFor = { exName -> WU.isLbForExercise(exName, globalLb, perEx, exUnits) },
                    isTimedExercise = { exName -> TimedExercise.isTimed(exName, timedMap, customPartMap) },
                    timedFormatter = buildTimedFormatter(customPartMap, timedMap, historyLookup, isZh)
                )
            } ?: return@launch

            val presetSec = SettingsStore.readRestPresetSec(applicationContext)
            beginTimer(
                sec = presetSec,
                exercise = completed.completedExerciseName,
                fromTrigger = true,
                nextInfo = completed.nextInfo,
                pendingSetId = null
            )
        }
    }

    private fun endSessionAndStop() {
        tickJob?.cancel()
        inactivityJob?.cancel()
        releaseWakeLock()
        _state.value = RestTimerState()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        runCatching { nm?.cancel(NOTIF_ONGOING_ID) }
        stopSelf()
    }

    private fun updateNotification(st: RestTimerState) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { nm.notify(NOTIF_ONGOING_ID, buildNotification(st)) }
    }

    private fun buildNotification(st: RestTimerState): Notification {
        val isZh = Locale.getDefault().language.startsWith("zh")
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(true)
            .setContentIntent(openIntent)

        val exTitle = st.nextExercise?.takeIf { it.isNotBlank() }
            ?: st.displayExercise.takeIf { it.isNotBlank() }
            ?: st.exerciseName
        val nextInfo = st.nextInfo()
        val targetLine = nextInfo.targetLine(isZh)
        val badge = nextInfo.setBadgeText(isZh)

        if (st.timedRunning) {
            val exName = st.timedExerciseName.ifBlank { exTitle }
            val title = if (isZh) "计时中 · $exName" else "Timing · $exName"
            val body = if (isZh) "目标 ${TimedExercise.text(st.timedTargetSec)}" else "Goal ${TimedExercise.text(st.timedTargetSec)}"
            val stopTimedIntent = PendingIntent.getService(
                this, 4,
                Intent(this, RestTimerService::class.java).setAction(ACTION_STOP_TIMED_SET),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder
                .setContentTitle(title)
                .setContentText(body)
                .setUsesChronometer(true)
                .setChronometerCountDown(false)
                .setWhen(if (st.timedStartedAtMs > 0L) st.timedStartedAtMs else System.currentTimeMillis())
                .addAction(0, if (isZh) "停，记下来" else "Stop & Save", stopTimedIntent)
        } else if (st.running) {
            val title = when {
                st.allSetsDone -> if (isZh) "休息中 · 都练完了" else "Resting · All sets done"
                exTitle.isNotBlank() && badge.isNotEmpty() ->
                    if (isZh) "$exTitle · 下一组$badge" else "$exTitle · Next $badge"
                exTitle.isNotBlank() ->
                    if (isZh) "组间休息 · $exTitle" else "Rest · $exTitle"
                else -> if (isZh) "组间休息" else "Rest Timer"
            }
            val body = when {
                st.allSetsDone -> if (isZh) "都练完了，点右上角保存" else "All sets done, tap Save"
                targetLine.isNotEmpty() -> targetLine
                else -> if (isZh) "倒计时进行中" else "Rest countdown"
            }
            val add15Intent = PendingIntent.getService(
                this, 2,
                Intent(this, RestTimerService::class.java).setAction(ACTION_ADJUST).putExtra(EXTRA_DELTA, 15),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val skipIntent = PendingIntent.getService(
                this, 1,
                Intent(this, RestTimerService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder
                .setContentTitle(title)
                .setContentText(body)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(st.endAtMs)
                .addAction(0, "+15s", add15Intent)
                .addAction(0, if (isZh) "跳过" else "Skip", skipIntent)
        } else {
            // IN_SET 状态：通知不消失，显示「第 N 组进行中」+ 正计时 + 「完成这组」
            val title = when {
                st.allSetsDone -> if (isZh) "都练完了" else "All Sets Done"
                badge.isNotEmpty() && exTitle.isNotBlank() ->
                    if (isZh) "${badge}进行中 · $exTitle" else "$badge in progress · $exTitle"
                badge.isNotEmpty() ->
                    if (isZh) "${badge}进行中" else "$badge in progress"
                else -> if (isZh) "正在做组" else "Set in progress"
            }
            val body = when {
                st.allSetsDone -> if (isZh) "回到 App 点击保存" else "Open app to save"
                targetLine.isNotEmpty() -> targetLine
                else -> exTitle
            }
            builder
                .setContentTitle(title)
                .setContentText(body)
                .setUsesChronometer(true)
                .setChronometerCountDown(false)
                .setWhen(if (st.inSetSinceMs > 0L) st.inSetSinceMs else System.currentTimeMillis())

            if (!st.allSetsDone) {
                val completeIntent = PendingIntent.getService(
                    this, 3,
                    Intent(this, RestTimerService::class.java).setAction(ACTION_COMPLETE_SET),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, if (isZh) "完成这组" else "Complete Set", completeIntent)
            }
        }
        return builder.build()
    }

    override fun onDestroy() {
        tickJob?.cancel()
        inactivityJob?.cancel()
        releaseWakeLock()
        if (::alertPlayer.isInitialized) {
            alertPlayer.release()
        }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ONGOING = "xt_rest_ongoing"
        const val NOTIF_ONGOING_ID = 4101
        private const val INACTIVITY_TIMEOUT_MS = 2 * 60 * 60 * 1000L // 2 小时自动结束

        const val ACTION_START = "com.kaigreen.xtraining.REST_START"
        const val ACTION_ADJUST = "com.kaigreen.xtraining.REST_ADJUST"
        const val ACTION_UPDATE_NEXT = "com.kaigreen.xtraining.REST_UPDATE_NEXT"
        const val ACTION_REFRESH = "com.kaigreen.xtraining.REST_REFRESH"
        const val ACTION_STOP = "com.kaigreen.xtraining.REST_STOP"
        const val ACTION_COMPLETE_SET = "com.kaigreen.xtraining.REST_COMPLETE_SET"
        const val ACTION_START_TIMED = "com.kaigreen.xtraining.TIMED_START"
        const val ACTION_STOP_TIMED_SET = "com.kaigreen.xtraining.TIMED_STOP_SAVE"
        const val ACTION_END_SESSION = "com.kaigreen.xtraining.REST_END_SESSION"

        const val EXTRA_SECONDS = "seconds"
        const val EXTRA_TIMED_STARTED_MS = "timed_started_ms"
        const val EXTRA_EXERCISE = "exercise"
        const val EXTRA_DELTA = "delta"
        const val EXTRA_FROM_TRIGGER = "from_trigger"
        const val EXTRA_NEXT_EX_ID = "next_ex_id"
        const val EXTRA_NEXT_SET_ID = "next_set_id"
        const val EXTRA_NEXT_EX = "next_ex"
        const val EXTRA_DISPLAY_EX = "display_ex"
        const val EXTRA_NEXT_LABEL = "next_label"
        const val EXTRA_NEXT_INDEX = "next_index"
        const val EXTRA_NEXT_TOTAL = "next_total"
        const val EXTRA_NEXT_WEIGHT = "next_weight"
        const val EXTRA_NEXT_WEIGHT_KG = "next_weight_kg"
        const val EXTRA_NEXT_REPS = "next_reps"
        const val EXTRA_ALL_DONE = "all_done"
        const val EXTRA_PENDING_SET_ID = "pending_set_id"

        private val _state = MutableStateFlow(RestTimerState())
        val state: StateFlow<RestTimerState> = _state.asStateFlow()

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val ongoing = NotificationChannel(
                CHANNEL_ONGOING,
                "组间休息与进行中通知",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(ongoing)
        }

        fun start(
            context: Context,
            seconds: Int,
            exerciseName: String = "",
            fromTrigger: Boolean = false,
            nextInfo: EntryFlowLogic.NextRestInfo = EntryFlowLogic.NextRestInfo(displayExercise = exerciseName),
            pendingUncheckedSetId: String? = null
        ) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SECONDS, seconds)
                putExtra(EXTRA_EXERCISE, exerciseName)
                putExtra(EXTRA_FROM_TRIGGER, fromTrigger)
                putNextExtras(nextInfo, pendingUncheckedSetId)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure {
                    val endMs = System.currentTimeMillis() + seconds * 1000L
                    _state.value = RestTimerState(
                        running = true,
                        totalSec = seconds,
                        remainingSec = seconds,
                        exerciseName = exerciseName,
                        endAtMs = endMs,
                        fromTrigger = fromTrigger,
                        nextExerciseId = nextInfo.nextExerciseId,
                        nextSetId = nextInfo.nextSetId,
                        nextExercise = nextInfo.nextExercise,
                        displayExercise = nextInfo.displayExercise.ifBlank { exerciseName },
                        nextSetLabel = nextInfo.nextSetLabel,
                        nextIndex = nextInfo.nextIndex,
                        nextTotal = nextInfo.nextTotal,
                        nextWeight = nextInfo.nextWeight,
                        nextWeightKg = nextInfo.nextWeightKg,
                        nextReps = nextInfo.nextReps,
                        allSetsDone = nextInfo.allSetsDone,
                        pendingUncheckedSetId = pendingUncheckedSetId
                    )
                }
        }

        /** 休息或进行中修改了训练内容时同步更新下一组信息（不动倒计时 endAtMs） */
        fun updateNext(
            context: Context,
            nextInfo: EntryFlowLogic.NextRestInfo,
            pendingUncheckedSetId: String? = null
        ) {
            val cur = _state.value
            if (!cur.active || !cur.fromTrigger) return
            val nextState = cur.copy(
                nextExerciseId = nextInfo.nextExerciseId,
                nextSetId = nextInfo.nextSetId,
                nextExercise = nextInfo.nextExercise,
                displayExercise = nextInfo.displayExercise.ifBlank { nextInfo.nextExercise ?: cur.exerciseName },
                nextSetLabel = nextInfo.nextSetLabel,
                nextIndex = nextInfo.nextIndex,
                nextTotal = nextInfo.nextTotal,
                nextWeight = nextInfo.nextWeight,
                nextWeightKg = nextInfo.nextWeightKg,
                nextReps = nextInfo.nextReps,
                allSetsDone = nextInfo.allSetsDone,
                pendingUncheckedSetId = pendingUncheckedSetId
            )
            if (nextState == cur) return
            _state.value = nextState
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_UPDATE_NEXT
                putNextExtras(nextInfo, pendingUncheckedSetId)
            }
            runCatching { context.startService(intent) }
        }

        /** 关闭正在编辑的旧训练后调用：倒计时继续走完，但不再指向那条训练里的「下一组」 */
        fun detachFromWorkout(context: Context) {
            val cur = _state.value
            if (!cur.active || !cur.fromTrigger) return
            if (!cur.running) {
                endWorkoutSession(context)
                return
            }
            _state.value = RestTimerState(
                running = true,
                totalSec = cur.totalSec,
                remainingSec = cur.remainingSec,
                exerciseName = cur.exerciseName,
                displayExercise = cur.exerciseName,
                endAtMs = cur.endAtMs
            )
            val intent = Intent(context, RestTimerService::class.java).apply { action = ACTION_REFRESH }
            runCatching { context.startService(intent) }
        }

        fun adjust(context: Context, deltaSec: Int) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_ADJUST
                putExtra(EXTRA_DELTA, deltaSec)
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val cur = _state.value
            if (cur.fromTrigger && !cur.allSetsDone) {
                _state.value = cur.copy(running = false, inSet = true, inSetSinceMs = System.currentTimeMillis(), remainingSec = 0)
            } else {
                _state.value = RestTimerState()
            }
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun startTimedSet(
            context: Context,
            exerciseName: String,
            targetSec: Int,
            startedAtMs: Long = System.currentTimeMillis()
        ) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_START_TIMED
                putExtra(EXTRA_EXERCISE, exerciseName)
                putExtra(EXTRA_SECONDS, targetSec)
                putExtra(EXTRA_TIMED_STARTED_MS, startedAtMs)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure {
                    _state.value = RestTimerState(
                        timedRunning = true,
                        timedStartedAtMs = startedAtMs,
                        timedTargetSec = targetSec,
                        timedExerciseName = exerciseName,
                        exerciseName = exerciseName,
                        displayExercise = exerciseName,
                        fromTrigger = true
                    )
                }
        }

        /** 保存训练或清空草稿时调用：彻底关闭前台服务并移除常驻通知 */
        fun endWorkoutSession(context: Context) {
            _state.value = RestTimerState()
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_END_SESSION
            }
            runCatching { context.startService(intent) }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            runCatching { nm?.cancel(NOTIF_ONGOING_ID) }
        }

        /** 单测专用状态重置/注入 */
        internal fun setStateForTest(state: RestTimerState) {
            _state.value = state
        }

        private fun Intent.putNextExtras(
            nextInfo: EntryFlowLogic.NextRestInfo,
            pendingUncheckedSetId: String?
        ) {
            putExtra(EXTRA_NEXT_EX_ID, nextInfo.nextExerciseId)
            putExtra(EXTRA_NEXT_SET_ID, nextInfo.nextSetId)
            putExtra(EXTRA_NEXT_EX, nextInfo.nextExercise)
            putExtra(EXTRA_DISPLAY_EX, nextInfo.displayExercise)
            putExtra(EXTRA_NEXT_LABEL, nextInfo.nextSetLabel)
            putExtra(EXTRA_NEXT_INDEX, nextInfo.nextIndex ?: -1)
            putExtra(EXTRA_NEXT_TOTAL, nextInfo.nextTotal ?: -1)
            putExtra(EXTRA_NEXT_WEIGHT, nextInfo.nextWeight)
            putExtra(EXTRA_NEXT_WEIGHT_KG, nextInfo.nextWeightKg)
            putExtra(EXTRA_NEXT_REPS, nextInfo.nextReps ?: -1)
            putExtra(EXTRA_ALL_DONE, nextInfo.allSetsDone)
            putExtra(EXTRA_PENDING_SET_ID, pendingUncheckedSetId)
        }
    }
}
