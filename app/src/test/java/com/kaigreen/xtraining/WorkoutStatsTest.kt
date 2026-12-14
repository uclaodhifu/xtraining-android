package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.OverloadEngine
import com.kaigreen.xtraining.model.*
import org.junit.Assert.*
import org.junit.Test

/**
 * 必测 2：组数统计（有氧不算组、10+5 算 1 组 15 次）与涨跌/渐进超负荷算法
 */
class WorkoutStatsTest {

    @Test
    fun cardioNotCountedAsSets_andRestPauseCountsAsOneSetWith15Reps() {
        val bench = Exercise(
            name = "卧推",
            sets = listOf(
                SetRow(w = "80", r = "10+5"),
                SetRow(w = "80", r = "10+5+3")
            )
        )
        val run = Exercise(
            name = "跑步",
            sets = listOf(
                SetRow(min = "30"),
                SetRow(min = "15")
            )
        )
        val workout = Workout(
            date = "2026-12-14",
            parts = listOf("胸", "有氧"),
            exercises = listOf(bench, run)
        )

        assertTrue(run.isCardio)
        assertFalse(bench.isCardio)
        // 有氧 2 条不计入组数，卧推 2 组（含 10+5）计为 2 组
        assertEquals(2, workout.setCount)
        assertEquals(45.0, workout.cardioMin, 0.001)

        // 10+5 算 1 组、15 次；10+5+3 算 1 组、18 次
        assertEquals(15.0, bench.sets[0].reps, 0.001)
        assertTrue(bench.sets[0].isRP)
        assertEquals(18.0, bench.sets[1].reps, 0.001)
        // 容量 = 80*15 + 80*18 = 2640
        assertEquals(2640.0, workout.volume, 0.001)
    }

    @Test
    fun setDelta_usesUnicodeMinusAndComparesWeightThenReps() {
        val prev = SetRow(w = "80", r = "10")
        val upW = DeltaCalc.setDelta(SetRow(w = "85", r = "8"), prev, inLb = false, isChinese = true)
        assertEquals("+5 kg" to Trend.UP, upW)

        val downW = DeltaCalc.setDelta(SetRow(w = "77.5", r = "10"), prev, inLb = false, isChinese = true)
        assertEquals("${DeltaCalc.MINUS}2.5 kg" to Trend.DOWN, downW)

        val upRp = DeltaCalc.setDelta(SetRow(w = "80", r = "10+2"), prev, inLb = false, isChinese = true)
        assertEquals("+2次" to Trend.UP, upRp)
    }

    @Test
    fun overloadEngine_e1CapsAt15AndRecommendsWeightIncreaseAt12Reps() {
        assertEquals(150.0, OverloadEngine.e1(100.0, 15.0), 0.001)
        assertEquals(150.0, OverloadEngine.e1(100.0, 20.0), 0.001) // 封顶 15 次

        val pt = OverloadPoint("2026-12-14", weightKg = 100.0, reps = 12.0, e1 = 140.0, volume = 1200.0)
        val (nextLegKg, nextLegReps) = OverloadEngine.nextTarget(pt, part = "腿", inLb = false)
        assertEquals(105.0, nextLegKg, 0.01)
        assertEquals(8.0, nextLegReps, 0.001)

        val ptLow = OverloadPoint("2026-12-14", weightKg = 100.0, reps = 9.0, e1 = 130.0, volume = 900.0)
        val (sameKg, nextReps) = OverloadEngine.nextTarget(ptLow, part = "胸", inLb = false)
        assertEquals(100.0, sameKg, 0.01)
        assertEquals(10.0, nextReps, 0.001)
    }
}
