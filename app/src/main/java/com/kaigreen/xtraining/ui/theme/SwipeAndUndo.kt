package com.kaigreen.xtraining.ui.theme

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.ProgressColors
import com.kaigreen.xtraining.ui.globe.GlobeLandLoader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 左滑删除状态判定纯函数（可单测）：
 * - 手势被系统取消/打断（wasCancelled = true）永远收回 CLOSE，绝不误删
 * - 滑过行宽 55% 直接删除 DELETE
 * - 滑过 revealWidth 的一半停在露出删除按钮 OPEN
 */
object SwipeToDeleteMath {
    const val DELETE_THRESHOLD_RATIO: Float = 0.55f

    enum class Outcome { CLOSE, OPEN, DELETE }

    fun resolveEnd(
        offsetX: Float,
        rowWidthPx: Float,
        revealWidthPx: Float,
        wasCancelled: Boolean
    ): Outcome {
        if (wasCancelled) return Outcome.CLOSE
        val dragged = -offsetX
        if (rowWidthPx > 0f && dragged >= rowWidthPx * DELETE_THRESHOLD_RATIO) {
            return Outcome.DELETE
        }
        if (dragged >= revealWidthPx * 0.5f) {
            return Outcome.OPEN
        }
        return Outcome.CLOSE
    }

    fun crossedDeleteThreshold(prevOffsetX: Float, newOffsetX: Float, rowWidthPx: Float): Boolean {
        if (rowWidthPx <= 0f) return false
        val threshold = rowWidthPx * DELETE_THRESHOLD_RATIO
        return (-prevOffsetX) < threshold && (-newOffsetX) >= threshold
    }
}

/** 同屏左滑协调器：保证同一时间只有一行处于展开状态，滚动或点别处自动收回 */
class SwipeGroupState {
    var openRowId by mutableStateOf<String?>(null)
        private set

    fun open(id: String) {
        openRowId = id
    }

    fun close(id: String? = null) {
        if (id == null || openRowId == id) {
            openRowId = null
        }
    }
}

@Composable
fun rememberSwipeGroupState(): SwipeGroupState = remember { SwipeGroupState() }

/**
 * 通用左滑删除容器（PR 3 记录页与 PR 6 饮食/食物库/补剂/体重共用）：
 * - 仅在明显横向左滑（|dx| > |dy| * 1.5 且向左）时接管，绝不与竖向滚动或长按拖动排序冲突
 * - 滑过 55% 震一下并直接删除；手势被打断只收回不删
 * - 为 TalkBack 提供「删除」无障碍操作
 */
@Composable
fun SwipeToDeleteRow(
    rowId: String,
    groupState: SwipeGroupState,
    enabled: Boolean = true,
    deleteActionLabel: String? = null,
    shape: Shape = RoundedCornerShape(14.dp),
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val revealWidthPx = with(density) { 80.dp.toPx() }
    val offsetX = remember(rowId) { Animatable(0f) }
    var rowWidthPx by remember { mutableFloatStateOf(0f) }
    val currentOnDelete by rememberUpdatedState(onDelete)
    val labelText = deleteActionLabel ?: if (isZh) "删除" else "Delete"

    LaunchedEffect(groupState.openRowId) {
        if (groupState.openRowId != rowId && offsetX.value < -1f) {
            offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { rowWidthPx = it.width.toFloat() }
            .clip(shape)
            .semantics {
                if (enabled) {
                    customActions = listOf(
                        CustomAccessibilityAction(label = labelText) {
                            currentOnDelete()
                            true
                        }
                    )
                }
            }
    ) {
        // 底层红色删除操作区
        if (offsetX.value < -1f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(ProgressColors.down),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .width(80.dp)
                        .fillMaxHeight()
                        .clickable {
                            Haptics.warning(view)
                            groupState.close(rowId)
                            currentOnDelete()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isZh) "删除" else "Delete",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 前景行内容
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(rowId, enabled, rowWidthPx) {
                    if (!enabled) return@pointerInput
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pointerId = down.id
                        var totalDx = 0f
                        var totalDy = 0f
                        var trackingHorizontal = false
                        var cancelled = false
                        val startOffset = offsetX.value

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null) {
                                cancelled = true
                                break
                            }
                            if (!change.pressed) {
                                // 系统取消手势（来电、系统手势接管）时 Compose 补发的抬手事件是已消费的，不能当成松手
                                if (change.isConsumed) cancelled = true
                                break
                            }
                            if (change.isConsumed) {
                                cancelled = true
                                break
                            }
                            val delta = change.positionChange()
                            totalDx += delta.x
                            totalDy += delta.y

                            if (!trackingHorizontal) {
                                if (abs(totalDy) > slop && abs(totalDy) >= abs(totalDx)) {
                                    // 竖向滚动优先，让出事件并收回已打开的行
                                    if (groupState.openRowId != null) groupState.close()
                                    cancelled = true
                                    break
                                }
                                if (abs(totalDx) > slop && abs(totalDx) > abs(totalDy) * 1.5f) {
                                    if (totalDx < 0f || startOffset < -1f) {
                                        trackingHorizontal = true
                                        groupState.open(rowId)
                                    } else {
                                        cancelled = true
                                        break
                                    }
                                }
                            }

                            if (trackingHorizontal) {
                                change.consume()
                                val prev = offsetX.value
                                val maxDrag = if (rowWidthPx > 0f) -rowWidthPx * 0.72f else -revealWidthPx * 2f
                                val next = (prev + delta.x).coerceIn(maxDrag, 0f)
                                if (SwipeToDeleteMath.crossedDeleteThreshold(prev, next, rowWidthPx)) {
                                    Haptics.tap(view)
                                }
                                scope.launch { offsetX.snapTo(next) }
                            }
                        }

                        if (trackingHorizontal) {
                            val outcome = SwipeToDeleteMath.resolveEnd(
                                offsetX = offsetX.value,
                                rowWidthPx = rowWidthPx,
                                revealWidthPx = revealWidthPx,
                                wasCancelled = cancelled
                            )
                            when (outcome) {
                                SwipeToDeleteMath.Outcome.DELETE -> {
                                    groupState.close(rowId)
                                    scope.launch {
                                        offsetX.snapTo(0f)
                                        currentOnDelete()
                                    }
                                }
                                SwipeToDeleteMath.Outcome.OPEN -> {
                                    groupState.open(rowId)
                                    scope.launch {
                                        offsetX.animateTo(-revealWidthPx, spring(stiffness = Spring.StiffnessMediumLow))
                                    }
                                }
                                SwipeToDeleteMath.Outcome.CLOSE -> {
                                    groupState.close(rowId)
                                    scope.launch {
                                        offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            content()
        }
    }
}

/** 通用撤销项（PR 3 记录页与 PR 5/6 喝水、补剂、饮食、体重共用） */
data class UndoItem(
    val id: String = UUID.randomUUID().toString(),
    val message: String,
    val restore: () -> Unit
)

/** 底部浮动撤销胶囊：5 秒自动消失（开启 TalkBack 时 10 秒），系统减弱动画时仅淡入淡出 */
@Composable
fun UndoBar(
    item: UndoItem?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val context = LocalContext.current
    val view = LocalView.current
    val reduceMotion = remember(context) { GlobeLandLoader.isReduceMotion(context) }

    val durationMs = remember(context, item?.id) {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        if (am?.isTouchExplorationEnabled == true) 10_000L else 5_000L
    }

    LaunchedEffect(item?.id) {
        if (item == null) return@LaunchedEffect
        delay(durationMs)
        onDismiss()
    }

    AnimatedVisibility(
        visible = item != null,
        enter = if (reduceMotion) fadeIn(tween(180)) else fadeIn(tween(200)) + slideInVertically { it / 2 },
        exit = if (reduceMotion) fadeOut(tween(160)) else fadeOut(tween(180)) + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        item?.let { current ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .shadow(if (p.isDark) 10.dp else 6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(if (p.isDark) cs.surfaceContainerHighest else Color.White)
                    .border(0.5.dp, cs.outlineVariant, CircleShape)
                    .padding(start = 18.dp, end = 6.dp)
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = current.message,
                    color = cs.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .clickable {
                            Haptics.tap(view)
                            val restoreAction = current.restore
                            onDismiss()
                            restoreAction()
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isZh) "撤销" else "Undo",
                        color = cs.primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
