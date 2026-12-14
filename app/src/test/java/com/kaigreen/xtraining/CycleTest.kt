package com.kaigreen.xtraining

import com.kaigreen.xtraining.model.Cycle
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
}
