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
    private val _activeDraft = MutableStateFlow<Workout?>(draftStore.load())
    val activeDraft: StateFlow<Workout?> = _activeDraft.asStateFlow()

    private val _hasDraft = MutableStateFlow(draftStore.hasDraft())
    val hasDraft: StateFlow<Boolean> = _hasDraft.asStateFlow()

    private val _isEditingExisting = MutableStateFlow(false)
    val isEditingExisting: StateFlow<Boolean> = _isEditingExisting.asStateFlow()

    private val completedFromNotifKeys = LinkedHashSet<String>()

    fun refreshFromDisk(today: String = Day.today): Workout? = synchronized(lock) {
        val loaded = draftStore.load(today)
        if (!_isEditingExisting.value) {
            _activeDraft.value = loaded
        }
        _hasDraft.value = draftStore.hasDraft(today)
        loaded
    }

    fun setActiveWorkout(workout: Workout?, editingExisting: Boolean, persistDraftNow: Boolean = false) = synchronized(lock) {
        _isEditingExisting.value = editingExisting
        _activeDraft.value = workout
        if (!editingExisting && persistDraftNow && workout != null) {
            draftStore.save(workout)
            _hasDraft.value = draftStore.hasDraft(workout.date)
        }
    }

    fun updateActiveWorkout(
        persistDraftNow: Boolean = false,
        transform: (Workout) -> Workout
    ): Workout? = synchronized(lock) {
        val cur = _activeDraft.value ?: return null
        val next = transform(cur)
        _activeDraft.value = next
        if (!_isEditingExisting.value && persistDraftNow) {
            draftStore.save(next)
            _hasDraft.value = draftStore.hasDraft(next.date)
        }
        next
    }

    fun persistCurrentDraftNow() = synchronized(lock) {
        val cur = _activeDraft.value ?: return
        if (!_isEditingExisting.value) {
            draftStore.save(cur)
            _hasDraft.value = draftStore.hasDraft(cur.date)
        }
    }

    fun clearDraft() = synchronized(lock) {
        draftStore.clear()
        completedFromNotifKeys.clear()
        _hasDraft.value = false
        if (!_isEditingExisting.value) {
            _activeDraft.value = null
        }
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
        val workout = _activeDraft.value ?: draftStore.load(today) ?: return null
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
        _activeDraft.value = updatedWorkout
        if (!_isEditingExisting.value) {
            draftStore.save(updatedWorkout)
            _hasDraft.value = draftStore.hasDraft(updatedWorkout.date)
        }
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
