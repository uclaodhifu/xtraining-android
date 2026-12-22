package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.OverloadEngine
import com.kaigreen.xtraining.data.ProgressColors
import com.kaigreen.xtraining.data.ProgressJudge
import com.kaigreen.xtraining.data.ProgressVerdict
import com.kaigreen.xtraining.model.*
import org.junit.Assert.*
import org.junit.Test

/**
 * 1:1 移植 iOS ProgressJudgeTests.swift：全 App 统一进步判定与双进阶测试
 */
class ProgressJudgeTest {

    private fun sets(vararg xs: Pair<String, String>, tags: List<String?> = emptyList()): List<SetRow> =
        xs.mapIndexed { i, (w, r) -> SetRow(w = w, r = r, tag = tags.getOrNull(i)) }

    private fun best(w: Double, r: Double) = ProgressJudge.Best(w, r)

    private fun workout(date: String, name: String, s: List<SetRow>, part: String = "腿") = Workout(
        date = date,
        parts = listOf(part),
        exercises = listOf(Exercise(name = name, sets = s))
    )

    /** 100kg×5 → 95kg×12：力量分 116.7 → 133，算进步；首页、记录页、进步页花瓣、渐进超负荷页结论完全一致 */
    @Test
    fun lighterButManyMoreRepsIsProgressEverywhere() {
        val prev = sets("100" to "5")
        val cur = sets("95" to "12")
        assertEquals(ProgressVerdict.UP, ProgressJudge.verdict(cur, prev))

        // 渐进超负荷页
        val ws = listOf(workout("2026-12-01", "深蹲", prev), workout("2026-12-08", "深蹲", cur))
        val pts = OverloadEngine.pointsForExercise(ws, "深蹲")
        assertEquals(2, pts.size)
        assertEquals(OverloadState.DONE, OverloadEngine.state(pts[1], pts[0]))

        // 进步页花瓣
        val petals = OverloadEngine.monthlyPetals(ws, monthPrefix = "2026-12")
        val legPetal = petals.first { it.part == "腿" }
        assertTrue(legPetal.trained)
        assertEquals(1, legPetal.improved)
        assertEquals(1, legPetal.total)

        // 首页今日卡右侧文字：减重但进步 → 不写「−5 kg」，直接写结论 ↑
        val delta = ProgressJudge.deltaDisplay(cur, prev, allTimeBestBeforeToday = 120.0, inLb = false, isChinese = true)
        assertNotNull(delta)
        assertTrue("Expected ↑ prefix but got ${delta!!.first}", delta.first.startsWith("↑"))
        assertEquals(ProgressVerdict.UP, delta.second)
    }

    @Test
    fun thresholdHalfPercent() {
        // 102.5×7 = 126.4 vs 100×8 = 126.7：差不到 0.5% → 持平
        assertEquals(ProgressVerdict.SAME, ProgressJudge.verdict(best(102.5, 7.0), best(100.0, 8.0)))
        // 105×8 比 100×8 高 5% → 进步
        assertEquals(ProgressVerdict.UP, ProgressJudge.verdict(best(105.0, 8.0), best(100.0, 8.0)))
        // 110×3 = 121 vs 100×8 = 126.7 → 退步
        assertEquals(ProgressVerdict.DOWN, ProgressJudge.verdict(best(110.0, 3.0), best(100.0, 8.0)))
        assertEquals(ProgressVerdict.NONE, ProgressJudge.verdict(null, best(100.0, 8.0)))
        assertEquals(ProgressVerdict.NONE, ProgressJudge.verdict(best(100.0, 8.0), null))
    }

    @Test
    fun sameWeightMoreRepsAlwaysProgress() {
        assertEquals(ProgressVerdict.UP, ProgressJudge.verdict(best(100.0, 9.0), best(100.0, 8.0)))
        assertEquals(ProgressVerdict.DOWN, ProgressJudge.verdict(best(100.0, 7.0), best(100.0, 8.0)))
        // 次数超过力量分上限（15）也照样算：侧平举 10kg×20 vs 10kg×16
        assertEquals(ProgressVerdict.UP, ProgressJudge.verdict(best(10.0, 20.0), best(10.0, 16.0)))
        assertEquals(ProgressVerdict.DOWN, ProgressJudge.verdict(best(10.0, 16.0), best(10.0, 20.0)))
        assertEquals(ProgressVerdict.SAME, ProgressJudge.verdict(best(100.0, 8.0), best(100.0, 8.0)))
    }

    @Test
    fun warmupAndDropSetsDoNotAffectVerdictOrBestOrPR() {
        val cur = sets("40" to "10", "100" to "8", "100" to "8", "60" to "6", tags = listOf("W", null, null, "D"))
        val prev = sets("100" to "8", "100" to "8")
        assertEquals(ProgressVerdict.SAME, ProgressJudge.verdict(cur, prev))

        // 热身组比正式组还重也不算最好一组或 PR
        val heavyWarm = sets("120" to "5", "100" to "8", tags = listOf("W", null))
        assertEquals(best(100.0, 8.0), ProgressJudge.best(heavyWarm))
        val delta = ProgressJudge.deltaDisplay(heavyWarm, prev, allTimeBestBeforeToday = 100.0, inLb = false, isChinese = true)
        assertNotEquals("PR", delta?.first)
    }

    @Test
    fun workingSetsAlignWithLastWorkingSetsAndDeltaLabels() {
        val cur = sets("60" to "10", "102.5" to "8", "102.5" to "7", tags = listOf("W", null, null))
        val prev = sets("40" to "10", "60" to "10", "100" to "8", "100" to "8", tags = listOf("W", "W", null, null))
        assertEquals("100", ProgressJudge.alignedPrevious(1, cur, prev)?.w)
        assertEquals("100", ProgressJudge.alignedPrevious(2, cur, prev)?.w)
        assertEquals("40", ProgressJudge.alignedPrevious(0, cur, prev)?.w)
        assertEquals(1, ProgressJudge.workingIndex(2, cur))
        assertNull(ProgressJudge.workingIndex(0, cur))

        assertEquals(Trend.NONE to Trend.NONE, ProgressJudge.setTrends(cur[0], prev[0]))
        assertEquals(Trend.UP to Trend.SAME, ProgressJudge.setTrends(cur[1], prev[2]))
        assertEquals(Trend.UP to Trend.DOWN, ProgressJudge.setTrends(cur[2], prev[3]))

        assertEquals("+2.5", ProgressJudge.deltaLabel(102.5, 100.0, isWeight = true, inLb = false))
        assertEquals("${DeltaCalc.MINUS}5", ProgressJudge.deltaLabel(75.0, 80.0, isWeight = true, inLb = false))
        assertEquals("${DeltaCalc.MINUS}1", ProgressJudge.deltaLabel(7.0, 8.0, isWeight = false, inLb = false))
        assertEquals("=", ProgressJudge.deltaLabel(8.0, 8.0, isWeight = false, inLb = false))
    }

    @Test
    fun repRangeFromTemplateOrDefault() {
        assertEquals(ProgressJudge.RepRange(6, 8), ProgressJudge.parseRange("6-8"))
        assertEquals(ProgressJudge.RepRange(8, 12), ProgressJudge.parseRange("8–12"))
        assertEquals(ProgressJudge.RepRange(10, 10), ProgressJudge.parseRange("10"))
        assertNull(ProgressJudge.parseRange(""))

        assertEquals(ProgressJudge.RepRange(6, 10), ProgressJudge.defaultRange("深蹲"))
        assertEquals(ProgressJudge.RepRange(10, 15), ProgressJudge.defaultRange("腿屈伸"))
        assertEquals(ProgressJudge.RepRange(12, 20), ProgressJudge.defaultRange("哑铃侧平举"))

        val cy = Cycle(plans = listOf(listOf(PrepEx(name = "深蹲", sets = 4, reps = "6-8")), emptyList()))
        assertEquals("6-8", ProgressJudge.templateReps("深蹲", cy))
        assertEquals(ProgressJudge.RepRange(6, 8), ProgressJudge.repRange("深蹲", ProgressJudge.templateReps("深蹲", cy)))
        assertEquals(ProgressJudge.RepRange(10, 15), ProgressJudge.repRange("腿屈伸", ProgressJudge.templateReps("腿屈伸", cy)))
    }

    /** 6–8 区间、上次 4 组都做满 8 次 → 加 2.5 kg，次数回到 6；哑铃按 2 kg；lb 按 5 lb */
    @Test
    fun fullRangeAddsWeight() {
        val range = ProgressJudge.RepRange(6, 8)
        val last = sets("60" to "10", "100" to "8", "100" to "8", "100" to "8", "100" to "8", tags = listOf("W"))
        val t = ProgressJudge.nextTarget(listOf(last), range, "深蹲", inLb = false)
        assertEquals(ProgressJudge.TargetKind.ADD_WEIGHT, t.kind)
        assertEquals(102.5, t.weight!!, 0.001)
        assertEquals(6, t.range.low)

        val db = ProgressJudge.nextTarget(
            listOf(sets("20" to "12", "20" to "12")),
            ProgressJudge.RepRange(8, 12),
            "哑铃卧推",
            inLb = false
        )
        assertEquals(ProgressJudge.TargetKind.ADD_WEIGHT, db.kind)
        assertEquals(22.0, db.weight!!, 0.001)

        val lbTarget = ProgressJudge.nextTarget(
            listOf(sets("45.36" to "10", "45.36" to "10")),
            ProgressJudge.RepRange(6, 10),
            "卧推",
            inLb = true
        )
        assertEquals(ProgressJudge.TargetKind.ADD_WEIGHT, lbTarget.kind)
        assertEquals(105.0, WU.display(lbTarget.weight!!, inLb = true), 0.1)
    }

    @Test
    fun notFullRangeKeepsWeightAddsReps_andFirstTimeHasNoWeight() {
        val t = ProgressJudge.nextTarget(
            listOf(sets("100" to "8", "100" to "7", "100" to "6")),
            ProgressJudge.RepRange(6, 8),
            "深蹲",
            inLb = false
        )
        assertEquals(ProgressJudge.TargetKind.ADD_REPS, t.kind)
        assertEquals(100.0, t.weight!!, 0.001)

        val first = ProgressJudge.nextTarget(emptyList(), ProgressJudge.RepRange(6, 8), "深蹲", inLb = false)
        assertEquals(ProgressJudge.TargetKind.FIRST, first.kind)
        assertNull(first.weight)
    }

    /** 连续 3 次退步 → 建议减 10%（蓝色减载），减下来那次不算退步 */
    @Test
    fun threeDownsSuggestDeloadAndManualTargetTakesPrecedence() {
        val hist = listOf("50" to "12", "50" to "11", "50" to "10", "50" to "9").map { sets(it) }
        assertEquals(3, ProgressJudge.downStreak(hist.map { ProgressJudge.best(it) }))
        assertTrue(ProgressJudge.deloadDue(hist.map { ProgressJudge.best(it) }))

        val t = ProgressJudge.nextTarget(hist, ProgressJudge.RepRange(10, 15), "腿屈伸", inLb = false)
        assertEquals(ProgressJudge.TargetKind.DELOAD, t.kind)
        assertEquals(45.0, t.weight!!, 0.001)

        val seq = listOf(best(50.0, 12.0), best(50.0, 11.0), best(50.0, 10.0), best(50.0, 9.0), best(45.0, 12.0))
        assertEquals(
            listOf(ProgressVerdict.NONE, ProgressVerdict.DOWN, ProgressVerdict.DOWN, ProgressVerdict.DOWN, ProgressVerdict.DELOAD),
            ProgressJudge.verdicts(seq)
        )
        assertEquals(ProgressVerdict.UP, ProgressJudge.verdicts(seq + best(50.0, 12.0)).last())

        val pts = seq.mapIndexed { i, b ->
            OverloadPoint(date = "2026-12-0${i + 1}", weightKg = b.weight, reps = b.reps, e1 = b.score, volume = b.weight * b.reps)
        }
        assertEquals(OverloadState.DELOAD, OverloadEngine.states(pts).last())
        assertFalse(ProgressJudge.deloadDue(listOf(best(50.0, 12.0), best(50.0, 11.0), best(50.0, 10.0))))

        // 减载不算退步；颜色一致
        assertEquals(Trend.NONE, ProgressVerdict.DELOAD.trend)
        assertEquals(ProgressColors.deload, ProgressColors.verdictColor(ProgressVerdict.DELOAD, isDark = false, fallback = ProgressColors.up))

        // 手动设过目标重量的动作，summariesForPart 仍以用户手动目标为准
        val ws = listOf(workout("2026-12-01", "深蹲", sets("100" to "10", "100" to "10")))
        val sums = OverloadEngine.summariesForPart(
            workouts = ws,
            part = "腿",
            globalLb = false,
            perExerciseUnit = false,
            exerciseUnits = emptyMap(),
            exerciseTargets = mapOf("深蹲" to 120.0)
        )
        assertEquals(120.0, sums.first().nextTargetKg, 0.001)
    }
}
