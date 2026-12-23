package com.kaigreen.xtraining

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.*
import com.kaigreen.xtraining.ui.XTrainingViewModel
import com.kaigreen.xtraining.ui.log.EntryFlowLogic
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@OptIn(DelicateCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class V13FixesRobolectricTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val repo get() = ActiveWorkoutRepository.get(app)
    private lateinit var vm: XTrainingViewModel
    private lateinit var job: Job

    private fun drain(n: Int = 14) = repeat(n) {
        Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(40)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    /** 数据库和 DataStore 都是异步的，机器慢时固定等待不够：等到条件成立，最多 20 秒，超时后由紧跟着的断言报错 */
    private fun awaitUntil(cond: () -> Boolean) {
        val t0 = System.nanoTime()
        while (!cond() && System.nanoTime() - t0 < 20_000_000_000L) drain(1)
    }
    private fun weightOn(day: String) = vm.uiState.value.weights.firstOrNull { it.date == day }?.kg

    @Before fun setUp() {
        repo.setActiveWorkout(null, false); repo.clearDraft()
        CardioTimerService.stopAndClear(app); CardioTimerService.consumeNotificationFinish(app)
        RestTimerService.setStateForTest(RestTimerState())
        runBlocking { AppDatabase.get(app).dao().clearWorkouts(); AppDatabase.get(app).dao().clearWeights() }
        vm = XTrainingViewModel(app); job = GlobalScope.launch { vm.uiState.collect {} }; drain()
        while (Shadows.shadowOf(app).nextStartedService != null) {}
    }
    @After fun tearDown() { job.cancel(); clearVm() }

    /** 等同于界面销毁：取消 ViewModel 的协程，后面的测试不会被它抢着处理 */
    private fun clearVm() {
        val m = androidx.lifecycle.ViewModel::class.java.declaredMethods.first { it.name.startsWith("clear") && it.parameterCount == 0 }
        m.isAccessible = true; m.invoke(vm)
    }

    private fun w(id: String, date: String, vararg ex: Exercise) =
        Workout(id = id, date = date, parts = listOf("胸"), exercises = ex.toList(), createdAt = System.currentTimeMillis().toDouble())
    private fun rows() = runBlocking { AppDatabase.get(app).dao().getAllWorkouts().mapNotNull { it.toModel() } }
    private fun pump(s: Service, id: Int = 1) {
        while (true) { val i = Shadows.shadowOf(app).nextStartedService ?: break; s.onStartCommand(i, 0, id); drain(2) }
    }

    @Test fun r01_midnight_backgroundAndReturn_keepsWorkout() {
        repo.setActiveWorkout(w("mid", Day.add(Day.today, -1), Exercise(name = "卧推", sets = listOf(SetRow(w = "90", r = "8", done = true)))), false, true)
        vm.flushDraftImmediately(); vm.refreshActiveDraftFromDisk(); drain()
        assertNotNull("跨零点后训练应仍在", repo.activeDraft.value)
    }
    @Test fun r02_emptyNewWorkout_afterPermissionDialog_stillEditable() {
        vm.openNewOrTodayWorkoutSheet(listOf("胸")); drain()
        assertNotNull(repo.activeDraft.value)
        vm.refreshActiveDraftFromDisk(); drain()
        vm.updateDraft { it.copy(exercises = it.exercises + Exercise(name = "卧推", sets = listOf(SetRow()))) }; drain()
        assertEquals("加动作应生效", 1, vm.uiState.value.activeDraft?.exercises?.size)
    }
    @Test fun r03_afterSave_background_noGhostDraft() {
        repo.setActiveWorkout(w("done", Day.today, Exercise(name = "卧推", sets = listOf(SetRow(w = "90", r = "8", done = true)))), false, true); drain()
        vm.saveAndCloseLogSheet(); vm.confirmPendingSummary(); awaitUntil { rows().size == 1 }; drain()
        assertEquals(1, rows().size)
        vm.flushDraftImmediately(); vm.refreshActiveDraftFromDisk(); drain()
        assertFalse("保存完切后台不应又变成有草稿", vm.uiState.value.hasDraft)
    }
    @Test fun r04_editOldWorkout_doesNotDestroyTodayDraft() {
        val old = w("old", Day.add(Day.today, -3), Exercise(name = "深蹲", sets = listOf(SetRow(w = "100", r = "5", done = true))))
        runBlocking { AppDatabase.get(app).dao().upsertWorkout(old.toEntity()) }
        repo.setActiveWorkout(w("today", Day.today, Exercise(name = "卧推", sets = listOf(SetRow(w = "90", r = "8", done = true)))), false, true); drain()
        vm.dismissLogSheet(); drain()
        vm.openExistingWorkoutSheet(old); vm.updateDraft { it.copy(note = "改一下") }; vm.dismissLogSheet(); drain()
        vm.flushDraftImmediately(); vm.refreshActiveDraftFromDisk(); drain()
        assertEquals("今天的草稿应还在", "today", repo.activeDraft.value?.id)
    }
    @Test fun r05_cardioPauseFromApp_staysPaused() {
        vm.startCardioSession(CardioSportKind.RUN, CardioMode.FREE, 30, CardioIntervalConfig())
        val s = Robolectric.buildService(CardioTimerService::class.java).create().get(); pump(s)
        assertTrue(CardioTimerService.state.value.active)
        vm.toggleCardioPause()
        assertTrue(CardioTimerService.state.value.paused)
        pump(s)
        assertTrue("服务处理完后应仍是暂停", CardioTimerService.state.value.paused)
    }
    private fun title(): String {
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val n = Shadows.shadowOf(nm).getNotification(RestTimerService.NOTIF_ONGOING_ID)
        return n?.extras?.getCharSequence(Notification.EXTRA_TITLE).toString() + " | " + n?.extras?.getCharSequence(Notification.EXTRA_TEXT)
    }
    @Test fun r06_editingDuringRest_updatesNotification() {
        val s = Robolectric.buildService(RestTimerService::class.java).create().get()
        RestTimerService.start(app, 90, "卧推", true, EntryFlowLogic.NextRestInfo("e", "s2", null, "卧推", "2", 2, 3, "90 kg", "90", 8)); pump(s)
        val foreground = Shadows.shadowOf(s).lastForegroundNotification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertTrue(foreground, foreground.contains("90 kg"))
        RestTimerService.updateNext(app, EntryFlowLogic.NextRestInfo("e", "s2", null, "卧推", "2", 2, 3, "100 kg", "100", 5)); pump(s)
        assertEquals("100 kg", RestTimerService.state.value.nextWeight)
        assertTrue("通知应改成 100 kg，实际: " + title() + " / 前台: " + Shadows.shadowOf(s).lastForegroundNotification.extras.getCharSequence(Notification.EXTRA_TEXT), title().contains("100 kg"))
    }
    @Test fun r07_timedSet_notificationNumberEqualsStored() {
        val ex = Exercise(name = "平板支撑", sets = listOf(SetRow(), SetRow()))
        val fmt: (Exercise, Int, EntryFlowLogic.ResolvedSetTarget) -> String? = { e, si, r -> TimedExercise.restDisplay(TimedExercise.resolvedTargetSeconds(si, e.sets, null), r.weightDisplay, true) }
        val shown = EntryFlowLogic.nextRestInfo(listOf(ex), ex.localId, timedFormatter = fmt).targetLine(true)
        val res = EntryFlowLogic.completeSetFromNotification(listOf(ex), ex.localId, ex.sets[0].localId, isTimedExercise = { true }, timedFormatter = fmt)!!
        assertEquals("通知写的是 $shown", "60", res.updatedExercises[0].sets[0].r)
    }
    @Test fun r08_weightUndo_keepsNewValue() {
        vm.logWeightKg(80.0); awaitUntil { weightOn(Day.today) == 80.0 }
        vm.deleteWeight(Day.today); awaitUntil { weightOn(Day.today) == null }
        vm.logWeightKg(75.0); awaitUntil { weightOn(Day.today) == 75.0 }; vm.uiState.value.progressUndoItem!!.restore(); drain()
        assertEquals(75.0, vm.uiState.value.weights.first { it.date == Day.today }.kg, 0.001)
    }
    @Test fun r09_clearDraftUndo_keepsNewlyEntered() {
        vm.openNewOrTodayWorkoutSheet(listOf("胸")); vm.updateDraft { it.copy(exercises = listOf(Exercise(name = "卧推", sets = listOf(SetRow(w = "90", r = "8"))))) }; drain()
        vm.clearDraftWithUndo(); drain()
        vm.updateDraft { it.copy(exercises = it.exercises + Exercise(name = "飞鸟", sets = listOf(SetRow(w = "12", r = "12")))) }; drain()
        vm.uiState.value.logUndoItem!!.restore(); drain()
        assertTrue(repo.activeDraft.value!!.exercises.any { it.name == "飞鸟" })
    }
    @Test fun r10_clearData_undoRestoresTodayDraft() {
        repo.setActiveWorkout(w("d", Day.today, Exercise(name = "卧推", sets = listOf(SetRow(w = "90", r = "8", done = true)))), false, true); drain()
        var snap: com.kaigreen.xtraining.ui.ClearDataUndoSnapshot? = null
        vm.clearSelectedData(true, false, false) { snap = it }; awaitUntil { snap != null }
        assertNotNull("清空数据 20 秒内没有完成", snap)
        assertNull("清空后草稿应已删除", repo.activeDraft.value)
        vm.restoreClearedData(snap!!); awaitUntil { repo.activeDraft.value != null }
        assertEquals("d", ActiveWorkoutRepository.get(app).refreshFromDisk()?.id)
    }
    @Test fun r11_cardioEndFromNotification_withoutUi_isSaved() {
        job.cancel()
        CardioTimerService.persistAndPublish(app, CardioSessionState(active = true, sessionId = "x", sport = CardioSportKind.RUN, mode = CardioMode.FREE, startedWallMs = System.currentTimeMillis() - 2_400_000L, startedElapsedMs = 0L))
        // 界面已销毁：不让 ViewModel 收到（取消它的 scope）
        clearVm(); drain()
        val s = Robolectric.buildService(CardioTimerService::class.java).create().get()
        s.onStartCommand(android.content.Intent(app, CardioTimerService::class.java).setAction(CardioTimerService.ACTION_END_FROM_NOTIF), 0, 1); drain()
        // 重新打开 App：新的 ViewModel 从磁盘补存这段有氧
        CardioTimerService.forgetInMemoryForTest()
        vm = XTrainingViewModel(app); job = GlobalScope.launch { vm.uiState.collect {} }; awaitUntil { rows().isNotEmpty() }; drain()
        val saved = rows().single()
        assertEquals("40", saved.exercises.single().sets.single().min)
        assertEquals(Day.today, saved.date)
    }
    @Test fun r12_notificationComplete_whileEditingOldWorkout_doesNotTouchOld() {
        val old = w("old", Day.add(Day.today, -3), Exercise(name = "深蹲", sets = listOf(SetRow(w = "100", r = "5"))))
        val today = w("today", Day.today, Exercise(name = "卧推", sets = listOf(SetRow(w = "90", r = "8", done = true), SetRow())))
        repo.setActiveWorkout(today, false, true); drain()
        vm.openExistingWorkoutSheet(old)
        repo.completeSetFromNotification(today.exercises[0].localId, today.exercises[0].sets[1].localId, fallbackWeightKg = "90", fallbackReps = 8)
        assertNotEquals("旧训练不该被打勾", true, repo.activeDraft.value!!.exercises[0].sets[0].done)
    }
    @Test fun r13_reopenSheet_highlightMatchesRestBar() {
        val a = Exercise(name = "卧推", sets = listOf(SetRow(w = "90", r = "8"))); val b = Exercise(name = "深蹲", sets = listOf(SetRow(w = "100", r = "5"), SetRow(w = "100", r = "5")))
        repo.setActiveWorkout(w("d", Day.today, a, b), false, true); drain()
        vm.toggleSetDone(b.localId, b.sets[0].localId); val s = Robolectric.buildService(RestTimerService::class.java).create().get(); pump(s); drain()
        assertEquals(vm.uiState.value.activeSetId, vm.uiState.value.restTimer.nextSetId)
        vm.dismissLogSheet(); drain(); vm.openNewOrTodayWorkoutSheet(); drain()
        assertEquals("高亮与休息条应一致", vm.uiState.value.restTimer.nextSetId, vm.uiState.value.activeSetId)
    }

    @Test fun r14_clearDataUndo_keepsWeightLoggedAfterClearing() {
        vm.logWeightKg(80.0); vm.logWeightKg(79.0, date = "2026-01-05"); awaitUntil { weightOn(Day.today) == 80.0 && weightOn("2026-01-05") == 79.0 }
        var snap: com.kaigreen.xtraining.ui.ClearDataUndoSnapshot? = null
        vm.clearSelectedData(false, true, false) { snap = it }; awaitUntil { snap != null && vm.uiState.value.weights.isEmpty() }
        vm.logWeightKg(75.0); awaitUntil { weightOn(Day.today) == 75.0 }
        vm.restoreClearedData(snap!!); awaitUntil { weightOn("2026-01-05") != null }
        val byDay = vm.uiState.value.weights.associate { it.date to it.kg }
        assertEquals("清空后新记的保留", 75.0, byDay.getValue(Day.today), 0.001)
        assertEquals("清掉的旧记录回来", 79.0, byDay.getValue("2026-01-05"), 0.001)
    }

    @Test fun r15_newRecord_neverShownTogetherWithDown() {
        // 重量破纪录，但次数掉太多、力量分退步：不算 PR，和记录页的「退步」一致
        val prev = Exercise(name = "卧推", sets = listOf(SetRow(w = "80", r = "10", done = true)))
        val heavierButWorse = Exercise(name = "卧推", sets = listOf(SetRow(w = "82.5", r = "2", done = true)))
        val better = Exercise(name = "卧推", sets = listOf(SetRow(w = "82.5", r = "10", done = true)))
        assertFalse(ProgressJudge.isNewRecord(ProgressJudge.best(heavierButWorse.sets), ProgressJudge.best(prev.sets), 80.0))
        assertTrue(ProgressJudge.isNewRecord(ProgressJudge.best(better.sets), ProgressJudge.best(prev.sets), 80.0))
    }
}
