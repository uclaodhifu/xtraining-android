package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.CardioTimerService
import com.kaigreen.xtraining.service.RestTimerService
import com.kaigreen.xtraining.ui.log.ExercisePickerLogic
import com.kaigreen.xtraining.ui.start.StartTrainingLogic
import org.junit.Assert.*
import org.junit.Test

/**
 * PR 6 纯逻辑单元测试：
 * - 移植 iOS StartAddUndoTests.swift / TemplateAndHomeLayoutTests.swift 适用部分
 * - 「史密斯卧推」精确名字判重不被「卧推」隐藏 + 多选保序 + 历史自定义动作搜索
 * - 开始页模板/手动匹配/计时时长/没练过提示
 * - 有氧计时数学：暂停扣时、进程重启、间歇换段、自由 5 分钟一圈、目标到达判定
 * - 通知 ID 隔离（有氧 4102 != 组间休息 4101）
 * - 备份不含喝水和心情
 */
class StartAddCardioTest {

    // 1. 「史密斯卧推」搜得到，且绝不被已加入的「卧推」按 substring 判重藏掉
    @Test
    fun exercisePicker_exactDedup_smithBenchNotHiddenByBench() {
        val history = listOf(
            Workout(
                id = "h1",
                date = "2026-12-10",
                parts = listOf("胸"),
                exercises = listOf(Exercise(name = "史密斯卧推", sets = listOf(SetRow("70", "10"))))
            )
        )
        val candidates = ExercisePickerLogic.buildCandidates(history)
        val found = ExercisePickerLogic.filter(candidates, query = "史密斯卧推", filterPart = "全部")
        assertTrue("史密斯卧推必须能搜到", "史密斯卧推" in found)

        val existing = setOf("卧推")
        assertTrue(ExercisePickerLogic.isAlreadyAdded("卧推", existing))
        assertFalse("史密斯卧推不能被当成卧推判重", ExercisePickerLogic.isAlreadyAdded("史密斯卧推", existing))

        // 搜不到时允许新建
        assertTrue(ExercisePickerLogic.canCreateCustom("单臂地雷管推胸", candidates))
        assertFalse(ExercisePickerLogic.canCreateCustom("卧推", candidates))

        // 多选严格保持点击顺序
        var sel = emptyList<String>()
        sel = ExercisePickerLogic.toggleSelection(sel, "深蹲")
        sel = ExercisePickerLogic.toggleSelection(sel, "卧推")
        sel = ExercisePickerLogic.toggleSelection(sel, "引体向上")
        assertEquals(listOf("深蹲", "卧推", "引体向上"), sel)
        sel = ExercisePickerLogic.toggleSelection(sel, "卧推")
        assertEquals(listOf("深蹲", "引体向上"), sel)
    }

    // 2. 开始训练页：模板日优先、计时写时长、没练过写「还没练过」、手动选部位自动匹配模板日
    @Test
    fun startTrainingOverview_templateAndTimedAndUntrained() {
        val cycle = Cycle(
            on = true,
            weekly = true,
            steps = listOf(
                listOf("胸", "腹肌"),
                listOf("背"),
                emptyList(),
                listOf("腿"),
                emptyList(),
                emptyList(),
                emptyList()
            ),
            plans = listOf(
                listOf(
                    PrepEx(name = "卧推", sets = 4, reps = "6-8"),
                    PrepEx(name = "平板支撑", sets = 3, reps = "60")
                ),
                listOf(PrepEx(name = "高位下拉", sets = 4, reps = "8-12")),
                emptyList(),
                listOf(PrepEx(name = "深蹲", sets = 4, reps = "5-8")),
                emptyList(),
                emptyList(),
                emptyList()
            )
        )
        val prevWorkout = Workout(
            id = "p1",
            date = "2026-12-15",
            parts = listOf("胸"),
            exercises = listOf(
                Exercise(name = "卧推", sets = listOf(SetRow("85", "8")))
            )
        )

        val ov = StartTrainingLogic.buildOverview(
            cycle = cycle,
            selectedDayIndex = 0,
            manualParts = emptyList(),
            workouts = listOf(prevWorkout),
            today = "2026-12-22",
            isChinese = true
        )
        assertEquals(2, ov.exercises.size)
        assertEquals(7, ov.totalSets)
        assertEquals(28, ov.estMinutes)
        assertEquals("4 × 6-8", ov.exercises[0].targetText)
        assertEquals("上次 85 kg × 8", ov.exercises[0].lastText)
        // 计时动作写时长，没练过写「还没练过」
        assertEquals("3 组 · 1:00", ov.exercises[1].targetText)
        assertEquals("还没练过", ov.exercises[1].lastText)
        assertFalse(ov.exercises[1].targetText.contains("次"))

        // 手动选「腿」自动匹配到模板日 3
        assertEquals(3, cycle.matchingPlanDayIndex(listOf("腿")))
    }

    // 3. 有氧数学：暂停时间不算、进程重启恢复准确时间、间歇换段、自由每 5 分钟一圈、目标到达
    @Test
    fun cardioMath_pauseResumeIntervalsAndRebootFallback() {
        val startWall = 1_700_000_000_000L
        val startElapsed = 100_000L
        var s = CardioSessionState(
            active = true,
            sessionId = "s-1",
            sport = CardioSportKind.RUN,
            mode = CardioMode.GOAL,
            goalMinutes = 20,
            startedWallMs = startWall,
            startedElapsedMs = startElapsed
        )
        // 运动 120 秒后暂停
        s = CardioMath.pause(s, nowWallMs = startWall + 120_000L, nowElapsedMs = startElapsed + 120_000L)
        assertEquals(120, CardioMath.activeElapsedSec(s, startWall + 180_000L, startElapsed + 180_000L))

        // 暂停 60 秒后恢复，再运动 30 秒 -> 总有效时间 150 秒（不包含 60 秒暂停）
        s = CardioMath.resume(s, nowWallMs = startWall + 180_000L, nowElapsedMs = startElapsed + 180_000L)
        assertEquals(150, CardioMath.activeElapsedSec(s, startWall + 210_000L, startElapsed + 210_000L))

        // 模拟设备重启导致 elapsedRealtime 重置为 5_000 (< startElapsed) -> 回退墙上时间，依然是 150 秒
        assertEquals(150, CardioMath.activeElapsedSec(s, startWall + 210_000L, nowElapsedMs = 5_000L))

        // 目标 20 分钟（1200 秒）到达判定
        assertFalse(CardioMath.hasReachedTarget(s, 1199))
        assertTrue(CardioMath.hasReachedTarget(s, 1200))

        // 自由模式每 5 分钟一圈（300 秒）
        val freeS = s.copy(mode = CardioMode.FREE)
        assertEquals(0.5f, CardioMath.ringProgress(freeS, 150), 0.001f)
        assertEquals(0.0f, CardioMath.ringProgress(freeS, 300), 0.001f)
        assertEquals(2, CardioMath.lapNumber(300))

        // 间歇模式默认快 60s + 慢 120s × 6 轮
        val cfg = CardioIntervalConfig(workSec = 60, restSec = 120, rounds = 6)
        val stWork = CardioMath.intervalStatus(cfg, 30)
        assertEquals(CardioIntervalPhase.WORK, stWork.phase)
        assertEquals(1, stWork.currentRound)
        assertEquals(30, stWork.phaseRemainingSec)
        assertEquals(0, stWork.segmentIndex)

        val stRest = CardioMath.intervalStatus(cfg, 65)
        assertEquals(CardioIntervalPhase.REST, stRest.phase)
        assertEquals(1, stRest.currentRound)
        assertEquals(115, stRest.phaseRemainingSec)
        assertEquals(1, stRest.segmentIndex)

        val stRound2 = CardioMath.intervalStatus(cfg, 185)
        assertEquals(CardioIntervalPhase.WORK, stRound2.phase)
        assertEquals(2, stRound2.currentRound)
        assertEquals(2, stRound2.segmentIndex)

        val stDone = CardioMath.intervalStatus(cfg, 6 * 180)
        assertEquals(CardioIntervalPhase.FINISHED, stDone.phase)
    }

    // 4. 有氧和组间休息通知 ID 绝不冲突；备份 JSON 不含喝水与心情
    @Test
    fun notificationIdsAreDistinct_andBackupExcludesWaterAndMood() {
        assertNotEquals(RestTimerService.NOTIF_ONGOING_ID, CardioTimerService.NOTIF_ID)
        assertNotEquals(RestTimerService.NOTIF_ONGOING_ID, CardioTimerService.NOTIF_GOAL_ALERT_ID)

        val json = BackupCodec.exportBackup(
            workouts = listOf(Workout(id = "w1", date = "2026-12-22", parts = listOf("有氧"), exercises = listOf(Exercise(name = "跑步", sets = listOf(SetRow(min = "30")))))),
            weights = listOf(WeightRow("2026-12-22", 75.0))
        )
        assertFalse(json.contains("waterByDay"))
        assertFalse(json.contains("moodByDay"))
    }
}
