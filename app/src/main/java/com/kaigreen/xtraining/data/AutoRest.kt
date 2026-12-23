package com.kaigreen.xtraining.data

import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.SetRow
import com.kaigreen.xtraining.model.Workout

data class NextUp(
    val exerciseId: String,
    val setId: String,
    val exerciseIndex: Int,
    val setIndex: Int
)

/**
 * 完成组数的统一口径与自动休息 / 下一组指向（1:1 移植 iOS AutoRest.swift）
 * - 记录页、通知、首页、练完小结全部调用此处，绝不各算各的
 */
object AutoRest {
    /** 一组算「填完」：次数格不为空（重量可空，给自重/计时动作用） */
    fun isComplete(set: SetRow): Boolean = set.r.trim().isNotEmpty()

    /** 判断要不要自动开始：开关开着 + 这一组填完 + 这一组之前没触发过 + 不是有氧 */
    fun shouldStart(
        enabled: Boolean,
        set: SetRow,
        isCardio: Boolean,
        fired: Set<String>
    ): Boolean = enabled && !isCardio && isComplete(set) && set.localId !in fired

    /** 打开已有训练时，把已填完的组 localId 全部标记为已触发（改旧组不重新计时） */
    fun initialFired(
        workout: Workout,
        customPartMap: Map<String, String> = emptyMap()
    ): Set<String> {
        val out = mutableSetOf<String>()
        for (ex in workout.exercises) {
            if (ex.isCardio(customPartMap)) continue
            for (s in ex.sets) {
                if (isComplete(s)) out.add(s.localId)
            }
        }
        return out
    }

    /** 通知/实时进度：所有非有氧组中打了勾或填了次数的数量 */
    fun dayProgress(
        exercises: List<Exercise>,
        customPartMap: Map<String, String> = emptyMap()
    ): Pair<Int, Int> {
        var done = 0
        var total = 0
        for (ex in exercises) {
            if (ex.isCardio(customPartMap)) continue
            for (s in ex.sets) {
                total += 1
                if (s.isDone || isComplete(s)) done += 1
            }
        }
        return done to total
    }

    /**
     * 整次训练是否进入「打勾口径」：
     * 只要任意一组力量或计时动作打过勾，就只算打勾的组；
     * 一组都没打勾时（兼容旧数据或未打勾手填记录），才按「填了次数」算。
     */
    fun usesCheckedMode(
        exercises: List<Exercise>,
        customPartMap: Map<String, String> = emptyMap()
    ): Boolean = exercises.any { !it.isCardio(customPartMap) && it.sets.any { s -> s.isDone } }

    /** 按统一口径返回某个动作的已完成组（排除有氧） */
    fun completedSets(
        exercise: Exercise,
        workoutExercises: List<Exercise>,
        customPartMap: Map<String, String> = emptyMap()
    ): List<SetRow> {
        if (exercise.isCardio(customPartMap)) return emptyList()
        val checkedOnly = usesCheckedMode(workoutExercises, customPartMap)
        return exercise.sets.filter { if (checkedOnly) it.isDone else isComplete(it) }
    }

    /** 某次训练里某个动作真正做完的组；有氧没有「组」的概念，原样返回 */
    fun performedSets(
        exercise: Exercise,
        workout: Workout,
        customPartMap: Map<String, String> = emptyMap()
    ): List<SetRow> =
        if (exercise.isCardio(customPartMap)) exercise.sets
        else completedSets(exercise, workout.exercises, customPartMap)

    /** 这个动作在 beforeDay 之前最近一次做完的组（workouts 按新 → 旧）；提示值、涨跌、通知共用 */
    fun previousSets(
        workouts: List<Workout>,
        exerciseName: String,
        beforeDay: String,
        skipWorkoutId: String? = null,
        customPartMap: Map<String, String> = emptyMap()
    ): List<SetRow>? = workouts.firstNotNullOfOrNull { w ->
        if (w.id == skipWorkoutId || w.date >= beforeDay) return@firstNotNullOfOrNull null
        w.exercises.firstNotNullOfOrNull { ex ->
            if (ex.name != exerciseName) null
            else performedSets(ex, w, customPartMap).takeIf { it.isNotEmpty() }
        }
    }

    /** 全 App 显示的「几组」：只算做完的力量 / 计时组 */
    fun doneSetCount(workout: Workout, customPartMap: Map<String, String> = emptyMap()): Int =
        effectiveProgress(workout.exercises, customPartMap).first

    /** 全 App 显示的「总重量」（kg）：只算做完的组，跳过有氧和计时动作 */
    fun doneVolumeKg(
        workout: Workout,
        customPartMap: Map<String, String> = emptyMap(),
        timedMap: Map<String, Boolean> = emptyMap()
    ): Double = effectiveVolumeKg(workout.exercises, customPartMap) { TimedExercise.isTimed(it, timedMap, customPartMap) }

    /** 按统一口径计算本次训练的力量/计时完成组数与总组数（供记录页、通知、首页、小结共用） */
    fun effectiveProgress(
        exercises: List<Exercise>,
        customPartMap: Map<String, String> = emptyMap()
    ): Pair<Int, Int> {
        val checkedOnly = usesCheckedMode(exercises, customPartMap)
        var done = 0
        var total = 0
        for (ex in exercises) {
            if (ex.isCardio(customPartMap)) continue
            for (s in ex.sets) {
                total += 1
                if (if (checkedOnly) s.isDone else isComplete(s)) done += 1
            }
        }
        return done to total
    }

    /** 按统一口径计算本次训练的总重量（kg），自动跳过有氧和计时动作 */
    fun effectiveVolumeKg(
        exercises: List<Exercise>,
        customPartMap: Map<String, String> = emptyMap(),
        isTimed: (String) -> Boolean = { false }
    ): Double {
        val checkedOnly = usesCheckedMode(exercises, customPartMap)
        var vol = 0.0
        for (ex in exercises) {
            if (ex.isCardio(customPartMap) || isTimed(ex.name)) continue
            for (s in ex.sets) {
                if (if (checkedOnly) s.isDone else isComplete(s)) {
                    vol += s.weight * s.reps
                }
            }
        }
        return vol
    }

    /**
     * 下一组：先找 anchor 这个动作里没打勾的，再往后找，最后回到前面漏掉的。
     * 可选排除刚填完次数（尚未打勾）的 excludingSetId，保证高亮、休息条、通知三处一致。
     */
    fun nextUp(
        exercises: List<Exercise>,
        anchorExerciseId: String?,
        excludingSetId: String? = null,
        customPartMap: Map<String, String> = emptyMap()
    ): NextUp? {
        if (exercises.isEmpty()) return null
        val start = anchorExerciseId
            ?.let { id -> exercises.indexOfFirst { it.localId == id }.takeIf { it >= 0 } }
            ?: 0
        for (k in exercises.indices) {
            val xi = (start + k) % exercises.size
            val ex = exercises[xi]
            if (ex.isCardio(customPartMap)) continue
            val si = ex.sets.indexOfFirst { !it.isDone && it.localId != excludingSetId }
            if (si >= 0) {
                return NextUp(
                    exerciseId = ex.localId,
                    setId = ex.sets[si].localId,
                    exerciseIndex = xi,
                    setIndex = si
                )
            }
        }
        return null
    }
}
