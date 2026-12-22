package com.kaigreen.xtraining

import com.kaigreen.xtraining.model.Exercise
import com.kaigreen.xtraining.model.moveItem
import com.kaigreen.xtraining.ui.log.ExerciseReorderMath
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
    fun resolveSwapsHandlesVariableHeightsMultiSlotFirstToLastAndLastToFirst() {
        val items = listOf("A", "B", "C", "D")
        // 不同高度卡片（例如 1 组、5 组、2 组、4 组）
        val heights = listOf(120f, 340f, 180f, 260f)
        val spacing = 20f

        // 1. 拖动 A 向下未过 B 中心（阈值 = (120+340)/2 + 20 = 250）：不换位
        val noSwap = ExerciseReorderMath.resolveSwaps(items, heights, currentIndex = 0, offsetY = 249f, spacingPx = spacing)
        assertEquals(0, noSwap.swapCount)
        assertEquals(0, noSwap.index)
        assertEquals(items, noSwap.items)
        assertEquals(249f, noSwap.offsetY, 0.01f)

        // 2. 拖动 A 一次跨越多格从头拖到尾（模拟单次长按持续下拖）
        var curItems = items
        var curHeights = heights
        var curIdx = 0
        var curOff = 0f
        repeat(30) {
            curOff += 35f
            val res = ExerciseReorderMath.resolveSwaps(curItems, curHeights, curIdx, curOff, spacing)
            if (res.swapCount > 0) {
                // 同步更新高度顺序
                val movedH = curHeights[curIdx]
                val mutableH = curHeights.toMutableList()
                mutableH.removeAt(curIdx)
                mutableH.add(res.index, movedH)
                curHeights = mutableH
            }
            curItems = res.items
            curIdx = res.index
            curOff = res.offsetY
        }
        assertEquals(listOf("B", "C", "D", "A"), curItems)
        assertEquals(3, curIdx)

        // 3. 大幅度单帧位移直接从尾拖到头
        val tailToHead = ExerciseReorderMath.resolveSwaps(
            items = listOf("B", "C", "D", "A"),
            heights = listOf(340f, 180f, 260f, 120f),
            currentIndex = 3,
            offsetY = -900f,
            spacingPx = spacing
        )
        assertEquals(3, tailToHead.swapCount)
        assertEquals(0, tailToHead.index)
        assertEquals(listOf("A", "B", "C", "D"), tailToHead.items)
        // 补偿后位置连续：-900 + (260+20) + (180+20) + (340+20) = -60
        assertEquals(-60f, tailToHead.offsetY, 0.01f)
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
