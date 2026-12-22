package com.kaigreen.xtraining.data

import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.log.EntryFlowLogic
import kotlinx.serialization.Serializable
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

// ---- 1. 首页大卡四态与文案逻辑（1:1 移植 iOS HomeView.swift） ----

enum class HomePhase {
    BEFORE,
    DURING,
    AFTER,
    REST
}

data class DuringHeroContent(
    val tag: String,
    val title: String,
    val subtitle: String?,
    val progress: Float?
)

object HomeHeroLogic {
    /** 首页大卡高度严格锁定 256dp，四种状态不变 */
    const val HERO_HEIGHT_DP: Int = 256

    fun homePhase(
        hasDraft: Boolean,
        trained: Boolean,
        isRestOnly: Boolean,
        done: Boolean
    ): HomePhase = when {
        hasDraft -> HomePhase.DURING
        trained && done -> HomePhase.AFTER
        trained -> HomePhase.DURING
        isRestOnly -> HomePhase.REST
        else -> HomePhase.BEFORE
    }

    /** 只有存在未保存草稿时才收起「这周计划」和「今天还差」并展示「今天的动作」 */
    fun shouldCollapseHomeModules(hasDraft: Boolean): Boolean = hasDraft

    /** 今天是否只做了有氧（无任何力量/计时组） */
    fun isCardioOnlyToday(
        todays: List<Workout>,
        customPartMap: Map<String, String> = emptyMap()
    ): Boolean {
        if (todays.isEmpty()) return false
        val hasAnyEx = todays.any { it.exercises.isNotEmpty() }
        if (!hasAnyEx) return false
        val hasNonCardio = todays.any { w -> w.exercises.any { !it.isCardio(customPartMap) } }
        val hasCardio = todays.any { w -> w.exercises.any { it.isCardio(customPartMap) } }
        return hasCardio && !hasNonCardio
    }

    fun draftProgress(
        exercises: List<Exercise>,
        customPartMap: Map<String, String> = emptyMap()
    ): Pair<Int, Int> = AutoRest.effectiveProgress(exercises, customPartMap)

    fun duringHeroContent(
        draft: Workout?,
        todays: List<Workout>,
        targetSetsForSaved: Int,
        nowSec: Double = System.currentTimeMillis() / 1000.0,
        customPartMap: Map<String, String> = emptyMap(),
        timedMap: Map<String, Boolean> = emptyMap(),
        previousSets: (String) -> List<SetRow>? = { null },
        isLbFor: (String) -> Boolean = { false },
        isChinese: Boolean = true
    ): DuringHeroContent {
        // 1. 有草稿（正在练）
        if (draft != null) {
            val mins = TimedExercise.workoutMinutes(draft.createdAt, nowSec)
            val tag = if (mins != null) {
                if (isChinese) "正在练 · $mins 分钟" else "Training · $mins min"
            } else {
                if (isChinese) "正在练" else "Training"
            }
            val (done, total) = AutoRest.effectiveProgress(draft.exercises, customPartMap)
            val remaining = max(0, total - done)
            val partStr = draft.parts.filter { it != "有氧" }.takeIf { it.isNotEmpty() }
                ?.let { DataVocab.partsJoined(it, "、", isChinese) }
                ?: if (isChinese) "训练" else "Workout"
            val title = when {
                total == 0 -> if (isChinese) "正在练$partStr" else partStr
                remaining == 0 -> if (isChinese) "$partStr，都练完了" else "$partStr, all done"
                else -> if (isChinese) "$partStr，还差 $remaining 组" else "$partStr · $remaining sets left"
            }
            val nextInfo = EntryFlowLogic.nextRestInfo(
                exercises = draft.exercises,
                justDoneExId = null,
                customPartMap = customPartMap,
                historyPrevSets = previousSets,
                isLbFor = isLbFor,
                timedFormatter = { ex, si, res ->
                    if (!TimedExercise.isTimed(ex.name, timedMap, customPartMap)) null
                    else {
                        val prevSet = ProgressJudge.alignedPrevious(si, ex.sets, previousSets(ex.name))
                        val sec = TimedExercise.resolvedTargetSeconds(si, ex.sets, prevSet)
                        TimedExercise.restDisplay(sec, res.weightDisplay, isChinese)
                    }
                }
            )
            val subtitle = if (!nextInfo.allSetsDone && nextInfo.displayExercise.isNotBlank()) {
                val exName = DataVocab.exerciseDisplayName(nextInfo.displayExercise, isChinese)
                val targetLine = nextInfo.targetLine(isChinese)
                if (targetLine.isNotEmpty()) {
                    if (isChinese) "下一组：$exName $targetLine" else "Next: $exName $targetLine"
                } else {
                    if (isChinese) "下一组：$exName" else "Next: $exName"
                }
            } else if (total > 0 && remaining == 0) {
                if (isChinese) "已完成 $done / $total 组，点继续保存" else "$done / $total sets done"
            } else null

            val progress = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
            return DuringHeroContent(tag = tag, title = title, subtitle = subtitle, progress = progress)
        }

        // 2. 没草稿但今天存过且只有有氧：不写「还差 N 组」，不显示进度条
        if (isCardioOnlyToday(todays, customPartMap)) {
            val mins = todays.sumOf { it.cardioMin(customPartMap) }.roundToInt()
            return DuringHeroContent(
                tag = if (isChinese) "今天练过了" else "Trained Today",
                title = if (isChinese) "有氧" else "Cardio",
                subtitle = if (mins > 0) {
                    if (isChinese) "$mins 分钟" else "$mins min"
                } else null,
                progress = null
            )
        }

        // 3. 没草稿但今天存过力量且还没标记练完：小字写「今天练过了」，绝不编时长
        val allExs = todays.flatMap { it.exercises }
        val (done, _) = AutoRest.effectiveProgress(allExs, customPartMap)
        val parts = todays.flatMap { it.parts }.filter { it != "有氧" }.distinct()
        val partStr = if (parts.isNotEmpty()) DataVocab.partsJoined(parts, "、", isChinese)
        else if (isChinese) "力量训练" else "Strength"
        val left = max(0, targetSetsForSaved - done)
        val subtitle = if (done > 0) {
            if (isChinese) "已练 $done 组" else "$done sets done"
        } else null
        val title = if (left > 0 && targetSetsForSaved > 0) {
            if (isChinese) "$partStr · 已练 $done 组" else "$partStr · $done sets"
        } else partStr
        return DuringHeroContent(
            tag = if (isChinese) "今天练过了" else "Trained Today",
            title = title,
            subtitle = subtitle,
            progress = null
        )
    }

    fun afterHeroSubtitle(
        todays: List<Workout>,
        customPartMap: Map<String, String> = emptyMap(),
        timedMap: Map<String, Boolean> = emptyMap(),
        globalLb: Boolean = false,
        isChinese: Boolean = true
    ): String {
        val allExs = todays.flatMap { it.exercises }
        val (doneSets, _) = AutoRest.effectiveProgress(allExs, customPartMap)
        val volKg = AutoRest.effectiveVolumeKg(
            exercises = allExs,
            customPartMap = customPartMap,
            isTimed = { n -> TimedExercise.isTimed(n, timedMap, customPartMap) }
        )
        val latest = todays.lastOrNull()
        val mins = latest?.let { TimedExercise.workoutMinutes(it.createdAt, it.editedAt) }
        val fmtInt = NumberFormat.getIntegerInstance(Locale.US)
        val unit = if (globalLb) "lb" else "kg"
        val dispVol = if (globalLb) WU.display(volKg, true) else volKg

        return buildList {
            if (doneSets > 0) {
                add(if (isChinese) "$doneSets 组" else "$doneSets sets")
            }
            if (volKg > 0.0) {
                add("${fmtInt.format(dispVol.roundToInt())} $unit")
            }
            if (mins != null) {
                add(if (isChinese) "$mins 分钟" else "$mins min")
            }
            if (isEmpty()) {
                val cardioMins = todays.sumOf { it.cardioMin(customPartMap) }.roundToInt()
                if (cardioMins > 0) add(if (isChinese) "$cardioMins 分钟有氧" else "$cardioMins min cardio")
            }
        }.joinToString(" · ")
    }
}

// ---- 2. 首页模块顺序与隐藏（存 DataStore，老用户升级可见新模块、隐藏的保持隐藏） ----

enum class HomeModule(val raw: String) {
    WEEK("week"),
    TODAY("today"),
    TODO("todo"),
    BODY("body"),
    HABITS("habits"),
    LOG("log");

    fun title(isChinese: Boolean): String = when (this) {
        WEEK -> if (isChinese) "这周计划" else "This Week"
        TODAY -> if (isChinese) "今日训练" else "Today's Training"
        TODO -> if (isChinese) "今天还差" else "Left Today"
        BODY -> if (isChinese) "身体数据" else "Body Stats"
        HABITS -> if (isChinese) "习惯追踪" else "Habits"
        LOG -> if (isChinese) "训练记录" else "Training Log"
    }

    fun note(isChinese: Boolean): String? = when (this) {
        TODAY -> if (isChinese) "今天练过才出现" else "Shows after you train today"
        else -> null
    }

    companion object {
        val defaultOrder: List<HomeModule> = listOf(WEEK, TODAY, TODO, BODY, HABITS, LOG)

        fun fromRaw(raw: String): HomeModule? = entries.firstOrNull { it.raw == raw }
    }
}

object HomeLayout {
    fun order(fromRaw: String): List<HomeModule> {
        val seen = LinkedHashSet<HomeModule>()
        val out = mutableListOf<HomeModule>()
        for (token in fromRaw.split(',')) {
            val m = HomeModule.fromRaw(token.trim()) ?: continue
            if (seen.add(m)) out.add(m)
        }
        // 新版本新增的模块自动补齐，老用户也能看到
        if (out.isEmpty()) return HomeModule.defaultOrder
        for (m in HomeModule.defaultOrder) {
            if (seen.add(m)) out.add(m)
        }
        return out
    }

    fun hidden(fromRaw: String): Set<HomeModule> =
        fromRaw.split(',').mapNotNull { HomeModule.fromRaw(it.trim()) }.toSet()

    fun encode(modules: List<HomeModule>): String = modules.joinToString(",") { it.raw }

    fun encodeHidden(modules: Set<HomeModule>): String =
        HomeModule.defaultOrder.filter { it in modules }.joinToString(",") { it.raw }

    fun visible(orderRaw: String, hiddenRaw: String): List<HomeModule> {
        val h = hidden(hiddenRaw)
        return order(orderRaw).filter { it !in h }
    }
}

// ---- 3. 这周计划（7 格：周一到周日，1:1 移植 iOS HomeWeekPlan） ----

data class HomeWeekPlan(
    val days: List<DayCell>,
    val trainedCount: Int,
    val plannedCount: Int,
    val cycleOn: Boolean
) {
    sealed class CellState {
        data class Trained(val parts: List<String>) : CellState()
        data class TodayUnworked(val plannedParts: List<String>) : CellState()
        data class Planned(val parts: List<String>) : CellState()
        data object Rest : CellState()
        data object Missed : CellState()
    }

    data class DayCell(
        val date: String,
        val weekdayIndex: Int,
        val weekdayLabel: String,
        val state: CellState,
        val shortText: String
    )

    companion object {
        private val zhWeekdays = listOf("一", "二", "三", "四", "五", "六", "日")
        private val enWeekdays = listOf("M", "T", "W", "T", "F", "S", "S")

        fun shortPartText(parts: List<String>, isChinese: Boolean): String {
            val ordered = Parts.all.filter { it in parts }.ifEmpty { parts }
            if (ordered.isEmpty()) return if (isChinese) "练" else "Tr"
            fun abbrev(p: String): String = if (isChinese) {
                when (p) {
                    "胸" -> "胸"; "肩" -> "肩"; "背" -> "背"; "腿" -> "腿"
                    "手臂" -> "臂"; "腹肌" -> "腹"; "有氧" -> "氧"
                    else -> p.take(1)
                }
            } else {
                when (p) {
                    "胸" -> "Ch"; "肩" -> "Sh"; "背" -> "Ba"; "腿" -> "Le"
                    "手臂" -> "Ar"; "腹肌" -> "Ab"; "有氧" -> "Ca"
                    else -> DataVocab.partLabel(p, false).take(2)
                }
            }
            return when (ordered.size) {
                1 -> abbrev(ordered[0])
                2 -> if (isChinese) abbrev(ordered[0]) + abbrev(ordered[1]) else "${abbrev(ordered[0])}+"
                else -> "${abbrev(ordered[0])}+"
            }
        }

        fun build(
            cycle: Cycle,
            workouts: List<Workout>,
            restDays: Set<String> = emptySet(),
            today: String = Day.today,
            customPartMap: Map<String, String> = emptyMap(),
            isChinese: Boolean = true
        ): HomeWeekPlan {
            val mon = Day.weekStart(today)
            val weekDates = (0 until 7).map { Day.add(mon, it) }
            val weekSet = weekDates.toSet()

            val actualPartsByDate = mutableMapOf<String, MutableList<String>>()
            for (w in workouts) {
                if (w.date !in weekSet) continue
                if (w.exercises.isEmpty() && w.parts.isEmpty()) continue
                val merged = actualPartsByDate.getOrPut(w.date) { mutableListOf() }
                val ps = w.parts.ifEmpty { w.exercises.mapNotNull { Parts.of(it.name, customPartMap) } }
                for (p in ps) if (p !in merged) merged.add(p)
            }

            val cycleActive = cycle.on && cycle.steps.isNotEmpty()
            val cells = mutableListOf<DayCell>()
            var trainedCount = 0

            for ((idx, day) in weekDates.withIndex()) {
                val wdLabel = if (isChinese) zhWeekdays[idx] else enWeekdays[idx]
                val actual = actualPartsByDate[day]
                if (actual != null) {
                    trainedCount++
                    cells.add(DayCell(day, idx, wdLabel, CellState.Trained(actual), shortPartText(actual, isChinese)))
                } else if (day in restDays) {
                    cells.add(DayCell(day, idx, wdLabel, CellState.Rest, if (isChinese) "休" else "R"))
                } else if (day == today) {
                    val planned = if (cycleActive) cycle.effectiveParts(cycle.index(day), customPartMap) else emptyList()
                    if (planned.isNotEmpty()) {
                        cells.add(DayCell(day, idx, wdLabel, CellState.TodayUnworked(planned), shortPartText(planned, isChinese)))
                    } else if (cycleActive) {
                        cells.add(DayCell(day, idx, wdLabel, CellState.Rest, if (isChinese) "休" else "R"))
                    } else {
                        cells.add(DayCell(day, idx, wdLabel, CellState.TodayUnworked(emptyList()), if (isChinese) "今" else "T"))
                    }
                } else if (day < today) {
                    val planned = if (cycleActive) cycle.effectiveParts(cycle.index(day), customPartMap) else emptyList()
                    if (cycleActive && planned.isEmpty()) {
                        cells.add(DayCell(day, idx, wdLabel, CellState.Rest, if (isChinese) "休" else "R"))
                    } else {
                        cells.add(DayCell(day, idx, wdLabel, CellState.Missed, "–"))
                    }
                } else {
                    val planned = if (cycleActive) cycle.effectiveParts(cycle.index(day), customPartMap) else emptyList()
                    if (planned.isNotEmpty()) {
                        cells.add(DayCell(day, idx, wdLabel, CellState.Planned(planned), shortPartText(planned, isChinese)))
                    } else if (cycleActive) {
                        cells.add(DayCell(day, idx, wdLabel, CellState.Rest, if (isChinese) "休" else "R"))
                    } else {
                        cells.add(DayCell(day, idx, wdLabel, CellState.Missed, "–"))
                    }
                }
            }

            val plannedCount = if (cycleActive) {
                weekDates.count { d -> cycle.effectiveParts(cycle.index(d), customPartMap).isNotEmpty() }
            } else 0

            return HomeWeekPlan(
                days = cells,
                trainedCount = trainedCount,
                plannedCount = plannedCount,
                cycleOn = cycleActive
            )
        }
    }
}

// ---- 4. 今天还差 / 练后别忘了（1:1 移植 iOS HomeTodo.evaluate） ----

data class HomeTodoItem(
    val id: String,
    val kind: Kind,
    val title: String,
    val detail: String
) {
    sealed class Kind {
        data class SupplementKind(val supplementId: String) : Kind()
        data object Protein : Kind()
        data object Water : Kind()
        data object Steps : Kind()
    }
}

object HomeTodo {
    const val WATER_GOAL_ML: Int = 2000

    data class Output(
        val items: List<HomeTodoItem>,
        val completedCount: Int,
        val totalCount: Int
    ) {
        val allDone: Boolean get() = totalCount > 0 && items.isEmpty()
    }

    private fun defaultSlotMinutes(slot: SupplementSlot): Int = when (slot) {
        SupplementSlot.breakfast -> 7 * 60
        SupplementSlot.lunch -> 12 * 60
        SupplementSlot.dinner -> 18 * 60
        SupplementSlot.preWorkout -> 15 * 60
        SupplementSlot.postWorkout -> 0
        SupplementSlot.bedtime -> 21 * 60
    }

    fun evaluate(
        phase: HomePhase,
        waterMl: Int,
        waterGoalMl: Int = WATER_GOAL_ML,
        proteinG: Double,
        proteinGoalG: Double,
        steps: Long?,
        stepGoal: Int,
        supplements: List<Supplement>,
        intakeLogsToday: List<IntakeLog>,
        nowMinutes: Int,
        hiddenHabits: Set<HabitKind> = emptySet(),
        isChinese: Boolean = true
    ): Output {
        val statusMap = intakeLogsToday.associate { it.supplementId to it.status }
        val dueRegularSupps = mutableListOf<HomeTodoItem>()
        val postWorkoutSupps = mutableListOf<HomeTodoItem>()
        var completedCount = 0
        var totalCount = 0

        for (s in supplements.filter { it.active }) {
            val st = statusMap[s.id]
            if (st == IntakeStatus.taken) {
                completedCount++
                totalCount++
                continue
            }
            if (st == IntakeStatus.skipped) {
                totalCount++
                continue
            }
            val slotLabel = if (isChinese) s.slot.zhLabel else s.slot.enLabel
            val detail = "$slotLabel · ${WU.fmtNum(s.dose)} ${s.perServing}"
            if (s.slot == SupplementSlot.postWorkout) {
                totalCount++
                postWorkoutSupps.add(HomeTodoItem("supp-${s.id}", HomeTodoItem.Kind.SupplementKind(s.id), s.name, detail))
            } else if (nowMinutes >= defaultSlotMinutes(s.slot)) {
                totalCount++
                dueRegularSupps.add(HomeTodoItem("supp-${s.id}", HomeTodoItem.Kind.SupplementKind(s.id), s.name, detail))
            }
        }

        var waterItem: HomeTodoItem? = null
        if (HabitKind.WATER !in hiddenHabits) {
            totalCount++
            if (waterMl >= waterGoalMl) {
                completedCount++
            } else {
                val cupsLeft = max(1, ceil((waterGoalMl - waterMl) / 250.0).toInt())
                val title = if (isChinese) "喝水 $cupsLeft 杯" else "Water · $cupsLeft cups"
                val detail = "$waterMl / $waterGoalMl ml"
                waterItem = HomeTodoItem("water", HomeTodoItem.Kind.Water, title, detail)
            }
        }

        var proteinItem: HomeTodoItem? = null
        if (HabitKind.PROTEIN !in hiddenHabits && proteinGoalG > 0.0) {
            totalCount++
            if (proteinG >= proteinGoalG) {
                completedCount++
            } else {
                val left = max(1, (proteinGoalG - proteinG).roundToInt())
                val title = if (isChinese) "蛋白质差 $left g" else "Protein · ${left}g left"
                val detail = "${proteinG.roundToInt()} / ${proteinGoalG.roundToInt()} g"
                proteinItem = HomeTodoItem("protein", HomeTodoItem.Kind.Protein, title, detail)
            }
        }

        var stepsItem: HomeTodoItem? = null
        if (HabitKind.STEPS !in hiddenHabits && steps != null && stepGoal > 0) {
            totalCount++
            if (steps >= stepGoal) {
                completedCount++
            } else {
                val left = max(1L, stepGoal - steps)
                val fmt = NumberFormat.getIntegerInstance(Locale.US)
                val title = if (isChinese) "步数差 ${fmt.format(left)} 步" else "Steps · ${fmt.format(left)} left"
                val detail = "${fmt.format(steps)} / ${fmt.format(stepGoal)}"
                stepsItem = HomeTodoItem("steps", HomeTodoItem.Kind.Steps, title, detail)
            }
        }

        // 练前练后优先级不同：练后优先练后补剂 + 蛋白质 + 喝水；练前优先到期常规补剂 + 喝水 + 蛋白质 + 步数
        val ordered = mutableListOf<HomeTodoItem>()
        if (phase == HomePhase.AFTER) {
            ordered.addAll(postWorkoutSupps)
            proteinItem?.let { ordered.add(it) }
            waterItem?.let { ordered.add(it) }
            ordered.addAll(dueRegularSupps)
            stepsItem?.let { ordered.add(it) }
        } else {
            ordered.addAll(dueRegularSupps)
            waterItem?.let { ordered.add(it) }
            proteinItem?.let { ordered.add(it) }
            stepsItem?.let { ordered.add(it) }
        }

        return Output(
            items = ordered.take(3),
            completedCount = completedCount,
            totalCount = totalCount
        )
    }
}

// ---- 5. 今日心情（5 档 + 标签，只存本机，不做 HRV 与身体状态参考） ----

@Serializable
enum class MoodLevel(val value: Int) {
    VERY_BAD(1),
    BAD(2),
    NEUTRAL(3),
    GOOD(4),
    GREAT(5);

    fun label(isChinese: Boolean): String = when (this) {
        VERY_BAD -> if (isChinese) "很差" else "Very Low"
        BAD -> if (isChinese) "不太好" else "Low"
        NEUTRAL -> if (isChinese) "一般" else "Okay"
        GOOD -> if (isChinese) "不错" else "Good"
        GREAT -> if (isChinese) "很好" else "Great"
    }

    val colorHex: Long
        get() = when (this) {
            VERY_BAD -> 0xFFFF3B30
            BAD -> 0xFFFF9500
            NEUTRAL -> 0xFF8E8E93
            GOOD -> 0xFF64D26D
            GREAT -> 0xFF30D158
        }
}

enum class MoodTag(val raw: String) {
    TIRED("tired"),
    STRESSED("stressed"),
    SLEPT_WELL("sleptWell"),
    EXCITED("excited"),
    FOCUSED("focused"),
    SORE("sore"),
    CALM("calm"),
    ENERGETIC("energetic");

    fun title(isChinese: Boolean): String = when (this) {
        TIRED -> if (isChinese) "累" else "Tired"
        STRESSED -> if (isChinese) "压力大" else "Stressed"
        SLEPT_WELL -> if (isChinese) "睡得好" else "Slept Well"
        EXCITED -> if (isChinese) "兴奋" else "Excited"
        FOCUSED -> if (isChinese) "专注" else "Focused"
        SORE -> if (isChinese) "酸痛" else "Sore"
        CALM -> if (isChinese) "平静" else "Calm"
        ENERGETIC -> if (isChinese) "精力足" else "Energized"
    }
}

@Serializable
data class MoodEntry(
    val day: String,
    val level: MoodLevel,
    val tags: List<String> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

// ---- 6. 习惯追踪（9 项：无数据来源不显示，不写 0；支持隐藏和排序） ----

enum class HabitKind(val raw: String) {
    STEPS("steps"),
    SLEEP("sleep"),
    WATER("water"),
    ACTIVE_KCAL("activeKcal"),
    EXERCISE_MIN("exerciseMin"),
    RHR("rhr"),
    PROTEIN("protein"),
    VO2_MAX("vo2Max"),
    BEDTIME("bedtime");

    fun title(isChinese: Boolean): String = when (this) {
        STEPS -> if (isChinese) "步数" else "Steps"
        SLEEP -> if (isChinese) "睡眠" else "Sleep"
        WATER -> if (isChinese) "喝水" else "Water"
        ACTIVE_KCAL -> if (isChinese) "活动消耗" else "Active Energy"
        EXERCISE_MIN -> if (isChinese) "锻炼时长" else "Exercise"
        RHR -> if (isChinese) "静息心率" else "Resting HR"
        PROTEIN -> if (isChinese) "蛋白质" else "Protein"
        VO2_MAX -> if (isChinese) "最大摄氧量" else "VO2 Max"
        BEDTIME -> if (isChinese) "入睡时间" else "Bedtime"
    }

    /** 是否属于 Health Connect 可选扩展权限项（仅用户开启时申请） */
    val requiresExtraHcPermission: Boolean
        get() = this == ACTIVE_KCAL || this == EXERCISE_MIN || this == VO2_MAX

    companion object {
        val defaultOrder: List<HabitKind> = entries.toList()
        fun fromRaw(raw: String): HabitKind? = entries.firstOrNull { it.raw == raw }
    }
}

object HabitLayout {
    fun order(raw: String): List<HabitKind> {
        val seen = LinkedHashSet<HabitKind>()
        val out = mutableListOf<HabitKind>()
        for (t in raw.split(',')) {
            val h = HabitKind.fromRaw(t.trim()) ?: continue
            if (seen.add(h)) out.add(h)
        }
        if (out.isEmpty()) return HabitKind.defaultOrder
        for (h in HabitKind.defaultOrder) if (seen.add(h)) out.add(h)
        return out
    }

    fun hidden(raw: String): Set<HabitKind> =
        raw.split(',').mapNotNull { HabitKind.fromRaw(it.trim()) }.toSet()

    fun encode(list: List<HabitKind>): String = list.joinToString(",") { it.raw }
    fun encodeHidden(set: Set<HabitKind>): String = HabitKind.defaultOrder.filter { it in set }.joinToString(",") { it.raw }
}
