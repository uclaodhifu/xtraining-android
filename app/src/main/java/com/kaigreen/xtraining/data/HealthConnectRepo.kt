package com.kaigreen.xtraining.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.kaigreen.xtraining.model.Day
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

enum class HealthConnectionState {
    NOT_AVAILABLE,
    NOT_GRANTED,
    CONNECTED
}

data class SleepNight(
    val day: String,
    val asleepSeconds: Long,
    val startEpochMs: Long?,
    val endEpochMs: Long?
) {
    val asleepMinutes: Int get() = ((asleepSeconds + 30) / 60).toInt()
}

data class HealthSnapshot(
    val state: HealthConnectionState = HealthConnectionState.NOT_AVAILABLE,
    val todaySteps: Long? = null,
    val steps7Days: List<Pair<String, Long>> = emptyList(),
    val lastNightSleep: SleepNight? = null,
    val sleep7Nights: List<SleepNight> = emptyList(),
    val latestHeartRateBpm: Long? = null,
    val restingHeartRateBpm: Long? = null,
    val latestWeightKg: Double? = null
)

/**
 * 睡眠区间归晚 + 并集去重纯函数算法（防手机+手表双计，1:1 对齐 iOS Health.swift）
 */
object SleepMerger {
    /**
     * 对目标醒来日 [wakeDay] 的窗口 [前一天 18:00, 当天 18:00] 进行区间裁切与并集去重
     */
    fun mergeForNight(
        wakeDay: String,
        rawIntervalsMs: List<Pair<Long, Long>>,
        zone: ZoneId = ZoneId.systemDefault()
    ): SleepNight {
        val d = Day.parse(wakeDay) ?: LocalDate.now(zone)
        val winStart = LocalDateTime.of(d.minusDays(1), LocalTime.of(18, 0)).atZone(zone).toInstant().toEpochMilli()
        val winEnd = LocalDateTime.of(d, LocalTime.of(18, 0)).atZone(zone).toInstant().toEpochMilli()

        val clipped = rawIntervalsMs
            .filter { (s, e) -> e > s && e > winStart && s < winEnd }
            .map { (s, e) -> max(s, winStart) to min(e, winEnd) }
            .sortedBy { it.first }

        if (clipped.isEmpty()) {
            return SleepNight(wakeDay, 0L, null, null)
        }

        val merged = mutableListOf<Pair<Long, Long>>()
        for (span in clipped) {
            if (merged.isEmpty()) {
                merged += span
            } else {
                val last = merged.last()
                if (span.first <= last.second) {
                    merged[merged.lastIndex] = last.first to max(last.second, span.second)
                } else {
                    merged += span
                }
            }
        }
        val totalSec = merged.sumOf { (s, e) -> (e - s) / 1000L }
        return SleepNight(
            day = wakeDay,
            asleepSeconds = totalSec,
            startEpochMs = merged.first().first,
            endEpochMs = merged.last().second
        )
    }
}

/**
 * Android Health Connect 只读客户端封装
 * 没装 Health Connect、系统版本不支持、或用户拒绝权限时，全部安全返回 NOT_AVAILABLE / NOT_GRANTED，绝不闪退
 */
class HealthConnectRepo(private val context: Context) {
    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class)
    )

    fun isSdkAvailable(): Boolean = runCatching {
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }.getOrDefault(false)

    suspend fun loadSnapshot(): HealthSnapshot = withContext(Dispatchers.IO) {
        if (!isSdkAvailable()) {
            return@withContext HealthSnapshot(state = HealthConnectionState.NOT_AVAILABLE)
        }
        val client = runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
            ?: return@withContext HealthSnapshot(state = HealthConnectionState.NOT_AVAILABLE)

        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        if (granted.none { it in requiredPermissions }) {
            return@withContext HealthSnapshot(state = HealthConnectionState.NOT_GRANTED)
        }

        val zone = ZoneId.systemDefault()
        val todayDate = LocalDate.now(zone)

        // 1. 步数（近 7 天，每天 cumulativeSum）
        val steps7 = mutableListOf<Pair<String, Long>>()
        if (HealthPermission.getReadPermission(StepsRecord::class) in granted) {
            for (offset in 6 downTo 0) {
                val d = todayDate.minusDays(offset.toLong())
                val start = d.atStartOfDay(zone).toInstant()
                val end = d.plusDays(1).atStartOfDay(zone).toInstant()
                val sum = runCatching {
                    val agg = client.aggregate(
                        AggregateRequest(
                            metrics = setOf(StepsRecord.COUNT_TOTAL),
                            timeRangeFilter = TimeRangeFilter.between(start, end)
                        )
                    )
                    agg[StepsRecord.COUNT_TOTAL] ?: 0L
                }.getOrDefault(0L)
                steps7 += Day.format(d) to sum
            }
        }

        // 2. 睡眠（近 7 晚，区间并集去重，排除 AWAKE / OUT_OF_BED）
        val sleep7 = mutableListOf<SleepNight>()
        if (HealthPermission.getReadPermission(SleepSessionRecord::class) in granted) {
            val queryStart = todayDate.minusDays(8).atStartOfDay(zone).toInstant()
            val queryEnd = Instant.now()
            val sessions = runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        SleepSessionRecord::class,
                        TimeRangeFilter.between(queryStart, queryEnd)
                    )
                ).records
            }.getOrDefault(emptyList())

            val asleepIntervals = mutableListOf<Pair<Long, Long>>()
            for (s in sessions) {
                if (s.stages.isEmpty()) {
                    asleepIntervals += s.startTime.toEpochMilli() to s.endTime.toEpochMilli()
                } else {
                    for (st in s.stages) {
                        if (st.stage != SleepSessionRecord.STAGE_TYPE_AWAKE &&
                            st.stage != SleepSessionRecord.STAGE_TYPE_OUT_OF_BED &&
                            st.stage != SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED
                        ) {
                            asleepIntervals += st.startTime.toEpochMilli() to st.endTime.toEpochMilli()
                        }
                    }
                }
            }
            for (offset in 6 downTo 0) {
                val d = todayDate.minusDays(offset.toLong())
                sleep7 += SleepMerger.mergeForNight(Day.format(d), asleepIntervals, zone)
            }
        }

        // 3. 心率与静息心率
        val weekAgo = todayDate.minusDays(7).atStartOfDay(zone).toInstant()
        val now = Instant.now()
        val latestHr = if (HealthPermission.getReadPermission(HeartRateRecord::class) in granted) {
            runCatching {
                client.readRecords(
                    ReadRecordsRequest(HeartRateRecord::class, TimeRangeFilter.between(weekAgo, now))
                ).records.flatMap { it.samples }.maxByOrNull { it.time }?.beatsPerMinute
            }.getOrNull()
        } else null

        val latestRhr = if (HealthPermission.getReadPermission(RestingHeartRateRecord::class) in granted) {
            runCatching {
                client.readRecords(
                    ReadRecordsRequest(RestingHeartRateRecord::class, TimeRangeFilter.between(weekAgo, now))
                ).records.maxByOrNull { it.time }?.beatsPerMinute
            }.getOrNull()
        } else null

        // 4. 体重（仅读取参考，展示固定 kg）
        val latestWeight = if (HealthPermission.getReadPermission(WeightRecord::class) in granted) {
            runCatching {
                val monthAgo = todayDate.minusDays(30).atStartOfDay(zone).toInstant()
                client.readRecords(
                    ReadRecordsRequest(WeightRecord::class, TimeRangeFilter.between(monthAgo, now))
                ).records.maxByOrNull { it.time }?.weight?.inKilograms
            }.getOrNull()
        } else null

        HealthSnapshot(
            state = HealthConnectionState.CONNECTED,
            todaySteps = steps7.lastOrNull()?.second,
            steps7Days = steps7,
            lastNightSleep = sleep7.lastOrNull()?.takeIf { it.asleepSeconds > 0 },
            sleep7Nights = sleep7,
            latestHeartRateBpm = latestHr,
            restingHeartRateBpm = latestRhr,
            latestWeightKg = latestWeight
        )
    }
}
