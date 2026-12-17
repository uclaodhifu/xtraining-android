package com.kaigreen.xtraining.ui.globe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.globe.GlobeHomeCardLogic
import com.kaigreen.xtraining.data.globe.GlobeProj
import com.kaigreen.xtraining.data.globe.GymState
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.delay

/**
 * 首页「打卡地球」卡（放渐变大 X 卡下方、数据格子上方，对齐效果图 ① 与需求第 5 节）：
 * - M3 surfaceContainer 卡片，28dp 圆角
 * - 左 56dp 小地球缩略图（每秒 8° 缓慢自转，最多 30 个光点；滚动中、不可见或系统减少动画开启时暂停）
 * - 右 Tonal 圆形图标按钮 public；有常去健身房新打卡时显示小红点
 */
@Composable
fun GlobeHomeCard(
    gymState: GymState,
    paused: Boolean,
    onOpenGlobe: () -> Unit,
    modifier: Modifier = Modifier,
    staticSpinDeg: Double? = null
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current

    val landPolys = remember(context) { GlobeLandLoader.load(context) }
    val reduceMotion = remember(context) { GlobeLandLoader.isReduceMotion(context) }
    val dots = remember(gymState.world) {
        gymState.world?.gyms.orEmpty().take(30).map { it.lon to it.lat }
    }

    var spinDeg by remember { mutableDoubleStateOf(staticSpinDeg ?: 0.0) }
    val shouldAnimate = staticSpinDeg == null && !paused && !reduceMotion

    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) return@LaunchedEffect
        var lastNs = System.nanoTime()
        while (true) {
            delay(100L) // 10fps 极省电
            val nowNs = System.nanoTime()
            val dtSec = ((nowNs - lastNs).coerceIn(0L, 500_000_000L)) / 1_000_000_000.0
            lastNs = nowNs
            spinDeg = (spinDeg + dtSec * 8.0) % 360.0
        }
    }

    val effectiveSpin = staticSpinDeg ?: if (reduceMotion) 0.0 else spinDeg
    val thumbSizeDp = 56.dp
    val thumbPx = with(density) { thumbSizeDp.toPx().toDouble() }
    val proj = GlobeProj(
        lon0 = 112.0 - effectiveSpin,
        lat0 = 25.0,
        r = thumbPx / 2.0,
        cx = thumbPx / 2.0,
        cy = thumbPx / 2.0
    )

    val subtitle = GlobeHomeCardLogic.subtitle(
        world = gymState.world,
        hasLastGym = gymState.lastGym != null,
        myGymWeek = gymState.myGymWeek,
        isChinese = isZh
    )

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 28.dp,
        padding = 14.dp,
        onClick = {
            Haptics.tap(view)
            onOpenGlobe()
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 左 56dp 小地球缩略图 + 新打卡小红点
            Box(
                modifier = Modifier.size(thumbSizeDp),
                contentAlignment = Alignment.Center
            ) {
                GlobeBallCanvas(
                    proj = proj,
                    landPolys = landPolys,
                    dots = dots,
                    small = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                )
                if (gymState.hasNew) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 1.dp, y = (-1).dp)
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF3B30))
                            .border(2.dp, cs.surfaceContainer, CircleShape)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = if (isZh) "打卡地球" else "Gym Globe",
                    color = cs.onSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = cs.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FilledTonalIconButton(
                onClick = {
                    Haptics.tap(view)
                    onOpenGlobe()
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = if (isZh) "打开打卡地球" else "Open Gym Globe",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
