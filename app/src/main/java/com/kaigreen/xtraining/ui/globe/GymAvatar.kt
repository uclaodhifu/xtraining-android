package com.kaigreen.xtraining.ui.globe

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kaigreen.xtraining.data.globe.GymApi
import kotlin.math.abs

/**
 * 健身房圆形头像（1:1 对齐 iOS GymAvatar）：
 * - 有封面 URL 时走 GymApi.img 改写并异步加载
 * - 无封面时按 seed 稳定哈希匹配 6 套渐变 + 哑铃图标
 * - ring = true 时外圈加暖色渐变光环
 */
object GymAvatarPalettes {
    val palettes: List<List<Color>> = listOf(
        listOf(Color(0xFFFF7A00), Color(0xFFE03131)),
        listOf(Color(0xFF0A84FF), Color(0xFF5E5CE6)),
        listOf(Color(0xFF2F9E44), Color(0xFF94D82D)),
        listOf(Color(0xFF8134AF), Color(0xFFDD2A7B)),
        listOf(Color(0xFF2B2D42), Color(0xFF5C677D)),
        listOf(Color(0xFF12B886), Color(0xFF1098AD))
    )

    fun seedFor(id: String?, name: String): String =
        id?.trim()?.takeIf { it.isNotEmpty() } ?: name

    fun palette(seed: String): List<Color> {
        var h = 7
        for (ch in seed) {
            h = (h * 31 + ch.code) % 100003
        }
        return palettes[abs(h) % palettes.size]
    }
}

@Composable
fun GymAvatar(
    url: String?,
    seed: String,
    size: Dp,
    ring: Boolean = false,
    ringBackground: Color = MaterialTheme.colorScheme.surfaceContainer,
    localBytes: ByteArray? = null,
    modifier: Modifier = Modifier
) {
    val colors = remember(seed) { GymAvatarPalettes.palette(seed) }
    val rewrittenUrl = remember(url) { url?.trim()?.takeIf { it.isNotEmpty() }?.let { GymApi.img(it) } }
    val localBitmap = remember(localBytes) {
        localBytes?.takeIf { it.isNotEmpty() }?.let {
            runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull()
        }
    }

    val core: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Brush.linearGradient(colors)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.FitnessCenter,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size * 0.40f)
            )
            if (localBitmap != null) {
                Image(
                    bitmap = localBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            } else if (rewrittenUrl != null) {
                AsyncImage(
                    model = rewrittenUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
        }
    }

    if (ring) {
        val pad = (size * 0.055f).coerceAtLeast(2.dp)
        Box(
            modifier = modifier
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFFF58529), Color(0xFFDD2A7B), Color(0xFF8134AF))
                    )
                )
                .padding(pad)
                .clip(CircleShape)
                .background(ringBackground)
                .padding(pad),
            contentAlignment = Alignment.Center
        ) {
            core()
        }
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            core()
        }
    }
}
