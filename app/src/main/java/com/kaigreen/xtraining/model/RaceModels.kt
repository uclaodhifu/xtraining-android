package com.kaigreen.xtraining.model

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Serializable
data class EventsPayload(
    val updated: String? = null,
    val events: List<RaceEvent> = emptyList()
)

@Serializable
data class RaceResultGroup(
    val d: String = "",
    val t: List<String> = emptyList()
)

@Serializable
data class RaceEvent(
    val id: String,
    val date: String? = null,
    val end: String? = null,
    val name: String,
    val en: String? = null,
    val city: String? = null,
    val country: String? = null,
    val org: String = "",
    val level: String = "",
    val divs: String? = null,
    val desc: String? = null,
    val dy: String? = null,
    val dyHome: String? = null,
    val url: String? = null,
    val region: String? = null,
    val time: String? = null,
    val est: Boolean? = null,
    val tz: Double? = null,
    val lt: String? = null,
    val res: List<RaceResultGroup>? = null,
    val resNote: String? = null
) {
    val effectiveRegion: String get() = region ?: "cn"

    fun isPast(today: String = Day.today): Boolean {
        val d = date ?: return false
        return (end ?: d) < today
    }

    fun daysUntil(today: String = Day.today): Int? {
        val d = date ?: return null
        return Day.between(today, d)
    }

    fun displayName(isChinese: Boolean): String =
        if (isChinese) name else (en?.takeIf { it.isNotBlank() } ?: name)

    fun startEpochMillis(): Long? {
        val d = date?.let { Day.parse(it) } ?: return null
        val tStr = if (!lt.isNullOrBlank() && tz != null) lt else (time ?: "09:00")
        val parts = tStr.split(":")
        val hh = parts.getOrNull(0)?.toIntOrNull() ?: 9
        val mm = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val ldt = LocalDateTime.of(d, LocalTime.of(hh.coerceIn(0, 23), mm.coerceIn(0, 59)))
        val zone: ZoneId = if (!lt.isNullOrBlank() && tz != null) {
            ZoneOffset.ofTotalSeconds((tz * 3600).toInt())
        } else {
            ZoneId.of("Asia/Shanghai")
        }
        return ldt.atZone(zone).toInstant().toEpochMilli()
    }

    fun isMultiDay(): Boolean = !date.isNullOrBlank() && !end.isNullOrBlank() && end != date

    fun timeText(isChinese: Boolean): String {
        val startMs = startEpochMillis() ?: return ""
        val inst = Instant.ofEpochMilli(startMs)
        return if (isChinese) {
            val bj = inst.atZone(ZoneId.of("Asia/Shanghai"))
            val base = "北京 ${bj.monthValue}/${bj.dayOfMonth} ${String.format(Locale.US, "%02d:%02d", bj.hour, bj.minute)}"
            val localPart = if (!lt.isNullOrBlank()) " · 当地 $lt" else ""
            val estPart = if (est == true) " 预计" else ""
            base + localPart + estPart
        } else {
            val loc = inst.atZone(ZoneId.systemDefault())
            val fmt = DateTimeFormatter.ofPattern("MMM d HH:mm", Locale.US)
            loc.format(fmt) + if (est == true) " est." else ""
        }
    }
}

@Serializable
data class LivePayload(
    val live: Map<String, LiveInfo> = emptyMap()
)

@Serializable
data class LiveInfo(
    val s: String = "",
    val url: String? = null,
    val note: String? = null
)

@Serializable
data class ScienceDoc(
    val updated: String = "2026-11-27",
    val refs: List<ScienceRef> = emptyList(),
    val rules: ScienceRules = ScienceRules()
)

@Serializable
data class ScienceRef(
    val year: String = "",
    val text: String = "",
    val src: String = "",
    val url: String = ""
)

@Serializable
data class ScienceRules(
    val setsMin: Double = 10.0,
    val setsMax: Double = 20.0,
    val freqMin: Double = 2.0,
    val repsMin: Double = 5.0,
    val repsMax: Double = 20.0,
    val gapMax: Int = 5,
    val setsTip: String = "",
    val freqTip: String = "",
    val repsTip: String = "",
    val gapTip: String = "",
    val longTip: String = ""
)

enum class OverloadState { NONE, DONE, SAME, MISS, DELOAD }

data class OverloadPoint(
    val date: String,
    val weightKg: Double,
    val reps: Double,
    val e1: Double,
    val volume: Double
)

data class ExerciseOverloadSummary(
    val name: String,
    val part: String,
    val points: List<OverloadPoint>,
    val state: OverloadState,
    val missStreak: Int,
    val addWeightReady: Boolean,
    val nextTargetKg: Double,
    val nextTargetReps: Double,
    val gainPct: Double?,
    val target: com.kaigreen.xtraining.data.ProgressJudge.Target? = null
)
