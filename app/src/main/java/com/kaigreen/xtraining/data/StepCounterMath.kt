package com.kaigreen.xtraining.data

import com.kaigreen.xtraining.model.Day
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

data class StepSample(
    val epochMs: Long,
    val counter: Float
)

/**
 * 手机计步器（Sensor.TYPE_STEP_COUNTER）按天步数计算纯函数（国行手机健康数据核心）
 * - 只有 0 或 1 个采样 → 0 步
 * - 相邻两次采样：
 *   - 正常：delta = curr.counter - prev.counter
 *   - 重启归零（curr.counter < prev.counter）：delta = curr.counter
 * - 同天直接归入该天；跨午夜（甚至跨多天）按各天所占时间比例拆分配额
 */
object StepCounterMath {
    fun dailySteps(
        samples: List<StepSample>,
        zone: ZoneId = ZoneId.systemDefault()
    ): Map<String, Long> {
        val sorted = samples.sortedBy { it.epochMs }
        if (sorted.size < 2) return emptyMap()

        val accum = linkedMapOf<String, Double>()

        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val curr = sorted[i]
            if (curr.epochMs <= prev.epochMs) continue

            val delta = if (curr.counter < prev.counter) {
                curr.counter.toDouble().coerceAtLeast(0.0)
            } else {
                (curr.counter - prev.counter).toDouble().coerceAtLeast(0.0)
            }
            if (delta <= 0.0) continue

            val startDate = Instant.ofEpochMilli(prev.epochMs).atZone(zone).toLocalDate()
            val endDate = Instant.ofEpochMilli(curr.epochMs).atZone(zone).toLocalDate()

            if (startDate == endDate) {
                val key = Day.format(endDate)
                accum[key] = (accum[key] ?: 0.0) + delta
            } else {
                val totalSpanMs = (curr.epochMs - prev.epochMs).toDouble()
                var dayCursor: LocalDate = startDate
                while (!dayCursor.isAfter(endDate)) {
                    val dayStartMs = dayCursor.atStartOfDay(zone).toInstant().toEpochMilli()
                    val nextDayStartMs = dayCursor.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                    val segStart = maxOf(prev.epochMs, dayStartMs)
                    val segEnd = minOf(curr.epochMs, nextDayStartMs)
                    if (segEnd > segStart) {
                        val portion = delta * ((segEnd - segStart).toDouble() / totalSpanMs)
                        val key = Day.format(dayCursor)
                        accum[key] = (accum[key] ?: 0.0) + portion
                    }
                    dayCursor = dayCursor.plusDays(1)
                }
            }
        }

        return accum.mapValues { (_, v) -> v.roundToLong().coerceAtLeast(0L) }
    }

    /** 输出近 7 天（含 today）按日排序的步数序列 */
    fun last7Days(
        samples: List<StepSample>,
        today: String = Day.today,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<Pair<String, Long>> {
        val map = dailySteps(samples, zone)
        return (6 downTo 0).map { offset ->
            val d = Day.add(today, -offset)
            d to (map[d] ?: 0L)
        }
    }
}
