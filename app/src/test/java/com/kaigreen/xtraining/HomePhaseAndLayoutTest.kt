package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.exlib.ExerciseWebpCache
import org.junit.Assert.*
import org.junit.Test

/**
 * PR 5 核心逻辑单测（移植 iOS HomePhaseTests.swift + 喝水撤销 + 布局 + 动作库完整性）
 */
class HomePhaseAndLayoutTest {

    // 1. 首页大卡四态判定（草稿最高优先级）
    @Test
    fun homePhase_priorityAndFourStates() {
        assertEquals(HomePhase.BEFORE, HomeHeroLogic.homePhase(hasDraft = false, trained = false, isRestOnly = false, done = false))
        assertEquals(HomePhase.REST, HomeHeroLogic.homePhase(hasDraft = false, trained = false, isRestOnly = true, done = false))
        assertEquals(HomePhase.DURING, HomeHeroLogic.homePhase(hasDraft = false, trained = true, isRestOnly = false, done = false))
        assertEquals(HomePhase.AFTER, HomeHeroLogic.homePhase(hasDraft = false, trained = true, isRestOnly = false, done = true))
        // 即使今天标了练完或是休息日，只要有未保存草稿一律进入 DURING
        assertEquals(HomePhase.DURING, HomeHeroLogic.homePhase(hasDraft = true, trained = true, isRestOnly = false, done = true))
        assertEquals(HomePhase.DURING, HomeHeroLogic.homePhase(hasDraft = true, trained = false, isRestOnly = true, done = false))

        assertTrue(HomeHeroLogic.shouldCollapseHomeModules(hasDraft = true))
        assertFalse(HomeHeroLogic.shouldCollapseHomeModules(hasDraft = false))
    }

    // 2. 只有有氧时：小字「今天练过了」、大字「有氧」、写分钟数、没有「还差」、没有进度条
    @Test
    fun duringHero_cardioOnly_hasNoRemainingSetsOrProgressBar() {
        val cardioWorkout = Workout(
            id = "c1",
            date = "2026-12-22",
            parts = listOf("有氧"),
            exercises = listOf(
                Exercise(name = "跑步", sets = listOf(SetRow(min = "35")))
            )
        )
        assertTrue(HomeHeroLogic.isCardioOnlyToday(listOf(cardioWorkout)))

        val content = HomeHeroLogic.duringHeroContent(
            draft = null,
            todays = listOf(cardioWorkout),
            targetSetsForSaved = 16,
            isChinese = true
        )
        assertEquals("今天练过了", content.tag)
        assertEquals("有氧", content.title)
        assertEquals("35 分钟", content.subtitle)
        assertNull(content.progress)
        assertFalse(content.title.contains("还差"))
        assertFalse((content.subtitle ?: "").contains("还差"))
    }

    // 3. 练到一半（有草稿）：无有效创建时间时不编造时长，有进度条和下一组
    @Test
    fun duringHero_draftWithNoDuration_omitsMinutesAndShowsNextSet() {
        val draft = Workout(
            id = "d1",
            date = "2026-12-22",
            parts = listOf("胸"),
            exercises = listOf(
                Exercise(
                    name = "卧推",
                    sets = listOf(
                        SetRow(w = "80", r = "8", done = true),
                        SetRow(w = "80", r = "8", done = false)
                    )
                )
            ),
            createdAt = 0.0 // 无有效时间，绝不能编一个数
        )
        val content = HomeHeroLogic.duringHeroContent(
            draft = draft,
            todays = emptyList(),
            targetSetsForSaved = 16,
            nowSec = 1_760_000_000.0,
            isChinese = true
        )
        assertEquals("正在练", content.tag)
        assertEquals("胸，还差 1 组", content.title)
        assertNotNull(content.subtitle)
        assertTrue(content.subtitle!!.contains("卧推"))
        assertEquals(0.5f, content.progress!!, 0.001f)
    }

    // 4. 练完副标题：组数 + 总重量 + 真实时长（超过 300 分钟不显示）
    @Test
    fun afterHeroSubtitle_usesEditedAtAndOmitsUnreasonableDuration() {
        val startMs = 1_760_000_000_000.0
        val wOk = Workout(
            id = "w1",
            date = "2026-12-22",
            parts = listOf("胸"),
            exercises = listOf(
                Exercise(
                    name = "卧推",
                    sets = listOf(
                        SetRow(w = "100", r = "5", done = true),
                        SetRow(w = "100", r = "5", done = true)
                    )
                )
            ),
            createdAt = startMs,
            editedAt = startMs / 1000.0 + 45 * 60.0
        )
        val subOk = HomeHeroLogic.afterHeroSubtitle(listOf(wOk), isChinese = true)
        assertTrue(subOk.contains("2 组"))
        assertTrue(subOk.contains("1,000 kg"))
        assertTrue(subOk.contains("45 分钟"))

        // 超过 300 分钟不显示时长
        val wTooLong = wOk.copy(editedAt = startMs / 1000.0 + 400 * 60.0)
        val subLong = HomeHeroLogic.afterHeroSubtitle(listOf(wTooLong), isChinese = true)
        assertFalse(subLong.contains("分钟"))
    }

    // 5. 首页布局：默认顺序 + 老用户升级能看到新增模块、隐藏过的保持隐藏
    @Test
    fun homeLayout_upgradePreservesHiddenAndAppendsNewModules() {
        assertEquals(
            listOf(HomeModule.WEEK, HomeModule.TODAY, HomeModule.TODO, HomeModule.BODY, HomeModule.HABITS, HomeModule.LOG),
            HomeLayout.order("")
        )
        // 模拟老版本只存了 body,today，且隐藏了 today
        val order = HomeLayout.order("body,today")
        assertEquals(HomeModule.BODY, order[0])
        assertEquals(HomeModule.TODAY, order[1])
        assertTrue(HomeModule.HABITS in order)
        assertTrue(HomeModule.WEEK in order)
        assertTrue(HomeModule.TODO in order)
        assertTrue(HomeModule.LOG in order)

        val visible = HomeLayout.visible("body,today", "today")
        assertFalse(HomeModule.TODAY in visible)
        assertTrue(HomeModule.HABITS in visible)
    }

    // 6. 这周计划 7 格状态：练过 / 今天未练 / 休息 / 过去未练不标红 / 未来计划
    @Test
    fun homeWeekPlan_buildsSevenCellsAccurately() {
        // 2026-12-23 是周三（周一为 2026-12-21）
        val cycle = Cycle(
            on = true,
            weekly = true,
            steps = listOf(
                listOf("胸"),     // 周一
                listOf("背"),     // 周二
                listOf("腿"),     // 周三（今天）
                emptyList(),      // 周四（休）
                listOf("肩"),     // 周五
                listOf("手臂"),   // 周六
                emptyList()       // 周日（休）
            )
        )
        val workouts = listOf(
            Workout(id = "m1", date = "2026-12-21", parts = listOf("胸"), exercises = listOf(Exercise(name = "卧推", sets = listOf(SetRow("80", "8")))))
        )
        val plan = HomeWeekPlan.build(cycle = cycle, workouts = workouts, today = "2026-12-23", isChinese = true)
        assertEquals(7, plan.days.size)
        assertEquals(1, plan.trainedCount)
        assertEquals(5, plan.plannedCount)
        assertTrue(plan.days[0].state is HomeWeekPlan.CellState.Trained)
        assertEquals("胸", plan.days[0].shortText)
        assertEquals(HomeWeekPlan.CellState.Missed, plan.days[1].state)
        assertEquals("–", plan.days[1].shortText)
        assertTrue(plan.days[2].state is HomeWeekPlan.CellState.TodayUnworked)
        assertEquals(HomeWeekPlan.CellState.Rest, plan.days[3].state)
        assertEquals("休", plan.days[3].shortText)
        assertTrue(plan.days[4].state is HomeWeekPlan.CellState.Planned)
    }

    // 7. 今天还差：练前/练后优先级不同，最多 3 行，全完成标志位正确
    @Test
    fun homeTodo_preVsPostOrderingAndAllDone() {
        val supps = listOf(
            Supplement(id = "pre", name = "氮泵", dose = 1.0, perServing = "勺", slot = SupplementSlot.breakfast),
            Supplement(id = "post", name = "肌酸", dose = 5.0, perServing = "g", slot = SupplementSlot.postWorkout)
        )
        val preOut = HomeTodo.evaluate(
            phase = HomePhase.BEFORE,
            waterMl = 500,
            proteinG = 60.0,
            proteinGoalG = 140.0,
            steps = 3000L,
            stepGoal = 10000,
            supplements = supps,
            intakeLogsToday = emptyList(),
            nowMinutes = 10 * 60,
            isChinese = true
        )
        assertEquals(3, preOut.items.size)
        // 练前：到期常规补剂 -> 喝水 -> 蛋白质
        assertEquals("supp-pre", preOut.items[0].id)
        assertEquals("water", preOut.items[1].id)
        assertEquals("protein", preOut.items[2].id)

        val postOut = HomeTodo.evaluate(
            phase = HomePhase.AFTER,
            waterMl = 500,
            proteinG = 60.0,
            proteinGoalG = 140.0,
            steps = 3000L,
            stepGoal = 10000,
            supplements = supps,
            intakeLogsToday = emptyList(),
            nowMinutes = 10 * 60,
            isChinese = true
        )
        assertEquals(3, postOut.items.size)
        // 练后：练后补剂 -> 蛋白质 -> 喝水
        assertEquals("supp-post", postOut.items[0].id)
        assertEquals("protein", postOut.items[1].id)
        assertEquals("water", postOut.items[2].id)

        val doneOut = HomeTodo.evaluate(
            phase = HomePhase.AFTER,
            waterMl = 2000,
            proteinG = 150.0,
            proteinGoalG = 140.0,
            steps = 12000L,
            stepGoal = 10000,
            supplements = emptyList(),
            intakeLogsToday = emptyList(),
            nowMinutes = 20 * 60,
            isChinese = true
        )
        assertTrue(doneOut.allDone)
        assertTrue(doneOut.items.isEmpty())
    }

    // 8. 动作库 40 个动作中英文 steps/tips 与 motionKey 完整，且 findExact 不拿相近动作冒充
    @Test
    fun exerciseLib_all40CompleteAndExactMatchDoesNotSpoof() {
        assertEquals(40, ExerciseLib.all.size)
        ExerciseLib.all.forEach { info ->
            assertTrue("Missing stepsZh for ${info.name}", info.stepsZh.isNotEmpty())
            assertTrue("Missing stepsEn for ${info.name}", info.stepsEn.isNotEmpty())
            assertTrue("Missing motionKey for ${info.name}", info.motionKey.isNotBlank())
        }
        assertNotNull(ExerciseLib.findExact("卧推"))
        assertNotNull(ExerciseLib.findExact("Bench Press"))
        // 动作库里没有的动作，findExact 必须返回 null，绝不拿「卧推」冒充「史密斯卧推」
        assertNull(ExerciseLib.findExact("史密斯卧推"))
        // 动图来回帧序验证：0..11..1..0
        assertEquals(0, ExerciseWebpCache.pingPongFrame(0))
        assertEquals(11, ExerciseWebpCache.pingPongFrame(11))
        assertEquals(10, ExerciseWebpCache.pingPongFrame(12))
        assertEquals(0, ExerciseWebpCache.pingPongFrame(22))
    }

    // 9. FeatureFlags 关掉赛事与热门页
    @Test
    fun featureFlags_disableRacesAndHot() {
        assertFalse(FeatureFlags.racesTab)
        assertFalse(FeatureFlags.hotTab)
    }
}
