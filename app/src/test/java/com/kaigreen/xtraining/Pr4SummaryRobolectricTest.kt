package com.kaigreen.xtraining

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaigreen.xtraining.data.ActiveWorkoutRepository
import com.kaigreen.xtraining.data.AppDatabase
import com.kaigreen.xtraining.data.toModel
import com.kaigreen.xtraining.model.Day
import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.GymRef
import com.kaigreen.xtraining.model.SetRow
import com.kaigreen.xtraining.model.Workout
import com.kaigreen.xtraining.ui.XTrainingViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * PR 4 Robolectric 集成测试：
 * - 点保存先弹小结，「返回修改」后数据库零变化
 * - 点「完成」连点两次只存盘一条记录，健身房只打卡一次
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class Pr4SummaryRobolectricTest {

    @Test
    fun returnToEditLeavesDbUnchangedAndDoubleConfirmSavesOnce() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = AppDatabase.get(app)
        db.dao().clearWorkouts()
        ActiveWorkoutRepository.get(app).clearDraft()

        val vm = XTrainingViewModel(app)
        val today = Day.today
        val gym = GymRef(id = "gym-test-1", name = "测试铁馆", city = "北京")
        val draft = Workout(
            id = "w-summary-double",
            date = today,
            parts = listOf("胸"),
            exercises = listOf(
                Exercise(
                    name = "卧推",
                    sets = listOf(
                        SetRow(w = "90", r = "8", done = true),
                        SetRow(w = "90", r = "8", done = true)
                    )
                )
            ),
            gym = gym,
            createdAt = (System.currentTimeMillis() - 40 * 60_000L).toDouble()
        )
        ActiveWorkoutRepository.get(app).setActiveWorkout(draft, editingExisting = false, persistDraftNow = true)

        // 1. 点保存弹出小结，此时数据库必须仍为空
        vm.saveAndCloseLogSheet()
        delay(200)
        assertTrue(db.dao().getAllWorkouts().isEmpty())

        // 2. 点「返回修改」，数据库依然为空，草稿仍在
        vm.returnFromSummaryToEdit()
        delay(200)
        assertTrue(db.dao().getAllWorkouts().isEmpty())
        assertNotNull(ActiveWorkoutRepository.get(app).activeDraft.value)

        // 3. 再次点保存进入小结，连续点两次「完成」，数据库必须只有 1 条记录且草稿已清空
        vm.saveAndCloseLogSheet()
        vm.confirmPendingSummary()
        vm.confirmPendingSummary()
        delay(400)

        val rows = db.dao().getAllWorkouts().mapNotNull { it.toModel() }
        assertEquals(1, rows.size)
        assertEquals("w-summary-double", rows.first().id)
        assertFalse(ActiveWorkoutRepository.get(app).hasDraft.value)
        // GymStore 打卡按 workoutId 去重，记录仅此一条
        assertEquals("gym-test-1", vm.gymStore.state.value.lastGym?.id)
    }
}
