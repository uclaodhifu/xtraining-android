package com.kaigreen.xtraining.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * 本地日期工具，严格对齐 iOS Day.fmt ("yyyy-MM-dd", 公历本地时区)
 */
object Day {
    private val fmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    val today: String
        get() = LocalDate.now().format(fmt)

    fun format(date: LocalDate): String = date.format(fmt)

    fun parse(s: String): LocalDate? = runCatching { LocalDate.parse(s.trim(), fmt) }.getOrNull()

    /** 返回 b - a 的天数差；任一无法解析返回 0 */
    fun between(a: String, b: String): Int {
        val da = parse(a) ?: return 0
        val db = parse(b) ?: return 0
        return ChronoUnit.DAYS.between(da, db).toInt()
    }

    fun add(day: String, offsetDays: Int): String {
        val d = parse(day) ?: LocalDate.now()
        return d.plusDays(offsetDays.toLong()).format(fmt)
    }

    /** ISO-8601 周一日期 */
    fun weekStart(day: String = today): String {
        val d = parse(day) ?: LocalDate.now()
        return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).format(fmt)
    }

    fun monthPrefix(day: String = today): String = day.take(7)

    fun shortLabel(day: String, isChinese: Boolean): String {
        val d = parse(day) ?: return day
        return if (isChinese) "${d.monthValue}月${d.dayOfMonth}日" else "${d.monthValue}/${d.dayOfMonth}"
    }
}

/**
 * 7 部位定义与自动归类引擎（存储层永远保留中文规范 Key）
 */
object Parts {
    val all: List<String> = listOf("胸", "肩", "背", "腿", "手臂", "腹肌", "有氧")
    val strength: List<String> = listOf("胸", "肩", "背", "腿", "手臂", "腹肌")

    val library: Map<String, List<String>> = mapOf(
        "胸" to listOf("卧推", "上斜卧推", "哑铃卧推", "蝴蝶机夹胸", "双杠臂屈伸"),
        "肩" to listOf("推举", "哑铃推举", "侧平举", "面拉", "反向飞鸟"),
        "背" to listOf("引体向上", "高位下拉", "杠铃划船", "坐姿划船", "硬拉"),
        "腿" to listOf("深蹲", "腿举", "罗马尼亚硬拉", "臀推", "腿弯举", "腿屈伸"),
        "手臂" to listOf("二头弯举", "锤式弯举", "三头下压", "窄距卧推", "过头臂屈伸"),
        "腹肌" to listOf("卷腹", "悬垂举腿", "平板支撑", "健腹轮", "绳索卷腹", "俄罗斯转体"),
        "有氧" to listOf("跑步", "快走", "单车", "椭圆机", "划船机", "跳绳", "爬楼机", "游泳")
    )

    // 关键词匹配顺序严格对齐 iOS，避免“划船机/反向飞鸟”误判
    private val keywordRules: List<Pair<String, List<String>>> = listOf(
        "有氧" to listOf(
            "跑", "单车", "骑行", "椭圆", "爬坡", "爬楼", "游泳", "跳绳", "划船机", "有氧", "快走",
            "run", "jog", "walk", "bike", "cycl", "elliptical", "stair", "swim", "jump rope",
            "cardio", "treadmill", "rowing machine"
        ),
        "腹肌" to listOf(
            "腹", "卷腹", "举腿", "平板支撑", "健腹轮", "俄罗斯转体", "仰卧起坐", "核心",
            "abs", "ab ", "crunch", "plank", "leg raise", "sit-up", "situp", "core", "russian twist"
        ),
        "手臂" to listOf(
            "弯举", "二头", "三头", "臂屈伸", "下压", "手臂", "锤式",
            "curl", "bicep", "tricep", "pushdown", "skullcrusher", "arm", "close-grip", "close grip", "preacher"
        ),
        "肩" to listOf(
            "反向飞鸟", "后束", "肩", "推举", "侧平举", "前平举", "面拉", "耸肩",
            "shoulder", "overhead press", "ohp", "military press", "lateral raise", "front raise",
            "face pull", "rear delt", "reverse fly", "shrug", "arnold"
        ),
        "胸" to listOf(
            "胸", "卧推", "夹胸", "飞鸟", "俯卧撑", "双杠", "蝴蝶机", "平推",
            "chest", "bench", "pec", "fly", "push-up", "pushup", "dip", "crossover", "incline press"
        ),
        "背" to listOf(
            "背", "引体", "下拉", "划船", "硬拉", "山羊挺身", "直臂", "t杠", "大剪刀",
            "back", "pull-up", "pullup", "chin-up", "pulldown", "lat ", "row", "deadlift", "t-bar", "pullover"
        ),
        "腿" to listOf(
            "腿", "蹲", "臀", "箭步", "弓步", "提踵",
            "leg", "squat", "rdl", "romanian", "hip thrust", "glute", "lunge", "calf", "calves", "quad", "hamstring"
        )
    )

    fun of(name: String, customMap: Map<String, String> = emptyMap()): String? {
        customMap[name]?.let { return it }
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase(Locale.US)

        val mappedZh = DataVocab.englishToChineseExercise[lower]
        if (mappedZh != null) {
            for ((part, names) in library) {
                if (mappedZh in names) return part
            }
        }
        for ((part, names) in library) {
            if (trimmed in names) return part
        }
        for ((part, keywords) in keywordRules) {
            if (keywords.any { lower.contains(it) }) return part
        }
        return null
    }

    fun sortParts(parts: Collection<String>): List<String> {
        val unique = parts.distinct()
        val ordered = all.filter { it in unique }
        val extras = unique.filter { it !in all }
        return ordered + extras
    }
}

@Serializable
data class GymRef(
    val id: String = "",
    val name: String = "",
    val city: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0
)

/**
 * 单组记录：内部重量 w 永远存 kg 字符串；次数 r 支持 "10+5" Rest-Pause
 */
@Serializable
data class SetRow(
    val w: String = "",
    val r: String = "",
    val min: String = "",
    val p: List<Int>? = null,
    val inkW: String? = null,
    val inkR: String? = null,
    val done: Boolean? = null,   // 旧数据为 null
    val tag: String? = null,     // "W" 热身 / "D" 递减组 / null
    @Transient val localId: String = UUID.randomUUID().toString()
) {
    val weight: Double get() = w.trim().toDoubleOrNull() ?: 0.0
    val reps: Double get() = total(r) ?: 0.0
    val isRP: Boolean get() = r.contains("+")
    val minutes: Double get() = min.trim().toDoubleOrNull() ?: 0.0
    val isDone: Boolean get() = done == true

    val normalizedTag: String?
        get() {
            val raw = tag?.trim()?.uppercase(Locale.US) ?: return null
            return if (raw == "W" || raw == "D") raw else null
        }

    /** 点组号列循环切换：普通组 → W（热身）→ D（递减组）→ 普通组 */
    fun cycleTag(): SetRow = copy(
        tag = when (normalizedTag) {
            null -> "W"
            "W" -> "D"
            else -> null
        }
    )

    val hasContent: Boolean
        get() = w.trim().isNotEmpty() || r.trim().isNotEmpty() || min.trim().isNotEmpty()

    companion object {
        /** 解析次数（支持 Rest-Pause "10+5" -> 15.0，"10+5+3" -> 18.0） */
        fun total(s: String): Double? {
            val cleaned = s.trim()
            if (cleaned.isEmpty()) return null
            val parts = cleaned.split("+")
                .mapNotNull { it.trim().takeIf { p -> p.isNotEmpty() }?.toDoubleOrNull() }
            return if (parts.isEmpty()) null else parts.sum()
        }

        /** 表格「组」列显示文本：W/D 直接显示标记，普通组按非热身组顺序编号（跳过 W，D 占号） */
        fun displayLabel(at: Int, inSets: List<SetRow>): String {
            if (at !in inSets.indices) return "${at + 1}"
            inSets[at].normalizedTag?.let { return it }
            var num = 0
            for (i in 0..at) {
                if (inSets[i].normalizedTag != "W") num++
            }
            return maxOf(1, num).toString()
        }
    }
}

@Serializable
data class Exercise(
    val name: String = "",
    val sets: List<SetRow> = listOf(SetRow()),
    val inkName: String? = null,
    val setup: String? = null,
    @Transient val localId: String = UUID.randomUUID().toString()
) {
    fun isCardio(customPartMap: Map<String, String> = emptyMap()): Boolean =
        Parts.of(name, customPartMap) == "有氧"

    val isCardio: Boolean get() = isCardio(emptyMap())

    val best: Double get() = sets.maxOfOrNull { it.weight } ?: 0.0

    val isRP: Boolean get() = sets.any { it.isRP }

    val volume: Double get() = sets.sumOf { it.weight * it.reps }

    val cardioMinutes: Double get() = sets.sumOf { it.minutes }
}

/**
 * 训练记录（createdAt 单位毫秒 ms，editedAt 单位秒 s，完全对齐 iOS Backup JSON）
 */
@Serializable
data class Workout(
    val id: String = UUID.randomUUID().toString(),
    val date: String = Day.today,
    val parts: List<String> = emptyList(),
    val title: String = "",
    val exercises: List<Exercise> = emptyList(),
    val note: String = "",
    val mood: Int? = null,
    val createdAt: Double = System.currentTimeMillis().toDouble(),
    val editedAt: Double = 0.0,
    val gym: GymRef? = null
) {
    /** 非有氧动作总组数（有氧不算组数！） */
    fun setCount(customPartMap: Map<String, String> = emptyMap()): Int =
        exercises.filter { !it.isCardio(customPartMap) }.sumOf { it.sets.size }

    val setCount: Int get() = setCount(emptyMap())

    fun cardioMin(customPartMap: Map<String, String> = emptyMap()): Double =
        exercises.filter { it.isCardio(customPartMap) }.sumOf { it.cardioMinutes }

    val cardioMin: Double get() = cardioMin(emptyMap())

    /** 总容量（按内部 kg × reps 计算；自动跳过有氧与计时动作） */
    fun volume(
        customPartMap: Map<String, String> = emptyMap(),
        timedMap: Map<String, Boolean> = emptyMap()
    ): Double = exercises
        .filter { !it.isCardio(customPartMap) && !com.kaigreen.xtraining.data.TimedExercise.isTimed(it.name, timedMap, customPartMap) }
        .flatMap { it.sets }
        .sumOf { it.weight * it.reps }

    val volume: Double
        get() = volume(emptyMap(), emptyMap())

    fun displayTitle(isChinese: Boolean): String {
        if (title.isNotBlank()) return title
        if (parts.isEmpty()) return if (isChinese) "力量训练" else "Strength Workout"
        return DataVocab.partsJoined(parts, " + ", isChinese)
    }

    fun exercisesOf(part: String, customPartMap: Map<String, String> = emptyMap()): List<Exercise> =
        exercises.filter { (Parts.of(it.name, customPartMap) ?: parts.firstOrNull() ?: "") == part }
}

/**
 * 体重记录：永远以 kg 存储与展示，绝不受训练重量 lb 开关影响
 */
@Serializable
data class WeightRow(
    val date: String = Day.today,
    val kg: Double = 0.0
)

@Serializable
data class PrepEx(
    val name: String = "",
    val sets: Int = 4,
    val reps: String = "8-12",
    val note: String = "",
    val rows: List<SetRow>? = null,
    @Transient val localId: String = UUID.randomUUID().toString()
) {
    fun isCardio(customPartMap: Map<String, String> = emptyMap()): Boolean =
        Parts.of(name, customPartMap) == "有氧"

    val isCardio: Boolean get() = isCardio(emptyMap())

    fun setRows(customPartMap: Map<String, String> = emptyMap()): List<SetRow> =
        rows ?: List(maxOf(1, if (isCardio(customPartMap)) 1 else sets)) { SetRow() }
}

/**
 * 分化周期 / 训练计划（支持按星期或按循环，每天可配动作模板；旧 xt.cycle 无 weekly/plans 字段照常兼容）
 */
@Serializable
data class Cycle(
    val on: Boolean = false,
    val steps: List<List<String>> = defaultSteps,
    val start: String = "",
    val weekly: Boolean? = null,           // true：steps 固定 7 天，下标 0 = 周一
    val plans: List<List<PrepEx>>? = null  // 每天的动作模板，下标和 steps 对齐
) {
    val isWeekly: Boolean get() = weekly == true

    /** 计算指定日期是周期的第几天（0-based），支持按星期、start 为空、跨月/跨年与负数取模 */
    fun index(day: String = Day.today): Int {
        val n = steps.size
        if (n <= 0) return 0
        if (isWeekly) return weekdayIndex(day) % n
        val anchor = start.ifBlank { day }
        val k = Day.between(anchor, day) % n
        return (k + n) % n
    }

    fun stepFor(day: String = Day.today): List<String> {
        if (steps.isEmpty()) return emptyList()
        return steps[index(day)]
    }

    fun isRestDay(day: String = Day.today, customPartMap: Map<String, String> = emptyMap()): Boolean {
        if (!on || steps.isEmpty()) return false
        val idx = index(day)
        return effectiveParts(idx, customPartMap).isEmpty()
    }

    /** 第 i 天的名字：按星期 = 周一，按循环 = 第1天 */
    fun dayLabel(i: Int, isChinese: Boolean): String =
        if (isWeekly) weekdayName(i, isChinese)
        else if (isChinese) "第${i + 1}天" else "Day ${i + 1}"

    /** 第 i 天的动作模板（只算有名字的动作） */
    fun plan(at: Int): List<PrepEx> {
        val list = plans ?: return emptyList()
        if (at !in list.indices) return emptyList()
        return list[at].filter { it.name.trim().isNotEmpty() }
    }

    /** 第 i 天实际涉及的部位（合并 steps[i] 与模板动作自动识别的部位，按 Parts.all 顺序去重） */
    fun effectiveParts(at: Int, customPartMap: Map<String, String> = emptyMap()): List<String> {
        if (at !in steps.indices) return emptyList()
        val seen = linkedSetOf<String>()
        for (p in steps[at]) seen.add(p)
        for (ex in plan(at)) {
            Parts.of(ex.name, customPartMap)?.let { seen.add(it) }
        }
        return Parts.all.filter { it in seen }
    }

    /** 列出所有训练/模板日下标：今天按计划的那天排第一，过滤纯休息日（若全空则保留全部） */
    fun orderedSelectableDayIndices(scheduledToday: Int): List<Int> {
        if (steps.isEmpty()) return emptyList()
        val nonRest = steps.indices.filter { steps[it].isNotEmpty() || plan(it).isNotEmpty() }
        val ordered = (if (nonRest.isEmpty()) steps.indices.toList() else nonRest).toMutableList()
        if (scheduledToday in steps.indices) {
            val pos = ordered.indexOf(scheduledToday)
            if (pos >= 0) ordered.removeAt(pos)
            ordered.add(0, scheduledToday)
        }
        return ordered
    }

    /** 手动选部位时，自动寻找部位相同的模板日（仅在配置了动作模板的日子里匹配）；找不到返回 null */
    fun matchingPlanDayIndex(
        pickedParts: List<String>,
        customPartMap: Map<String, String> = emptyMap()
    ): Int? {
        val target = pickedParts.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (target.isEmpty()) return null
        val candidates = steps.indices.filter { plan(it).isNotEmpty() }
        if (candidates.isEmpty()) return null
        val wantsCardio = "有氧" in target

        fun normalized(parts: List<String>): Set<String> {
            val s = parts.toSet()
            return if (wantsCardio) s else s - "有氧"
        }

        // 1) 与计划该天 steps 完全一致
        candidates.firstOrNull { normalized(steps[it]) == target }?.let { return it }
        // 2) 与该天模板动作推算出的部位完全一致
        candidates.firstOrNull { normalized(effectiveParts(it, customPartMap)) == target }?.let { return it }
        // 3) steps 包含全部所选部位（优先额外部位最少）
        candidates.filter { target.all { t -> t in normalized(steps[it]) } }
            .minByOrNull { normalized(steps[it]).size }
            ?.let { return it }
        // 4) effectiveParts 包含全部所选部位（优先额外部位最少）
        return candidates.filter { target.all { t -> t in normalized(effectiveParts(it, customPartMap)) } }
            .minByOrNull { normalized(effectiveParts(it, customPartMap)).size }
    }

    /** 改天数后把模板补齐/截断，保证和 steps 一样长；若全部为空则 plans 置 null */
    fun normalizePlans(): Cycle {
        val raw = plans ?: emptyList()
        val adjusted = when {
            raw.size < steps.size -> raw + List(steps.size - raw.size) { emptyList() }
            raw.size > steps.size -> raw.take(steps.size)
            else -> raw
        }
        return copy(plans = if (adjusted.all { it.isEmpty() }) null else adjusted)
    }

    companion object {
        val defaultSteps: List<List<String>> = listOf(
            listOf("胸"), listOf("背"), listOf("腿"), emptyList(), listOf("肩", "手臂"), emptyList()
        )

        /** 周一 = 0 … 周日 = 6 */
        fun weekdayIndex(day: String): Int {
            val d = Day.parse(day) ?: LocalDate.now()
            return d.dayOfWeek.value - 1
        }

        fun weekdayName(i: Int, isChinese: Boolean): String {
            val zh = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
            val en = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
            val k = ((i % 7) + 7) % 7
            return if (isChinese) zh[k] else en[k]
        }

        fun startFor(todayIndex: Int, today: String = Day.today): String =
            Day.add(today, -todayIndex)

        fun stepName(step: List<String>, isChinese: Boolean): String =
            if (step.isEmpty()) {
                if (isChinese) "休息日" else "Rest Day"
            } else {
                DataVocab.partsJoined(step, "+", isChinese)
            }

        /** 按模板生成一次训练：动作、组数、模板里填好的重量/次数带进来；部位按动作推算，推不出用这一天的部位 */
        fun workout(
            from: List<PrepEx>,
            parts: List<String>,
            customPartMap: Map<String, String> = emptyMap(),
            date: String = Day.today
        ): Workout {
            val exercises = from
                .filter { it.name.trim().isNotEmpty() }
                .map { x ->
                    val rows = x.setRows(customPartMap)
                    val sets = if (x.isCardio(customPartMap)) {
                        listOf(SetRow(min = rows.firstOrNull()?.min ?: ""))
                    } else {
                        rows.map { SetRow(w = it.w, r = it.r, p = it.p) }
                    }
                    Exercise(name = x.name.trim(), sets = sets)
                }
            val inferred = linkedSetOf<String>()
            for (ex in exercises) {
                Parts.of(ex.name, customPartMap)?.let { inferred.add(it) }
            }
            for (p in parts) inferred.add(p)
            return Workout(
                date = date,
                parts = Parts.all.filter { it in inferred },
                exercises = exercises
            )
        }

        /** 首页 / 开始页模板行右边的小字：4 × 8-12 / 20 分钟 */
        fun planDetail(
            x: PrepEx,
            isChinese: Boolean,
            customPartMap: Map<String, String> = emptyMap()
        ): String {
            val rows = x.setRows(customPartMap)
            if (x.isCardio(customPartMap)) {
                val m = rows.firstOrNull()?.min?.trim().orEmpty()
                if (m.isEmpty()) return if (isChinese) "有氧" else "Cardio"
                return if (isChinese) "$m 分钟" else "$m min"
            }
            val n = rows.size
            val reps = rows.firstOrNull { it.r.isNotBlank() }?.r ?: x.reps
            return if (reps.isBlank()) {
                if (isChinese) "$n 组" else "$n sets"
            } else {
                "$n × $reps"
            }
        }

        data class Preset(
            val zhName: String,
            val enName: String,
            val steps: List<List<String>>
        )

        val presets: List<Preset> = listOf(
            Preset(
                "推拉腿", "Push / Pull / Legs",
                listOf(listOf("胸", "肩", "手臂"), listOf("背", "手臂"), listOf("腿"), emptyList())
            ),
            Preset(
                "五分化", "5-Day Split",
                listOf(listOf("胸"), listOf("背"), listOf("腿"), listOf("肩"), listOf("手臂"), emptyList(), emptyList())
            ),
            Preset(
                "上下肢", "Upper / Lower",
                listOf(listOf("胸", "背", "肩"), listOf("腿"), emptyList(), listOf("胸", "背", "手臂"), listOf("腿"), emptyList())
            ),
            Preset(
                "三分化", "3-Day Split",
                listOf(listOf("胸", "手臂"), listOf("背", "肩"), listOf("腿"), emptyList())
            )
        )
    }
}

@Serializable
data class PlateCfg(
    val pegs: Int = 2,
    val kg: Double = 20.0,
    val base: Double = 0.0
) {
    /** 总重（内部以 kg 计算与存储）：自重 + 各挂杆片数之和 × 每片重量 */
    fun total(plates: List<Int>): Double = WU.round2HalfUp(base + plates.sumOf { it.coerceAtLeast(0) } * kg)

    fun pegLabels(isChinese: Boolean): List<String> = when (pegs.coerceIn(1, 3)) {
        1 -> listOf(if (isChinese) "片" else "Plate")
        2 -> listOf(if (isChinese) "上" else "Top", if (isChinese) "下" else "Bottom")
        3 -> listOf(if (isChinese) "上" else "Top", if (isChinese) "中" else "Mid", if (isChinese) "下" else "Bottom")
        else -> (1..pegs).map { "$it" }
    }

    companion object {
        fun formatPlates(plates: List<Int>?, pegs: Int): String {
            val count = pegs.coerceIn(1, 3)
            val normalized = List(count) { i -> (plates?.getOrNull(i) ?: 0).coerceAtLeast(0) }
            return normalized.joinToString("/")
        }
    }
}

/** 拖动排序动作列表的纯函数（保证不越界且顺序稳定） */
fun <T> List<T>.moveItem(fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex || fromIndex !in indices || toIndex !in indices) return this
    val mutable = toMutableList()
    val item = mutable.removeAt(fromIndex)
    mutable.add(toIndex, item)
    return mutable
}

@Serializable
data class Backup(
    val entries: List<Workout>? = null,
    val weights: List<WeightRow>? = null,
    val ink: Map<String, String>? = null
)

enum class Trend { UP, SAME, DOWN, NONE }

object DeltaCalc {
    const val MINUS: String = "\u2212" // Unicode minus

    fun setDelta(cur: SetRow, prev: SetRow?, inLb: Boolean, isChinese: Boolean): Pair<String, Trend>? {
        if (cur.normalizedTag != null || prev == null || prev.normalizedTag != null) return null
        if (cur.w.trim().isEmpty() && cur.r.trim().isEmpty()) return null
        val w = cur.w.trim().toDoubleOrNull() ?: return null
        val r = SetRow.total(cur.r) ?: return null
        val pw = prev.w.trim().toDoubleOrNull() ?: return null
        val pr = SetRow.total(prev.r) ?: 0.0

        if (abs(w - pw) > 0.001) {
            val unit = if (inLb) "lb" else "kg"
            val dispDiff = WU.round2HalfUp(WU.display(w, inLb) - WU.display(pw, inLb))
            val mag = if (abs(dispDiff) >= 0.01) WU.fmtNum(abs(dispDiff)) else WU.deltaText(w - pw, inLb)
            val sign = if (w > pw) "+" else MINUS
            return "$sign$mag $unit" to if (w > pw) Trend.UP else Trend.DOWN
        }
        if (abs(r - pr) > 0.001) {
            val diff = WU.fmtNum(abs(r - pr))
            val unitText = if (isChinese) "${diff}次" else "$diff reps"
            val sign = if (r > pr) "+" else MINUS
            return "$sign$unitText" to if (r > pr) Trend.UP else Trend.DOWN
        }
        return null
    }
}
