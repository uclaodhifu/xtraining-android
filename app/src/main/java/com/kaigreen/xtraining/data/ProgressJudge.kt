package com.kaigreen.xtraining.data

import androidx.compose.ui.graphics.Color
import com.kaigreen.xtraining.model.*
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * 训练进步判定：全 App 统一一把尺子（1:1 移植 iOS ProgressJudge.swift）
 *
 * ① 颜色：比上次多 = 绿，少 = 红，一样 = 灰「=」，按计划减载 = 蓝，不算退步。
 *    热身组 W、递减组 D 变淡，不参与比较；正式组按顺序和上次的正式组对齐。
 * ② 进步：取这个动作最好的一组正式组，力量分 = OverloadEngine.e1(重量, 次数)（次数封顶 15）。
 *    比上次高 0.5% 以上 = 进步；±0.5% 内 = 持平；更低 = 退步。同重量多做次数一定算进步。
 * ③ 下次练多少：次数区间（模板优先，否则按动作类型默认）+ 双进阶 + 连续 3 次退步建议减 10%。
 */
enum class ProgressVerdict {
    UP,
    SAME,
    DOWN,
    DELOAD,
    NONE;

    val trend: Trend
        get() = when (this) {
            UP -> Trend.UP
            SAME -> Trend.SAME
            DOWN -> Trend.DOWN
            DELOAD, NONE -> Trend.NONE
        }

    fun label(isChinese: Boolean): String = when (this) {
        UP -> if (isChinese) "进步" else "Up"
        SAME -> if (isChinese) "持平" else "Same"
        DOWN -> if (isChinese) "退步" else "Down"
        DELOAD -> if (isChinese) "减载" else "Deload"
        NONE -> ""
    }

    fun toOverloadState(): OverloadState = when (this) {
        UP -> OverloadState.DONE
        SAME -> OverloadState.SAME
        DOWN -> OverloadState.MISS
        DELOAD -> OverloadState.DELOAD
        NONE -> OverloadState.NONE
    }
}

object ProgressColors {
    val up = Color(0xFF34C759)
    val down = Color(0xFFFF3B30)
    val deload = Color(0xFF007AFF)
    val sameLight = Color(0xFF6E6E73)
    val sameDark = Color(0xFF98989F)

    fun verdictColor(verdict: ProgressVerdict, isDark: Boolean, fallback: Color): Color = when (verdict) {
        ProgressVerdict.UP -> up
        ProgressVerdict.DOWN -> down
        ProgressVerdict.DELOAD -> deload
        ProgressVerdict.SAME -> if (isDark) sameDark else sameLight
        ProgressVerdict.NONE -> fallback
    }

    fun trendColor(trend: Trend, isDark: Boolean, fallback: Color): Color = when (trend) {
        Trend.UP -> up
        Trend.DOWN -> down
        Trend.SAME -> if (isDark) sameDark else sameLight
        Trend.NONE -> fallback
    }
}

object ProgressJudge {
    /** 力量分差在 ±0.5% 内算持平 */
    const val TOLERANCE: Double = 0.005

    /** 连续退步几次后建议减载 */
    const val DELOAD_AFTER: Int = 3

    // ---- 正式组 ----

    /** 正式组：去掉热身组 W 和递减组 D */
    fun workingSets(sets: List<SetRow>): List<SetRow> =
        sets.filter { it.normalizedTag == null }

    /** 参与比较的正式组：重量、次数都填了 */
    fun scoredSets(sets: List<SetRow>): List<SetRow> =
        workingSets(sets).filter { it.weight > 0.0 && it.reps > 0.0 }

    /** 这一组是第几个正式组（从 0 数）；热身 / 递减组返回 null */
    fun workingIndex(at: Int, inSets: List<SetRow>): Int? {
        if (at !in inSets.indices || inSets[at].normalizedTag != null) return null
        return inSets.subList(0, at).count { it.normalizedTag == null }
    }

    /** 记录页每组的「上次」：正式组按顺序和上次的正式组对齐；热身 / 递减组和上次同标记的组按顺序对齐 */
    fun alignedPrevious(at: Int, inSets: List<SetRow>, previous: List<SetRow>?): SetRow? {
        if (previous == null || at !in inSets.indices) return null
        val tag = inSets[at].normalizedTag
        val k = inSets.subList(0, at).count { it.normalizedTag == tag }
        val same = previous.filter { it.normalizedTag == tag }
        return same.getOrNull(k)
    }

    // ---- 最好一组 + 结论 ----

    data class Best(
        val weight: Double, // kg
        val reps: Double
    ) {
        val score: Double get() = OverloadEngine.e1(weight, reps)
    }

    /** 这个动作最好的一组正式组（力量分最高；一样高取更重的） */
    fun best(sets: List<SetRow>): Best? {
        val ss = scoredSets(sets)
        val top = ss.maxWithOrNull(
            compareBy<SetRow> { OverloadEngine.e1(it.weight, it.reps) }.thenBy { it.weight }
        ) ?: return null
        return Best(weight = top.weight, reps = top.reps)
    }

    /** 统一结论。deloadPlanned = 上次之前已连续 3 次退步（这次是建议的减载） */
    fun verdict(cur: Best?, prev: Best?, deloadPlanned: Boolean = false): ProgressVerdict {
        if (cur == null || prev == null) return ProgressVerdict.NONE
        val raw = when {
            abs(cur.weight - prev.weight) <= 0.001 && abs(cur.reps - prev.reps) > 0.001 ->
                if (cur.reps > prev.reps) ProgressVerdict.UP else ProgressVerdict.DOWN
            cur.score > prev.score * (1.0 + TOLERANCE) -> ProgressVerdict.UP
            cur.score >= prev.score * (1.0 - TOLERANCE) -> ProgressVerdict.SAME
            else -> ProgressVerdict.DOWN
        }
        return if (raw == ProgressVerdict.DOWN && deloadPlanned) ProgressVerdict.DELOAD else raw
    }

    fun verdict(cur: List<SetRow>, prev: List<SetRow>?, deloadPlanned: Boolean = false): ProgressVerdict {
        if (prev == null) return ProgressVerdict.NONE
        return verdict(best(cur), best(prev), deloadPlanned = deloadPlanned)
    }

    fun verdict(cur: Exercise, prev: Exercise?, deloadPlanned: Boolean = false): ProgressVerdict =
        verdict(cur.sets, prev?.sets, deloadPlanned = deloadPlanned)

    /** 按时间顺序（旧 → 新）的每次最好一组 → 每次的结论（第一次是 NONE）。连续 3 次退步后，下一次更低 = DELOAD */
    fun verdicts(bests: List<Best?>): List<ProgressVerdict> {
        val out = mutableListOf<ProgressVerdict>()
        var downStreak = 0
        var lastBest: Best? = null
        for (b in bests) {
            if (b == null) {
                out.add(ProgressVerdict.NONE)
                continue
            }
            val v = verdict(b, lastBest, deloadPlanned = downStreak >= DELOAD_AFTER)
            out.add(v)
            when (v) {
                ProgressVerdict.DOWN -> downStreak += 1
                ProgressVerdict.NONE -> Unit
                else -> downStreak = 0
            }
            lastBest = b
        }
        return out
    }

    /** 只看历史（旧 → 新）末尾连续退步了几次 */
    fun downStreak(bests: List<Best?>): Int {
        var n = 0
        for (v in verdicts(bests).asReversed()) {
            when (v) {
                ProgressVerdict.DOWN -> n += 1
                ProgressVerdict.NONE -> continue
                else -> break
            }
        }
        return n
    }

    /** 历史（旧 → 新，不含这次）是否已经到了该减载的时候 */
    fun deloadDue(history: List<Best?>): Boolean = downStreak(history) >= DELOAD_AFTER

    // ---- 每组的重量 / 次数各自涨跌（记录页每组一行） ----

    /** 一组正式组和上次同一组比：重量、次数各自给出涨跌。热身 / 递减组不比较。 */
    fun setTrends(cur: SetRow, prev: SetRow?): Pair<Trend, Trend> {
        if (cur.normalizedTag != null || prev == null || prev.normalizedTag != null) {
            return Trend.NONE to Trend.NONE
        }
        fun cmp(a: Double?, b: Double?): Trend {
            if (a == null || a <= 0.0 || b == null || b <= 0.0) return Trend.NONE
            return when {
                a > b + 0.001 -> Trend.UP
                a < b - 0.001 -> Trend.DOWN
                else -> Trend.SAME
            }
        }
        return cmp(cur.w.trim().toDoubleOrNull(), prev.w.trim().toDoubleOrNull()) to
            cmp(SetRow.total(cur.r), SetRow.total(prev.r))
    }

    /** 每组小字差值：重量 +2.5 / −5 / =，次数 +1 / −1 / = */
    fun deltaLabel(cur: Double, prev: Double, isWeight: Boolean, inLb: Boolean): String {
        val a = if (isWeight) WU.display(cur, inLb) else cur
        val b = if (isWeight) WU.display(prev, inLb) else prev
        val d = WU.round2HalfUp(a - b)
        if (abs(d) < 0.01) return "="
        return (if (d > 0.0) "+" else DeltaCalc.MINUS) + WU.fmtNum(abs(d))
    }

    // ---- 下次练多少（双进阶） ----

    data class RepRange(val low: Int, val high: Int) {
        val text: String get() = if (low == high) "$low" else "$low–$high"
    }

    /** 解析模板里写的次数：「6-8」「6–8」「8~12」「10」 */
    fun parseRange(s: String?): RepRange? {
        if (s.isNullOrBlank()) return null
        val nums = Regex("\\d+").findAll(s)
            .mapNotNull { it.value.toIntOrNull() }
            .filter { it in 1..99 }
            .toList()
        val a = nums.firstOrNull() ?: return null
        val b = nums.getOrNull(1) ?: a
        return RepRange(low = min(a, b), high = max(a, b))
    }

    enum class ExerciseKind { COMPOUND, ISOLATION, HIGH_REP }

    /** 按动作名粗分：复合 6–10，孤立 10–15，侧平举 / 提踵 / 面拉 12–20 */
    fun kind(ofName: String): ExerciseKind {
        val lower = ofName.lowercase(Locale.US)
        val cn = DataVocab.englishToChineseExercise[lower] ?: ofName
        fun has(keys: List<String>): Boolean = keys.any { cn.contains(it) || lower.contains(it) }
        if (has(listOf("侧平举", "提踵", "面拉", "lateral raise", "calf", "face pull"))) {
            return ExerciseKind.HIGH_REP
        }
        if (has(
                listOf(
                    "深蹲", "硬拉", "卧推", "推举", "划船", "引体", "腿举", "臀推", "双杠", "箭步", "弓步", "下拉", "哈克", "保加利亚",
                    "squat", "deadlift", "bench", "press", "row", "pull-up", "pullup", "chin-up", "dip", "lunge", "pulldown", "hip thrust", "rdl"
                )
            )
        ) {
            return ExerciseKind.COMPOUND
        }
        return ExerciseKind.ISOLATION
    }

    fun defaultRange(forName: String): RepRange = when (kind(forName)) {
        ExerciseKind.COMPOUND -> RepRange(6, 10)
        ExerciseKind.ISOLATION -> RepRange(10, 15)
        ExerciseKind.HIGH_REP -> RepRange(12, 20)
    }

    /** 次数区间：模板里写了优先用模板，没写按动作类型默认 */
    fun repRange(forName: String, template: String?): RepRange =
        parseRange(template) ?: defaultRange(forName)

    /** 模板（训练周期里每天的动作）里这个动作写的次数 */
    fun templateReps(forName: String, cycle: Cycle): String? =
        (cycle.plans ?: emptyList()).flatten()
            .firstOrNull { it.name == forName && parseRange(it.reps) != null }
            ?.reps

    /** 加重一档（显示单位）：杠铃/器械 2.5 kg / 5 lb；哑铃 2 kg / 5 lb */
    fun step(forName: String, inLb: Boolean): Double {
        if (inLb) return 5.0
        val lower = forName.lowercase(Locale.US)
        val cn = DataVocab.englishToChineseExercise[lower] ?: forName
        return if (cn.contains("哑铃") || lower.contains("dumbbell") || lower.contains("db ")) 2.0 else 2.5
    }

    enum class TargetKind { FIRST, ADD_WEIGHT, ADD_REPS, DELOAD }

    data class Target(
        val kind: TargetKind,
        val weight: Double?, // kg；第一次练为 null
        val range: RepRange
    ) {
        /** 卡片上的主文案：「今天 102.5 kg × 6–8」 */
        fun title(unit: String, inLb: Boolean, isChinese: Boolean): String {
            val wKg = weight ?: return if (isChinese) "今天 ${range.text} 次" else "Today ${range.text} reps"
            val w = WU.displayText(wKg, inLb)
            return if (isChinese) "今天 $w $unit × ${range.text}" else "Today $w $unit × ${range.text}"
        }

        /** 下面一行小字：为什么 */
        fun reason(lastWeight: Double?, sets: Int, unit: String, inLb: Boolean, isChinese: Boolean): String = when (kind) {
            TargetKind.FIRST ->
                if (isChinese) "第一次练：选一个能做到 ${range.high} 次、还留 1–2 次余力的重量"
                else "First time: pick a weight you can do for ${range.high} with 1–2 reps left"
            TargetKind.ADD_WEIGHT -> {
                val d = (weight ?: 0.0) - (lastWeight ?: 0.0)
                val dt = WU.deltaText(d, inLb)
                if (isChinese) "上次 $sets 组都做满 ${range.high} 次 → 加 $dt $unit，次数从 ${range.low} 次重新开始"
                else "All $sets sets hit ${range.high} last time → add $dt $unit, restart at ${range.low}"
            }
            TargetKind.ADD_REPS ->
                if (isChinese) "上次没做满 ${range.high} 次 → 同重量，每组争取 +1 次"
                else "Didn't hit ${range.high} last time → same weight, aim for +1 rep each set"
            TargetKind.DELOAD ->
                if (isChinese) "连续 $DELOAD_AFTER 次没涨 → 先减 10% 养一养，下周再冲"
                else "$DELOAD_AFTER sessions without progress → drop 10% to recover, then push again"
        }
    }

    /** 下次目标。history = 以前每次这个动作的组（旧 → 新，不含这次） */
    fun nextTarget(
        history: List<List<SetRow>>,
        range: RepRange,
        name: String,
        inLb: Boolean
    ): Target {
        val last = history.lastOrNull()?.let { scoredSets(it) } ?: emptyList()
        val top = last.maxOfOrNull { it.weight } ?: 0.0
        if (top <= 0.0) {
            return Target(kind = TargetKind.FIRST, weight = null, range = range)
        }
        val inc = step(name, inLb)
        val curDisp = WU.display(top, inLb)
        if (deloadDue(history.map { best(it) })) {
            val d = max(inc, round((curDisp * 0.9) / inc) * inc)
            return Target(kind = TargetKind.DELOAD, weight = WU.toKg(min(d, curDisp), fromLb = inLb), range = range)
        }
        // 最重那个重量的正式组都做满区间上限 → 加重，次数回到下限
        val topSets = last.filter { abs(it.weight - top) <= 0.001 }
        if (topSets.isNotEmpty() && topSets.all { it.reps >= range.high.toDouble() - 0.001 }) {
            val next = round((curDisp + inc) / inc) * inc
            return Target(kind = TargetKind.ADD_WEIGHT, weight = WU.toKg(max(next, curDisp + inc), fromLb = inLb), range = range)
        }
        return Target(kind = TargetKind.ADD_REPS, weight = top, range = range)
    }

    /** 全 App 唯一的新纪录口径：最好一组的重量超过历史最好，并且结论是进步 */
    fun isNewRecord(cur: Best?, prev: Best?, allTimeBestWeight: Double?): Boolean =
        cur != null && allTimeBestWeight != null && cur.weight > allTimeBestWeight + 0.001 &&
            verdict(cur, prev) == ProgressVerdict.UP

    /**
     * 首页今日训练 / 练完小结右侧的涨跌文案（1:1 对齐 iOS TodayTraining.deltaDisplay）：
     * - 破历史最好重量，且力量分也判为进步 → "PR" (UP)；重量更大但次数掉太多仍按结论写，绝不和记录页的「退步」打架
     * - 减重但多做很多次仍算进步 → "↑ 进步"（不误写 "−5 kg"）
     * - 正常加减重量或加减次数 → "+2.5 kg" / "+2 次"
     */
    fun deltaDisplay(
        today: List<SetRow>,
        previous: List<SetRow>?,
        allTimeBestBeforeToday: Double?,
        inLb: Boolean,
        isChinese: Boolean,
        deloadPlanned: Boolean = false
    ): Pair<String, ProgressVerdict>? {
        if (previous.isNullOrEmpty()) return null
        val cur = best(today)
        val prev = best(previous)
        if (isNewRecord(cur, prev, allTimeBestBeforeToday)) {
            return "PR" to ProgressVerdict.UP
        }
        val v = verdict(cur, prev, deloadPlanned)
        if (v == ProgressVerdict.NONE || cur == null || prev == null) return null
        val prefix = when (v) {
            ProgressVerdict.UP -> "↑ "
            ProgressVerdict.SAME -> "= "
            else -> "↓ "
        }
        val verdictText = prefix + v.label(isChinese)
        val dw = cur.weight - prev.weight
        if (abs(dw) > 0.001) {
            if (v == ProgressVerdict.SAME || (dw > 0.0) != (v == ProgressVerdict.UP)) {
                return verdictText to v
            }
            val unit = if (inLb) "lb" else "kg"
            val dispDiff = WU.round2HalfUp(WU.display(cur.weight, inLb) - WU.display(prev.weight, inLb))
            val mag = if (abs(dispDiff) >= 0.01) WU.fmtNum(abs(dispDiff)) else WU.deltaText(dw, inLb)
            val sign = if (dw > 0.0) "+" else DeltaCalc.MINUS
            return "$sign$mag $unit" to v
        }
        val diff = WU.roundHalfUp(cur.reps - prev.reps).toInt()
        if (diff > 0) {
            return (if (isChinese) "+$diff 次" else "+$diff reps") to ProgressVerdict.UP
        }
        if (diff < 0) {
            return (if (isChinese) "${DeltaCalc.MINUS}${abs(diff)} 次" else "${DeltaCalc.MINUS}${abs(diff)} reps") to v
        }
        return null
    }
}
