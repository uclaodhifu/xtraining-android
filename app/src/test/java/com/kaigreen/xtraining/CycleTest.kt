package com.kaigreen.xtraining

import com.kaigreen.xtraining.model.Cycle
import com.kaigreen.xtraining.model.PrepEx
import com.kaigreen.xtraining.model.SetRow
import com.kaigreen.xtraining.ui.me.CycleDayDraft
import com.kaigreen.xtraining.ui.me.CycleEditorLogic
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

/**
 * 必测 3：训练周期计算（含 start 为空、跨月、负数取模）
 */
class CycleTest {

    private val ppl = Cycle(
        on = true,
        steps = listOf(listOf("胸", "肩"), listOf("背"), listOf("腿"), emptyList()),
        start = "2026-01-30"
    )

    @Test
    fun emptyStart_returnsZero() {
        val c = ppl.copy(start = "")
        assertEquals(0, c.index("2026-12-14"))
    }

    @Test
    fun crossMonth_calculatesCorrectIndex() {
        // 2026-01-30 -> day 0
        // 2026-01-31 -> day 1
        // 2026-02-01 -> day 2
        // 2026-02-02 -> day 3 (rest)
        // 2026-02-03 -> day 0
        assertEquals(0, ppl.index("2026-01-30"))
        assertEquals(1, ppl.index("2026-01-31"))
        assertEquals(2, ppl.index("2026-02-01"))
        assertEquals(3, ppl.index("2026-02-02"))
        assertTrue(ppl.isRestDay("2026-02-02"))
        assertEquals(0, ppl.index("2026-02-03"))
    }

    @Test
    fun negativeDayOffset_wrapsToPositiveModulo() {
        // 2026-01-29 比 start 早 1 天 -> (-1 mod 4 + 4) mod 4 = 3
        assertEquals(3, ppl.index("2026-01-29"))
        // 早 5 天 -> (-5 mod 4 + 4) mod 4 = 3
        assertEquals(3, ppl.index("2026-01-25"))
        // 早 4 天 -> 0
        assertEquals(0, ppl.index("2026-01-26"))
    }

    @Test
    fun startFor_roundTripsToSameTodayIndex() {
        val today = "2026-12-14"
        for (i in 0 until ppl.steps.size) {
            val anchored = ppl.copy(start = Cycle.startFor(i, today))
            assertEquals(i, anchored.index(today))
        }
    }

    @Test
    fun legacyCycleJsonWithoutWeeklyOrPlans_decodesCleanly() {
        val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
        val legacyJson = """{"on":true,"steps":[["胸"],["背"],[]],"start":"2026-12-14"}"""
        val decoded = codec.decodeFromString(Cycle.serializer(), legacyJson)
        assertTrue(decoded.on)
        assertFalse(decoded.isWeekly)
        assertNull(decoded.weekly)
        assertNull(decoded.plans)
        assertEquals(3, decoded.steps.size)
        assertEquals(0, decoded.index("2026-12-14"))
        assertEquals(1, decoded.index("2026-12-15"))
        assertTrue(decoded.isRestDay("2026-12-16"))
    }

    @Test
    fun weeklyCycle_mondaySundayAndCrossYear() {
        val weekly = Cycle(
            on = true,
            weekly = true,
            steps = listOf(
                listOf("胸"),   // 周一 0
                listOf("背"),   // 周二 1
                listOf("腿"),   // 周三 2
                emptyList(),    // 周四 3
                listOf("肩"),   // 周五 4
                listOf("手臂"), // 周六 5
                emptyList()     // 周日 6
            )
        )
        // 2026-12-21 is Monday, 2026-12-27 is Sunday
        assertEquals(0, weekly.index("2026-12-21"))
        assertEquals(6, weekly.index("2026-12-27"))
        assertTrue(weekly.isRestDay("2026-12-27"))
        // 跨年：2026-12-31 = Thursday (3), 2027-01-01 = Friday (4), 2027-01-03 = Sunday (6), 2027-01-04 = Monday (0)
        assertEquals(3, weekly.index("2026-12-31"))
        assertEquals(4, weekly.index("2027-01-01"))
        assertEquals(6, weekly.index("2027-01-03"))
        assertEquals(0, weekly.index("2027-01-04"))
    }

    @Test
    fun normalizePlans_padsWhenShorterTruncatesWhenLongerAndNullsWhenEmpty() {
        val ex = PrepEx(name = "卧推", sets = 4, reps = "6-8")
        // 模板比天数少 -> 补齐
        val shorter = Cycle(
            on = true,
            steps = listOf(listOf("胸"), listOf("背"), listOf("腿")),
            plans = listOf(listOf(ex))
        ).normalizePlans()
        assertEquals(3, shorter.plans!!.size)
        assertEquals(1, shorter.plan(0).size)
        assertTrue(shorter.plan(1).isEmpty())
        assertTrue(shorter.plan(2).isEmpty())

        // 模板比天数多 -> 截断
        val longer = Cycle(
            on = true,
            steps = listOf(listOf("胸"), listOf("背")),
            plans = listOf(listOf(ex), emptyList(), listOf(PrepEx(name = "深蹲")))
        ).normalizePlans()
        assertEquals(2, longer.plans!!.size)
        assertEquals("卧推", longer.plan(0)[0].name)

        // 全空 -> plans 置 null
        val allEmpty = Cycle(
            on = true,
            steps = listOf(listOf("胸"), listOf("背")),
            plans = listOf(emptyList(), emptyList())
        ).normalizePlans()
        assertNull(allEmpty.plans)
    }

    @Test
    fun cycleMethods_effectivePartsCustomMapMatchingPlanWorkoutAndEditorBuild() {
        val customMap = mapOf("自创夹胸" to "胸")
        val planChest = listOf(
            PrepEx(name = "自创夹胸", sets = 3, reps = "10-12"),
            PrepEx(name = "卧推", sets = 4, reps = "6-8", rows = listOf(SetRow(w = "80", r = "8"), SetRow(w = "80", r = "8")))
        )
        val planBack = listOf(PrepEx(name = "高位下拉", sets = 4, reps = "8-12"))
        val cycle = Cycle(
            on = true,
            weekly = true,
            steps = listOf(emptyList(), listOf("背"), emptyList(), listOf("腿"), emptyList(), emptyList(), emptyList()),
            plans = listOf(planChest, planBack, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        )

        // effectiveParts 使用 customPartMap 识别出「胸」
        assertEquals(listOf("胸"), cycle.effectiveParts(0, customMap))
        // matchingPlanDayIndex 匹配到带模板的胸日（下标 0）与背日（下标 1）
        assertEquals(0, cycle.matchingPlanDayIndex(listOf("胸"), customMap))
        assertEquals(1, cycle.matchingPlanDayIndex(listOf("背"), customMap))
        assertNull(cycle.matchingPlanDayIndex(listOf("腿"), customMap)) // 腿日没配模板

        // orderedSelectableDayIndices：把 scheduledToday 排第一，过滤纯休息日
        assertEquals(listOf(1, 0, 3), cycle.orderedSelectableDayIndices(scheduledToday = 1))

        // workout(from:parts:) 与 planDetail
        val wk = Cycle.workout(planChest, parts = emptyList(), customPartMap = customMap, date = "2026-12-22")
        assertEquals(listOf("胸"), wk.parts)
        assertEquals(2, wk.exercises.size)
        assertEquals(3, wk.exercises[0].sets.size)
        assertEquals("80", wk.exercises[1].sets[0].w)
        assertEquals("3 × 10-12", Cycle.planDetail(planChest[0], isChinese = true, customPartMap = customMap))
        assertEquals("2 × 8", Cycle.planDetail(planChest[1], isChinese = true, customPartMap = customMap))

        // CycleEditorLogic 构造按星期固定 7 天
        val builtWeekly = CycleEditorLogic.build(
            base = Cycle(),
            enabled = true,
            weekly = true,
            days = listOf(CycleDayDraft(parts = listOf("胸"), plan = planChest)),
            todayIndex = 0,
            today = "2026-12-22"
        )
        assertTrue(builtWeekly.isWeekly)
        assertEquals(7, builtWeekly.steps.size)
        assertEquals(7, builtWeekly.plans!!.size)
    }
}
