package com.kaigreen.xtraining.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.HealthConnectionState
import com.kaigreen.xtraining.data.OverloadEngine
import com.kaigreen.xtraining.data.ProgressColors
import com.kaigreen.xtraining.data.ProgressJudge
import com.kaigreen.xtraining.data.ProgressVerdict
import com.kaigreen.xtraining.data.SleepNight
import com.kaigreen.xtraining.data.TimedExercise
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.globe.GlobeHomeCard
import com.kaigreen.xtraining.ui.theme.*
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 首页（v1.1）：
 * - 顶部 XTRAINING 字标与渐变大 X 卡：100% 沿用 1.0 原样，不改一像素
 * - 下半区与身体数据墙全面升级 Pixel M3 风格（surfaceContainer 无描边卡片、FilterChip 带 ✓、分级按钮）
 * - 点击「开始训练 / 继续训练 / + / 今日训练卡」均弹出底部全屏记录面板，不横滑切页
 * - 国行友好：睡眠卡支持手动记录昨晚睡眠，步数卡支持手机硬件计步且不再出现「Health Connect 未连接」
 */
@Composable
fun HomeScreen(
    state: UiState,
    chosenParts: List<String>,
    onTogglePart: (String) -> Unit,
    onSelectCycleDay: (Int) -> Unit,
    onToggleRest: () -> Unit,
    onStartOrContinue: () -> Unit,
    onFinishToday: () -> Unit,
    onOpenCycleEditor: () -> Unit,
    onOpenWeight: () -> Unit,
    onOpenDiet: () -> Unit,
    onOpenSupplements: () -> Unit,
    onOpenProgress: () -> Unit,
    onTapStepsCard: () -> Unit,
    onTapSleepCard: () -> Unit,
    onEditWorkout: (Workout) -> Unit,
    isHomeTabActive: Boolean = true,
    onOpenGlobe: () -> Unit = {},
    staticGlobeSpinDeg: Double? = null
) {
    val p = LocalXtPalette.current
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val scroll = rememberScrollState()
    var expandToday by remember { mutableStateOf(false) }

    val dateHeader = remember(isZh) {
        val now = LocalDate.now()
        if (isZh) {
            now.format(DateTimeFormatter.ofPattern("M 月 d 日 EEEE", Locale.SIMPLIFIED_CHINESE))
        } else {
            now.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.ENGLISH))
        }
    }

    val todays = state.todaysWorkouts
    val trained = todays.isNotEmpty()
    val isRest = state.today in state.settings.restDays ||
        (state.settings.cycle.isRestDay(state.today, state.settings.customPartMap) && state.pickedParts == null)
    val isDone = state.today in state.settings.doneDays && trained
    val isRestOnly = isRest && !trained && state.pickedParts == null && !state.hasDraft

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. 顶栏 XTRAINING 字标（沿用 1.0）+ 日期 + 快捷加号（弹出底部记录面板）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = dateHeader,
                    color = cs.onSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                XLogoHeader()
            }
            FilledTonalIconButton(
                onClick = {
                    Haptics.tap(view)
                    onStartOrContinue()
                },
                modifier = Modifier.size(42.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(22.dp))
            }
        }

        // 2. 今天练什么 一体大卡（上半区渐变大 X 卡严格沿用 1.0）
        HeroPlanCard(
            state = state,
            chosenParts = chosenParts,
            trained = trained,
            isRestOnly = isRestOnly,
            isDone = isDone,
            onTogglePart = onTogglePart,
            onSelectCycleDay = onSelectCycleDay,
            onToggleRest = onToggleRest,
            onStartOrContinue = onStartOrContinue,
            onFinishToday = onFinishToday,
            onOpenCycleEditor = onOpenCycleEditor
        )

        // 2.5 打卡地球首页卡（大 X 卡下方、数据格子上方；滚动中或离开首页时暂停自转省电）
        GlobeHomeCard(
            gymState = state.gymState,
            paused = !isHomeTabActive || scroll.isScrollInProgress,
            onOpenGlobe = onOpenGlobe,
            staticSpinDeg = staticGlobeSpinDeg
        )

        // 3. 今日训练卡
        if (trained) {
            TodayTrainingSection(
                state = state,
                expanded = expandToday,
                onToggleExpand = { expandToday = !expandToday },
                onOpenLatest = { todays.lastOrNull()?.let(onEditWorkout) }
            )
        }

        // 4. 身体数据墙（Pixel M3 surfaceContainer 卡片，2 列网格）
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "身体数据" else "Body Data",
                    color = cs.onBackground,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onOpenProgress) {
                    Text(
                        text = if (isZh) "进步详情" else "Progress",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WeightDataTile(state = state, modifier = Modifier.weight(1f), onClick = onOpenWeight)
                Sets7DataTile(state = state, modifier = Modifier.weight(1f), onClick = onOpenProgress)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrDataTile(state = state, modifier = Modifier.weight(1f), onClick = onOpenProgress)
                StreakDataTile(state = state, modifier = Modifier.weight(1f), onClick = onOpenProgress)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SleepDataTile(state = state, modifier = Modifier.weight(1f), onClick = onTapSleepCard)
                StepsDataTile(state = state, modifier = Modifier.weight(1f), onClick = onTapStepsCard)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DietDataTile(state = state, modifier = Modifier.weight(1f), onClick = onOpenDiet)
                SupplementsDataTile(state = state, modifier = Modifier.weight(1f), onClick = onOpenSupplements)
            }
        }
    }
}

@Composable
private fun HeroPlanCard(
    state: UiState,
    chosenParts: List<String>,
    trained: Boolean,
    isRestOnly: Boolean,
    isDone: Boolean,
    onTogglePart: (String) -> Unit,
    onSelectCycleDay: (Int) -> Unit,
    onToggleRest: () -> Unit,
    onStartOrContinue: () -> Unit,
    onFinishToday: () -> Unit,
    onOpenCycleEditor: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val todays = state.todaysWorkouts
    val todaySets = todays.sumOf { it.setCount(state.settings.customPartMap) }
    val todayExCount = todays.sumOf { it.exercises.size }
    val estMin = max(15, todaySets * 4)

    val tagText = when {
        isDone -> if (isZh) "今天练完了" else "Workout Done"
        else -> if (isZh) "今天练什么" else "Today's Plan"
    }

    val titleText = when {
        isRestOnly -> if (isZh) "休息日" else "Rest Day"
        todays.isNotEmpty() -> {
            val tp = Parts.sortParts(todays.flatMap { it.parts })
            if (tp.isNotEmpty()) DataVocab.partsJoined(tp, " + ", isZh)
            else if (isZh) "力量训练" else "Strength"
        }
        chosenParts.isNotEmpty() -> {
            val joined = DataVocab.partsJoined(chosenParts, " + ", isZh)
            if (isZh) "今天练$joined" else "Today: $joined"
        }
        else -> if (isZh) "今天练什么" else "Today's Plan"
    }

    val subtitleText = when {
        isRestOnly -> if (isZh) "肌肉是在休息的时候长起来的，好好吃、好好睡" else "Muscles grow while resting. Eat and sleep well"
        trained -> {
            val targetSets = 16
            val left = max(0, targetSets - todaySets)
            if (isDone || left == 0) {
                if (isZh) "已完成 $todaySets 组 · 已练约 $estMin 分钟" else "$todaySets sets done · ~$estMin min"
            } else {
                if (isZh) "还差 $left 组 · 已练约 $estMin 分钟" else "$left sets left · ~$estMin min"
            }
        }
        state.settings.cycle.on -> {
            val c = state.settings.cycle
            val curIdx = c.index(state.today)
            val step = c.effectiveParts(curIdx, state.settings.customPartMap)
            val dayLbl = c.dayLabel(curIdx, isZh)
            if (step.isEmpty()) {
                if (isZh) "$dayLbl · 按计划今天休息" else "$dayLbl · Rest day"
            } else {
                val nm = Cycle.stepName(step, isZh)
                "$dayLbl · $nm"
            }
        }
        state.workouts.isEmpty() -> if (isZh) "还没有记录，先从一个部位开始吧" else "No logs yet. Pick a muscle group to start"
        else -> {
            val longest = Parts.strength.map { part ->
                val lastDay = state.workouts.firstOrNull { part in it.parts }?.date
                val days = if (lastDay == null) 99 else Day.between(lastDay, state.today)
                part to days
            }.maxByOrNull { it.second }
            when {
                longest == null -> ""
                longest.second >= 99 -> if (isZh) "${longest.first}还没练过" else "${DataVocab.partLabel(longest.first, false)} not trained yet"
                longest.second == 0 -> if (isZh) "今天都练过了，休息一下也不错" else "Everything trained today"
                else -> if (isZh) "${longest.first}已经 ${longest.second} 天没练了" else "${DataVocab.partLabel(longest.first, false)} resting ${longest.second}d"
            }
        }
    }

    val buttonText = when {
        isDone && !state.hasDraft -> if (isZh) "查看今天训练" else "View Today's Workout"
        trained || state.hasDraft -> if (isZh) "继续训练" else "Continue Workout"
        isRestOnly -> if (isZh) "照常训练" else "Train Anyway"
        chosenParts.isEmpty() -> if (isZh) "开始训练" else "Start Workout"
        else -> {
            val joined = DataVocab.partsJoined(chosenParts, "+", isZh)
            if (isZh) "开始训练 · $joined" else "Start · $joined"
        }
    }

    val cardShape = RoundedCornerShape(28.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(cs.surfaceContainer)
    ) {
        // 上半区：渐变大 X 卡，严格沿用 1.0，一个像素不改
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(256.dp)
                .background(XtColors.HeroCardBg)
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val barW = h * 0.25f
                val cx = w * 0.77f
                val dx = h * 0.42f

                val slash1 = Path().apply {
                    moveTo(cx - dx / 2f - barW / 2f, -6f)
                    lineTo(cx - dx / 2f + barW / 2f, -6f)
                    lineTo(cx + dx / 2f + barW / 2f, h + 6f)
                    lineTo(cx + dx / 2f - barW / 2f, h + 6f)
                    close()
                }
                val slash2 = Path().apply {
                    moveTo(cx + dx / 2f - barW / 2f, -6f)
                    lineTo(cx + dx / 2f + barW / 2f, -6f)
                    lineTo(cx - dx / 2f + barW / 2f, h + 6f)
                    lineTo(cx - dx / 2f - barW / 2f, h + 6f)
                    close()
                }
                drawPath(slash1, brush = XtColors.HeroXGradient)
                drawPath(slash2, brush = XtColors.HeroXGradient)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = tagText,
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = titleText,
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitleText,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        HeroStatCell(todayExCount.toString(), if (isZh) "动作" else "Exercises")
                        HeroStatCell(todaySets.toString(), if (isZh) "组" else "Sets")
                        HeroStatCell(state.streakDays.toString(), if (isZh) "连续天数" else "Streak")
                    }

                    val restGlass = (isRestOnly || (isDone && !state.hasDraft))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(CircleShape)
                            .background(if (restGlass) Color.White.copy(alpha = 0.16f) else Color.White)
                            .border(
                                width = if (restGlass) 0.75.dp else 0.dp,
                                color = Color.White.copy(alpha = 0.45f),
                                shape = CircleShape
                            )
                            .clickable {
                                Haptics.tap(view)
                                onStartOrContinue()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isDone && !state.hasDraft) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = buttonText,
                                color = if (restGlass) Color.White else Color(0xFF111114),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // 下半区：Pixel M3 FilterChip 部位多选 + 分化周期 + 分级按钮
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.settings.cycle.on && state.settings.cycle.steps.isNotEmpty()) {
                val c = state.settings.cycle
                val curIdx = c.index(state.today)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    c.steps.forEachIndexed { idx, _ ->
                        val active = idx == curIdx
                        val eff = c.effectiveParts(idx, state.settings.customPartMap)
                        val label = "${c.dayLabel(idx, isZh)} · ${Cycle.stepName(eff, isZh)}"
                        PixelFilterChip(
                            text = label,
                            selected = active,
                            onClick = { onSelectCycleDay(idx) }
                        )
                    }
                }
            }

            // 7 部位 FilterChip（选中时左侧出现 ✓）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Parts.all.forEach { part ->
                    PixelFilterChip(
                        text = DataVocab.partLabel(part, isZh),
                        selected = part in chosenParts,
                        onClick = { onTogglePart(part) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (trained && !isDone) {
                    AccentCapsuleButton(
                        text = if (isZh) "完成今天训练 · $todaySets 组" else "Finish · $todaySets sets",
                        onClick = {
                            Haptics.success(view)
                            onFinishToday()
                        },
                        height = 42.dp,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    PixelTonalButton(
                        text = if (isRestOnly) (if (isZh) "照常训练" else "Train") else (if (isZh) "今天休息" else "Rest Today"),
                        onClick = {
                            Haptics.tap(view)
                            onToggleRest()
                        },
                        height = 42.dp,
                        modifier = Modifier.weight(1f)
                    )
                }
                PixelOutlinedButton(
                    text = if (state.settings.cycle.on) (if (isZh) "分化周期" else "Cycle") else (if (isZh) "+ 周期" else "+ Cycle"),
                    onClick = onOpenCycleEditor,
                    height = 42.dp,
                    icon = Icons.Rounded.Loop
                )
            }
        }
    }
}

@Composable
private fun HeroStatCell(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Text(text = label, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
    }
}

@Composable
private fun TodayTrainingSection(
    state: UiState,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenLatest: () -> Unit
) {
    val p = LocalXtPalette.current
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val todays = state.todaysWorkouts.sortedBy { it.createdAt }
    val allEx = todays.flatMap { it.exercises }.filter { !(it.name.isBlank() && it.sets.isEmpty()) }
    val shown = if (expanded) allEx else allEx.take(3)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "今日训练" else "Today's Workout",
                color = cs.onBackground,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = { if (allEx.size > 3) onToggleExpand() else onOpenLatest() }) {
                Text(
                    text = when {
                        allEx.size > 3 && expanded -> if (isZh) "收起" else "Collapse"
                        allEx.size > 3 -> if (isZh) "全部 (${allEx.size})" else "All (${allEx.size})"
                        else -> if (isZh) "编辑" else "Edit"
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        GlassCard(onClick = onOpenLatest) {
            shown.forEachIndexed { idx, ex ->
                if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 12.dp))
                val isCardio = ex.isCardio(state.settings.customPartMap)
                val isTimed = TimedExercise.isTimed(ex.name, state.settings.timedMap, state.settings.customPartMap)
                val inLb = state.isLbFor(ex.name)
                val delta: Pair<String, ProgressVerdict>? = when {
                    isCardio -> null
                    isTimed -> {
                        val prevSets = state.previousSets(ex.name, state.today)
                        val histBestSec = state.workouts
                            .filter { it.date < state.today }
                            .flatMap { it.exercises }
                            .filter { it.name == ex.name }
                            .map { TimedExercise.bestSeconds(it.sets) }
                            .filter { it > 0.0 }
                            .maxOrNull()
                        TimedExercise.deltaDisplay(ex.sets, prevSets, histBestSec, isZh)?.let { d ->
                            val v = when (d.trend) {
                                Trend.UP -> ProgressVerdict.UP
                                Trend.DOWN -> ProgressVerdict.DOWN
                                Trend.SAME -> ProgressVerdict.SAME
                                Trend.NONE -> ProgressVerdict.NONE
                            }
                            d.text to v
                        }
                    }
                    else -> ProgressJudge.deltaDisplay(
                        today = ex.sets,
                        previous = state.previousSets(ex.name, state.today),
                        allTimeBestBeforeToday = state.allTimeBestBefore(ex.name, state.today),
                        inLb = inLb,
                        isChinese = isZh
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = DataVocab.exerciseDisplayName(ex.name, isZh),
                            color = cs.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = WU.setsSummary(ex, inLb, isZh, state.settings.customPartMap, state.settings.timedMap),
                            color = cs.onSurfaceVariant,
                            fontSize = 13.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (delta != null) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = delta.first,
                            color = ProgressColors.verdictColor(delta.second, p.isDark, cs.onSurfaceVariant),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }

            val latestW = todays.lastOrNull()
            if (latestW != null && latestW.setCount(state.settings.customPartMap) > 0) {
                GlassDivider(modifier = Modifier.padding(vertical = 12.dp))
                WorkoutIntensityBar(
                    score = OverloadEngine.intensityScore(latestW, state.workouts, state.settings.customPartMap)
                )
            }
        }
    }
}

@Composable
private fun DataTileShell(
    kind: String,
    icon: ImageVector,
    title: String,
    value: String,
    unit: String,
    subtitle: String,
    completed: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    val p = LocalXtPalette.current
    val cs = MaterialTheme.colorScheme
    val fg = XtColors.tileForeground(kind, p.isDark, completed)
    val surface = XtColors.tileSurface(kind, p.isDark, cs.surfaceContainer)

    GlassCard(
        modifier = modifier.heightIn(min = 116.dp),
        cornerRadius = 28.dp,
        padding = 16.dp,
        surfaceColor = surface,
        onClick = onClick
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(15.dp))
            Text(
                text = title,
                color = cs.onSurfaceVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    color = fg,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
                if (unit.isNotEmpty()) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = unit,
                        color = fg.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
            trailing?.invoke()
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            color = cs.onSurfaceVariant,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WeightDataTile(state: UiState, modifier: Modifier, onClick: () -> Unit) {
    val isZh = LocalIsChinese.current
    val p = LocalXtPalette.current
    val latest = state.latestWeight
    val prev = state.weights.dropLast(1).lastOrNull()
    val fg = XtColors.tileForeground("weight", p.isDark)

    val value = latest?.let { WU.fmtNum(WU.round1HalfUp(it.kg)) } ?: "—"
    val sub = when {
        latest == null -> if (isZh) "点此记录体重" else "Tap to log"
        prev != null -> {
            val d = WU.round1HalfUp(latest.kg - prev.kg)
            val sign = if (d > 0) "+" else if (d < 0) DeltaCalc.MINUS else ""
            if (isZh) "比上次 $sign${WU.fmtNum(abs(d))}" else "vs last $sign${WU.fmtNum(abs(d))}"
        }
        else -> Day.shortLabel(latest.date, isZh)
    }

    DataTileShell(
        kind = "weight",
        icon = Icons.Rounded.MonitorWeight,
        title = if (isZh) "体重" else "Weight",
        value = value,
        unit = if (latest != null) "kg" else "",
        subtitle = sub,
        modifier = modifier,
        onClick = onClick,
        trailing = if (state.weights.size >= 2) {
            { MiniSparkline(state.weights.takeLast(7).map { it.kg }, fg) }
        } else null
    )
}

@Composable
private fun Sets7DataTile(state: UiState, modifier: Modifier, onClick: () -> Unit) {
    val isZh = LocalIsChinese.current
    val p = LocalXtPalette.current
    val fg = XtColors.tileForeground("volume", p.isDark)
    val bars = (6 downTo 0).map { offset ->
        val d = Day.add(state.today, -offset)
        state.workouts.filter { it.date == d }.sumOf { it.setCount(state.settings.customPartMap) }.toDouble()
    }
    DataTileShell(
        kind = "volume",
        icon = Icons.Rounded.Bolt,
        title = if (isZh) "近 7 天组数" else "7-Day Sets",
        value = state.sets7Days.toString(),
        unit = if (isZh) "组" else "sets",
        subtitle = if (isZh) "不含纯有氧" else "Excl. cardio",
        modifier = modifier,
        onClick = onClick,
        trailing = { MiniBarSpark(bars, fg) }
    )
}

@Composable
private fun PrDataTile(state: UiState, modifier: Modifier, onClick: () -> Unit) {
    val isZh = LocalIsChinese.current
    val pr = state.topPR()
    val inLb = pr?.let { state.isLbFor(it.first) } ?: state.settings.globalLb
    val valStr = pr?.let { WU.fmtNum(WU.display(it.second, inLb)) } ?: "—"
    val unitStr = if (pr != null) (if (inLb) "lb" else "kg") else ""
    val sub = pr?.let { DataVocab.exerciseDisplayName(it.first, isZh) }
        ?: if (isZh) "暂无个人纪录" else "No PR yet"

    DataTileShell(
        kind = "pr",
        icon = Icons.Rounded.Star,
        title = if (isZh) "个人纪录" else "PR",
        value = valStr,
        unit = unitStr,
        subtitle = sub,
        modifier = modifier,
        onClick = onClick
    )
}

@Composable
private fun StreakDataTile(state: UiState, modifier: Modifier, onClick: () -> Unit) {
    val isZh = LocalIsChinese.current
    DataTileShell(
        kind = "streak",
        icon = Icons.Rounded.LocalFireDepartment,
        title = if (isZh) "坚持" else "Streak",
        value = state.streakDays.toString(),
        unit = if (isZh) "天" else "d",
        subtitle = if (isZh) "本周已练 ${state.weekDaysTrained} 天" else "${state.weekDaysTrained} days this week",
        modifier = modifier,
        onClick = onClick
    )
}

/**
 * 睡眠卡（国行友好）：
 * - 已记录昨晚睡眠（来自 Health Connect 或手动记录）显示时长与 7 晚迷你柱
 * - 未记录时不出现「Health Connect 未连接」，改为「点此记录昨晚睡眠」
 */
@Composable
private fun SleepDataTile(state: UiState, modifier: Modifier, onClick: () -> Unit) {
    val isZh = LocalIsChinese.current
    val p = LocalXtPalette.current
    val fg = XtColors.tileForeground("sleep", p.isDark)
    val night = state.health.lastNightSleep

    val value = if (night != null && night.asleepMinutes > 0) {
        val h = night.asleepMinutes / 60
        val m = night.asleepMinutes % 60
        if (isZh) "${h}h${m}m" else "${h}h ${m}m"
    } else "—"

    val goalH = state.settings.sleepGoalMin / 60.0
    val sub = if (night != null && night.asleepMinutes > 0) {
        if (isZh) "目标 ${WU.fmtNum(goalH)} 小时 · 点此修改" else "Goal ${WU.fmtNum(goalH)}h · Tap to edit"
    } else {
        if (isZh) "点此记录昨晚睡眠" else "Tap to log last night's sleep"
    }

    val hasAnySleep = state.health.sleep7Nights.any { it.asleepMinutes > 0 }
    DataTileShell(
        kind = "sleep",
        icon = Icons.Rounded.Bedtime,
        title = if (isZh) "睡眠" else "Sleep",
        value = value,
        unit = "",
        subtitle = sub,
        modifier = modifier,
        onClick = onClick,
        trailing = if (hasAnySleep) {
            { MiniBarSpark(state.health.sleep7Nights.map { it.asleepMinutes.toDouble() }, fg) }
        } else null
    )
}

/**
 * 步数卡（国行友好）：
 * - Health Connect 已连接或手机计步器（PHONE_SENSOR）均直接显示步数与 6 格目标进度
 * - 无权限显示「点此允许读取步数」；本机无计步传感器显示「本机不支持计步」
 * - 绝不出现「Health Connect 未连接」
 */
@Composable
private fun StepsDataTile(state: UiState, modifier: Modifier, onClick: () -> Unit) {
    val isZh = LocalIsChinese.current
    val p = LocalXtPalette.current
    val fg = XtColors.tileForeground("steps", p.isDark)
    val h = state.health
    val activeSteps = h.state == HealthConnectionState.CONNECTED || h.state == HealthConnectionState.PHONE_SENSOR
    val steps = h.todaySteps ?: 0L
    val fmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val value = when {
        activeSteps -> fmt.format(steps)
        !h.stepSensorSupported -> "—"
        else -> "—"
    }
    val pct = if (activeSteps && state.settings.stepGoal > 0) {
        (steps * 100.0 / state.settings.stepGoal).roundToInt()
    } else 0

    val sub = when {
        activeSteps -> if (isZh) "目标 ${fmt.format(state.settings.stepGoal)} · $pct%" else "Goal ${fmt.format(state.settings.stepGoal)} · $pct%"
        !h.stepSensorSupported -> if (isZh) "本机不支持计步" else "Step sensor unsupported"
        else -> if (isZh) "点此允许读取步数" else "Tap to allow step tracking"
    }

    DataTileShell(
        kind = "steps",
        icon = Icons.Rounded.DirectionsWalk,
        title = if (isZh) "步数" else "Steps",
        value = value,
        unit = if (activeSteps && isZh) "步" else "",
        subtitle = sub,
        modifier = modifier,
        onClick = onClick,
        trailing = if (activeSteps && h.steps7Days.isNotEmpty()) {
            { MiniBarSpark(h.steps7Days.map { it.second.toDouble() }, fg) }
        } else null
    )
}

@Composable
private fun DietDataTile(state: UiState, modifier: Modifier, onClick: () -> Unit) {
    val isZh = LocalIsChinese.current
    val eaten = state.todayNutrition
    val target = state.todayDietTarget
    val diff = (target.kcal - eaten.kcal).roundToInt()
    val sub = if (diff >= 0) {
        if (isZh) "还可吃 $diff · 蛋白 ${eaten.protein.roundToInt()}g" else "$diff left · P ${eaten.protein.roundToInt()}g"
    } else {
        if (isZh) "超出 ${abs(diff)} · 蛋白 ${eaten.protein.roundToInt()}g" else "Over ${abs(diff)} · P ${eaten.protein.roundToInt()}g"
    }

    DataTileShell(
        kind = "diet",
        icon = Icons.Rounded.Restaurant,
        title = if (isZh) "饮食" else "Diet",
        value = eaten.kcal.roundToInt().toString(),
        unit = "kcal",
        subtitle = sub,
        modifier = modifier,
        onClick = onClick
    )
}

@Composable
private fun SupplementsDataTile(state: UiState, modifier: Modifier, onClick: () -> Unit) {
    val isZh = LocalIsChinese.current
    val active = state.supplements.filter { it.active }
    val takenIds = state.intakeLogs
        .filter { it.date == state.today && it.status == IntakeStatus.taken }
        .map { it.supplementId }
        .toSet()
    val done = active.count { it.id in takenIds }
    val allDone = active.isNotEmpty() && done == active.size

    DataTileShell(
        kind = "supplements",
        icon = Icons.Rounded.Medication,
        title = if (isZh) "补剂" else "Supplements",
        value = if (active.isEmpty()) "0" else "$done/${active.size}",
        unit = "",
        subtitle = when {
            active.isEmpty() -> if (isZh) "添加每日补剂" else "Add daily stack"
            allDone -> if (isZh) "今日已全部吃完" else "All taken today"
            else -> if (isZh) "还差 ${active.size - done} 项" else "${active.size - done} remaining"
        },
        completed = allDone,
        modifier = modifier,
        onClick = onClick
    )
}

/**
 * 手动记录昨晚睡眠弹窗（国行健康数据 #2）：
 * - 入睡/起床时间滚轮选择（15 分钟步进，默认使用计划入睡/起床时间）
 * - 实时计算并显示睡眠时长（如「7 小时 24 分」）
 * - 归属醒来当天；支持修改与删除
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualSleepBottomSheet(
    day: String,
    existing: SleepNight?,
    defaultBedMin: Int,
    defaultWakeMin: Int,
    onDismiss: () -> Unit,
    onSave: (startEpochMs: Long, endEpochMs: Long, bedMin: Int, wakeMin: Int) -> Unit,
    onDelete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val zone = remember { ZoneId.systemDefault() }

    fun epochToDayMinutes(ms: Long): Int {
        val lt = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime()
        return lt.hour * 60 + lt.minute
    }

    var bedMin by remember {
        mutableIntStateOf(existing?.startEpochMs?.let(::epochToDayMinutes) ?: defaultBedMin)
    }
    var wakeMin by remember {
        mutableIntStateOf(existing?.endEpochMs?.let(::epochToDayMinutes) ?: defaultWakeMin)
    }

    val durationMin = ((wakeMin - bedMin + 1440) % 1440).let { if (it == 0) 480 else it }
    val durH = durationMin / 60
    val durM = durationMin % 60

    fun formatMin(m: Int): String = String.format(Locale.US, "%02d:%02d", (m / 60) % 24, m % 60)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "记录昨晚睡眠" else "Log Last Night's Sleep",
                    color = cs.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                if (existing != null && existing.asleepMinutes > 0) {
                    TextButton(onClick = {
                        Haptics.warning(view)
                        onDelete()
                        onDismiss()
                    }) {
                        Text(if (isZh) "删除" else "Delete", color = cs.error)
                    }
                }
            }

            // 实时计算总时长大卡片
            GlassCard(
                cornerRadius = 24.dp,
                padding = 16.dp,
                surfaceColor = cs.primaryContainer
            ) {
                Text(
                    text = if (isZh) "睡眠时长（归属 $day）" else "Sleep Duration ($day)",
                    color = cs.onPrimaryContainer.copy(alpha = 0.8f),
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isZh) "$durH 小时 $durM 分" else "${durH}h ${durM}m",
                    color = cs.onPrimaryContainer,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }

            // 入睡时间调节
            SleepTimeStepperRow(
                label = if (isZh) "入睡时间" else "Bedtime",
                timeText = formatMin(bedMin),
                onDelta = { delta ->
                    Haptics.tap(view)
                    bedMin = (bedMin + delta + 1440) % 1440
                }
            )

            // 起床时间调节
            SleepTimeStepperRow(
                label = if (isZh) "起床时间" else "Wake Time",
                timeText = formatMin(wakeMin),
                onDelta = { delta ->
                    Haptics.tap(view)
                    wakeMin = (wakeMin + delta + 1440) % 1440
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isZh) "取消" else "Cancel")
                }
                AccentCapsuleButton(
                    text = if (isZh) "保存睡眠" else "Save Sleep",
                    onClick = {
                        val wakeDate = Day.parse(day) ?: LocalDate.now(zone)
                        val wakeDateTime = LocalDateTime.of(wakeDate, LocalTime.of(wakeMin / 60, wakeMin % 60))
                        val bedDate = if (bedMin >= wakeMin) wakeDate.minusDays(1) else wakeDate
                        val bedDateTime = LocalDateTime.of(bedDate, LocalTime.of(bedMin / 60, bedMin % 60))
                        val startMs = bedDateTime.atZone(zone).toInstant().toEpochMilli()
                        val endMs = wakeDateTime.atZone(zone).toInstant().toEpochMilli()
                        Haptics.success(view)
                        onSave(startMs, endMs, bedMin, wakeMin)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1.4f)
                )
            }
        }
    }
}

@Composable
private fun SleepTimeStepperRow(
    label: String,
    timeText: String,
    onDelta: (Int) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    GlassCard(cornerRadius = 20.dp, padding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(label, color = cs.onSurfaceVariant, fontSize = 13.sp)
                Text(
                    text = timeText,
                    color = cs.onSurface,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PixelTonalButton(text = "-15m", height = 38.dp, onClick = { onDelta(-15) })
                PixelTonalButton(text = "+15m", height = 38.dp, onClick = { onDelta(15) })
            }
        }
    }
}

/**
 * 小米/红米自启动与省电策略说明卡（首次启用手机计步弹一次，我页可再查看）
 */
@Composable
fun XiaomiStepGuideDialog(
    onDismiss: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val isZh = LocalIsChinese.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isZh) "让后台步数更准确" else "Keep Step Counter Accurate") },
        text = {
            Text(
                text = if (isZh) {
                    "小米/红米手机请在 设置 → 应用 → XTraining 里开启「自启动」，省电策略选「无限制」，步数才会准。"
                } else {
                    "On Xiaomi / Redmi devices, please enable Autostart and set Battery Saver to 'No restrictions' in Settings → Apps → XTraining for accurate steps."
                },
                fontSize = 14.sp,
                lineHeight = 21.sp
            )
        },
        confirmButton = {
            Button(onClick = {
                onOpenAppSettings()
                onDismiss()
            }) {
                Text(if (isZh) "去设置" else "Open Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isZh) "知道了" else "Got It")
            }
        }
    )
}
