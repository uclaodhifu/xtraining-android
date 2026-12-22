package com.kaigreen.xtraining.ui.log

import com.kaigreen.xtraining.model.moveItem

/**
 * 动作卡片长按拖动排序纯函数：
 * - 按每张卡片的实际测量高度判断换位（拖动卡中心越过相邻卡中心即换）
 * - 换位后用相邻卡高度 + 间距补偿位移，确保手指下的卡片视觉位置不跳动
 * - 支持一次手势连续跨越任意多张卡片（从头到尾 / 从尾到头）
 */
object ExerciseReorderMath {
    data class StepResult<T>(
        val items: List<T>,
        val index: Int,
        val offsetY: Float,
        val swapCount: Int
    )

    fun <T> resolveSwaps(
        items: List<T>,
        heights: List<Float>,
        currentIndex: Int,
        offsetY: Float,
        spacingPx: Float
    ): StepResult<T> {
        if (items.size < 2 || currentIndex !in items.indices || heights.size != items.size) {
            return StepResult(items, currentIndex, offsetY, 0)
        }
        var list = items
        val hList = heights.toMutableList()
        var idx = currentIndex
        var off = offsetY
        var swaps = 0
        val maxSwaps = items.size

        while (swaps < maxSwaps) {
            val curH = hList[idx].coerceAtLeast(1f)
            if (off > 0f && idx < list.lastIndex) {
                val nextH = hList[idx + 1].coerceAtLeast(1f)
                val threshold = (curH + nextH) * 0.5f + spacingPx
                if (off > threshold) {
                    list = list.moveItem(idx, idx + 1)
                    val movedH = hList.removeAt(idx)
                    hList.add(idx + 1, movedH)
                    idx += 1
                    off -= (nextH + spacingPx)
                    swaps += 1
                    continue
                }
            } else if (off < 0f && idx > 0) {
                val prevH = hList[idx - 1].coerceAtLeast(1f)
                val threshold = (curH + prevH) * 0.5f + spacingPx
                if (off < -threshold) {
                    list = list.moveItem(idx, idx - 1)
                    val movedH = hList.removeAt(idx)
                    hList.add(idx - 1, movedH)
                    idx -= 1
                    off += (prevH + spacingPx)
                    swaps += 1
                    continue
                }
            }
            break
        }
        return StepResult(list, idx, off, swaps)
    }
}
