package com.kaigreen.xtraining.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.OverloadEngine
import com.kaigreen.xtraining.data.PetalSlice
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.theme.*
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 进步页：支持 HorizontalPager 左右切换「力量进步」与「体重趋势（固定 kg）」
 * 图表使用 Vico 2.1.4 Compose M3
 */
@Composable
fun ProgressScreen(
    state: UiState,
    initialSubTab: Int = 0,
    onLogWeightKg: (Double, String) -> Unit,
    onDeleteWeight: (String) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val pagerState = rememberPagerState(initialPage = initialSubTab.coerceIn(0, 1), pageCount = { 2 })
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialSubTab) {
        if (initialSubTab in 0..1 && pagerState.currentPage != initialSubTab) {
            pagerState.animateScrollToPage(initialSubTab)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // 顶部标题与可切换分段
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isZh) "进步" else "Progress",
                color = p.textPrimary,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassPillButton(
                    text = if (isZh) "渐进超负荷" else "Overload",
                    selected = pagerState.currentPage == 0,
                    onClick = { scope.launch { pagerState.animateScrollToPage(0) } },
                    modifier = Modifier.weight(1f)
                )
                GlassPillButton(
                    text = if (isZh) "体重 (kg)" else "Weight (kg)",
                    selected = pagerState.currentPage == 1,
                    onClick = { scope.launch { pagerState.animateScrollToPage(1) } },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            when (page) {
                0 -> StrengthOverloadTab(state = state)
                1 -> BodyWeightTab(
                    state = state,
                    onLogWeightKg = onLogWeightKg,
                    onDeleteWeight = onDeleteWeight
                )
            }
        }
    }
}

@Composable
private fun StrengthOverloadTab(state: UiState) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    var selectedPart by remember { mutableStateOf(Parts.strength.first()) }
    var chartMetric by remember { mutableIntStateOf(0) } // 0=最佳重量, 1=容量
    var selectedExName by remember { mutableStateOf<String?>(null) }

    val petals = remember(state.workouts, state.settings.customPartMap) {
        OverloadEngine.monthlyPetals(state.workouts, Day.monthPrefix(state.today), state.settings.customPartMap)
    }
    val summaries = remember(state.workouts, selectedPart, state.settings) {
        OverloadEngine.summariesForPart(
            workouts = state.workouts,
            part = selectedPart,
            globalLb = state.settings.globalLb,
            perExerciseUnit = state.settings.perExerciseUnit,
            exerciseUnits = state.settings.exerciseUnits,
            customPartMap = state.settings.customPartMap
        )
    }
    val activeSummary = remember(summaries, selectedExName) {
        summaries.firstOrNull { it.name == selectedExName } ?: summaries.firstOrNull()
    }
    val checkup = remember(state.workouts, selectedPart, state.science) {
        OverloadEngine.checkup(state.workouts, selectedPart, state.science.rules, state.today, state.settings.customPartMap)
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
                selectedPart = part
                selectedExName = null
            }
        )

        // 2. 部位选择器
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Parts.strength.forEach { part ->
                GlassPillButton(
                    text = DataVocab.partLabel(part, isZh),
                    selected = selectedPart == part,
                    onClick = {
                        selectedPart = part
                        selectedExName = null
                    }
                )
            }
        }

        // 3. 选中动作的 Vico 最佳重量 / 容量曲线图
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
                        color = p.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (chartMetric == 0) (if (isZh) "历史最佳重量趋势" else "Best weight trend")
                        else (if (isZh) "单次训练容量趋势" else "Session volume trend"),
                        color = p.textSecondary,
                        fontSize = 13.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassPillButton(
                        text = if (isZh) "重量" else "Weight",
                        selected = chartMetric == 0,
                        onClick = { chartMetric = 0 }
                    )
                    GlassPillButton(
                        text = if (isZh) "容量" else "Vol",
                        selected = chartMetric == 1,
                        onClick = { chartMetric = 1 }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            if (activeSummary != null && activeSummary.points.size >= 2) {
                val inLb = state.isLbFor(activeSummary.name)
                val seriesValues = activeSummary.points.takeLast(12).map { pt ->
                    if (chartMetric == 0) WU.display(pt.weightKg, inLb)
                    else WU.displayVolume(pt.volume, inLb)
                }
                VicoTrendChart(
                    values = seriesValues,
                    asColumns = chartMetric == 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isZh) "至少记录 2 次${selectedPart}训练即可生成曲线" else "Log at least 2 sessions to view chart",
                        color = p.textSecondary,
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
                    color = p.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))
                summaries.forEachIndexed { idx, sum ->
                    if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 12.dp))
                    val inLb = state.isLbFor(sum.name)
                    val unit = if (inLb) "lb" else "kg"
                    val last = sum.points.last()
                    val (badgeText, badgeColor) = when (sum.state) {
                        OverloadState.DONE -> (if (isZh) "已进步" else "Improved") to p.trendUp
                        OverloadState.SAME -> (if (isZh) "持平" else "Even") to p.textSecondary
                        OverloadState.MISS -> (if (isZh) "没完成" else "Missed") to p.trendDown
                        OverloadState.NONE -> (if (isZh) "第一次" else "First") to p.textSecondary
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedExName = sum.name }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = DataVocab.exerciseDisplayName(sum.name, isZh),
                                color = if (activeSummary?.name == sum.name) p.accent else p.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = badgeText,
                                color = badgeColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        val latestStr = "${WU.fmtNum(WU.display(last.weightKg, inLb))}$unit × ${WU.fmtNum(last.reps)}"
                        val nextStr = "${WU.fmtNum(WU.display(sum.nextTargetKg, inLb))}$unit × ${WU.fmtNum(sum.nextTargetReps)}"
                        Text(
                            text = if (isZh) "最近 $latestStr · 下次目标 $nextStr" else "Last $latestStr · Next $nextStr",
                            color = p.textSecondary,
                            fontSize = 13.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        if (sum.addWeightReady) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isZh) "已连续 2 次达到 12 次，下次可以尝试加重至 $nextStr"
                                else "Hit 12+ reps twice in a row. Try $nextStr next",
                                color = p.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // 5. 4 周训练安排体检
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "4 周训练安排体检" else "4-Week Program Checkup",
                    color = p.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                if (checkup.sufficientData) {
                    Text(
                        text = "${checkup.score} 分",
                        color = if (checkup.score >= 80) p.trendUp else Color(0xFFFF9F0A),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (!checkup.sufficientData) {
                Text(
                    text = if (isZh) "近 28 天该部位训练满 3 次后自动生成体检建议" else "Log at least 3 sessions in 28 days for checkup",
                    color = p.textSecondary,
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
                                color = p.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (isZh) item.tipZh else item.tipEn,
                                color = p.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Text(
                            text = item.valueText,
                            color = if (item.ok) p.trendUp else p.trendDown,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }

        // 6. 参考文献摘要（science.json）
        if (state.science.refs.isNotEmpty()) {
            GlassCard {
                Text(
                    text = if (isZh) "渐进超负荷文献依据" else "Research References",
                    color = p.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                state.science.refs.take(4).forEachIndexed { i, ref ->
                    if (i > 0) GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text(
                        text = "[${ref.year}] ${ref.text}",
                        color = p.textPrimary,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = ref.src,
                        color = p.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlyPetalCard(
    petals: List<PetalSlice>,
    selectedPart: String,
    onSelectPart: (String) -> Unit
) {
    val p = LocalXtPalette.current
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
                        val color = XtColors.PetalColors[slice.part] ?: p.accent
                        // 底槽
                        drawArc(
                            color = color.copy(alpha = 0.16f),
                            startAngle = startAngle,
                            sweepAngle = sweepEach,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                        // 进度填充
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
                        color = p.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = if (isZh) "本月进步" else "Monthly",
                        color = p.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                petals.forEach { slice ->
                    val c = XtColors.PetalColors[slice.part] ?: p.accent
                    val statusText = when {
                        !slice.trained -> if (isZh) "未练" else "None"
                        slice.total == 0 -> if (isZh) "待对比" else "Pending"
                        else -> "${slice.improved}/${slice.total}"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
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
                                color = p.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (slice.part == selectedPart) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                        Text(
                            text = if (slice.hasPR) "$statusText PR" else statusText,
                            color = if (slice.hasPR) p.trendUp else p.textSecondary,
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
    onDeleteWeight: (String) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    var inputKg by remember { mutableStateOf("") }
    val latest = state.latestWeight
    val prev = state.weights.dropLast(1).lastOrNull()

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
                        color = p.textSecondary,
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
                        Text("kg", color = p.textSecondary, fontSize = 16.sp, modifier = Modifier.padding(bottom = 5.dp))
                    }
                }
                if (latest != null && prev != null) {
                    val d = WU.round1HalfUp(latest.kg - prev.kg)
                    val sign = if (d > 0) "+" else if (d < 0) DeltaCalc.MINUS else ""
                    Text(
                        text = "$sign${WU.fmtNum(abs(d))} kg",
                        color = if (d <= 0) p.trendUp else Color(0xFFFF9F0A),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = inputKg,
                    onValueChange = { inputKg = WU.filterWeightInput(it) },
                    placeholder = { Text(if (isZh) "输入今日体重 (kg)" else "Today's weight (kg)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                AccentCapsuleButton(
                    text = if (isZh) "记录" else "Save",
                    height = 50.dp,
                    onClick = {
                        val v = inputKg.toDoubleOrNull()
                        if (v != null && v > 0.0) {
                            onLogWeightKg(v, state.today)
                            inputKg = ""
                        }
                    }
                )
            }
        }

        // Vico 体重曲线（近 60 条，永远 kg）
        GlassCard {
            Text(
                text = if (isZh) "体重曲线 (kg)" else "Weight Curve (kg)",
                color = p.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            if (state.weights.size >= 2) {
                VicoTrendChart(
                    values = state.weights.takeLast(60).map { it.kg },
                    asColumns = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isZh) "记录 2 天以上体重即可展示趋势曲线" else "Log 2+ days to display trend curve",
                        color = p.textSecondary,
                        fontSize = 14.sp
                    )
                }
            }
        }

        // 历史体重列表
        if (state.weights.isNotEmpty()) {
            GlassCard {
                Text(
                    text = if (isZh) "历史记录" else "History",
                    color = p.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                state.weights.reversed().take(30).forEachIndexed { idx, row ->
                    if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(row.date, color = p.textSecondary, fontSize = 14.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = WU.formatBodyWeightKg(row.kg),
                                color = p.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = p.textTertiary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { onDeleteWeight(row.date) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 基于 Vico 2.1.4 Compose Material 3 的通用趋势折线/柱状图
 */
@Composable
fun VicoTrendChart(
    values: List<Double>,
    asColumns: Boolean,
    modifier: Modifier = Modifier
) {
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(values, asColumns) {
        if (values.isNotEmpty()) {
            modelProducer.runTransaction {
                if (asColumns) {
                    columnSeries { series(values) }
                } else {
                    lineSeries { series(values) }
                }
            }
        }
    }

    ProvideVicoTheme(rememberM3VicoTheme()) {
        CartesianChartHost(
            chart = if (asColumns) {
                rememberCartesianChart(
                    rememberColumnCartesianLayer(),
                    startAxis = VerticalAxis.rememberStart(),
                    bottomAxis = HorizontalAxis.rememberBottom()
                )
            } else {
                rememberCartesianChart(
                    rememberLineCartesianLayer(),
                    startAxis = VerticalAxis.rememberStart(),
                    bottomAxis = HorizontalAxis.rememberBottom()
                )
            },
            modelProducer = modelProducer,
            modifier = modifier
        )
    }
}
