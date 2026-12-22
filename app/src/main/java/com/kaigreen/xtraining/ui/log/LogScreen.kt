package com.kaigreen.xtraining.ui.log

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kaigreen.xtraining.data.ActiveTimedRun
import com.kaigreen.xtraining.data.AutoRest
import com.kaigreen.xtraining.data.ProgressColors
import com.kaigreen.xtraining.data.ProgressJudge
import com.kaigreen.xtraining.data.ProgressVerdict
import com.kaigreen.xtraining.data.TimedExercise
import com.kaigreen.xtraining.data.globe.PreciseLocationResult
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.service.RestTimerState
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.globe.GymLocationCard
import com.kaigreen.xtraining.ui.globe.GymPickerBottomSheet
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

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
    onToggleSetDone: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onDeleteSetWithUndo: (String, String) -> Unit = { _, _ -> },
    onDeleteExerciseWithUndo: (String) -> Unit = {},
    onDismissLogUndo: () -> Unit = {},
    onConsumeScrollToExercise: () -> Unit = {},
    onSetCustomPart: (String, String) -> Unit = { _, _ -> },
    onStartTimedRun: (String, String, String, Int) -> Unit = { _, _, _, _ -> },
    onResetTimedRun: () -> Unit = {},
    onStopTimedRun: () -> Unit = {},
    onSetTimedExercise: (String, Boolean) -> Unit = { _, _ -> },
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
    onRefreshGlobeIfNeeded: () -> Unit = {},
    staticTimedElapsedSec: Int? = null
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
            onToggleSetDone = onToggleSetDone,
            onDeleteSetWithUndo = onDeleteSetWithUndo,
            onDeleteExerciseWithUndo = onDeleteExerciseWithUndo,
            onDismissLogUndo = onDismissLogUndo,
            onConsumeScrollToExercise = onConsumeScrollToExercise,
            onSetCustomPart = onSetCustomPart,
            onStartTimedRun = onStartTimedRun,
            onResetTimedRun = onResetTimedRun,
            onStopTimedRun = onStopTimedRun,
            onSetTimedExercise = onSetTimedExercise,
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
    onToggleSetDone: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onDeleteSetWithUndo: (String, String) -> Unit = { _, _ -> },
    onDeleteExerciseWithUndo: (String) -> Unit = {},
    onDismissLogUndo: () -> Unit = {},
    onConsumeScrollToExercise: () -> Unit = {},
    onSetCustomPart: (String, String) -> Unit = { _, _ -> },
    onStartTimedRun: (String, String, String, Int) -> Unit = { _, _, _, _ -> },
    onResetTimedRun: () -> Unit = {},
    onStopTimedRun: () -> Unit = {},
    onSetTimedExercise: (String, Boolean) -> Unit = { _, _ -> },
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
    onRefreshGlobeIfNeeded: () -> Unit = {},
    staticTimedElapsedSec: Int? = null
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
    var partPickerExerciseName by remember { mutableStateOf<String?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isAnyInputFocused by remember { mutableStateOf(false) }

    val swipeGroup = rememberSwipeGroupState()
    LaunchedEffect(scrollState.isScrollInProgress) {
        if (scrollState.isScrollInProgress && swipeGroup.openRowId != null) {
            swipeGroup.close()
        }
    }

    // C3 长按拖动排序状态：使用 localId 锚定手势、记录真实卡片高度、松手才写草稿、中断自动复原
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dragFingerRootY by remember { mutableFloatStateOf(Float.NaN) }
    var reorderingExercises by remember { mutableStateOf<List<Exercise>?>(null) }
    val cardHeights = remember { mutableStateMapOf<String, Float>() }
    val cardTopInColumn = remember { mutableStateMapOf<String, Float>() }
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

    // 下一组切到另一个动作时平滑滚过去（正在输入时不滚）
    LaunchedEffect(state.scrollToExerciseId, isAnyInputFocused) {
        val targetId = state.scrollToExerciseId ?: return@LaunchedEffect
        if (!isAnyInputFocused) {
            val targetY = cardTopInColumn[targetId]?.roundToInt()
            if (targetY != null) {
                scrollState.animateScrollTo((targetY - 24).coerceAtLeast(0))
            }
        }
        onConsumeScrollToExercise()
    }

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
    val context = LocalContext.current
    val keepScreenOn = state.activeTimedRun != null
    DisposableEffect(keepScreenOn, context) {
        val window = (context as? Activity)?.window
        if (keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (keepScreenOn) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
    var typedTimedSetIds by remember(draft.id) { mutableStateOf<Set<String>>(emptySet()) }

    val customPartMap = state.settings.customPartMap
    val (doneSets, totalSets) = AutoRest.effectiveProgress(draft.exercises, customPartMap)
    val volumeKg = AutoRest.effectiveVolumeKg(
        exercises = draft.exercises,
        customPartMap = customPartMap,
        isTimed = { exName -> TimedExercise.isTimed(exName, state.settings.timedMap, customPartMap) }
    )
    val volText = remember(volumeKg, state.settings.globalLb) {
        val v = if (state.settings.globalLb) WU.display(volumeKg, true) else volumeKg
        val unit = if (state.settings.globalLb) "lb" else "kg"
        "${NumberFormat.getIntegerInstance(Locale.US).format(v.roundToInt())} $unit"
    }
    val leftBtnText = EntryFlowLogic.leftButtonLabel(state.isEditingExisting, draft, isZh)
    val hasDraftContent = draft.exercises.isNotEmpty() || draft.note.trim().isNotEmpty()

    val centerTitle = when {
        state.isEditingExisting -> if (isZh) "修改训练" else "Edit Workout"
        draft.parts.isNotEmpty() -> DataVocab.partsJoined(draft.parts, " + ", isZh)
        else -> if (isZh) "记录训练" else "Log Workout"
    }
    val statsLine = if (totalSets > 0) {
        if (isZh) "$doneSets / $totalSets 组 · $volText"
        else "$doneSets / $totalSets sets · $volText"
    } else if (draft.date == state.today) {
        if (isZh) "今天" else "Today"
    } else {
        Day.shortLabel(draft.date, isZh)
    }
    val progressFraction = if (totalSets > 0) (doneSets.toFloat() / totalSets.toFloat()).coerceIn(0f, 1f) else 0f

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部栏：左收起/取消/关闭，中标题+「2 / 14 组 · 1,463 kg」，右菜单(清空草稿/删除训练) + 保存
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = {
                        Haptics.tap(view)
                        focusManager.clearFocus()
                        onDismiss()
                    },
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Text(
                        text = leftBtnText,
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
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statsLine,
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.isEditingExisting || hasDraftContent) {
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = if (isZh) "更多" else "More")
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                if (state.isEditingExisting) {
                                    DropdownMenuItem(
                                        text = { Text(if (isZh) "删除训练" else "Delete Workout", color = cs.error) },
                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = cs.error) },
                                        onClick = {
                                            showOverflowMenu = false
                                            Haptics.warning(view)
                                            showDeleteConfirm = true
                                        }
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text(if (isZh) "清空草稿" else "Clear Draft", color = cs.error) },
                                        leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = cs.error) },
                                        onClick = {
                                            showOverflowMenu = false
                                            Haptics.warning(view)
                                            onClearRestoredDraft()
                                        }
                                    )
                                }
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
                        Text(if (isZh) "保存" else "Save", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (totalSets > 0) {
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = cs.primary,
                    trackColor = cs.surfaceContainerHighest
                )
            } else {
                GlassDivider()
            }

            // 主体滚动区（底部为双行休息条 + 撤销条预留足够空间，确保所有控件永不重叠）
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
                    .padding(top = 12.dp, bottom = 140.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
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

                // 照着上次练（整页仅保留这一处，按钮写「带入 N 个动作」）
                if (draft.exercises.isEmpty()) {
                    val mainPart = draft.parts.firstOrNull { it != "有氧" }
                    val lastMatch = mainPart?.let { part ->
                        state.workouts.firstOrNull { w ->
                            w.id != draft.id && part in w.parts && w.exercisesOf(part, customPartMap).isNotEmpty()
                        }
                    }
                    if (lastMatch != null) {
                        val copyCount = lastMatch.exercises.size
                        val loadFromLast = {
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
                        GlassCard(
                            cornerRadius = 20.dp,
                            padding = 14.dp,
                            surfaceColor = cs.primaryContainer,
                            onClick = loadFromLast
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isZh) "照着上次练 · ${Day.shortLabel(lastMatch.date, true)}"
                                        else "Repeat Last · ${Day.shortLabel(lastMatch.date, false)}",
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
                                Button(
                                    onClick = loadFromLast,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Text(
                                        text = if (isZh) "带入 $copyCount 个动作" else "Load $copyCount",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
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
                                    cardTopInColumn[ex.localId] = coords.positionInParent().y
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
                                            swipeGroup.close()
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
                                activeSetId = state.activeSetId,
                                activeTimedRun = state.activeTimedRun,
                                typedTimedSetIds = typedTimedSetIds,
                                staticTimedElapsedSec = staticTimedElapsedSec,
                                swipeGroup = swipeGroup,
                                onInputFocusChanged = { focused -> isAnyInputFocused = focused },
                                onShowInfo = { ExerciseLib.find(ex.name)?.let { detailExercise = it } },
                                onEditSetup = { setupEditingIndex = exIndex },
                                onConfigurePlates = { plateConfigExerciseName = ex.name },
                                onToggleTimedMode = { nextTimed ->
                                    Haptics.tap(view)
                                    onSetTimedExercise(ex.name, nextTimed)
                                },
                                onPickPart = { partPickerExerciseName = ex.name },
                                onToggleExerciseUnit = {
                                    Haptics.tap(view)
                                    onSetExerciseUnit(ex.name, !state.isLbFor(ex.name))
                                },
                                onDeleteExercise = {
                                    Haptics.warning(view)
                                    onDeleteExerciseWithUndo(ex.localId)
                                },
                                onToggleSetDone = { setId ->
                                    Haptics.success(view)
                                    focusManager.clearFocus()
                                    onToggleSetDone(ex.localId, setId, isAnyInputFocused)
                                },
                                onStartTimedSet = { setId, targetSec ->
                                    Haptics.tap(view)
                                    focusManager.clearFocus()
                                    onStartTimedRun(ex.localId, setId, ex.name, targetSec)
                                },
                                onResetTimedSet = {
                                    Haptics.tap(view)
                                    onResetTimedRun()
                                },
                                onStopTimedSet = {
                                    Haptics.success(view)
                                    onStopTimedRun()
                                },
                                onMarkTimedTyped = { setId ->
                                    typedTimedSetIds = typedTimedSetIds + setId
                                },
                                onCycleSetTag = { setIdx ->
                                    Haptics.tap(view)
                                    onUpdateDraft { w ->
                                        val idx = w.exercises.indexOfFirst { it.localId == ex.localId }
                                        if (idx < 0) return@onUpdateDraft w
                                        val exs = w.exercises.toMutableList()
                                        val curEx = exs[idx]
                                        if (setIdx !in curEx.sets.indices) return@onUpdateDraft w
                                        val sets = curEx.sets.toMutableList()
                                        sets[setIdx] = sets[setIdx].cycleTag()
                                        exs[idx] = curEx.copy(sets = sets)
                                        w.copy(exercises = exs)
                                    }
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
                                    val isTimedEx = TimedExercise.isTimed(ex.name, state.settings.timedMap, customPartMap)
                                    onUpdateDraft { w ->
                                        val idx = w.exercises.indexOfFirst { it.localId == ex.localId }
                                        if (idx < 0) return@onUpdateDraft w
                                        val exs = w.exercises.toMutableList()
                                        val curEx = exs[idx]
                                        val last = curEx.sets.lastOrNull()
                                        val newSet = when {
                                            last == null -> SetRow()
                                            // 计时动作加一组只抄重量，不抄秒数
                                            isTimedEx -> SetRow(w = last.w)
                                            else -> SetRow(w = last.w, r = last.r, min = last.min, p = last.p)
                                        }
                                        exs[idx] = curEx.copy(sets = curEx.sets + newSet)
                                        w.copy(exercises = exs)
                                    }
                                },
                                onDeleteSet = { setId ->
                                    Haptics.warning(view)
                                    onDeleteSetWithUndo(ex.localId, setId)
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

        // 底部叠层：撤销条在休息条上方，互不遮挡
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UndoBar(
                item = state.logUndoItem,
                onDismiss = onDismissLogUndo
            )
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
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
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

    // 部位归属修改弹窗（「…」菜单「部位」）
    partPickerExerciseName?.let { exName ->
        val currentPart = Parts.of(exName, state.settings.customPartMap)
        AlertDialog(
            onDismissRequest = { partPickerExerciseName = null },
            title = { Text(if (isZh) "修改动作部位" else "Change Muscle Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = DataVocab.exerciseDisplayName(exName, isZh),
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                    Parts.all.chunked(3).forEach { rowParts ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowParts.forEach { part ->
                                PixelFilterChip(
                                    text = DataVocab.partLabel(part, isZh),
                                    selected = currentPart == part,
                                    onClick = {
                                        onSetCustomPart(exName, part)
                                        partPickerExerciseName = null
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { partPickerExerciseName = null }) {
                    Text(if (isZh) "关闭" else "Close")
                }
            }
        )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExerciseLogCard(
    exercise: Exercise,
    state: UiState,
    draftDate: String,
    draftId: String,
    activeSetId: String?,
    activeTimedRun: ActiveTimedRun?,
    typedTimedSetIds: Set<String>,
    staticTimedElapsedSec: Int? = null,
    swipeGroup: SwipeGroupState,
    onInputFocusChanged: (Boolean) -> Unit,
    onShowInfo: () -> Unit,
    onEditSetup: () -> Unit,
    onConfigurePlates: () -> Unit,
    onToggleTimedMode: (Boolean) -> Unit,
    onPickPart: () -> Unit,
    onToggleExerciseUnit: () -> Unit,
    onDeleteExercise: () -> Unit,
    onToggleSetDone: (String) -> Unit,
    onStartTimedSet: (String, Int) -> Unit,
    onResetTimedSet: () -> Unit,
    onStopTimedSet: () -> Unit,
    onMarkTimedTyped: (String) -> Unit,
    onCycleSetTag: (Int) -> Unit,
    onUpdateSet: (Int, SetRow) -> Unit,
    onDoneEditingSet: (Int, SetRow) -> Unit,
    onAddSet: () -> Unit,
    onDeleteSet: (String) -> Unit
) {
    val p = LocalXtPalette.current
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    val isCardio = exercise.isCardio(state.settings.customPartMap)
    val isTimed = !isCardio && TimedExercise.isTimed(exercise.name, state.settings.timedMap, state.settings.customPartMap)
    val inLb = state.isLbFor(exercise.name)
    val unitLabel = if (inLb) "lb" else "kg"
    val plateCfg = if (isCardio || isTimed) null else state.settings.plateConfigs[exercise.name]

    val prevSets = remember(exercise.name, state.workouts, draftDate, draftId) {
        state.previousSets(exercise.name, draftDate, draftId)
    }
    val historySetsAsc = remember(exercise.name, state.workouts, draftDate, draftId) {
        state.workouts
            .filter { it.id != draftId && it.date < draftDate }
            .sortedBy { it.date }
            .mapNotNull { w -> w.exercises.firstOrNull { it.name == exercise.name && it.sets.isNotEmpty() }?.sets }
    }
    val historyBests = remember(historySetsAsc) { historySetsAsc.map { ProgressJudge.best(it) } }
    val deloadPlanned = remember(historyBests) { ProgressJudge.deloadDue(historyBests) }
    val cardVerdict = remember(exercise.sets, prevSets, deloadPlanned, isCardio, isTimed) {
        if (isCardio || isTimed) ProgressVerdict.NONE else ProgressJudge.verdict(exercise.sets, prevSets, deloadPlanned)
    }
    val timedDeltaBadge = remember(exercise.sets, prevSets, historySetsAsc, isTimed, isZh) {
        if (!isTimed) null else {
            val histBestSec = historySetsAsc.map { TimedExercise.bestSeconds(it) }.filter { it > 0.0 }.maxOrNull()
            TimedExercise.deltaDisplay(exercise.sets, prevSets, histBestSec, isZh)
        }
    }

    val manualTargetKg = state.settings.exerciseTargets[exercise.name]
    val templateReps = remember(exercise.name, state.settings.cycle) {
        ProgressJudge.templateReps(exercise.name, state.settings.cycle)
    }
    val targetInfo = remember(exercise.name, historySetsAsc, templateReps, inLb, manualTargetKg, isCardio, isTimed) {
        if (isCardio || isTimed) {
            null
        } else {
            val range = ProgressJudge.repRange(exercise.name, templateReps)
            val base = ProgressJudge.nextTarget(
                history = historySetsAsc,
                range = range,
                name = exercise.name,
                inLb = inLb
            )
            if (manualTargetKg != null && manualTargetKg > 0.0) {
                base.copy(weight = manualTargetKg)
            } else {
                base
            }
        }
    }
    val lastTopInfo = remember(historySetsAsc) {
        val lastSets = historySetsAsc.lastOrNull() ?: return@remember null
        val ws = ProgressJudge.scoredSets(lastSets)
        val topW = ws.maxOfOrNull { it.weight } ?: return@remember null
        val topCount = ws.count { abs(it.weight - topW) <= 0.001 }
        topW to topCount
    }

    var menuExpanded by remember { mutableStateOf(false) }

    GlassCard(cornerRadius = 28.dp, padding = 16.dp) {
        // 动作头：动作名 + 单动作单位/挂片 + 进度结论 + 48dp 「…」菜单（按顺序：动作要领、器械设置、挂片、部位、删除动作）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = DataVocab.exerciseDisplayName(exercise.name, isZh),
                        color = cs.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable(onClick = onShowInfo)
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
                if (timedDeltaBadge != null) {
                    Text(
                        text = timedDeltaBadge.text,
                        color = ProgressColors.trendColor(timedDeltaBadge.trend, p.isDark, cs.onSurfaceVariant),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                } else if (cardVerdict != ProgressVerdict.NONE) {
                    Text(
                        text = cardVerdict.label(isZh),
                        color = ProgressColors.verdictColor(cardVerdict, p.isDark, cs.onSurfaceVariant),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Rounded.MoreHoriz,
                            contentDescription = if (isZh) "更多操作" else "More actions",
                            tint = cs.onSurfaceVariant
                        )
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        // 严格按 3.7 顺序：动作要领、器械设置、挂片、按时间记、部位、删除动作
                        DropdownMenuItem(
                            text = { Text(if (isZh) "动作要领" else "Form Cues") },
                            leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                            onClick = { menuExpanded = false; onShowInfo() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isZh) "器械设置" else "Machine Setup") },
                            leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                            onClick = { menuExpanded = false; onEditSetup() }
                        )
                        if (!isCardio) {
                            if (!isTimed) {
                                DropdownMenuItem(
                                    text = { Text(if (isZh) "挂片" else "Plate Mode") },
                                    leadingIcon = { Icon(Icons.Rounded.FitnessCenter, contentDescription = null) },
                                    onClick = { menuExpanded = false; onConfigurePlates() }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isTimed) (if (isZh) "按次数记" else "Track by Reps")
                                        else (if (isZh) "按时间记" else "Track by Time")
                                    )
                                },
                                leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                                onClick = { menuExpanded = false; onToggleTimedMode(!isTimed) }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (isZh) "部位" else "Muscle Group") },
                            leadingIcon = { Icon(Icons.Rounded.Label, contentDescription = null) },
                            onClick = { menuExpanded = false; onPickPart() }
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

        // 今日目标行：「今天 97.5 kg × 6–8」 + 一行原因小字
        if (targetInfo != null) {
            Spacer(Modifier.height(4.dp))
            val reasonText = if (manualTargetKg != null && manualTargetKg > 0.0) {
                if (isZh) "按你设定的目标重量 · 区间 ${targetInfo.range.text} 次"
                else "Custom target weight · ${targetInfo.range.text} reps"
            } else {
                targetInfo.reason(
                    lastWeight = lastTopInfo?.first,
                    sets = lastTopInfo?.second ?: 0,
                    unit = unitLabel,
                    inLb = inLb,
                    isChinese = isZh
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.surfaceContainerHighest.copy(alpha = 0.55f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = targetInfo.title(unitLabel, inLb, isZh),
                    color = cs.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = reasonText,
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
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
        } else if (isTimed) {
            TimedSetsSection(
                exercise = exercise,
                prevSets = prevSets,
                inLb = inLb,
                activeSetId = activeSetId,
                activeTimedRun = activeTimedRun?.takeIf { it.exId == exercise.localId },
                typedTimedSetIds = typedTimedSetIds,
                staticTimedElapsedSec = staticTimedElapsedSec,
                swipeGroup = swipeGroup,
                onInputFocusChanged = onInputFocusChanged,
                onCycleSetTag = onCycleSetTag,
                onUpdateSet = { si, s ->
                    onMarkTimedTyped(s.localId)
                    onUpdateSet(si, s)
                },
                onStartTimer = onStartTimedSet,
                onResetTimer = onResetTimedSet,
                onStopTimer = onStopTimedSet,
                onToggleSetDone = onToggleSetDone,
                onAddSet = onAddSet,
                onDeleteSet = onDeleteSet
            )
        } else {
            // 列头：组 / 上次 / kg(lb) / 次 / ✓
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (isZh) "组" else "Set",
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(40.dp)
                )
                Text(
                    text = if (isZh) "上次" else "Prev",
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(56.dp)
                )
                Text(
                    text = if (plateCfg != null) (if (isZh) "挂片" else "Plates") else unitLabel,
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (isZh) "次" else "Reps",
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(0.88f)
                )
                Text(
                    text = "✓",
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(48.dp)
                )
            }

            Spacer(Modifier.height(4.dp))

            exercise.sets.forEachIndexed { si, set ->
                key(set.localId) {
                    val prevSet = ProgressJudge.alignedPrevious(si, exercise.sets, prevSets)
                    val isTagged = set.normalizedTag != null
                    val isChecked = set.isDone
                    val isActive = set.localId == activeSetId
                    val setLabel = SetRow.displayLabel(si, exercise.sets)

                    val (wTrend, rTrend) = if (isChecked && !isTagged) {
                        ProgressJudge.setTrends(set, prevSet)
                    } else {
                        Trend.NONE to Trend.NONE
                    }
                    val wDeltaText = if (isChecked && !isTagged && prevSet != null && set.weight > 0.0 && prevSet.weight > 0.0) {
                        ProgressJudge.deltaLabel(set.weight, prevSet.weight, isWeight = true, inLb = inLb)
                    } else ""
                    val rDeltaText = if (isChecked && !isTagged && prevSet != null && set.reps > 0.0 && prevSet.reps > 0.0) {
                        ProgressJudge.deltaLabel(set.reps, prevSet.reps, isWeight = false, inLb = inLb)
                    } else ""

                    val hintWeight = remember(prevSets, si, exercise.sets, inLb) {
                        val h = EntryFlowLogic.prevHint(prevSets, si, exercise.sets, isWeight = true, inLb = inLb)
                        if (h.isNotEmpty()) h
                        else exercise.sets.getOrNull(si - 1)?.w?.takeIf { it.isNotBlank() }?.let { WU.displayStringFromStoredKg(it, inLb) }
                            ?: ""
                    }
                    val hintReps = remember(prevSets, si, exercise.sets, inLb) {
                        val h = EntryFlowLogic.prevHint(prevSets, si, exercise.sets, isWeight = false, inLb = inLb)
                        if (h.isNotEmpty()) h
                        else exercise.sets.getOrNull(si - 1)?.r?.trim()?.takeIf { it.isNotEmpty() } ?: ""
                    }

                    var weightEdit by remember(set.localId, inLb, set.w) {
                        mutableStateOf(WU.displayStringFromStoredKg(set.w, inLb))
                    }
                    var showRowMenu by remember { mutableStateOf(false) }

                    val rowBg = when {
                        isChecked -> ProgressColors.up.copy(alpha = if (p.isDark) 0.14f else 0.10f)
                        else -> Color.Transparent
                    }
                    val rowBorderMod = if (isActive) {
                        Modifier.border(1.5.dp, cs.primary, RoundedCornerShape(14.dp))
                    } else {
                        Modifier
                    }

                    SwipeToDeleteRow(
                        rowId = set.localId,
                        groupState = swipeGroup,
                        enabled = exercise.sets.size > 1,
                        deleteActionLabel = if (isZh) "删除这组" else "Delete set",
                        shape = RoundedCornerShape(14.dp),
                        onDelete = { onDeleteSet(set.localId) },
                        modifier = Modifier.padding(vertical = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(rowBg)
                                .then(rowBorderMod)
                                .alpha(if (isTagged) 0.62f else 1f)
                                .padding(horizontal = 2.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // 固定最小高度 56dp：打勾前后行高严格一致，页面不跳动
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                // 组号：点切换 普通 → W → D → 普通；长按提供非滑动删除入口
                                Box(
                                    modifier = Modifier
                                        .width(40.dp)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .combinedClickable(
                                            onClick = { onCycleSetTag(si) },
                                            onLongClick = {
                                                if (exercise.sets.size > 1) {
                                                    Haptics.tap(view)
                                                    showRowMenu = true
                                                }
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val tagColor = when (set.normalizedTag) {
                                        "W" -> Color(0xFFFF9500)
                                        "D" -> Color(0xFFAF52DE)
                                        else -> if (isActive) cs.primary else cs.onSurfaceVariant
                                    }
                                    Text(
                                        text = setLabel,
                                        color = tagColor,
                                        fontSize = 14.sp,
                                        fontWeight = if (isTagged || isActive) FontWeight.Bold else FontWeight.SemiBold,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                    DropdownMenu(
                                        expanded = showRowMenu,
                                        onDismissRequest = { showRowMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(if (isZh) "删除这组" else "Delete Set", color = cs.error) },
                                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = cs.error) },
                                            onClick = {
                                                showRowMenu = false
                                                onDeleteSet(set.localId)
                                            }
                                        )
                                    }
                                }

                                // 上次：按同标记对齐历史组
                                val prevText = if (prevSet == null) "—" else {
                                    val pw = prevSet.p?.takeIf { it.any { c -> c > 0 } }?.joinToString("/")
                                        ?: WU.displayStringFromStoredKg(prevSet.w, inLb).ifEmpty { "0" }
                                    val pr = prevSet.r.trim().ifEmpty { "0" }
                                    "$pw×$pr"
                                }
                                Text(
                                    text = prevText,
                                    color = cs.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(56.dp),
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )

                                // 重量列（上下排：大数字 + 12sp 差值，固定占用高度避免打勾跳动）
                                if (plateCfg != null) {
                                    val plateSummary = PlateCfg.formatPlates(set.p, plateCfg.pegs)
                                    val dispTotal = WU.displayStringFromStoredKg(set.w, inLb).ifEmpty { "0" }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(cs.surfaceContainerHighest.copy(alpha = if (isChecked) 0.55f else 0.9f))
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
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
                                            text = if (wDeltaText.isNotEmpty()) "$dispTotal ($wDeltaText)" else "$dispTotal $unitLabel",
                                            color = if (wDeltaText.isNotEmpty()) {
                                                ProgressColors.trendColor(wTrend, p.isDark, cs.onSurfaceVariant)
                                            } else cs.onSurfaceVariant,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                    }
                                } else {
                                    SetValueCell(
                                        value = weightEdit,
                                        placeholder = hintWeight.ifEmpty { unitLabel },
                                        deltaText = wDeltaText,
                                        deltaColor = ProgressColors.trendColor(wTrend, p.isDark, cs.onSurfaceVariant),
                                        isChecked = isChecked,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                                        onValueChange = { raw ->
                                            val filtered = WU.filterWeightInput(raw)
                                            weightEdit = filtered
                                            onUpdateSet(si, set.copy(w = WU.storedKgStringFromInput(filtered, inLb)))
                                        },
                                        onDone = { onDoneEditingSet(si, set) },
                                        onFocusChanged = onInputFocusChanged,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                // 次数列（上下排：大数字 + 12sp 差值）
                                SetValueCell(
                                    value = set.r,
                                    placeholder = hintReps.ifEmpty { "—" },
                                    deltaText = rDeltaText,
                                    deltaColor = ProgressColors.trendColor(rTrend, p.isDark, cs.onSurfaceVariant),
                                    isChecked = isChecked,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                                    onValueChange = { raw -> onUpdateSet(si, set.copy(r = WU.filterRepsInput(raw))) },
                                    onDone = { onDoneEditingSet(si, set) },
                                    onFocusChanged = onInputFocusChanged,
                                    modifier = Modifier.weight(0.88f)
                                )

                                // ✓ 打卡列（48dp × 48dp 点击热区）
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { onToggleSetDone(set.localId) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(
                                                if (isChecked) ProgressColors.up
                                                else cs.surfaceContainerHighest.copy(alpha = 0.7f)
                                            )
                                            .then(
                                                if (!isChecked) Modifier.border(
                                                    1.dp,
                                                    if (isActive) cs.primary else cs.outlineVariant,
                                                    RoundedCornerShape(9.dp)
                                                ) else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = if (isZh) "完成这组" else "Complete set",
                                            tint = if (isChecked) Color.White else cs.onSurfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.size(18.dp)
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
                                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, bottom = 2.dp),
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
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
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
 * 固定高度数字单元格（大数字在上 + 12sp 差值在下），打勾前后高度完全一致、只改差值文字颜色不加底色块。
 */
@Composable
private fun SetValueCell(
    value: String,
    placeholder: String,
    deltaText: String,
    deltaColor: Color,
    isChecked: Boolean,
    keyboardOptions: KeyboardOptions,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isChecked) Color.Transparent
                else cs.surfaceContainerHighest.copy(alpha = 0.85f)
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(
                    text = placeholder,
                    color = cs.onSurfaceVariant.copy(alpha = 0.55f),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = keyboardOptions,
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                textStyle = TextStyle(
                    color = cs.onSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    fontFeatureSettings = "tnum"
                ),
                cursorBrush = SolidColor(cs.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onFocusChanged(it.isFocused) }
            )
        }
        // 固定 16dp 高度给差值行，保证打勾前后行高零抖动
        Box(
            modifier = Modifier.height(16.dp),
            contentAlignment = Alignment.Center
        ) {
            if (deltaText.isNotEmpty()) {
                Text(
                    text = deltaText,
                    color = deltaColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

/**
 * 计时动作组表与大圆环计时器（对照 6-log-new.jpg 中图与 iOS TimedSetsView）：
 * - 计时中上方展开圆环、大数字、目标、「重来」「停，记下来」，到目标震动一次继续往上计
 * - 每组右边：没做 = 播放（除非用户亲手输过秒数才显示勾选），计时中 = 停止，做完 = 绿色 ✓
 * - 秒数存在 SetRow.r，显示「1:00」，差值写「+5 秒」
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimedSetsSection(
    exercise: Exercise,
    prevSets: List<SetRow>?,
    inLb: Boolean,
    activeSetId: String?,
    activeTimedRun: ActiveTimedRun?,
    typedTimedSetIds: Set<String>,
    staticTimedElapsedSec: Int? = null,
    swipeGroup: SwipeGroupState,
    onInputFocusChanged: (Boolean) -> Unit,
    onCycleSetTag: (Int) -> Unit,
    onUpdateSet: (Int, SetRow) -> Unit,
    onStartTimer: (String, Int) -> Unit,
    onResetTimer: () -> Unit,
    onStopTimer: () -> Unit,
    onToggleSetDone: (String) -> Unit,
    onAddSet: () -> Unit,
    onDeleteSet: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (activeTimedRun != null) {
            TimedRingCard(
                run = activeTimedRun,
                staticElapsedSec = staticTimedElapsedSec,
                onReset = onResetTimer,
                onStop = onStopTimer
            )
        }

        // 列头：组 / 上次 / 时长 / 操作
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (isZh) "组" else "Set",
                color = cs.onSurfaceVariant,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(40.dp)
            )
            Text(
                text = if (isZh) "上次" else "Prev",
                color = cs.onSurfaceVariant,
                fontSize = 12.sp,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (isZh) "时长 (秒)" else "Duration",
                color = cs.onSurfaceVariant,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(104.dp)
            )
            Spacer(Modifier.width(48.dp))
        }

        exercise.sets.forEachIndexed { si, set ->
            key(set.localId) {
                val prevSet = ProgressJudge.alignedPrevious(si, exercise.sets, prevSets)
                val isTagged = set.normalizedTag != null
                val isChecked = set.isDone
                val isRunningThis = activeTimedRun?.setId == set.localId
                val isActive = set.localId == activeSetId || isRunningThis
                val setLabel = SetRow.displayLabel(si, exercise.sets)
                val targetSec = TimedExercise.resolvedTargetSeconds(si, exercise.sets, prevSet)
                val timedDelta = if (isChecked && !isTagged) TimedExercise.setDelta(set, prevSet, isZh) else null
                val showsCheck = TimedExercise.showsCheckInsteadOfPlay(set, isRunningThis, typedTimedSetIds)
                var showRowMenu by remember { mutableStateOf(false) }

                var liveElapsed by remember(activeTimedRun?.startedWallMs, activeTimedRun?.setId, isRunningThis, staticTimedElapsedSec) {
                    mutableIntStateOf(
                        staticTimedElapsedSec ?: if (isRunningThis && activeTimedRun != null) activeTimedRun.elapsedSeconds() else 0
                    )
                }
                LaunchedEffect(isRunningThis, activeTimedRun?.startedWallMs, staticTimedElapsedSec) {
                    if (staticTimedElapsedSec != null || !isRunningThis || activeTimedRun == null) return@LaunchedEffect
                    while (true) {
                        liveElapsed = activeTimedRun.elapsedSeconds()
                        delay(250L)
                    }
                }

                val rowBg = when {
                    isChecked -> ProgressColors.up.copy(alpha = if (p.isDark) 0.14f else 0.10f)
                    isRunningThis -> cs.primary.copy(alpha = if (p.isDark) 0.14f else 0.08f)
                    else -> Color.Transparent
                }
                val rowBorderMod = if (isActive) {
                    Modifier.border(1.5.dp, cs.primary, RoundedCornerShape(14.dp))
                } else Modifier

                SwipeToDeleteRow(
                    rowId = set.localId,
                    groupState = swipeGroup,
                    enabled = exercise.sets.size > 1 && !isRunningThis,
                    deleteActionLabel = if (isZh) "删除这组" else "Delete set",
                    shape = RoundedCornerShape(14.dp),
                    onDelete = { onDeleteSet(set.localId) },
                    modifier = Modifier.padding(vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(rowBg)
                            .then(rowBorderMod)
                            .alpha(if (isTagged) 0.62f else 1f)
                            .padding(horizontal = 2.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // 组号列
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .combinedClickable(
                                    onClick = { onCycleSetTag(si) },
                                    onLongClick = {
                                        if (exercise.sets.size > 1 && !isRunningThis) {
                                            Haptics.tap(view)
                                            showRowMenu = true
                                        }
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val tagColor = when (set.normalizedTag) {
                                "W" -> Color(0xFFFF9500)
                                "D" -> Color(0xFFAF52DE)
                                else -> if (isActive) cs.primary else cs.onSurfaceVariant
                            }
                            Text(
                                text = setLabel,
                                color = tagColor,
                                fontSize = 14.sp,
                                fontWeight = if (isTagged || isActive) FontWeight.Bold else FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            DropdownMenu(expanded = showRowMenu, onDismissRequest = { showRowMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (isZh) "删除这组" else "Delete Set", color = cs.error) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = cs.error) },
                                    onClick = {
                                        showRowMenu = false
                                        onDeleteSet(set.localId)
                                    }
                                )
                            }
                        }

                        // 上次列
                        Text(
                            text = prevSet?.let { TimedExercise.setLabel(it, inLb) } ?: "—",
                            color = cs.onSurfaceVariant,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )

                        // 时长列（计时中显示实时 mm:ss；完成后显示 mm:ss + 差值；未完成可手动输入秒数）
                        if (isRunningThis) {
                            Column(
                                modifier = Modifier.width(104.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = TimedExercise.text(liveElapsed),
                                    color = cs.primary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                Text(
                                    text = if (isZh) "目标 ${TimedExercise.text(targetSec)}" else "Goal ${TimedExercise.text(targetSec)}",
                                    color = cs.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        } else if (isChecked && TimedExercise.seconds(set) > 0.0) {
                            Column(
                                modifier = Modifier.width(104.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = TimedExercise.text(TimedExercise.seconds(set)),
                                    color = cs.onSurface,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                Box(modifier = Modifier.height(16.dp), contentAlignment = Alignment.Center) {
                                    if (timedDelta != null) {
                                        Text(
                                            text = timedDelta.first,
                                            color = ProgressColors.trendColor(timedDelta.second, p.isDark, cs.onSurfaceVariant),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }
                            }
                        } else {
                            SetValueCell(
                                value = set.r,
                                placeholder = TimedExercise.text(targetSec),
                                deltaText = "",
                                deltaColor = cs.onSurfaceVariant,
                                isChecked = false,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(4)
                                    onUpdateSet(si, set.copy(r = digits))
                                },
                                onDone = {
                                    if (TimedExercise.seconds(set) > 0.0) {
                                        onToggleSetDone(set.localId)
                                    }
                                },
                                onFocusChanged = onInputFocusChanged,
                                modifier = Modifier.width(104.dp)
                            )
                        }

                        // 右边操作按钮（48dp × 48dp）：计时中 = 停止，已打勾 = 绿色 ✓，亲手输过秒数 = 勾选框，其余 = 播放 ▶
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    when {
                                        isRunningThis -> onStopTimer()
                                        isChecked -> onToggleSetDone(set.localId)
                                        showsCheck -> onToggleSetDone(set.localId)
                                        else -> onStartTimer(set.localId, targetSec)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isRunningThis -> Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(ProgressColors.down),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Stop,
                                        contentDescription = if (isZh) "停，记下来" else "Stop and save",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                isChecked -> Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(ProgressColors.up),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = if (isZh) "已完成" else "Completed",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                showsCheck -> Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(cs.surfaceContainerHighest.copy(alpha = 0.7f))
                                        .border(1.dp, cs.primary, RoundedCornerShape(9.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = if (isZh) "完成这组" else "Complete set",
                                        tint = cs.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                else -> Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(cs.primary.copy(alpha = if (p.isDark) 0.22f else 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = if (isZh) "开始计时" else "Start timer",
                                        tint = cs.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        PixelTonalButton(
            text = if (isZh) "加一组" else "Add Set",
            icon = Icons.Rounded.Add,
            height = 38.dp,
            onClick = onAddSet
        )
    }
}

/** 计时中圆环大卡：200dp 圆环 + 大数字 + 目标 + 「重来」「停，记下来」，到目标震动一次继续往上计 */
@Composable
private fun TimedRingCard(
    run: ActiveTimedRun,
    staticElapsedSec: Int? = null,
    onReset: () -> Unit,
    onStop: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    var elapsedSec by remember(run.startedWallMs, run.setId, staticElapsedSec) {
        mutableIntStateOf(staticElapsedSec ?: run.elapsedSeconds())
    }
    var targetVibrated by remember(run.startedWallMs, run.setId) { mutableStateOf(false) }

    LaunchedEffect(run.startedWallMs, run.setId, staticElapsedSec) {
        if (staticElapsedSec != null) return@LaunchedEffect
        while (true) {
            elapsedSec = run.elapsedSeconds()
            delay(200L)
        }
    }

    val target = run.targetSec.coerceAtLeast(1)
    val reached = elapsedSec >= target
    LaunchedEffect(reached, run.startedWallMs) {
        if (reached && !targetVibrated) {
            targetVibrated = true
            Haptics.success(view)
        }
    }

    val progress = (elapsedSec.toFloat() / target.toFloat()).coerceIn(0.01f, 1f)
    val trackColor = cs.onSurface.copy(alpha = 0.10f)
    val ringColor = if (reached) ProgressColors.up else cs.primary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(cs.surfaceContainerHighest.copy(alpha = 0.55f))
            .padding(vertical = 16.dp, horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier.size(188.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = stroke
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = TimedExercise.text(elapsedSec),
                    color = cs.onSurface,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = if (isZh) "目标 ${TimedExercise.text(target)}" else "Goal ${TimedExercise.text(target)}",
                    color = if (reached) ProgressColors.up else cs.onSurfaceVariant,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onReset,
                shape = CircleShape,
                modifier = Modifier
                    .weight(0.9f)
                    .height(48.dp)
            ) {
                Text(if (isZh) "重来" else "Reset", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onStop,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1.5f)
                    .height(48.dp)
            ) {
                Text(if (isZh) "停，记下来" else "Stop & Save", fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
 * 双行组间休息条（3.3）：
 * - 休息中（来自训练触发）：
 *   第一行：「下一组」+ 截断的动作名 + 绝不截断的「97.5 kg × 8」，右边「第 3 组」（全做完写「都练完了，点右上角保存」）
 *   第二行：倒计时、−15s、+15s、跳过
 * - 手动开的休息：只显示第二行
 * - 非休息态：1分 / 1:30 / 2分 / 3分 / 5分 快选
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
    val showTwoLines = timerState.running && timerState.fromTrigger

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(if (showTwoLines) RoundedCornerShape(24.dp) else CircleShape)
            .background(bg)
            .padding(horizontal = 16.dp, vertical = if (showTwoLines) 12.dp else 10.dp)
    ) {
        if (timerState.running) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (timerState.fromTrigger) {
                    val info = timerState.nextInfo()
                    val exDisplay = DataVocab.exerciseDisplayName(info.displayExercise, isZh)
                    val targetLine = info.targetLine(isZh)
                    val badge = info.setBadgeText(isZh)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (timerState.allSetsDone) {
                            Text(
                                text = if (isZh) "都练完了，点右上角保存" else "All sets done, tap Save",
                                color = fg,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isZh) "下一组" else "Next",
                                    color = fg.copy(alpha = 0.72f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    softWrap = false
                                )
                                if (exDisplay.isNotEmpty()) {
                                    Text(
                                        text = exDisplay,
                                        color = fg,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                if (targetLine.isNotEmpty()) {
                                    Text(
                                        text = targetLine,
                                        color = fg,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                            if (badge.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = badge,
                                    color = fg.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }
                }

                // 第二行：倒计时、−15s、+15s、跳过
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = timerState.formatted,
                        color = fg,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RestActionPill("${DeltaCalc.MINUS}15s", fg) { onAdjust(-15) }
                        RestActionPill("+15s", fg) { onAdjust(15) }
                        RestActionPill(if (isZh) "跳过" else "Skip", fg) { onStop() }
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
            .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
            .clip(CircleShape)
            .background(fg.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
