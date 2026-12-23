package com.kaigreen.xtraining.ui.start

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.ProgressJudge
import com.kaigreen.xtraining.data.TimedExercise
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.exlib.ExerciseThumbImage
import com.kaigreen.xtraining.ui.theme.*
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 开始训练第二页纯逻辑层（可单测，1:1 对照 iOS StartTrainingView.swift）：
 * - 汇总预览动作（模板日优先；未开计划时取选中部位上次练过的动作）
 * - 构造开练用的 Workout（若已有草稿则由调用方直接进草稿，绝不覆盖）
 */
object StartTrainingLogic {
    data class PreviewExercise(
        val name: String,
        val sets: Int,
        val targetText: String,
        val lastText: String,
        val part: String?,
        val prepEx: PrepEx? = null
    )

    data class Overview(
        val parts: List<String>,
        val exercises: List<PreviewExercise>,
        val totalSets: Int,
        val estMinutes: Int,
        val primaryParts: Set<String>,
        val assistParts: Set<String>
    )

    fun buildOverview(
        cycle: Cycle,
        selectedDayIndex: Int?,
        manualParts: List<String>,
        workouts: List<Workout>,
        today: String,
        customPartMap: Map<String, String> = emptyMap(),
        timedMap: Map<String, Boolean> = emptyMap(),
        isLbFor: (String) -> Boolean = { false },
        isChinese: Boolean = true
    ): Overview {
        val useTemplate = cycle.on && selectedDayIndex != null && selectedDayIndex in cycle.steps.indices
        val parts = if (useTemplate) {
            cycle.effectiveParts(selectedDayIndex!!, customPartMap)
        } else {
            Parts.sortParts(manualParts)
        }

        val prepList: List<PrepEx> = if (useTemplate) {
            cycle.plan(selectedDayIndex!!)
        } else {
            emptyList()
        }

        val previewExs = if (prepList.isNotEmpty()) {
            prepList.map { px ->
                val isTimed = TimedExercise.isTimed(px.name, timedMap, customPartMap)
                val targetStr = formatTarget(px.sets, px.reps, isTimed, isChinese)
                val lastStr = formatLastPerformance(px.name, workouts, today, isTimed, isLbFor(px.name), customPartMap, isChinese)
                PreviewExercise(
                    name = px.name,
                    sets = px.sets.coerceAtLeast(1),
                    targetText = targetStr,
                    lastText = lastStr,
                    part = Parts.of(px.name, customPartMap),
                    prepEx = px
                )
            }
        } else if (parts.isNotEmpty()) {
            // 没配模板时，从历史记录找出对应部位上次练过的动作
            val lastMatching = workouts
                .filter { w -> w.exercises.isNotEmpty() && w.parts.any { it in parts } }
                .sortedByDescending { it.date }
                .firstOrNull()
            val exList = lastMatching?.exercises
                ?.filter { ex ->
                    val ep = Parts.of(ex.name, customPartMap)
                    ep == null || ep in parts
                }
                .orEmpty()
            exList.map { ex ->
                val isTimed = TimedExercise.isTimed(ex.name, timedMap, customPartMap)
                val setsCount = ex.sets.size.coerceAtLeast(1)
                val targetStr = if (isTimed) {
                    val sec = TimedExercise.bestSeconds(ex.sets).roundToInt().takeIf { it > 0 } ?: 60
                    if (isChinese) "$setsCount 组 · ${TimedExercise.text(sec)}" else "$setsCount × ${TimedExercise.text(sec)}"
                } else {
                    val range = ProgressJudge.defaultRange(ex.name)
                    "$setsCount × ${range.low}-${range.high}"
                }
                val lastStr = formatLastPerformance(ex.name, workouts, today, isTimed, isLbFor(ex.name), customPartMap, isChinese)
                PreviewExercise(
                    name = ex.name,
                    sets = setsCount,
                    targetText = targetStr,
                    lastText = lastStr,
                    part = Parts.of(ex.name, customPartMap),
                    prepEx = null
                )
            }
        } else {
            emptyList()
        }

        val totalSets = previewExs.sumOf { it.sets }
        val estMin = if (totalSets > 0) max(15, totalSets * 4) else 0

        val primary = parts.filter { it != "有氧" }.toMutableSet()
        val assist = mutableSetOf<String>()
        for (ex in previewExs) {
            ExerciseLib.findExact(ex.name)?.let { info ->
                primary.add(info.part)
                info.secondary.forEach { sec ->
                    if (sec !in primary) assist.add(sec)
                }
            }
        }
        assist.removeAll(primary)

        return Overview(
            parts = parts,
            exercises = previewExs,
            totalSets = totalSets,
            estMinutes = estMin,
            primaryParts = primary,
            assistParts = assist
        )
    }

    private fun formatTarget(sets: Int, reps: String, isTimed: Boolean, isChinese: Boolean): String {
        val n = sets.coerceAtLeast(1)
        if (isTimed) {
            val sec = reps.trim().toIntOrNull() ?: 60
            return if (isChinese) "$n 组 · ${TimedExercise.text(sec)}" else "$n × ${TimedExercise.text(sec)}"
        }
        return if (reps.isBlank()) {
            if (isChinese) "$n 组" else "$n sets"
        } else {
            "$n × $reps"
        }
    }

    private fun formatLastPerformance(
        name: String,
        workouts: List<Workout>,
        today: String,
        isTimed: Boolean,
        inLb: Boolean,
        customPartMap: Map<String, String>,
        isChinese: Boolean
    ): String {
        val prev = workouts
            .filter { it.date < today }
            .sortedByDescending { it.date }
            .mapNotNull { w -> w.exercises.firstOrNull { it.name == name && it.sets.isNotEmpty() } }
            .firstOrNull()
            ?: return if (isChinese) "还没练过" else "Not trained yet"

        if (prev.isCardio(customPartMap)) {
            val m = prev.cardioMinutes.roundToInt()
            return if (m > 0) (if (isChinese) "上次 $m 分钟" else "Last $m min") else (if (isChinese) "还没练过" else "Not trained yet")
        }
        if (isTimed) {
            val sec = TimedExercise.bestSeconds(prev.sets).roundToInt()
            return if (sec > 0) {
                if (isChinese) "上次 ${TimedExercise.text(sec)}" else "Last ${TimedExercise.text(sec)}"
            } else {
                if (isChinese) "还没练过" else "Not trained yet"
            }
        }
        val best = ProgressJudge.best(prev.sets) ?: return if (isChinese) "还没练过" else "Not trained yet"
        val u = if (inLb) "lb" else "kg"
        val wStr = WU.fmtNum(WU.display(best.weight, inLb))
        val rStr = WU.fmtNum(best.reps)
        return if (isChinese) "上次 $wStr $u × $rStr" else "Last $wStr $u × $rStr"
    }

    /** 根据选中预览生成带预填动作的起始动作列表 */
    fun buildInitialExercises(
        overview: Overview,
        customPartMap: Map<String, String> = emptyMap(),
        timedMap: Map<String, Boolean> = emptyMap()
    ): List<Exercise> = overview.exercises.map { item ->
        val px = item.prepEx
        if (px != null) {
            Exercise(
                name = px.name,
                setup = px.note,
                sets = px.setRows(customPartMap).map { row ->
                    row.copy(done = null)
                }
            )
        } else {
            val isTimed = TimedExercise.isTimed(item.name, timedMap, customPartMap)
            val rows = List(item.sets.coerceAtLeast(1)) {
                SetRow(w = "", r = if (isTimed) "" else "", done = null)
            }
            Exercise(name = item.name, sets = rows)
        }
    }
}

private val partsSaver = listSaver<List<String>, String>(save = { it }, restore = { it })

/**
 * 开始训练第二页（PR 6.1，1:1 对照 iOS StartTrainingView.swift 与 2-start.jpg）：
 * - 顶部横向可滑训练日小格（今天排第一，点了只是选中，提示「选一天，再点下面的开始」）
 * - 没计划时自选部位，手动选部位自动通过 matchingPlanDayIndex 匹配模板日
 * - 选中日概览卡（部位、动作数、组数、约分钟、主练/辅助肌肉图）
 * - 每个动作一行（缩略图/部位首字、名字、组数×目标或计时时长、上次成绩），点一行看要领
 * - 底部开始按钮 + 有氧 / 今天休息 / 编辑计划
 */
@Composable
fun StartTrainingScreen(
    state: UiState,
    initialParts: List<String>,
    onStartWorkout: (parts: List<String>, exercises: List<Exercise>) -> Unit,
    onOpenCardio: () -> Unit,
    onToggleRest: () -> Unit,
    onOpenCycleEditor: () -> Unit,
    onInspectExercise: (ExerciseInfo) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val cycle = state.settings.cycle
    val customPartMap = state.settings.customPartMap

    val orderedDays = remember(cycle, state.today) {
        if (cycle.on && cycle.steps.isNotEmpty()) {
            cycle.orderedSelectableDayIndices(cycle.index(state.today))
        } else emptyList()
    }

    // 看完动作详情回来还停在刚才选的那天 / 部位
    var selectedDayIndex by rememberSaveable(cycle, state.today) {
        mutableStateOf(orderedDays.firstOrNull())
    }
    var manualParts by rememberSaveable(initialParts, cycle, stateSaver = partsSaver) {
        mutableStateOf(
            if (cycle.on && orderedDays.isNotEmpty()) {
                cycle.effectiveParts(orderedDays.first(), customPartMap)
            } else {
                initialParts
            }
        )
    }

    val overview = remember(
        cycle, selectedDayIndex, manualParts, state.workouts, state.today, customPartMap, state.settings.timedMap, isZh
    ) {
        StartTrainingLogic.buildOverview(
            cycle = cycle,
            selectedDayIndex = selectedDayIndex,
            manualParts = manualParts,
            workouts = state.workouts,
            today = state.today,
            customPartMap = customPartMap,
            timedMap = state.settings.timedMap,
            isLbFor = { state.isLbFor(it) },
            isChinese = isZh
        )
    }

    val isTodayRest = state.today in state.settings.restDays
    val startBtnTitle = when {
        state.hasDraft -> if (isZh) "继续当前训练" else "Continue Draft"
        overview.parts.isNotEmpty() -> {
            val joined = DataVocab.partsJoined(overview.parts, "+", isZh)
            if (isZh) "开始 · $joined" else "Start · $joined"
        }
        else -> if (isZh) "开始训练" else "Start Workout"
    }

    Surface(modifier = Modifier.fillMaxSize(), color = cs.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // 顶栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            Haptics.tap(view)
                            onBack()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = if (isZh) "返回" else "Back")
                    }
                    Text(
                        text = if (isZh) "开始训练" else "Start Workout",
                        color = cs.onBackground,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                TextButton(
                    onClick = {
                        Haptics.tap(view)
                        onOpenCycleEditor()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(if (isZh) "编辑计划" else "Edit Plan", fontWeight = FontWeight.SemiBold)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. 有计划：一排可横向滑动的训练日小格（今天排第一）
                if (orderedDays.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isZh) "选一天，再点下面的开始" else "Pick a day, then tap Start below",
                            color = cs.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            orderedDays.forEachIndexed { pos, idx ->
                                val parts = cycle.effectiveParts(idx, customPartMap)
                                val selected = idx == selectedDayIndex
                                val dayTag = if (pos == 0) {
                                    if (isZh) "今天 · ${cycle.dayLabel(idx, true)}" else "Today · ${cycle.dayLabel(idx, false)}"
                                } else {
                                    cycle.dayLabel(idx, isZh)
                                }
                                val name = Cycle.stepName(parts, isZh)
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (selected) cs.primaryContainer else cs.surfaceContainer)
                                        .clickable {
                                            Haptics.tap(view)
                                            selectedDayIndex = idx
                                            manualParts = parts
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = dayTag,
                                        color = if (selected) cs.onPrimaryContainer.copy(alpha = 0.78f) else cs.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = name,
                                        color = if (selected) cs.onPrimaryContainer else cs.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. 部位自选芯片（没计划时主入口；有计划时手动改部位自动匹配模板日）
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (orderedDays.isEmpty()) {
                        Text(
                            text = if (isZh) "选今天想练的部位" else "Pick muscle groups for today",
                            color = cs.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Parts.strength.forEach { part ->
                            val isSelected = part in overview.parts
                            PixelFilterChip(
                                text = DataVocab.partLabel(part, isZh),
                                selected = isSelected,
                                onClick = {
                                    val cur = overview.parts.toMutableList()
                                    if (part in cur) cur.remove(part) else cur.add(part)
                                    val nextParts = Parts.sortParts(cur)
                                    manualParts = nextParts
                                    // 手动选了部位，自动找部位相同的模板日
                                    selectedDayIndex = if (cycle.on && nextParts.isNotEmpty()) {
                                        cycle.matchingPlanDayIndex(nextParts, customPartMap)
                                    } else null
                                }
                            )
                        }
                    }
                }

                // 3. 选中那天概览卡（部位 + 动作数 + 组数 + 约分钟 + 主练/辅助肌肉图）
                GlassCard(cornerRadius = 24.dp, padding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (overview.parts.isNotEmpty()) {
                                    DataVocab.partsJoined(overview.parts, " + ", isZh)
                                } else {
                                    if (isZh) "自由训练" else "Open Workout"
                                },
                                color = cs.onSurface,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (overview.exercises.isNotEmpty()) {
                                    if (isZh) "${overview.exercises.size} 个动作 · ${overview.totalSets} 组 · 约 ${overview.estMinutes} 分钟"
                                    else "${overview.exercises.size} exercises · ${overview.totalSets} sets · ~${overview.estMinutes} min"
                                } else {
                                    if (isZh) "进入后自由添加动作" else "Add exercises once started"
                                },
                                color = cs.onSurfaceVariant,
                                fontSize = 13.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            if (overview.assistParts.isNotEmpty()) {
                                Text(
                                    text = if (isZh) {
                                        "辅助肌：${DataVocab.partsJoined(overview.assistParts.toList(), "、", true)}"
                                    } else {
                                        "Assist: ${DataVocab.partsJoined(overview.assistParts.toList(), ", ", false)}"
                                    },
                                    color = cs.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        BodyFigureCanvas(
                            back = "背" in overview.primaryParts,
                            partLevel = { partName ->
                                when {
                                    partName in overview.primaryParts -> 1.0
                                    partName in overview.assistParts -> 0.35
                                    else -> 0.0
                                }
                            },
                            modifier = Modifier.size(width = 62.dp, height = 120.dp)
                        )
                    }
                }

                // 4. 动作预览列表（点一行看要领）
                if (overview.exercises.isNotEmpty()) {
                    GlassCard(cornerRadius = 24.dp, padding = 16.dp) {
                        Text(
                            text = if (isZh) "训练动作" else "Exercises",
                            color = cs.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(10.dp))
                        overview.exercises.forEachIndexed { idx, item ->
                            if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                            val libInfo = remember(item.name) { ExerciseLib.findExact(item.name) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = libInfo != null) {
                                        if (libInfo != null) {
                                            Haptics.tap(view)
                                            onInspectExercise(libInfo)
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ExerciseThumbImage(
                                    exerciseName = item.name,
                                    part = item.part,
                                    size = 46.dp,
                                    cornerRadius = 12.dp,
                                    animate = false,
                                    staticFrameIndex = 0
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = DataVocab.exerciseDisplayName(item.name, isZh),
                                        color = cs.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.lastText,
                                        color = cs.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                                Text(
                                    text = item.targetText,
                                    color = cs.primary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }
                }
            }

            // 5. 底部操作栏：开始 + 有氧 / 今天休息 / 编辑计划
            GlassDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentCapsuleButton(
                    text = startBtnTitle,
                    icon = Icons.Rounded.PlayArrow,
                    height = 52.dp,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        Haptics.tap(view)
                        val exs = StartTrainingLogic.buildInitialExercises(
                            overview = overview,
                            customPartMap = customPartMap,
                            timedMap = state.settings.timedMap
                        )
                        onStartWorkout(overview.parts, exs)
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PixelTonalButton(
                        text = if (isZh) "有氧" else "Cardio",
                        icon = Icons.Rounded.DirectionsRun,
                        height = 42.dp,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            Haptics.tap(view)
                            onOpenCardio()
                        }
                    )
                    PixelOutlinedButton(
                        text = if (isTodayRest) {
                            if (isZh) "取消休息" else "Unset Rest"
                        } else {
                            if (isZh) "今天休息" else "Rest Today"
                        },
                        height = 42.dp,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            Haptics.tap(view)
                            onToggleRest()
                        }
                    )
                }
            }
        }
    }
}
