package com.kaigreen.xtraining.ui.me

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.AutoRest
import com.kaigreen.xtraining.data.AppSkin
import com.kaigreen.xtraining.data.AppearanceMode
import com.kaigreen.xtraining.data.HealthConnectionState
import com.kaigreen.xtraining.data.RestVoiceMode
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.ClearDataUndoSnapshot
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.globe.PixelLifterView
import com.kaigreen.xtraining.ui.globe.shareOptionSummary
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.util.Locale

/**
 * 「我」页（v1.1 Pixel M3）：
 * - 头像昵称
 * - C2 最近训练（最近 3 次，点开在 B2 底部面板编辑）
 * - C2 可点击运动日历（点击有训练的日期打开编辑；同日多条先弹选择列表）
 * - 重量单位（Pixel SegmentedButton + 单动作开关，身体体重固定 kg）
 * - 外观与 6 套主题种子色
 * - 训练周期、自动休息 + C6 默认休息时长（1分/1分30/2分/3分/5分）、周期提醒
 * - 国行「健康数据」卡（Health Connect / 手机计步+手动记录 / 允许读步数）+ 静息心率手动输入（30-200）+ 小米/红米设置说明
 * - iOS 兼容备份与恢复 + C9 清空数据（先提示导出备份 + 关面板前可一键撤销恢复）
 */
@Composable
fun MeScreen(
    state: UiState,
    onUpdateNickname: (String) -> Unit,
    onEditWorkout: (Workout) -> Unit,
    onSetGlobalLb: (Boolean) -> Unit,
    onSetPerExerciseUnit: (Boolean) -> Unit,
    onSetAppearance: (AppearanceMode) -> Unit,
    onSetSkin: (AppSkin) -> Unit,
    onOpenCycleEditor: () -> Unit,
    onSetAutoRest: (Boolean) -> Unit,
    onSetRestPreset: (Int) -> Unit,
    onSetRestVibrate: (Boolean) -> Unit = {},
    onSetRestVoiceMode: (RestVoiceMode) -> Unit = {},
    onSetReminder: (Boolean, Int, Int) -> Unit,
    onTapHealthData: () -> Unit,
    onSaveManualRhr: (Int) -> Unit,
    onOpenXiaomiGuide: () -> Unit,
    onExportBackupFile: () -> Unit,
    onImportBackupFile: () -> Unit,
    onPasteBackupJson: (String) -> Unit,
    onClearData: (Boolean, Boolean, Boolean, (ClearDataUndoSnapshot) -> Unit) -> Unit,
    onRestoreClearedData: (ClearDataUndoSnapshot) -> Unit,
    onOpenLifterPicker: () -> Unit = {},
    onOpenTrainingShare: () -> Unit = {},
    onOpenBlockedUsers: () -> Unit = {},
    onOpenCommunityGuidelines: () -> Unit = {},
    onDeleteGlobeData: suspend () -> Boolean = { false },
    onShowToast: (String) -> Unit = {}
) {
    val p = LocalXtPalette.current
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var showNicknameDialog by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var showRhrDialog by remember { mutableStateOf(false) }
    var showClearDataSheet by remember { mutableStateOf(false) }
    var showDeleteGlobeConfirm by remember { mutableStateOf(false) }
    var deletingGlobe by remember { mutableStateOf(false) }
    var dayPickerWorkouts by remember { mutableStateOf<Pair<String, List<Workout>>?>(null) }
    var currentMonth by remember { mutableStateOf(YearMonth.now()) }

    val recent3Workouts = remember(state.workouts) {
        state.workouts
            .filter { it.exercises.isNotEmpty() }
            .sortedWith(compareByDescending<Workout> { it.date }.thenByDescending { it.createdAt })
            .take(3)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = if (isZh) "我" else "Me",
            color = cs.onBackground,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold
        )

        // 1. 头像与昵称卡
        GlassCard(onClick = { showNicknameDialog = true }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(cs.primary),
                    contentAlignment = Alignment.Center
                ) {
                    val initials = state.settings.nickname.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "X"
                    Text(
                        text = initials,
                        color = cs.onPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = if (state.settings.nickname.isBlank()) FontStyle.Italic else FontStyle.Normal
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.settings.nickname.ifBlank { if (isZh) "点击设置昵称" else "Set Your Nickname" },
                        color = cs.onSurface,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (isZh) "${state.workouts.size} 次训练 · 连续 ${state.streakDays} 天"
                        else "${state.workouts.size} workouts · ${state.streakDays}-day streak",
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Icon(Icons.Rounded.Edit, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }

        // 2. C2 最近训练（最近 3 次，点开直接编辑）
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "最近训练" else "Recent Workouts",
                    color = cs.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                if (recent3Workouts.isNotEmpty()) {
                    Text(
                        text = if (isZh) "点击可修改" else "Tap to edit",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (recent3Workouts.isEmpty()) {
                Text(
                    text = if (isZh) "还没有训练记录，去首页开始第一次训练吧" else "No workouts yet. Start your first session from Home.",
                    color = cs.onSurfaceVariant,
                    fontSize = 14.sp
                )
            } else {
                recent3Workouts.forEachIndexed { idx, w ->
                    if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
                    val partsLabel = w.parts.ifEmpty {
                        w.exercises.mapNotNull { Parts.of(it.name, state.settings.customPartMap) }.distinct()
                    }.joinToString(" · ") { DataVocab.partLabel(it, isZh) }
                        .ifBlank { if (isZh) "综合训练" else "Workout" }
                    val setsCount = AutoRest.doneSetCount(w, state.settings.customPartMap)
                    val volDisp = WU.displayVolume(AutoRest.doneVolumeKg(w, state.settings.customPartMap, state.settings.timedMap), state.settings.globalLb)
                    val volUnit = if (state.settings.globalLb) "lb" else "kg"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                Haptics.tap(view)
                                onEditWorkout(w)
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = partsLabel,
                                color = cs.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            val detail = if (setsCount > 0) {
                                if (isZh) "${Day.shortLabel(w.date, true)} · $setsCount 组 · ${WU.fmtNum(volDisp)} $volUnit"
                                else "${Day.shortLabel(w.date, false)} · $setsCount sets · ${WU.fmtNum(volDisp)} $volUnit"
                            } else {
                                val min = w.cardioMin(state.settings.customPartMap)
                                if (isZh) "${Day.shortLabel(w.date, true)} · 有氧 ${WU.fmtNum(min)} 分钟"
                                else "${Day.shortLabel(w.date, false)} · Cardio ${WU.fmtNum(min)} min"
                            }
                            Text(
                                text = detail,
                                color = cs.onSurfaceVariant,
                                fontSize = 13.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 3. C2 可点击运动日历（周一为首日）
        WorkoutCalendarCard(
            workouts = state.workouts,
            month = currentMonth,
            customPartMap = state.settings.customPartMap,
            onPrevMonth = {
                Haptics.tap(view)
                currentMonth = currentMonth.minusMonths(1)
            },
            onNextMonth = {
                if (currentMonth < YearMonth.now()) {
                    Haptics.tap(view)
                    currentMonth = currentMonth.plusMonths(1)
                }
            },
            onSelectDay = { isoDay, dayWorkouts ->
                Haptics.tap(view)
                if (dayWorkouts.size == 1) {
                    onEditWorkout(dayWorkouts.first())
                } else if (dayWorkouts.size > 1) {
                    dayPickerWorkouts = isoDay to dayWorkouts
                }
            }
        )

        // 4. 训练单位与身体体重说明
        GlassCard {
            Text(
                text = if (isZh) "重量单位" else "Weight Unit",
                color = cs.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            PixelSegmentedRow(
                options = listOf("kg", "lb"),
                selectedIndex = if (state.settings.globalLb) 1 else 0,
                onSelect = { idx -> onSetGlobalLb(idx == 1) }
            )
            GlassDivider(modifier = Modifier.padding(vertical = 12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isZh) "每个动作单独选单位" else "Unit per Exercise",
                        color = cs.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (isZh) "身体体重固定使用 kg，切磅只影响训练重量" else "Body weight stays in kg; lb only affects lifts",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = state.settings.perExerciseUnit,
                    onCheckedChange = {
                        Haptics.tap(view)
                        onSetPerExerciseUnit(it)
                    }
                )
            }
        }

        // 5. 外观与 6 套种子主题色
        GlassCard {
            Text(
                text = if (isZh) "外观与主题色" else "Appearance & Theme",
                color = cs.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            val modes = listOf(AppearanceMode.SYSTEM, AppearanceMode.LIGHT, AppearanceMode.DARK)
            PixelSegmentedRow(
                options = if (isZh) listOf("跟随系统", "白天", "夜间") else listOf("System", "Light", "Dark"),
                selectedIndex = modes.indexOf(state.settings.appearance).coerceAtLeast(0),
                onSelect = { idx -> onSetAppearance(modes[idx]) }
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AppSkin.entries.forEach { skin ->
                    val selected = state.settings.skin == skin
                    val dot = XtColors.accentFor(skin)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            Haptics.tap(view)
                            onSetSkin(skin)
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(dot)
                                .border(
                                    width = if (selected) 2.5.dp else 0.dp,
                                    color = if (selected) cs.onSurface else Color.Transparent,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isZh) skin.zhName else skin.enName,
                            color = if (selected) cs.primary else cs.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        // 6. 训练周期、自动休息 + C6 默认休息时长（60/90/120/180/300 秒）、周期提醒
        GlassCard {
            SettingNavRow(
                title = if (isZh) "训练周期" else "Training Cycle",
                value = if (state.settings.cycle.on) {
                    if (isZh) "${state.settings.cycle.steps.size} 天循环" else "${state.settings.cycle.steps.size}-day split"
                } else {
                    if (isZh) "未开启" else "Off"
                },
                onClick = onOpenCycleEditor
            )
            GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(if (isZh) "记完一组自动开始休息" else "Auto-Start Rest Timer", color = cs.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(if (isZh) "仅力量组触发，通知栏实时倒计时" else "Strength sets only, with ongoing notification", color = cs.onSurfaceVariant, fontSize = 12.sp)
                }
                Switch(
                    checked = state.settings.autoRest,
                    onCheckedChange = {
                        Haptics.tap(view)
                        onSetAutoRest(it)
                    }
                )
            }

            // C6 默认休息时长（1分 / 1分30 / 2分 / 3分 / 5分）
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (isZh) "默认休息时长" else "Default Rest Duration",
                color = cs.onSurfaceVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(6.dp))
            val restOptions = listOf(
                60 to (if (isZh) "1分" else "1m"),
                90 to (if (isZh) "1分30" else "1:30"),
                120 to (if (isZh) "2分" else "2m"),
                180 to (if (isZh) "3分" else "3m"),
                300 to (if (isZh) "5分" else "5m")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                restOptions.forEach { (sec, label) ->
                    PixelFilterChip(
                        text = label,
                        selected = state.settings.restPresetSec == sec,
                        onClick = { onSetRestPreset(sec) }
                    )
                }
            }

            GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isZh) "休息结束震动" else "Rest-End Vibration",
                        color = cs.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (isZh) "最后 3 秒每秒轻震，到点连震三下" else "Light taps in last 3s, triple buzz at 0",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = state.settings.restVibrate,
                    onCheckedChange = {
                        Haptics.tap(view)
                        onSetRestVibrate(it)
                    }
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = if (isZh) "语音播报" else "Voice Announcement",
                color = cs.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (isZh) "最后 3 秒提示音，到点读出下一组动作和重量" else "Beep for last 3s, announce next set when done",
                color = cs.onSurfaceVariant,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(6.dp))
            PixelSegmentedRow(
                options = listOf(
                    if (isZh) "关" else "Off",
                    if (isZh) "仅耳机" else "Headphones",
                    if (isZh) "总是" else "Always"
                ),
                selectedIndex = when (state.settings.restVoiceMode) {
                    RestVoiceMode.OFF -> 0
                    RestVoiceMode.HEADPHONES -> 1
                    RestVoiceMode.ALWAYS -> 2
                },
                onSelect = { idx ->
                    val mode = when (idx) {
                        0 -> RestVoiceMode.OFF
                        1 -> RestVoiceMode.HEADPHONES
                        else -> RestVoiceMode.ALWAYS
                    }
                    onSetRestVoiceMode(mode)
                }
            )

            GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(if (isZh) "周期训练提醒" else "Cycle Workout Reminder", color = cs.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    val timeTxt = String.format(Locale.US, "%02d:%02d", state.settings.reminderHour, state.settings.reminderMinute)
                    Text(
                        text = if (isZh) "每日 $timeTxt 提醒今日计划（休息日不打扰）" else "Daily at $timeTxt (skips rest days)",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = state.settings.reminderEnabled,
                    onCheckedChange = {
                        Haptics.tap(view)
                        onSetReminder(it, state.settings.reminderHour, state.settings.reminderMinute)
                    }
                )
            }
        }

        // 7. 国行「健康数据」卡 + 静息心率手动输入 + 小米/红米设置说明
        GlassCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        Haptics.tap(view)
                        onTapHealthData()
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isZh) "健康数据" else "Health Data",
                        color = cs.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    val statusDesc = when {
                        state.health.state == HealthConnectionState.CONNECTED ->
                            if (isZh) "已连接 Health Connect" else "Health Connect Connected"
                        state.health.state == HealthConnectionState.PHONE_SENSOR ->
                            if (isZh) "手机计步 + 手动记录" else "Phone Steps + Manual"
                        !state.health.stepSensorSupported ->
                            if (isZh) "本机不支持计步 · 可手动记录睡眠与心率" else "No step sensor · Manual sleep & RHR"
                        else ->
                            if (isZh) "点此允许读取步数" else "Tap to allow step reading"
                    }
                    Text(statusDesc, color = cs.onSurfaceVariant, fontSize = 13.sp)
                }
                val isActive = state.health.state == HealthConnectionState.CONNECTED ||
                    state.health.state == HealthConnectionState.PHONE_SENSOR
                val badgeText = when {
                    isActive -> if (isZh) "使用中" else "Active"
                    !state.health.stepSensorSupported -> if (isZh) "手动" else "Manual"
                    else -> if (isZh) "去开启" else "Enable"
                }
                val badgeColor = if (isActive) p.trendUp else cs.primary
                Text(
                    text = badgeText,
                    color = badgeColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeColor.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            GlassDivider(modifier = Modifier.padding(vertical = 10.dp))

            // 静息心率手动输入行（30-200 bpm）
            SettingNavRow(
                title = if (isZh) "静息心率" else "Resting Heart Rate",
                value = state.health.restingHeartRateBpm?.let { "$it bpm" }
                    ?: (if (isZh) "点此记录" else "Tap to log"),
                onClick = {
                    Haptics.tap(view)
                    showRhrDialog = true
                }
            )

            GlassDivider(modifier = Modifier.padding(vertical = 10.dp))

            // 小米/红米手机后台步数提示（随时可再看）
            SettingNavRow(
                title = if (isZh) "小米/红米步数设置说明" else "Xiaomi / Redmi Step Guide",
                value = "",
                onClick = {
                    Haptics.tap(view)
                    onOpenXiaomiGuide()
                }
            )
        }

        // 8. 打卡地球：我的打卡小人 + 训练公开档位
        GlassCard {
            Text(
                text = if (isZh) "打卡地球" else "Gym Globe",
                color = cs.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        Haptics.tap(view)
                        onOpenLifterPicker()
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "我的打卡小人" else "My Avatar",
                    color = cs.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PixelLifterView(
                        kind = LiftKind.WAVE,
                        char = state.gymState.lifterChar,
                        timeSec = 0.0,
                        size = 26.dp,
                        reduceMotion = true
                    )
                    Text(
                        text = state.gymState.lifterChar.displayName(isZh),
                        color = cs.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
            GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
            SettingNavRow(
                title = if (isZh) "训练公开档位" else "Workout Sharing",
                value = shareOptionSummary(state.gymState.isPublic, state.gymState.shareLevel, isZh),
                onClick = {
                    Haptics.tap(view)
                    onOpenTrainingShare()
                }
            )
        }

        // 9. 隐私与安全（对齐 iOS UGCSafety）
        GlassCard {
            Text(
                text = if (isZh) "隐私与安全" else "Privacy & Safety",
                color = cs.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            SettingNavRow(
                title = if (isZh) "已屏蔽的人" else "Blocked Users",
                value = if (state.gymState.blockedUids.isNotEmpty()) state.gymState.blockedUids.size.toString() else "",
                onClick = {
                    Haptics.tap(view)
                    onOpenBlockedUsers()
                }
            )
            GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
            SettingNavRow(
                title = if (isZh) "社区规则" else "Community Guidelines",
                value = "",
                onClick = {
                    Haptics.tap(view)
                    onOpenCommunityGuidelines()
                }
            )
            GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !deletingGlobe) {
                        Haptics.warning(view)
                        showDeleteGlobeConfirm = true
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (deletingGlobe) {
                        if (isZh) "正在删除打卡地球数据..." else "Deleting Gym Globe data..."
                    } else {
                        if (isZh) "删除我在打卡地球上的数据" else "Delete My Gym Globe Data"
                    },
                    color = cs.error,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = cs.error.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
            }
        }

        // 10. iOS 兼容备份导入导出 + C9 清空数据
        GlassCard {
            Text(
                text = if (isZh) "备份与恢复（与 iOS 版互通）" else "Backup & Restore (iOS Compatible)",
                color = cs.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isZh) "支持直接导入 iPhone 版 XTraining 导出的 JSON 备份文件，按 ID 去重不覆盖已有记录"
                else "Import JSON backups exported from iOS XTraining directly without overwriting existing entries",
                color = cs.onSurfaceVariant,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(12.dp))
            SettingNavRow(
                title = if (isZh) "导出备份 JSON" else "Export Backup JSON",
                value = "${state.workouts.size} / ${state.weights.size}",
                onClick = onExportBackupFile
            )
            GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
            SettingNavRow(
                title = if (isZh) "从文件导入备份" else "Import from File",
                value = "JSON",
                onClick = onImportBackupFile
            )
            GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
            SettingNavRow(
                title = if (isZh) "粘贴备份 JSON 内容" else "Paste Backup JSON",
                value = "",
                onClick = { showPasteDialog = true }
            )
            GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
            // C9 清空数据入口
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        Haptics.tap(view)
                        showClearDataSheet = true
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "清空数据" else "Clear Data",
                    color = cs.error,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = cs.error.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
            }
        }
    }

    // 昵称弹窗
    if (showNicknameDialog) {
        var name by remember { mutableStateOf(state.settings.nickname) }
        AlertDialog(
            onDismissRequest = { showNicknameDialog = false },
            title = { Text(if (isZh) "修改昵称" else "Edit Nickname") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(16) },
                    singleLine = true,
                    placeholder = { Text(if (isZh) "最多 16 字" else "Up to 16 chars") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    Haptics.success(view)
                    onUpdateNickname(name)
                    showNicknameDialog = false
                }) { Text(if (isZh) "保存" else "Save") }
            },
            dismissButton = { TextButton(onClick = { showNicknameDialog = false }) { Text(if (isZh) "取消" else "Cancel") } }
        )
    }

    // 静息心率手动输入弹窗（30-200 范围校验）
    if (showRhrDialog) {
        var bpmText by remember { mutableStateOf(state.health.restingHeartRateBpm?.toString() ?: "") }
        val parsed = bpmText.trim().toIntOrNull()
        val isInvalid = bpmText.isNotEmpty() && (parsed == null || parsed !in 30..200)
        AlertDialog(
            onDismissRequest = { showRhrDialog = false },
            title = { Text(if (isZh) "记录静息心率" else "Log Resting Heart Rate") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isZh) "请输入早起或安静状态下的心率（30–200 bpm），用于评估恢复状态。"
                        else "Enter resting heart rate (30–200 bpm) to track recovery.",
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = bpmText,
                        onValueChange = { bpmText = it.filter { ch -> ch.isDigit() }.take(3) },
                        singleLine = true,
                        isError = isInvalid,
                        label = { Text("bpm") },
                        placeholder = { Text("58") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        supportingText = if (isInvalid) {
                            { Text(if (isZh) "请输入 30 到 200 之间的整数" else "Enter an integer between 30 and 200") }
                        } else null
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = parsed != null && parsed in 30..200,
                    onClick = {
                        if (parsed != null && parsed in 30..200) {
                            Haptics.success(view)
                            onSaveManualRhr(parsed)
                            showRhrDialog = false
                        }
                    }
                ) { Text(if (isZh) "保存" else "Save") }
            },
            dismissButton = { TextButton(onClick = { showRhrDialog = false }) { Text(if (isZh) "取消" else "Cancel") } }
        )
    }

    // 同日多条训练选择器（C2 日历点选多条时弹出）
    dayPickerWorkouts?.let { (isoDay, list) ->
        AlertDialog(
            onDismissRequest = { dayPickerWorkouts = null },
            title = { Text(if (isZh) "${Day.shortLabel(isoDay, true)} 的训练记录" else "Workouts on ${Day.shortLabel(isoDay, false)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEach { w ->
                        val partsStr = w.parts.ifEmpty {
                            w.exercises.mapNotNull { Parts.of(it.name, state.settings.customPartMap) }.distinct()
                        }.joinToString(" · ") { DataVocab.partLabel(it, isZh) }
                            .ifBlank { if (isZh) "综合训练" else "Workout" }
                        val setsCount = AutoRest.doneSetCount(w, state.settings.customPartMap)
                        GlassCard(
                            cornerRadius = 16.dp,
                            padding = 12.dp,
                            surfaceColor = cs.surfaceContainerHigh,
                            onClick = {
                                dayPickerWorkouts = null
                                onEditWorkout(w)
                            }
                        ) {
                            Text(partsStr, color = cs.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (isZh) "$setsCount 组 · ${w.exercises.size} 个动作" else "$setsCount sets · ${w.exercises.size} exercises",
                                color = cs.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { dayPickerWorkouts = null }) { Text(if (isZh) "取消" else "Cancel") }
            }
        )
    }

    // 粘贴备份 JSON 弹窗
    if (showPasteDialog) {
        var jsonText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text(if (isZh) "粘贴备份 JSON" else "Paste Backup JSON") },
            text = {
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = { jsonText = it },
                    placeholder = { Text("{\"entries\":[...],\"weights\":[...]}") },
                    modifier = Modifier.fillMaxWidth().height(160.dp)
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (jsonText.isNotBlank()) onPasteBackupJson(jsonText)
                    showPasteDialog = false
                }) { Text(if (isZh) "导入" else "Import") }
            },
            dismissButton = { TextButton(onClick = { showPasteDialog = false }) { Text(if (isZh) "取消" else "Cancel") } }
        )
    }

    // 删除打卡地球服务器数据二次确认弹窗
    if (showDeleteGlobeConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteGlobeConfirm = false },
            title = { Text(if (isZh) "删除我在打卡地球上的数据？" else "Delete My Gym Globe Data?") },
            text = {
                Text(
                    if (isZh) "这会从打卡地球服务器删除你的昵称、小人形象、公开打卡和已上传照片（含审核中的照片），同时重置设备身份。你在本机的训练记录不受影响。"
                    else "This removes your nickname, avatar, check-ins, and uploaded photos (including pending ones) from Gym Globe servers and resets your device identity. Your local workout logs are not affected."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = Color.White),
                    onClick = {
                        showDeleteGlobeConfirm = false
                        scope.launch {
                            deletingGlobe = true
                            val ok = onDeleteGlobeData()
                            deletingGlobe = false
                            if (ok) {
                                Haptics.success(view)
                                onShowToast(if (isZh) "已删除你在打卡地球上的数据" else "Your Gym Globe data has been deleted")
                            } else {
                                onShowToast(if (isZh) "删除失败，请检查网络后重试" else "Deletion failed. Please try again.")
                            }
                        }
                    }
                ) { Text(if (isZh) "确认删除" else "Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteGlobeConfirm = false }) { Text(if (isZh) "取消" else "Cancel") }
            }
        )
    }

    // C9 清空数据底部面板（含导出备份提示 + 撤销恢复）
    if (showClearDataSheet) {
        ClearDataBottomSheet(
            workoutCount = state.workouts.size,
            weightCount = state.weights.size,
            onDismiss = { showClearDataSheet = false },
            onExportBackupFile = onExportBackupFile,
            onClearData = onClearData,
            onRestoreClearedData = onRestoreClearedData
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClearDataBottomSheet(
    workoutCount: Int,
    weightCount: Int,
    onDismiss: () -> Unit,
    onExportBackupFile: () -> Unit,
    onClearData: (Boolean, Boolean, Boolean, (ClearDataUndoSnapshot) -> Unit) -> Unit,
    onRestoreClearedData: (ClearDataUndoSnapshot) -> Unit,
    onOpenLifterPicker: () -> Unit = {},
    onOpenTrainingShare: () -> Unit = {},
    onOpenBlockedUsers: () -> Unit = {},
    onOpenCommunityGuidelines: () -> Unit = {},
    onDeleteGlobeData: suspend () -> Boolean = { false },
    onShowToast: (String) -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerLow
    ) {
        ClearDataSheetContent(
            workoutCount = workoutCount,
            weightCount = weightCount,
            onDismiss = onDismiss,
            onExportBackupFile = onExportBackupFile,
            onClearData = onClearData,
            onRestoreClearedData = onRestoreClearedData
        )
    }
}

@Composable
fun ClearDataSheetContent(
    workoutCount: Int,
    weightCount: Int,
    onDismiss: () -> Unit,
    onExportBackupFile: () -> Unit,
    onClearData: (Boolean, Boolean, Boolean, (ClearDataUndoSnapshot) -> Unit) -> Unit,
    onRestoreClearedData: (ClearDataUndoSnapshot) -> Unit,
    onOpenLifterPicker: () -> Unit = {},
    onOpenTrainingShare: () -> Unit = {},
    onOpenBlockedUsers: () -> Unit = {},
    onOpenCommunityGuidelines: () -> Unit = {},
    onDeleteGlobeData: suspend () -> Boolean = { false },
    onShowToast: (String) -> Unit = {}
) {
    val p = LocalXtPalette.current
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    var clearWorkouts by remember { mutableStateOf(true) }
    var clearWeights by remember { mutableStateOf(false) }
    var clearDays by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var undoSnapshot by remember { mutableStateOf<ClearDataUndoSnapshot?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "清空数据" else "Clear Data",
                color = cs.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onDismiss) {
                Text(if (undoSnapshot == null) (if (isZh) "取消" else "Cancel") else (if (isZh) "完成" else "Done"))
            }
        }

        if (undoSnapshot != null) {
            GlassCard(cornerRadius = 22.dp, padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = p.trendUp, modifier = Modifier.size(22.dp))
                    Text(
                        text = if (isZh) "已清空所选记录" else "Selected data cleared",
                        color = cs.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(12.dp))
                PixelTonalButton(
                    text = if (isZh) "撤销，恢复记录" else "Undo & Restore Records",
                    icon = Icons.Rounded.Undo,
                    height = 46.dp,
                    onClick = {
                        Haptics.success(view)
                        undoSnapshot?.let { onRestoreClearedData(it) }
                        undoSnapshot = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text(
                text = if (isZh) "关闭此面板后将无法撤销，请确认后再关闭。" else "You won't be able to undo after closing this sheet.",
                color = cs.onSurfaceVariant,
                fontSize = 12.sp
            )
        } else {
            // 勾选要清空的数据类型
            GlassCard(cornerRadius = 22.dp, padding = 12.dp) {
                ClearCheckboxRow(
                    label = if (isZh) "训练记录 ($workoutCount)" else "Workouts ($workoutCount)",
                    checked = clearWorkouts,
                    onToggle = { clearWorkouts = it }
                )
                GlassDivider(modifier = Modifier.padding(vertical = 4.dp))
                ClearCheckboxRow(
                    label = if (isZh) "体重 ($weightCount)" else "Body Weight ($weightCount)",
                    checked = clearWeights,
                    onToggle = { clearWeights = it }
                )
                GlassDivider(modifier = Modifier.padding(vertical = 4.dp))
                ClearCheckboxRow(
                    label = if (isZh) "打卡与休息日" else "Check-Ins & Rest Days",
                    checked = clearDays,
                    onToggle = { clearDays = it }
                )
            }

            // 导出备份提示
            GlassCard(cornerRadius = 22.dp, padding = 14.dp, surfaceColor = cs.secondaryContainer.copy(alpha = 0.55f)) {
                Text(
                    text = if (isZh) "建议先导出备份，清空后也可随时重新导入。"
                    else "Export a backup first (recommended). You can re-import anytime.",
                    color = cs.onSecondaryContainer,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(10.dp))
                PixelOutlinedButton(
                    text = if (isZh) "导出备份 JSON" else "Export Backup JSON",
                    icon = Icons.Rounded.FileUpload,
                    height = 42.dp,
                    onClick = {
                        Haptics.tap(view)
                        onExportBackupFile()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    Haptics.warning(view)
                    showConfirm = true
                },
                enabled = clearWorkouts || clearWeights || clearDays,
                colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(if (isZh) "清空所选数据" else "Clear Selected Data", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }

            Text(
                text = if (isZh) "清空后在关闭此面板前可点「撤销，恢复记录」；关闭后将无法撤销。"
                else "After clearing, you can undo before closing this sheet. Once closed, it cannot be undone.",
                color = cs.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text(if (isZh) "确认清空所选数据？" else "Clear Selected Data?") },
            text = {
                Text(
                    if (isZh) "所选数据将从本机移除（关闭清空面板前仍可撤销）。"
                    else "Selected records will be removed from this device (undoable until you close this sheet)."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                    onClick = {
                        showConfirm = false
                        Haptics.warning(view)
                        onClearData(clearWorkouts, clearWeights, clearDays) { snap ->
                            undoSnapshot = snap
                        }
                    }
                ) { Text(if (isZh) "确认清空" else "Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) { Text(if (isZh) "取消" else "Cancel") }
            }
        )
    }
}

@Composable
private fun ClearCheckboxRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = cs.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Checkbox(checked = checked, onCheckedChange = onToggle)
    }
}

@Composable
private fun WorkoutCalendarCard(
    workouts: List<Workout>,
    month: YearMonth,
    customPartMap: Map<String, String>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (String, List<Workout>) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val prefix = String.format(Locale.US, "%04d-%02d", month.year, month.monthValue)
    val monthWorkouts = remember(workouts, prefix) {
        workouts.filter { it.date.startsWith(prefix) && it.exercises.isNotEmpty() }
    }
    val workoutsByDay = remember(monthWorkouts) {
        monthWorkouts.groupBy { it.date }
    }
    val trainedDays = remember(monthWorkouts) {
        monthWorkouts.mapNotNull { Day.parse(it.date)?.dayOfMonth }.toSet()
    }
    val totalSets = monthWorkouts.sumOf { AutoRest.doneSetCount(it, customPartMap) }
    val todayDate = remember { java.time.LocalDate.now() }
    val canNext = month < YearMonth.now()

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (isZh) "${month.year} 年 ${month.monthValue} 月" else "${month.month.name.take(3)} ${month.year}",
                    color = cs.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isZh) "点击高亮日期可编辑当天训练" else "Tap highlighted days to edit",
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = cs.onSurface, modifier = Modifier.size(24.dp).clickable(onClick = onPrevMonth))
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = if (canNext) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(24.dp).clickable(enabled = canNext, onClick = onNextMonth)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        val weekHeaders = if (isZh) listOf("一", "二", "三", "四", "五", "六", "日") else listOf("M", "T", "W", "T", "F", "S", "S")
        Row(modifier = Modifier.fillMaxWidth()) {
            weekHeaders.forEach { d ->
                Text(
                    text = d,
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))

        val firstDayOffset = month.atDay(1).dayOfWeek.value - 1
        val daysInMonth = month.lengthOfMonth()
        val cells = List(firstDayOffset) { 0 } + (1..daysInMonth).toList()
        cells.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                for (i in 0 until 7) {
                    val dayNum = week.getOrNull(i) ?: 0
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (dayNum > 0) {
                            val cellDate = month.atDay(dayNum)
                            val isoDay = Day.format(cellDate)
                            val dayList = workoutsByDay[isoDay].orEmpty()
                            val isToday = cellDate == todayDate
                            val isTrained = dayNum in trainedDays
                            val isFuture = cellDate.isAfter(todayDate)
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (isTrained) cs.primary else Color.Transparent)
                                    .border(
                                        width = if (isToday) 1.5.dp else 0.dp,
                                        color = if (isToday) cs.primary else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .then(
                                        if (isTrained && dayList.isNotEmpty()) {
                                            Modifier.clickable { onSelectDay(isoDay, dayList) }
                                        } else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$dayNum",
                                    color = when {
                                        isTrained -> cs.onPrimary
                                        isFuture -> cs.onSurfaceVariant.copy(alpha = 0.45f)
                                        else -> cs.onSurface
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = if (isTrained || isToday) FontWeight.Bold else FontWeight.Normal,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }
                }
            }
        }

        GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            CalendarStat(trainedDays.size.toString(), if (isZh) "运动天数" else "Days")
            CalendarStat(monthWorkouts.size.toString(), if (isZh) "训练次数" else "Sessions")
            CalendarStat(totalSets.toString(), if (isZh) "力量组数" else "Sets")
        }
    }
}

@Composable
private fun CalendarStat(value: String, label: String) {
    val cs = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = cs.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
        Text(label, color = cs.onSurfaceVariant, fontSize = 12.sp)
    }
}

@Composable
private fun SettingNavRow(title: String, value: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = cs.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (value.isNotEmpty()) {
                Text(value, color = cs.onSurfaceVariant, fontSize = 14.sp, style = TextStyle(fontFeatureSettings = "tnum"))
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

data class CycleDayDraft(
    val id: String = java.util.UUID.randomUUID().toString(),
    val parts: List<String> = emptyList(),
    val plan: List<PrepEx> = emptyList()
)

/**
 * 训练计划编辑页纯函数（1:1 对齐 iOS CycleEditor.fit / build）：
 * - 按星期固定 7 天（下标 0 = 周一），按循环可变天数
 * - 补齐或截断模板数组，保证与 steps 长度完全对齐
 */
object CycleEditorLogic {
    fun fit(days: List<CycleDayDraft>, n: Int): List<CycleDayDraft> {
        val out = days.take(n).map { it.copy() }.toMutableList()
        while (out.size < n) out.add(CycleDayDraft())
        return out
    }

    fun fromCycle(cycle: Cycle): Pair<List<CycleDayDraft>, List<CycleDayDraft>> {
        val days = cycle.steps.indices.map { i ->
            CycleDayDraft(parts = cycle.steps[i], plan = cycle.plan(i))
        }
        val weekDays = fit(days, 7)
        val loopDays = if (cycle.isWeekly) fit(days, 7) else days.ifEmpty { listOf(CycleDayDraft()) }
        return weekDays to loopDays
    }

    fun build(
        base: Cycle,
        enabled: Boolean,
        weekly: Boolean,
        days: List<CycleDayDraft>,
        todayIndex: Int,
        today: String = Day.today
    ): Cycle {
        val ds = if (weekly) fit(days, 7) else days.ifEmpty { listOf(CycleDayDraft()) }
        val steps = ds.map { it.parts }
        val plans = ds.map { d -> d.plan.filter { it.name.trim().isNotEmpty() } }
        val safeToday = todayIndex.coerceIn(0, (ds.size - 1).coerceAtLeast(0))
        return base.copy(
            on = enabled,
            steps = steps,
            plans = plans,
            weekly = if (weekly) true else null,
            start = if (weekly) today else Cycle.startFor(safeToday, today)
        ).normalizePlans()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CycleEditorModal(
    cycle: Cycle,
    customPartMap: Map<String, String> = emptyMap(),
    onDismiss: () -> Unit,
    onSave: (Cycle) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    val initialPair = remember(cycle) { CycleEditorLogic.fromCycle(cycle) }
    var enabled by remember { mutableStateOf(cycle.on) }
    var weekly by remember { mutableStateOf(cycle.isWeekly) }
    // 两边状态独立保留，在「按星期 / 按循环」间来回切换时不丢另一边填好的内容
    var weekDays by remember { mutableStateOf(initialPair.first) }
    var loopDays by remember { mutableStateOf(initialPair.second) }
    var todayIdx by remember {
        mutableIntStateOf(
            if (cycle.start.isBlank()) 0
            else cycle.index().coerceIn(0, (initialPair.second.size - 1).coerceAtLeast(0))
        )
    }
    var expandedDayId by remember { mutableStateOf<String?>(null) }
    var addingExerciseForDayId by remember { mutableStateOf<String?>(null) }

    val currentDays = if (weekly) weekDays else loopDays
    val todayWeekday = remember { Cycle.weekdayIndex(Day.today) }

    fun updateCurrentDays(transform: (List<CycleDayDraft>) -> List<CycleDayDraft>) {
        if (weekly) {
            weekDays = transform(weekDays)
        } else {
            val next = transform(loopDays)
            loopDays = next
            todayIdx = todayIdx.coerceIn(0, (next.size - 1).coerceAtLeast(0))
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = cs.surfaceContainerLow) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "训练计划" else "Training Plan",
                    color = cs.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }

            // 顶部切换：按星期 / 按循环（切换不丢另一边已填内容）
            PixelSegmentedRow(
                options = if (isZh) listOf("按星期", "按循环") else listOf("Weekly", "Rotation"),
                selectedIndex = if (weekly) 0 else 1,
                onSelect = { idx ->
                    Haptics.tap(view)
                    weekly = (idx == 0)
                }
            )

            Text(if (isZh) "快速套用" else "Quick Start", color = cs.onSurfaceVariant, fontSize = 13.sp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Cycle.presets.forEach { preset ->
                    PixelTonalButton(
                        text = if (isZh) preset.zhName else preset.enName.split(" ").first(),
                        height = 36.dp,
                        onClick = {
                            Haptics.tap(view)
                            enabled = true
                            val built = preset.steps.map { CycleDayDraft(parts = it) }
                            if (weekly) {
                                weekDays = CycleEditorLogic.fit(built, 7)
                            } else {
                                loopDays = built
                                todayIdx = 0
                            }
                        }
                    )
                }
            }

            currentDays.forEachIndexed { idx, day ->
                val isTodayStep = if (weekly) idx == todayWeekday else idx == todayIdx
                val dayTitle = if (weekly) Cycle.weekdayName(idx, isZh)
                else if (isZh) "第 ${idx + 1} 天" else "Day ${idx + 1}"
                val effParts = remember(day.parts, day.plan, customPartMap) {
                    val seen = linkedSetOf<String>()
                    day.parts.forEach { seen.add(it) }
                    day.plan.forEach { ex -> Parts.of(ex.name, customPartMap)?.let { seen.add(it) } }
                    Parts.all.filter { it in seen }
                }
                val isExpanded = expandedDayId == day.id
                val totalSets = day.plan.filter { !it.isCardio(customPartMap) }.sumOf { it.setRows(customPartMap).size }

                GlassCard(
                    cornerRadius = 20.dp,
                    padding = 12.dp,
                    surfaceColor = if (isTodayStep) cs.primaryContainer.copy(alpha = 0.55f) else cs.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedDayId = if (isExpanded) null else day.id },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$dayTitle · ${Cycle.stepName(effParts, isZh)}",
                                color = if (isTodayStep) cs.primary else cs.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (day.plan.isNotEmpty()) {
                                Text(
                                    text = if (isZh) "${day.plan.size} 个动作 · $totalSets 组"
                                    else "${day.plan.size} exercises · $totalSets sets",
                                    color = cs.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!weekly) {
                                Text(
                                    text = if (isTodayStep) (if (isZh) "今天" else "Today") else (if (isZh) "设为今天" else "Set Today"),
                                    color = cs.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable {
                                        Haptics.tap(view)
                                        todayIdx = idx
                                    }
                                )
                            } else if (isTodayStep) {
                                Text(
                                    text = if (isZh) "今天" else "Today",
                                    color = cs.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (!weekly && currentDays.size > 1) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = if (isZh) "删除这一天" else "Delete Day",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp).clickable {
                                        updateCurrentDays { list -> list.filterNot { it.id == day.id } }
                                    }
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Parts.all.forEach { part ->
                            PixelFilterChip(
                                text = DataVocab.partLabel(part, isZh),
                                selected = part in day.parts,
                                onClick = {
                                    updateCurrentDays { list ->
                                        list.map { item ->
                                            if (item.id != day.id) item
                                            else {
                                                val updated = item.parts.toMutableList()
                                                if (part in updated) updated.remove(part) else updated.add(part)
                                                item.copy(parts = Parts.sortParts(updated))
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }

                    // 每天的动作模板（展开后可添加、改组数/目标次数、调顺序、删除）
                    if (isExpanded || day.plan.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        GlassDivider()
                        Spacer(Modifier.height(8.dp))
                        day.plan.forEachIndexed { exIdx, ex ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = DataVocab.exerciseDisplayName(ex.name, isZh),
                                        color = cs.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!isExpanded) {
                                        Text(
                                            text = Cycle.planDetail(ex, isZh, customPartMap),
                                            color = cs.onSurfaceVariant,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                if (isExpanded) {
                                    // 组数调整 (- / count / +)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = DeltaCalc.MINUS,
                                            color = cs.primary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(cs.surfaceContainerHigh)
                                                .clickable {
                                                    val nextSets = (ex.sets - 1).coerceAtLeast(1)
                                                    updateCurrentDays { list ->
                                                        list.map { d ->
                                                            if (d.id != day.id) d
                                                            else d.copy(plan = d.plan.mapIndexed { i, pEx ->
                                                                if (i == exIdx) pEx.copy(sets = nextSets, rows = null) else pEx
                                                            })
                                                        }
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                        Text(
                                            text = if (isZh) "${ex.sets}组" else "${ex.sets}s",
                                            color = cs.onSurface,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                        Text(
                                            text = "+",
                                            color = cs.primary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(cs.surfaceContainerHigh)
                                                .clickable {
                                                    val nextSets = (ex.sets + 1).coerceAtMost(20)
                                                    updateCurrentDays { list ->
                                                        list.map { d ->
                                                            if (d.id != day.id) d
                                                            else d.copy(plan = d.plan.mapIndexed { i, pEx ->
                                                                if (i == exIdx) pEx.copy(sets = nextSets, rows = null) else pEx
                                                            })
                                                        }
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }

                                    // 目标次数输入框（如 6-8 / 8-12）
                                    OutlinedTextField(
                                        value = ex.reps,
                                        onValueChange = { txt ->
                                            val clean = txt.take(8)
                                            updateCurrentDays { list ->
                                                list.map { d ->
                                                    if (d.id != day.id) d
                                                    else d.copy(plan = d.plan.mapIndexed { i, pEx ->
                                                        if (i == exIdx) pEx.copy(reps = clean) else pEx
                                                    })
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        textStyle = TextStyle(fontSize = 12.sp, color = cs.onSurface),
                                        modifier = Modifier.width(68.dp).height(44.dp)
                                    )

                                    // 上移 / 下移 / 删除
                                    if (exIdx > 0) {
                                        Icon(
                                            Icons.Rounded.KeyboardArrowUp,
                                            contentDescription = if (isZh) "上移" else "Move Up",
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp).clickable {
                                                updateCurrentDays { list ->
                                                    list.map { d ->
                                                        if (d.id != day.id) d
                                                        else d.copy(plan = d.plan.moveItem(exIdx, exIdx - 1))
                                                    }
                                                }
                                            }
                                        )
                                    }
                                    if (exIdx < day.plan.lastIndex) {
                                        Icon(
                                            Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = if (isZh) "下移" else "Move Down",
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp).clickable {
                                                updateCurrentDays { list ->
                                                    list.map { d ->
                                                        if (d.id != day.id) d
                                                        else d.copy(plan = d.plan.moveItem(exIdx, exIdx + 1))
                                                    }
                                                }
                                            }
                                        )
                                    }
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = if (isZh) "删除动作" else "Delete Exercise",
                                        tint = cs.error,
                                        modifier = Modifier.size(18.dp).clickable {
                                            updateCurrentDays { list ->
                                                list.map { d ->
                                                    if (d.id != day.id) d
                                                    else d.copy(plan = d.plan.filterIndexed { i, _ -> i != exIdx })
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        TextButton(
                            onClick = {
                                Haptics.tap(view)
                                expandedDayId = day.id
                                addingExerciseForDayId = day.id
                            }
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isZh) "添加动作模板" else "Add Exercise", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isZh) "点开可配动作模板和目标次数" else "Tap to add exercises & target reps",
                            color = cs.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.clickable { expandedDayId = day.id }
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!weekly) {
                    PixelTonalButton(
                        text = if (isZh) "+ 加一天" else "+ Add Day",
                        height = 46.dp,
                        onClick = {
                            Haptics.tap(view)
                            updateCurrentDays { it + CycleDayDraft() }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                AccentCapsuleButton(
                    text = if (isZh) "保存计划" else "Save Plan",
                    height = 46.dp,
                    onClick = {
                        Haptics.success(view)
                        val saved = CycleEditorLogic.build(
                            base = cycle,
                            enabled = enabled,
                            weekly = weekly,
                            days = currentDays,
                            todayIndex = todayIdx
                        )
                        onSave(saved)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // 为某天添加动作模板弹窗
    addingExerciseForDayId?.let { targetDayId ->
        val day = currentDays.firstOrNull { it.id == targetDayId }
        var exName by remember { mutableStateOf("") }
        var setsCount by remember { mutableStateOf("4") }
        var repsText by remember { mutableStateOf("8-12") }
        val suggestedNames = remember(day?.parts) {
            val ps = day?.parts.orEmpty()
            if (ps.isEmpty()) Parts.library.values.flatten().take(12)
            else ps.flatMap { Parts.library[it].orEmpty() }.distinct()
        }

        AlertDialog(
            onDismissRequest = { addingExerciseForDayId = null },
            title = { Text(if (isZh) "添加动作" else "Add Exercise") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = exName,
                        onValueChange = { exName = it.take(30) },
                        singleLine = true,
                        label = { Text(if (isZh) "动作名称" else "Exercise Name") },
                        placeholder = { Text(if (isZh) "例如：卧推 / 深蹲" else "e.g. Bench Press") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (suggestedNames.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            suggestedNames.forEach { sName ->
                                PixelFilterChip(
                                    text = DataVocab.exerciseDisplayName(sName, isZh),
                                    selected = exName == sName,
                                    onClick = {
                                        exName = sName
                                        repsText = com.kaigreen.xtraining.data.ProgressJudge.defaultRange(sName).text
                                    }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = setsCount,
                            onValueChange = { setsCount = it.filter { c -> c.isDigit() }.take(2) },
                            singleLine = true,
                            label = { Text(if (isZh) "组数" else "Sets") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = repsText,
                            onValueChange = { repsText = it.take(8) },
                            singleLine = true,
                            label = { Text(if (isZh) "目标次数" else "Target Reps") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                val trimmed = exName.trim()
                Button(
                    enabled = trimmed.isNotEmpty(),
                    onClick = {
                        val newEx = PrepEx(
                            name = trimmed,
                            sets = (setsCount.toIntOrNull() ?: 4).coerceIn(1, 20),
                            reps = repsText.trim().ifEmpty { "8-12" }
                        )
                        updateCurrentDays { list ->
                            list.map { d ->
                                if (d.id != targetDayId) d
                                else {
                                    val nextPlan = d.plan + newEx
                                    val nextParts = if (d.parts.isEmpty()) {
                                        Parts.of(trimmed, customPartMap)?.takeIf { it != "有氧" }?.let { listOf(it) } ?: d.parts
                                    } else d.parts
                                    d.copy(parts = nextParts, plan = nextPlan)
                                }
                            }
                        }
                        addingExerciseForDayId = null
                    }
                ) { Text(if (isZh) "添加" else "Add") }
            },
            dismissButton = {
                TextButton(onClick = { addingExerciseForDayId = null }) { Text(if (isZh) "取消" else "Cancel") }
            }
        )
    }
}
