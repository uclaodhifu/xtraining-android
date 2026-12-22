package com.kaigreen.xtraining.ui.cardio

import android.app.Activity
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.*
import com.kaigreen.xtraining.service.CardioTimerService
import com.kaigreen.xtraining.ui.globe.GlobeLandLoader
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * 有氧计时全屏流（PR 6.3，对照 iOS CardioSessionViews.swift）：
 * - 选项目与模式（自由 / 目标 15..90 分 / 间歇 默认快1分+慢2分×6轮，上次使用放大卡 + 其余两列网格）
 * - 底部「手动记一条（直接填分钟）」
 * - 3-2-1 倒数（可点跳过） -> 实时计时圆环页（不显示距离、配速、心率、千卡）
 * - 结束确认 + 不足 1 分钟询问是否保留 + 防重复保存
 */
@Composable
fun CardioSessionScreen(
    sessionState: CardioSessionState,
    lastUsedSport: CardioSportKind,
    onStartSession: (CardioSportKind, CardioMode, Int, CardioIntervalConfig) -> Unit,
    onTogglePause: () -> Unit,
    onFinishAndSave: (CardioSportKind, Int, String) -> Unit,
    onDiscardSession: () -> Unit,
    onManualSaveCardio: (CardioSportKind, Int) -> Unit,
    onBack: () -> Unit,
    staticElapsedSec: Int? = null
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val reduceMotion = remember(context) { GlobeLandLoader.isReduceMotion(context) }

    var selectedMode by remember { mutableStateOf(CardioMode.FREE) }
    var selectedGoalMin by remember { mutableIntStateOf(30) }
    var intervalWorkSec by remember { mutableIntStateOf(60) }
    var intervalRestSec by remember { mutableIntStateOf(120) }
    var intervalRounds by remember { mutableIntStateOf(6) }

    var countdownSport by remember { mutableStateOf<CardioSportKind?>(null) }
    var countdownStep by remember { mutableIntStateOf(3) }
    var showManualDialog by remember { mutableStateOf(false) }
    var showEndConfirm by remember { mutableStateOf(false) }
    var showUnderOneMinConfirm by remember { mutableStateOf(false) }
    var finishedSessionId by remember { mutableStateOf<String?>(null) }

    BackHandler {
        when {
            showUnderOneMinConfirm -> showUnderOneMinConfirm = false
            showEndConfirm -> showEndConfirm = false
            showManualDialog -> showManualDialog = false
            countdownSport != null -> countdownSport = null
            sessionState.active -> showEndConfirm = true
            else -> onBack()
        }
    }

    // 计时进行中屏幕常亮
    val keepScreenOn = sessionState.active && !sessionState.paused
    DisposableEffect(keepScreenOn, context) {
        val window = (context as? Activity)?.window
        if (keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            if (keepScreenOn) window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // 3-2-1 倒数协程（点击跳过直接开始）
    LaunchedEffect(countdownSport) {
        val sport = countdownSport ?: return@LaunchedEffect
        if (reduceMotion) {
            countdownSport = null
            onStartSession(
                sport,
                selectedMode,
                selectedGoalMin,
                CardioIntervalConfig(intervalWorkSec, intervalRestSec, intervalRounds)
            )
            return@LaunchedEffect
        }
        countdownStep = 3
        for (n in listOf(3, 2, 1)) {
            countdownStep = n
            Haptics.tap(view)
            delay(900L)
        }
        countdownSport = null
        onStartSession(
            sport,
            selectedMode,
            selectedGoalMin,
            CardioIntervalConfig(intervalWorkSec, intervalRestSec, intervalRounds)
        )
    }

    Surface(modifier = Modifier.fillMaxSize(), color = cs.background) {
        when {
            sessionState.active -> {
                CardioLiveTimerContent(
                    session = sessionState,
                    staticElapsedSec = staticElapsedSec,
                    onTogglePause = onTogglePause,
                    onTapEnd = { showEndConfirm = true },
                    onMinimize = onBack
                )
            }

            countdownSport != null -> {
                val sport = countdownSport!!
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .clickable {
                            countdownSport = null
                            onStartSession(
                                sport,
                                selectedMode,
                                selectedGoalMin,
                                CardioIntervalConfig(intervalWorkSec, intervalRestSec, intervalRounds)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Text(
                            text = sport.title(isZh),
                            color = cs.onSurfaceVariant,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Box(
                            modifier = Modifier
                                .size(164.dp)
                                .clip(CircleShape)
                                .background(cs.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = countdownStep.toString(),
                                color = cs.onPrimaryContainer,
                                fontSize = 68.sp,
                                fontWeight = FontWeight.Black,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        Text(
                            text = if (isZh) "点击任意位置跳过倒数" else "Tap anywhere to skip",
                            color = cs.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                        TextButton(onClick = { countdownSport = null }) {
                            Text(if (isZh) "取消" else "Cancel")
                        }
                    }
                }
            }

            else -> {
                CardioPickerContent(
                    lastUsedSport = lastUsedSport,
                    selectedMode = selectedMode,
                    selectedGoalMin = selectedGoalMin,
                    intervalWorkSec = intervalWorkSec,
                    intervalRestSec = intervalRestSec,
                    intervalRounds = intervalRounds,
                    onModeChange = { selectedMode = it },
                    onGoalChange = { selectedGoalMin = it },
                    onIntervalChange = { w, r, n ->
                        intervalWorkSec = w
                        intervalRestSec = r
                        intervalRounds = n
                    },
                    onPickSport = { sport ->
                        Haptics.tap(view)
                        countdownSport = sport
                    },
                    onOpenManual = { showManualDialog = true },
                    onBack = onBack
                )
            }
        }
    }

    if (showManualDialog) {
        ManualCardioDialog(
            initialSport = lastUsedSport,
            onConfirm = { sport, minutes ->
                showManualDialog = false
                onManualSaveCardio(sport, minutes)
                onBack()
            },
            onDismiss = { showManualDialog = false }
        )
    }

    if (showEndConfirm && sessionState.active) {
        val elapsedSec = staticElapsedSec ?: CardioMath.activeElapsedSec(
            sessionState,
            System.currentTimeMillis(),
            SystemClock.elapsedRealtime()
        )
        AlertDialog(
            onDismissRequest = { showEndConfirm = false },
            title = { Text(if (isZh) "结束本次有氧？" else "End cardio session?") },
            text = {
                Text(
                    if (isZh) "已计时 ${CardioMath.formatClock(elapsedSec)}，是否保存到今天的训练？"
                    else "Elapsed ${CardioMath.formatClock(elapsedSec)}. Save to today's workout?"
                )
            },
            confirmButton = {
                Button(onClick = {
                    showEndConfirm = false
                    if (elapsedSec < 60) {
                        showUnderOneMinConfirm = true
                    } else if (finishedSessionId != sessionState.sessionId) {
                        finishedSessionId = sessionState.sessionId
                        onFinishAndSave(sessionState.sport, elapsedSec, sessionState.sessionId)
                        onBack()
                    }
                }) {
                    Text(if (isZh) "结束并保存" else "End & Save")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showEndConfirm = false }) {
                        Text(if (isZh) "继续" else "Continue")
                    }
                    TextButton(onClick = {
                        showEndConfirm = false
                        onDiscardSession()
                        onBack()
                    }) {
                        Text(if (isZh) "放弃" else "Discard", color = cs.error)
                    }
                }
            }
        )
    }

    if (showUnderOneMinConfirm && sessionState.active) {
        val elapsedSec = staticElapsedSec ?: CardioMath.activeElapsedSec(
            sessionState,
            System.currentTimeMillis(),
            SystemClock.elapsedRealtime()
        )
        AlertDialog(
            onDismissRequest = { showUnderOneMinConfirm = false },
            title = { Text(if (isZh) "不足 1 分钟" else "Under 1 Minute") },
            text = {
                Text(
                    if (isZh) "本次有氧不足 1 分钟，要记作 1 分钟保留，还是直接放弃？"
                    else "This session is under 1 minute. Keep it as 1 min or discard?"
                )
            },
            confirmButton = {
                Button(onClick = {
                    showUnderOneMinConfirm = false
                    if (finishedSessionId != sessionState.sessionId) {
                        finishedSessionId = sessionState.sessionId
                        onFinishAndSave(sessionState.sport, elapsedSec, sessionState.sessionId)
                        onBack()
                    }
                }) {
                    Text(if (isZh) "保留" else "Keep")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showUnderOneMinConfirm = false
                    onDiscardSession()
                    onBack()
                }) {
                    Text(if (isZh) "放弃" else "Discard", color = cs.error)
                }
            }
        )
    }
}

@Composable
private fun CardioPickerContent(
    lastUsedSport: CardioSportKind,
    selectedMode: CardioMode,
    selectedGoalMin: Int,
    intervalWorkSec: Int,
    intervalRestSec: Int,
    intervalRounds: Int,
    onModeChange: (CardioMode) -> Unit,
    onGoalChange: (Int) -> Unit,
    onIntervalChange: (Int, Int, Int) -> Unit,
    onPickSport: (CardioSportKind) -> Unit,
    onOpenManual: () -> Unit,
    onBack: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val others = remember(lastUsedSport) { CardioSportKind.entries.filter { it != lastUsedSport } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = if (isZh) "返回" else "Back")
            }
            Text(
                text = if (isZh) "有氧计时" else "Cardio Timer",
                color = cs.onBackground,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 模式切换：自由 / 目标 / 间歇
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(cs.surfaceContainer)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CardioMode.entries.forEach { mode ->
                    val active = mode == selectedMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (active) cs.primary else Color.Transparent)
                            .clickable {
                                Haptics.tap(view)
                                onModeChange(mode)
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label(isZh),
                            color = if (active) cs.onPrimary else cs.onSurfaceVariant,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (selectedMode == CardioMode.GOAL) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CardioMath.GOAL_MINUTE_OPTIONS.forEach { m ->
                        PixelFilterChip(
                            text = if (isZh) "$m 分钟" else "$m min",
                            selected = selectedGoalMin == m,
                            onClick = { onGoalChange(m) }
                        )
                    }
                }
            }

            if (selectedMode == CardioMode.INTERVALS) {
                GlassCard(cornerRadius = 22.dp, padding = 14.dp) {
                    IntervalStepperRow(
                        label = if (isZh) "快（高强度）" else "Fast",
                        valueText = if (isZh) "${intervalWorkSec} 秒" else "${intervalWorkSec}s",
                        onMinus = { onIntervalChange((intervalWorkSec - 15).coerceAtLeast(15), intervalRestSec, intervalRounds) },
                        onPlus = { onIntervalChange((intervalWorkSec + 15).coerceAtMost(300), intervalRestSec, intervalRounds) }
                    )
                    GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                    IntervalStepperRow(
                        label = if (isZh) "慢（恢复）" else "Slow",
                        valueText = if (isZh) "${intervalRestSec} 秒" else "${intervalRestSec}s",
                        onMinus = { onIntervalChange(intervalWorkSec, (intervalRestSec - 15).coerceAtLeast(15), intervalRounds) },
                        onPlus = { onIntervalChange(intervalWorkSec, (intervalRestSec + 15).coerceAtMost(300), intervalRounds) }
                    )
                    GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                    IntervalStepperRow(
                        label = if (isZh) "轮数" else "Rounds",
                        valueText = if (isZh) "$intervalRounds 轮" else "$intervalRounds rounds",
                        onMinus = { onIntervalChange(intervalWorkSec, intervalRestSec, (intervalRounds - 1).coerceAtLeast(1)) },
                        onPlus = { onIntervalChange(intervalWorkSec, intervalRestSec, (intervalRounds + 1).coerceAtMost(20)) }
                    )
                }
            }

            // 上次使用的项目大卡
            GlassCard(
                cornerRadius = 26.dp,
                padding = 18.dp,
                surfaceColor = cs.primaryContainer,
                onClick = { onPickSport(lastUsedSport) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isZh) "上次使用" else "Last Used",
                            color = cs.onPrimaryContainer.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = lastUsedSport.title(isZh),
                            color = cs.onPrimaryContainer,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when (selectedMode) {
                                CardioMode.FREE -> if (isZh) "点卡片直接开始自由计时" else "Tap to start open timer"
                                CardioMode.GOAL -> if (isZh) "目标 $selectedGoalMin 分钟 · 点此开始" else "Goal $selectedGoalMin min · Tap to start"
                                CardioMode.INTERVALS -> {
                                    val totalMin = ((intervalWorkSec + intervalRestSec) * intervalRounds / 60.0).roundToInt()
                                    if (isZh) "间歇 $intervalRounds 轮 · 约 $totalMin 分钟" else "$intervalRounds rounds · ~$totalMin min"
                                }
                            },
                            color = cs.onPrimaryContainer.copy(alpha = 0.8f),
                            fontSize = 13.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(cs.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            sportIcon(lastUsedSport),
                            contentDescription = null,
                            tint = cs.onPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            // 其余项目两列网格
            others.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { sport ->
                        GlassCard(
                            modifier = Modifier.weight(1f),
                            cornerRadius = 22.dp,
                            padding = 16.dp,
                            onClick = { onPickSport(sport) }
                        ) {
                            Icon(
                                sportIcon(sport),
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = sport.title(isZh),
                                color = cs.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        // 底部固定：手动记一条（直接填分钟）
        GlassDivider()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            TextButton(
                onClick = {
                    Haptics.tap(view)
                    onOpenManual()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(
                    text = if (isZh) "手动记一条（直接填分钟）" else "Log Manually (Enter Minutes)",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun IntervalStepperRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(label, color = cs.onSurfaceVariant, fontSize = 12.sp)
            Text(
                text = valueText,
                color = cs.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalIconButton(onClick = onMinus, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Remove, contentDescription = null)
            }
            FilledTonalIconButton(onClick = onPlus, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = null)
            }
        }
    }
}

@Composable
private fun CardioLiveTimerContent(
    session: CardioSessionState,
    staticElapsedSec: Int?,
    onTogglePause: () -> Unit,
    onTapEnd: () -> Unit,
    onMinimize: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    var tickSec by remember(session.sessionId, staticElapsedSec) {
        mutableIntStateOf(
            staticElapsedSec ?: CardioMath.activeElapsedSec(
                session,
                System.currentTimeMillis(),
                SystemClock.elapsedRealtime()
            )
        )
    }

    LaunchedEffect(session.sessionId, session.paused, staticElapsedSec) {
        if (staticElapsedSec != null) {
            tickSec = staticElapsedSec
            return@LaunchedEffect
        }
        while (true) {
            tickSec = CardioMath.activeElapsedSec(
                session,
                System.currentTimeMillis(),
                SystemClock.elapsedRealtime()
            )
            if (session.paused) break
            delay(250L)
        }
    }

    val progress = CardioMath.ringProgress(session, tickSec)
    val intervalStatus = if (session.mode == CardioMode.INTERVALS) {
        CardioMath.intervalStatus(session.interval, tickSec)
    } else null

    val statusText = when (session.mode) {
        CardioMode.FREE -> {
            val lap = CardioMath.lapNumber(tickSec)
            if (isZh) "自由计时 · 第 $lap 圈（每 5 分钟一圈）" else "Open · Lap $lap (5 min / lap)"
        }
        CardioMode.GOAL -> {
            val left = (session.goalMinutes * 60 - tickSec).coerceAtLeast(0)
            if (left == 0) {
                if (isZh) "已达成 ${session.goalMinutes} 分钟目标" else "${session.goalMinutes} min goal reached"
            } else {
                if (isZh) "还剩 ${CardioMath.formatClock(left)} · 目标 ${session.goalMinutes} 分钟"
                else "${CardioMath.formatClock(left)} left · Goal ${session.goalMinutes}m"
            }
        }
        CardioMode.INTERVALS -> {
            val st = intervalStatus!!
            when (st.phase) {
                CardioIntervalPhase.WORK -> if (isZh) "快 · 第 ${st.currentRound}/${st.totalRounds} 轮 · 还剩 ${CardioMath.formatClock(st.phaseRemainingSec)}"
                else "Fast · Round ${st.currentRound}/${st.totalRounds} · ${CardioMath.formatClock(st.phaseRemainingSec)}"
                CardioIntervalPhase.REST -> if (isZh) "慢 · 第 ${st.currentRound}/${st.totalRounds} 轮 · 还剩 ${CardioMath.formatClock(st.phaseRemainingSec)}"
                else "Slow · Round ${st.currentRound}/${st.totalRounds} · ${CardioMath.formatClock(st.phaseRemainingSec)}"
                CardioIntervalPhase.FINISHED -> if (isZh) "间歇全部完成 · 计时继续" else "All intervals done"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 顶栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onMinimize, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = if (isZh) "收起" else "Minimize")
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = session.sport.title(isZh),
                    color = cs.onBackground,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (session.paused) (if (isZh) "已暂停" else "Paused") else session.mode.label(isZh),
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.size(48.dp))
        }

        // 中间大目标圆环 + 大计时（严守规范 6.3：不显示距离、配速、心率、千卡）
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Box(
                modifier = Modifier.size(256.dp),
                contentAlignment = Alignment.Center
            ) {
                val trackColor = cs.surfaceContainerHigh
                val accentColor = cs.primary
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 14.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = accentColor,
                        startAngle = -90f,
                        sweepAngle = (progress * 360f).coerceAtLeast(2f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = CardioMath.formatClock(tickSec),
                        color = cs.onBackground,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Black,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (session.paused) (if (isZh) "已暂停" else "Paused")
                        else if (isZh) "运动时长" else "Elapsed",
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Text(
                text = statusText,
                color = cs.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }

        // 底部双按钮：暂停/继续 + 结束
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PixelTonalButton(
                text = if (session.paused) (if (isZh) "继续" else "Resume") else (if (isZh) "暂停" else "Pause"),
                icon = if (session.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                height = 54.dp,
                modifier = Modifier.weight(1f),
                onClick = {
                    Haptics.tap(view)
                    onTogglePause()
                }
            )
            AccentCapsuleButton(
                text = if (isZh) "结束" else "End",
                icon = Icons.Rounded.Stop,
                height = 54.dp,
                modifier = Modifier.weight(1f),
                onClick = {
                    Haptics.tap(view)
                    onTapEnd()
                }
            )
        }
    }
}

@Composable
private fun ManualCardioDialog(
    initialSport: CardioSportKind,
    onConfirm: (CardioSportKind, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val isZh = LocalIsChinese.current
    var sport by remember { mutableStateOf(initialSport) }
    var minText by remember { mutableStateOf("30") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isZh) "手动记一条有氧" else "Log Cardio Manually") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CardioSportKind.entries.forEach { item ->
                        PixelFilterChip(
                            text = item.title(isZh),
                            selected = item == sport,
                            onClick = { sport = item }
                        )
                    }
                }
                OutlinedTextField(
                    value = minText,
                    onValueChange = { s -> minText = s.filter { it.isDigit() }.take(3) },
                    label = { Text(if (isZh) "分钟数" else "Minutes") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val mins = minText.toIntOrNull() ?: 0
            Button(
                enabled = mins > 0,
                onClick = { onConfirm(sport, mins) }
            ) {
                Text(if (isZh) "保存" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isZh) "取消" else "Cancel")
            }
        }
    )
}

private fun sportIcon(sport: CardioSportKind): ImageVector = when (sport) {
    CardioSportKind.RUN -> Icons.Rounded.DirectionsRun
    CardioSportKind.WALK -> Icons.Rounded.DirectionsWalk
    CardioSportKind.CYCLE -> Icons.Rounded.DirectionsBike
    CardioSportKind.ELLIPTICAL -> Icons.Rounded.FitnessCenter
    CardioSportKind.ROW -> Icons.Rounded.Rowing
    CardioSportKind.JUMP_ROPE -> Icons.Rounded.Bolt
    CardioSportKind.STAIR -> Icons.Rounded.Stairs
    CardioSportKind.SWIM -> Icons.Rounded.Pool
}
