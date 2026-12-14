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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * 顶部淡环境光背板（严格对齐 ui-rules.md 规则 1：夜间纯黑、白天 #F4F3F7 + 顶部极淡环境光）
 */
@Composable
fun AmbientBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val p = LocalXtPalette.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(p.bg)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
        ) {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(p.ambientMint, Color.Transparent),
                    center = Offset(size.width * 0.16f, size.height * 0.08f),
                    radius = size.width * 0.72f
                ),
                topLeft = Offset(-size.width * 0.25f, -size.height * 0.35f),
                size = Size(size.width * 0.95f, size.height * 1.15f)
            )
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(p.ambientCream, Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.10f),
                    radius = size.width * 0.72f
                ),
                topLeft = Offset(size.width * 0.25f, -size.height * 0.32f),
                size = Size(size.width * 0.95f, size.height * 1.15f)
            )
        }
        content()
    }
}

/**
 * 苹果风玻璃/实色主卡片（圆角 28dp，0.5dp 描边，顶部 1dp 柔和玻璃高光）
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
    val p = LocalXtPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val bg = surfaceColor ?: p.card
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Column(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(width = 0.5.dp, color = p.cardBorder, shape = shape)
            .then(clickMod)
            .padding(padding),
        content = content
    )
}

@Composable
fun GlassDivider(modifier: Modifier = Modifier) {
    val p = LocalXtPalette.current
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.5.dp,
        color = p.divider
    )
}

@Composable
fun AccentCapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val p = LocalXtPalette.current
    val bgColor = if (enabled) p.accent else p.accent.copy(alpha = 0.4f)
    Box(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .background(bgColor)
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.35f), Color.Transparent)
                ),
                shape = CircleShape
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 20.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = p.onAccent, modifier = Modifier.size(18.dp))
            }
            Text(
                text = text,
                color = p.onAccent,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GlassPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentWhenSelected: Boolean = true,
    icon: ImageVector? = null
) {
    val p = LocalXtPalette.current
    val bg = when {
        selected && accentWhenSelected -> p.accent
        selected -> if (p.isDark) Color.White else Color.Black
        else -> if (p.isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.055f)
    }
    val fg = when {
        selected && accentWhenSelected -> p.onAccent
        selected -> if (p.isDark) Color.Black else Color.White
        else -> p.textPrimary
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(0.5.dp, p.cardBorder, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = text,
            color = fg,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 首页左上 XTRAINING 字标（红色渐变斜体 X + 粗体字距 TRAINING）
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
            style = androidx.compose.ui.text.TextStyle(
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
 * 液态玻璃浮动底栏：
 * - Android 12+ 使用 RenderEffect 模糊背板，Android 9-11 退化为高质感半透明玻璃
 * - 支持水平拖动手势实时滑动选中胶囊 + 弹簧动画切页
 */
@Composable
fun FloatingGlassBottomBar(
    items: List<NavTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalXtPalette.current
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
                            onSelect(target)
                        },
                        onDragCancel = {
                            dragging = false
                        }
                    )
                }
        ) {
            // 玻璃模糊层（Android 12+ RenderEffect，以下退化为半透明玻璃）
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

            // 玻璃描边与顶部 1dp 高光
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

            // 可拖动弹簧高亮胶囊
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

            // 5 个图标与文案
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
                                detectTapGestures { onSelect(idx) }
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

/**
 * 共享训练强度条（5 色渐变轨道 + 白色描边圆点）
 */
@Composable
fun WorkoutIntensityBar(
    score: Float,
    modifier: Modifier = Modifier
) {
    val isZh = LocalIsChinese.current
    val p = LocalXtPalette.current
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

/** 迷你折线图（用于身体数据体重卡） */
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

/** 迷你柱状图（用于 7 天组数/PR/睡眠卡） */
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
