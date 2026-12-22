package com.kaigreen.xtraining.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.kaigreen.xtraining.model.Day
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min

enum class HealthConnectionState {
    NOT_AVAILABLE,
    NOT_GRANTED,
    CONNECTED,
    PHONE_SENSOR
}

data class SleepNight(
    val day: String,
    val asleepSeconds: Long,
    val startEpochMs: Long?,
    val endEpochMs: Long?,
    val isManual: Boolean = false
) {
    val asleepMinutes: Int get() = ((asleepSeconds + 30) / 60).toInt()
}

data class HealthSnapshot(
    val state: HealthConnectionState = HealthConnectionState.NOT_AVAILABLE,
    val stepSensorSupported: Boolean = true,
    val stepPermissionGranted: Boolean = false,
    val todaySteps: Long? = null,
    val steps7Days: List<Pair<String, Long>> = emptyList(),
    val lastNightSleep: SleepNight? = null,
    val sleep7Nights: List<SleepNight> = emptyList(),
    val latestHeartRateBpm: Long? = null,
    val restingHeartRateBpm: Long? = null,
    val latestWeightKg: Double? = null,
    val todayActiveKcal: Double? = null,
    val todayExerciseMinutes: Int? = null,
    val latestVo2Max: Double? = null
)

/**
 * 睡眠区间归晚 + 并集去重纯函数算法（防手机+手表双计，1:1 对齐 iOS Health.swift）
 */
object SleepMerger {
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
 * 健康数据合并优先级纯函数：
 * 1. Health Connect CONNECTED → 照旧用 Health Connect；同天若有手动睡眠以手动为准
 * 2. 否则 → 步数走手机计步器（PHONE_SENSOR），睡眠和静息心率走手动记录
 */
object HealthSnapshotMerger {
    fun merge(
        hcSnapshot: HealthSnapshot,
        stepSensorSupported: Boolean,
        stepPermissionGranted: Boolean,
        stepSamples: List<StepSample>,
        manualSleeps: List<ManualSleepEntity>,
        manualRhrs: List<ManualRhrEntity>,
        today: String = Day.today,
        zone: ZoneId = ZoneId.systemDefault()
    ): HealthSnapshot {
        val manualSleepMap = manualSleeps.associate { row ->
            val durSec = ((row.endEpochMs - row.startEpochMs) / 1000L).coerceAtLeast(0L)
            row.day to SleepNight(
                day = row.day,
                asleepSeconds = durSec,
                startEpochMs = row.startEpochMs,
                endEpochMs = row.endEpochMs,
                isManual = true
            )
        }

        val days7 = (6 downTo 0).map { offset -> Day.add(today, -offset) }

        if (hcSnapshot.state == HealthConnectionState.CONNECTED) {
            val hcSleepMap = hcSnapshot.sleep7Nights.associateBy { it.day }
            // 同一天若既有 Health Connect 又有手动睡眠，以手动为准
            val mergedSleep7 = days7.map { d ->
                manualSleepMap[d] ?: hcSleepMap[d] ?: SleepNight(d, 0L, null, null)
            }
            val latestManualRhr = manualRhrs.maxByOrNull { it.day }?.bpm?.toLong()
            return hcSnapshot.copy(
                stepSensorSupported = stepSensorSupported,
                stepPermissionGranted = stepPermissionGranted,
                sleep7Nights = mergedSleep7,
                lastNightSleep = mergedSleep7.lastOrNull()?.takeIf { it.asleepSeconds > 0L },
                restingHeartRateBpm = hcSnapshot.restingHeartRateBpm ?: latestManualRhr
            )
        }

        // 国行/无 Health Connect 回退：手机计步器 + 手动睡眠/静息心率
        val phoneSteps7 = if (stepSensorSupported && stepPermissionGranted) {
            StepCounterMath.last7Days(stepSamples, today, zone)
        } else emptyList()

        val manualSleep7 = days7.map { d ->
            manualSleepMap[d] ?: SleepNight(d, 0L, null, null)
        }
        val latestManualRhr = manualRhrs.maxByOrNull { it.day }?.bpm?.toLong()

        val effectiveState = when {
            stepSensorSupported && stepPermissionGranted -> HealthConnectionState.PHONE_SENSOR
            hcSnapshot.state == HealthConnectionState.NOT_GRANTED -> HealthConnectionState.NOT_GRANTED
            else -> HealthConnectionState.NOT_AVAILABLE
        }

        return HealthSnapshot(
            state = effectiveState,
            stepSensorSupported = stepSensorSupported,
            stepPermissionGranted = stepPermissionGranted,
            todaySteps = phoneSteps7.lastOrNull()?.second,
            steps7Days = phoneSteps7,
            lastNightSleep = manualSleep7.lastOrNull()?.takeIf { it.asleepSeconds > 0L },
            sleep7Nights = manualSleep7,
            latestHeartRateBpm = null,
            restingHeartRateBpm = latestManualRhr,
            latestWeightKg = null
        )
    }
}

/**
 * Android Health Connect + 国行手机计步器硬件传感器封装
 */
class HealthConnectRepo(private val context: Context) {
    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class)
    )

    /** 新增读取权限（活动千卡、锻炼、最大摄氧量）：只在用户打开对应习惯时按需申请 */
    fun permissionForHabit(kind: HabitKind): Set<String> = when (kind) {
        HabitKind.ACTIVE_KCAL -> setOf(HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class))
        HabitKind.EXERCISE_MIN -> setOf(HealthPermission.getReadPermission(ExerciseSessionRecord::class))
        HabitKind.VO2_MAX -> setOf(HealthPermission.getReadPermission(Vo2MaxRecord::class))
        else -> emptySet()
    }

    fun isSdkAvailable(): Boolean = runCatching {
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }.getOrDefault(false)

    fun isStepSensorSupported(): Boolean = runCatching {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    }.getOrDefault(false)

    fun isActivityRecognitionGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /** 硬件低功耗单次读取 TYPE_STEP_COUNTER 当前累计步数 */
    suspend fun readStepCounterOnce(timeoutMs: Long = 2500L): Float? = withContext(Dispatchers.Main) {
        if (!isStepSensorSupported() || !isActivityRecognitionGranted()) return@withContext null
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return@withContext null
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return@withContext null
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent?) {
                        val value = event?.values?.firstOrNull()
                        sm.unregisterListener(this)
                        if (cont.isActive) cont.resume(value)
                    }
                    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
                }
                val registered = runCatching {
                    sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                }.getOrDefault(false)
                if (!registered && cont.isActive) {
                    cont.resume(null)
                }
                cont.invokeOnCancellation {
                    runCatching { sm.unregisterListener(listener) }
                }
            }
        }
    }

    suspend fun samplePhoneStepsAndStore(dao: XTrainingDao): Boolean = withContext(Dispatchers.IO) {
        val counter = readStepCounterOnce() ?: return@withContext false
        val now = System.currentTimeMillis()
        dao.insertStepSample(StepSampleEntity(epochMs = now, counter = counter))
        val cutoff60d = now - 60L * 86_400_000L
        dao.pruneStepSamplesOlderThan(cutoff60d)
        true
    }

    suspend fun loadHealthConnectRaw(): HealthSnapshot = withContext(Dispatchers.IO) {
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

        val latestWeight = if (HealthPermission.getReadPermission(WeightRecord::class) in granted) {
            runCatching {
                val monthAgo = todayDate.minusDays(30).atStartOfDay(zone).toInstant()
                client.readRecords(
                    ReadRecordsRequest(WeightRecord::class, TimeRangeFilter.between(monthAgo, now))
                ).records.maxByOrNull { it.time }?.weight?.inKilograms
            }.getOrNull()
        } else null

        val todayStart = todayDate.atStartOfDay(zone).toInstant()
        val todayEnd = todayDate.plusDays(1).atStartOfDay(zone).toInstant()

        val activeKcal = if (HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in granted) {
            runCatching {
                val agg = client.aggregate(
                    AggregateRequest(
                        metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(todayStart, todayEnd)
                    )
                )
                agg[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
            }.getOrNull()
        } else null

        val exerciseMin = if (HealthPermission.getReadPermission(ExerciseSessionRecord::class) in granted) {
            runCatching {
                val recs = client.readRecords(
                    ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.between(todayStart, todayEnd))
                ).records
                val sec = recs.sumOf { (it.endTime.epochSecond - it.startTime.epochSecond).coerceAtLeast(0L) }
                if (sec > 0L) ((sec + 30L) / 60L).toInt() else null
            }.getOrNull()
        } else null

        val vo2Max = if (HealthPermission.getReadPermission(Vo2MaxRecord::class) in granted) {
            runCatching {
                val monthAgo = todayDate.minusDays(90).atStartOfDay(zone).toInstant()
                client.readRecords(
                    ReadRecordsRequest(Vo2MaxRecord::class, TimeRangeFilter.between(monthAgo, now))
                ).records.maxByOrNull { it.time }?.vo2MillilitersPerMinuteKilogram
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
            latestWeightKg = latestWeight,
            todayActiveKcal = activeKcal,
            todayExerciseMinutes = exerciseMin,
            latestVo2Max = vo2Max
        )
    }
}
