package com.kaigreen.xtraining.data

import android.content.Context
import com.kaigreen.xtraining.model.Day
import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.SetRow
import com.kaigreen.xtraining.model.Workout
import com.kaigreen.xtraining.ui.log.EntryFlowLogic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 正在进行的训练草稿单一数据源（App 级单例，加锁顺序写入）：
 * - 界面（XTrainingViewModel / HomeScreen / LogScreen）和后台服务（RestTimerService）统一经此读写
 * - 底层同步原子落盘到 EntryDraftStore（含每组固定 localId），杜绝界面旧状态覆盖通知写入
 * - 通知连点「完成这组」按 (workoutId, setId) 幂等去重，只完成一次
 */
class ActiveWorkoutRepository(
    private val draftStore: EntryDraftStore
) {
    private val lock = Any()
    private val initialPair = draftStore.loadWithTimedRun()
    private val _activeDraft = MutableStateFlow<Workout?>(initialPair?.first)
    val activeDraft: StateFlow<Workout?> = _activeDraft.asStateFlow()

    private val _activeTimedRun = MutableStateFlow<ActiveTimedRun?>(initialPair?.second)
    val activeTimedRun: StateFlow<ActiveTimedRun?> = _activeTimedRun.asStateFlow()

    private val _hasDraft = MutableStateFlow(draftStore.hasDraft())
    val hasDraft: StateFlow<Boolean> = _hasDraft.asStateFlow()

    private val _isEditingExisting = MutableStateFlow(false)
    val isEditingExisting: StateFlow<Boolean> = _isEditingExisting.asStateFlow()

    private val completedFromNotifKeys = LinkedHashSet<String>()

    /** 内存里有还没落盘的草稿改动（界面 600ms 防抖期间） */
    private var dirty = false

    private fun saveDraftLocked(workout: Workout, run: ActiveTimedRun?) {
        draftStore.save(workout, run)
        dirty = false
        _hasDraft.value = draftStore.hasDraft(workout.date)
    }

    /**
     * 与磁盘草稿同步：
     * - 先把防抖中未落盘的改动写下去，绝不用旧文件覆盖内存里的新内容
     * - 刚新建、还没有任何内容的训练不会落盘，磁盘为空时保留内存里的这一份
     */
    fun refreshFromDisk(today: String = Day.today): Workout? = synchronized(lock) {
        val editing = _isEditingExisting.value
        val cur = _activeDraft.value
        if (dirty && !editing && cur != null) saveDraftLocked(cur, _activeTimedRun.value)
        val loaded = draftStore.loadWithTimedRun(today)
        if (!editing) {
            val emptyNew = cur?.takeIf { loaded == null && !EntryDraftStore.hasContent(it) }
            _activeDraft.value = loaded?.first ?: emptyNew?.copy(date = today)
            _activeTimedRun.value = loaded?.second
        }
        _hasDraft.value = draftStore.hasDraft(today)
        loaded?.first
    }

    /**
     * 保存 / 关闭 / 删除一条训练后收尾：若当前内存里仍是这条，就换回磁盘上的今日草稿（没有则为空）。
     * 期间用户已打开别的训练时不动它。
     */
    fun releaseActiveWorkout(workoutId: String, today: String = Day.today) = synchronized(lock) {
        val cur = _activeDraft.value
        if (cur != null && cur.id != workoutId) return@synchronized
        _isEditingExisting.value = false
        dirty = false
        val loaded = draftStore.loadWithTimedRun(today)
        _activeDraft.value = loaded?.first
        _activeTimedRun.value = loaded?.second
        _hasDraft.value = draftStore.hasDraft(today)
    }

    /** 只改今天的新训练草稿（正在编辑旧训练时也不碰它）；没有草稿返回 null */
    fun updateTodayDraft(today: String = Day.today, transform: (Workout) -> Workout): Workout? = synchronized(lock) {
        val loaded = refreshFromDisk(today) ?: return null
        val next = transform(loaded)
        val run = if (_isEditingExisting.value) draftStore.loadWithTimedRun(today)?.second else _activeTimedRun.value
        if (!_isEditingExisting.value) _activeDraft.value = next
        saveDraftLocked(next, run)
        next
    }

    /** 把一份草稿放回磁盘；正在编辑旧训练时不打断它 */
    fun restoreDraft(draft: Workout, today: String = Day.today) = synchronized(lock) {
        saveDraftLocked(draft, null)
        if (!_isEditingExisting.value) _activeDraft.value = draftStore.load(today)
    }

    fun setActiveWorkout(workout: Workout?, editingExisting: Boolean, persistDraftNow: Boolean = false) = synchronized(lock) {
        _isEditingExisting.value = editingExisting
        _activeDraft.value = workout
        if (workout == null) _activeTimedRun.value = null
        dirty = false
        if (!editingExisting && persistDraftNow && workout != null) {
            saveDraftLocked(workout, _activeTimedRun.value)
        }
    }

    fun setActiveTimedRun(run: ActiveTimedRun?, persistDraftNow: Boolean = true) = synchronized(lock) {
        _activeTimedRun.value = run
        val cur = _activeDraft.value
        if (cur != null && !_isEditingExisting.value && persistDraftNow) {
            saveDraftLocked(cur, run)
        }
    }

    fun updateActiveWorkout(
        persistDraftNow: Boolean = false,
        transform: (Workout) -> Workout
    ): Workout? = synchronized(lock) {
        val cur = _activeDraft.value ?: return null
        val next = transform(cur)
        _activeDraft.value = next
        // 如果正在计时的动作或组被删了，立即清除计时状态
        val curRun = _activeTimedRun.value
        if (curRun != null) {
            val stillExists = next.exercises.any { ex ->
                ex.localId == curRun.exId && ex.sets.any { it.localId == curRun.setId }
            }
            if (!stillExists) _activeTimedRun.value = null
        }
        if (!_isEditingExisting.value) {
            if (persistDraftNow) saveDraftLocked(next, _activeTimedRun.value) else dirty = true
        }
        next
    }

    fun persistCurrentDraftNow() = synchronized(lock) {
        val cur = _activeDraft.value ?: return
        if (!_isEditingExisting.value) {
            saveDraftLocked(cur, _activeTimedRun.value)
        }
    }

    fun clearDraft() = synchronized(lock) {
        draftStore.clear()
        dirty = false
        completedFromNotifKeys.clear()
        _activeTimedRun.value = null
        _hasDraft.value = false
        if (!_isEditingExisting.value) {
            _activeDraft.value = null
        }
    }

    /**
     * 停止正在进行的计时动作并记录秒数 + 打勾（UI「停，记下来」与通知按钮共用）：
     * - 秒数写入 SetRow.r，done = true，清掉 activeTimedRun
     * - 返回 NotificationCompletionResult 供立即开启下一轮组间休息
     */
    fun stopTimedRunAndComplete(
        nowWallMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = android.os.SystemClock.elapsedRealtime(),
        today: String = Day.today,
        customPartMap: Map<String, String> = emptyMap(),
        historyPrevSets: (String) -> List<SetRow>? = { null },
        isLbFor: (String) -> Boolean = { false },
        timedFormatter: ((Exercise, Int, EntryFlowLogic.ResolvedSetTarget) -> String?)? = null
    ): EntryFlowLogic.NotificationCompletionResult? = synchronized(lock) {
        val pair = if (_activeDraft.value != null) {
            _activeDraft.value!! to _activeTimedRun.value
        } else {
            draftStore.loadWithTimedRun(today) ?: return null
        }
        val workout = pair.first
        val run = pair.second ?: return null
        val xi = workout.exercises.indexOfFirst { it.localId == run.exId }
        if (xi < 0) {
            _activeTimedRun.value = null
            return null
        }
        val ex = workout.exercises[xi]
        val si = ex.sets.indexOfFirst { it.localId == run.setId }
        if (si < 0) {
            _activeTimedRun.value = null
            return null
        }
        val sec = run.elapsedSeconds(nowWallMs = nowWallMs, nowElapsedMs = nowElapsedMs)
        val updatedSets = ex.sets.toMutableList()
        updatedSets[si] = updatedSets[si].copy(r = sec.toString(), done = true)
        val updatedExs = workout.exercises.toMutableList().also { it[xi] = ex.copy(sets = updatedSets) }
        val updatedWorkout = workout.copy(exercises = updatedExs)

        _activeTimedRun.value = null
        _activeDraft.value = updatedWorkout
        if (!_isEditingExisting.value) {
            saveDraftLocked(updatedWorkout, null)
        }

        val nextInfo = EntryFlowLogic.nextRestInfo(
            exercises = updatedExs,
            justDoneExId = ex.localId,
            excludingSetId = null,
            customPartMap = customPartMap,
            historyPrevSets = historyPrevSets,
            isLbFor = isLbFor,
            timedFormatter = timedFormatter
        )
        EntryFlowLogic.NotificationCompletionResult(
            updatedExercises = updatedExs,
            completedExerciseId = ex.localId,
            completedExerciseName = ex.name,
            completedSetId = run.setId,
            nextInfo = nextInfo
        )
    }

    /**
     * 从通知「完成这组」按钮触发（可能在 Activity 被系统回收后执行）：
     * - 自动从磁盘加载今日草稿（若内存为空）
     * - 加锁、顺序写入、幂等去重，并立即同步更新内存 StateFlow 与 EntryDraftStore
     */
    fun completeSetFromNotification(
        expectedExerciseId: String?,
        expectedSetId: String?,
        pendingUncheckedSetId: String? = null,
        fallbackWeightKg: String? = null,
        fallbackReps: Int? = null,
        today: String = Day.today,
        customPartMap: Map<String, String> = emptyMap(),
        historyPrevSets: (String) -> List<SetRow>? = { null },
        isLbFor: (String) -> Boolean = { false },
        isTimedExercise: (String) -> Boolean = { false },
        timedFormatter: ((Exercise, Int, EntryFlowLogic.ResolvedSetTarget) -> String?)? = null
    ): EntryFlowLogic.NotificationCompletionResult? = synchronized(lock) {
        // 正在编辑旧训练时，通知里的「下一组」若不属于它，就只改磁盘上的今日草稿，绝不碰旧训练
        val editing = _isEditingExisting.value
        val current = _activeDraft.value
        val ownedByCurrent = current != null && (!editing || current.exercises.any { ex ->
            ex.localId == expectedExerciseId || ex.sets.any { it.localId == expectedSetId }
        })
        val workout = (if (ownedByCurrent) current else null) ?: draftStore.load(today) ?: return null
        if (!expectedSetId.isNullOrBlank()) {
            val dedupKey = "${workout.id}:$expectedSetId"
            if (dedupKey in completedFromNotifKeys) return null
        }

        val res = EntryFlowLogic.completeSetFromNotification(
            exercises = workout.exercises,
            expectedExerciseId = expectedExerciseId,
            expectedSetId = expectedSetId,
            pendingUncheckedSetId = pendingUncheckedSetId,
            fallbackWeightKg = fallbackWeightKg,
            fallbackReps = fallbackReps,
            customPartMap = customPartMap,
            historyPrevSets = historyPrevSets,
            isLbFor = isLbFor,
            isTimedExercise = isTimedExercise,
            timedFormatter = timedFormatter
        ) ?: return null

        completedFromNotifKeys.add("${workout.id}:${res.completedSetId}")
        if (completedFromNotifKeys.size > 128) {
            val first = completedFromNotifKeys.firstOrNull()
            if (first != null) completedFromNotifKeys.remove(first)
        }

        val updatedWorkout = workout.copy(exercises = res.updatedExercises)
        if (ownedByCurrent || !editing) _activeDraft.value = updatedWorkout
        if (!editing || !ownedByCurrent) saveDraftLocked(updatedWorkout, _activeTimedRun.value.takeIf { !editing })
        res
    }

    companion object {
        @Volatile
        private var instance: ActiveWorkoutRepository? = null

        fun get(context: Context): ActiveWorkoutRepository =
            instance ?: synchronized(this) {
                instance ?: ActiveWorkoutRepository(EntryDraftStore.create(context.applicationContext))
                    .also { instance = it }
            }
    }
}
