package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.RestAlertLogic
import com.kaigreen.xtraining.ui.log.EntryFlowLogic
import com.kaigreen.xtraining.ui.log.WorkoutSummary
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TimedSummaryTest {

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

    // ---- 1. TimedExercise.isTimed 默认规则与自定义优先 ----

    @Test
    fun isTimedDefaultsAndCustomOverride() {
        assertTrue(TimedExercise.isTimed("平板支撑"))
        assertTrue(TimedExercise.isTimed("侧平板"))
        assertTrue(TimedExercise.isTimed("Plank"))
        assertTrue(TimedExercise.isTimed("靠墙静蹲"))
        assertTrue(TimedExercise.isTimed("Dead Hang"))

        assertFalse(TimedExercise.isTimed("悬垂举腿"))
        assertFalse(TimedExercise.isTimed("Plank Row"))
        assertFalse(TimedExercise.isTimed("俯卧撑"))
        assertFalse(TimedExercise.isTimed("卧推"))
        assertFalse(TimedExercise.isTimed("跑步"))
        assertFalse(TimedExercise.isTimed("自定义静力动作"))

        val custom = mapOf("卧推" to true, "平板支撑" to false, "自定义静力动作" to true)
        assertTrue(TimedExercise.isTimed("卧推", custom))
        assertFalse(TimedExercise.isTimed("平板支撑", custom))
        assertTrue(TimedExercise.isTimed("自定义静力动作", custom))
    }

    // ---- 2. 时长格式化与目标秒数顺序 ----

    @Test
    fun timedFormattingTargetPriorityAndPlayVsCheck() {
        assertEquals("1:05", TimedExercise.text(65.0))
        assertEquals("0:00", TimedExercise.text(0.0))
        assertEquals("1:00", TimedExercise.text(60.0))
        assertEquals("0:00", TimedExercise.text(-5.0))
        assertEquals("2:05", TimedExercise.text(125.4))

        // 目标顺序：本组已填 → 上次同一组 → 这次的上一组 → 60 秒
        assertEquals(45, TimedExercise.resolvedTargetSeconds(1, listOf(SetRow(r = "90"), SetRow(r = "45")), SetRow(r = "70")))
        assertEquals(70, TimedExercise.resolvedTargetSeconds(1, listOf(SetRow(r = "90"), SetRow(r = "")), SetRow(r = "70")))
        assertEquals(85, TimedExercise.resolvedTargetSeconds(1, listOf(SetRow(r = "85"), SetRow(r = "")), null))
        assertEquals(60, TimedExercise.resolvedTargetSeconds(0, listOf(SetRow(r = "")), null))

        // 预填秒数未亲手输显示播放；亲手输过才显示勾选
        val prefilled = SetRow(w = "", r = "60", done = false)
        assertFalse(TimedExercise.showsCheckInsteadOfPlay(prefilled, isRunning = false, typedTimedSetIds = emptySet()))
        assertTrue(TimedExercise.showsCheckInsteadOfPlay(prefilled, isRunning = false, typedTimedSetIds = setOf(prefilled.localId)))
        assertFalse(TimedExercise.showsCheckInsteadOfPlay(prefilled, isRunning = true, typedTimedSetIds = setOf(prefilled.localId)))
    }

    // ---- 3. 计时动作不进总重量、不进力量判定、任何地方不写成「60 次」 ----

    @Test
    fun timedExcludedFromVolumeOverloadAndNeverShownAsReps() {
        val bench = Exercise(name = "卧推", sets = listOf(SetRow(w = "100", r = "8", done = true))) // 800 kg
        val weightedPlank = Exercise(name = "平板支撑", sets = listOf(SetRow(w = "20", r = "60", done = true)))
        val plainPlank = Exercise(name = "侧平板", sets = listOf(SetRow(w = "", r = "60", done = true), SetRow(w = "", r = "55", done = true)))
        val workout = Workout(date = "2026-12-22", parts = listOf("胸", "腹肌"), exercises = listOf(bench, weightedPlank, plainPlank))

        assertEquals(800.0, workout.volume(), 0.001)
        assertEquals(800.0, AutoRest.effectiveVolumeKg(workout.exercises, isTimed = { TimedExercise.isTimed(it) }), 0.001)

        // 组摘要显示时长而非 × 60
        assertEquals("1:00 · 0:55", WU.setsSummary(plainPlank, inLb = false, isChinese = true))
        val weightedSummary = WU.setsSummary(weightedPlank, inLb = false, isChinese = true)
        assertTrue(weightedSummary.contains("1:00"))
        assertFalse(weightedSummary.contains("× 60"))

        // 休息条 / 通知 / 语音播报写「60 秒」，不是「60 次」
        val restInfo = EntryFlowLogic.nextRestInfo(
            exercises = listOf(Exercise(name = "平板支撑", sets = listOf(SetRow(w = "", r = "60", done = false)))),
            justDoneExId = null,
            timedFormatter = { ex, si, res ->
                if (!TimedExercise.isTimed(ex.name)) null
                else TimedExercise.restDisplay(TimedExercise.resolvedTargetSeconds(si, ex.sets, null), res.weightDisplay, true)
            }
        )
        assertEquals("60 秒", restInfo.targetLine(isChinese = true))
        assertNull(restInfo.nextReps)
        val spoken = RestAlertLogic.speechText(restInfo.displayExercise, restInfo.nextWeight, restInfo.nextReps, isChinese = true)
        assertTrue(spoken.contains("60 秒"))
        assertFalse(spoken.contains("60 次"))

        // OverloadEngine 不把计时动作算进力量摘要
        val absSummaries = OverloadEngine.summariesForPart(
            workouts = listOf(workout),
            part = "腹肌",
            globalLb = false,
            perExerciseUnit = false,
            exerciseUnits = emptyMap()
        )
        assertTrue(absSummaries.isEmpty())
    }

    // ---- 4. 平板支撑记 60 秒 → 导出 → iOS 格式里 r 是 "60"，min 为空 ----

    @Test
    fun plankExportToIosBackupStoresSecondsInRAndEmptyMin() {
        val plankWorkout = Workout(
            id = "w-plank",
            date = "2026-12-22",
            parts = listOf("腹肌"),
            exercises = listOf(
                Exercise(name = "平板支撑", sets = listOf(SetRow(w = "", r = "60", min = "", done = true)))
            )
        )
        val exported = BackupCodec.exportBackup(listOf(plankWorkout), emptyList())
        val imported = BackupCodec.importBackup(exported, emptyList(), emptyList())
        assertEquals(1, imported.newWorkouts.size)
        val set = imported.newWorkouts[0].exercises[0].sets[0]
        assertEquals("60", set.r)
        assertEquals("", set.min)
        assertEquals(true, set.done)
    }

    // ---- 5. 计时中进程重启与改系统时间，时间仍正确 ----

    @Test
    fun activeTimedRunSurvivesProcessRestartAndHandlesClockChanges() {
        val dir = tempFolder.newFolder("timed_restart")
        val prefs = MemoryPrefs()
        val store1 = EntryDraftStore(dir, prefs)
        val repo1 = ActiveWorkoutRepository(store1)

        val set1 = SetRow(w = "", r = "", done = false)
        val ex = Exercise(name = "平板支撑", sets = listOf(set1))
        val draft = Workout(id = "w-timed-1", date = "2026-12-22", parts = listOf("腹肌"), exercises = listOf(ex))
        repo1.setActiveWorkout(draft, editingExisting = false, persistDraftNow = true)

        val run = ActiveTimedRun(
            exId = ex.localId,
            setId = set1.localId,
            exerciseName = "平板支撑",
            startedWallMs = 1_700_000_000_000L,
            startedElapsedMs = 500_000L,
            targetSec = 60
        )
        repo1.setActiveTimedRun(run, persistDraftNow = true)

        // 模拟进程被杀重建 Repository
        val repo2 = ActiveWorkoutRepository(EntryDraftStore(dir, prefs))
        val restoredRun = repo2.activeTimedRun.value
        assertNotNull(restoredRun)
        assertEquals(set1.localId, restoredRun!!.setId)

        // 场景 A：35 秒后系统墙上时间被人调慢了 10 分钟，单调时钟未倒退 → 仍准确算出 35 秒
        assertEquals(
            35,
            restoredRun.elapsedSeconds(
                nowWallMs = 1_700_000_000_000L - 600_000L,
                nowElapsedMs = 535_000L
            )
        )

        // 场景 B：手机重启导致 elapsedRealtime 归零（小于 startedElapsedMs）→ 回退用墙上时间算出 42 秒
        assertEquals(
            42,
            restoredRun.elapsedSeconds(
                nowWallMs = 1_700_000_042_000L,
                nowElapsedMs = 10_000L
            )
        )

        // 场景 C：极端负值钳位 0
        assertEquals(
            0,
            restoredRun.elapsedSeconds(
                nowWallMs = 1_699_999_000_000L,
                nowElapsedMs = 10_000L
            )
        )

        // 停止并保存计时结果到 SetRow.r
        val done = repo2.stopTimedRunAndComplete(
            nowWallMs = 1_700_000_065_000L,
            nowElapsedMs = 565_000L,
            today = "2026-12-22"
        )
        assertNotNull(done)
        assertNull(repo2.activeTimedRun.value)
        val savedSet = repo2.activeDraft.value!!.exercises[0].sets[0]
        assertEquals("65", savedSet.r)
        assertTrue(savedSet.isDone)
    }

    // ---- 6. WorkoutSummary.shouldPresent / build / 3 小时后再看时长不变 ----

    @Test
    fun workoutSummaryBuildCheckedModePRAndFrozenDurationAfter3Hours() {
        val today = "2026-12-22"
        val prevDay = "2026-12-18"
        val startSec = 1_710_000_000.0
        val finishSec = startSec + 55 * 60.0 // 55 分钟

        val prev = Workout(
            id = "prev-chest",
            date = prevDay,
            parts = listOf("胸", "腹肌"),
            createdAt = (startSec - 4 * 86400) * 1000.0,
            editedAt = (startSec - 4 * 86400) + 50 * 60.0,
            exercises = listOf(
                Exercise(
                    name = "卧推",
                    sets = listOf(
                        SetRow(w = "90", r = "8", done = true),
                        SetRow(w = "90", r = "8", done = true),
                        SetRow(w = "140", r = "5", done = false) // 未打勾不进历史最佳
                    )
                ),
                Exercise(name = "平板支撑", sets = listOf(SetRow(w = "", r = "60", done = true)))
            )
        )

        val todayW = Workout(
            id = "today-chest",
            date = today,
            parts = listOf("胸", "腹肌"),
            createdAt = startSec * 1000.0,
            editedAt = finishSec,
            exercises = listOf(
                Exercise(
                    name = "卧推",
                    sets = listOf(
                        SetRow(w = "95", r = "8", done = true),  // 760 kg
                        SetRow(w = "95", r = "8", done = true),  // 760 kg
                        SetRow(w = "200", r = "10", done = false) // 预填未打勾，不能算入
                    )
                ),
                Exercise(
                    name = "平板支撑",
                    sets = listOf(SetRow(w = "10", r = "65", done = true)) // 计时 PR，不进总重量
                )
            )
        )

        // shouldPresent 边界
        assertTrue(WorkoutSummary.shouldPresent(todayW, doneDays = emptySet(), today = today))
        assertFalse(WorkoutSummary.shouldPresent(todayW, doneDays = setOf(today), today = today))
        assertFalse(WorkoutSummary.shouldPresent(todayW.copy(date = prevDay), doneDays = emptySet(), today = today))
        val cardioOnly = Workout(date = today, parts = listOf("有氧"), exercises = listOf(Exercise(name = "跑步", sets = listOf(SetRow(min = "30")))))
        assertFalse(WorkoutSummary.shouldPresent(cardioOnly, doneDays = emptySet(), today = today))

        // 构建小结
        val summary = WorkoutSummary.build(todayW, history = listOf(prev), endSec = finishSec, isChinese = true)
        assertEquals("胸，练完了", summary.title)
        assertEquals(3, summary.doneSets)
        assertEquals(4, summary.totalSets)
        assertEquals(1520.0, summary.volumeKg, 0.001)
        assertEquals(55, summary.minutes)
        assertEquals(2, summary.prCount) // 卧推 PR + 平板支撑计时 PR
        assertEquals("95 kg × 8", summary.rows[0].bestText)
        assertEquals("新纪录", summary.rows[0].deltaText)
        assertEquals("10kg · 1:05", summary.rows[1].bestText)
        assertEquals("新纪录", summary.rows[1].deltaText)
        assertEquals(1.0, summary.partLevel["胸"] ?: 0.0, 0.001)
        assertEquals(0.35, summary.partLevel["手臂"] ?: 0.0, 0.001)
        assertFalse(summary.showBackFigure)

        // 3 小时后从首页以只读模式（endSec = workout.editedAt）再看小结，时长仍为 55 分钟不变
        val laterSummary = WorkoutSummary.build(todayW, history = listOf(prev), endSec = todayW.editedAt, isChinese = true)
        assertEquals(55, laterSummary.minutes)

        // 超过 300 分钟或拿不到时不估数，返回 null
        assertNull(TimedExercise.workoutMinutes(startMs = startSec * 1000.0, endSec = startSec + 301 * 60.0))
        assertNull(TimedExercise.workoutMinutes(startMs = 0.0, endSec = finishSec))
    }

    @Test
    fun backWorkoutShowsBackBodyFigure() {
        val backW = Workout(
            date = "2026-12-22",
            parts = listOf("背"),
            exercises = listOf(Exercise(name = "高位下拉", sets = listOf(SetRow(w = "65", r = "10", done = true))))
        )
        val summary = WorkoutSummary.build(backW, history = emptyList(), endSec = 0.0, isChinese = true)
        assertTrue(summary.showBackFigure)
        assertNull(summary.prev)
    }
}
