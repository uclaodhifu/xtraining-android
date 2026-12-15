package com.kaigreen.xtraining

import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.moveItem
import com.kaigreen.xtraining.ui.progress.ChartScaleMath
import org.junit.Assert.*
import org.junit.Test

class ExerciseReorderTest {

    @Test
    fun reorderExercisesForwardAndBackwardPreservesIntegrity() {
        val ex1 = Exercise(name = "卧推")
        val ex2 = Exercise(name = "上斜卧推")
        val ex3 = Exercise(name = "蝴蝶机夹胸")
        val ex4 = Exercise(name = "双杠臂屈伸")
        val original = listOf(ex1, ex2, ex3, ex4)

        // 把第 0 个拖到第 2 位
        val movedDown = original.moveItem(0, 2)
        assertEquals(listOf("上斜卧推", "蝴蝶机夹胸", "卧推", "双杠臂屈伸"), movedDown.map { it.name })

        // 把第 3 个拖到第 0 位
        val movedUp = movedDown.moveItem(3, 0)
        assertEquals(listOf("双杠臂屈伸", "上斜卧推", "蝴蝶机夹胸", "卧推"), movedUp.map { it.name })

        // 越界或同位不崩溃、不改变
        assertEquals(movedUp, movedUp.moveItem(1, 1))
        assertEquals(movedUp, movedUp.moveItem(-1, 2))
        assertEquals(movedUp, movedUp.moveItem(0, 99))
    }

    @Test
    fun chartScaleMathProducesCleanIntegerTicksAndShortDates() {
        val y1 = ChartScaleMath.computeIntegerYAxis(listOf(60.0, 82.5, 90.0), startAtZero = true)
        assertEquals(0, y1.ticks.first())
        assertTrue(y1.ticks.last() >= 100)
        // 所有刻度间隔一致且为整步长
        val step = y1.ticks[1] - y1.ticks[0]
        assertTrue(step in listOf(10, 20, 25, 50))
        for (i in 1 until y1.ticks.size) {
            assertEquals(step, y1.ticks[i] - y1.ticks[i - 1])
        }

        // 带目标权重锚点时，Y 轴最大值必须覆盖目标线
        val yWithTarget = ChartScaleMath.computeIntegerYAxis(listOf(60.0, 65.0), startAtZero = true, extraAnchor = 100.0)
        assertTrue(yWithTarget.maxVal >= 100.0)

        assertEquals("12/14", ChartScaleMath.formatDateAxis("2026-12-14"))
        assertEquals("1/5", ChartScaleMath.formatDateAxis("2026-01-05"))
    }
}
