package com.kaigreen.xtraining.ui.theme

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Pixel Material 3 页面纯色背景容器（不加装饰性渐变光晕）
 */
@Composable
fun AmbientBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        content = content
    )
}

/**
 * Pixel Material 3 卡片：surfaceContainer 色调底、圆角 28dp、无描边无阴影
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    padding: Dp = 16.dp,
    surfaceColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val bg = surfaceColor ?: MaterialTheme.colorScheme.surfaceContainer
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Column(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .then(clickMod)
            .padding(padding),
        content = content
    )
}

/** Pixel M3 卡内 1dp outlineVariant 分隔线 */
@Composable
fun GlassDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

/** Pixel M3 Filled 主操作按钮（例如「完成」） */
@Composable
fun AccentCapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(height),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Pixel M3 Tonal 次要操作按钮（例如「加一组」） */
@Composable
fun PixelTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(height),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Pixel M3 Outlined 整行入口按钮（例如「添加动作」） */
@Composable
fun PixelOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    icon: ImageVector? = null
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(height),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Pixel M3 FilterChip（选中时左侧出现 ✓ 勾选图标） */
@Composable
fun PixelFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val view = LocalView.current
    FilterChip(
        selected = selected,
        onClick = {
            Haptics.tap(view)
            onClick()
        },
        modifier = modifier,
        label = {
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = when {
            selected -> {
                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
            }
            icon != null -> {
                { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) }
            }
            else -> null
        },
        shape = RoundedCornerShape(12.dp)
    )
}

/** 兼容原名：改为 Pixel M3 Tonal / PrimaryContainer 胶囊，无描边 */
@Composable
fun GlassPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentWhenSelected: Boolean = true,
    icon: ImageVector? = null
) {
    val cs = MaterialTheme.colorScheme
    val bg = when {
        selected && accentWhenSelected -> cs.primaryContainer
        selected -> cs.secondaryContainer
        else -> cs.surfaceContainerHigh
    }
    val fg = when {
        selected && accentWhenSelected -> cs.onPrimaryContainer
        selected -> cs.onSecondaryContainer
        else -> cs.onSurfaceVariant
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (selected && accentWhenSelected && icon == null) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = text,
            color = fg,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Pixel M3 SingleChoiceSegmentedButtonRow 封装（用于榜单/排序/模式切换） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixelSegmentedRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { idx, label ->
            SegmentedButton(
                selected = idx == selectedIndex,
                onClick = {
                    if (idx != selectedIndex) Haptics.tap(view)
                    onSelect(idx)
                },
                shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size)
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = if (idx == selectedIndex) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Pixel M3 Filled TextField 风格数字格：上圆角 12dp、底部 1.5dp 指示线，聚焦变主题色
 */
@Composable
fun PixelFilledNumberField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    val cs = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 2.dp, bottomEnd = 2.dp)

    Column(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(cs.surfaceContainerHighest)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = cs.onSurfaceVariant.copy(alpha = 0.6f),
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
                    color = cs.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    fontFeatureSettings = "tnum"
                ),
                cursorBrush = SolidColor(cs.primary),
                keyboardOptions = keyboardOptions,
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (focused) 2.dp else 1.dp)
                .background(if (focused) cs.primary else cs.outline)
        )
    }
}

/**
 * 首页左上 XTRAINING 字标（沿用 1.0，一像素不动）
 */
@Composable
fun XLogoHeader(modifier: Modifier = Modifier) {
    val p = LocalXtPalette.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "X",
            style = TextStyle(
                brush = XtColors.HeroXGradient,
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic
            )
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = "TRAINING",
            color = p.textPrimary,
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.1.sp
        )
    }
}

data class NavTabItem(
    val index: Int,
    val label: String,
    val icon: ImageVector
)

/**
 * 液态玻璃浮动底栏（沿用 1.0 样式与交互不变，补充切换触感震动）
 */
@Composable
fun FloatingGlassBottomBar(
    items: List<NavTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalXtPalette.current
    val view = LocalView.current
    val density = LocalDensity.current
    var barWidthPx by remember { mutableIntStateOf(1) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(selectedIndex.toFloat()) }

    LaunchedEffect(selectedIndex, dragging) {
        if (!dragging) {
            dragFraction = selectedIndex.toFloat()
        }
    }

    val animatedIndex by animateFloatAsState(
        targetValue = if (dragging) dragFraction else selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glass_tab_pill"
    )

    val shape = CircleShape
    val glassFill = if (p.isDark) Color(0xFF1A1A1E).copy(alpha = 0.84f) else Color(0xFFFFFFFF).copy(alpha = 0.88f)
    val glassBorder = if (p.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
    val pillFill = if (p.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.07f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(
                    elevation = if (p.isDark) 18.dp else 12.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (p.isDark) 0.55f else 0.12f),
                    spotColor = Color.Black.copy(alpha = if (p.isDark) 0.55f else 0.12f)
                )
                .clip(shape)
                .onSizeChanged { barWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(items.size) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            val slotW = barWidthPx.toFloat() / items.size
                            dragFraction = ((offset.x / slotW) - 0.5f).coerceIn(0f, (items.size - 1).toFloat())
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val slotW = barWidthPx.toFloat() / items.size
                            dragFraction = ((change.position.x / slotW) - 0.5f).coerceIn(0f, (items.size - 1).toFloat())
                        },
                        onDragEnd = {
                            val target = dragFraction.roundToInt().coerceIn(0, items.lastIndex)
                            dragging = false
                            if (target != selectedIndex) Haptics.tap(view)
                            onSelect(target)
                        },
                        onDragCancel = {
                            dragging = false
                        }
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            renderEffect = RenderEffect.createBlurEffect(24f, 24f, Shader.TileMode.CLAMP).asComposeRenderEffect()
                        }
                    }
                    .background(glassFill)
            )

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (p.isDark) 0.12f else 0.45f),
                                Color.Transparent
                            )
                        )
                    )
                    .border(0.75.dp, glassBorder, shape)
            )

            val padPx = with(density) { 5.dp.toPx() }
            val innerW = (barWidthPx - padPx * 2).coerceAtLeast(1f)
            val slotW = innerW / items.size
            val pillOffsetX = (padPx + animatedIndex * slotW).roundToInt()
            val pillWidthDp = with(density) { slotW.toDp() }

            Box(
                modifier = Modifier
                    .offset { IntOffset(pillOffsetX, 0) }
                    .padding(vertical = 5.dp)
                    .width(pillWidthDp)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(pillFill)
                    .border(
                        width = 0.5.dp,
                        color = if (p.isDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.75f),
                        shape = CircleShape
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val activeDisplayIdx = if (dragging) dragFraction.roundToInt() else selectedIndex
                items.forEachIndexed { idx, item ->
                    val isSelected = idx == activeDisplayIdx
                    val tint = if (isSelected) p.accent else p.textSecondary
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pointerInput(idx) {
                                detectTapGestures {
                                    if (idx != selectedIndex) Haptics.tap(view)
                                    onSelect(idx)
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            color = tint,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WorkoutIntensityBar(
    score: Float,
    modifier: Modifier = Modifier
) {
    val isZh = LocalIsChinese.current
    val clamped = score.coerceIn(0.08f, 0.96f)
    val (label, dotColor) = when {
        clamped < 0.35f -> (if (isZh) "轻松" else "Light") to Color(0xFF30D158)
        clamped < 0.62f -> (if (isZh) "中等" else "Moderate") to Color(0xFFF59E0B)
        clamped < 0.84f -> (if (isZh) "高强度" else "Hard") to Color(0xFFFF7A2F)
        else -> (if (isZh) "练爆了" else "All-Out") to Color(0xFFFF3B30)
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(14.dp)
        ) {
            val trackH = 5.dp.toPx()
            val cy = size.height / 2f
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(
                        Color(0xFF38BDF8),
                        Color(0xFF30D158),
                        Color(0xFFFFD60A),
                        Color(0xFFFF7A2F),
                        Color(0xFFFF3B30)
                    )
                ),
                topLeft = Offset(0f, cy - trackH / 2f),
                size = Size(size.width, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
            val cx = (size.width * clamped).coerceIn(7.dp.toPx(), size.width - 7.dp.toPx())
            drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = dotColor, radius = 4.dp.toPx(), center = Offset(cx, cy))
        }
        Text(
            text = label,
            color = dotColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun MiniSparkline(
    values: List<Double>,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 58.dp, height = 24.dp)) {
        if (values.size < 2) return@Canvas
        val minV = values.min()
        val maxV = values.max()
        val span = (maxV - minV).takeIf { it > 1e-6 } ?: 1.0
        val stepX = size.width / (values.size - 1)
        val path = Path()
        var lastPt = Offset.Zero
        values.forEachIndexed { idx, v ->
            val x = idx * stepX
            val norm = ((v - minV) / span).toFloat()
            val y = size.height - 4.dp.toPx() - norm * (size.height - 8.dp.toPx())
            val pt = Offset(x, y)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            lastPt = pt
        }
        drawPath(path, color = color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color = color, radius = 3.2.dp.toPx(), center = lastPt)
    }
}

@Composable
fun MiniBarSpark(
    values: List<Double>,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 58.dp, height = 24.dp)) {
        if (values.isEmpty()) return@Canvas
        val maxV = values.max().coerceAtLeast(1.0)
        val barW = 5.dp.toPx()
        val gap = if (values.size > 1) (size.width - barW * values.size) / (values.size - 1) else 0f
        values.forEachIndexed { idx, v ->
            val h = ((v / maxV).toFloat() * size.height).coerceAtLeast(3.dp.toPx())
            val x = idx * (barW + gap)
            val isLast = idx == values.lastIndex
            drawRoundRect(
                color = if (isLast) color else color.copy(alpha = 0.28f),
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}
