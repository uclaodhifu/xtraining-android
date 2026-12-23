package com.kaigreen.xtraining.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.AutoRest
import com.kaigreen.xtraining.data.OverloadEngine
import com.kaigreen.xtraining.data.PetalSlice
import com.kaigreen.xtraining.data.ProgressColors
import com.kaigreen.xtraining.data.ProgressJudge
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 纯函数坐标刻度计算器：确保 Y 轴始终使用整齐整数刻度（如 0/20/40/60/80/100），X 轴展示真实日期（如 12/14）
 */
object ChartScaleMath {
    data class YAxisSpec(
        val minVal: Double,
        val maxVal: Double,
        val ticks: List<Int>
    )

    fun computeIntegerYAxis(
        values: List<Double>,
        startAtZero: Boolean,
        extraAnchor: Double? = null
    ): YAxisSpec {
        val all = buildList {
            addAll(values)
            if (extraAnchor != null && extraAnchor > 0.0) add(extraAnchor)
        }.filter { it.isFinite() }

        if (all.isEmpty()) {
            return YAxisSpec(0.0, 100.0, listOf(0, 20, 40, 60, 80, 100))
        }

        val rawMax = all.max()
        val rawMin = if (startAtZero) 0.0 else all.min()
        val rawSpan = max(1.0, rawMax - rawMin)

        val niceSteps = listOf(1, 2, 5, 10, 20, 25, 50, 100, 200, 250, 500, 1000, 2000, 5000, 10000)
        val idealStep = rawSpan / 4.0
        val step = niceSteps.firstOrNull { it >= idealStep } ?: (ceil(idealStep / 1000.0).toInt() * 1000).coerceAtLeast(1)

        val minTick = if (startAtZero) {
            0
        } else {
            val floored = floor(rawMin / step).toInt() * step
            if (rawMin - floored < step * 0.25 && floored - step >= 0) floored - step else floored
        }
        var maxTick = ceil(rawMax / step).toInt() * step
        if (maxTick <= rawMax + step * 0.15) maxTick += step
        if (maxTick <= minTick) maxTick = minTick + step * 4

        val ticks = mutableListOf<Int>()
        var cur = minTick
        while (cur <= maxTick && ticks.size < 10) {
            ticks.add(cur)
            cur += step
        }
        if (ticks.last() < maxTick) ticks.add(maxTick)

        return YAxisSpec(
            minVal = ticks.first().toDouble(),
            maxVal = ticks.last().toDouble(),
            ticks = ticks
        )
    }

    fun formatDateAxis(isoDate: String): String {
        val d = Day.parse(isoDate) ?: return isoDate.takeLast(5)
        return "${d.monthValue}/${d.dayOfMonth}"
    }
}

data class ChartDataPoint(
    val date: String,
    val value: Double
)

/**
 * 进步页（v1.1 Pixel M3）：
 * - HorizontalPager 左右滑动切换「渐进超负荷」与「体重 (kg)」
 * - 曲线图支持真实日期 X 轴、整数刻度 Y 轴、1-2 个数据点清晰圆点与数值标注
 * - C8 目标重量（按动作本地存储、跟随 kg/lb、虚线目标线、已达标 N 次、菜单清除目标）
 * - C2 历史记录列表（每条右侧提供「编辑」入口，打开底部记录面板修改/删除）
 */
@Composable
fun ProgressScreen(
    state: UiState,
    initialSubTab: Int = 0,
    onEditWorkout: (Workout) -> Unit,
    onSetExerciseTarget: (String, Double?) -> Unit,
    onLogWeightKg: (Double, String) -> Unit,
    onDeleteWeight: (String) -> Unit,
    onDismissProgressUndo: () -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val pagerState = rememberPagerState(initialPage = initialSubTab.coerceIn(0, 1), pageCount = { 2 })
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialSubTab) {
        if (initialSubTab in 0..1 && pagerState.currentPage != initialSubTab) {
            pagerState.animateScrollToPage(initialSubTab)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isZh) "进步" else "Progress",
                    color = cs.onBackground,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
                PixelSegmentedRow(
                    options = if (isZh) listOf("渐进超负荷", "体重 (kg)") else listOf("Overload", "Weight (kg)"),
                    selectedIndex = pagerState.currentPage,
                    onSelect = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } }
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> StrengthOverloadTab(
                        state = state,
                        onEditWorkout = onEditWorkout,
                        onSetExerciseTarget = onSetExerciseTarget
                    )
                    1 -> BodyWeightTab(
                        state = state,
                        onLogWeightKg = onLogWeightKg,
                        onDeleteWeight = onDeleteWeight
                    )
                }
            }
        }

        UndoBar(
            item = state.progressUndoItem,
            onDismiss = onDismissProgressUndo,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 86.dp)
        )
    }
}

@Composable
private fun StrengthOverloadTab(
    state: UiState,
    onEditWorkout: (Workout) -> Unit,
    onSetExerciseTarget: (String, Double?) -> Unit
) {
    val p = LocalXtPalette.current
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    var selectedPart by remember { mutableStateOf(Parts.strength.first()) }
    var chartMetric by remember { mutableIntStateOf(0) } // 0=最佳重量, 1=容量
    var selectedExName by remember { mutableStateOf<String?>(null) }
    var showTargetDialog by remember { mutableStateOf(false) }
    var showChartMenu by remember { mutableStateOf(false) }
    var expandHistory by remember { mutableStateOf(false) }

    val petals = remember(state.workouts, state.settings.customPartMap, state.settings.timedMap) {
        OverloadEngine.monthlyPetals(state.workouts, Day.monthPrefix(state.today), state.settings.customPartMap, state.settings.timedMap)
    }
    val summaries = remember(state.workouts, selectedPart, state.settings) {
        OverloadEngine.summariesForPart(
            workouts = state.workouts,
            part = selectedPart,
            globalLb = state.settings.globalLb,
            perExerciseUnit = state.settings.perExerciseUnit,
            exerciseUnits = state.settings.exerciseUnits,
            customPartMap = state.settings.customPartMap,
            cycle = state.settings.cycle,
            exerciseTargets = state.settings.exerciseTargets,
            timedMap = state.settings.timedMap
        )
    }
    val activeSummary = remember(summaries, selectedExName) {
        summaries.firstOrNull { it.name == selectedExName } ?: summaries.firstOrNull()
    }
    val checkup = remember(state.workouts, selectedPart, state.science) {
        OverloadEngine.checkup(state.workouts, selectedPart, state.science.rules, state.today, state.settings.customPartMap)
    }
    val partWorkouts = remember(state.workouts, selectedPart, state.settings.customPartMap) {
        val matched = state.workouts
            .filter { w -> w.exercisesOf(selectedPart, state.settings.customPartMap).isNotEmpty() }
            .sortedWith(compareByDescending<Workout> { it.date }.thenByDescending { it.createdAt })
        if (matched.isNotEmpty()) matched
        else state.workouts
            .filter { it.exercises.isNotEmpty() }
            .sortedWith(compareByDescending<Workout> { it.date }.thenByDescending { it.createdAt })
    }

    val activeExName = activeSummary?.name
    val activeInLb = activeExName?.let { state.isLbFor(it) } ?: state.settings.globalLb
    val activeUnit = if (activeInLb) "lb" else "kg"
    val targetKg = activeExName?.let { state.settings.exerciseTargets[it] }
    val targetDisplay = targetKg?.let { WU.display(it, activeInLb) }

    val chartPoints = remember(activeSummary, chartMetric, activeInLb) {
        activeSummary?.points?.takeLast(10)?.map { pt ->
            ChartDataPoint(
                date = pt.date,
                value = if (chartMetric == 0) WU.display(pt.weightKg, activeInLb)
                else WU.displayVolume(pt.volume, activeInLb)
            )
        } ?: emptyList()
    }
    val hitCount = remember(activeSummary, targetDisplay, activeInLb) {
        if (activeSummary == null || targetDisplay == null) 0
        else activeSummary.points.count { pt -> WU.display(pt.weightKg, activeInLb) >= targetDisplay - 1e-4 }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 6.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. 本月六片花瓣进度图
        MonthlyPetalCard(
            petals = petals,
            selectedPart = selectedPart,
            onSelectPart = { part ->
                Haptics.tap(view)
                selectedPart = part
                selectedExName = null
            }
        )

        // 2. 部位 FilterChip 选择器（选中显示 ✓）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Parts.strength.forEach { part ->
                PixelFilterChip(
                    text = DataVocab.partLabel(part, isZh),
                    selected = selectedPart == part,
                    onClick = {
                        selectedPart = part
                        selectedExName = null
                    }
                )
            }
        }

        // 3. 选中动作趋势图 + 目标重量虚线（C8）
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeSummary?.let { DataVocab.exerciseDisplayName(it.name, isZh) }
                            ?: (if (isZh) "${selectedPart}进度曲线" else "${DataVocab.partLabel(selectedPart, false)} Trend"),
                        color = cs.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (chartMetric == 0) (if (isZh) "历史最佳重量趋势 ($activeUnit)" else "Best weight trend ($activeUnit)")
                        else (if (isZh) "单次训练容量趋势 ($activeUnit)" else "Session volume trend ($activeUnit)"),
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }

                if (activeExName != null) {
                    Box {
                        IconButton(
                            onClick = {
                                Haptics.tap(view)
                                showChartMenu = true
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = null, tint = cs.onSurfaceVariant)
                        }
                        DropdownMenu(
                            expanded = showChartMenu,
                            onDismissRequest = { showChartMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isZh) "设置目标重量" else "Set Target Weight") },
                                leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showChartMenu = false
                                    showTargetDialog = true
                                }
                            )
                            if (targetKg != null) {
                                DropdownMenuItem(
                                    text = { Text(if (isZh) "清除目标" else "Clear Target", color = cs.error) },
                                    leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null, tint = cs.error, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        showChartMenu = false
                                        Haptics.tap(view)
                                        onSetExerciseTarget(activeExName, null)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 指标切换（重量 / 容量）
            PixelSegmentedRow(
                options = if (isZh) listOf("最佳重量", "训练容量") else listOf("Best Weight", "Volume"),
                selectedIndex = chartMetric,
                onSelect = { chartMetric = it }
            )

            // C8 目标重量交互栏（仅最佳重量模式下高亮展示，也允许随时设置）
            if (activeExName != null && chartMetric == 0) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(cs.surfaceContainerHigh)
                        .clickable {
                            Haptics.tap(view)
                            showTargetDialog = true
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Flag,
                            contentDescription = null,
                            tint = if (targetDisplay != null) p.trendUp else cs.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        if (targetDisplay != null) {
                            Text(
                                text = if (isZh) "目标 ${WU.fmtNum(targetDisplay)}$activeUnit"
                                else "Target ${WU.fmtNum(targetDisplay)}$activeUnit",
                                color = cs.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        } else {
                            Text(
                                text = if (isZh) "目标重量 · 点此设置" else "Target Weight · Tap to Set",
                                color = cs.primary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (targetDisplay != null) {
                        Text(
                            text = if (isZh) "已达标 $hitCount 次" else "Hit ${hitCount}x",
                            color = if (hitCount > 0) p.trendUp else cs.onSurfaceVariant,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    } else {
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            if (chartPoints.isNotEmpty()) {
                PixelTrendChart(
                    points = chartPoints,
                    unitSuffix = if (chartMetric == 0) activeUnit else "",
                    asColumns = chartMetric == 1,
                    startAtZero = true,
                    targetValue = if (chartMetric == 0) targetDisplay else null,
                    targetLabel = if (chartMetric == 0 && targetDisplay != null) {
                        if (isZh) "目标 ${WU.fmtNum(targetDisplay)}$activeUnit"
                        else "Target ${WU.fmtNum(targetDisplay)}$activeUnit"
                    } else null,
                    lineColor = cs.primary,
                    hitColor = p.trendUp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(204.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isZh) "记录 1 次以上${selectedPart}训练即可展示趋势" else "Log a session to view progress",
                        color = cs.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                }
            }
        }

        // 4. 渐进超负荷动作列表
        if (summaries.isNotEmpty()) {
            GlassCard {
                Text(
                    text = if (isZh) "渐进超负荷追踪" else "Progressive Overload",
                    color = cs.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))
                summaries.forEachIndexed { idx, sum ->
                    if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 12.dp))
                    val inLb = state.isLbFor(sum.name)
                    val unit = if (inLb) "lb" else "kg"
                    val last = sum.points.last()
                    val exTargetKg = state.settings.exerciseTargets[sum.name]
                    val (badgeText, badgeColor) = when (sum.state) {
                        OverloadState.DONE -> (if (isZh) "↑ 进步" else "↑ Up") to ProgressColors.up
                        OverloadState.SAME -> (if (isZh) "= 持平" else "= Same") to cs.onSurfaceVariant
                        OverloadState.MISS -> (if (isZh) "↓ 退步" else "↓ Down") to ProgressColors.down
                        OverloadState.DELOAD -> (if (isZh) "↓ 减载" else "↓ Deload") to ProgressColors.deload
                        OverloadState.NONE -> (if (isZh) "第一次" else "First") to cs.onSurfaceVariant
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                Haptics.tap(view)
                                selectedExName = sum.name
                            }
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = DataVocab.exerciseDisplayName(sum.name, isZh),
                                    color = if (activeSummary?.name == sum.name) cs.primary else cs.onSurface,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (exTargetKg != null) {
                                    Text(
                                        text = "${WU.fmtNum(WU.display(exTargetKg, inLb))}$unit",
                                        color = p.trendUp,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(p.trendUp.copy(alpha = 0.14f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = badgeText,
                                color = badgeColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        val latestStr = "${WU.fmtNum(WU.display(last.weightKg, inLb))}$unit × ${WU.fmtNum(last.reps)}"
                        val targetInfo = sum.target
                        val nextStr = if (exTargetKg != null) {
                            "${WU.fmtNum(WU.display(exTargetKg, inLb))}$unit"
                        } else if (targetInfo != null && targetInfo.weight != null) {
                            "${WU.fmtNum(WU.display(targetInfo.weight, inLb))}$unit × ${targetInfo.range.text}"
                        } else {
                            "${WU.fmtNum(WU.display(sum.nextTargetKg, inLb))}$unit × ${WU.fmtNum(sum.nextTargetReps)}"
                        }
                        Text(
                            text = if (isZh) "最近 $latestStr · 下次目标 $nextStr" else "Last $latestStr · Next $nextStr",
                            color = cs.onSurfaceVariant,
                            fontSize = 13.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        if (exTargetKg == null && targetInfo != null &&
                            (targetInfo.kind == ProgressJudge.TargetKind.ADD_WEIGHT || targetInfo.kind == ProgressJudge.TargetKind.DELOAD)
                        ) {
                            val lastHistorySets = OverloadEngine.historySetsForExercise(
                                state.workouts, sum.name, customPartMap = state.settings.customPartMap
                            ).lastOrNull()
                            val workingCount = lastHistorySets?.let { ProgressJudge.scoredSets(it).size } ?: 1
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = targetInfo.reason(
                                    lastWeight = last.weightKg,
                                    sets = workingCount,
                                    unit = unit,
                                    inLb = inLb,
                                    isChinese = isZh
                                ),
                                color = if (targetInfo.kind == ProgressJudge.TargetKind.DELOAD) ProgressColors.deload else ProgressColors.up,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // 5. C2 历史记录（每条右侧加「编辑」按钮）
        if (partWorkouts.isNotEmpty()) {
            val shownWorkouts = if (expandHistory) partWorkouts.take(20) else partWorkouts.take(5)
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isZh) "历史记录" else "Workout History",
                        color = cs.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isZh) "${partWorkouts.size} 次" else "${partWorkouts.size} sessions",
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Spacer(Modifier.height(10.dp))
                shownWorkouts.forEachIndexed { idx, w ->
                    if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
                    val setsCount = AutoRest.doneSetCount(w, state.settings.customPartMap)
                    val volDisp = WU.displayVolume(AutoRest.doneVolumeKg(w, state.settings.customPartMap, state.settings.timedMap), state.settings.globalLb)
                    val volUnit = if (state.settings.globalLb) "lb" else "kg"
                    val partText = w.parts.ifEmpty {
                        w.exercises.mapNotNull { Parts.of(it.name, state.settings.customPartMap) }.distinct()
                    }.joinToString(" · ") { DataVocab.partLabel(it, isZh) }
                    val exNames = w.exercises.take(3).joinToString(if (isZh) "、" else ", ") {
                        DataVocab.exerciseDisplayName(it.name, isZh)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = Day.shortLabel(w.date, isZh),
                                    color = cs.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                if (partText.isNotEmpty()) {
                                    Text(
                                        text = partText,
                                        color = cs.primary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (setsCount > 0) {
                                    if (isZh) "$setsCount 组 · ${WU.fmtNum(volDisp)} $volUnit · $exNames"
                                    else "$setsCount sets · ${WU.fmtNum(volDisp)} $volUnit · $exNames"
                                } else exNames,
                                color = cs.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        TextButton(
                            onClick = {
                                Haptics.tap(view)
                                onEditWorkout(w)
                            }
                        ) {
                            Text(
                                text = if (isZh) "编辑" else "Edit",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                if (partWorkouts.size > 5) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = { expandHistory = !expandHistory },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            if (expandHistory) (if (isZh) "收起" else "Show Less")
                            else (if (isZh) "展开更多 (${partWorkouts.size})" else "Show More (${partWorkouts.size})")
                        )
                    }
                }
            }
        }

        // 6. 4 周训练安排体检
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "4 周训练安排体检" else "4-Week Program Checkup",
                    color = cs.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                if (checkup.sufficientData) {
                    Text(
                        text = if (isZh) "${checkup.score} 分" else "${checkup.score}/100",
                        color = if (checkup.score >= 80) p.trendUp else Color(0xFFFF9F0A),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (!checkup.sufficientData) {
                Text(
                    text = if (isZh) "近 28 天该部位训练满 3 次后自动生成体检建议" else "Log at least 3 sessions in 28 days for checkup",
                    color = cs.onSurfaceVariant,
                    fontSize = 14.sp
                )
            } else {
                checkup.items.forEachIndexed { i, item ->
                    if (i > 0) GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isZh) item.titleZh else item.titleEn,
                                color = cs.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (isZh) item.tipZh else item.tipEn,
                                color = cs.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        Text(
                            text = if (isZh) item.valueText else item.valueTextEn,
                            color = if (item.ok) p.trendUp else p.trendDown,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }

        // 7. 参考文献摘要（science.json）
        if (state.science.refs.isNotEmpty()) {
            GlassCard {
                Text(
                    text = if (isZh) "渐进超负荷文献依据" else "Research References",
                    color = cs.onSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                state.science.refs.take(4).forEachIndexed { i, ref ->
                    if (i > 0) GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text(
                        text = "[${ref.year}] ${ref.text}",
                        color = cs.onSurface,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = ref.src,
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }

    // C8 目标重量编辑弹窗
    if (showTargetDialog && activeExName != null) {
        var input by remember(activeExName, targetDisplay) {
            mutableStateOf(targetDisplay?.let { WU.fmtNum(it) } ?: "")
        }
        val exTitle = DataVocab.exerciseDisplayName(activeExName, isZh)
        AlertDialog(
            onDismissRequest = { showTargetDialog = false },
            title = {
                Text(if (isZh) "设置「$exTitle」目标重量" else "Target Weight for $exTitle")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isZh) "每次训练的最重一组都会和目标对比（单位：$activeUnit，仅保存在本机）"
                        else "Each session's heaviest set is compared against this target ($activeUnit, local only).",
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = WU.filterWeightInput(it) },
                        singleLine = true,
                        label = { Text(if (isZh) "目标重量 ($activeUnit)" else "Target ($activeUnit)") },
                        placeholder = { Text(if (activeInLb) "135" else "80") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val v = input.replace(",", ".").toDoubleOrNull()
                        if (v != null && v > 0.0) {
                            Haptics.success(view)
                            onSetExerciseTarget(activeExName, WU.round2HalfUp(WU.toKg(v, fromLb = activeInLb)))
                            showTargetDialog = false
                        }
                    }
                ) {
                    Text(if (isZh) "保存" else "Save")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (targetKg != null) {
                        TextButton(onClick = {
                            Haptics.tap(view)
                            onSetExerciseTarget(activeExName, null)
                            showTargetDialog = false
                        }) {
                            Text(if (isZh) "清除目标" else "Clear", color = cs.error)
                        }
                    }
                    TextButton(onClick = { showTargetDialog = false }) {
                        Text(if (isZh) "取消" else "Cancel")
                    }
                }
            }
        )
    }
}

@Composable
private fun MonthlyPetalCard(
    petals: List<PetalSlice>,
    selectedPart: String,
    onSelectPart: (String) -> Unit
) {
    val p = LocalXtPalette.current
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val grandImproved = petals.sumOf { it.improved }
    val grandTotal = petals.sumOf { it.total }
    val pct = if (grandTotal > 0) ((grandImproved * 100.0) / grandTotal).roundToInt() else 0

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier.size(132.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 14.dp.toPx()
                    val pad = strokeW / 2f + 4.dp.toPx()
                    val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                    val topLeft = Offset(pad, pad)
                    val sweepEach = 54f
                    val gap = 6f

                    petals.forEachIndexed { idx, slice ->
                        val startAngle = -90f + idx * (sweepEach + gap)
                        val color = XtColors.PetalColors[slice.part] ?: cs.primary
                        drawArc(
                            color = color.copy(alpha = 0.16f),
                            startAngle = startAngle,
                            sweepAngle = sweepEach,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                        if (slice.fillRatio > 0f) {
                            drawArc(
                                color = color,
                                startAngle = startAngle,
                                sweepAngle = sweepEach * slice.fillRatio,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$pct%",
                        color = cs.onSurface,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = if (isZh) "本月进步" else "Monthly",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                petals.forEach { slice ->
                    val c = XtColors.PetalColors[slice.part] ?: cs.primary
                    val statusText = when {
                        !slice.trained -> if (isZh) "未练" else "None"
                        slice.total == 0 -> if (isZh) "待对比" else "Pending"
                        else -> "${slice.improved}/${slice.total}"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (slice.part == selectedPart) c.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { onSelectPart(slice.part) }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(c))
                            Text(
                                text = DataVocab.partLabel(slice.part, isZh),
                                color = cs.onSurface,
                                fontSize = 13.sp,
                                fontWeight = if (slice.part == selectedPart) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                        Text(
                            text = if (slice.hasPR) "$statusText PR" else statusText,
                            color = if (slice.hasPR) p.trendUp else cs.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BodyWeightTab(
    state: UiState,
    onLogWeightKg: (Double, String) -> Unit,
    onDeleteWeight: (String) -> Unit,
    onDismissProgressUndo: () -> Unit = {}
) {
    val p = LocalXtPalette.current
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    var inputKg by remember { mutableStateOf("") }
    val latest = state.latestWeight
    val prev = state.weights.dropLast(1).lastOrNull()
    val weightPoints = remember(state.weights) {
        state.weights.takeLast(30).map { ChartDataPoint(it.date, it.kg) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 6.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 体重摘要 + 录入卡（永远固定 kg）
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = if (isZh) "当前体重（固定 kg）" else "Body Weight (always kg)",
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = latest?.let { WU.fmtNum(WU.round1HalfUp(it.kg)) } ?: "—",
                            color = XtColors.tileForeground("weight", p.isDark),
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("kg", color = cs.onSurfaceVariant, fontSize = 16.sp, modifier = Modifier.padding(bottom = 5.dp))
                    }
                }
                if (latest != null && prev != null) {
                    val d = WU.round1HalfUp(latest.kg - prev.kg)
                    val sign = if (d > 0) "+" else if (d < 0) DeltaCalc.MINUS else ""
                    Text(
                        text = "$sign${WU.fmtNum(abs(d))} kg",
                        color = if (d <= 0) p.trendUp else Color(0xFFFF9F0A),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelFilledNumberField(
                    value = inputKg,
                    placeholder = if (isZh) "输入今日体重 (kg)" else "Today's weight (kg)",
                    onValueChange = { inputKg = WU.filterWeightInput(it) },
                    onDone = {
                        val v = inputKg.toDoubleOrNull()
                        if (v != null && v > 0.0) {
                            Haptics.success(view)
                            onLogWeightKg(v, state.today)
                            inputKg = ""
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                AccentCapsuleButton(
                    text = if (isZh) "记录" else "Save",
                    height = 44.dp,
                    onClick = {
                        val v = inputKg.toDoubleOrNull()
                        if (v != null && v > 0.0) {
                            Haptics.success(view)
                            onLogWeightKg(v, state.today)
                            inputKg = ""
                        }
                    }
                )
            }
        }

        // 体重趋势图（真实日期 X 轴 + 整数刻度 Y 轴 + 1-2 点友好展示，永远 kg）
        GlassCard {
            Text(
                text = if (isZh) "体重曲线 (kg)" else "Weight Curve (kg)",
                color = cs.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            if (weightPoints.isNotEmpty()) {
                PixelTrendChart(
                    points = weightPoints,
                    unitSuffix = "kg",
                    asColumns = false,
                    startAtZero = false,
                    targetValue = null,
                    targetLabel = null,
                    lineColor = XtColors.tileForeground("weight", p.isDark),
                    hitColor = p.trendUp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(204.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isZh) "记录体重后即可展示趋势曲线" else "Log weight to display trend curve",
                        color = cs.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                }
            }
        }

        // 历史体重列表（支持左滑删除与撤销，同时保留右侧删除按钮）
        if (state.weights.isNotEmpty()) {
            val weightSwipeGroup = rememberSwipeGroupState()
            GlassCard {
                Text(
                    text = if (isZh) "历史体重" else "Weight History",
                    color = cs.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                state.weights.reversed().take(30).forEachIndexed { idx, row ->
                    if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SwipeToDeleteRow(
                        rowId = "weight-${row.date}",
                        groupState = weightSwipeGroup,
                        deleteActionLabel = if (isZh) "删除这条体重记录" else "Delete weight record",
                        onDelete = { onDeleteWeight(row.date) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(cs.surfaceContainer)
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(row.date, color = cs.onSurfaceVariant, fontSize = 14.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = WU.formatBodyWeightKg(row.kg),
                                    color = cs.onSurface,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                IconButton(
                                    onClick = {
                                        Haptics.tap(view)
                                        onDeleteWeight(row.date)
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = if (isZh) "删除" else "Delete",
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pixel M3 趋势图（同步绘制，零延迟）：
 * - X 轴展示真实日期（如 12/10、12/14），多点自动稀疏防重叠
 * - Y 轴固定使用整齐整数刻度（如 0/20/40/60/80/100）
 * - 1-2 个数据点时不画满宽水平横线，改为清晰圆点 + 上方数值标注
 * - 支持 C8 目标重量虚线与达标点高亮
 */
@Composable
fun PixelTrendChart(
    points: List<ChartDataPoint>,
    unitSuffix: String,
    asColumns: Boolean,
    startAtZero: Boolean,
    targetValue: Double?,
    targetLabel: String?,
    lineColor: Color,
    hitColor: Color,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val textMeasurer = rememberTextMeasurer()
    val ySpec = remember(points, startAtZero, targetValue) {
        ChartScaleMath.computeIntegerYAxis(
            values = points.map { it.value },
            startAtZero = startAtZero,
            extraAnchor = targetValue
        )
    }
    val axisLabelStyle = TextStyle(
        color = cs.onSurfaceVariant,
        fontSize = 11.sp,
        fontFeatureSettings = "tnum"
    )
    val valueLabelStyle = TextStyle(
        color = cs.onSurface,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum"
    )
    val targetLabelStyle = TextStyle(
        color = hitColor,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum"
    )
    val gridColor = cs.outlineVariant
    val bgCardColor = cs.surfaceContainer

    Canvas(modifier = modifier) {
        if (points.isEmpty()) return@Canvas

        val leftPad = 38.dp.toPx()
        val rightPad = 14.dp.toPx()
        val topPad = 20.dp.toPx()
        val bottomPad = 26.dp.toPx()

        val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val yRange = max(1.0, ySpec.maxVal - ySpec.minVal)

        fun yFor(v: Double): Float {
            val norm = ((v - ySpec.minVal) / yRange).coerceIn(0.0, 1.0).toFloat()
            return topPad + chartH * (1f - norm)
        }

        // 1. 水平网格线 + 整数 Y 轴刻度
        ySpec.ticks.forEach { tick ->
            val y = yFor(tick.toDouble())
            drawLine(
                color = gridColor,
                start = Offset(leftPad, y),
                end = Offset(size.width - rightPad, y),
                strokeWidth = 1.dp.toPx()
            )
            val measured = textMeasurer.measure(tick.toString(), style = axisLabelStyle)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    x = (leftPad - measured.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                    y = y - measured.size.height / 2f
                )
            )
        }

        // 2. X 坐标映射（1-2 点居中均匀落位，不拉出满屏平直线）
        val xs: List<Float> = when (points.size) {
            1 -> listOf(leftPad + chartW * 0.5f)
            2 -> listOf(leftPad + chartW * 0.30f, leftPad + chartW * 0.70f)
            else -> {
                val innerPad = if (asColumns) chartW / (points.size * 2f) else 10.dp.toPx()
                val usableW = (chartW - innerPad * 2f).coerceAtLeast(1f)
                val stepX = usableW / (points.size - 1)
                points.indices.map { i -> leftPad + innerPad + i * stepX }
            }
        }

        // 3. 目标虚线（C8：标签对齐左侧上方，贴近目标线的数据点数值自动避让到圆点下方，杜绝文字重叠）
        val targetLineY = if (targetValue != null && targetValue > 0.0) yFor(targetValue) else null
        if (targetLineY != null) {
            drawLine(
                color = hitColor.copy(alpha = 0.85f),
                start = Offset(leftPad, targetLineY),
                end = Offset(size.width - rightPad, targetLineY),
                strokeWidth = 1.6.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
            )
            if (!targetLabel.isNullOrBlank()) {
                val tm = textMeasurer.measure(targetLabel, style = targetLabelStyle)
                val tx = leftPad + 4.dp.toPx()
                val tyText = (targetLineY - tm.size.height - 3.dp.toPx()).coerceAtLeast(0f)
                drawText(textLayoutResult = tm, topLeft = Offset(tx, tyText))
            }
        }

        // 4. 柱状图或折线+数据点
        if (asColumns) {
            val barW = min(26.dp.toPx(), (chartW / max(points.size, 3)) * 0.56f)
            val baseY = topPad + chartH
            points.forEachIndexed { idx, pt ->
                val cx = xs[idx]
                val topY = yFor(pt.value)
                val barH = (baseY - topY).coerceAtLeast(4.dp.toPx())
                val isLast = idx == points.lastIndex
                drawRoundRect(
                    color = if (isLast) lineColor else lineColor.copy(alpha = 0.55f),
                    topLeft = Offset(cx - barW / 2f, baseY - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                if (points.size <= 5 || isLast) {
                    val lbl = WU.fmtNum(pt.value)
                    val vm = textMeasurer.measure(lbl, style = valueLabelStyle)
                    drawText(
                        textLayoutResult = vm,
                        topLeft = Offset(
                            x = (cx - vm.size.width / 2f).coerceIn(leftPad, size.width - rightPad - vm.size.width),
                            y = (baseY - barH - vm.size.height - 3.dp.toPx()).coerceAtLeast(0f)
                        )
                    )
                }
            }
        } else {
            val offsets = points.mapIndexed { idx, pt -> Offset(xs[idx], yFor(pt.value)) }
            if (offsets.size >= 2) {
                val path = Path().apply {
                    moveTo(offsets.first().x, offsets.first().y)
                    for (i in 1 until offsets.size) {
                        lineTo(offsets[i].x, offsets[i].y)
                    }
                }
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            val showAllValues = points.size <= 5
            val avoidZonePx = 22.dp.toPx()
            offsets.forEachIndexed { idx, ptOffset ->
                val v = points[idx].value
                val reached = targetValue != null && v >= targetValue - 1e-4
                val dotColor = if (reached) hitColor else lineColor
                val outerR = if (points.size <= 2) 6.dp.toPx() else 4.5.dp.toPx()
                val innerR = if (points.size <= 2) 3.dp.toPx() else 2.2.dp.toPx()
                drawCircle(color = dotColor, radius = outerR, center = ptOffset)
                drawCircle(color = bgCardColor, radius = innerR, center = ptOffset)

                if (showAllValues || idx == 0 || idx == offsets.lastIndex) {
                    val lbl = WU.fmtNum(v) + unitSuffix
                    val vm = textMeasurer.measure(lbl, style = valueLabelStyle)
                    val lx = (ptOffset.x - vm.size.width / 2f).coerceIn(leftPad, size.width - rightPad - vm.size.width)
                    val nearTargetLine = targetLineY != null && abs(ptOffset.y - targetLineY) < avoidZonePx
                    val ly = if (nearTargetLine) {
                        (ptOffset.y + outerR + 4.dp.toPx()).coerceAtMost(topPad + chartH - vm.size.height - 2.dp.toPx())
                    } else {
                        (ptOffset.y - outerR - vm.size.height - 3.dp.toPx()).coerceAtLeast(0f)
                    }
                    drawText(textLayoutResult = vm, topLeft = Offset(lx, ly))
                }
            }
        }

        // 5. X 轴真实日期标签（自动控制密度防止重叠）
        val maxLabels = 5
        val labelIndices: Set<Int> = if (points.size <= maxLabels) {
            points.indices.toSet()
        } else {
            val step = ceil((points.size - 1).toDouble() / (maxLabels - 1)).toInt().coerceAtLeast(1)
            buildSet {
                var i = 0
                while (i < points.size) {
                    add(i)
                    i += step
                }
                add(points.lastIndex)
            }
        }
        val xLabelY = topPad + chartH + 6.dp.toPx()
        labelIndices.forEach { idx ->
            val dateText = ChartScaleMath.formatDateAxis(points[idx].date)
            val dm = textMeasurer.measure(dateText, style = axisLabelStyle)
            val dx = (xs[idx] - dm.size.width / 2f).coerceIn(leftPad - 4.dp.toPx(), size.width - rightPad - dm.size.width + 4.dp.toPx())
            drawText(textLayoutResult = dm, topLeft = Offset(dx, xLabelY))
        }
    }
}
