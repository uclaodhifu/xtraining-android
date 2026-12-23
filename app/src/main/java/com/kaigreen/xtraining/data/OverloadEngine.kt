package com.kaigreen.xtraining.data

import com.kaigreen.xtraining.model.*
import kotlin.math.max
import kotlin.math.min

data class PetalSlice(
    val part: String,
    val improved: Int,
    val total: Int,
    val hasPR: Boolean,
    val trained: Boolean
) {
    val fillRatio: Float
        get() = when {
            !trained -> 0f
            total == 0 -> 0.25f
            else -> (improved.toFloat() / total.toFloat()).coerceIn(0.12f, 1f)
        }
}

data class CheckupItem(
    val titleZh: String,
    val titleEn: String,
    val valueText: String,
    val valueTextEn: String,
    val ok: Boolean,
    val tipZh: String,
    val tipEn: String
)

data class ProgramCheckup(
    val score: Int,
    val sufficientData: Boolean,
    val items: List<CheckupItem>
)

/**
 * 渐进超负荷、六片花瓣进度、训练强度条与 4 周训练体检算法引擎：
 * 所有进步结论与下次目标全部统一转调 ProgressJudge，不再保留两套规则。
 */
object OverloadEngine {
    /** 改良 Epley 公式（次数封顶 15 次） */
    fun e1(w: Double, r: Double): Double =
        if (r <= 1.0) w else w * (1.0 + min(r, 15.0) / 30.0)

    /** 统一转调 ProgressJudge.verdict */
    fun state(cur: OverloadPoint, prev: OverloadPoint?, deloadPlanned: Boolean = false): OverloadState {
        if (prev == null) return OverloadState.NONE
        return ProgressJudge.verdict(
            cur = ProgressJudge.Best(cur.weightKg, cur.reps),
            prev = ProgressJudge.Best(prev.weightKg, prev.reps),
            deloadPlanned = deloadPlanned
        ).toOverloadState()
    }

    /** 按时间顺序（旧 → 新）计算每次的结论（含连续 3 次退步后的蓝色减载） */
    fun states(points: List<OverloadPoint>): List<OverloadState> =
        ProgressJudge.verdicts(points.map { ProgressJudge.Best(it.weightKg, it.reps) })
            .map { it.toOverloadState() }

    /** 抽取某个动作按日聚合的历史最佳点（每日取正式组中 ProgressJudge.best 最高一组，自动跳过热身/递减组） */
    fun pointsForExercise(
        workouts: List<Workout>,
        exerciseName: String,
        customPartMap: Map<String, String> = emptyMap()
    ): List<OverloadPoint> {
        val byDate = linkedMapOf<String, OverloadPoint>()
        val asc = workouts.sortedWith(compareBy<Workout> { it.date }.thenBy { it.createdAt })
        for (w in asc) {
            for (ex in w.exercises) {
                if (ex.name != exerciseName) continue
                val sets = AutoRest.performedSets(ex, w, customPartMap)
                val best = ProgressJudge.best(sets) ?: continue
                val pt = OverloadPoint(
                    date = w.date,
                    weightKg = best.weight,
                    reps = best.reps,
                    e1 = best.score,
                    volume = sets.sumOf { it.weight * it.reps }
                )
                val existing = byDate[w.date]
                if (existing == null || pt.e1 > existing.e1 || (pt.e1 == existing.e1 && pt.weightKg > existing.weightKg)) {
                    byDate[w.date] = pt
                }
            }
        }
        return byDate.values.sortedBy { it.date }
    }

    /** 抽取某个动作每次训练的组列表（旧 → 新），用于 ProgressJudge.nextTarget 双进阶计算 */
    fun historySetsForExercise(
        workouts: List<Workout>,
        exerciseName: String,
        beforeDate: String? = null,
        skipWorkoutId: String? = null,
        customPartMap: Map<String, String> = emptyMap()
    ): List<List<SetRow>> {
        val byDate = linkedMapOf<String, List<SetRow>>()
        val asc = workouts
            .filter { w ->
                w.id != skipWorkoutId && (beforeDate == null || w.date < beforeDate)
            }
            .sortedWith(compareBy<Workout> { it.date }.thenBy { it.createdAt })
        for (w in asc) {
            for (ex in w.exercises) {
                if (ex.name != exerciseName) continue
                val sets = AutoRest.performedSets(ex, w, customPartMap)
                if (ProgressJudge.scoredSets(sets).isEmpty()) continue
                val existing = byDate[w.date]
                val curBest = ProgressJudge.best(sets)
                val oldBest = existing?.let { ProgressJudge.best(it) }
                if (existing == null || (curBest != null && (oldBest == null || curBest.score > oldBest.score))) {
                    byDate[w.date] = sets
                }
            }
        }
        return byDate.values.toList()
    }

    /** 按部位汇总所有非有氧、非计时动作的渐进超负荷摘要（全部走 ProgressJudge） */
    fun summariesForPart(
        workouts: List<Workout>,
        part: String,
        globalLb: Boolean,
        perExerciseUnit: Boolean,
        exerciseUnits: Map<String, String>,
        customPartMap: Map<String, String> = emptyMap(),
        cycle: Cycle = Cycle(),
        exerciseTargets: Map<String, Double> = emptyMap(),
        timedMap: Map<String, Boolean> = emptyMap()
    ): List<ExerciseOverloadSummary> {
        val names = workouts
            .sortedWith(compareByDescending<Workout> { it.date }.thenByDescending { it.createdAt })
            .flatMap { it.exercisesOf(part, customPartMap) }
            .filter {
                !it.isCardio(customPartMap) &&
                    !TimedExercise.isTimed(it.name, timedMap, customPartMap) &&
                    it.name.isNotBlank()
            }
            .map { it.name }
            .distinct()

        return names.mapNotNull { name ->
            val pts = pointsForExercise(workouts, name, customPartMap)
            if (pts.isEmpty()) return@mapNotNull null
            val allStates = states(pts)
            val st = allStates.lastOrNull() ?: OverloadState.NONE
            val bests = pts.map { ProgressJudge.Best(it.weightKg, it.reps) }
            val misses = ProgressJudge.downStreak(bests)
            val inLb = WU.isLbForExercise(name, globalLb, perExerciseUnit, exerciseUnits)
            val historySets = historySetsForExercise(workouts, name, customPartMap = customPartMap)
            val range = ProgressJudge.repRange(name, ProgressJudge.templateReps(name, cycle))
            val computedTarget = ProgressJudge.nextTarget(historySets, range, name, inLb)

            // 用户手动设过目标重量（xt.targets）的动作，仍以用户设的为准
            val manualTargetKg = exerciseTargets[name]
            val effectiveNextKg = manualTargetKg ?: computedTarget.weight ?: pts.last().weightKg
            val effectiveNextReps = when (computedTarget.kind) {
                ProgressJudge.TargetKind.ADD_WEIGHT -> computedTarget.range.low.toDouble()
                ProgressJudge.TargetKind.ADD_REPS -> (pts.last().reps + 1.0).coerceAtMost(computedTarget.range.high.toDouble())
                ProgressJudge.TargetKind.DELOAD -> computedTarget.range.low.toDouble()
                ProgressJudge.TargetKind.FIRST -> computedTarget.range.low.toDouble()
            }
            val gainPct = if (pts.size >= 2 && pts.first().e1 > 0.0) {
                (pts.last().e1 / pts.first().e1 - 1.0) * 100.0
            } else null

            ExerciseOverloadSummary(
                name = name,
                part = part,
                points = pts,
                state = st,
                missStreak = misses,
                addWeightReady = computedTarget.kind == ProgressJudge.TargetKind.ADD_WEIGHT,
                nextTargetKg = effectiveNextKg,
                nextTargetReps = effectiveNextReps,
                gainPct = gainPct,
                target = computedTarget
            )
        }
    }

    /** 本月六片花瓣进度计算（全部走 ProgressJudge，跳过热身/递减组与计时动作） */
    fun monthlyPetals(
        workouts: List<Workout>,
        monthPrefix: String = Day.monthPrefix(),
        customPartMap: Map<String, String> = emptyMap(),
        timedMap: Map<String, Boolean> = emptyMap()
    ): List<PetalSlice> {
        val asc = workouts.sortedWith(compareBy<Workout> { it.date }.thenBy { it.createdAt })
        return Parts.strength.map { part ->
            val prevMap = mutableMapOf<String, ProgressJudge.Best>()
            val allTimeBest = mutableMapOf<String, Double>()
            var improved = 0
            var total = 0
            var hasPR = false
            var trained = false

            for (w in asc) {
                val exs = w.exercisesOf(part, customPartMap).filter {
                    !it.isCardio(customPartMap) && !TimedExercise.isTimed(it.name, timedMap, customPartMap)
                }
                if (exs.isEmpty()) continue
                val inMonth = w.date.startsWith(monthPrefix)
                if (inMonth) trained = true
                for (ex in exs) {
                    val cur = ProgressJudge.best(AutoRest.performedSets(ex, w, customPartMap)) ?: continue
                    val prev = prevMap[ex.name]
                    val oldBest = allTimeBest[ex.name]
                    if (inMonth && prev != null) {
                        total++
                        if (ProgressJudge.verdict(cur, prev) == ProgressVerdict.UP) {
                            improved++
                        }
                        if (ProgressJudge.isNewRecord(cur, prev, oldBest)) {
                            hasPR = true
                        }
                    }
                    prevMap[ex.name] = cur
                    if (oldBest == null || cur.weight > oldBest) allTimeBest[ex.name] = cur.weight
                }
            }
            PetalSlice(part, improved, total, hasPR, trained)
        }
    }

    /** 训练强度条评分（0.08..0.96） */
    fun intensityScore(workout: Workout, allWorkouts: List<Workout>, customPartMap: Map<String, String> = emptyMap()): Float {
        val sets = AutoRest.doneSetCount(workout, customPartMap)
        if (sets <= 0) {
            val mins = workout.cardioMin(customPartMap)
            return (mins / 50.0).coerceIn(0.20, 0.95).toFloat()
        }
        val strengthHist = allWorkouts.filter { AutoRest.doneSetCount(it, customPartMap) > 0 }
        val avgSets = strengthHist.takeIf { it.isNotEmpty() }?.map { AutoRest.doneSetCount(it, customPartMap).toDouble() }?.average() ?: 12.0
        val avgVol = strengthHist.map { AutoRest.doneVolumeKg(it, customPartMap) }.filter { it > 0 }
            .takeIf { it.isNotEmpty() }?.average() ?: 3000.0
        val volume = AutoRest.doneVolumeKg(workout, customPartMap)
        val setRatio = sets / max(1.0, avgSets)
        val volRatio = if (volume > 0) volume / max(1.0, avgVol) else setRatio
        val blended = setRatio * 0.45 + volRatio * 0.55
        val mapped = 0.06 + blended.coerceIn(0.2, 1.85) * 0.48
        return mapped.coerceIn(0.08, 0.96).toFloat()
    }

    /** 4 周训练安排体检 */
    fun checkup(
        workouts: List<Workout>,
        part: String,
        rules: ScienceRules,
        today: String = Day.today,
        customPartMap: Map<String, String> = emptyMap()
    ): ProgramCheckup {
        val startDay = Day.add(today, -27)
        val window = workouts.filter { it.date in startDay..today }
            .mapNotNull { w ->
                val exs = w.exercisesOf(part, customPartMap).filter { !it.isCardio(customPartMap) }
                val sets = exs.flatMap { AutoRest.performedSets(it, w, customPartMap) }
                if (sets.isEmpty()) null else w.date to sets
            }
        val uniqueDays = window.map { it.first }.distinct().sorted()
        if (uniqueDays.size < 3) {
            return ProgramCheckup(100, sufficientData = false, items = emptyList())
        }
        val allSets = window.flatMap { ProgressJudge.workingSets(it.second) }
        val weeklySets = allSets.size / 4.0
        val freq = uniqueDays.size / 4.0
        val sortedReps = allSets.map { it.reps }.filter { it > 0.0 }.sorted()
        val midReps = if (sortedReps.isNotEmpty()) sortedReps[sortedReps.size / 2] else 10.0
        var maxGap = 0
        for (i in 1 until uniqueDays.size) {
            maxGap = max(maxGap, Day.between(uniqueDays[i - 1], uniqueDays[i]))
        }

        val items = listOf(
            CheckupItem(
                "周均组数", "Weekly Sets",
                "${WU.fmtNum(WU.round1HalfUp(weeklySets))} 组/周",
                "${WU.fmtNum(WU.round1HalfUp(weeklySets))} sets/wk",
                weeklySets in rules.setsMin..rules.setsMax,
                "建议每周 ${rules.setsMin.toInt()}–${rules.setsMax.toInt()} 组",
                "Target ${rules.setsMin.toInt()}–${rules.setsMax.toInt()} sets/week"
            ),
            CheckupItem(
                "周均频率", "Frequency",
                "${WU.fmtNum(WU.round1HalfUp(freq))} 次/周",
                "${WU.fmtNum(WU.round1HalfUp(freq))}×/wk",
                freq >= rules.freqMin,
                "建议每周至少 ${WU.fmtNum(rules.freqMin)} 次",
                "Target >= ${WU.fmtNum(rules.freqMin)}x/week"
            ),
            CheckupItem(
                "典型次数", "Median Reps",
                "${WU.fmtNum(midReps)} 次",
                "${WU.fmtNum(midReps)} reps",
                midReps in rules.repsMin..rules.repsMax,
                "增肌高效区间 ${rules.repsMin.toInt()}–${rules.repsMax.toInt()} 次",
                "Hypertrophy range ${rules.repsMin.toInt()}–${rules.repsMax.toInt()} reps"
            ),
            CheckupItem(
                "最大间隔", "Max Gap",
                "$maxGap 天",
                "$maxGap days",
                maxGap <= rules.gapMax,
                "同一部位间隔尽量 <= ${rules.gapMax} 天",
                "Keep gap <= ${rules.gapMax} days"
            )
        )
        val bad = items.count { !it.ok }
        return ProgramCheckup(score = max(40, 100 - bad * 14), sufficientData = true, items = items)
    }
}
