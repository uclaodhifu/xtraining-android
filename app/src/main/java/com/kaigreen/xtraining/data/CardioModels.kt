package com.kaigreen.xtraining.data

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 有氧运动项目（中文名与 iOS Shared/CardioModels.swift 的 CardioSportKind 1:1 完全一致）
 */
@Serializable
enum class CardioSportKind(
    val id: String,
    val zhName: String,
    val enName: String,
    val defaultGoalMin: Int = 30
) {
    RUN("run", "跑步", "Running", 30),
    WALK("walk", "快走", "Brisk Walk", 30),
    CYCLE("cycle", "单车", "Cycling", 30),
    ELLIPTICAL("elliptical", "椭圆机", "Elliptical", 30),
    ROW("row", "划船机", "Rowing", 20),
    JUMP_ROPE("jumpRope", "跳绳", "Jump Rope", 15),
    STAIR("stair", "爬楼机", "Stair Climber", 20),
    SWIM("swim", "游泳", "Swimming", 30);

    fun title(isChinese: Boolean): String = if (isChinese) zhName else enName

    companion object {
        fun fromId(id: String?): CardioSportKind = entries.firstOrNull { it.id == id } ?: RUN
    }
}

@Serializable
enum class CardioMode {
    FREE,
    GOAL,
    INTERVALS;

    fun label(isChinese: Boolean): String = when (this) {
        FREE -> if (isChinese) "自由" else "Open"
        GOAL -> if (isChinese) "目标" else "Goal"
        INTERVALS -> if (isChinese) "间歇" else "Intervals"
    }
}

@Serializable
data class CardioIntervalConfig(
    val workSec: Int = 60,     // 默认快 1 分钟
    val restSec: Int = 120,    // 默认慢 2 分钟
    val rounds: Int = 6        // 默认 6 轮
) {
    val safeWorkSec: Int get() = workSec.coerceIn(10, 600)
    val safeRestSec: Int get() = restSec.coerceIn(10, 600)
    val safeRounds: Int get() = rounds.coerceIn(1, 30)
    val totalSec: Int get() = (safeWorkSec + safeRestSec) * safeRounds
}

enum class CardioIntervalPhase {
    WORK,
    REST,
    FINISHED
}

data class CardioIntervalStatus(
    val phase: CardioIntervalPhase,
    val currentRound: Int,
    val totalRounds: Int,
    val phaseRemainingSec: Int,
    val phaseProgress: Float,
    val segmentIndex: Int // 每换一段（work->rest 或 rest->work）+1，用于换段震动提示
)

@Serializable
data class CardioSessionState(
    val active: Boolean = false,
    val sessionId: String = "",
    val sport: CardioSportKind = CardioSportKind.RUN,
    val mode: CardioMode = CardioMode.FREE,
    val goalMinutes: Int = 30,
    val interval: CardioIntervalConfig = CardioIntervalConfig(),
    val startedWallMs: Long = 0L,
    val startedElapsedMs: Long = 0L,
    val paused: Boolean = false,
    val pausedAtWallMs: Long = 0L,
    val pausedAtElapsedMs: Long = 0L,
    val pausedAccumulatedMs: Long = 0L,
    val goalReachedNotified: Boolean = false,
    val lastIntervalSegment: Int = 0
)

/**
 * 有氧计时纯函数数学层（可单测）：
 * - 严格扣除暂停时长；锁屏/切后台/杀进程重启后仍精准
 * - 优先使用单调时钟 elapsedRealtime 防改系统时间；重启过手机则安全回退到墙上时间，负数按 0
 * - 自由模式每 5 分钟一圈；目标模式到点提示一次并继续计时；间歇模式自动换段
 */
object CardioMath {
    val GOAL_MINUTE_OPTIONS: List<Int> = listOf(15, 20, 30, 45, 60, 90)
    const val FREE_LAP_SEC: Int = 300

    fun activeElapsedMs(
        state: CardioSessionState,
        nowWallMs: Long,
        nowElapsedMs: Long
    ): Long {
        if (!state.active || state.startedWallMs <= 0L) return 0L
        val useMonotonic = state.startedElapsedMs > 0L && nowElapsedMs >= state.startedElapsedMs
        val totalSpanMs = if (state.paused) {
            if (useMonotonic && state.pausedAtElapsedMs >= state.startedElapsedMs) {
                state.pausedAtElapsedMs - state.startedElapsedMs
            } else {
                state.pausedAtWallMs - state.startedWallMs
            }
        } else {
            if (useMonotonic) {
                nowElapsedMs - state.startedElapsedMs
            } else {
                nowWallMs - state.startedWallMs
            }
        }
        return max(0L, totalSpanMs - state.pausedAccumulatedMs)
    }

    fun activeElapsedSec(
        state: CardioSessionState,
        nowWallMs: Long,
        nowElapsedMs: Long
    ): Int = (activeElapsedMs(state, nowWallMs, nowElapsedMs) / 1000L).toInt().coerceAtLeast(0)

    /** 暂停后再恢复：把本次暂停区间累加进 pausedAccumulatedMs */
    fun pause(state: CardioSessionState, nowWallMs: Long, nowElapsedMs: Long): CardioSessionState {
        if (!state.active || state.paused) return state
        return state.copy(
            paused = true,
            pausedAtWallMs = nowWallMs,
            pausedAtElapsedMs = nowElapsedMs
        )
    }

    fun resume(state: CardioSessionState, nowWallMs: Long, nowElapsedMs: Long): CardioSessionState {
        if (!state.active || !state.paused) return state
        val useMonotonic = state.pausedAtElapsedMs > 0L && nowElapsedMs >= state.pausedAtElapsedMs
        val pauseDur = if (useMonotonic) {
            nowElapsedMs - state.pausedAtElapsedMs
        } else {
            nowWallMs - state.pausedAtWallMs
        }.coerceAtLeast(0L)
        return state.copy(
            paused = false,
            pausedAtWallMs = 0L,
            pausedAtElapsedMs = 0L,
            pausedAccumulatedMs = state.pausedAccumulatedMs + pauseDur
        )
    }

    fun targetTotalSec(state: CardioSessionState): Int? = when (state.mode) {
        CardioMode.FREE -> null
        CardioMode.GOAL -> state.goalMinutes.coerceAtLeast(1) * 60
        CardioMode.INTERVALS -> state.interval.totalSec
    }

    fun hasReachedTarget(state: CardioSessionState, elapsedSec: Int): Boolean {
        val target = targetTotalSec(state) ?: return false
        return elapsedSec >= target
    }

    fun intervalStatus(config: CardioIntervalConfig, elapsedSec: Int): CardioIntervalStatus {
        val work = config.safeWorkSec
        val rest = config.safeRestSec
        val rounds = config.safeRounds
        val cycleSec = work + rest
        val total = cycleSec * rounds
        if (elapsedSec >= total) {
            return CardioIntervalStatus(
                phase = CardioIntervalPhase.FINISHED,
                currentRound = rounds,
                totalRounds = rounds,
                phaseRemainingSec = 0,
                phaseProgress = 1f,
                segmentIndex = rounds * 2
            )
        }
        val roundIdx = (elapsedSec / cycleSec).coerceIn(0, rounds - 1)
        val inCycle = elapsedSec % cycleSec
        return if (inCycle < work) {
            CardioIntervalStatus(
                phase = CardioIntervalPhase.WORK,
                currentRound = roundIdx + 1,
                totalRounds = rounds,
                phaseRemainingSec = work - inCycle,
                phaseProgress = (inCycle.toFloat() / work.toFloat()).coerceIn(0f, 1f),
                segmentIndex = roundIdx * 2
            )
        } else {
            val inRest = inCycle - work
            CardioIntervalStatus(
                phase = CardioIntervalPhase.REST,
                currentRound = roundIdx + 1,
                totalRounds = rounds,
                phaseRemainingSec = rest - inRest,
                phaseProgress = (inRest.toFloat() / rest.toFloat()).coerceIn(0f, 1f),
                segmentIndex = roundIdx * 2 + 1
            )
        }
    }

    /** 圆环进度：自由模式每 5 分钟一圈；目标模式按目标比例；间歇模式按当前段比例 */
    fun ringProgress(state: CardioSessionState, elapsedSec: Int): Float = when (state.mode) {
        CardioMode.FREE -> ((elapsedSec % FREE_LAP_SEC).toFloat() / FREE_LAP_SEC.toFloat()).coerceIn(0f, 1f)
        CardioMode.GOAL -> {
            val target = (state.goalMinutes.coerceAtLeast(1) * 60).toFloat()
            (elapsedSec.toFloat() / target).coerceIn(0f, 1f)
        }
        CardioMode.INTERVALS -> intervalStatus(state.interval, elapsedSec).phaseProgress
    }

    fun formatClock(sec: Int): String {
        val s = sec.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val r = s % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, r)
        else String.format(Locale.US, "%02d:%02d", m, r)
    }

    /** 保存到 SetRow.min 的分钟数（>= 60 秒四舍五入至少 1 分钟；不足 1 分钟用户确认保留时记 1 分钟） */
    fun savedMinutes(elapsedSec: Int): Int = max(1, (elapsedSec / 60.0).roundToInt())

    fun lapNumber(elapsedSec: Int): Int = floor(elapsedSec.coerceAtLeast(0) / FREE_LAP_SEC.toDouble()).toInt() + 1
}
