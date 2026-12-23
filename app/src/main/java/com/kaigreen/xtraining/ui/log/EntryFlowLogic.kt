package com.kaigreen.xtraining.ui.log

import com.kaigreen.xtraining.data.AutoRest
import com.kaigreen.xtraining.data.ProgressJudge
import com.kaigreen.xtraining.data.TimedExercise
import com.kaigreen.xtraining.model.DataVocab
import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.SetRow
import com.kaigreen.xtraining.model.WU
import com.kaigreen.xtraining.model.Workout
import kotlin.math.roundToInt

/**
 * 记录训练页核心纯逻辑（1:1 移植 iOS EntryFlowLogic + REVIEW-1 全部修复）：
 * - 高亮、休息条、通知三处的「下一组」全部来自同一个 nextRestInfo / currentActiveSetId 结果
 * - 通知显示的重量/次数与点「完成这组」写入的重量/次数共用同一个 resolveTargetValues 函数
 * - 删组/删动作撤销只把被删项插回原位，不覆盖撤销窗口内新填的数据
 */
object EntryFlowLogic {
    data class RestTrigger(
        val exId: String,
        val setId: String,
        val byCheck: Boolean
    )

    data class ResolvedSetTarget(
        val weightKg: String,
        val weightDisplay: String?,
        val repsString: String,
        val repsInt: Int?
    )

    data class NextRestInfo(
        val nextExerciseId: String? = null,
        val nextSetId: String? = null,
        val nextExercise: String? = null,      // 换到另一个动作时有值，同动作时为 null
        val displayExercise: String = "",      // 下一组所属动作名（始终有值，方便通知标题）
        val nextSetLabel: String? = null,      // SetRow.displayLabel 结果（"3" / "W" / "D"）
        val nextIndex: Int? = null,            // 1-based 序号
        val nextTotal: Int? = null,
        val nextWeight: String? = null,        // 例如 "97.5 kg" 或计时动作 "60 秒"
        val nextWeightKg: String = "",         // 存盘 kg 字符串（通知完成兜底用）
        val nextReps: Int? = null,             // 计时动作时为 null
        val allSetsDone: Boolean = false
    ) {
        /** 格式化「97.5 kg × 8」或「60 秒」或「8 次」 */
        fun targetLine(isChinese: Boolean): String {
            val w = nextWeight?.trim().orEmpty()
            val r = nextReps
            return when {
                w.isNotEmpty() && r != null && r > 0 -> "$w × $r"
                w.isNotEmpty() -> w
                r != null && r > 0 -> if (isChinese) "$r 次" else "$r reps"
                else -> ""
            }
        }

        fun setBadgeText(isChinese: Boolean): String {
            val lbl = nextSetLabel ?: return ""
            return when (lbl) {
                "W" -> if (isChinese) "热身组" else "Warm-up"
                "D" -> if (isChinese) "递减组" else "Drop set"
                else -> if (isChinese) "第 $lbl 组" else "Set $lbl"
            }
        }
    }

    data class DeletedSetToken(
        val exId: String,
        val index: Int,
        val removed: SetRow,
        val wasFired: Boolean
    )

    data class DeletedSetUndo(
        val message: String,
        val token: DeletedSetToken
    )

    data class DeletedExerciseToken(
        val index: Int,
        val removed: Exercise,
        val firedIds: Set<String>
    )

    data class DeletedExerciseUndo(
        val message: String,
        val token: DeletedExerciseToken
    )

    data class NotificationCompletionResult(
        val updatedExercises: List<Exercise>,
        val completedExerciseId: String,
        val completedExerciseName: String,
        val completedSetId: String,
        val nextInfo: NextRestInfo
    )

    /** 左上角按钮文案：改旧训练「关闭」、新训练有内容「收起」、空的新训练「取消」 */
    fun leftButtonLabel(isEditingExisting: Boolean, workout: Workout, isChinese: Boolean): String {
        if (isEditingExisting) return if (isChinese) "关闭" else "Close"
        val hasContent = workout.exercises.isNotEmpty() || workout.note.trim().isNotEmpty()
        return if (hasContent) {
            if (isChinese) "收起" else "Minimize"
        } else {
            if (isChinese) "取消" else "Cancel"
        }
    }

    /**
     * 只有「填次数触发休息（byCheck == false）」且该组仍未打勾、仍有次数且在 autoRestFired 中时才排除；
     * 打勾触发（byCheck == true）后又取消勾说明点错了，不排除，高亮/休息条/通知统一回到这组。
     */
    fun pendingUncheckedSetId(
        trigger: RestTrigger?,
        exercises: List<Exercise>,
        autoRestFired: Set<String>
    ): String? {
        if (trigger == null || trigger.byCheck || trigger.setId !in autoRestFired) return null
        val ex = exercises.firstOrNull { it.localId == trigger.exId } ?: return null
        val s = ex.sets.firstOrNull { it.localId == trigger.setId } ?: return null
        if (s.isDone || !AutoRest.isComplete(s)) return null
        return trigger.setId
    }

    fun currentActiveSetId(
        exercises: List<Exercise>,
        lastDoneExerciseId: String?,
        trigger: RestTrigger?,
        autoRestFired: Set<String>,
        customPartMap: Map<String, String> = emptyMap()
    ): String? {
        val pending = pendingUncheckedSetId(trigger, exercises, autoRestFired)
        return AutoRest.nextUp(
            exercises = exercises,
            anchorExerciseId = lastDoneExerciseId,
            excludingSetId = pending,
            customPartMap = customPartMap
        )?.setId
    }

    /** 灰字提示值：按同标记对齐历史组 */
    fun prevHint(
        prevSets: List<SetRow>?,
        setIndex: Int,
        curSets: List<SetRow>,
        isWeight: Boolean,
        inLb: Boolean
    ): String {
        if (prevSets.isNullOrEmpty()) return ""
        val tag = curSets.getOrNull(setIndex)?.normalizedTag
        val ps = ProgressJudge.alignedPrevious(setIndex, curSets, prevSets)
            ?: prevSets.lastOrNull { it.normalizedTag == tag }
            ?: prevSets[minOf(setIndex, prevSets.lastIndex)]
        val raw = if (isWeight) ps.w.trim() else ps.r.trim()
        if (raw.isEmpty()) return ""
        return if (isWeight) WU.displayStringFromStoredKg(raw, inLb) else raw
    }

    /**
     * 统一取值顺序：本组已填 → 历史提示值（prevHint）→ 本次上一组 → fallback。
     * 高亮打勾自动填充、休息条显示、通知显示、通知「完成这组」落盘全部共用此函数！
     */
    fun resolveTargetValues(
        exercise: Exercise,
        setIndex: Int,
        historyPrevSets: List<SetRow>?,
        inLb: Boolean,
        fallbackWeightKg: String? = null,
        fallbackReps: Int? = null
    ): ResolvedSetTarget {
        val set = exercise.sets[setIndex]
        val unit = if (inLb) "lb" else "kg"
        val prevInSession: SetRow? = if (setIndex > 0) exercise.sets[setIndex - 1] else null

        val (weightKg, weightDisplay) = run {
            val curW = set.w.trim()
            if (curW.isNotEmpty()) {
                val disp = WU.displayStringFromStoredKg(curW, inLb)
                return@run curW to (if (disp.isEmpty()) null else "$disp $unit")
            }
            val hintW = prevHint(historyPrevSets, setIndex, exercise.sets, isWeight = true, inLb = inLb)
            if (hintW.isNotEmpty() && hintW != "0") {
                return@run WU.storedKgStringFromInput(hintW, fromLb = inLb) to "$hintW $unit"
            }
            val pw = prevInSession?.w?.trim().orEmpty()
            if (pw.isNotEmpty()) {
                val disp = WU.displayStringFromStoredKg(pw, inLb)
                return@run pw to (if (disp.isEmpty()) null else "$disp $unit")
            }
            val fbKg = fallbackWeightKg?.trim().orEmpty()
            if (fbKg.isNotEmpty()) {
                val disp = WU.displayStringFromStoredKg(fbKg, inLb)
                return@run fbKg to (if (disp.isEmpty()) null else "$disp $unit")
            }
            "" to null
        }

        val (repsString, repsInt) = run {
            val curR = set.r.trim()
            if (curR.isNotEmpty()) {
                val total = SetRow.total(curR)?.takeIf { it > 0.0 }?.roundToInt()
                return@run curR to total
            }
            val hintR = prevHint(historyPrevSets, setIndex, exercise.sets, isWeight = false, inLb = inLb)
            if (hintR.isNotEmpty() && hintR != "0") {
                val total = SetRow.total(hintR)?.takeIf { it > 0.0 }?.roundToInt()
                return@run hintR to total
            }
            val pr = prevInSession?.r?.trim().orEmpty()
            if (pr.isNotEmpty()) {
                val total = SetRow.total(pr)?.takeIf { it > 0.0 }?.roundToInt()
                return@run pr to total
            }
            if (fallbackReps != null && fallbackReps > 0) {
                return@run fallbackReps.toString() to fallbackReps
            }
            "" to null
        }

        return ResolvedSetTarget(
            weightKg = weightKg,
            weightDisplay = weightDisplay,
            repsString = repsString,
            repsInt = repsInt
        )
    }

    /** 计算下一组休息信息（高亮、休息条、通知三处单一来源） */
    fun nextRestInfo(
        exercises: List<Exercise>,
        justDoneExId: String?,
        excludingSetId: String? = null,
        customPartMap: Map<String, String> = emptyMap(),
        historyPrevSets: (String) -> List<SetRow>? = { null },
        isLbFor: (String) -> Boolean = { false },
        timedFormatter: ((Exercise, Int, ResolvedSetTarget) -> String?)? = null
    ): NextRestInfo {
        val next = AutoRest.nextUp(
            exercises = exercises,
            anchorExerciseId = justDoneExId,
            excludingSetId = excludingSetId,
            customPartMap = customPartMap
        ) ?: return NextRestInfo(allSetsDone = true)

        val nextEx = exercises[next.exerciseIndex]
        val isOtherExercise = (justDoneExId != null && nextEx.localId != justDoneExId)
        val prevSets = historyPrevSets(nextEx.name)
        val inLb = isLbFor(nextEx.name)
        val resolved = resolveTargetValues(
            exercise = nextEx,
            setIndex = next.setIndex,
            historyPrevSets = prevSets,
            inLb = inLb
        )

        val timedText = timedFormatter?.invoke(nextEx, next.setIndex, resolved)
        if (timedText != null) {
            return NextRestInfo(
                nextExerciseId = nextEx.localId,
                nextSetId = next.setId,
                nextExercise = if (isOtherExercise) nextEx.name else null,
                displayExercise = nextEx.name,
                nextSetLabel = SetRow.displayLabel(next.setIndex, nextEx.sets),
                nextIndex = next.setIndex + 1,
                nextTotal = nextEx.sets.size,
                nextWeight = timedText,
                nextWeightKg = resolved.weightKg,
                nextReps = null,
                allSetsDone = false
            )
        }

        return NextRestInfo(
            nextExerciseId = nextEx.localId,
            nextSetId = next.setId,
            nextExercise = if (isOtherExercise) nextEx.name else null,
            displayExercise = nextEx.name,
            nextSetLabel = SetRow.displayLabel(next.setIndex, nextEx.sets),
            nextIndex = next.setIndex + 1,
            nextTotal = nextEx.sets.size,
            nextWeight = resolved.weightDisplay,
            nextWeightKg = resolved.weightKg,
            nextReps = resolved.repsInt,
            allSetsDone = false
        )
    }

    /**
     * 从通知点「完成这组」的纯函数：
     * 1. 若有填次数触发但未打勾的 pendingUncheckedSetId，先给它补上勾（数字不动）
     * 2. 找到目标组（优先按 expectedExerciseId + expectedSetId，确保连点两次幂等；否则按 nextUp）
     * 3. 用与通知完全一致的 resolveTargetValues 填补空格并打勾
     * 4. 算出再下一组的 NextRestInfo 返回给通知服务启动下一次休息
     */
    fun completeSetFromNotification(
        exercises: List<Exercise>,
        expectedExerciseId: String?,
        expectedSetId: String?,
        pendingUncheckedSetId: String? = null,
        fallbackWeightKg: String? = null,
        fallbackReps: Int? = null,
        customPartMap: Map<String, String> = emptyMap(),
        historyPrevSets: (String) -> List<SetRow>? = { null },
        isLbFor: (String) -> Boolean = { false },
        isTimedExercise: (String) -> Boolean = { false },
        timedFormatter: ((Exercise, Int, ResolvedSetTarget) -> String?)? = null
    ): NotificationCompletionResult? {
        val list = exercises.toMutableList()

        // Step 1: 补勾填次数触发但未打勾的组（不动数字）
        if (!pendingUncheckedSetId.isNullOrBlank()) {
            for (xi in list.indices) {
                val si = list[xi].sets.indexOfFirst { it.localId == pendingUncheckedSetId && !it.isDone }
                if (si >= 0) {
                    val sets = list[xi].sets.toMutableList()
                    sets[si] = sets[si].copy(done = true)
                    list[xi] = list[xi].copy(sets = sets)
                    break
                }
            }
        }

        // Step 2: 定位要完成的那一组；如果指定的 expectedSetId 已经打勾了，直接返回 null（幂等防连点！）
        val targetCoords: Pair<Int, Int>? = if (!expectedSetId.isNullOrBlank()) {
            val foundEx = list.indexOfFirst { ex -> ex.sets.any { it.localId == expectedSetId } }
            if (foundEx >= 0) {
                val foundSet = list[foundEx].sets.indexOfFirst { it.localId == expectedSetId }
                if (list[foundEx].sets[foundSet].isDone) {
                    return null // 已经完成，连点两次只算一次
                }
                foundEx to foundSet
            } else {
                val nu = AutoRest.nextUp(list, anchorExerciseId = expectedExerciseId, customPartMap = customPartMap)
                nu?.let { it.exerciseIndex to it.setIndex }
            }
        } else {
            val nu = AutoRest.nextUp(list, anchorExerciseId = expectedExerciseId, customPartMap = customPartMap)
            nu?.let { it.exerciseIndex to it.setIndex }
        }

        val (xi, si) = targetCoords ?: return null
        val targetEx = list[xi]
        val targetSet = targetEx.sets[si]
        if (targetSet.isDone) return null

        val inLb = isLbFor(targetEx.name)
        val prevSets = historyPrevSets(targetEx.name)
        val timed = isTimedExercise(targetEx.name)
        val resolved = resolveTargetValues(
            exercise = targetEx,
            setIndex = si,
            historyPrevSets = prevSets,
            inLb = inLb,
            fallbackWeightKg = if (timed) null else fallbackWeightKg,
            fallbackReps = if (timed) null else fallbackReps
        )

        val updatedSet = targetSet.copy(
            w = if (targetSet.w.trim().isNotEmpty()) targetSet.w else resolved.weightKg,
            r = when {
                targetSet.r.trim().isNotEmpty() -> targetSet.r
                timed -> timedTargetSeconds(targetEx, si, prevSets).toString()
                else -> resolved.repsString
            },
            done = true
        )
        val updatedSets = targetEx.sets.toMutableList().also { it[si] = updatedSet }
        list[xi] = targetEx.copy(sets = updatedSets)

        val nextInfo = nextRestInfo(
            exercises = list,
            justDoneExId = targetEx.localId,
            excludingSetId = null,
            customPartMap = customPartMap,
            historyPrevSets = historyPrevSets,
            isLbFor = isLbFor,
            timedFormatter = timedFormatter
        )

        return NotificationCompletionResult(
            updatedExercises = list,
            completedExerciseId = targetEx.localId,
            completedExerciseName = targetEx.name,
            completedSetId = targetSet.localId,
            nextInfo = nextInfo
        )
    }

    /** 计时动作这组的目标秒数：通知、休息条显示的和打勾存进去的共用这一个数 */
    fun timedTargetSeconds(exercise: Exercise, setIndex: Int, historyPrevSets: List<SetRow>?): Int =
        TimedExercise.resolvedTargetSeconds(
            setIndex,
            exercise.sets,
            ProgressJudge.alignedPrevious(setIndex, exercise.sets, historyPrevSets)
        )

    fun deleteSetMessage(label: String, isChinese: Boolean): String = when (label) {
        "W" -> if (isChinese) "已删除热身组" else "Warm-up set deleted"
        "D" -> if (isChinese) "已删除递减组" else "Drop set deleted"
        else -> if (isChinese) "已删除第 $label 组" else "Set $label deleted"
    }

    /** 删组并返回局部撤销令牌（不覆盖撤销窗口内对其他组的修改） */
    fun deleteSet(
        exercises: List<Exercise>,
        autoRestFired: Set<String>,
        exId: String,
        setId: String,
        isChinese: Boolean
    ): Triple<List<Exercise>, Set<String>, DeletedSetUndo>? {
        val xi = exercises.indexOfFirst { it.localId == exId }
        if (xi < 0) return null
        val si = exercises[xi].sets.indexOfFirst { it.localId == setId }
        if (si < 0) return null
        val removed = exercises[xi].sets[si]
        val wasFired = setId in autoRestFired
        val label = SetRow.displayLabel(si, exercises[xi].sets)
        val updatedSets = exercises[xi].sets.filterIndexed { i, _ -> i != si }
        val nextExercises = exercises.toMutableList().also { it[xi] = exercises[xi].copy(sets = updatedSets) }
        val nextFired = autoRestFired - setId
        val undo = DeletedSetUndo(
            message = deleteSetMessage(label, isChinese),
            token = DeletedSetToken(exId = exId, index = si, removed = removed, wasFired = wasFired)
        )
        return Triple(nextExercises, nextFired, undo)
    }

    /** 局部恢复被删的那一组；若所属动作已删则安全跳过不崩溃 */
    fun restoreSet(
        token: DeletedSetToken,
        exercises: List<Exercise>,
        autoRestFired: Set<String>
    ): Pair<List<Exercise>, Set<String>> {
        val xi = exercises.indexOfFirst { it.localId == token.exId }
        if (xi < 0) return exercises to autoRestFired
        val sets = exercises[xi].sets.toMutableList()
        val at = token.index.coerceIn(0, sets.size)
        sets.add(at, token.removed)
        val nextExercises = exercises.toMutableList().also { it[xi] = exercises[xi].copy(sets = sets) }
        val nextFired = if (token.wasFired) autoRestFired + token.removed.localId else autoRestFired
        return nextExercises to nextFired
    }

    fun deleteExercise(
        exercises: List<Exercise>,
        autoRestFired: Set<String>,
        exId: String,
        isChinese: Boolean
    ): Triple<List<Exercise>, Set<String>, DeletedExerciseUndo>? {
        val xi = exercises.indexOfFirst { it.localId == exId }
        if (xi < 0) return null
        val removed = exercises[xi]
        val setIds = removed.sets.map { it.localId }.toSet()
        val firedIds = autoRestFired.intersect(setIds)
        val nextExercises = exercises.filterIndexed { i, _ -> i != xi }
        val nextFired = autoRestFired - setIds
        val disp = DataVocab.exerciseDisplayName(removed.name, isChinese)
        val msg = if (isChinese) "已删除$disp" else "Deleted $disp"
        val undo = DeletedExerciseUndo(
            message = msg,
            token = DeletedExerciseToken(index = xi, removed = removed, firedIds = firedIds)
        )
        return Triple(nextExercises, nextFired, undo)
    }

    fun restoreExercise(
        token: DeletedExerciseToken,
        exercises: List<Exercise>,
        autoRestFired: Set<String>
    ): Pair<List<Exercise>, Set<String>> {
        val list = exercises.toMutableList()
        val at = token.index.coerceIn(0, list.size)
        list.add(at, token.removed)
        return list to (autoRestFired + token.firedIds)
    }
}
