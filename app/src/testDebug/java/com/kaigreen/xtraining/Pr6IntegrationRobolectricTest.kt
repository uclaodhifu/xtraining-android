package com.kaigreen.xtraining

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.CardioTimerService
import com.kaigreen.xtraining.ui.XTrainingViewModel
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * PR 6 Robolectric 集成测试：
 * 1. 有草稿时从开始页点开始，已有草稿原样还在不被覆盖
 * 2. 有氧计时：进程重启恢复、重复结束同一 sessionId 只记一次
 * 3. 全 app 删除再撤销：餐食、食物库、补剂（含打卡记录同事务删除与原子还原）、体重、清空数据（含喝水/心情/timedMap/布局）
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class Pr6IntegrationRobolectricTest {

    private fun drainMainLooper(rounds: Int = 14) {
        repeat(rounds) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(45)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** 数据库和 DataStore 都是异步的：等到界面状态符合为止，最多 10 秒；超时后由紧跟着的断言报错 */
    private fun awaitUi(vm: XTrainingViewModel, cond: com.kaigreen.xtraining.ui.UiState.() -> Boolean) {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (!vm.uiState.value.cond() && System.nanoTime() < deadline) drainMainLooper(1)
    }

    @OptIn(DelicateCoroutinesApi::class)
    @Test
    fun startFromPlan_whenDraftExists_doesNotOverwriteExistingDraft() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ActiveWorkoutRepository.get(app)
        repo.clearDraft()
        val vm = XTrainingViewModel(app)
        val job = GlobalScope.launch { vm.uiState.collect {} }
        try {
            val originalDraft = Workout(
                id = "draft-keep-me",
                date = Day.today,
                parts = listOf("胸"),
                exercises = listOf(
                    Exercise(name = "卧推", sets = listOf(SetRow(w = "95", r = "6", done = true)))
                )
            )
            repo.setActiveWorkout(originalDraft, editingExisting = false, persistDraftNow = true)
            drainMainLooper()

            // 尝试用新的腿日模板开练 -> 必须保持原草稿不变！
            vm.startWorkoutFromPlan(
                parts = listOf("腿"),
                exercises = listOf(Exercise(name = "深蹲", sets = listOf(SetRow(w = "100", r = "5"))))
            )
            drainMainLooper()

            val active = vm.uiState.value.activeDraft
            assertNotNull(active)
            assertEquals("draft-keep-me", active!!.id)
            assertEquals("卧推", active.exercises.first().name)
            assertEquals("95", active.exercises.first().sets.first().w)
        } finally {
            repo.clearDraft()
            job.cancel()
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    @Test
    fun cardio_processRestartPersistsState_andDoubleFinishSavesOnce() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ActiveWorkoutRepository.get(app)
        repo.clearDraft()
        CardioTimerService.stopAndClear(app)

        val vm = XTrainingViewModel(app)
        val job = GlobalScope.launch { vm.uiState.collect {} }
        try {
            // 1. 模拟持久化状态在进程重启后恢复
            val persisted = CardioSessionState(
                active = true,
                sessionId = "cardio-uniq-1",
                sport = CardioSportKind.CYCLE,
                mode = CardioMode.GOAL,
                goalMinutes = 30,
                startedWallMs = System.currentTimeMillis() - 600_000L,
                startedElapsedMs = 0L
            )
            CardioTimerService.persistAndPublish(app, persisted)
            val restored = CardioTimerService.restoreIfNeeded(app)
            assertTrue(restored.active)
            assertEquals("cardio-uniq-1", restored.sessionId)
            assertEquals(CardioSportKind.CYCLE, restored.sport)

            // 2. 连点两次结束同一 sessionId，只能记一次
            val beforeCount = vm.uiState.value.workouts.flatMap { it.exercises }.count { it.name == "单车" }
            vm.finishCardioAndSave(CardioSportKind.CYCLE, elapsedSec = 1800, sessionId = "cardio-uniq-1")
            vm.finishCardioAndSave(CardioSportKind.CYCLE, elapsedSec = 1800, sessionId = "cardio-uniq-1")
            drainMainLooper()

            val afterCount = vm.uiState.value.workouts.flatMap { it.exercises }.count { it.name == "单车" }
            assertEquals(beforeCount + 1, afterCount)
            val savedRow = vm.uiState.value.workouts
                .flatMap { it.exercises }
                .last { it.name == "单车" }
                .sets.first()
            assertEquals("30", savedRow.min)
        } finally {
            CardioTimerService.stopAndClear(app)
            job.cancel()
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    @Test
    fun allSwipeDeletes_undoRestoresExactData_includingSupplementTransactionAndClearData() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = XTrainingViewModel(app)
        val job = GlobalScope.launch { vm.uiState.collect {} }
        try {
            val today = Day.today

            // A. 饮食记录删除再撤销
            vm.addMealEntry("烤红薯", Nutrition(90.0, 2.0, 0.2, 20.0), 150.0, DietMeal.lunch, day = today)
            drainMainLooper()
            awaitUi(vm) { mealEntries.any { it.name == "烤红薯" } }
            val meal = vm.uiState.value.mealEntries.first { it.name == "烤红薯" }
            vm.deleteMealEntry(meal.id)
            drainMainLooper()
            awaitUi(vm) { mealEntries.none { it.id == meal.id } }
            assertTrue(vm.uiState.value.mealEntries.none { it.id == meal.id })
            vm.uiState.value.dietUndoItem!!.restore()
            drainMainLooper()
            awaitUi(vm) { mealEntries.any { it.id == meal.id } }
            assertEquals(meal, vm.uiState.value.mealEntries.firstOrNull { it.id == meal.id })

            // B. 自定义食物删除再撤销
            val customFood = FoodItem(id = "food-u1", name = "自制鸡肉卷", per = Nutrition(180.0, 22.0, 5.0, 12.0))
            vm.saveFoodItem(customFood)
            drainMainLooper()
            awaitUi(vm) { foods.any { it.id == customFood.id } }
            vm.deleteFoodItem(customFood.id)
            drainMainLooper()
            awaitUi(vm) { foods.none { it.id == customFood.id } }
            assertTrue(vm.uiState.value.foods.none { it.id == customFood.id })
            vm.uiState.value.dietUndoItem!!.restore()
            drainMainLooper()
            awaitUi(vm) { foods.any { it.id == customFood.id } }
            assertEquals(customFood, vm.uiState.value.foods.firstOrNull { it.id == customFood.id })

            // C. 补剂删除（同事务删除打卡记录）再撤销（同事务还原补剂 + 全部打卡记录）
            val supp = Supplement(id = "supp-tx-1", name = "甘氨酸镁", dose = 200.0, perServing = "mg", slot = SupplementSlot.bedtime)
            vm.saveSupplement(supp)
            drainMainLooper()
            awaitUi(vm) { supplements.any { it.id == supp.id } }
            vm.toggleSupplementTaken(supp, day = today)
            drainMainLooper()
            awaitUi(vm) { intakeLogs.any { it.supplementId == supp.id } }
            assertTrue(vm.uiState.value.intakeLogs.any { it.supplementId == supp.id && it.date == today })

            vm.deleteSupplement(supp.id)
            drainMainLooper()
            awaitUi(vm) { supplements.none { it.id == supp.id } && intakeLogs.none { it.supplementId == supp.id } }
            assertTrue(vm.uiState.value.supplements.none { it.id == supp.id })
            assertTrue(vm.uiState.value.intakeLogs.none { it.supplementId == supp.id })

            vm.uiState.value.dietUndoItem!!.restore()
            drainMainLooper()
            awaitUi(vm) { supplements.any { it.id == supp.id } && intakeLogs.any { it.supplementId == supp.id } }
            assertTrue(vm.uiState.value.supplements.any { it.id == supp.id })
            assertTrue(vm.uiState.value.intakeLogs.any { it.supplementId == supp.id && it.date == today })

            // D. 体重记录删除再撤销
            vm.logWeightKg(76.4, date = "2026-12-18")
            drainMainLooper()
            awaitUi(vm) { weights.any { it.date == "2026-12-18" } }
            vm.deleteWeight("2026-12-18")
            drainMainLooper()
            awaitUi(vm) { weights.none { it.date == "2026-12-18" } }
            assertTrue(vm.uiState.value.weights.none { it.date == "2026-12-18" })
            vm.uiState.value.progressUndoItem!!.restore()
            drainMainLooper()
            awaitUi(vm) { weights.any { it.date == "2026-12-18" } }
            assertEquals(76.4, vm.uiState.value.weights.first { it.date == "2026-12-18" }.kg, 0.001)

            // E. 清空数据包含喝水、心情、timedMap、首页布局，并可一键撤销还原
            vm.logWaterWithUndo(500, day = today)
            vm.setMood(MoodEntry(today, MoodLevel.GREAT, listOf("focused")))
            vm.setTimedExercise("自定义静力", true)
            vm.setHomeLayout("body,week", "log")
            drainMainLooper()
            awaitUi(vm) { settings.homeOrderRaw == "body,week" && settings.timedMap.isNotEmpty() && settings.moodByDay.isNotEmpty() && settings.waterByDay.isNotEmpty() }

            var snap: com.kaigreen.xtraining.ui.ClearDataUndoSnapshot? = null
            vm.clearSelectedData(clearWorkouts = true, clearWeights = true, clearDays = true) { snap = it }
            drainMainLooper()
            awaitUi(vm) { snap != null && settings.homeOrderRaw.isEmpty() }
            assertNotNull(snap)
            assertTrue(vm.uiState.value.settings.waterByDay.isEmpty())
            assertTrue(vm.uiState.value.settings.moodByDay.isEmpty())
            assertTrue(vm.uiState.value.settings.timedMap.isEmpty())
            assertEquals("", vm.uiState.value.settings.homeOrderRaw)

            vm.restoreClearedData(snap!!)
            drainMainLooper()
            awaitUi(vm) { settings.homeOrderRaw == "body,week" }
            assertEquals(500, vm.uiState.value.settings.waterByDay[today])
            assertEquals(MoodLevel.GREAT, vm.uiState.value.settings.moodByDay[today]?.level)
            assertEquals(true, vm.uiState.value.settings.timedMap["自定义静力"])
            assertEquals("body,week", vm.uiState.value.settings.homeOrderRaw)
        } finally {
            job.cancel()
        }
    }
}
