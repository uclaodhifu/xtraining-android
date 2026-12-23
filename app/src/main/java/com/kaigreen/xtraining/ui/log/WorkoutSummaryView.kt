package com.kaigreen.xtraining.ui.log

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.theme.*
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 练完小结纯数据模型（1:1 移植 iOS WorkoutSummaryView.swift 的 WorkoutSummary，可独立单元测试）
 */
data class WorkoutSummary(
    val date: String,
    val title: String,
    val doneSets: Int,
    val totalSets: Int,
    val volumeKg: Double,
    val minutes: Int?,
    val prev: Prev?,
    val rows: List<Row>,
    val partLevel: Map<String, Double>,
    val showBackFigure: Boolean
) {
    data class Prev(
        val date: String,
        val sets: Int,
        val volumeKg: Double,
        val minutes: Int?
    )

    data class Row(
        val id: String,
        val exerciseName: String,
        val displayName: String,
        val bestText: String,
        val deltaText: String?,
        val trend: Trend,
        val isPR: Boolean
    )

    val prCount: Int get() = rows.count { it.isPR }

    companion object {
        /** 点保存时是否弹出小结：日期是今天 + 今天还没标记练完 + 至少完成 1 组力量或计时动作 */
        fun shouldPresent(
            workout: Workout,
            doneDays: Set<String>,
            today: String = Day.today,
            customPartMap: Map<String, String> = emptyMap()
        ): Boolean {
            if (workout.date != today || today in doneDays) return false
            return AutoRest.effectiveProgress(workout.exercises, customPartMap).first > 0
        }

        /**
         * 构建练完小结：
         * - 刚练完预览时传 nowSec = System.currentTimeMillis() / 1000.0
         * - 首页只读查看时传 endSec = workout.editedAt，隔几小时再看时长不变
         */
        fun build(
            workout: Workout,
            history: List<Workout>,
            endSec: Double = System.currentTimeMillis() / 1000.0,
            customPartMap: Map<String, String> = emptyMap(),
            timedMap: Map<String, Boolean> = emptyMap(),
            isLbFor: (String) -> Boolean = { false },
            isChinese: Boolean = true
        ): WorkoutSummary {
            val strengthExercises = workout.exercises.filter { !it.isCardio(customPartMap) }
            var doneSets = 0
            var totalSets = 0
            var volumeKg = 0.0
            val partDoneCount = mutableMapOf<String, Int>()
            val partLevel = mutableMapOf<String, Double>()

            for (ex in strengthExercises) {
                totalSets += ex.sets.size
                val completed = AutoRest.completedSets(ex, workout.exercises, customPartMap)
                doneSets += completed.size
                val timed = TimedExercise.isTimed(ex.name, timedMap, customPartMap)
                if (!timed) {
                    for (s in completed) {
                        volumeKg += s.weight * s.reps
                    }
                }
                if (completed.isNotEmpty()) {
                    val mainPart = Parts.of(ex.name, customPartMap) ?: workout.parts.firstOrNull { it != "有氧" }
                    if (mainPart != null) {
                        partDoneCount[mainPart] = (partDoneCount[mainPart] ?: 0) + completed.size
                        partLevel[mainPart] = 1.0
                    }
                    val zhName = DataVocab.englishToChineseExercise[ex.name.lowercase(Locale.US)] ?: ex.name
                    val lib = ExerciseLib.find(zhName)
                    if (lib != null) {
                        for (ap in lib.secondary) {
                            partLevel[ap] = max(partLevel[ap] ?: 0.0, 0.35)
                        }
                    }
                }
            }

            val primaryPart = partDoneCount.entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .firstOrNull()?.key
                ?: workout.parts.firstOrNull { it != "有氧" }

            val title = if (primaryPart != null) {
                val pName = DataVocab.partLabel(primaryPart, isChinese)
                if (isChinese) "$pName，练完了" else "$pName, Done"
            } else {
                if (isChinese) "今天练完了" else "Workout Done"
            }

            val minutes = TimedExercise.workoutMinutes(startMs = workout.createdAt, endSec = endSec)

            val olderSorted = history
                .filter { it.id != workout.id && it.date < workout.date }
                .sortedWith(compareByDescending<Workout> { it.date }.thenByDescending { it.createdAt })

            val prevSession = primaryPart?.let { p ->
                olderSorted.firstOrNull { p in it.parts && it.exercisesOf(p, customPartMap).isNotEmpty() }
            }

            val prevSummary = prevSession?.let { pw ->
                val pSets = AutoRest.effectiveProgress(pw.exercises, customPartMap).first
                val pVol = AutoRest.effectiveVolumeKg(
                    exercises = pw.exercises,
                    customPartMap = customPartMap,
                    isTimed = { n -> TimedExercise.isTimed(n, timedMap, customPartMap) }
                )
                val pMins = TimedExercise.workoutMinutes(startMs = pw.createdAt, endSec = pw.editedAt)
                Prev(date = pw.date, sets = pSets, volumeKg = pVol, minutes = pMins)
            }

            val rows = mutableListOf<Row>()
            for (ex in strengthExercises) {
                val completed = AutoRest.completedSets(ex, workout.exercises, customPartMap)
                if (completed.isEmpty()) continue
                val exLb = isLbFor(ex.name)
                val exUnit = if (exLb) "lb" else "kg"
                val displayName = DataVocab.exerciseDisplayName(ex.name, isChinese)
                val prevExSets = olderSorted.firstNotNullOfOrNull { oldW ->
                    val pe = oldW.exercises.firstOrNull { it.name == ex.name } ?: return@firstNotNullOfOrNull null
                    val done = AutoRest.completedSets(pe, oldW.exercises, customPartMap)
                    done.takeIf { it.isNotEmpty() }
                }

                if (TimedExercise.isTimed(ex.name, timedMap, customPartMap)) {
                    val bestSet = completed.maxByOrNull { TimedExercise.seconds(it) } ?: completed.first()
                    val bestText = TimedExercise.setLabel(bestSet, inLb = exLb)
                    val histBestSec = olderSorted.mapNotNull { oldW ->
                        val pe = oldW.exercises.firstOrNull { it.name == ex.name } ?: return@mapNotNull null
                        val done = AutoRest.completedSets(pe, oldW.exercises, customPartMap)
                        TimedExercise.bestSeconds(done).takeIf { it > 0.0 }
                    }.maxOrNull()

                    if (prevExSets == null) {
                        rows.add(
                            Row(
                                id = ex.localId,
                                exerciseName = ex.name,
                                displayName = displayName,
                                bestText = bestText,
                                deltaText = if (isChinese) "第一次练" else "First time",
                                trend = Trend.NONE,
                                isPR = false
                            )
                        )
                    } else {
                        val d = TimedExercise.deltaDisplay(
                            today = completed,
                            previous = prevExSets,
                            allTimeBestSecondsBeforeToday = histBestSec,
                            isChinese = isChinese
                        )
                        if (d != null) {
                            rows.add(
                                Row(
                                    id = ex.localId,
                                    exerciseName = ex.name,
                                    displayName = displayName,
                                    bestText = bestText,
                                    deltaText = if (d.isPR) (if (isChinese) "新纪录" else "PR") else d.text,
                                    trend = d.trend,
                                    isPR = d.isPR
                                )
                            )
                        } else {
                            rows.add(
                                Row(
                                    id = ex.localId,
                                    exerciseName = ex.name,
                                    displayName = displayName,
                                    bestText = bestText,
                                    deltaText = if (isChinese) "持平" else "Even",
                                    trend = Trend.SAME,
                                    isPR = false
                                )
                            )
                        }
                    }
                } else {
                    val bestSet = run {
                        val scored = ProgressJudge.best(completed)
                        if (scored != null) {
                            completed.firstOrNull {
                                abs(it.weight - scored.weight) < 0.001 && abs(it.reps - scored.reps) < 0.001
                            } ?: completed.maxByOrNull { it.weight } ?: completed.first()
                        } else {
                            completed.maxByOrNull { it.weight } ?: completed.first()
                        }
                    }
                    val wDisp = WU.displayStringFromStoredKg(bestSet.w, exLb)
                    val bestText = when {
                        wDisp.isNotEmpty() && bestSet.r.trim().isNotEmpty() -> "$wDisp $exUnit × ${bestSet.r.trim()}"
                        wDisp.isNotEmpty() -> "$wDisp $exUnit"
                        else -> if (isChinese) "${bestSet.r.trim()} 次" else "${bestSet.r.trim()} reps"
                    }
                    val histBestKg = olderSorted.mapNotNull { oldW ->
                        val pe = oldW.exercises.firstOrNull { it.name == ex.name } ?: return@mapNotNull null
                        val done = AutoRest.completedSets(pe, oldW.exercises, customPartMap)
                        ProgressJudge.best(done)?.weight?.takeIf { it > 0.0 }
                    }.maxOrNull()

                    if (prevExSets == null) {
                        rows.add(
                            Row(
                                id = ex.localId,
                                exerciseName = ex.name,
                                displayName = displayName,
                                bestText = bestText,
                                deltaText = if (isChinese) "第一次练" else "First time",
                                trend = Trend.NONE,
                                isPR = false
                            )
                        )
                    } else {
                        val d = ProgressJudge.deltaDisplay(
                            today = completed,
                            previous = prevExSets,
                            allTimeBestBeforeToday = histBestKg,
                            inLb = exLb,
                            isChinese = isChinese,
                            deloadPlanned = ProgressJudge.deloadDue(
                                olderSorted.asReversed().mapNotNull { oldW ->
                                    oldW.exercises.firstOrNull { it.name == ex.name }
                                        ?.let { AutoRest.completedSets(it, oldW.exercises, customPartMap) }
                                        ?.takeIf { it.isNotEmpty() }
                                }.map { ProgressJudge.best(it) }
                            )
                        )
                        if (d != null) {
                            val isPR = d.first == "PR"
                            val trend = when {
                                isPR || d.second == ProgressVerdict.UP -> Trend.UP
                                d.second == ProgressVerdict.DOWN -> Trend.DOWN
                                else -> Trend.SAME
                            }
                            rows.add(
                                Row(
                                    id = ex.localId,
                                    exerciseName = ex.name,
                                    displayName = displayName,
                                    bestText = bestText,
                                    deltaText = if (isPR) (if (isChinese) "新纪录" else "PR") else d.first,
                                    trend = trend,
                                    isPR = isPR
                                )
                            )
                        } else {
                            rows.add(
                                Row(
                                    id = ex.localId,
                                    exerciseName = ex.name,
                                    displayName = displayName,
                                    bestText = bestText,
                                    deltaText = if (isChinese) "持平" else "Even",
                                    trend = Trend.SAME,
                                    isPR = false
                                )
                            )
                        }
                    }
                }
            }

            return WorkoutSummary(
                date = workout.date,
                title = title,
                doneSets = doneSets,
                totalSets = totalSets,
                volumeKg = volumeKg,
                minutes = minutes,
                prev = prevSummary,
                rows = rows,
                partLevel = partLevel,
                showBackFigure = primaryPart == "背"
            )
        }
    }
}

/**
 * 练完小结全屏页面（对照 6-log-new.jpg 右图与 iOS WorkoutSummaryView.swift）：
 * - 刚练完确认模式（readOnly = false）：左上角「返回修改」（不提交），底部「完成」（幂等提交）
 * - 首页再看模式（readOnly = true）：左上角「编辑」，底部「关闭」，时长按 editedAt 冻结
 * - 不含分享按钮；支持系统返回键退一层
 */
@Composable
fun WorkoutSummaryOverlay(
    summary: WorkoutSummary,
    mood: Int?,
    note: String,
    globalLb: Boolean,
    readOnly: Boolean,
    customPartMap: Map<String, String> = emptyMap(),
    onMoodChange: (Int?) -> Unit,
    onNoteChange: (String) -> Unit,
    onBack: () -> Unit,
    onConfirm: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    // 防连点两次「完成」
    var submitted by remember(summary.date, readOnly) { mutableStateOf(false) }

    BackHandler {
        onBack()
    }

    val unit = if (globalLb) "lb" else "kg"
    val fmtInt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val displayVol = if (globalLb) WU.display(summary.volumeKg, true) else summary.volumeKg
    val volText = "${fmtInt.format(displayVol.roundToInt())} $unit"
    val setsText = if (summary.doneSets < summary.totalSets && summary.totalSets > 0) {
        if (isZh) "${summary.doneSets} / ${summary.totalSets} 组" else "${summary.doneSets} / ${summary.totalSets} sets"
    } else {
        if (isZh) "${summary.doneSets} 组" else "${summary.doneSets} sets"
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = cs.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 顶部栏：左上角「返回修改」或「编辑」（48dp 点击区）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = {
                        Haptics.tap(view)
                        onBack()
                    },
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Text(
                        text = if (readOnly) {
                            if (isZh) "编辑" else "Edit"
                        } else {
                            if (isZh) "返回修改" else "Back to Edit"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = Day.shortLabel(summary.date, isZh),
                    color = cs.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. 头部：标题 + PR 徽章 + 核心数字 + 肌肉图
                GlassCard(cornerRadius = 28.dp, padding = 18.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = summary.title,
                                color = cs.onSurface,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (summary.prCount > 0) {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(ProgressColors.up.copy(alpha = if (p.isDark) 0.22f else 0.14f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.EmojiEvents,
                                        contentDescription = null,
                                        tint = ProgressColors.up,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (isZh) "${summary.prCount} 项新纪录" else "${summary.prCount} New PR",
                                        color = ProgressColors.up,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            // 核心指标：组数 / 总重量 / 时长（拿不到时长就不显示）
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                SummaryStatItem(
                                    modifier = Modifier.alignByBaseline(),
                                    label = if (isZh) "组数" else "Sets",
                                    value = setsText
                                )
                                if (summary.volumeKg > 0.0) {
                                    SummaryStatItem(
                                    modifier = Modifier.alignByBaseline(),
                                        label = if (isZh) "总重量" else "Volume",
                                        value = volText
                                    )
                                }
                                summary.minutes?.let { mins ->
                                    SummaryStatItem(
                                    modifier = Modifier.alignByBaseline(),
                                        label = if (isZh) "时长" else "Duration",
                                        value = if (isZh) "$mins 分钟" else "$mins min"
                                    )
                                }
                            }
                        }

                        if (summary.partLevel.isNotEmpty()) {
                            Spacer(Modifier.width(12.dp))
                            BodyFigureCanvas(
                                back = summary.showBackFigure,
                                partLevel = { part -> summary.partLevel[part] ?: 0.0 },
                                accentColor = cs.primary,
                                modifier = Modifier.size(width = 64.dp, height = 128.dp)
                            )
                        }
                    }

                    // 与上次对比（没有上次就不显示）
                    summary.prev?.let { prev ->
                        Spacer(Modifier.height(12.dp))
                        GlassDivider()
                        Spacer(Modifier.height(10.dp))
                        val diffSets = summary.doneSets - prev.sets
                        val diffVolDisp = if (globalLb) {
                            WU.display(summary.volumeKg - prev.volumeKg, true)
                        } else {
                            summary.volumeKg - prev.volumeKg
                        }
                        val diffVolInt = diffVolDisp.roundToInt()
                        val partsList = buildList {
                            if (diffSets != 0) {
                                val sign = if (diffSets > 0) "+" else DeltaCalc.MINUS
                                add(if (isZh) "组数 $sign${abs(diffSets)}" else "Sets $sign${abs(diffSets)}")
                            } else {
                                add(if (isZh) "组数持平" else "Sets even")
                            }
                            if (summary.volumeKg > 0.0 && prev.volumeKg > 0.0) {
                                if (diffVolInt != 0) {
                                    val sign = if (diffVolInt > 0) "+" else DeltaCalc.MINUS
                                    add(
                                        if (isZh) "总重量 $sign${fmtInt.format(abs(diffVolInt))} $unit"
                                        else "Volume $sign${fmtInt.format(abs(diffVolInt))} $unit"
                                    )
                                } else {
                                    add(if (isZh) "总重量持平" else "Volume even")
                                }
                            }
                        }
                        Text(
                            text = (if (isZh) "对比上次（${Day.shortLabel(prev.date, true)}）：" else "Vs last (${Day.shortLabel(prev.date, false)}): ") +
                                partsList.joinToString(" · "),
                            color = cs.onSurfaceVariant,
                            fontSize = 13.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }

                // 2. 每个动作最好一组与涨跌
                if (summary.rows.isNotEmpty()) {
                    GlassCard(cornerRadius = 28.dp, padding = 16.dp) {
                        Text(
                            text = if (isZh) "本次动作" else "Exercises",
                            color = cs.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(10.dp))
                        summary.rows.forEachIndexed { idx, row ->
                            if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                            val part = Parts.of(row.exerciseName, customPartMap)
                            val initial = (part?.let { DataVocab.partLabel(it, isZh) } ?: row.displayName).take(1)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(cs.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = initial,
                                        color = cs.onSurfaceVariant,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = row.displayName,
                                        color = cs.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = row.bestText,
                                        color = cs.onSurfaceVariant,
                                        fontSize = 13.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                                row.deltaText?.let { dt ->
                                    val c = when {
                                        row.isPR || row.trend == Trend.UP -> ProgressColors.up
                                        row.trend == Trend.DOWN -> ProgressColors.down
                                        else -> cs.onSurfaceVariant
                                    }
                                    Text(
                                        text = dt,
                                        color = c,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. 心情与备注（5 档编号与 iOS Parts.moods 一致）
                GlassCard(cornerRadius = 28.dp, padding = 16.dp) {
                    Text(
                        text = if (isZh) "今天感觉怎么样" else "How did the workout feel?",
                        color = cs.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (i in 0 until 5) {
                            val selected = (mood == i)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) cs.primary else cs.surfaceContainerHighest)
                                    .clickable(enabled = !readOnly) {
                                        Haptics.tap(view)
                                        onMoodChange(if (selected) null else i)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = DataVocab.moodLabel(i, isZh),
                                    color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    if (readOnly) {
                        val trimmed = note.trim()
                        if (trimmed.isNotEmpty()) {
                            Text(
                                text = trimmed,
                                color = cs.onSurfaceVariant,
                                fontSize = 14.sp,
                                lineHeight = 20.sp
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.surfaceContainerHighest)
                                .padding(12.dp)
                        ) {
                            if (note.isEmpty()) {
                                Text(
                                    text = if (isZh) "写点今天的体感或备注（可选）" else "Add a note (optional)",
                                    color = cs.onSurfaceVariant.copy(alpha = 0.65f),
                                    fontSize = 14.sp
                                )
                            }
                            BasicTextField(
                                value = note,
                                onValueChange = onNoteChange,
                                textStyle = TextStyle(color = cs.onSurface, fontSize = 15.sp),
                                cursorBrush = SolidColor(cs.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // 底部主按钮：「完成」或「关闭」
            Button(
                onClick = {
                    if (readOnly) {
                        Haptics.tap(view)
                        onConfirm()
                    } else if (!submitted) {
                        submitted = true
                        Haptics.success(view)
                        onConfirm()
                    }
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .height(52.dp)
            ) {
                Text(
                    text = if (readOnly) (if (isZh) "关闭" else "Close") else (if (isZh) "完成" else "Done"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SummaryStatItem(label: String, value: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            color = cs.onSurface,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Text(
            text = label,
            color = cs.onSurfaceVariant,
            fontSize = 12.sp
        )
    }
}
