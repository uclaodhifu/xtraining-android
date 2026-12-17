package com.kaigreen.xtraining.ui.globe

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.globe.*
import com.kaigreen.xtraining.model.DataVocab
import kotlin.math.*

/**
 * 3D 正射投影地球本体（海、经纬线、Natural Earth 陆地、光点、大气光晕）
 * 1:1 对齐 iOS GlobeBall 颜色值与几何比例，零第三方地图 SDK
 */
@Composable
fun GlobeBallCanvas(
    proj: GlobeProj,
    landPolys: List<DoubleArray>,
    dots: List<Pair<Double, Double>> = emptyList(),
    small: Boolean = false,
    flat: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = proj.cx.toFloat()
        val cy = proj.cy.toFloat()
        val r = proj.r.toFloat().coerceAtLeast(1f)
        val center = Offset(cx, cy)

        val diskPath = Path().apply {
            addOval(Rect(cx - r, cy - r, cx + r, cy + r))
        }

        // 外圈大气光边
        if (!small) {
            val haloR = r * 1.08f
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.88f to Color.Transparent,
                        0.93f to Color(0xFF8A7DFF).copy(alpha = 0.45f),
                        1.0f to Color.Transparent
                    ),
                    center = center,
                    radius = haloR
                ),
                radius = haloR,
                center = center
            )
        }

        // 海洋球面渐变
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF3A4A9A), Color(0xFF1A2160), Color(0xFF0B0F33)),
                center = Offset(cx - r * 0.3f, cy - r * 0.35f),
                radius = r * 1.4f
            ),
            radius = r,
            center = center
        )

        clipPath(diskPath) {
            if (flat) {
                drawCircle(color = Color(0xFF4F5FB8), radius = r, center = center)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.35f)),
                        center = center,
                        radius = r
                    ),
                    radius = r,
                    center = center
                )
                return@clipPath
            }

            // 经纬线
            if (!small) {
                val gridPath = Path()
                var lat = -60.0
                while (lat <= 60.0) {
                    var first = true
                    var lon = -180.0
                    while (lon <= 180.0) {
                        val res = proj.p(lon, lat)
                        if (!res.visible) {
                            first = true
                        } else {
                            val px = res.pt.x.toFloat()
                            val py = res.pt.y.toFloat()
                            if (first) {
                                gridPath.moveTo(px, py)
                                first = false
                            } else {
                                gridPath.lineTo(px, py)
                            }
                        }
                        lon += 6.0
                    }
                    lat += 30.0
                }
                var lon = -180.0
                while (lon < 180.0) {
                    var first = true
                    var lt = -80.0
                    while (lt <= 80.0) {
                        val res = proj.p(lon, lt)
                        if (!res.visible) {
                            first = true
                        } else {
                            val px = res.pt.x.toFloat()
                            val py = res.pt.y.toFloat()
                            if (first) {
                                gridPath.moveTo(px, py)
                                first = false
                            } else {
                                gridPath.lineTo(px, py)
                            }
                        }
                        lt += 5.0
                    }
                    lon += 30.0
                }
                drawPath(
                    path = gridPath,
                    color = Color.White.copy(alpha = 0.07f),
                    style = Stroke(width = 0.6.dp.toPx())
                )
            }

            // 陆地多边形（直接遍历交错 DoubleArray，避免帧内对象分配）
            val landPath = Path()
            for (poly in landPolys) {
                val count = poly.size / 2
                if (count < 3) continue
                var anyVis = false
                for (i in 0 until count) {
                    if (proj.depth(poly[i * 2], poly[i * 2 + 1]) >= 0.0) {
                        anyVis = true
                        break
                    }
                }
                if (!anyVis) continue
                for (i in 0 until count) {
                    val res = proj.p(poly[i * 2], poly[i * 2 + 1])
                    val px = res.pt.x.toFloat()
                    val py = res.pt.y.toFloat()
                    if (i == 0) landPath.moveTo(px, py) else landPath.lineTo(px, py)
                }
                landPath.close()
            }
            drawPath(
                path = landPath,
                color = if (small) Color(0xFF7D8CFF) else Color(0xFF4F5FB8)
            )
            if (!small) {
                drawPath(
                    path = landPath,
                    color = Color(0xFF8F9CFF).copy(alpha = 0.45f),
                    style = Stroke(width = 0.7.dp.toPx())
                )
            }

            // 光点（首页缩略地球最多 30 个）
            if (dots.isNotEmpty()) {
                val dotR = if (small) 1.3.dp.toPx() else 3.dp.toPx()
                val glowR = dotR * 3.0f
                for ((lon, lat) in dots) {
                    val res = proj.p(lon, lat)
                    if (!res.visible) continue
                    val pt = Offset(res.pt.x.toFloat(), res.pt.y.toFloat())
                    drawCircle(color = Color(0xFFDD2A7B).copy(alpha = 0.38f), radius = glowR, center = pt)
                    drawCircle(color = Color(0xFFFFD1E6), radius = dotR, center = pt)
                }
            }

            // 球面边缘暗角立体感
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.35f)),
                    center = center,
                    radius = r
                ),
                radius = r,
                center = center
            )
        }
    }
}

/**
 * 深空星空背景（确定性 90 颗星，1:1 对齐 iOS Stars）
 */
@Composable
fun GlobeStarsCanvas(modifier: Modifier = Modifier) {
    val stars = remember {
        var seed = 42UL
        fun rnd(): Double {
            seed = seed * 6364136223846793005UL + 1442695040888963407UL
            return (seed shr 33).toDouble() / (1UL shl 31).toDouble()
        }
        List(90) {
            Triple(
                Offset(rnd().toFloat(), rnd().toFloat()),
                (0.6 + rnd() * 1.2).toFloat(),
                (0.25 + rnd() * 0.5).toFloat()
            )
        }
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val d = density
        for ((normPos, sizeDp, alpha) in stars) {
            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = (sizeDp * d) * 0.5f,
                center = Offset(normPos.x * w, normPos.y * h)
            )
        }
    }
}

/**
 * 放大到 20 倍以上的夜景街道装饰层（1:1 移植 iOS CityStreets）
 */
@Composable
fun CityStreetsCanvas(
    proj: GlobeProj,
    heat: List<Pair<Offset, Double>>,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    if (alpha <= 0.01f) return
    val density = LocalDensity.current

    Canvas(modifier = modifier.fillMaxSize()) {
        val bgAlpha = alpha.coerceIn(0f, 1f)
        drawRect(color = Color(0xFF0D1030).copy(alpha = bgAlpha))

        val dpp = 180.0 / (PI * proj.r)
        val m = max(0.2, cos(proj.lat0 * PI / 180.0))
        val halfLat = size.height * 0.6 * dpp
        val halfLon = size.width * 0.6 * dpp / m
        val lat0 = proj.lat0
        val lon0 = proj.lon0

        val stepPx = with(density) { 30.dp.toPx().toDouble() }
        val exp = round(ln((stepPx * dpp / 0.0005).coerceAtLeast(1e-6)) / ln(2.0))
        val s = 0.0005 * 2.0.pow(exp)
        val streetColor = Color(0xFF2B3170).copy(alpha = bgAlpha)
        val thinW = with(density) { 0.8.dp.toPx() }
        val thickW = with(density) { 2.2.dp.toPx() }
        val sc = (s * 1e5).roundToInt()

        // 横向街道
        val li = floor((lat0 - halfLat) / s).toInt()
        val lj = ceil((lat0 + halfLat) / s).toInt().coerceAtMost(li + 80)
        for (k in li..lj) {
            val h = streetHash(k, 1)
            if (streetHash(k, sc) < 0.3) continue
            val y = k * s + (h - 0.5) * s * 0.4
            val tilt = (streetHash(k, 2) - 0.5) * s * 1.2
            val a = proj.p(lon0 - halfLon, y - tilt).pt
            val b = proj.p(lon0 + halfLon, y + tilt).pt
            drawLine(
                color = streetColor,
                start = Offset(a.x.toFloat(), a.y.toFloat()),
                end = Offset(b.x.toFloat(), b.y.toFloat()),
                strokeWidth = if (h > 0.85) thickW else thinW
            )
        }

        // 纵向街道
        val lonStep = s / m
        val ki = floor((lon0 - halfLon) / lonStep).toInt()
        val kj = ceil((lon0 + halfLon) / lonStep).toInt().coerceAtMost(ki + 80)
        for (k in ki..kj) {
            val h = streetHash(k, 3)
            if (streetHash(k, sc + 7) < 0.3) continue
            val x = k * lonStep + (h - 0.5) * s * 0.4
            val tilt = (streetHash(k, 4) - 0.5) * s * 1.2
            val a = proj.p(x - tilt, lat0 - halfLat).pt
            val b = proj.p(x + tilt, lat0 + halfLat).pt
            drawLine(
                color = streetColor,
                start = Offset(a.x.toFloat(), a.y.toFloat()),
                end = Offset(b.x.toFloat(), b.y.toFloat()),
                strokeWidth = if (h > 0.85) thickW else thinW
            )
        }

        // 弯曲江河
        val cMin = floor(lon0 - halfLon).toInt()
        val cMax = ceil(lon0 + halfLon).toInt().coerceAtMost(cMin + 6)
        val riverW = min(26.dp.toPx(), max(8.dp.toPx(), (0.004 / dpp).toFloat()))
        val riverStroke = Stroke(width = riverW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val riverHighlight = Stroke(width = 1.5.dp.toPx())
        for (cell in cMin..cMax) {
            val base = cell + 0.25 + 0.5 * streetHash(cell, 9)
            val riverPath = Path()
            var first = true
            var lat = lat0 - halfLat
            val stepLat = max(s / 2.0, halfLat / 40.0)
            while (lat <= lat0 + halfLat) {
                val lon = base + 0.035 * sin(lat * 40.0 + cell) + 0.015 * sin(lat * 97.0)
                val pt = proj.p(lon, lat).pt
                if (first) {
                    riverPath.moveTo(pt.x.toFloat(), pt.y.toFloat())
                    first = false
                } else {
                    riverPath.lineTo(pt.x.toFloat(), pt.y.toFloat())
                }
                lat += stepLat
            }
            drawPath(riverPath, color = Color(0xFF1D3F8F).copy(alpha = 0.9f * bgAlpha), style = riverStroke)
            drawPath(riverPath, color = Color(0xFF3A63C9).copy(alpha = 0.5f * bgAlpha), style = riverHighlight)
        }

        // 健身房周围人气粉红光晕
        val baseHalo = 50.dp.toPx()
        val stepHalo = 28.dp.toPx()
        for ((pt, count) in heat) {
            val hr = baseHalo + count.toFloat() * stepHalo
            val centerAlpha = (0.5f + min(0.4f, count.toFloat() * 0.1f)) * bgAlpha
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFFFF5FA2).copy(alpha = centerAlpha),
                        0.5f to Color(0xFFFF5FA2).copy(alpha = 0.15f * bgAlpha),
                        1.0f to Color.Transparent
                    ),
                    center = pt,
                    radius = hr
                ),
                radius = hr,
                center = pt
            )
        }
    }
}

private fun streetHash(a: Int, b: Int): Double {
    var x = ((a.toLong() * 73856093L) xor (b.toLong() * 19349663L)).toULong()
    x = (x xor (x shr 33)) * 0xff51afd7ed558ccdUL
    x = x xor (x shr 33)
    return (x % 10000UL).toDouble() / 10000.0
}

/**
 * 地球城市名与区县名图层（边缘淡出 + 与健身房头像区域自动避让，对齐 iOS GlobeCityLabels）
 */
@Composable
fun GlobeCityLabelsCanvas(
    proj: GlobeProj,
    zoom: Double,
    isChinese: Boolean,
    avoidRects: List<Rect>,
    skipCoords: List<Pair<Double, Double>>,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val cityTextPx = with(density) { 12.sp.toPx() }
    val districtTextPx = with(density) { 11.sp.toPx() }
    val dotR = with(density) { 1.8.dp.toPx() }
    val pad5 = with(density) { 5.dp.toPx() }
    val pad2 = with(density) { 2.dp.toPx() }

    val cityPaint = remember(cityTextPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = cityTextPx
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color(0xFFDFE3FF).toArgb()
            setShadowLayer(4f, 0f, 0f, Color(0xE60B0F33).toArgb())
        }
    }
    val districtPaint = remember(districtTextPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = districtTextPx
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            color = Color(0xFFC9CFFC).toArgb()
            textAlign = Paint.Align.CENTER
            setShadowLayer(4f, 0f, 0f, Color(0xE60B0F33).toArgb())
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val used = ArrayList<Rect>(avoidRects.size + 40)
        used.addAll(avoidRects)
        val nativeCanvas = drawContext.canvas.nativeCanvas
        val cityBaselineOffset = cityTextPx * 0.35f
        val distBaselineOffset = districtTextPx * 0.35f

        for (c in GlobeCities.all) {
            if (c.tier != 1 && zoom <= 1.8) continue
            if (skipCoords.any { hypot(it.first - c.lon, it.second - c.lat) < 0.6 }) continue
            val dep = proj.depth(c.lon, c.lat)
            if (dep < 0.2) continue
            val pt = proj.p(c.lon, c.lat).pt
            val px = pt.x.toFloat()
            val py = pt.y.toFloat()
            if (px < -40f || py < -20f || px > size.width + 40f || py > size.height + 20f) continue

            val label = DataVocab.city(c.name, isChinese)
            val textW = cityPaint.measureText(label)
            val box = Rect(
                left = px - pad2,
                top = py - cityTextPx / 2f - pad2,
                right = px + pad5 + textW + pad2 * 2f,
                bottom = py + cityTextPx / 2f + pad2
            )
            if (used.any { it.overlaps(box) }) continue
            used.add(box)

            val op = min(1.0, (dep - 0.2) * 3.0).toFloat()
            drawCircle(
                color = Color(0xFFE8EBFF).copy(alpha = op),
                radius = dotR,
                center = Offset(px, py)
            )
            cityPaint.alpha = (op * 0.85f * 255f).toInt().coerceIn(0, 255)
            nativeCanvas.drawText(label, px + pad5, py + cityBaselineOffset, cityPaint)
        }

        // 中文界面放大到 > 40 倍时显示区县名
        if (isChinese && zoom > 40.0) {
            val fade = min(1.0, (zoom - 40.0) / 20.0).toFloat()
            districtPaint.alpha = (fade * 0.75f * 255f).toInt().coerceIn(0, 255)
            for (d in GlobeDistricts.all) {
                if (proj.depth(d.lon, d.lat) < 0.5) continue
                val pt = proj.p(d.lon, d.lat).pt
                val px = pt.x.toFloat()
                val py = pt.y.toFloat()
                if (px < -60f || py < -20f || px > size.width + 20f || py > size.height + 20f) continue
                val w = districtPaint.measureText(d.name) + pad2 * 4f
                val box = Rect(
                    left = px - w / 2f,
                    top = py - districtTextPx / 2f - pad2,
                    right = px + w / 2f,
                    bottom = py + districtTextPx / 2f + pad2
                )
                if (used.any { it.overlaps(box) }) continue
                used.add(box)
                nativeCanvas.drawText(d.name, px, py + distBaselineOffset, districtPaint)
            }
        }
    }
}
