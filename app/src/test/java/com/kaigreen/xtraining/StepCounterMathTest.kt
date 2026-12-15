package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class StepCounterMathTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun ms(y: Int, m: Int, d: Int, h: Int, min: Int): Long =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun singleSampleOrEmptyReturnsZeroSteps() {
        assertTrue(StepCounterMath.dailySteps(emptyList(), zone).isEmpty())
        val single = listOf(StepSample(ms(2026, 12, 15, 9, 0), 1200f))
        assertTrue(StepCounterMath.dailySteps(single, zone).isEmpty())
    }

    @Test
    fun normalSameDayDeltaAccumulatesProperly() {
        val samples = listOf(
            StepSample(ms(2026, 12, 15, 8, 0), 1000f),
            StepSample(ms(2026, 12, 15, 12, 0), 3450f),
            StepSample(ms(2026, 12, 15, 18, 0), 6120f)
        )
        val result = StepCounterMath.dailySteps(samples, zone)
        assertEquals(5120L, result["2026-12-15"])
    }

    @Test
    fun rebootCounterResetUsesCurrentCounterAsDelta() {
        val samples = listOf(
            StepSample(ms(2026, 12, 15, 8, 0), 5000f),
            StepSample(ms(2026, 12, 15, 10, 0), 6200f), // +1200
            // 手机重启，硬件计数器归零后走了 850 步
            StepSample(ms(2026, 12, 15, 12, 0), 850f),  // +850
            StepSample(ms(2026, 12, 15, 15, 0), 1350f)  // +500
        )
        val result = StepCounterMath.dailySteps(samples, zone)
        assertEquals(2550L, result["2026-12-15"])
    }

    @Test
    fun crossMidnightSplitsProportionallyByTime() {
        // 22:00 到次日 02:00 共 4 小时，前 2 小时在 14 号，后 2 小时在 15 号，共 4000 步 -> 各 2000 步
        val samples = listOf(
            StepSample(ms(2026, 12, 14, 22, 0), 1000f),
            StepSample(ms(2026, 12, 15, 2, 0), 5000f)
        )
        val result = StepCounterMath.dailySteps(samples, zone)
        assertEquals(2000L, result["2026-12-14"])
        assertEquals(2000L, result["2026-12-15"])
    }

    @Test
    fun healthSnapshotMergerUsesPhoneSensorFallbackAndManualSleepOverride() {
        val today = "2026-12-15"
        val sleepStart = ms(2026, 12, 14, 23, 30)
        val sleepEnd = ms(2026, 12, 15, 7, 0) // 7h30m = 27000s
        val samples = listOf(
            StepSample(ms(2026, 12, 15, 8, 0), 100f),
            StepSample(ms(2026, 12, 15, 18, 0), 8100f)
        )
        val mergedFallback = HealthSnapshotMerger.merge(
            hcSnapshot = HealthSnapshot(state = HealthConnectionState.NOT_AVAILABLE),
            stepSensorSupported = true,
            stepPermissionGranted = true,
            stepSamples = samples,
            manualSleeps = listOf(ManualSleepEntity(today, sleepStart, sleepEnd)),
            manualRhrs = listOf(ManualRhrEntity(today, 58)),
            today = today,
            zone = zone
        )
        assertEquals(HealthConnectionState.PHONE_SENSOR, mergedFallback.state)
        assertEquals(8000L, mergedFallback.todaySteps)
        assertEquals(27_000L, mergedFallback.lastNightSleep?.asleepSeconds)
        assertEquals(58L, mergedFallback.restingHeartRateBpm)

        // 当 Health Connect 已连接但同一天用户有手动睡眠时，同一天以手动睡眠为准
        val hcSleep = SleepNight(today, 6 * 3600L, null, null)
        val mergedHc = HealthSnapshotMerger.merge(
            hcSnapshot = HealthSnapshot(
                state = HealthConnectionState.CONNECTED,
                todaySteps = 9500L,
                lastNightSleep = hcSleep,
                sleep7Nights = listOf(hcSleep),
                restingHeartRateBpm = 54L
            ),
            stepSensorSupported = true,
            stepPermissionGranted = true,
            stepSamples = samples,
            manualSleeps = listOf(ManualSleepEntity(today, sleepStart, sleepEnd)),
            manualRhrs = listOf(ManualRhrEntity(today, 58)),
            today = today,
            zone = zone
        )
        assertEquals(HealthConnectionState.CONNECTED, mergedHc.state)
        assertEquals(9500L, mergedHc.todaySteps)
        assertEquals(27_000L, mergedHc.lastNightSleep?.asleepSeconds)
        assertEquals(54L, mergedHc.restingHeartRateBpm)
    }
}
