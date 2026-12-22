package com.kaigreen.xtraining.ui.log

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kaigreen.xtraining.data.ProgressJudge
import com.kaigreen.xtraining.data.globe.PreciseLocationResult
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.RestTimerState
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.globe.GymLocationCard
import com.kaigreen.xtraining.ui.globe.GymPickerBottomSheet
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * B2 底部全屏弹出记录训练面板（顶部留 52dp 露出首页并加遮罩）：
 * - 新训练有动作时拦截下滑和系统返回键，必须点「取消」或「✓ 完成」
 * - C1 草稿恢复条 + 清除草稿
 * - C2 修改旧训练 + 删除训练（二次确认）
 * - C3 动作卡长按拖动排序 + 抬升震动 + 底部提示小字
 * - C4 器械调整备注（Setup Notes）
 * - C5 挂片模式（1-3 挂杆，2/1×8，总重自动回写 kg）
 * - C6 补齐 1:30 休息时长 + primaryContainer 底部胶囊休息条
 * - 添加动作使用 Outlined 按钮放在动作列表末尾，绝不与底栏或休息条重叠
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogWorkoutBottomSheet(
    state: UiState,
    onDismiss: () -> Unit,
    onSaveAndClose: () -> Unit,
    onDeleteWorkout: (String) -> Unit,
    onClearRestoredDraft: () -> Unit,
    onUpdateDraft: ((Workout) -> Workout) -> Unit,
    onSetExerciseUnit: (String, Boolean) -> Unit,
    onSetPlateConfig: (String, PlateCfg?) -> Unit,
    onTriggerAutoRest: (Exercise, Int, SetRow) -> Unit,
    onStartRest: (Int, String) -> Unit,
    onSelectRestPreset: (Int) -> Unit,
    onAdjustRest: (Int) -> Unit,
    onStopRest: () -> Unit,
    onSetGlobePublic: (Boolean) -> Unit = {},
    onAgreeCommunityGuidelines: () -> Unit = {},
    onRequestLocationPermission: () -> Unit = {},
    onRequestFineLocationPermission: ((Boolean) -> Unit) -> Unit = {},
    onFetchFreshPreciseLocation: suspend () -> PreciseLocationResult = { PreciseLocationResult.NeedsFinePermission },
    onOpenAppSettings: () -> Unit = {},
    onShowToast: (String) -> Unit = {},
    onReverseGeocodeCity: suspend (Double, Double) -> String = { _, _ -> "" },
    onRefreshGlobeIfNeeded: () -> Unit = {}
) {
    val draft = state.activeDraft ?: Workout(date = state.today)
    val blockDismiss = !state.isEditingExisting && draft.exercises.isNotEmpty()
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { next ->
            if (next == SheetValue.Hidden && blockDismiss) false else true
        }
    )

    ModalBottomSheet(
        onDismissRequest = {
            if (!blockDismiss) onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        modifier = Modifier.padding(top = 52.dp)
    ) {
        BackHandler(enabled = blockDismiss) {
            // 新训练已有动作时禁止直接返回关闭，保持和 iOS interactiveDismissDisabled 一致
        }
        LogSheetContent(
            state = state,
            onDismiss = onDismiss,
            onSaveAndClose = onSaveAndClose,
            onDeleteWorkout = onDeleteWorkout,
            onClearRestoredDraft = onClearRestoredDraft,
            onUpdateDraft = onUpdateDraft,
            onSetExerciseUnit = onSetExerciseUnit,
            onSetPlateConfig = onSetPlateConfig,
            onTriggerAutoRest = onTriggerAutoRest,
            onStartRest = onStartRest,
            onSelectRestPreset = onSelectRestPreset,
            onAdjustRest = onAdjustRest,
            onStopRest = onStopRest,
            onSetGlobePublic = onSetGlobePublic,
            onAgreeCommunityGuidelines = onAgreeCommunityGuidelines,
            onRequestLocationPermission = onRequestLocationPermission,
            onRequestFineLocationPermission = onRequestFineLocationPermission,
            onFetchFreshPreciseLocation = onFetchFreshPreciseLocation,
            onOpenAppSettings = onOpenAppSettings,
            onShowToast = onShowToast,
            onReverseGeocodeCity = onReverseGeocodeCity,
            onRefreshGlobeIfNeeded = onRefreshGlobeIfNeeded
        )
    }
}

@Composable
fun LogSheetContent(
    state: UiState,
    onDismiss: () -> Unit,
    onSaveAndClose: () -> Unit,
    onDeleteWorkout: (String) -> Unit,
    onClearRestoredDraft: () -> Unit,
    onUpdateDraft: ((Workout) -> Workout) -> Unit,
    onSetExerciseUnit: (String, Boolean) -> Unit,
    onSetPlateConfig: (String, PlateCfg?) -> Unit,
    onTriggerAutoRest: (Exercise, Int, SetRow) -> Unit,
    onStartRest: (Int, String) -> Unit,
    onSelectRestPreset: (Int) -> Unit,
    onAdjustRest: (Int) -> Unit,
    onStopRest: () -> Unit,
    onSetGlobePublic: (Boolean) -> Unit = {},
    onAgreeCommunityGuidelines: () -> Unit = {},
    onRequestLocationPermission: () -> Unit = {},
    onRequestFineLocationPermission: ((Boolean) -> Unit) -> Unit = {},
    onFetchFreshPreciseLocation: suspend () -> PreciseLocationResult = { PreciseLocationResult.NeedsFinePermission },
    onOpenAppSettings: () -> Unit = {},
    onShowToast: (String) -> Unit = {},
    onReverseGeocodeCity: suspend (Double, Double) -> String = { _, _ -> "" },
    onRefreshGlobeIfNeeded: () -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()

    var showPicker by remember { mutableStateOf(false) }
    var showGymPicker by remember { mutableStateOf(false) }
    var detailExercise by remember { mutableStateOf<ExerciseInfo?>(null) }
    var setupEditingIndex by remember { mutableStateOf<Int?>(null) }
    var plateConfigExerciseName by remember { mutableStateOf<String?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // C3 长按拖动排序状态：使用 localId 锚定手势、记录真实卡片高度、松手才写草稿、中断自动复原
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dragFingerRootY by remember { mutableFloatStateOf(Float.NaN) }
    var reorderingExercises by remember { mutableStateOf<List<Exercise>?>(null) }
    val cardHeights = remember { mutableStateMapOf<String, Float>() }
    var viewportTopRootY by remember { mutableFloatStateOf(0f) }
    var viewportBottomRootY by remember { mutableFloatStateOf(0f) }
    val cardSpacingPx = with(density) { 14.dp.toPx() }
    val edgeZonePx = with(density) { 72.dp.toPx() }
    val maxAutoScrollPx = with(density) { 14.dp.toPx() }

    val draft = state.activeDraft ?: Workout(date = state.today)
    val displayedExercises = reorderingExercises ?: draft.exercises
    val currentDisplayedExercises by rememberUpdatedState(displayedExercises)
    val currentDraftExercises by rememberUpdatedState(draft.exercises)
    val currentOnUpdateDraft by rememberUpdatedState(onUpdateDraft)

    LaunchedEffect(draggingId) {
        if (draggingId == null) return@LaunchedEffect
        while (draggingId != null) {
            val fingerY = dragFingerRootY
            if (!fingerY.isNaN() && viewportBottomRootY > viewportTopRootY) {
                val topDist = fingerY - viewportTopRootY
                val bottomDist = viewportBottomRootY - fingerY
                val desiredDelta = when {
                    topDist < edgeZonePx -> -((1f - (topDist / edgeZonePx).coerceIn(0f, 1f)) * maxAutoScrollPx)
                    bottomDist < edgeZonePx -> ((1f - (bottomDist / edgeZonePx).coerceIn(0f, 1f)) * maxAutoScrollPx)
                    else -> 0f
                }
                if (abs(desiredDelta) > 0.5f) {
                    val consumed = scrollState.scrollBy(desiredDelta)
                    if (abs(consumed) > 0.01f) {
                        val activeId = draggingId
                        val list = reorderingExercises ?: currentDraftExercises
                        val curIdx = list.indexOfFirst { it.localId == activeId }
                        if (curIdx >= 0) {
                            val heights = list.map { cardHeights[it.localId] ?: 200f }
                            val res = ExerciseReorderMath.resolveSwaps(
                                items = list,
                                heights = heights,
                                currentIndex = curIdx,
                                offsetY = dragOffsetY + consumed,
                                spacingPx = cardSpacingPx
                            )
                            if (res.swapCount > 0) {
                                reorderingExercises = res.items
                                Haptics.tap(view)
                            }
                            dragOffsetY = res.offsetY
                        }
                    }
                }
            }
            delay(16L)
        }
    }
    val customPartMap = state.settings.customPartMap
    val setCount = draft.setCount(customPartMap)

    val centerTitle = when {
        state.isEditingExisting -> if (isZh) "修改训练" else "Edit Workout"
        draft.parts.isNotEmpty() -> DataVocab.partsJoined(draft.parts, " + ", isZh)
        else -> if (isZh) "记录训练" else "Log Workout"
    }
    val subLine = if (draft.date == state.today) {
        if (isZh) "今天 · 已完成 $setCount 组" else "Today · $setCount sets done"
    } else {
        if (isZh) "${Day.shortLabel(draft.date, true)} · $setCount 组" else "${Day.shortLabel(draft.date, false)} · $setCount sets"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部栏：左取消/关闭，中标题+副标题，右 ✓ 完成 (+ 编辑旧训练溢出删)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = {
                    Haptics.tap(view)
                    focusManager.clearFocus()
                    onDismiss()
                }) {
                    Text(
                        text = if (state.isEditingExisting) (if (isZh) "关闭" else "Close") else (if (isZh) "取消" else "Cancel"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = centerTitle,
                        color = cs.onBackground,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subLine,
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.isEditingExisting) {
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (isZh) "删除训练" else "Delete Workout", color = cs.error) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = cs.error) },
                                    onClick = {
                                        showOverflowMenu = false
                                        Haptics.warning(view)
                                        showDeleteConfirm = true
                                    }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            Haptics.success(view)
                            focusManager.clearFocus()
                            onSaveAndClose()
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isZh) "完成" else "Done", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            GlassDivider()

            // 主体滚动区（底部为休息胶囊条预留 96dp，确保「添加动作」等所有控件永不重叠）
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        val bounds = coords.boundsInRoot()
                        viewportTopRootY = bounds.top
                        viewportBottomRootY = bounds.bottom
                    }
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // C1 草稿恢复横幅
                if (state.draftRestoredBanner && !state.isEditingExisting) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(cs.primaryContainer)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isZh) "已恢复未保存的草稿" else "Restored unsaved draft",
                            color = cs.onPrimaryContainer,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = {
                            Haptics.warning(view)
                            onClearRestoredDraft()
                        }) {
                            Text(if (isZh) "清除草稿" else "Clear", fontSize = 13.sp)
                        }
                    }
                }

                // 部位 FilterChip 横向选择（选中左侧显示 ✓）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Parts.all.forEach { part ->
                        PixelFilterChip(
                            text = DataVocab.partLabel(part, isZh),
                            selected = part in draft.parts,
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

                // 照着上次练（含 setup 器械备注一起带回）
                if (draft.exercises.isEmpty()) {
                    val mainPart = draft.parts.firstOrNull { it != "有氧" }
                    val lastMatch = mainPart?.let { part ->
                        state.workouts.firstOrNull { w ->
                            w.id != draft.id && part in w.parts && w.exercisesOf(part, customPartMap).isNotEmpty()
                        }
                    }
                    if (lastMatch != null) {
                        GlassCard(
                            cornerRadius = 20.dp,
                            padding = 14.dp,
                            surfaceColor = cs.primaryContainer,
                            onClick = {
                                Haptics.tap(view)
                                val copied = lastMatch.exercises.map { ex ->
                                    Exercise(
                                        name = ex.name,
                                        setup = ex.setup,
                                        sets = List(ex.sets.size.coerceAtLeast(1)) { SetRow() }
                                    )
                                }
                                onUpdateDraft { w -> w.copy(exercises = copied) }
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isZh) "照着上次练（${Day.shortLabel(lastMatch.date, true)}）"
                                        else "Repeat Last (${Day.shortLabel(lastMatch.date, false)})",
                                        color = cs.onPrimaryContainer,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = lastMatch.exercises.joinToString(" · ") { DataVocab.exerciseDisplayName(it.name, isZh) },
                                        color = cs.onPrimaryContainer.copy(alpha = 0.78f),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(Icons.Rounded.Replay, contentDescription = null, tint = cs.onPrimaryContainer)
                            }
                        }
                    }
                }

                // 动作卡片列表（支持长按拖动排序：key 锚定 localId，按真实高度中心越界换位，松手才写草稿）
                displayedExercises.forEachIndexed { exIndex, ex ->
                    key(ex.localId) {
                        val isDragging = draggingId == ex.localId
                        val elev by animateDpAsState(if (isDragging) 10.dp else 0.dp, label = "card_elev")
                        var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(if (isDragging) 2f else 0f)
                                .onGloballyPositioned { coords ->
                                    cardCoords = coords
                                    cardHeights[ex.localId] = coords.size.height.toFloat()
                                }
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationY = dragOffsetY
                                        scaleX = 1.015f
                                        scaleY = 1.015f
                                    }
                                }
                                .shadow(elev, RoundedCornerShape(28.dp))
                                .pointerInput(ex.localId) {
                                    var lastRootY = Float.NaN
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { startOffset ->
                                            if (currentDraftExercises.size < 2) return@detectDragGesturesAfterLongPress
                                            Haptics.tap(view)
                                            draggingId = ex.localId
                                            dragOffsetY = 0f
                                            reorderingExercises = currentDraftExercises
                                            val rootY = cardCoords?.localToRoot(startOffset)?.y ?: Float.NaN
                                            lastRootY = rootY
                                            dragFingerRootY = rootY
                                        },
                                        onDrag = { change, dragAmount ->
                                            if (draggingId != ex.localId) return@detectDragGesturesAfterLongPress
                                            change.consume()
                                            val curRootY = cardCoords?.localToRoot(change.position)?.y
                                            val dy = if (curRootY != null && !lastRootY.isNaN()) {
                                                val delta = curRootY - lastRootY
                                                lastRootY = curRootY
                                                dragFingerRootY = curRootY
                                                delta
                                            } else {
                                                dragAmount.y
                                            }
                                            val list = reorderingExercises ?: currentDisplayedExercises
                                            val curIdx = list.indexOfFirst { it.localId == ex.localId }
                                            if (curIdx < 0) return@detectDragGesturesAfterLongPress
                                            val heights = list.map { cardHeights[it.localId] ?: 200f }
                                            val res = ExerciseReorderMath.resolveSwaps(
                                                items = list,
                                                heights = heights,
                                                currentIndex = curIdx,
                                                offsetY = dragOffsetY + dy,
                                                spacingPx = cardSpacingPx
                                            )
                                            if (res.swapCount > 0) {
                                                reorderingExercises = res.items
                                                Haptics.tap(view)
                                            }
                                            dragOffsetY = res.offsetY
                                        },
                                        onDragEnd = {
                                            val finalOrder = reorderingExercises
                                            draggingId = null
                                            dragOffsetY = 0f
                                            dragFingerRootY = Float.NaN
                                            lastRootY = Float.NaN
                                            reorderingExercises = null
                                            if (finalOrder != null && finalOrder != currentDraftExercises) {
                                                currentOnUpdateDraft { w -> w.copy(exercises = finalOrder) }
                                            }
                                        },
                                        onDragCancel = {
                                            draggingId = null
                                            dragOffsetY = 0f
                                            dragFingerRootY = Float.NaN
                                            lastRootY = Float.NaN
                                            reorderingExercises = null
                                        }
                                    )
                                }
                        ) {
                            ExerciseLogCard(
                                exercise = ex,
                                state = state,
                                draftDate = draft.date,
                                draftId = draft.id,
                                onShowInfo = { ExerciseLib.find(ex.name)?.let { detailExercise = it } },
                                onEditSetup = { setupEditingIndex = exIndex },
                                onConfigurePlates = { plateConfigExerciseName = ex.name },
                                onToggleExerciseUnit = {
                                    Haptics.tap(view)
                                    onSetExerciseUnit(ex.name, !state.isLbFor(ex.name))
                                },
                                onDeleteExercise = {
                                    Haptics.warning(view)
                                    onUpdateDraft { w -> w.copy(exercises = w.exercises.filterNot { it.localId == ex.localId }) }
                                },
                                onUpdateSet = { setIdx, updatedSet ->
                                    onUpdateDraft { w ->
                                        val idx = w.exercises.indexOfFirst { it.localId == ex.localId }
                                        if (idx < 0) return@onUpdateDraft w
                                        val exs = w.exercises.toMutableList()
                                        val curEx = exs[idx]
                                        if (setIdx !in curEx.sets.indices) return@onUpdateDraft w
                                        val sets = curEx.sets.toMutableList()
                                        sets[setIdx] = updatedSet
                                        exs[idx] = curEx.copy(sets = sets)
                                        w.copy(exercises = exs)
                                    }
                                },
                                onDoneEditingSet = { setIdx, setRow ->
                                    Haptics.success(view)
                                    focusManager.clearFocus()
                                    onTriggerAutoRest(ex, setIdx, setRow)
                                },
                                onAddSet = {
                                    Haptics.tap(view)
                                    onUpdateDraft { w ->
                                        val idx = w.exercises.indexOfFirst { it.localId == ex.localId }
                                        if (idx < 0) return@onUpdateDraft w
                                        val exs = w.exercises.toMutableList()
                                        val curEx = exs[idx]
                                        val last = curEx.sets.lastOrNull()
                                        val newSet = if (last != null) SetRow(w = last.w, r = last.r, min = last.min, p = last.p) else SetRow()
                                        exs[idx] = curEx.copy(sets = curEx.sets + newSet)
                                        w.copy(exercises = exs)
                                    }
                                },
                                onRemoveSet = { setIdx ->
                                    Haptics.tap(view)
                                    onUpdateDraft { w ->
                                        val idx = w.exercises.indexOfFirst { it.localId == ex.localId }
                                        if (idx < 0) return@onUpdateDraft w
                                        val exs = w.exercises.toMutableList()
                                        val curEx = exs[idx]
                                        if (curEx.sets.size <= 1) return@onUpdateDraft w
                                        exs[idx] = curEx.copy(sets = curEx.sets.filterIndexed { i, _ -> i != setIdx })
                                        w.copy(exercises = exs)
                                    }
                                }
                            )
                        }
                    }
                }

                // 整行 Outlined 按钮「添加动作」（位于动作列表最后一个卡片下方，绝不与底栏重叠）
                PixelOutlinedButton(
                    text = if (isZh) "添加动作" else "Add Exercise",
                    icon = Icons.Rounded.Add,
                    onClick = {
                        Haptics.tap(view)
                        showPicker = true
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                // C3 长按拖动排序提示（>= 2 个动作显示）
                if (draft.exercises.size >= 2) {
                    Text(
                        text = if (isZh) "长按动作卡片可拖动排序" else "Long-press an exercise card to reorder",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }

                // 本次训练地点卡（打卡地球，位于备注卡上方）
                GymLocationCard(
                    gym = draft.gym,
                    gymState = state.gymState,
                    onClick = {
                        onRefreshGlobeIfNeeded()
                        if (!state.gymState.locPermissionGranted && !state.gymState.locDenied) {
                            onRequestLocationPermission()
                        }
                        showGymPicker = true
                    }
                )

                // 心情与备注卡
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (isZh) "备注" else "Notes", color = cs.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (isZh) "今天感觉" else "How did it feel?", color = cs.onSurfaceVariant, fontSize = 13.sp)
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
                            PixelFilterChip(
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
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(cs.surfaceContainerHighest)
                            .padding(12.dp)
                    ) {
                        if (draft.note.isEmpty()) {
                            Text(
                                text = if (isZh) "写点今天的体感、泵感或器械调整..." else "Add notes on form, pump, or machine setup...",
                                color = cs.onSurfaceVariant.copy(alpha = 0.65f),
                                fontSize = 14.sp
                            )
                        }
                        BasicTextField(
                            value = draft.note,
                            onValueChange = { txt -> onUpdateDraft { it.copy(note = txt) } },
                            textStyle = TextStyle(color = cs.onSurface, fontSize = 15.sp),
                            cursorBrush = SolidColor(cs.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                        )
                    }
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
                .padding(bottom = 86.dp, start = 16.dp, end = 16.dp)
        ) {
            state.autoRestBanner?.let { msg ->
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(cs.inverseSurface)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(msg, color = cs.inverseOnSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // B2 / C6 组间休息胶囊条（浮在面板底部，primaryContainer 色，含 1分/1:30/2分/3分/5分 与 -15/+15/跳过）
        RestTimerBar(
            timerState = state.restTimer,
            selectedPresetSec = state.settings.restPresetSec,
            onStart = { sec ->
                Haptics.tap(view)
                onStartRest(sec, draft.exercises.lastOrNull()?.name ?: "")
            },
            onSelectPresetOnly = { sec ->
                Haptics.tap(view)
                onSelectRestPreset(sec)
            },
            onAdjust = { delta ->
                Haptics.tap(view)
                onAdjustRest(delta)
            },
            onStop = {
                Haptics.tap(view)
                onStopRest()
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }

    // 选健身房底部面板（打卡地球）
    if (showGymPicker) {
        GymPickerBottomSheet(
            selectedGym = draft.gym,
            gymState = state.gymState,
            onSelectGym = { picked ->
                onUpdateDraft { it.copy(gym = picked) }
            },
            onSetPublic = onSetGlobePublic,
            onAgreeGuidelines = onAgreeCommunityGuidelines,
            onRequestLocationPermission = onRequestLocationPermission,
            onRequestFineLocationPermission = onRequestFineLocationPermission,
            onFetchFreshPreciseLocation = onFetchFreshPreciseLocation,
            onOpenAppSettings = onOpenAppSettings,
            onShowToast = onShowToast,
            onReverseGeocodeCity = onReverseGeocodeCity,
            onDismiss = { showGymPicker = false }
        )
    }

    // 动作选择弹窗
    if (showPicker) {
        ExercisePickerModal(
            state = state,
            selectedParts = draft.parts,
            existingNames = draft.exercises.map { it.name }.toSet(),
            onDismiss = { showPicker = false },
            onPick = { name ->
                showPicker = false
                val prev = state.previousSets(name, draft.date, draft.id)
                val lastSetup = state.workouts
                    .filter { it.id != draft.id }
                    .flatMap { it.exercises }
                    .firstOrNull { it.name == name && !it.setup.isNullOrBlank() }?.setup
                val initialSet = if (Parts.of(name, customPartMap) == "有氧") {
                    SetRow(min = "30")
                } else {
                    prev?.firstOrNull()?.let { SetRow(w = it.w, r = it.r, p = it.p) } ?: SetRow()
                }
                onUpdateDraft { w ->
                    val nextParts = Parts.of(name, customPartMap)?.let { Parts.sortParts(w.parts + it) } ?: w.parts
                    w.copy(
                        parts = nextParts,
                        exercises = w.exercises + Exercise(name = name, sets = listOf(initialSet), setup = lastSetup)
                    )
                }
            },
            onInspectInfo = { detailExercise = it }
        )
    }

    // C4 器械调整备注输入弹窗
    setupEditingIndex?.let { idx ->
        val ex = draft.exercises.getOrNull(idx)
        if (ex != null) {
            var setupInput by remember(ex.localId, ex.setup) { mutableStateOf(ex.setup.orEmpty()) }
            AlertDialog(
                onDismissRequest = { setupEditingIndex = null },
                title = { Text(if (isZh) "器械调整备注" else "Machine Setup Note") },
                text = {
                    OutlinedTextField(
                        value = setupInput,
                        onValueChange = { setupInput = it },
                        placeholder = { Text(if (isZh) "例如：座椅 4 档、靠背 3 档" else "e.g. Seat 4, Backrest 3") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        onUpdateDraft { w ->
                            val list = w.exercises.toMutableList()
                            if (idx in list.indices) {
                                list[idx] = list[idx].copy(setup = setupInput.trim().ifEmpty { null })
                            }
                            w.copy(exercises = list)
                        }
                        setupEditingIndex = null
                    }) { Text(if (isZh) "保存" else "Save") }
                },
                dismissButton = {
                    TextButton(onClick = { setupEditingIndex = null }) { Text(if (isZh) "取消" else "Cancel") }
                }
            )
        }
    }

    // C5 挂片模式配置弹窗
    plateConfigExerciseName?.let { exName ->
        val inLb = state.isLbFor(exName)
        PlateConfigDialog(
            exerciseName = exName,
            inLb = inLb,
            existing = state.settings.plateConfigs[exName],
            onDismiss = { plateConfigExerciseName = null },
            onSave = { cfg ->
                onSetPlateConfig(exName, cfg)
                plateConfigExerciseName = null
            }
        )
    }

    // C2 删除旧训练二次确认弹窗
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(if (isZh) "删除这次训练？" else "Delete Workout?") },
            text = { Text(if (isZh) "删除后无法恢复，日历上该天的记录也将同步移除。" else "This workout will be permanently removed.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = Color.White),
                    onClick = {
                        Haptics.warning(view)
                        showDeleteConfirm = false
                        onDeleteWorkout(draft.id)
                    }
                ) { Text(if (isZh) "确认删除" else "Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(if (isZh) "取消" else "Cancel") }
            }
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
                        color = cs.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(text = info.cues(isZh), fontSize = 15.sp, lineHeight = 22.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { detailExercise = null }) { Text(if (isZh) "知道了" else "Got It") }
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
    onEditSetup: () -> Unit,
    onConfigurePlates: () -> Unit,
    onToggleExerciseUnit: () -> Unit,
    onDeleteExercise: () -> Unit,
    onUpdateSet: (Int, SetRow) -> Unit,
    onDoneEditingSet: (Int, SetRow) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (Int) -> Unit
) {
    val p = LocalXtPalette.current
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    val isCardio = exercise.isCardio(state.settings.customPartMap)
    val inLb = state.isLbFor(exercise.name)
    val unitLabel = if (inLb) "lb" else "kg"
    val plateCfg = if (isCardio) null else state.settings.plateConfigs[exercise.name]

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

    var menuExpanded by remember { mutableStateOf(false) }

    GlassCard(cornerRadius = 28.dp, padding = 16.dp) {
        // 动作头：动作名 + 器械调整小字(C4) + 挂片标签(C5) + 单动作单位 + 溢出菜单
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = DataVocab.exerciseDisplayName(exercise.name, isZh),
                        color = cs.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = onShowInfo)
                    )
                    if (!isCardio && state.settings.perExerciseUnit) {
                        Text(
                            text = unitLabel,
                            color = cs.onPrimaryContainer,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(cs.primaryContainer)
                                .clickable(onClick = onToggleExerciseUnit)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (plateCfg != null) {
                        Text(
                            text = if (isZh) "挂片" else "Plates",
                            color = cs.onSecondaryContainer,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(cs.secondaryContainer)
                                .clickable(onClick = onConfigurePlates)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                if (!exercise.setup.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = exercise.setup,
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = onEditSetup)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (prevDate != null) {
                    Text(
                        text = (if (isZh) "上次 " else "Last ") + Day.shortLabel(prevDate, isZh),
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = null, tint = cs.onSurfaceVariant)
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(if (isZh) "器械调整" else "Machine Setup") },
                            leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                            onClick = { menuExpanded = false; onEditSetup() }
                        )
                        if (!isCardio) {
                            DropdownMenuItem(
                                text = { Text(if (isZh) "按片记录" else "Plate Mode") },
                                leadingIcon = { Icon(Icons.Rounded.FitnessCenter, contentDescription = null) },
                                onClick = { menuExpanded = false; onConfigurePlates() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (isZh) "动作要领" else "Form Cues") },
                            leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                            onClick = { menuExpanded = false; onShowInfo() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isZh) "删除动作" else "Remove Exercise", color = cs.error) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = cs.error) },
                            onClick = { menuExpanded = false; onDeleteExercise() }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (isCardio) {
            exercise.sets.forEachIndexed { si, set ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(if (isZh) "时长" else "Duration", color = cs.onSurfaceVariant, fontSize = 14.sp)
                    PixelFilledNumberField(
                        value = set.min,
                        placeholder = "30",
                        onValueChange = { raw -> onUpdateSet(si, set.copy(min = WU.filterWeightInput(raw))) },
                        onDone = {},
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        modifier = Modifier.width(96.dp)
                    )
                    Text(
                        text = if (isZh) "分钟（不算组数）" else "min (not counted as sets)",
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            exercise.sets.forEachIndexed { si, set ->
                val prevSet = ProgressJudge.alignedPrevious(si, exercise.sets, prevSets)
                val delta = DeltaCalc.setDelta(set, prevSet, inLb, isZh)
                val curWeight = set.weight
                val isPR = set.normalizedTag == null && curWeight > 0.0 && set.r.trim().isNotEmpty() && allBest != null && curWeight > allBest + 0.001
                val showPR = isPR && prevSet != null
                val isUpRow = showPR || (delta?.second == Trend.UP)
                val isDownRow = !isUpRow && (delta?.second == Trend.DOWN)

                val rowBgBrush = when {
                    isUpRow -> Brush.horizontalGradient(listOf(p.trendUp.copy(alpha = 0.24f), Color.Transparent))
                    isDownRow -> Brush.horizontalGradient(listOf(p.trendDown.copy(alpha = 0.22f), Color.Transparent))
                    else -> null
                }
                val barColor = when {
                    isUpRow -> p.trendUp
                    isDownRow -> p.trendDown
                    else -> Color.Transparent
                }

                var weightEdit by remember(set.localId, inLb, set.w) {
                    mutableStateOf(WU.displayStringFromStoredKg(set.w, inLb))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .then(if (rowBgBrush != null) Modifier.background(rowBgBrush) else Modifier)
                ) {
                    if (isUpRow || isDownRow) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(4.dp)
                                .height(if (plateCfg != null) 70.dp else 48.dp)
                                .background(barColor)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${si + 1}",
                                color = cs.onSurfaceVariant,
                                fontSize = 13.sp,
                                modifier = Modifier.width(16.dp),
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            val prevText = if (prevSet == null) "—" else {
                                val pw = prevSet.p?.takeIf { it.any { c -> c > 0 } }?.joinToString("/")
                                    ?: WU.displayStringFromStoredKg(prevSet.w, inLb).ifEmpty { "0" }
                                val pr = prevSet.r.trim().ifEmpty { "0" }
                                "$pw × $pr"
                            }
                            Text(
                                text = prevText,
                                color = cs.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(58.dp),
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )

                            if (plateCfg != null) {
                                // C5 挂片模式：展示「2/1」与自动算出的总重
                                val plateSummary = PlateCfg.formatPlates(set.p, plateCfg.pegs)
                                val dispTotal = WU.displayStringFromStoredKg(set.w, inLb).ifEmpty { "0" }
                                Column(
                                    modifier = Modifier
                                        .weight(1.05f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(cs.surfaceContainerHighest)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = plateSummary,
                                        color = cs.onSurface,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                    Text(
                                        text = "$dispTotal $unitLabel",
                                        color = cs.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                            } else {
                                PixelFilledNumberField(
                                    value = weightEdit,
                                    placeholder = prevSet?.let { WU.displayStringFromStoredKg(it.w, inLb) }.orEmpty().ifEmpty { unitLabel },
                                    onValueChange = { raw ->
                                        val filtered = WU.filterWeightInput(raw)
                                        weightEdit = filtered
                                        onUpdateSet(si, set.copy(w = WU.storedKgStringFromInput(filtered, inLb)))
                                    },
                                    onDone = { onDoneEditingSet(si, set) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Text("×", color = cs.onSurfaceVariant, fontSize = 14.sp)

                            PixelFilledNumberField(
                                value = set.r,
                                placeholder = prevSet?.r?.ifBlank { "10" } ?: "10",
                                onValueChange = { raw -> onUpdateSet(si, set.copy(r = WU.filterRepsInput(raw))) },
                                onDone = { onDoneEditingSet(si, set) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                                modifier = Modifier.weight(0.95f)
                            )

                            Box(modifier = Modifier.width(52.dp), contentAlignment = Alignment.CenterEnd) {
                                when {
                                    showPR -> Text("PR", color = p.trendUp, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    delta != null -> Text(
                                        text = delta.first,
                                        color = if (delta.second == Trend.UP) p.trendUp else p.trendDown,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                    exercise.sets.size > 1 -> Icon(
                                        Icons.Rounded.RemoveCircleOutline,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp).clickable { onRemoveSet(si) }
                                    )
                                }
                            }
                        }

                        // C5 每根挂杆的 − 片数 + 微调行
                        if (plateCfg != null) {
                            val labels = plateCfg.pegLabels(isZh)
                            val curPlates = List(plateCfg.pegs.coerceIn(1, 3)) { k ->
                                (set.p?.getOrNull(k) ?: 0).coerceAtLeast(0)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                labels.forEachIndexed { pegIdx, lbl ->
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(cs.surfaceContainerHighest)
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = DeltaCalc.MINUS,
                                            color = cs.primary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clickable {
                                                    Haptics.tap(view)
                                                    val next = curPlates.toMutableList()
                                                    next[pegIdx] = (next[pegIdx] - 1).coerceAtLeast(0)
                                                    onUpdateSet(si, set.copy(p = next, w = WU.storeKgString(plateCfg.total(next))))
                                                }
                                                .padding(horizontal = 6.dp)
                                        )
                                        Text(
                                            text = "$lbl ${curPlates[pegIdx]}",
                                            color = cs.onSurface,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                        Text(
                                            text = "+",
                                            color = cs.primary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clickable {
                                                    Haptics.tap(view)
                                                    val next = curPlates.toMutableList()
                                                    next[pegIdx] = next[pegIdx] + 1
                                                    onUpdateSet(si, set.copy(p = next, w = WU.storeKgString(plateCfg.total(next))))
                                                }
                                                .padding(horizontal = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Tonal 按钮「加一组」
                PixelTonalButton(
                    text = if (isZh) "加一组" else "Add Set",
                    icon = Icons.Rounded.Add,
                    height = 38.dp,
                    onClick = onAddSet
                )

                val lastIdx = exercise.sets.lastIndex
                if (lastIdx >= 0) {
                    val lastSet = exercise.sets[lastIdx]
                    TextButton(
                        onClick = {
                            Haptics.tap(view)
                            if (lastSet.r.isNotBlank() && !lastSet.r.endsWith("+")) {
                                onUpdateSet(lastIdx, lastSet.copy(r = lastSet.r + "+"))
                            }
                        }
                    ) {
                        Text(
                            text = if (isZh) "+ 组内暂停" else "+ Rest-Pause",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * C5 按片记录配置弹窗（开关 + 挂杆数 1-3 + 每片重量 WU.plateWeights + 器械自重步进 2.5）
 */
@Composable
private fun PlateConfigDialog(
    exerciseName: String,
    inLb: Boolean,
    existing: PlateCfg?,
    onDismiss: () -> Unit,
    onSave: (PlateCfg?) -> Unit
) {
    val isZh = LocalIsChinese.current
    val cs = MaterialTheme.colorScheme
    val unit = if (inLb) "lb" else "kg"
    val plateOptionsDisp = WU.plateWeights(inLb)

    var enabled by remember { mutableStateOf(existing != null) }
    var pegs by remember { mutableIntStateOf(existing?.pegs ?: 2) }
    var plateWeightDisp by remember {
        mutableDoubleStateOf(existing?.let { WU.display(it.kg, inLb) } ?: if (inLb) 45.0 else 20.0)
    }
    var baseWeightDisp by remember {
        mutableDoubleStateOf(existing?.let { WU.display(it.base, inLb) } ?: 0.0)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isZh) "按片记录 · $exerciseName" else "Plate Mode · $exerciseName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isZh) "开启挂片模式" else "Enable Plate Mode", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                if (enabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (isZh) "挂杆数量" else "Pegs", color = cs.onSurfaceVariant, fontSize = 13.sp)
                        PixelSegmentedRow(
                            options = listOf(
                                if (isZh) "1 杆 (片)" else "1 (Plate)",
                                if (isZh) "2 杆 (上/下)" else "2 (T/B)",
                                if (isZh) "3 杆 (上/中/下)" else "3 (T/M/B)"
                            ),
                            selectedIndex = (pegs - 1).coerceIn(0, 2),
                            onSelect = { pegs = it + 1 }
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (isZh) "每片重量 ($unit)" else "Plate Weight ($unit)", color = cs.onSurfaceVariant, fontSize = 13.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            plateOptionsDisp.forEach { w ->
                                PixelFilterChip(
                                    text = "${WU.fmtNum(w)}$unit",
                                    selected = abs(plateWeightDisp - w) < 0.05,
                                    onClick = { plateWeightDisp = w }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(if (isZh) "器械自重" else "Base Weight", color = cs.onSurfaceVariant, fontSize = 13.sp)
                            Text(
                                text = "${WU.fmtNum(baseWeightDisp)} $unit",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PixelTonalButton(text = "${DeltaCalc.MINUS}2.5", height = 36.dp, onClick = {
                                baseWeightDisp = (baseWeightDisp - 2.5).coerceAtLeast(0.0)
                            })
                            PixelTonalButton(text = "+2.5", height = 36.dp, onClick = {
                                baseWeightDisp += 2.5
                            })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (!enabled) {
                    onSave(null)
                } else {
                    onSave(
                        PlateCfg(
                            pegs = pegs.coerceIn(1, 3),
                            kg = WU.round2HalfUp(WU.toKg(plateWeightDisp, fromLb = inLb)),
                            base = WU.round2HalfUp(WU.toKg(baseWeightDisp, fromLb = inLb))
                        )
                    )
                }
            }) { Text(if (isZh) "保存" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isZh) "取消" else "Cancel") }
        }
    )
}

/**
 * Pixel M3 primaryContainer 组间休息胶囊条（含 1分 / 1:30 / 2分 / 3分 / 5分 与 −15 / +15 / 跳过）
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
    val cs = MaterialTheme.colorScheme
    val presets = listOf(60, 90, 120, 180, 300)
    val bg = if (timerState.urgent) cs.error else cs.primaryContainer
    val fg = if (timerState.urgent) Color.White else cs.onPrimaryContainer

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 16.dp, vertical = 10.dp)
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
                        color = fg,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = if (timerState.urgent) (if (isZh) "准备下一组" else "Get Ready")
                        else (if (isZh) "休息" else "Rest"),
                        color = fg.copy(alpha = 0.82f),
                        fontSize = 13.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RestActionPill("${DeltaCalc.MINUS}15", fg) { onAdjust(-15) }
                    RestActionPill("+15", fg) { onAdjust(15) }
                    RestActionPill(if (isZh) "跳过" else "Skip", fg) { onStop() }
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
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                .background(if (active) cs.primary else fg.copy(alpha = 0.12f))
                                .clickable { onStart(sec) }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (active) cs.onPrimary else fg,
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
private fun RestActionPill(label: String, fg: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(fg.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
    val cs = MaterialTheme.colorScheme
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

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = cs.surfaceContainerLow) {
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
                color = cs.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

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

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (listOf("全部") + Parts.all).forEach { part ->
                    val label = if (part == "全部") (if (isZh) "全部" else "All") else DataVocab.partLabel(part, isZh)
                    PixelFilterChip(
                        text = label,
                        selected = filterPart == part,
                        onClick = { filterPart = part }
                    )
                }
            }

            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                                color = if (already) cs.onSurfaceVariant else cs.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                            val part = Parts.of(name, state.settings.customPartMap)
                            if (part != null) {
                                Text(
                                    text = DataVocab.partLabel(part, isZh) + (info?.let { " · ${it.equipment(isZh)}" } ?: ""),
                                    color = cs.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        if (info != null) {
                            IconButton(onClick = { onInspectInfo(info) }) {
                                Icon(Icons.Rounded.Info, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    GlassDivider()
                }
            }
        }
    }
}
