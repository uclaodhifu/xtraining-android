package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.ActiveWorkoutRepository
import com.kaigreen.xtraining.data.BackupCodec
import com.kaigreen.xtraining.data.EntryDraftStore
import com.kaigreen.xtraining.data.RestVoiceMode
import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.SetRow
import com.kaigreen.xtraining.model.Workout
import com.kaigreen.xtraining.service.RestAlertLogic
import com.kaigreen.xtraining.service.RestTimerState
import com.kaigreen.xtraining.ui.log.EntryFlowLogic
import com.kaigreen.xtraining.ui.theme.SwipeToDeleteMath
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EntryFlowAndRestTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class MemoryPrefs : EntryDraftStore.PrefsAdapter {
        private var hasDraftFlag = false
        private var draftDay: String? = null
        override fun getBoolean(key: String, def: Boolean): Boolean = hasDraftFlag
        override fun getString(key: String, def: String?): String? = draftDay
        override fun putDraftMeta(hasDraft: Boolean, day: String?) {
            hasDraftFlag = hasDraft
            draftDay = day
        }
    }

    // ---- 1. 休息信息：同动作、换动作、全练完、休息中增删改不改倒计时结束时间 ----

    @Test
    fun nextRestInfoSameExerciseSwitchExerciseAndAllDone() {
        val s1 = SetRow(w = "80", r = "10", done = true)
        val s2 = SetRow(w = "", r = "", done = false)
        val s3 = SetRow(w = "60", r = "12", done = false)
        val ex1 = Exercise(name = "卧推", sets = listOf(s1, s2))
        val ex2 = Exercise(name = "蝴蝶机夹胸", sets = listOf(s3))
        val prevBench = listOf(SetRow(w = "80", r = "10"), SetRow(w = "82.5", r = "8"))

        // 同动作下一组：nextExercise 为 null，但 displayExercise 有值，取值来自上次同组提示
        val same = EntryFlowLogic.nextRestInfo(
            exercises = listOf(ex1, ex2),
            justDoneExId = ex1.localId,
            historyPrevSets = { if (it == "卧推") prevBench else null }
        )
        assertFalse(same.allSetsDone)
        assertNull(same.nextExercise)
        assertEquals("卧推", same.displayExercise)
        assertEquals(s2.localId, same.nextSetId)
        assertEquals("2", same.nextSetLabel)
        assertEquals("82.5 kg", same.nextWeight)
        assertEquals(8, same.nextReps)
        assertEquals("82.5 kg × 8", same.targetLine(isChinese = true))

        // 换动作：ex1 全部做完 → nextExercise 指向 ex2
        val ex1Done = ex1.copy(sets = listOf(s1, s2.copy(w = "82.5", r = "8", done = true)))
        val switched = EntryFlowLogic.nextRestInfo(
            exercises = listOf(ex1Done, ex2),
            justDoneExId = ex1.localId
        )
        assertFalse(switched.allSetsDone)
        assertEquals("蝴蝶机夹胸", switched.nextExercise)
        assertEquals("蝴蝶机夹胸", switched.displayExercise)
        assertEquals("1", switched.nextSetLabel)
        assertEquals("60 kg", switched.nextWeight)
        assertEquals(12, switched.nextReps)

        // 全练完
        val ex2Done = ex2.copy(sets = listOf(s3.copy(done = true)))
        val allDone = EntryFlowLogic.nextRestInfo(
            exercises = listOf(ex1Done, ex2Done),
            justDoneExId = ex2.localId
        )
        assertTrue(allDone.allSetsDone)
        assertNull(allDone.nextSetId)
    }

    @Test
    fun updateRestNextInfoKeepsEndAtMsUnchanged() {
        val originalEnd = 1_800_000_090_000L
        val state = RestTimerState(
            running = true,
            fromTrigger = true,
            totalSec = 90,
            remainingSec = 65,
            exerciseName = "卧推",
            endAtMs = originalEnd,
            displayExercise = "卧推",
            nextWeight = "80 kg",
            nextReps = 8
        )
        val updated = state.copy(
            displayExercise = "上斜卧推",
            nextExercise = "上斜卧推",
            nextWeight = "70 kg",
            nextReps = 10
        )
        assertEquals(originalEnd, updated.endAtMs)
        assertEquals(65, updated.remainingSec)
        assertEquals("上斜卧推", updated.displayExercise)
    }

    @Test
    fun uncheckedAutoRestTriggerExcludesSetUntilRecheckedOrCanceled() {
        val s1 = SetRow(w = "80", r = "10", done = false) // 填了次数但没打勾触发休息
        val s2 = SetRow(w = "80", r = "", done = false)
        val ex = Exercise(name = "卧推", sets = listOf(s1, s2))

        val autoTrigger = EntryFlowLogic.RestTrigger(ex.localId, s1.localId, byCheck = false)
        val activeAfterAuto = EntryFlowLogic.currentActiveSetId(
            exercises = listOf(ex),
            lastDoneExerciseId = ex.localId,
            trigger = autoTrigger,
            autoRestFired = setOf(s1.localId)
        )
        assertEquals(s2.localId, activeAfterAuto)

        // 若是打勾后又取消勾（byCheck = true），必须回到 s1
        val checkTrigger = EntryFlowLogic.RestTrigger(ex.localId, s1.localId, byCheck = true)
        val activeAfterUncheck = EntryFlowLogic.currentActiveSetId(
            exercises = listOf(ex),
            lastDoneExerciseId = ex.localId,
            trigger = checkTrigger,
            autoRestFired = setOf(s1.localId)
        )
        assertEquals(s1.localId, activeAfterUncheck)
    }

    // ---- 2. 通知显示数 = 点完成存进去的数；连点两次只完成一组；Activity 回收后从通知完成数据不丢 ----

    @Test
    fun notificationCompleteMatchesDisplayedValuesIsIdempotentAndSurvivesProcessDeath() {
        val dir = tempFolder.newFolder("notif_repo")
        val prefs = MemoryPrefs()
        val store1 = EntryDraftStore(dir, prefs)
        val repo1 = ActiveWorkoutRepository(store1)

        val s1 = SetRow(w = "90", r = "8", done = true)
        val s2 = SetRow(w = "", r = "", done = false)
        val s3 = SetRow(w = "", r = "", done = false)
        val ex = Exercise(name = "深蹲", sets = listOf(s1, s2, s3))
        val draft = Workout(id = "w-notif", date = "2026-12-22", parts = listOf("腿"), exercises = listOf(ex))

        // 保存到草稿并验证 localId 持久化且不进互导备份
        repo1.setActiveWorkout(draft, editingExisting = false, persistDraftNow = true)
        val backupJson = BackupCodec.exportBackup(listOf(draft), emptyList())
        assertFalse("Backup JSON must not contain localId", backupJson.contains(s2.localId))

        val prevHistory = listOf(
            SetRow(w = "90", r = "8"),
            SetRow(w = "95", r = "6"),
            SetRow(w = "95", r = "6")
        )
        val shownInNotif = EntryFlowLogic.nextRestInfo(
            exercises = draft.exercises,
            justDoneExId = ex.localId,
            historyPrevSets = { prevHistory }
        )
        assertEquals(s2.localId, shownInNotif.nextSetId)
        assertEquals("95 kg", shownInNotif.nextWeight)
        assertEquals(6, shownInNotif.nextReps)

        // 模拟界面/进程被回收：重新构造全新 Repository（内存中 activeDraft 先由磁盘读出）
        val repoAfterKill = ActiveWorkoutRepository(EntryDraftStore(dir, prefs))
        val loadedBefore = repoAfterKill.activeDraft.value
        assertNotNull(loadedBefore)
        assertEquals(s2.localId, loadedBefore!!.exercises[0].sets[1].localId)

        // 第一次点通知「完成这组」
        val first = repoAfterKill.completeSetFromNotification(
            expectedExerciseId = shownInNotif.nextExerciseId,
            expectedSetId = shownInNotif.nextSetId,
            fallbackWeightKg = shownInNotif.nextWeightKg,
            fallbackReps = shownInNotif.nextReps,
            today = "2026-12-22",
            historyPrevSets = { prevHistory }
        )
        assertNotNull(first)
        assertEquals(s2.localId, first!!.completedSetId)
        assertEquals(s3.localId, first.nextInfo.nextSetId)

        // 连点第二次「完成这组」（同一个 setId）必须被幂等忽略，不能误完成 s3
        val second = repoAfterKill.completeSetFromNotification(
            expectedExerciseId = shownInNotif.nextExerciseId,
            expectedSetId = shownInNotif.nextSetId,
            fallbackWeightKg = shownInNotif.nextWeightKg,
            fallbackReps = shownInNotif.nextReps,
            today = "2026-12-22",
            historyPrevSets = { prevHistory }
        )
        assertNull(second)

        // 重新打开 App 从磁盘读草稿：s2 已打勾且值与通知一致（95 / 6），s3 仍未打勾
        val reopened = EntryDraftStore(dir, prefs).load("2026-12-22")
        assertNotNull(reopened)
        val sets = reopened!!.exercises[0].sets
        assertEquals("95", sets[1].w)
        assertEquals("6", sets[1].r)
        assertTrue(sets[1].isDone)
        assertFalse(sets[2].isDone)
    }

    // ---- 3. 删组再撤销：位置/id/done/tag/挂片全保留；中间改了别的组不丢；动作已删不崩 ----

    @Test
    fun deleteSetAndUndoPreservesAttributesAndConcurrentEdits() {
        val s0 = SetRow(w = "40", r = "12", done = true, tag = "W")
        val s1 = SetRow(w = "70", r = "8", done = true, tag = "D", p = listOf(2, 1))
        val s2 = SetRow(w = "70", r = "8", done = false, p = listOf(2, 1))
        val ex = Exercise(name = "上斜卧推", sets = listOf(s0, s1, s2))

        val deleted = EntryFlowLogic.deleteSet(
            exercises = listOf(ex),
            autoRestFired = setOf(s0.localId, s1.localId),
            exId = ex.localId,
            setId = s1.localId,
            isChinese = true
        )
        assertNotNull(deleted)
        val (afterDelete, firedAfterDelete, undo) = deleted!!
        assertEquals(2, afterDelete[0].sets.size)
        assertFalse(s1.localId in firedAfterDelete)

        // 撤销窗口内用户修改了另一组（s2 改为 75kg × 10）
        val editedDuringWindow = listOf(
            afterDelete[0].copy(
                sets = listOf(
                    afterDelete[0].sets[0],
                    afterDelete[0].sets[1].copy(w = "75", r = "10")
                )
            )
        )

        // 点撤销：s1 回到 index 1，所有属性（localId, done, tag, p）原样保留，且 s2 的新修改还在
        val (restored, restoredFired) = EntryFlowLogic.restoreSet(
            token = undo.token,
            exercises = editedDuringWindow,
            autoRestFired = firedAfterDelete
        )
        val sets = restored[0].sets
        assertEquals(3, sets.size)
        assertEquals(s1.localId, sets[1].localId)
        assertEquals("70", sets[1].w)
        assertEquals("8", sets[1].r)
        assertTrue(sets[1].isDone)
        assertEquals("D", sets[1].tag)
        assertEquals(listOf(2, 1), sets[1].p)
        assertTrue(s1.localId in restoredFired)
        // 中间新填的数没有被旧快照覆盖
        assertEquals("75", sets[2].w)
        assertEquals("10", sets[2].r)

        // 动作已被删时再点删组撤销：安全返回，不崩溃
        val (safeList, _) = EntryFlowLogic.restoreSet(
            token = undo.token,
            exercises = emptyList(),
            autoRestFired = emptySet()
        )
        assertTrue(safeList.isEmpty())
    }

    @Test
    fun deleteExerciseAndUndoRestoresAtOriginalIndex() {
        val ex1 = Exercise(name = "卧推", sets = listOf(SetRow(w = "80", r = "8", done = true)))
        val ex2 = Exercise(name = "深蹲", sets = listOf(SetRow(w = "100", r = "6")))
        val deleted = EntryFlowLogic.deleteExercise(listOf(ex1, ex2), setOf(ex1.sets[0].localId), ex1.localId, true)!!
        assertEquals(1, deleted.first.size)
        assertEquals("深蹲", deleted.first[0].name)

        val (restored, fired) = EntryFlowLogic.restoreExercise(deleted.third.token, deleted.first, deleted.second)
        assertEquals(2, restored.size)
        assertEquals("卧推", restored[0].name)
        assertEquals(ex1.localId, restored[0].localId)
        assertTrue(ex1.sets[0].localId in fired)
    }

    // ---- 4. 滑动被取消时不删 ----

    @Test
    fun swipeToDeleteCancelNeverDeletesAndRespects55PercentThreshold() {
        assertEquals(
            SwipeToDeleteMath.Outcome.CLOSE,
            SwipeToDeleteMath.resolveEnd(offsetX = -300f, rowWidthPx = 400f, revealWidthPx = 80f, wasCancelled = true)
        )
        assertEquals(
            SwipeToDeleteMath.Outcome.DELETE,
            SwipeToDeleteMath.resolveEnd(offsetX = -220f, rowWidthPx = 400f, revealWidthPx = 80f, wasCancelled = false)
        )
        assertEquals(
            SwipeToDeleteMath.Outcome.OPEN,
            SwipeToDeleteMath.resolveEnd(offsetX = -60f, rowWidthPx = 400f, revealWidthPx = 80f, wasCancelled = false)
        )
        assertEquals(
            SwipeToDeleteMath.Outcome.CLOSE,
            SwipeToDeleteMath.resolveEnd(offsetX = -20f, rowWidthPx = 400f, revealWidthPx = 80f, wasCancelled = false)
        )
        assertTrue(SwipeToDeleteMath.crossedDeleteThreshold(prevOffsetX = -210f, newOffsetX = -221f, rowWidthPx = 400f))
        assertFalse(SwipeToDeleteMath.crossedDeleteThreshold(prevOffsetX = -225f, newOffsetX = -240f, rowWidthPx = 400f))
    }

    // ---- 5. 播报文字中英文；「仅耳机」没戴耳机时不出声 ----

    @Test
    fun restAlertVoiceModeAndBilingualSpeechText() {
        assertFalse(RestAlertLogic.shouldSound(RestVoiceMode.OFF, headphonesConnected = true))
        assertFalse(RestAlertLogic.shouldSound(RestVoiceMode.HEADPHONES, headphonesConnected = false))
        assertTrue(RestAlertLogic.shouldSound(RestVoiceMode.HEADPHONES, headphonesConnected = true))
        assertTrue(RestAlertLogic.shouldSound(RestVoiceMode.ALWAYS, headphonesConnected = false))

        assertEquals(
            "休息结束，下一组 卧推 60 公斤 8 次",
            RestAlertLogic.speechText("卧推", "60 kg", 8, isChinese = true)
        )
        assertEquals(
            "Rest is over. Next set, Bench Press, 135 pounds, 8 reps",
            RestAlertLogic.speechText("Bench Press", "135 lb", 8, isChinese = false)
        )
    }

    @Test
    fun leftButtonLabelMatchesState() {
        val empty = Workout(date = "2026-12-22")
        val nonEmpty = Workout(date = "2026-12-22", exercises = listOf(Exercise(name = "卧推", sets = listOf(SetRow()))))
        assertEquals("取消", EntryFlowLogic.leftButtonLabel(false, empty, true))
        assertEquals("Cancel", EntryFlowLogic.leftButtonLabel(false, empty, false))
        assertEquals("收起", EntryFlowLogic.leftButtonLabel(false, nonEmpty, true))
        assertEquals("Minimize", EntryFlowLogic.leftButtonLabel(false, nonEmpty, false))
        assertEquals("关闭", EntryFlowLogic.leftButtonLabel(true, nonEmpty, true))
        assertEquals("Close", EntryFlowLogic.leftButtonLabel(true, nonEmpty, false))
    }
}
