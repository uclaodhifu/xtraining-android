package com.kaigreen.xtraining.ui.log

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.RestTimerState
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.theme.*
import java.util.UUID

/**
 * 训练本风格记录页（1:1 复刻 iOS EntryView.swift + 保留单组绿/红渐变行底色 + 组内暂停 10+5 + 自动休息）
 */
@Composable
fun LogScreen(
    state: UiState,
    onEnsureDraft: () -> Unit,
    onUpdateDraft: ((Workout) -> Workout) -> Unit,
    onSaveDraft: () -> Unit,
    onSetExerciseUnit: (String, Boolean) -> Unit,
    onTriggerAutoRest: (Exercise, Int, SetRow) -> Unit,
    onStartRest: (Int, String) -> Unit,
    onSelectRestPreset: (Int) -> Unit,
    onAdjustRest: (Int) -> Unit,
    onStopRest: () -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val focusManager = LocalFocusManager.current
    var showPicker by remember { mutableStateOf(false) }
    var detailExercise by remember { mutableStateOf<ExerciseInfo?>(null) }

    LaunchedEffect(state.activeDraft == null) {
        if (state.activeDraft == null) onEnsureDraft()
    }

    val draft = state.activeDraft ?: Workout(date = state.today)
    val customPartMap = state.settings.customPartMap

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(top = 12.dp, bottom = 186.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 顶部栏：日期与部位 + 完成胶囊按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (draft.parts.isEmpty()) {
                            Day.shortLabel(draft.date, isZh)
                        } else {
                            "${DataVocab.partsJoined(draft.parts, " + ", isZh)} · ${draft.setCount(customPartMap)} ${if (isZh) "组" else "sets"}"
                        },
                        color = p.textSecondary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = if (draft.date == state.today) (if (isZh) "今天" else "Today") else Day.shortLabel(draft.date, isZh),
                        color = p.textPrimary,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(p.card)
                        .border(0.75.dp, p.accent.copy(alpha = 0.5f), CircleShape)
                        .clickable {
                            focusManager.clearFocus()
                            onSaveDraft()
                        }
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = if (isZh) "完成" else "Done",
                        color = p.accent,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // 部位多选条（胸/肩/背/腿/手臂/腹肌/有氧）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Parts.all.forEach { part ->
                    val selected = part in draft.parts
                    GlassPillButton(
                        text = DataVocab.partLabel(part, isZh),
                        selected = selected,
                        onClick = {
                            onUpdateDraft { w ->
                                val next = w.parts.toMutableList()
                                if (part in next) next.remove(part) else next.add(part)
                                w.copy(parts = Parts.sortParts(next))
                            }
                        }
                    )
                }
            }

            // 若当前还没加动作，展示「照着上次练」快捷按钮
            if (draft.exercises.isEmpty()) {
                val mainPart = draft.parts.firstOrNull { it != "有氧" }
                val lastMatch = mainPart?.let { part ->
                    state.workouts.firstOrNull { w ->
                        w.id != draft.id && part in w.parts && w.exercisesOf(part, customPartMap).isNotEmpty()
                    }
                }
                if (lastMatch != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(p.accent.copy(alpha = 0.08f))
                            .border(1.2.dp, p.accent, RoundedCornerShape(18.dp))
                            .clickable {
                                val copied = lastMatch.exercises.map { ex ->
                                    Exercise(
                                        name = ex.name,
                                        setup = ex.setup,
                                        sets = List(ex.sets.size.coerceAtLeast(1)) { SetRow() }
                                    )
                                }
                                onUpdateDraft { w -> w.copy(exercises = copied) }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isZh) "照着上次练（${Day.shortLabel(lastMatch.date, true)}）"
                                else "Repeat Last (${Day.shortLabel(lastMatch.date, false)})",
                                color = p.accent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = lastMatch.exercises.joinToString(" · ") { DataVocab.exerciseDisplayName(it.name, isZh) },
                                color = p.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.Rounded.Replay, contentDescription = null, tint = p.accent)
                    }
                }
            }

            // 动作玻璃卡片列表
            draft.exercises.forEachIndexed { exIndex, ex ->
                ExerciseLogCard(
                    exercise = ex,
                    state = state,
                    draftDate = draft.date,
                    draftId = draft.id,
                    onShowInfo = { ExerciseLib.find(ex.name)?.let { detailExercise = it } },
                    onToggleExerciseUnit = {
                        val curLb = state.isLbFor(ex.name)
                        onSetExerciseUnit(ex.name, !curLb)
                    },
                    onDeleteExercise = {
                        onUpdateDraft { w ->
                            w.copy(exercises = w.exercises.filterIndexed { i, _ -> i != exIndex })
                        }
                    },
                    onUpdateSet = { setIdx, updatedSet ->
                        onUpdateDraft { w ->
                            val exs = w.exercises.toMutableList()
                            val curEx = exs[exIndex]
                            val sets = curEx.sets.toMutableList()
                            sets[setIdx] = updatedSet
                            exs[exIndex] = curEx.copy(sets = sets)
                            w.copy(exercises = exs)
                        }
                    },
                    onDoneEditingSet = { setIdx, setRow ->
                        focusManager.clearFocus()
                        onTriggerAutoRest(ex, setIdx, setRow)
                    },
                    onAddSet = {
                        onUpdateDraft { w ->
                            val exs = w.exercises.toMutableList()
                            val curEx = exs[exIndex]
                            val last = curEx.sets.lastOrNull()
                            val newSet = if (last != null) {
                                SetRow(w = last.w, r = last.r, min = last.min, p = last.p)
                            } else SetRow()
                            exs[exIndex] = curEx.copy(sets = curEx.sets + newSet)
                            w.copy(exercises = exs)
                        }
                    },
                    onRemoveSet = { setIdx ->
                        onUpdateDraft { w ->
                            val exs = w.exercises.toMutableList()
                            val curEx = exs[exIndex]
                            if (curEx.sets.size <= 1) return@onUpdateDraft w
                            exs[exIndex] = curEx.copy(sets = curEx.sets.filterIndexed { i, _ -> i != setIdx })
                            w.copy(exercises = exs)
                        }
                    }
                )
            }

            // 添加动作按钮
            AccentCapsuleButton(
                text = if (isZh) "添加动作" else "Add Exercise",
                icon = Icons.Rounded.Add,
                onClick = { showPicker = true },
                modifier = Modifier.fillMaxWidth()
            )

            // 心情与备注卡
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isZh) "备注" else "Notes",
                        color = p.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isZh) "今天感觉" else "How did it feel?",
                        color = p.textSecondary,
                        fontSize = 13.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val moods: List<Int?> = listOf(null, 0, 1, 2, 3, 4)
                    moods.forEach { m ->
                        GlassPillButton(
                            text = DataVocab.moodLabel(m, isZh),
                            selected = draft.mood == m,
                            onClick = { onUpdateDraft { it.copy(mood = m) } }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.inputBg)
                        .border(0.5.dp, p.inputBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    if (draft.note.isEmpty()) {
                        Text(
                            text = if (isZh) "写点今天的体感、泵感或器械调整..." else "Add notes on form, pump, or machine setup...",
                            color = p.textTertiary,
                            fontSize = 14.sp
                        )
                    }
                    BasicTextField(
                        value = draft.note,
                        onValueChange = { txt -> onUpdateDraft { it.copy(note = txt) } },
                        textStyle = TextStyle(color = p.textPrimary, fontSize = 15.sp),
                        cursorBrush = SolidColor(p.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                    )
                }
            }
        }

        // 自动开始休息悬浮提示条
        AnimatedVisibility(
            visible = state.autoRestBanner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 168.dp, start = 16.dp, end = 16.dp)
        ) {
            state.autoRestBanner?.let { msg ->
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(p.card)
                        .border(0.75.dp, p.accent.copy(alpha = 0.5f), CircleShape)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(msg, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // 底部悬浮组间休息条（位于底栏上方）
        RestTimerBar(
            timerState = state.restTimer,
            selectedPresetSec = state.settings.restPresetSec,
            onStart = { sec -> onStartRest(sec, draft.exercises.lastOrNull()?.name ?: "") },
            onSelectPresetOnly = onSelectRestPreset,
            onAdjust = onAdjustRest,
            onStop = onStopRest,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 82.dp, start = 14.dp, end = 14.dp)
        )
    }

    if (showPicker) {
        ExercisePickerModal(
            state = state,
            selectedParts = draft.parts,
            existingNames = draft.exercises.map { it.name }.toSet(),
            onDismiss = { showPicker = false },
            onPick = { name ->
                showPicker = false
                val prev = state.previousSets(name, draft.date, draft.id)
                val initialSet = if (Parts.of(name, customPartMap) == "有氧") {
                    SetRow(min = "30")
                } else {
                    prev?.firstOrNull()?.let { SetRow(w = it.w, r = it.r) } ?: SetRow()
                }
                onUpdateDraft { w ->
                    val nextParts = Parts.of(name, customPartMap)?.let { Parts.sortParts(w.parts + it) } ?: w.parts
                    w.copy(
                        parts = nextParts,
                        exercises = w.exercises + Exercise(name = name, sets = listOf(initialSet))
                    )
                }
            },
            onInspectInfo = { detailExercise = it }
        )
    }

    detailExercise?.let { info ->
        AlertDialog(
            onDismissRequest = { detailExercise = null },
            title = { Text(info.displayName(isZh), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${DataVocab.partLabel(info.part, isZh)} · ${info.equipment(isZh)}",
                        color = p.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(text = info.cues(isZh), fontSize = 15.sp, lineHeight = 22.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { detailExercise = null }) {
                    Text(if (isZh) "知道了" else "Got it", color = p.accent)
                }
            }
        )
    }
}

@Composable
private fun ExerciseLogCard(
    exercise: Exercise,
    state: UiState,
    draftDate: String,
    draftId: String,
    onShowInfo: () -> Unit,
    onToggleExerciseUnit: () -> Unit,
    onDeleteExercise: () -> Unit,
    onUpdateSet: (Int, SetRow) -> Unit,
    onDoneEditingSet: (Int, SetRow) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (Int) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val isCardio = exercise.isCardio(state.settings.customPartMap)
    val inLb = state.isLbFor(exercise.name)
    val unitLabel = if (inLb) "lb" else "kg"
    val prevSets = remember(exercise.name, state.workouts, draftDate) {
        state.previousSets(exercise.name, draftDate, draftId)
    }
    val allBest = remember(exercise.name, state.workouts, draftDate) {
        state.allTimeBestBefore(exercise.name, draftDate, draftId)
    }
    val prevDate = remember(exercise.name, state.workouts, draftDate) {
        state.workouts.firstOrNull { w ->
            w.id != draftId && w.date < draftDate && w.exercises.any { it.name == exercise.name && it.sets.isNotEmpty() }
        }?.date
    }

    GlassCard(cornerRadius = 24.dp, padding = 14.dp) {
        // 动作头：动作名 + 单动作单位切换 + 上次日期 + 要领/删除
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = DataVocab.exerciseDisplayName(exercise.name, isZh),
                    color = p.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = onShowInfo)
                )
                if (!isCardio && state.settings.perExerciseUnit) {
                    Text(
                        text = unitLabel,
                        color = p.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(p.accent.copy(alpha = 0.14f))
                            .clickable(onClick = onToggleExerciseUnit)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (prevDate != null) {
                    Text(
                        text = (if (isZh) "上次 " else "Last ") + Day.shortLabel(prevDate, isZh),
                        color = p.textSecondary,
                        fontSize = 12.sp
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = p.textTertiary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable(onClick = onDeleteExercise)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (isCardio) {
            // 有氧模式：只记分钟，不算组数
            exercise.sets.forEachIndexed { si, set ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isZh) "时长" else "Duration",
                        color = p.textSecondary,
                        fontSize = 14.sp
                    )
                    CompactNumberField(
                        value = set.min,
                        placeholder = "30",
                        onValueChange = { raw ->
                            onUpdateSet(si, set.copy(min = WU.filterWeightInput(raw)))
                        },
                        onDone = {},
                        modifier = Modifier.width(96.dp)
                    )
                    Text(
                        text = if (isZh) "分钟（不算组数）" else "min (not counted as sets)",
                        color = p.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            // 力量模式：序号 + 上次 + 重量×次数 + 涨跌（保留绿/红渐变行底色 + 左侧 4dp 实心竖条！）
            exercise.sets.forEachIndexed { si, set ->
                val prevSet = prevSets?.getOrNull(si)
                val delta = DeltaCalc.setDelta(set, prevSet, inLb, isZh)
                val curWeight = set.weight
                val isPR = curWeight > 0.0 && set.r.trim().isNotEmpty() && allBest != null && curWeight > allBest + 0.001
                val showPR = isPR && prevSet != null
                val isUpRow = showPR || (delta?.second == Trend.UP)
                val isDownRow = !isUpRow && (delta?.second == Trend.DOWN)

                val rowBgBrush = when {
                    isUpRow -> Brush.horizontalGradient(listOf(p.trendUp.copy(alpha = 0.28f), Color.Transparent))
                    isDownRow -> Brush.horizontalGradient(listOf(p.trendDown.copy(alpha = 0.24f), Color.Transparent))
                    else -> null
                }
                val barColor = when {
                    isUpRow -> p.trendUp
                    isDownRow -> p.trendDown
                    else -> Color.Transparent
                }

                // 将存储的 kg 字符串转换成当前展示单位的编辑文本
                var weightEdit by remember(set.localId, inLb, set.w) {
                    mutableStateOf(WU.displayStringFromStoredKg(set.w, inLb))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (rowBgBrush != null) Modifier.background(rowBgBrush) else Modifier)
                ) {
                    if (isUpRow || isDownRow) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(4.dp)
                                .height(46.dp)
                                .background(barColor)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${si + 1}",
                            color = p.textSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.width(16.dp),
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        val prevText = if (prevSet == null) "—" else {
                            val pw = WU.displayStringFromStoredKg(prevSet.w, inLb).ifEmpty { "0" }
                            val pr = prevSet.r.trim().ifEmpty { "0" }
                            "$pw × $pr"
                        }
                        Text(
                            text = prevText,
                            color = p.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(60.dp),
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )

                        // 重量输入格
                        CompactNumberField(
                            value = weightEdit,
                            placeholder = prevSet?.let { WU.displayStringFromStoredKg(it.w, inLb) }.orEmpty().ifEmpty { unitLabel },
                            onValueChange = { raw ->
                                val filtered = WU.filterWeightInput(raw)
                                weightEdit = filtered
                                val storedKg = WU.storedKgStringFromInput(filtered, inLb)
                                onUpdateSet(si, set.copy(w = storedKg))
                            },
                            onDone = { onDoneEditingSet(si, set) },
                            modifier = Modifier.weight(1f)
                        )

                        Text("×", color = p.textSecondary, fontSize = 14.sp)

                        // 次数输入格（支持 10+5 组内暂停）
                        CompactNumberField(
                            value = set.r,
                            placeholder = prevSet?.r?.ifBlank { "10" } ?: "10",
                            allowPlus = true,
                            onValueChange = { raw ->
                                val filtered = WU.filterRepsInput(raw)
                                onUpdateSet(si, set.copy(r = filtered))
                            },
                            onDone = { onDoneEditingSet(si, set) },
                            modifier = Modifier.weight(0.95f)
                        )

                        // 右侧涨跌文字 / PR
                        Box(
                            modifier = Modifier.width(54.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            when {
                                showPR -> Text(
                                    text = "PR",
                                    color = p.trendUp,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                delta != null -> Text(
                                    text = delta.first,
                                    color = if (delta.second == Trend.UP) p.trendUp else p.trendDown,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                exercise.sets.size > 1 -> Icon(
                                    imageVector = Icons.Rounded.RemoveCircleOutline,
                                    contentDescription = null,
                                    tint = p.textTertiary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onRemoveSet(si) }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isZh) "+ 加一组" else "+ Add Set",
                    color = p.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onAddSet)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )

                // 快捷追加组内暂停 "+ 10+5"
                val lastIdx = exercise.sets.lastIndex
                if (lastIdx >= 0) {
                    val lastSet = exercise.sets[lastIdx]
                    Text(
                        text = if (isZh) "+ 组内暂停" else "+ Rest-Pause",
                        color = Color(0xFFFF9F0A),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                if (lastSet.r.isNotBlank() && !lastSet.r.endsWith("+")) {
                                    onUpdateSet(lastIdx, lastSet.copy(r = lastSet.r + "+"))
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactNumberField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    allowPlus: Boolean = false
) {
    val p = LocalXtPalette.current
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(p.inputBg)
            .border(0.5.dp, p.inputBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = p.textTertiary,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = p.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                fontFeatureSettings = "tnum"
            ),
            cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (allowPlus) KeyboardType.Text else KeyboardType.Decimal,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * 底部悬浮组间休息条（5 个预设 [60, 90, 120, 180, 300]，支持点击开跑 / 横滑仅切预设，最后 10 秒变红）
 */
@Composable
fun RestTimerBar(
    timerState: RestTimerState,
    selectedPresetSec: Int,
    onStart: (Int) -> Unit,
    onSelectPresetOnly: (Int) -> Unit,
    onAdjust: (Int) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isZh = LocalIsChinese.current
    val presets = listOf(60, 90, 120, 180, 300)
    val bgBrush = if (timerState.urgent) {
        Brush.horizontalGradient(listOf(Color(0xFFFF3B30), Color(0xFFD6246E)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF282B36), Color(0xFF1A1D26)))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(bgBrush)
            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        if (timerState.running) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = timerState.formatted,
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = if (timerState.urgent) (if (isZh) "准备下一组" else "Get Ready")
                        else (if (isZh) "休息" else "Rest"),
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 13.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RestSmallChip("${DeltaCalc.MINUS}15") { onAdjust(-15) }
                    RestSmallChip("+15") { onAdjust(15) }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                            .clickable(onClick = onStop),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        } else {
            var dragAcc by remember { mutableFloatStateOf(0f) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(selectedPresetSec) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAcc = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                dragAcc += dragAmount
                                if (dragAcc > 42f) {
                                    dragAcc = 0f
                                    val i = (presets.indexOf(selectedPresetSec).coerceAtLeast(0) + 1).coerceAtMost(presets.lastIndex)
                                    onSelectPresetOnly(presets[i])
                                } else if (dragAcc < -42f) {
                                    dragAcc = 0f
                                    val i = (presets.indexOf(selectedPresetSec).coerceAtLeast(0) - 1).coerceAtLeast(0)
                                    onSelectPresetOnly(presets[i])
                                }
                            }
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isZh) "休息" else "Rest",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    presets.forEach { sec ->
                        val active = sec == selectedPresetSec
                        val label = when (sec) {
                            60 -> if (isZh) "1分" else "1m"
                            90 -> "1:30"
                            120 -> if (isZh) "2分" else "2m"
                            180 -> if (isZh) "3分" else "3m"
                            else -> if (isZh) "5分" else "5m"
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) Color(0xFFF43F6E) else Color.White.copy(alpha = 0.16f))
                                .clickable { onStart(sec) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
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
}

@Composable
private fun RestSmallChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.2f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExercisePickerModal(
    state: UiState,
    selectedParts: List<String>,
    existingNames: Set<String>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onInspectInfo: (ExerciseInfo) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    var query by remember { mutableStateOf("") }
    var filterPart by remember { mutableStateOf(selectedParts.firstOrNull() ?: "全部") }

    val historyNames = remember(state.workouts) {
        state.workouts.flatMap { it.exercises }.map { it.name }.filter { it.isNotBlank() }.distinct()
    }
    val allCandidates = remember(historyNames) {
        (historyNames + Parts.library.values.flatten() + ExerciseLib.all.map { it.name }).distinct()
    }

    val filtered = remember(query, filterPart, allCandidates) {
        allCandidates.filter { name ->
            val matchesPart = filterPart == "全部" || Parts.of(name, state.settings.customPartMap) == filterPart
            val q = query.trim().lowercase()
            val en = ExerciseLib.find(name)?.enName?.lowercase() ?: ""
            val matchesQuery = q.isEmpty() || name.lowercase().contains(q) || en.contains(q)
            matchesPart && matchesQuery
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = p.card
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isZh) "选择或输入动作" else "Add Exercise",
                color = p.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            // 搜索框 + 自定义添加
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(if (isZh) "搜索或输入自定义动作" else "Search or enter custom") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                if (query.trim().isNotEmpty()) {
                    AccentCapsuleButton(
                        text = if (isZh) "添加" else "Add",
                        height = 48.dp,
                        onClick = { onPick(query.trim()) }
                    )
                }
            }

            // 部位过滤条
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (listOf("全部") + Parts.all).forEach { part ->
                    val label = if (part == "全部") (if (isZh) "全部" else "All") else DataVocab.partLabel(part, isZh)
                    GlassPillButton(
                        text = label,
                        selected = filterPart == part,
                        onClick = { filterPart = part }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filtered) { name ->
                    val info = ExerciseLib.find(name)
                    val already = name in existingNames
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPick(name) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = DataVocab.exerciseDisplayName(name, isZh),
                                color = if (already) p.textSecondary else p.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                            val part = Parts.of(name, state.settings.customPartMap)
                            if (part != null) {
                                Text(
                                    text = DataVocab.partLabel(part, isZh) + (info?.let { " · ${it.equipment(isZh)}" } ?: ""),
                                    color = p.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        if (info != null) {
                            IconButton(onClick = { onInspectInfo(info) }) {
                                Icon(Icons.Rounded.Info, contentDescription = null, tint = p.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    GlassDivider()
                }
            }
        }
    }
}
