package com.kaigreen.xtraining.ui.globe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kaigreen.xtraining.model.LiftKind
import com.kaigreen.xtraining.model.LifterChar
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor
import kotlin.math.min

/**
 * 像素风打卡小人（1:1 完整移植 iOS PixelLifter.swift）：
 * - 28×30 像素格（画布 x: -1..29, y: -4..30），自动 4 邻域 #1D1B2E 描边
 * - 6 个人物（Ace / Maya / Titan / Cap / Panda / Bot，另兼容 iOS 远程 blogger）× 6 种动作
 * - 跑步 6 帧/秒，其他动作 3 帧/秒，带地面阴影；系统开启减少动画时静帧展示
 */
object PixelArt {
    private const val OL: Int = 0x1D1B2E
    private const val SKIN: Int = 0xFFD8B5
    private const val MIN_X = -1
    private const val MAX_X = 29
    private const val MIN_Y = -4
    private const val MAX_Y = 30

    data class Px(val x: Int, val y: Int, val color: Color)

    private data class GridPos(val x: Int, val y: Int)

    private class Grid {
        val pixels = HashMap<GridPos, Int>(512)
        var ox = 2
        var oy = 0

        fun r(x: Int, y: Int, w: Int, h: Int, c: Int) {
            if (w <= 0 || h <= 0) return
            for (i in x until (x + w)) {
                for (j in y until (y + h)) {
                    pixels[GridPos(i + ox, j + oy)] = c
                }
            }
        }

        fun d(x: Int, y: Int, c: Int) {
            pixels[GridPos(x + ox, y + oy)] = c
        }

        fun outline() {
            val add = HashMap<GridPos, Int>(256)
            for (q in pixels.keys) {
                val n1 = GridPos(q.x + 1, q.y)
                if (n1 !in pixels) add[n1] = OL
                val n2 = GridPos(q.x - 1, q.y)
                if (n2 !in pixels) add[n2] = OL
                val n3 = GridPos(q.x, q.y + 1)
                if (n3 !in pixels) add[n3] = OL
                val n4 = GridPos(q.x, q.y - 1)
                if (n4 !in pixels) add[n4] = OL
            }
            for ((k, v) in add) {
                pixels.putIfAbsent(k, v)
            }
        }
    }

    private data class Look(val shirt: Int, val pants: Int, val sole: Int, val arm: Int, val big: Int)

    private enum class Sig { DOUBLE, HIP, PEACE, SELFIE }

    private val spriteCache = ConcurrentHashMap<String, List<Px>>()

    fun sprite(char: LifterChar, kind: LiftKind, frame: Int): List<Px> {
        val f = frame and 1
        val key = "${char.rawValue}-${kind.ordinal}-$f"
        spriteCache[key]?.let { return it }
        val g = Grid()
        draw(g, char, kind, f)
        g.outline()
        val list = g.pixels.entries.map { (pos, rgb) ->
            Px(pos.x, pos.y, Color(0xFF000000L or rgb.toLong()))
        }
        spriteCache[key] = list
        return list
    }

    fun DrawScope.drawLifter(
        char: LifterChar,
        kind: LiftKind,
        timeSec: Double,
        reduceMotion: Boolean = false
    ) {
        val fps = if (kind == LiftKind.RUN) 6.0 else 3.0
        val f = if (reduceMotion) 0 else (floor(timeSec * fps).toInt() and 1)

        val gw = (MAX_X - MIN_X).toFloat()
        val gh = (MAX_Y - MIN_Y).toFloat()
        val k = min(size.width / gw, size.height / gh)
        val ox = (size.width - gw * k) / 2f - MIN_X * k
        val oy = (size.height - gh * k) - MIN_Y * k

        // 地面阴影（跳起时变小）
        val sw = if (kind == LiftKind.JUMP && f == 1) 9f else 13f
        drawRect(
            color = Color.Black.copy(alpha = 0.22f),
            topLeft = Offset(ox + (16f - sw / 2f) * k, oy + 28f * k),
            size = Size(sw * k, k)
        )

        val eps = k * 0.05f // 微小重叠防止抗锯齿格子缝
        val cellSize = Size(k + eps, k + eps)
        val list = sprite(char, kind, f)
        for (idx in list.indices) {
            val p = list[idx]
            drawRect(
                color = p.color,
                topLeft = Offset(ox + p.x * k, oy + p.y * k),
                size = cellSize
            )
        }
    }

    private fun dark(c: Int, k: Double = 0.72): Int {
        val r = (((c ushr 16) and 0xFF) * k).toInt().coerceIn(0, 255)
        val g = (((c ushr 8) and 0xFF) * k).toInt().coerceIn(0, 255)
        val b = ((c and 0xFF) * k).toInt().coerceIn(0, 255)
        return (r shl 16) or (g shl 8) or b
    }

    private fun light(c: Int, k: Double = 0.35): Int {
        fun m(v: Int): Int = (v + (255 - v) * k).toInt().coerceIn(0, 255)
        return (m((c ushr 16) and 0xFF) shl 16) or (m((c ushr 8) and 0xFF) shl 8) or m(c and 0xFF)
    }

    private fun look(c: LifterChar): Look = when (c) {
        LifterChar.BOY -> Look(0xFF7A00, 0x2B2D42, 0xFF7A00, SKIN, 0)
        LifterChar.GIRL -> Look(0xE64980, 0x343A40, 0xE64980, SKIN, 0)
        LifterChar.BALD -> Look(0x2F9E44, 0x212529, 0x2F9E44, 0xF2C39B, 1)
        LifterChar.CAP -> Look(0xFAB005, 0x1864AB, 0x1864AB, SKIN, 0)
        LifterChar.PANDA -> Look(0x222222, 0x222222, 0x51CF66, 0x333333, 0)
        LifterChar.ROBOT -> Look(0xADB5BD, 0x495057, 0x4DD4FF, 0xCED4DA, 0)
        LifterChar.BLOGGER -> Look(0x1A1A1A, 0x3A3A3C, 0xFF3B5C, 0xE9B48A, 1)
    }

    private fun sig(c: LifterChar): Sig = when (c) {
        LifterChar.GIRL -> Sig.HIP
        LifterChar.CAP -> Sig.PEACE
        LifterChar.BLOGGER -> Sig.SELFIE
        else -> Sig.DOUBLE
    }

    private fun draw(g: Grid, c: LifterChar, k: LiftKind, f: Int) {
        val L = look(c)
        val A = L.arm
        val P = L.pants
        val T = L.shirt
        val b = L.big
        var dy = 0
        var jump = 0

        fun shoe(x: Int, y: Int) {
            g.r(x, y, 4, 2, 0xFFFFFF)
            g.r(x, y + 1, 4, 1, L.sole)
        }

        fun legsStand() {
            g.r(9, 21, 2, 4, P); g.r(13, 21, 2, 4, P)
            g.r(10, 21, 1, 4, dark(P, 0.8)); g.r(14, 21, 1, 4, dark(P, 0.8))
            shoe(7, 25); shoe(13, 25)
        }

        // 腿 + 鞋
        when (k) {
            LiftKind.SQUAT -> {
                if (f == 1) {
                    dy = 3
                    g.r(7, 23, 4, 2, P); g.r(13, 23, 4, 2, P); g.r(10, 23, 1, 2, dark(P, 0.8))
                    shoe(5, 25); shoe(15, 25)
                } else legsStand()
            }
            LiftKind.JACK -> {
                if (f == 1) {
                    g.r(8, 21, 2, 2, P); g.r(7, 23, 2, 2, P); g.r(14, 21, 2, 2, P); g.r(15, 23, 2, 2, P)
                    shoe(4, 25); shoe(16, 25)
                } else legsStand()
            }
            LiftKind.RUN -> {
                val s = if (f == 0) 1 else -1
                g.r(9, 21, 2, 2, P); g.r(13, 21, 2, 2, P)
                g.r(11 - 4 * s, 23, 2, 2, P)
                g.r(11 + 2 * s + (if (s > 0) 0 else 1), 23, 2, 2, P)
                shoe(9 - 5 * s, 25); shoe(11 + 3 * s, 25)
            }
            LiftKind.JUMP -> {
                if (f == 1) {
                    jump = 3
                    g.oy = -3
                    g.r(9, 21, 2, 3, P); g.r(13, 21, 2, 3, P); shoe(7, 24); shoe(13, 24)
                } else legsStand()
            }
            else -> legsStand()
        }

        // 身子
        g.oy = dy - jump
        g.r(7 - b, 13, 10 + 2 * b, 3, T)
        g.r(8 - b / 2, 16, 8 + b, 3, T)
        g.r(9, 19, 6, 2, T)
        g.r(16 + b, 13, 1, 3, dark(T))
        g.r(15 + b / 2, 16, 1, 3, dark(T))
        g.r(14, 19, 1, 2, dark(T))
        g.r(8 - b, 13, 2, 2, light(T))
        torsoDetail(g, c)

        // 手臂
        fun flexL(up: Int) {
            g.r(2 - b, 14, 6, 2, A); g.r(3 - b, 12 - up, 3, 2 + up, A); g.d(4 - b, 12 - up, light(A))
            g.r(1 - b, 8 - up, 2, 6, A); g.r(0 - b, 5 - up, 3, 3, A); g.d(1 - b, 13, dark(A))
        }
        fun flexR(up: Int) {
            g.r(16 + b, 14, 6, 2, A); g.r(18 + b, 12 - up, 3, 2 + up, A); g.d(19 + b, 12 - up, light(A))
            g.r(21 + b, 8 - up, 2, 6, A); g.r(21 + b, 5 - up, 3, 3, A); g.r(22 + b, 9 - up, 1, 5, dark(A))
        }
        fun downL() { g.r(4 - b, 14, 3, 2, A); g.r(3 - b, 16, 2, 4, A); g.r(3 - b, 20, 2, 2, A) }
        fun downR() { g.r(17 + b, 14, 3, 2, A); g.r(19 + b, 16, 2, 4, A); g.r(19 + b, 20, 2, 2, A) }
        fun hipL() { g.r(4, 14, 3, 2, A); g.r(3, 16, 2, 3, A); g.r(4, 19, 3, 2, A) }
        fun upL() { g.r(4 - b, 13, 3, 2, A); g.r(2 - b, 9, 2, 4, A); g.r(1 - b, 6, 3, 3, A) }
        fun upR() { g.r(17 + b, 13, 3, 2, A); g.r(20 + b, 9, 2, 4, A); g.r(20 + b, 6, 3, 3, A) }
        fun forward() {
            g.r(1 - b, 14, 6, 2, A); g.r(-1 - b, 13, 3, 3, A)
            g.r(17 + b, 14, 6, 2, A); g.r(22 + b, 13, 3, 3, A)
        }

        when (k) {
            LiftKind.SQUAT -> if (f == 1) forward() else { downL(); downR() }
            LiftKind.FLEX -> {
                if (f == 0) { flexL(0); flexR(1) }
                else { flexL(1); flexR(0); g.r(3 - b, 10, 3, 1, A); g.r(18 + b, 10, 3, 1, A) }
            }
            LiftKind.JACK -> if (f == 1) { upL(); upR() } else { downL(); downR() }
            LiftKind.JUMP -> { upL(); upR() }
            LiftKind.RUN -> {
                if (f == 0) {
                    g.r(4, 14, 3, 2, A); g.r(2, 12, 2, 3, A)
                    g.r(17, 14, 3, 2, A); g.r(20, 16, 2, 3, A)
                } else {
                    g.r(4, 14, 3, 2, A); g.r(3, 16, 2, 3, A)
                    g.r(17, 14, 3, 2, A); g.r(20, 12, 2, 3, A)
                }
            }
            LiftKind.WAVE -> {
                when (sig(c)) {
                    Sig.DOUBLE -> { flexL(f); flexR(1 - f) }
                    Sig.HIP -> { hipL(); flexR(f) }
                    Sig.PEACE -> {
                        g.r(4, 14, 3, 2, A); g.r(3, 16, 2, 4, A); g.r(3, 20, 2, 2, A)
                        g.r(16, 14, 5, 2, A); g.r(20, 8 - f, 2, 6 + f, A); g.r(20, 5 - f, 3, 3, A)
                        g.r(20, 2 - f, 1, 3, A); g.r(22, 2 - f, 1, 3, A)
                    }
                    Sig.SELFIE -> {
                        flexL(f); g.r(16 + b, 14, 5, 2, A); g.r(20 + b, 7, 2, 7, A); g.r(20 + b, 5, 3, 2, A)
                        g.r(21 + b, 2, 1, 3, 0x555555); g.r(19 + b, -3, 5, 5, 0x2C2C2E); g.d(20 + b, -2, 0x4DD4FF)
                    }
                }
            }
        }
        if (c == LifterChar.BALD && (k == LiftKind.FLEX || (k == LiftKind.WAVE && sig(c) == Sig.DOUBLE))) {
            g.r(1 - b, 11 - f, 2, 1, 0x2F9E44)
        }

        // 头
        g.oy = dy - jump + (if (k == LiftKind.RUN) (if (f == 0) -1 else 0) else 0)
        head(g, c)
    }

    private fun torsoDetail(g: Grid, c: LifterChar) {
        when (c) {
            LifterChar.BOY -> {
                g.r(11, 15, 1, 3, 0xFFFFFF); g.r(13, 15, 1, 3, 0xFFFFFF)
                g.d(12, 15, 0xFFFFFF); g.d(12, 17, 0xFFFFFF)
            }
            LifterChar.GIRL -> g.r(8, 14, 8, 2, 0x212529)
            LifterChar.BALD -> {
                g.r(6, 13, 2, 2, 0xF2C39B); g.r(16, 13, 2, 2, 0xF2C39B); g.r(10, 16, 4, 1, 0xFFFFFF)
            }
            LifterChar.CAP -> {
                g.d(10, 13, 0xFFD700); g.d(11, 14, 0xFFD700); g.d(12, 14, 0xFFD700); g.d(13, 13, 0xFFD700)
                g.r(11, 17, 2, 2, 0x1864AB)
            }
            LifterChar.PANDA -> {
                g.r(9, 15, 6, 5, 0xFFFFFF); g.r(7, 13, 10, 1, 0x69DB7C); g.r(15, 14, 1, 3, 0x69DB7C)
            }
            LifterChar.ROBOT -> {
                g.r(11, 15, 2, 2, 0x4DD4FF); g.d(10, 16, 0xA5F0FF); g.d(13, 16, 0xA5F0FF)
            }
            LifterChar.BLOGGER -> {
                g.r(7, 13, 2, 2, 0xE9B48A); g.r(15, 13, 2, 2, 0xE9B48A); g.r(10, 16, 4, 1, 0xFF3B5C)
            }
        }
    }

    private fun head(g: Grid, c: LifterChar) {
        val O = OL
        fun eyes(y: Int, kind: Int = 0) {
            when (kind) {
                1 -> { g.r(9, y + 1, 2, 1, O); g.r(13, y, 2, 2, O); g.d(13, y, 0xFFFFFF) }
                2 -> { g.r(9, y + 1, 2, 1, O); g.r(13, y + 1, 2, 1, O) }
                3 -> { g.r(9, y, 2, 2, O); g.r(13, y, 2, 2, O); g.d(8, y - 1, O); g.d(15, y - 1, O) }
                else -> { g.r(9, y, 2, 2, O); g.r(13, y, 2, 2, O); g.d(9, y, 0xFFFFFF); g.d(13, y, 0xFFFFFF) }
            }
        }
        fun blush(y: Int) { g.d(7, y, 0xFF8FA3); g.d(16, y, 0xFF8FA3) }
        fun grin(y: Int) { g.r(10, y, 4, 1, O); g.r(10, y + 1, 4, 1, 0xE03131); g.r(11, y, 2, 1, 0xFFFFFF) }

        when (c) {
            LifterChar.BOY -> {
                g.r(6, 2, 12, 10, SKIN); g.r(6, 1, 12, 3, 0x3B2314); g.r(5, 2, 1, 4, 0x3B2314); g.r(18, 2, 1, 4, 0x3B2314)
                g.d(8, 4, 0x3B2314); g.d(12, 4, 0x3B2314); g.d(15, 4, 0x3B2314)
                g.r(5, 0, 14, 1, 0x1C7ED6); g.r(4, 5, 2, 4, 0x1C7ED6); g.r(18, 5, 2, 4, 0x1C7ED6)
                eyes(6); blush(9); grin(9)
            }
            LifterChar.GIRL -> {
                g.r(18, 3, 3, 7, 0x7A4321); g.r(20, 8, 2, 3, 0x7A4321)
                g.r(6, 2, 12, 10, SKIN); g.r(6, 1, 12, 3, 0x7A4321); g.r(5, 2, 1, 6, 0x7A4321)
                g.r(6, 2, 12, 1, 0xFFFFFF); g.r(17, 1, 2, 2, 0xFF5C8A)
                eyes(6, 1); blush(9); g.r(10, 9, 4, 1, O); g.d(12, 10, 0xFF8FA3)
            }
            LifterChar.BALD -> {
                g.r(5, 1, 14, 11, 0xF2C39B); g.r(7, 2, 3, 1, 0xFFF3E6); g.r(6, 9, 12, 3, 0x5A3A22); g.r(8, 12, 8, 1, 0x5A3A22)
                eyes(5, 3); g.r(10, 9, 4, 2, 0xFFFFFF); g.d(11, 9, O); g.d(12, 10, O); g.d(18, 4, 0x74C0FC); g.d(18, 5, 0x74C0FC)
            }
            LifterChar.CAP -> {
                g.r(6, 3, 12, 9, SKIN); g.r(6, 0, 12, 4, 0x1C7ED6); g.r(16, 2, 5, 2, 0x1C7ED6); g.r(10, 1, 2, 2, 0xFFFFFF)
                eyes(6, 2); blush(9); grin(9)
            }
            LifterChar.PANDA -> {
                g.r(5, 0, 3, 3, 0x222222); g.r(16, 0, 3, 3, 0x222222); g.r(6, 2, 12, 10, 0xFFFFFF)
                g.r(8, 5, 3, 3, 0x222222); g.r(13, 5, 3, 3, 0x222222); g.d(9, 5, 0xFFFFFF); g.d(14, 5, 0xFFFFFF)
                g.r(11, 9, 2, 1, 0x222222); blush(9); g.r(11, 10, 2, 2, O)
            }
            LifterChar.ROBOT -> {
                g.d(12, -2, 0xFF5C8A); g.r(12, -1, 1, 2, 0x868E96)
                g.r(6, 1, 12, 11, 0xDEE2E6); g.r(7, 4, 10, 4, 0x212529)
                g.r(8, 5, 2, 1, 0x4DD4FF); g.r(14, 5, 2, 1, 0x4DD4FF)
                g.d(9, 6, 0x4DD4FF); g.d(15, 6, 0x4DD4FF)
                g.r(5, 5, 1, 3, 0x868E96); g.r(18, 5, 1, 3, 0x868E96); g.r(10, 9, 4, 1, 0x4DD4FF); g.r(7, 2, 2, 1, 0xFFFFFF)
            }
            LifterChar.BLOGGER -> {
                g.r(6, 2, 12, 10, 0xE9B48A); g.r(6, 1, 12, 3, 0x1A1A1A); g.r(5, 3, 14, 1, 0xFF3B5C); g.d(5, 2, 0xFF3B5C)
                g.r(7, 6, 4, 2, 0x111111); g.r(13, 6, 4, 2, 0x111111); g.r(11, 6, 2, 1, 0x111111)
                g.d(8, 6, 0x888888); g.d(14, 6, 0x888888); g.r(11, 10, 3, 1, O); g.d(14, 9, O)
            }
        }
    }
}

@Composable
fun PixelLifterView(
    kind: LiftKind,
    char: LifterChar,
    timeSec: Double,
    size: Dp = 40.dp,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = size, height = size * 1.1f)) {
        with(PixelArt) {
            drawLifter(char = char, kind = kind, timeSec = timeSec, reduceMotion = reduceMotion)
        }
    }
}
