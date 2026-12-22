package com.kaigreen.xtraining.data

import com.kaigreen.xtraining.model.DataVocab
import com.kaigreen.xtraining.model.DeltaCalc
import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.Parts
import com.kaigreen.xtraining.model.SetRow
import com.kaigreen.xtraining.model.Trend
import com.kaigreen.xtraining.model.WU
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 正在进行的计时动作状态（持久化到 entryDraft.json，不进 iOS 互导备份）：
 * - 同时存墙上时间 startedWallMs 与单调时钟 startedElapsedMs：
 *   1. 正常锁屏/切后台/改系统时间：若单调时钟未倒退且差值与墙上时间相符或系统时间被篡改，优先用单调时钟
 *   2. 手机重启过导致 elapsedRealtime 重置（nowElapsedMs < startedElapsedMs）：回退用墙上时间
 *   3. 任何负数一律按 0 处理
 */
@Serializable
data class ActiveTimedRun(
    val exId: String,
    val setId: String,
    val exerciseName: String = "",
    val startedWallMs: Long,
    val startedElapsedMs: Long,
    val targetSec: Int = 60
) {
    fun elapsedSeconds(
        nowWallMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = android.os.SystemClock.elapsedRealtime()
    ): Int {
        val elapsedMs = if (startedElapsedMs > 0L && nowElapsedMs >= startedElapsedMs) {
            nowElapsedMs - startedElapsedMs
        } else {
            nowWallMs - startedWallMs
        }
        return max(0L, elapsedMs / 1000L).toInt()
    }
}

/**
 * 计时类力量动作（平板支撑、靠墙静蹲、悬挂等）：
 * - 秒数直接存在 SetRow.r 中，不加新字段，和 iOS 备份完全互通；min 仍只给有氧用
 * - 自动识别规则 1:1 对齐 iOS TimedExercise.swift；用户通过「…」→「按时间记」改过的优先，存 xt.timedMap
 */
object TimedExercise {
    private val excludedKeywords = listOf(
        "举腿", "leg raise", "knee raise", "划船", "row", "俯卧撑", "push-up", "pushup"
    )
    private val timedKeywords = listOf(
        "平板支撑", "侧平板", "靠墙静蹲", "靠墙蹲", "悬挂", "死虫静止", "空心支撑",
        "plank", "wall sit", "dead hang", "hollow hold", "l-sit"
    )

    fun isTimed(
        name: String,
        customMap: Map<String, Boolean> = emptyMap(),
        customPartMap: Map<String, String> = emptyMap()
    ): Boolean {
        customMap[name]?.let { return it }
        if (Parts.of(name, customPartMap) == "有氧") return false
        val lower = name.lowercase(Locale.US)
        if (excludedKeywords.any { lower.contains(it) }) return false
        return timedKeywords.any { lower.contains(it) }
    }

    /** 65 -> "1:05"，负数按 "0:00" */
    fun text(sec: Double): String {
        val s = max(0, sec.roundToInt())
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }

    fun text(sec: Int): String = text(sec.toDouble())

    /** 取一组的秒数（存在 r 中） */
    fun seconds(set: SetRow): Double = SetRow.total(set.r) ?: 0.0

    /** 取一组列表里最长的秒数（跳过热身组 W；若全是热身组则取所有组最大） */
    fun bestSeconds(sets: List<SetRow>): Double {
        val nonWarmup = sets.filter { it.normalizedTag != "W" }.map { seconds(it) }.maxOrNull()
        if (nonWarmup != null && nonWarmup > 0.0) return nonWarmup
        return sets.map { seconds(it) }.maxOrNull() ?: 0.0
    }

    /** 列表/历史单组显示：无负重「1:05」，负重「20kg · 1:05」 */
    fun setLabel(set: SetRow, inLb: Boolean = false): String {
        val sec = seconds(set)
        val wDisp = WU.displayStringFromStoredKg(set.w, inLb)
        val unit = if (inLb) "lb" else "kg"
        if (sec <= 0.0) {
            return if (wDisp.isEmpty()) "—" else "$wDisp$unit"
        }
        val dur = text(sec)
        return if (wDisp.isEmpty()) dur else "$wDisp$unit · $dur"
    }

    /** 动作级组摘要行：「1:00 · 0:55」（绝不写成「× 60」） */
    fun setsLine(sets: List<SetRow>, inLb: Boolean = false): String =
        sets.filter { seconds(it) > 0.0 || it.w.trim().isNotEmpty() }
            .joinToString(" · ") { setLabel(it, inLb) }

    /** 休息条 / 通知 / 语音文案：「60 秒」或「20 kg · 60 秒」（英文 "60 s" / "20 kg · 60 s"） */
    fun restDisplay(seconds: Int, weightDisplay: String?, isChinese: Boolean): String {
        val dur = if (isChinese) "$seconds 秒" else "$seconds s"
        val w = weightDisplay?.trim().orEmpty()
        return if (w.isNotEmpty()) "$w · $dur" else dur
    }

    /** 单组差值文本（如 "+5 秒" / "−5 秒" / "="） */
    fun setDelta(current: SetRow, previous: SetRow?, isChinese: Boolean): Pair<String, Trend>? {
        if (current.normalizedTag != null || previous == null || previous.normalizedTag != null) return null
        val cur = seconds(current)
        val prev = seconds(previous)
        if (cur <= 0.0 || prev <= 0.0) return null
        val diff = (cur - prev).roundToInt()
        return when {
            diff > 0 -> (if (isChinese) "+$diff 秒" else "+${diff}s") to Trend.UP
            diff < 0 -> (if (isChinese) "${DeltaCalc.MINUS}${abs(diff)} 秒" else "${DeltaCalc.MINUS}${abs(diff)}s") to Trend.DOWN
            else -> "=" to Trend.SAME
        }
    }

    data class TimedDeltaDisplay(
        val text: String,
        val trend: Trend,
        val isPR: Boolean
    )

    /** 动作级对比（今日最长 vs 上次最长 / 历史最长）：超过历史最长写 PR，否则 "+5 秒" / "−5 秒" */
    fun deltaDisplay(
        today: List<SetRow>,
        previous: List<SetRow>?,
        allTimeBestSecondsBeforeToday: Double?,
        isChinese: Boolean
    ): TimedDeltaDisplay? {
        val cur = bestSeconds(today)
        if (cur <= 0.0) return null
        if (allTimeBestSecondsBeforeToday != null && allTimeBestSecondsBeforeToday > 0.0 && cur > allTimeBestSecondsBeforeToday + 0.5) {
            return TimedDeltaDisplay("PR", Trend.UP, isPR = true)
        }
        if (previous == null) return null
        val prev = bestSeconds(previous)
        if (prev <= 0.0) return null
        val diff = (cur - prev).roundToInt()
        return when {
            diff > 0 -> TimedDeltaDisplay(if (isChinese) "+$diff 秒" else "+${diff}s", Trend.UP, isPR = false)
            diff < 0 -> TimedDeltaDisplay(if (isChinese) "${DeltaCalc.MINUS}${abs(diff)} 秒" else "${DeltaCalc.MINUS}${abs(diff)}s", Trend.DOWN, isPR = false)
            else -> null
        }
    }

    /** 计时动作目标秒数顺序：本组已填 → 上次同一组 → 这次的上一组 → 60 秒 */
    fun resolvedTargetSeconds(at: Int, inSets: List<SetRow>, prevSet: SetRow?): Int {
        if (at in inSets.indices) {
            val cur = seconds(inSets[at]).roundToInt()
            if (cur > 0) return cur
        }
        if (prevSet != null) {
            val pv = seconds(prevSet).roundToInt()
            if (pv > 0) return pv
        }
        if (at > 0) {
            val upper = minOf(at, inSets.size)
            for (i in (upper - 1) downTo 0) {
                val prevCur = seconds(inSets[i]).roundToInt()
                if (prevCur > 0) return prevCur
            }
        }
        return 60
    }

    /** 未打勾的计时组：只有用户在本次记录中亲手输入过有效秒数才显示打勾按钮，其余（含预填秒数）一律显示播放按钮 */
    fun showsCheckInsteadOfPlay(set: SetRow, isRunning: Boolean, typedTimedSetIds: Set<String>): Boolean =
        !set.isDone && !isRunning && set.localId in typedTimedSetIds && seconds(set) > 0.0

    /** 通用动作组摘要格式化（力量 / 计时 / 有氧统一口径，避免任何地方把计时写成「60 次」） */
    fun exerciseSetsLine(
        exercise: Exercise,
        inLb: Boolean,
        isChinese: Boolean,
        customPartMap: Map<String, String> = emptyMap(),
        timedMap: Map<String, Boolean> = emptyMap()
    ): String {
        if (exercise.isCardio(customPartMap)) {
            val mins = exercise.cardioMinutes.roundToInt()
            return if (isChinese) "$mins 分钟" else "$mins min"
        }
        if (isTimed(exercise.name, timedMap, customPartMap)) {
            return setsLine(exercise.sets, inLb)
        }
        val unit = if (inLb) "lb" else "kg"
        return exercise.sets
            .filter { it.hasContent }
            .joinToString(" · ") { s ->
                val w = WU.displayStringFromStoredKg(s.w, inLb)
                val r = s.r.trim()
                when {
                    w.isNotEmpty() && r.isNotEmpty() -> "$w$unit × $r"
                    w.isNotEmpty() -> "$w$unit"
                    r.isNotEmpty() -> if (isChinese) "$r 次" else "$r reps"
                    else -> "—"
                }
            }
    }

    /** 计算训练真实时长（分钟）：createdAt 是毫秒，endSec 是秒；拿不到或超出 1..300 返回 null，绝不估数 */
    fun workoutMinutes(startMs: Double, endSec: Double): Int? {
        if (startMs <= 0.0 || endSec <= 0.0) return null
        val m = ((endSec - startMs / 1000.0) / 60.0).roundToInt()
        return if (m in 1..300) m else null
    }
}
