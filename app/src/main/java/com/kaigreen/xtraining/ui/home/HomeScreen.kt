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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.HealthConnectionState
import com.kaigreen.xtraining.data.OverloadEngine
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.theme.*
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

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
    onConnectHealth: () -> Unit,
    onEditWorkout: (Workout) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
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
    val isRest = state.today in state.settings.restDays || (state.settings.cycle.isRestDay(state.today) && state.pickedParts == null)
    val isDone = state.today in state.settings.doneDays && trained
    val isRestOnly = isRest && !trained && state.pickedParts == null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. 顶栏 XTRAINING 字标 + 日期 + 快捷加号
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = dateHeader,
                    color = p.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                XLogoHeader()
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(p.card)
                    .border(0.5.dp, p.cardBorder, CircleShape)
                    .clickable(onClick = onStartOrContinue),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = p.textPrimary, modifier = Modifier.size(22.dp))
            }
        }

        // 2. 今天练什么 一体大卡（唯一品牌渐变 X 时刻 + 分化周期 + 部位多选）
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

        // 3. 今日训练卡（今日已有记录时展示）
        if (trained) {
            TodayTrainingSection(
                state = state,
                expanded = expandToday,
                onToggleExpand = { expandToday = !expandToday },
                onOpenLatest = { todays.lastOrNull()?.let(onEditWorkout) }
            )
        }

        // 4. 身体数据墙（2 列网格，大数字+单位克制上色）
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "身体数据" else "Body Data",
                    color = p.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isZh) "进步详情" else "Progress",
                    color = p.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onOpenProgress)
                )
            }

            // Row 1: 体重（固定 kg） + 近 7 天组数
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WeightDataTile(
                    state = state,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenWeight
                )
                Sets7DataTile(
                    state = state,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenProgress
                )
            }

            // Row 2: 个人纪录 + 坚持天数
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PrDataTile(
                    state = state,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenProgress
                )
                StreakDataTile(
                    state = state,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenProgress
                )
            }

            // Row 3: 睡眠 + 步数（Health Connect，未连接不闪退）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SleepDataTile(
                    state = state,
                    modifier = Modifier.weight(1f),
                    onClick = onConnectHealth
                )
                StepsDataTile(
                    state = state,
                    modifier = Modifier.weight(1f),
                    onClick = onConnectHealth
                )
            }

            // Row 4: 饮食 + 补剂
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DietDataTile(
                    state = state,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenDiet
                )
                SupplementsDataTile(
                    state = state,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenSupplements
                )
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
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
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
            val idx = c.index(state.today) + 1
            val total = c.steps.size
            val step = c.stepFor(state.today)
            if (step.isEmpty()) {
                if (isZh) "周期第 $idx/$total 天 · 按计划今天休息" else "Cycle day $idx/$total · Rest day"
            } else {
                val nm = Cycle.stepName(step, isZh)
                if (isZh) "周期第 $idx/$total 天 · $nm" else "Cycle day $idx/$total · $nm"
            }
        }
        state.workouts.isEmpty() -> if (isZh) "还没有记录，先从一个部位开始吧" else "No logs yet. Pick a muscle group to start"
        else -> {
            // 找距今最久未练部位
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
        isDone -> if (isZh) "查看今天训练" else "View Today's Workout"
        trained || state.activeDraft != null -> if (isZh) "继续训练" else "Continue Workout"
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
            .background(p.card)
            .border(0.5.dp, p.cardBorder, cardShape)
    ) {
        // 上半区：黑色底 + 右侧唯一品牌渐变 X 图形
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

                // 底部半透明数据胶囊（动作 / 组 / 连续天数）+ 醒目白色主按钮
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

                    val restGlass = isRestOnly || isDone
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
                            .clickable(onClick = onStartOrContinue),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isDone) {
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

        // 下半区：分化周期条 + 7 部位多选 + 底部快捷操作
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    c.steps.forEachIndexed { idx, step ->
                        val active = idx == curIdx
                        val label = if (isZh) "第${idx + 1}天 · ${Cycle.stepName(step, true)}"
                        else "D${idx + 1} · ${Cycle.stepName(step, false)}"
                        GlassPillButton(
                            text = label,
                            selected = active,
                            onClick = { onSelectCycleDay(idx) }
                        )
                    }
                }
            }

            // 7 部位多选（两行紧凑网格）
            val row1 = Parts.all.take(4)
            val row2 = Parts.all.drop(4)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row1.forEach { part ->
                        GlassPillButton(
                            text = DataVocab.partLabel(part, isZh),
                            selected = part in chosenParts,
                            onClick = { onTogglePart(part) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row2.forEach { part ->
                        GlassPillButton(
                            text = DataVocab.partLabel(part, isZh),
                            selected = part in chosenParts,
                            onClick = { onTogglePart(part) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }

            // 底部动作条：今天休息 / 完成训练 / 分化周期
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (trained && !isDone) {
                    AccentCapsuleButton(
                        text = if (isZh) "完成今天训练 · $todaySets 组" else "Finish · $todaySets sets",
                        onClick = onFinishToday,
                        height = 42.dp,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    GlassPillButton(
                        text = if (isRestOnly) (if (isZh) "照常训练" else "Train") else (if (isZh) "今天休息" else "Rest Today"),
                        onClick = onToggleRest,
                        modifier = Modifier.weight(1f)
                    )
                }
                GlassPillButton(
                    text = if (state.settings.cycle.on) (if (isZh) "分化周期" else "Cycle") else (if (isZh) "+ 周期" else "+ Cycle"),
                    onClick = onOpenCycleEditor,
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
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
        )
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 12.sp
        )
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
    val isZh = LocalIsChinese.current
    val todays = state.todaysWorkouts.sortedBy { it.createdAt }
    val allEx = todays.flatMap { it.exercises }.filter { !(it.name.isBlank() && it.sets.isEmpty()) }
    val shown = if (expanded) allEx else allEx.take(3)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "今日训练" else "Today's Workout",
                color = p.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = when {
                    allEx.size > 3 && expanded -> if (isZh) "收起" else "Collapse"
                    allEx.size > 3 -> if (isZh) "全部 (${allEx.size})" else "All (${allEx.size})"
                    else -> if (isZh) "编辑" else "Edit"
                },
                color = p.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable {
                    if (allEx.size > 3) onToggleExpand() else onOpenLatest()
                }
            )
        }

        GlassCard(onClick = onOpenLatest) {
            shown.forEachIndexed { idx, ex ->
                if (idx > 0) {
                    GlassDivider(modifier = Modifier.padding(vertical = 12.dp))
                }
                val isCardio = ex.isCardio(state.settings.customPartMap)
                val inLb = state.isLbFor(ex.name)
                val delta = if (isCardio) null else DeltaCalc.exerciseDelta(
                    todaySets = ex.sets,
                    prevSets = state.previousSets(ex.name, state.today),
                    allTimeBestBeforeToday = state.allTimeBestBefore(ex.name, state.today),
                    inLb = inLb,
                    isChinese = isZh
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = DataVocab.exerciseDisplayName(ex.name, isZh),
                            color = p.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = WU.setsSummary(ex, inLb, isZh, state.settings.customPartMap),
                            color = p.textSecondary,
                            fontSize = 13.sp,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (delta != null) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = delta.first,
                            color = if (delta.second == Trend.UP) p.trendUp else p.trendDown,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }

            // 训练强度条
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
    val fg = XtColors.tileForeground(kind, p.isDark, completed)
    val surface = XtColors.tileSurface(kind, p.isDark)

    GlassCard(
        modifier = modifier.heightIn(min = 114.dp),
        cornerRadius = 24.dp,
        padding = 14.dp,
        surfaceColor = surface,
        onClick = onClick
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = p.textSecondary, modifier = Modifier.size(14.dp))
            Text(
                text = title,
                color = p.textSecondary,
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
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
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
            color = p.textSecondary,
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

    // 体重固定使用 kg！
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

@Composable
private fun SleepDataTile(state: UiState, modifier: Modifier, onClick: () -> Unit) {
    val isZh = LocalIsChinese.current
    val p = LocalXtPalette.current
    val fg = XtColors.tileForeground("sleep", p.isDark)
    val connected = state.health.state == HealthConnectionState.CONNECTED
    val night = state.health.lastNightSleep

    val value = when {
        !connected -> if (isZh) "未连接" else "Off"
        night == null -> "—"
        else -> {
            val h = night.asleepMinutes / 60
            val m = night.asleepMinutes % 60
            if (isZh) "${h}h${m}m" else "${h}h ${m}m"
        }
    }
    val goalH = state.settings.sleepGoalMin / 60.0
    val sub = when {
        !connected -> if (isZh) "Health Connect 未连接" else "Connect Health"
        else -> if (isZh) "目标 ${WU.fmtNum(goalH)} 小时" else "Goal ${WU.fmtNum(goalH)}h"
    }

    DataTileShell(
        kind = "sleep",
        icon = Icons.Rounded.Bedtime,
        title = if (isZh) "睡眠" else "Sleep",
        value = value,
        unit = "",
        subtitle = sub,
        modifier = modifier,
        onClick = onClick,
        trailing = if (connected && state.health.sleep7Nights.isNotEmpty()) {
            { MiniBarSpark(state.health.sleep7Nights.map { it.asleepMinutes.toDouble() }, fg) }
        } else null
    )
}

@Composable
private fun StepsDataTile(state: UiState, modifier: Modifier, onClick: () -> Unit) {
    val isZh = LocalIsChinese.current
    val connected = state.health.state == HealthConnectionState.CONNECTED
    val steps = state.health.todaySteps
    val fmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val value = when {
        !connected -> if (isZh) "未连接" else "Off"
        steps == null -> "0"
        else -> fmt.format(steps)
    }
    val pct = if (steps != null && state.settings.stepGoal > 0) {
        (steps * 100.0 / state.settings.stepGoal).roundToInt()
    } else 0
    val sub = when {
        !connected -> if (isZh) "点此授权步数与心率" else "Tap to connect"
        else -> if (isZh) "目标 ${fmt.format(state.settings.stepGoal)} · $pct%" else "Goal ${fmt.format(state.settings.stepGoal)} · $pct%"
    }

    DataTileShell(
        kind = "steps",
        icon = Icons.Rounded.DirectionsWalk,
        title = if (isZh) "步数" else "Steps",
        value = value,
        unit = if (connected && steps != null) (if (isZh) "步" else "") else "",
        subtitle = sub,
        modifier = modifier,
        onClick = onClick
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
