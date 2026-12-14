package com.kaigreen.xtraining.ui.me

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.AppSkin
import com.kaigreen.xtraining.data.AppearanceMode
import com.kaigreen.xtraining.data.HealthConnectionState
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.theme.*
import java.time.YearMonth
import java.util.Locale

/**
 * 「我」页：头像昵称、运动月历、单位（全局+单动作，体重固定 kg）、外观与主题色、
 * 训练周期、自动休息与周期提醒、Health Connect、导入/导出 iOS 兼容备份 JSON
 */
@Composable
fun MeScreen(
    state: UiState,
    onUpdateNickname: (String) -> Unit,
    onSetGlobalLb: (Boolean) -> Unit,
    onSetPerExerciseUnit: (Boolean) -> Unit,
    onSetAppearance: (AppearanceMode) -> Unit,
    onSetSkin: (AppSkin) -> Unit,
    onOpenCycleEditor: () -> Unit,
    onSetAutoRest: (Boolean) -> Unit,
    onSetReminder: (Boolean, Int, Int) -> Unit,
    onConnectHealth: () -> Unit,
    onExportBackupFile: () -> Unit,
    onImportBackupFile: () -> Unit,
    onPasteBackupJson: (String) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    var showNicknameDialog by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var currentMonth by remember { mutableStateOf(YearMonth.now()) }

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
            color = p.textPrimary,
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
                        .background(XtColors.HeroXGradient),
                    contentAlignment = Alignment.Center
                ) {
                    val initials = state.settings.nickname.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "X"
                    Text(
                        text = initials,
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = if (state.settings.nickname.isBlank()) FontStyle.Italic else FontStyle.Normal
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.settings.nickname.ifBlank { if (isZh) "点击设置昵称" else "Set Your Nickname" },
                        color = p.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (isZh) "${state.workouts.size} 次训练 · 连续 ${state.streakDays} 天"
                        else "${state.workouts.size} workouts · ${state.streakDays}-day streak",
                        color = p.textSecondary,
                        fontSize = 13.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Icon(Icons.Rounded.Edit, contentDescription = null, tint = p.textSecondary, modifier = Modifier.size(18.dp))
            }
        }

        // 2. 运动日历卡（周一为首日）
        WorkoutCalendarCard(
            workouts = state.workouts,
            month = currentMonth,
            customPartMap = state.settings.customPartMap,
            onPrevMonth = { currentMonth = currentMonth.minusMonths(1) },
            onNextMonth = {
                if (currentMonth < YearMonth.now()) currentMonth = currentMonth.plusMonths(1)
            }
        )

        // 3. 训练单位与身体体重说明
        GlassCard {
            Text(
                text = if (isZh) "重量单位" else "Weight Unit",
                color = p.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassPillButton(
                    text = "kg",
                    selected = !state.settings.globalLb,
                    onClick = { onSetGlobalLb(false) },
                    modifier = Modifier.weight(1f)
                )
                GlassPillButton(
                    text = "lb",
                    selected = state.settings.globalLb,
                    onClick = { onSetGlobalLb(true) },
                    modifier = Modifier.weight(1f)
                )
            }
            GlassDivider(modifier = Modifier.padding(vertical = 12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isZh) "每个动作单独选单位" else "Unit per Exercise",
                        color = p.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (isZh) "身体体重固定使用 kg，切磅只影响训练重量" else "Body weight stays in kg; lb only affects lifts",
                        color = p.textSecondary,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = state.settings.perExerciseUnit,
                    onCheckedChange = onSetPerExerciseUnit
                )
            }
        }

        // 4. 外观与 6 套主题配色
        GlassCard {
            Text(
                text = if (isZh) "外观与主题色" else "Appearance & Theme",
                color = p.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val modes = listOf(
                    AppearanceMode.SYSTEM to (if (isZh) "跟随系统" else "System"),
                    AppearanceMode.LIGHT to (if (isZh) "白天" else "Light"),
                    AppearanceMode.DARK to (if (isZh) "夜间" else "Dark")
                )
                modes.forEach { (m, label) ->
                    GlassPillButton(
                        text = label,
                        selected = state.settings.appearance == m,
                        onClick = { onSetAppearance(m) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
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
                        modifier = Modifier.clickable { onSetSkin(skin) }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(dot)
                                .border(
                                    width = if (selected) 2.5.dp else 0.dp,
                                    color = if (selected) p.textPrimary else Color.Transparent,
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
                            color = if (selected) p.accent else p.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        // 5. 训练周期、自动休息与周期提醒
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
                    Text(if (isZh) "记完一组自动开始休息" else "Auto-Start Rest Timer", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(if (isZh) "仅力量组触发，通知栏实时倒计时" else "Strength sets only, with ongoing notification", color = p.textSecondary, fontSize = 12.sp)
                }
                Switch(checked = state.settings.autoRest, onCheckedChange = onSetAutoRest)
            }
            GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(if (isZh) "周期训练提醒" else "Cycle Workout Reminder", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    val timeTxt = String.format(Locale.US, "%02d:%02d", state.settings.reminderHour, state.settings.reminderMinute)
                    Text(
                        text = if (isZh) "每日 $timeTxt 提醒今日计划（休息日不打扰）" else "Daily at $timeTxt (skips rest days)",
                        color = p.textSecondary,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = state.settings.reminderEnabled,
                    onCheckedChange = { onSetReminder(it, state.settings.reminderHour, state.settings.reminderMinute) }
                )
            }
        }

        // 6. Health Connect 健康数据连接
        GlassCard(onClick = onConnectHealth) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Health Connect", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    val statusDesc = when (state.health.state) {
                        HealthConnectionState.CONNECTED -> {
                            val hrPart = state.health.restingHeartRateBpm?.let { " · RHR $it bpm" } ?: ""
                            if (isZh) "已连接（步数 / 睡眠 / 心率）$hrPart" else "Connected (Steps / Sleep / HR)$hrPart"
                        }
                        HealthConnectionState.NOT_GRANTED -> if (isZh) "未授权，点此连接" else "Not connected. Tap to grant"
                        HealthConnectionState.NOT_AVAILABLE -> if (isZh) "未连接（本机未安装 Health Connect）" else "Not installed on device"
                    }
                    Text(statusDesc, color = p.textSecondary, fontSize = 13.sp)
                }
                Text(
                    text = if (state.health.state == HealthConnectionState.CONNECTED) (if (isZh) "已连接" else "On")
                    else (if (isZh) "未连接" else "Connect"),
                    color = if (state.health.state == HealthConnectionState.CONNECTED) p.trendUp else p.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // 7. iOS 兼容备份导入导出
        GlassCard {
            Text(
                text = if (isZh) "备份与恢复（与 iOS 版互通）" else "Backup & Restore (iOS Compatible)",
                color = p.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isZh) "支持直接导入 iPhone 版 XTraining 导出的 JSON 备份文件，按 ID 去重不覆盖已有记录"
                else "Import JSON backups exported from iOS XTraining directly without overwriting existing entries",
                color = p.textSecondary,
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
        }
    }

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
                TextButton(onClick = {
                    onUpdateNickname(name)
                    showNicknameDialog = false
                }) { Text(if (isZh) "保存" else "Save") }
            },
            dismissButton = { TextButton(onClick = { showNicknameDialog = false }) { Text(if (isZh) "取消" else "Cancel") } }
        )
    }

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
                TextButton(onClick = {
                    if (jsonText.isNotBlank()) onPasteBackupJson(jsonText)
                    showPasteDialog = false
                }) { Text(if (isZh) "导入" else "Import") }
            },
            dismissButton = { TextButton(onClick = { showPasteDialog = false }) { Text(if (isZh) "取消" else "Cancel") } }
        )
    }
}

@Composable
private fun WorkoutCalendarCard(
    workouts: List<Workout>,
    month: YearMonth,
    customPartMap: Map<String, String>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val prefix = String.format(Locale.US, "%04d-%02d", month.year, month.monthValue)
    val monthWorkouts = remember(workouts, prefix) {
        workouts.filter { it.date.startsWith(prefix) && it.exercises.isNotEmpty() }
    }
    val trainedDays = remember(monthWorkouts) {
        monthWorkouts.mapNotNull { Day.parse(it.date)?.dayOfMonth }.toSet()
    }
    val totalSets = monthWorkouts.sumOf { it.setCount(customPartMap) }
    val todayDate = remember { java.time.LocalDate.now() }
    val canNext = month < YearMonth.now()

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "${month.year} 年 ${month.monthValue} 月" else "${month.month.name.take(3)} ${month.year}",
                color = p.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = p.textPrimary, modifier = Modifier.size(24.dp).clickable(onClick = onPrevMonth))
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = if (canNext) p.textPrimary else p.textTertiary,
                    modifier = Modifier.size(24.dp).clickable(enabled = canNext, onClick = onNextMonth)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // 星期头（周一到周日）
        val weekHeaders = if (isZh) listOf("一", "二", "三", "四", "五", "六", "日") else listOf("M", "T", "W", "T", "F", "S", "S")
        Row(modifier = Modifier.fillMaxWidth()) {
            weekHeaders.forEach { d ->
                Text(
                    text = d,
                    color = p.textSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))

        val firstDayOffset = month.atDay(1).dayOfWeek.value - 1 // Monday = 0
        val daysInMonth = month.lengthOfMonth()
        val cells = List(firstDayOffset) { 0 } + (1..daysInMonth).toList()
        cells.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                for (i in 0 until 7) {
                    val dayNum = week.getOrNull(i) ?: 0
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (dayNum > 0) {
                            val cellDate = month.atDay(dayNum)
                            val isToday = cellDate == todayDate
                            val isTrained = dayNum in trainedDays
                            val isFuture = cellDate.isAfter(todayDate)
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (isTrained) p.accent else Color.Transparent)
                                    .border(
                                        width = if (isToday) 1.5.dp else 0.dp,
                                        color = if (isToday) p.accent else Color.Transparent,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$dayNum",
                                    color = when {
                                        isTrained -> Color.White
                                        isFuture -> p.textTertiary
                                        else -> p.textPrimary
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
    val p = LocalXtPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = p.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
        Text(label, color = p.textSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun SettingNavRow(title: String, value: String, onClick: () -> Unit) {
    val p = LocalXtPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (value.isNotEmpty()) {
                Text(value, color = p.textSecondary, fontSize = 14.sp)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = p.textTertiary, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CycleEditorModal(
    cycle: Cycle,
    onDismiss: () -> Unit,
    onSave: (Cycle) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    var enabled by remember { mutableStateOf(cycle.on) }
    var steps by remember { mutableStateOf(cycle.steps.ifEmpty { Cycle.defaultSteps }) }
    var todayIdx by remember { mutableIntStateOf(cycle.index().coerceIn(0, (steps.size - 1).coerceAtLeast(0))) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = p.card) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                Text(if (isZh) "分化周期设置" else "Training Cycle", color = p.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }

            // 4 套预设模板
            Text(if (isZh) "快捷模板" else "Templates", color = p.textSecondary, fontSize = 13.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Cycle.presets.forEach { preset ->
                    GlassPillButton(
                        text = if (isZh) preset.zhName else preset.enName.split(" ").first(),
                        onClick = {
                            enabled = true
                            steps = preset.steps
                            todayIdx = 0
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 每天分化配置
            steps.forEachIndexed { idx, dayParts ->
                val isTodayStep = idx == todayIdx
                GlassCard(
                    cornerRadius = 18.dp,
                    padding = 12.dp,
                    surfaceColor = if (isTodayStep) p.accent.copy(alpha = 0.12f) else p.inputBg
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = (if (isZh) "第 ${idx + 1} 天 · " else "Day ${idx + 1} · ") + Cycle.stepName(dayParts, isZh),
                            color = if (isTodayStep) p.accent else p.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (isTodayStep) (if (isZh) "今天" else "Today") else (if (isZh) "设为今天" else "Set Today"),
                                color = p.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { todayIdx = idx }
                            )
                            if (steps.size > 1) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = null,
                                    tint = p.textTertiary,
                                    modifier = Modifier.size(16.dp).clickable {
                                        val next = steps.filterIndexed { i, _ -> i != idx }
                                        steps = next
                                        todayIdx = todayIdx.coerceAtMost(next.lastIndex)
                                    }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Parts.all.take(4).forEach { part ->
                            GlassPillButton(
                                text = DataVocab.partLabel(part, isZh),
                                selected = part in dayParts,
                                onClick = {
                                    val updated = dayParts.toMutableList()
                                    if (part in updated) updated.remove(part) else updated.add(part)
                                    steps = steps.toMutableList().also { it[idx] = Parts.sortParts(updated) }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Parts.all.drop(4).forEach { part ->
                            GlassPillButton(
                                text = DataVocab.partLabel(part, isZh),
                                selected = part in dayParts,
                                onClick = {
                                    val updated = dayParts.toMutableList()
                                    if (part in updated) updated.remove(part) else updated.add(part)
                                    steps = steps.toMutableList().also { it[idx] = Parts.sortParts(updated) }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassPillButton(
                    text = if (isZh) "+ 加一天" else "+ Add Day",
                    onClick = { steps = steps + listOf(emptyList()) },
                    modifier = Modifier.weight(1f)
                )
                AccentCapsuleButton(
                    text = if (isZh) "保存周期" else "Save Cycle",
                    height = 44.dp,
                    onClick = {
                        onSave(Cycle(on = enabled, steps = steps, start = Cycle.startFor(todayIdx)))
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
