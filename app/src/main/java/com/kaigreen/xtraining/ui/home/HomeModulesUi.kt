package com.kaigreen.xtraining.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.data.globe.GlobeProj
import com.kaigreen.xtraining.data.globe.GymState
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.exlib.ExerciseThumbImage
import com.kaigreen.xtraining.ui.globe.GlobeBallCanvas
import com.kaigreen.xtraining.ui.globe.GlobeLandLoader
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 苹果健康式分类色（1:1 移植 iOS HomeChip.swift 的 HomeChipColor，白天/夜间各一套）
 */
object HomeChipColor {
    fun body(isDark: Boolean) = if (isDark) Color(0xFFBF5AF2) else Color(0xFFAF52DE)       // 体重 / 紫
    fun activity(isDark: Boolean) = if (isDark) Color(0xFFFF9F0A) else Color(0xFFFF7A00)   // 组数 / 连续 / 步数 / 活动 / 橙
    fun record(isDark: Boolean) = if (isDark) Color(0xFFFF375F) else Color(0xFFFF2D55)     // PR / 心率 / 粉红
    fun medication(isDark: Boolean) = if (isDark) Color(0xFF0A84FF) else Color(0xFF007AFF) // 补剂 / 喝水 / 蓝
    fun nutrition(isDark: Boolean) = if (isDark) Color(0xFF30D158) else Color(0xFF28A745)  // 饮食 / 蛋白 / 绿
    fun sleep(isDark: Boolean) = if (isDark) Color(0xFF64D2FF) else Color(0xFF32ADE6)      // 睡眠 / 入睡 / 青
    fun surface(isDark: Boolean) = if (isDark) Color(0xFF242329) else Color(0xFFF3F2F7)

    fun accentForKind(kind: String, isDark: Boolean, completed: Boolean = false): Color = when (kind) {
        "weight" -> body(isDark)
        "volume", "streak", "steps" -> activity(isDark)
        "pr" -> record(isDark)
        "supplements" -> if (completed) nutrition(isDark) else medication(isDark)
        "diet" -> nutrition(isDark)
        "sleep" -> sleep(isDark)
        else -> activity(isDark)
    }

    fun accentForHabit(kind: HabitKind, isDark: Boolean): Color = when (kind) {
        HabitKind.STEPS, HabitKind.ACTIVE_KCAL, HabitKind.EXERCISE_MIN -> activity(isDark)
        HabitKind.SLEEP, HabitKind.BEDTIME -> sleep(isDark)
        HabitKind.WATER -> medication(isDark)
        HabitKind.RHR, HabitKind.VO2_MAX -> record(isDark)
        HabitKind.PROTEIN -> nutrition(isDark)
    }
}

/**
 * 首页顶栏（PR 5.3）：
 * - 左：日期 + XTRAINING 字标（weight(1f) 防 360dp 窄屏挤压）
 * - 右：今日心情按钮（48dp）+ 40dp 小地球（48dp 点击区，离开首页停止转动）+ 现有「+」（48dp）
 */
@Composable
fun HomeTopBar(
    dateHeader: String,
    todayMood: MoodEntry?,
    gymState: GymState,
    isHomeTabActive: Boolean,
    isScrolling: Boolean,
    staticGlobeSpinDeg: Double?,
    onOpenMood: () -> Unit,
    onOpenGlobe: () -> Unit,
    onQuickAdd: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dateHeader,
                color = cs.onSurfaceVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            XLogoHeader()
        }

        // 右侧三个按钮：点击区严格 48dp，零额外间距，保证 360dp 窄屏不挤压 XTRAINING 字标
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 今日心情按钮（48dp 点击区）
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        Haptics.tap(view)
                        onOpenMood()
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (todayMood != null) Color(todayMood.level.colorHex).copy(alpha = 0.16f)
                            else cs.surfaceContainerHigh
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (todayMood?.level) {
                            MoodLevel.VERY_BAD -> Icons.Rounded.SentimentVeryDissatisfied
                            MoodLevel.BAD -> Icons.Rounded.SentimentDissatisfied
                            MoodLevel.NEUTRAL -> Icons.Rounded.SentimentNeutral
                            MoodLevel.GOOD -> Icons.Rounded.SentimentSatisfied
                            MoodLevel.GREAT -> Icons.Rounded.SentimentVerySatisfied
                            null -> Icons.Rounded.Mood
                        },
                        contentDescription = if (isZh) "今日心情" else "Mood",
                        tint = if (todayMood != null) Color(todayMood.level.colorHex) else cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // 40dp 小地球按钮（48dp 点击区，离开首页或滚动中停止转动，替代原大地球卡）
            HomeMiniGlobeButton(
                gymState = gymState,
                paused = !isHomeTabActive || isScrolling,
                staticSpinDeg = staticGlobeSpinDeg,
                onClick = {
                    Haptics.tap(view)
                    onOpenGlobe()
                }
            )

            // 现有「+」快捷按钮（48dp 点击区）
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        Haptics.tap(view)
                        onQuickAdd()
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(cs.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = if (isZh) "开始训练" else "Start Workout",
                        tint = cs.onSecondaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeMiniGlobeButton(
    gymState: GymState,
    paused: Boolean,
    staticSpinDeg: Double?,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val density = LocalDensity.current
    val landPolys = remember(context) { GlobeLandLoader.load(context) }
    val reduceMotion = remember(context) { GlobeLandLoader.isReduceMotion(context) }
    val dots = remember(gymState.world) {
        gymState.world?.gyms.orEmpty().take(24).map { it.lon to it.lat }
    }

    var spinDeg by remember { mutableDoubleStateOf(staticSpinDeg ?: 0.0) }
    val shouldAnimate = staticSpinDeg == null && !paused && !reduceMotion

    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) return@LaunchedEffect
        var lastNs = System.nanoTime()
        while (true) {
            delay(100L)
            val nowNs = System.nanoTime()
            val dtSec = ((nowNs - lastNs).coerceIn(0L, 500_000_000L)) / 1_000_000_000.0
            lastNs = nowNs
            spinDeg = (spinDeg + dtSec * 8.0) % 360.0
        }
    }

    val effectiveSpin = staticSpinDeg ?: if (reduceMotion) 0.0 else spinDeg
    val ballDp = 40.dp
    val ballPx = with(density) { ballDp.toPx().toDouble() }
    val proj = GlobeProj(
        lon0 = 112.0 - effectiveSpin,
        lat0 = 25.0,
        r = ballPx / 2.0,
        cx = ballPx / 2.0,
        cy = ballPx / 2.0
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.size(ballDp), contentAlignment = Alignment.Center) {
            GlobeBallCanvas(
                proj = proj,
                landPolys = landPolys,
                dots = dots,
                small = true,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .border(1.5.dp, cs.outlineVariant, CircleShape)
            )
            if (gymState.hasNew) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF3B30))
                        .border(1.5.dp, cs.background, CircleShape)
                )
            }
        }
    }
}

/**
 * 这周计划卡（1:1 移植 iOS HomeWeekCard.swift）
 */
@Composable
fun HomeWeekCard(
    weekPlan: HomeWeekPlan,
    onOpenCycleEditor: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    GlassCard(cornerRadius = 24.dp, padding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "这周练了 ${weekPlan.trainedCount} 次" else "${weekPlan.trainedCount} workouts this week",
                color = cs.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        Haptics.tap(view)
                        onOpenCycleEditor()
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (weekPlan.cycleOn && weekPlan.plannedCount > 0) {
                        if (isZh) "计划 ${weekPlan.plannedCount} 次 ›" else "Plan ${weekPlan.plannedCount} ›"
                    } else {
                        if (isZh) "设置计划 ›" else "Set Plan ›"
                    },
                    color = cs.onSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            weekPlan.days.forEach { cell ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = cell.weekdayLabel,
                        color = if (cell.state is HomeWeekPlan.CellState.TodayUnworked) cs.primary else cs.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = if (cell.state is HomeWeekPlan.CellState.TodayUnworked) FontWeight.Bold else FontWeight.Medium
                    )
                    val (bg, borderColor, borderWidth, fg) = when (cell.state) {
                        is HomeWeekPlan.CellState.Trained -> QuadStyle(
                            bg = cs.primary,
                            border = Color.Transparent,
                            width = 0.dp,
                            fg = cs.onPrimary
                        )
                        is HomeWeekPlan.CellState.TodayUnworked -> QuadStyle(
                            bg = cs.primary.copy(alpha = 0.10f),
                            border = cs.primary,
                            width = 1.5.dp,
                            fg = cs.primary
                        )
                        is HomeWeekPlan.CellState.Planned -> QuadStyle(
                            bg = Color.Transparent,
                            border = cs.outlineVariant,
                            width = 1.dp,
                            fg = cs.onSurfaceVariant
                        )
                        HomeWeekPlan.CellState.Rest -> QuadStyle(
                            bg = cs.surfaceContainerHigh,
                            border = Color.Transparent,
                            width = 0.dp,
                            fg = cs.onSurfaceVariant
                        )
                        HomeWeekPlan.CellState.Missed -> QuadStyle(
                            bg = Color.Transparent,
                            border = Color.Transparent,
                            width = 0.dp,
                            fg = cs.onSurfaceVariant.copy(alpha = if (p.isDark) 0.55f else 0.50f)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(bg)
                            .then(
                                if (borderWidth > 0.dp) Modifier.border(borderWidth, borderColor, CircleShape)
                                else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cell.shortText,
                            color = fg,
                            fontSize = if (cell.shortText.length >= 2) 12.sp else 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private data class QuadStyle(
    val bg: Color,
    val border: Color,
    val width: androidx.compose.ui.unit.Dp,
    val fg: Color
)

/**
 * 练到一半（有草稿时）紧跟大卡显示的「今天的动作」列表：
 * - 点击某一行直接进记录页并滚到该动作
 */
@Composable
fun MidWorkoutExercisesCard(
    draft: Workout,
    state: UiState,
    onOpenExerciseInLog: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    if (draft.exercises.isEmpty()) return

    GlassCard(cornerRadius = 24.dp, padding = 16.dp) {
        Text(
            text = if (isZh) "今天的动作" else "Today's Exercises",
            color = cs.onSurface,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))

        draft.exercises.forEachIndexed { idx, ex ->
            if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
            val isCardio = ex.isCardio(state.settings.customPartMap)
            val isTimed = TimedExercise.isTimed(ex.name, state.settings.timedMap, state.settings.customPartMap)
            val inLb = state.isLbFor(ex.name)
            val (done, total) = AutoRest.effectiveProgress(listOf(ex), state.settings.customPartMap)
            val part = Parts.of(ex.name, state.settings.customPartMap)
            val detailText = when {
                isCardio -> {
                    val mins = ex.cardioMinutes.roundToInt()
                    if (mins > 0) (if (isZh) "$mins 分钟" else "$mins min") else (if (isZh) "有氧" else "Cardio")
                }
                isTimed -> {
                    val best = TimedExercise.bestSeconds(ex.sets).roundToInt()
                    if (best > 0) TimedExercise.text(best) else (if (isZh) "计时" else "Timed")
                }
                else -> {
                    val wKg = ex.sets.mapNotNull { it.w.toDoubleOrNull() }.filter { it > 0 }.maxOrNull()
                    if (wKg != null) {
                        "${WU.fmtNum(WU.display(wKg, inLb))} ${if (inLb) "lb" else "kg"}"
                    } else {
                        if (isZh) "待记录" else "Pending"
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        Haptics.tap(view)
                        onOpenExerciseInLog(ex.localId)
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExerciseThumbImage(
                    exerciseName = ex.name,
                    part = part,
                    size = 44.dp,
                    cornerRadius = 12.dp,
                    animate = false,
                    staticFrameIndex = 0
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = DataVocab.exerciseDisplayName(ex.name, isZh),
                        color = cs.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = detailText,
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                if (!isCardio) {
                    val complete = total > 0 && done >= total
                    Text(
                        text = if (isZh) "$done/$total 组" else "$done/$total",
                        color = if (complete) HomeChipColor.nutrition(LocalXtPalette.current.isDark) else cs.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

/**
 * 今天还差 / 练后别忘了（1:1 移植 iOS HomeTodoCard.swift）：
 * - 最多 3 行；全完成显示一行「今天都做完了」
 * - 喝水支持点击 +250 ml 与长按选量（150/250/350/500 ml），并可撤销
 * - 补剂支持直接打勾，并可撤销（同时还原剩余量与饮食记录）
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeTodoCard(
    phase: HomePhase,
    todo: HomeTodo.Output,
    supplements: List<Supplement>,
    onAddWater: (Int) -> Unit,
    onOpenDiet: () -> Unit,
    onCheckSupplement: (Supplement) -> Unit,
    onTapSteps: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    var showWaterPicker by remember { mutableStateOf(false) }

    if (todo.totalCount == 0 && todo.items.isEmpty()) return

    val header = if (phase == HomePhase.AFTER) {
        if (isZh) "练后别忘了" else "Post-Workout"
    } else {
        if (isZh) "今天还差" else "Left Today"
    }

    GlassCard(cornerRadius = 24.dp, padding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = header,
                color = cs.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            if (todo.totalCount > 0) {
                Text(
                    text = "${todo.completedCount}/${todo.totalCount}",
                    color = cs.onSurfaceVariant,
                    fontSize = 13.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (todo.allDone) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = HomeChipColor.nutrition(p.isDark),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isZh) "今天都做完了" else "All done for today",
                    color = cs.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            todo.items.forEachIndexed { idx, item ->
                if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val (icon, tint) = when (item.kind) {
                        HomeTodoItem.Kind.Water -> Icons.Rounded.WaterDrop to HomeChipColor.medication(p.isDark)
                        HomeTodoItem.Kind.Protein -> Icons.Rounded.Restaurant to HomeChipColor.nutrition(p.isDark)
                        HomeTodoItem.Kind.Steps -> Icons.Rounded.DirectionsWalk to HomeChipColor.activity(p.isDark)
                        is HomeTodoItem.Kind.SupplementKind -> Icons.Rounded.Medication to HomeChipColor.medication(p.isDark)
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(tint.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            color = cs.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.detail,
                            color = cs.onSurfaceVariant,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }

                    when (val k = item.kind) {
                        HomeTodoItem.Kind.Water -> {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(CircleShape)
                                    .background(HomeChipColor.medication(p.isDark).copy(alpha = 0.15f))
                                    .combinedClickable(
                                        onClick = {
                                            Haptics.tap(view)
                                            onAddWater(250)
                                        },
                                        onLongClick = {
                                            Haptics.tap(view)
                                            showWaterPicker = true
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isZh) "+ 一杯" else "+ Cup",
                                    color = HomeChipColor.medication(p.isDark),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        HomeTodoItem.Kind.Protein -> {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(CircleShape)
                                    .background(HomeChipColor.nutrition(p.isDark).copy(alpha = 0.15f))
                                    .clickable {
                                        Haptics.tap(view)
                                        onOpenDiet()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isZh) "记一餐" else "Log Meal",
                                    color = HomeChipColor.nutrition(p.isDark),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        HomeTodoItem.Kind.Steps -> {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(CircleShape)
                                    .background(cs.surfaceContainerHigh)
                                    .clickable {
                                        Haptics.tap(view)
                                        onTapSteps()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isZh) "刷新" else "Refresh",
                                    color = cs.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        is HomeTodoItem.Kind.SupplementKind -> {
                            val supp = supplements.firstOrNull { it.id == k.supplementId }
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = supp != null) {
                                        if (supp != null) {
                                            Haptics.success(view)
                                            onCheckSupplement(supp)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .border(1.8.dp, cs.outline, CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWaterPicker) {
        WaterAmountPickerDialog(
            onSelect = { ml ->
                showWaterPicker = false
                onAddWater(ml)
            },
            onDismiss = { showWaterPicker = false }
        )
    }
}

@Composable
fun WaterAmountPickerDialog(
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val isZh = LocalIsChinese.current
    val options = listOf(150, 250, 350, 500)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isZh) "选择喝水量" else "Log Water") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { ml ->
                    PixelTonalButton(
                        text = "+ $ml ml",
                        onClick = { onSelect(ml) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isZh) "取消" else "Cancel")
            }
        }
    )
}

/**
 * 练完后紧跟「练后别忘了」显示的「明天」预告卡（未开训练计划不显示）
 */
@Composable
fun TomorrowPlanCard(
    cycle: Cycle,
    today: String,
    customPartMap: Map<String, String>,
    onOpenCycleEditor: () -> Unit
) {
    if (!cycle.on || cycle.steps.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val tomorrow = Day.add(today, 1)
    val idx = cycle.index(tomorrow)
    val parts = cycle.effectiveParts(idx, customPartMap)
    val planExs = cycle.plan(idx)
    val detail = if (planExs.isNotEmpty()) {
        val totalSets = planExs.sumOf { it.sets }
        val names = planExs.take(3).joinToString(" · ") { DataVocab.exerciseDisplayName(it.name, isZh) }
        if (isZh) "${planExs.size} 个动作 · $totalSets 组 · $names"
        else "${planExs.size} exercises · $totalSets sets · $names"
    } else ""

    GlassCard(
        cornerRadius = 24.dp,
        padding = 16.dp,
        onClick = onOpenCycleEditor
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isZh) "明天" else "Tomorrow",
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (parts.isEmpty()) {
                        if (isZh) "休息日" else "Rest Day"
                    } else {
                        val joined = DataVocab.partsJoined(parts, " + ", isZh)
                        if (isZh) "计划练$joined" else joined
                    },
                    color = cs.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                if (detail.isNotEmpty() && planExs.isNotEmpty()) {
                    Text(
                        text = detail,
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = cs.onSurfaceVariant
            )
        }
    }
}

/**
 * 习惯追踪卡（PR 5.3）：
 * - 9 项：步数、睡眠、喝水（本机 2000 ml）、活动、锻炼（无 HC 时用本 App 今日训练分钟）、静息心率、蛋白质、最大摄氧量、入睡时间
 * - 没有数据来源的不显示，不写 0；支持隐藏和排序
 */
@Composable
fun HomeHabitsSection(
    state: UiState,
    onAddWater: (Int) -> Unit,
    onOpenDiet: () -> Unit,
    onTapSleep: () -> Unit,
    onTapSteps: () -> Unit,
    onOpenHabitEditor: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val fmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val order = remember(state.settings.habitOrderRaw) { HabitLayout.order(state.settings.habitOrderRaw) }
    val hidden = remember(state.settings.habitHiddenRaw) { HabitLayout.hidden(state.settings.habitHiddenRaw) }

    val waterMl = state.settings.waterByDay[state.today] ?: 0
    val proteinG = state.todayNutrition.protein.roundToInt()
    val proteinGoalG = state.todayDietTarget.protein.roundToInt()
    val appWorkoutMins = remember(state.todaysWorkouts, state.settings.customPartMap) {
        val cardioMins = state.todaysWorkouts.sumOf { it.cardioMin(state.settings.customPartMap) }.roundToInt()
        val strengthMins = state.todaysWorkouts.sumOf { w ->
            TimedExercise.workoutMinutes(w.createdAt, w.editedAt) ?: 0
        }
        if (strengthMins > 0) strengthMins else cardioMins
    }

    data class HabitDisplay(
        val kind: HabitKind,
        val icon: ImageVector,
        val value: String,
        val sub: String,
        val onClick: (() -> Unit)?
    )

    val visibleItems = remember(
        order, hidden, state.health, waterMl, proteinG, proteinGoalG, appWorkoutMins, state.settings.stepGoal, isZh
    ) {
        order.filter { it !in hidden }.mapNotNull { kind ->
            when (kind) {
                HabitKind.STEPS -> {
                    val steps = state.health.todaySteps ?: return@mapNotNull null
                    HabitDisplay(
                        kind = kind,
                        icon = Icons.Rounded.DirectionsWalk,
                        value = fmt.format(steps),
                        sub = if (isZh) "目标 ${fmt.format(state.settings.stepGoal)}" else "Goal ${fmt.format(state.settings.stepGoal)}",
                        onClick = onTapSteps
                    )
                }
                HabitKind.SLEEP -> {
                    val night = state.health.lastNightSleep?.takeIf { it.asleepMinutes > 0 } ?: return@mapNotNull null
                    val h = night.asleepMinutes / 60
                    val m = night.asleepMinutes % 60
                    HabitDisplay(
                        kind = kind,
                        icon = Icons.Rounded.Bedtime,
                        value = if (isZh) "${h}h${m}m" else "${h}h ${m}m",
                        sub = if (isZh) "昨晚睡眠" else "Last night",
                        onClick = onTapSleep
                    )
                }
                HabitKind.WATER -> HabitDisplay(
                    kind = kind,
                    icon = Icons.Rounded.WaterDrop,
                    value = "$waterMl ml",
                    sub = if (isZh) "目标 ${HomeTodo.WATER_GOAL_ML} ml · 点 + 一杯" else "Goal ${HomeTodo.WATER_GOAL_ML} ml",
                    onClick = { onAddWater(250) }
                )
                HabitKind.ACTIVE_KCAL -> {
                    val kcal = state.health.todayActiveKcal?.takeIf { it > 0.0 } ?: return@mapNotNull null
                    HabitDisplay(
                        kind = kind,
                        icon = Icons.Rounded.LocalFireDepartment,
                        value = "${kcal.roundToInt()} kcal",
                        sub = if (isZh) "今日活动消耗" else "Active energy",
                        onClick = null
                    )
                }
                HabitKind.EXERCISE_MIN -> {
                    val mins = state.health.todayExerciseMinutes?.takeIf { it > 0 }
                        ?: appWorkoutMins.takeIf { it > 0 }
                        ?: return@mapNotNull null
                    HabitDisplay(
                        kind = kind,
                        icon = Icons.Rounded.Timer,
                        value = if (isZh) "$mins 分钟" else "$mins min",
                        sub = if (state.health.todayExerciseMinutes != null) {
                            if (isZh) "今日锻炼" else "Exercise today"
                        } else {
                            if (isZh) "本应用训练" else "App workouts"
                        },
                        onClick = null
                    )
                }
                HabitKind.RHR -> {
                    val rhr = state.health.restingHeartRateBpm?.takeIf { it > 0L } ?: return@mapNotNull null
                    HabitDisplay(
                        kind = kind,
                        icon = Icons.Rounded.Favorite,
                        value = "$rhr bpm",
                        sub = if (isZh) "静息心率" else "Resting HR",
                        onClick = null
                    )
                }
                HabitKind.PROTEIN -> {
                    if (proteinG <= 0 && proteinGoalG <= 0) return@mapNotNull null
                    HabitDisplay(
                        kind = kind,
                        icon = Icons.Rounded.Restaurant,
                        value = "$proteinG g",
                        sub = if (proteinGoalG > 0) {
                            if (isZh) "目标 $proteinGoalG g" else "Goal $proteinGoalG g"
                        } else {
                            if (isZh) "今日蛋白" else "Protein today"
                        },
                        onClick = onOpenDiet
                    )
                }
                HabitKind.VO2_MAX -> {
                    val vo2 = state.health.latestVo2Max?.takeIf { it > 0.0 } ?: return@mapNotNull null
                    HabitDisplay(
                        kind = kind,
                        icon = Icons.Rounded.Air,
                        value = WU.fmtNum(WU.round1HalfUp(vo2)),
                        sub = "ml/kg/min",
                        onClick = null
                    )
                }
                HabitKind.BEDTIME -> {
                    val startMs = state.health.lastNightSleep?.startEpochMs ?: return@mapNotNull null
                    val timeStr = Instant.ofEpochMilli(startMs)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
                    HabitDisplay(
                        kind = kind,
                        icon = Icons.Rounded.NightsStay,
                        value = timeStr,
                        sub = if (isZh) "昨晚入睡" else "Bedtime",
                        onClick = onTapSleep
                    )
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "习惯追踪" else "Habits",
                color = cs.onBackground,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = {
                Haptics.tap(view)
                onOpenHabitEditor()
            }) {
                Text(
                    text = if (isZh) "管理" else "Manage",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (visibleItems.isEmpty()) {
            GlassCard(cornerRadius = 22.dp, padding = 16.dp, onClick = onOpenHabitEditor) {
                Text(
                    text = if (isZh) "点「管理」选择要追踪的习惯" else "Tap Manage to pick habits",
                    color = cs.onSurfaceVariant,
                    fontSize = 14.sp
                )
            }
        } else {
            val rows = visibleItems.chunked(2)
            rows.forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { item ->
                        val tint = HomeChipColor.accentForHabit(item.kind, p.isDark)
                        GlassCard(
                            modifier = Modifier.weight(1f),
                            cornerRadius = 22.dp,
                            padding = 14.dp,
                            surfaceColor = HomeChipColor.surface(p.isDark),
                            onClick = item.onClick?.let { cb ->
                                {
                                    Haptics.tap(view)
                                    cb()
                                }
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                                Text(
                                    text = item.kind.title(isZh),
                                    color = cs.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = item.value,
                                color = tint,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = item.sub,
                                color = cs.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * 训练记录模块（HomeModule.LOG）：展示最近 5 条训练，点击直接编辑
 */
@Composable
fun HomeRecentWorkoutsSection(
    state: UiState,
    onEditWorkout: (Workout) -> Unit,
    onOpenProgress: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val recent = remember(state.workouts) {
        state.workouts.filter { it.exercises.isNotEmpty() }.sortedByDescending { it.date }.take(5)
    }
    if (recent.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "训练记录" else "Training Log",
                color = cs.onBackground,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onOpenProgress) {
                Text(
                    text = if (isZh) "更多" else "More",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        GlassCard(cornerRadius = 24.dp, padding = 16.dp) {
            recent.forEachIndexed { idx, w ->
                if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
                val partsStr = w.parts.takeIf { it.isNotEmpty() }
                    ?.let { DataVocab.partsJoined(it, " · ", isZh) }
                    ?: if (isZh) "训练" else "Workout"
                val (doneSets, _) = AutoRest.effectiveProgress(w.exercises, state.settings.customPartMap)
                val cardioMin = w.cardioMin(state.settings.customPartMap).roundToInt()
                val summaryStr = buildList {
                    if (doneSets > 0) add(if (isZh) "$doneSets 组" else "$doneSets sets")
                    if (cardioMin > 0) add(if (isZh) "有氧 $cardioMin 分钟" else "$cardioMin min cardio")
                    if (isEmpty()) add(if (isZh) "${w.exercises.size} 个动作" else "${w.exercises.size} exercises")
                }.joinToString(" · ")

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onEditWorkout(w) }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = partsStr,
                            color = cs.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = summaryStr,
                            color = cs.onSurfaceVariant,
                            fontSize = 12.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                    Text(
                        text = Day.shortLabel(w.date, isZh),
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

/**
 * 编辑首页模块面板（开关 + 上下排序 + 恢复默认，对应 iOS HomeLayout.swift）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeLayoutEditorSheet(
    orderRaw: String,
    hiddenRaw: String,
    onSave: (orderRaw: String, hiddenRaw: String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    var order by remember { mutableStateOf(HomeLayout.order(orderRaw)) }
    var hidden by remember { mutableStateOf(HomeLayout.hidden(hiddenRaw)) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = cs.surfaceContainerLow) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "编辑首页" else "Edit Home",
                    color = cs.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = {
                    order = HomeModule.defaultOrder
                    hidden = emptySet()
                }) {
                    Text(if (isZh) "恢复默认" else "Reset")
                }
            }

            order.forEachIndexed { idx, mod ->
                val isVisible = mod !in hidden
                GlassCard(cornerRadius = 18.dp, padding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mod.title(isZh),
                                color = cs.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            mod.note(isZh)?.let { note ->
                                Text(
                                    text = note,
                                    color = cs.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                if (idx > 0) {
                                    Haptics.tap(view)
                                    val next = order.toMutableList()
                                    val tmp = next[idx - 1]
                                    next[idx - 1] = next[idx]
                                    next[idx] = tmp
                                    order = next
                                }
                            },
                            enabled = idx > 0,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = if (isZh) "上移" else "Move Up")
                        }
                        IconButton(
                            onClick = {
                                if (idx < order.lastIndex) {
                                    Haptics.tap(view)
                                    val next = order.toMutableList()
                                    val tmp = next[idx + 1]
                                    next[idx + 1] = next[idx]
                                    next[idx] = tmp
                                    order = next
                                }
                            },
                            enabled = idx < order.lastIndex,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = if (isZh) "下移" else "Move Down")
                        }
                        Switch(
                            checked = isVisible,
                            onCheckedChange = { checked ->
                                hidden = if (checked) hidden - mod else hidden + mod
                            }
                        )
                    }
                }
            }

            AccentCapsuleButton(
                text = if (isZh) "保存布局" else "Save Layout",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    Haptics.success(view)
                    onSave(HomeLayout.encode(order), HomeLayout.encodeHidden(hidden))
                    onDismiss()
                }
            )
        }
    }
}

/**
 * 习惯追踪管理面板（隐藏 + 排序 + 开启扩展 HC 项时按需申请权限）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitEditorSheet(
    orderRaw: String,
    hiddenRaw: String,
    onRequestExtraHcPermission: (HabitKind) -> Unit,
    onSave: (orderRaw: String, hiddenRaw: String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    var order by remember { mutableStateOf(HabitLayout.order(orderRaw)) }
    var hidden by remember { mutableStateOf(HabitLayout.hidden(hiddenRaw)) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = cs.surfaceContainerLow) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "管理习惯追踪" else "Manage Habits",
                    color = cs.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = {
                    order = HabitKind.defaultOrder
                    hidden = emptySet()
                }) {
                    Text(if (isZh) "恢复默认" else "Reset")
                }
            }

            order.forEachIndexed { idx, kind ->
                val isVisible = kind !in hidden
                GlassCard(cornerRadius = 18.dp, padding = 10.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = kind.title(isZh),
                            color = cs.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                if (idx > 0) {
                                    val next = order.toMutableList()
                                    val tmp = next[idx - 1]
                                    next[idx - 1] = next[idx]
                                    next[idx] = tmp
                                    order = next
                                }
                            },
                            enabled = idx > 0,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = if (isZh) "上移" else "Up")
                        }
                        IconButton(
                            onClick = {
                                if (idx < order.lastIndex) {
                                    val next = order.toMutableList()
                                    val tmp = next[idx + 1]
                                    next[idx + 1] = next[idx]
                                    next[idx] = tmp
                                    order = next
                                }
                            },
                            enabled = idx < order.lastIndex,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = if (isZh) "下移" else "Down")
                        }
                        Switch(
                            checked = isVisible,
                            onCheckedChange = { checked ->
                                hidden = if (checked) hidden - kind else hidden + kind
                                if (checked && kind.requiresExtraHcPermission) {
                                    onRequestExtraHcPermission(kind)
                                }
                            }
                        )
                    }
                }
            }

            AccentCapsuleButton(
                text = if (isZh) "保存" else "Save",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    Haptics.success(view)
                    onSave(HabitLayout.encode(order), HabitLayout.encodeHidden(hidden))
                    onDismiss()
                }
            )
        }
    }
}

/**
 * 今日心情记录面板（5 档 + 8 标签，仅存本机，不做 HRV 与身体状态参考）
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MoodPickerSheet(
    today: String,
    existing: MoodEntry?,
    onSave: (MoodEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    var level by remember { mutableStateOf(existing?.level ?: MoodLevel.GOOD) }
    var selectedTags by remember { mutableStateOf(existing?.tags?.toSet() ?: emptySet()) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = cs.surfaceContainerLow) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (isZh) "今天状态怎么样" else "How are you feeling today",
                color = cs.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MoodLevel.entries.forEach { lv ->
                    val active = lv == level
                    val col = Color(lv.colorHex)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) col.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable {
                                Haptics.tap(view)
                                level = lv
                            }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = when (lv) {
                                MoodLevel.VERY_BAD -> Icons.Rounded.SentimentVeryDissatisfied
                                MoodLevel.BAD -> Icons.Rounded.SentimentDissatisfied
                                MoodLevel.NEUTRAL -> Icons.Rounded.SentimentNeutral
                                MoodLevel.GOOD -> Icons.Rounded.SentimentSatisfied
                                MoodLevel.GREAT -> Icons.Rounded.SentimentVerySatisfied
                            },
                            contentDescription = lv.label(isZh),
                            tint = if (active) col else cs.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = lv.label(isZh),
                            color = if (active) col else cs.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MoodTag.entries.forEach { tag ->
                    val chosen = tag.raw in selectedTags
                    PixelFilterChip(
                        text = tag.title(isZh),
                        selected = chosen,
                        onClick = {
                            selectedTags = if (chosen) selectedTags - tag.raw else selectedTags + tag.raw
                        }
                    )
                }
            }

            AccentCapsuleButton(
                text = if (isZh) "保存今日心情" else "Save Mood",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    Haptics.success(view)
                    onSave(
                        MoodEntry(
                            day = today,
                            level = level,
                            tags = selectedTags.toList(),
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    onDismiss()
                }
            )
        }
    }
}
