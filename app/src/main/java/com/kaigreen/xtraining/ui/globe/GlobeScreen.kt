package com.kaigreen.xtraining.ui.globe

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.globe.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

private const val MAX_GLOBE_ZOOM = 400.0
private const val DISTRICT_ZOOM = 40.0
private const val FLAT_ZOOM = 20.0

private data class GlobeFlyAnim(
    val fromLon: Double,
    val fromLat: Double,
    val fromZoom: Double,
    val toLon: Double,
    val toLat: Double,
    val toZoom: Double,
    val startMs: Long,
    val durationMs: Long = 900L
)

private data class GlobeFocusCity(
    val name: String,
    val lon: Double,
    val lat: Double
)

/**
 * 地球城市标签与健身房气泡/像素小人避让几何（与 136x144dp 标注框真实边界完全对齐，避免北京标签压到上海小人）
 */
object GlobeLabelAvoidance {
    fun pinAvoidRect(
        anchorX: Float,
        anchorY: Float,
        tall: Boolean,
        densityPxPerDp: Float
    ): Rect {
        val halfW = (if (tall) 74f else 62f) * densityPxPerDp
        val above = (if (tall) 126f else 72f) * densityPxPerDp
        val below = 32f * densityPxPerDp
        return Rect(
            left = anchorX - halfW,
            top = anchorY - above,
            right = anchorX + halfW,
            bottom = anchorY + below
        )
    }

    /** 像素小人那一条（在标注圆点上方） */
    fun figuresRect(anchorX: Float, anchorY: Float, densityPxPerDp: Float): Rect = Rect(
        left = anchorX - 32f * densityPxPerDp,
        top = anchorY - 98f * densityPxPerDp,
        right = anchorX + 32f * densityPxPerDp,
        bottom = anchorY - 46f * densityPxPerDp
    )

    /** 圆点 + 名称 / 人数 + 城市名那一块（不含小人） */
    fun pinBodyRect(anchorX: Float, anchorY: Float, isCluster: Boolean, densityPxPerDp: Float): Rect {
        val halfW = (if (isCluster) 42f else 62f) * densityPxPerDp
        return Rect(
            left = anchorX - halfW,
            top = anchorY - 48f * densityPxPerDp,
            right = anchorX + halfW,
            bottom = anchorY + 28f * densityPxPerDp
        )
    }
}

/**
 * 打卡地球全屏页（固定深色主题，白天/夜间一致，对齐效果图 ④ 与 iOS GlobeScreen）：
 * - 单指拖动旋转 + 双指缩放（0.7 ~ 400 倍）；4 秒未碰且缩放 < 1.5 时自动慢转（系统减少动画时停止）
 * - 中文默认对准中国（106, 33, 2.2x），英文默认全球（40, 32, 1.05x），离开默认视角显示「回到默认视角」
 * - 并查集聚类泡泡、像素小人、城市/区县名避让、夜景街道（> 20x）、点健身房/点小人底部卡片
 */
@Composable
fun GlobeScreen(
    gymState: GymState,
    onClose: () -> Unit,
    onRefresh: (Boolean) -> Unit,
    onMarkSeen: () -> Unit,
    onOpenGymPage: (String) -> Unit,
    onFetchUserToday: suspend (String) -> TodayItem?,
    onSubmitReport: suspend (UgcReportTarget, ReportReason) -> Boolean,
    onBlockUser: (String, String) -> Unit,
    onShowToast: (String) -> Unit,
    onClearBadKeyError: () -> Unit,
    initialSelectedGymId: String? = null,
    staticPreviewTimeSec: Double? = null
) {
    val isZh = LocalIsChinese.current
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current

    val landPolys = remember(context) { GlobeLandLoader.load(context) }
    val reduceMotion = remember(context) { GlobeLandLoader.isReduceMotion(context) }

    val homeLon = if (isZh) 106.0 else 40.0
    val homeLat = if (isZh) 33.0 else 32.0
    val homeZoom = if (isZh) 2.2 else 1.05

    var lon0 by remember(isZh) { mutableDoubleStateOf(homeLon) }
    var lat0 by remember(isZh) { mutableDoubleStateOf(homeLat) }
    var zoom by remember(isZh) { mutableDoubleStateOf(homeZoom) }
    var lastTouchMs by remember { mutableLongStateOf(0L) }
    var spinBaseMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var flyAnim by remember { mutableStateOf<GlobeFlyAnim?>(null) }
    var focusCity by remember { mutableStateOf<GlobeFocusCity?>(null) }

    var range by remember { mutableIntStateOf(0) } // 0=本周, 1=本月, 2=累计
    var selectedGym by remember(initialSelectedGymId, gymState.world) {
        mutableStateOf(initialSelectedGymId?.let { id -> gymState.world?.gyms?.firstOrNull { it.id == id } })
    }
    var stackedGyms by remember { mutableStateOf<List<GymInfo>?>(null) }
    var pickedPerson by remember { mutableStateOf<PersonPick?>(null) }
    var reportTarget by remember { mutableStateOf<UgcReportTarget?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize(1080, 2100)) }

    // 动画时钟（约 30fps，在系统减少动画或静态截图模式下完全静止）
    var clockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val animateClock = staticPreviewTimeSec == null && !reduceMotion

    LaunchedEffect(Unit) {
        onRefresh(false)
        onMarkSeen()
    }

    LaunchedEffect(gymState.blockedUids) {
        val pk = pickedPerson
        if (pk != null && gymState.isBlocked(pk.person.uid)) {
            pickedPerson = null
        }
    }

    LaunchedEffect(animateClock) {
        if (!animateClock) return@LaunchedEffect
        while (true) {
            delay(33L)
            clockMs = System.currentTimeMillis()
        }
    }

    BackHandler {
        when {
            reportTarget != null -> reportTarget = null
            pickedPerson != null -> pickedPerson = null
            stackedGyms != null -> stackedGyms = null
            selectedGym != null -> selectedGym = null
            else -> onClose()
        }
    }

    val gyms = gymState.world?.gyms.orEmpty()
    val widthPx = canvasSize.width.coerceAtLeast(1).toDouble()
    val heightPx = canvasSize.height.coerceAtLeast(1).toDouble()
    val baseR = min(widthPx * 0.6, heightPx * 0.5)
    val centerX = widthPx / 2.0
    val centerY = heightPx * 0.52

    fun currentCam(nowMs: Long): Triple<Double, Double, Double> {
        val f = flyAnim
        if (f == null || reduceMotion || staticPreviewTimeSec != null) {
            return Triple(lon0, lat0, zoom)
        }
        val p = ((nowMs - f.startMs).toDouble() / f.durationMs.toDouble()).coerceIn(0.0, 1.0)
        val e = if (p < 0.5) 4.0 * p * p * p else 1.0 - (-2.0 * p + 2.0).pow(3.0) / 2.0
        val curLon = f.fromLon + (f.toLon - f.fromLon) * e
        val curLat = f.fromLat + (f.toLat - f.fromLat) * e
        val curZoom = exp(ln(f.fromZoom) + (ln(f.toZoom) - ln(f.fromZoom)) * e)
        return Triple(curLon, curLat, curZoom)
    }

    fun isSpinning(nowMs: Long): Boolean =
        staticPreviewTimeSec == null &&
            !reduceMotion &&
            flyAnim == null &&
            selectedGym == null &&
            pickedPerson == null &&
            stackedGyms == null &&
            zoom < 1.5 &&
            (nowMs - lastTouchMs) > 4000L

    fun makeProjection(nowMs: Long): GlobeProj {
        val (cLon, cLat, cZoom) = currentCam(nowMs)
        val spin = if (isSpinning(nowMs)) {
            val spinStart = max(spinBaseMs, lastTouchMs + 4000L)
            ((nowMs - spinStart).coerceAtLeast(0L) / 1000.0) * 2.5
        } else 0.0
        return GlobeProj(
            lon0 = cLon - spin,
            lat0 = cLat,
            r = baseR * cZoom,
            cx = centerX,
            cy = centerY
        )
    }

    fun grabCamera() {
        val nowMs = System.currentTimeMillis()
        if (flyAnim != null) {
            val (cLon, cLat, cZoom) = currentCam(nowMs)
            lon0 = cLon
            lat0 = cLat
            zoom = cZoom
            flyAnim = null
        } else if (isSpinning(nowMs)) {
            val spinStart = max(spinBaseMs, lastTouchMs + 4000L)
            lon0 -= ((nowMs - spinStart).coerceAtLeast(0L) / 1000.0) * 2.5
        }
        spinBaseMs = nowMs
        lastTouchMs = nowMs
    }

    fun flyTo(targetLon: Double, targetLat: Double, targetZoom: Double) {
        grabCamera()
        var tl = targetLon
        while (tl - lon0 > 180.0) tl -= 360.0
        while (tl - lon0 < -180.0) tl += 360.0
        val clampedLat = targetLat.coerceIn(-80.0, 80.0)
        val clampedZoom = targetZoom.coerceIn(0.7, MAX_GLOBE_ZOOM)
        val nowMs = System.currentTimeMillis()
        if (!reduceMotion && staticPreviewTimeSec == null) {
            flyAnim = GlobeFlyAnim(
                fromLon = lon0,
                fromLat = lat0,
                fromZoom = zoom,
                toLon = tl,
                toLat = clampedLat,
                toZoom = clampedZoom,
                startMs = nowMs
            )
        }
        lon0 = tl
        lat0 = clampedLat
        zoom = clampedZoom
        lastTouchMs = nowMs
    }

    // 飞行完成后清理 flyAnim
    LaunchedEffect(clockMs, flyAnim) {
        val f = flyAnim
        if (f != null && clockMs - f.startMs >= f.durationMs) {
            flyAnim = null
        }
    }

    val proj = makeProjection(clockMs)
    val curZoom = (proj.r / baseR).coerceAtLeast(0.7)
    val animTimeSec = staticPreviewTimeSec ?: (clockMs / 1000.0)
    val clusterThresholdPx = with(density) { 70.dp.toPx().toDouble() }
    val clusters = remember(gyms, proj, clusterThresholdPx) {
        GlobeClusterEngine.cluster(gyms, proj, clusterThresholdPx)
    }
    val densityPxPerDp = with(density) { 1.dp.toPx() }
    val figureGymIds = remember(clusters, range, curZoom, densityPxPerDp) {
        clusters
            .filter { it.gyms.size == 1 }
            // 小人会压到旁边标注的文字时先不画，放大后自然分开再显示
            .filter { c ->
                val figures = GlobeLabelAvoidance.figuresRect(c.pt.x.toFloat(), c.pt.y.toFloat(), densityPxPerDp)
                clusters.none { o ->
                    o !== c && GlobeLabelAvoidance.pinBodyRect(
                        o.pt.x.toFloat(), o.pt.y.toFloat(), o.gyms.size > 1, densityPxPerDp
                    ).overlaps(figures)
                }
            }
            .map { it.gyms[0] }
            .filter { it.count(range) > 0 }
            .sortedByDescending { it.count(range) }
            .take(if (curZoom > 1.8) 16 else 8)
            .map { it.id }
            .toSet()
    }

    val avoidRects = remember(clusters, figureGymIds, densityPxPerDp) {
        clusters.map { c ->
            val tall = c.gyms.size > 1 || c.gyms[0].id in figureGymIds
            GlobeLabelAvoidance.pinAvoidRect(
                anchorX = c.pt.x.toFloat(),
                anchorY = c.pt.y.toFloat(),
                tall = tall,
                densityPxPerDp = densityPxPerDp
            )
        }
    }

    val subtitleText = remember(gymState.world, gymState.failed, focusCity, curZoom, range, isZh) {
        val w = gymState.world
        when {
            w == null -> when {
                gymState.failed -> if (isZh) "连不上服务器，稍后再试" else "Unable to connect. Try again later."
                else -> if (isZh) "加载中..." else "Loading..."
            }
            w.gyms.isEmpty() ->
                if (isZh) "还没有打卡记录，记训练时选一家健身房吧" else "No check-ins yet. Pick a gym when logging a workout."
            focusCity != null && curZoom > homeZoom * 1.2 -> {
                val f = focusCity!!
                val n = w.gyms.count { hypot(it.lon - f.lon, it.lat - f.lat) < 0.8 }
                if (n > 0) {
                    if (isZh) "${f.name} · $n 家健身房" else "${f.name} · $n gyms"
                } else {
                    if (isZh) "${f.name} · 暂无健身房" else "${f.name} · No gyms yet"
                }
            }
            range == 0 ->
                if (isZh) "本周 ${w.weekPeople} 人在 ${w.weekGyms} 家健身房打卡"
                else "${w.weekPeople} lifters at ${w.weekGyms} gyms this week"
            range == 1 ->
                if (isZh) "本月 ${w.monthPeople} 人在 ${w.monthGyms} 家健身房打卡"
                else "${w.monthPeople} lifters at ${w.monthGyms} gyms this month"
            else -> {
                val activeGyms = w.gyms.count { it.checkins > 0 }
                if (isZh) "累计 ${w.allPeople} 人在 $activeGyms 家健身房打卡"
                else "${w.allPeople} lifters checked in at $activeGyms gyms"
            }
        }
    }

    val offDefaultView = curZoom > homeZoom * 1.6 ||
        curZoom < homeZoom * 0.6 ||
        abs(lon0 - homeLon) > 25.0 ||
        abs(lat0 - homeLat) > 18.0

    fun handleTapCluster(c: GymCluster) {
        Haptics.tap(view)
        val m = cos(c.lat * PI / 180.0)
        var spread = 0.0
        for (a in c.gyms) {
            for (b in c.gyms) {
                spread = max(spread, hypot((a.lon - b.lon) * m, a.lat - b.lat))
            }
        }
        val needPx = with(density) { 150.dp.toPx().toDouble() }
        val need = if (spread > 0.0) needPx / (spread * PI / 180.0) / baseR else Double.POSITIVE_INFINITY
        if ((need > MAX_GLOBE_ZOOM * 0.98 && zoom > MAX_GLOBE_ZOOM * 0.5) || spread < 0.0005) {
            selectedGym = null
            pickedPerson = null
            stackedGyms = c.gyms.sortedByDescending { it.count(range) }
            if (spread < 0.0005 && zoom < 60.0) {
                flyTo(c.lon, c.lat, max(zoom * 1.5, 110.0))
            }
            return
        }
        selectedGym = null
        stackedGyms = null
        pickedPerson = null
        val cities = c.gyms.map { GlobeCities.short(it, isZh) }.filter { it.isNotEmpty() }.distinct()
        if (cities.size == 1) {
            focusCity = GlobeFocusCity(cities[0], c.lon, c.lat)
        }
        flyTo(c.lon, c.lat, max(zoom * 1.8, min(need, MAX_GLOBE_ZOOM)))
    }

    fun handleTapEmpty(tap: Offset) {
        val p = makeProjection(System.currentTimeMillis())
        val z = p.r / baseR
        val padX = with(density) { 14.dp.toPx() }
        val padY = with(density) { 16.dp.toPx() }
        val charW = with(density) { (if (isZh) 11.dp else 7.dp).toPx() }
        var best: Pair<GlobeFocusCity, Double>? = null
        for (c in GlobeCities.all) {
            if ((c.tier != 1 && z <= 1.8) || p.depth(c.lon, c.lat) <= 0.2) continue
            val pt = p.p(c.lon, c.lat).pt
            val label = DataVocab.city(c.name, isZh)
            val rect = Rect(
                left = pt.x.toFloat() - padX,
                top = pt.y.toFloat() - padY,
                right = pt.x.toFloat() - padX + label.length * charW + padX * 2f,
                bottom = pt.y.toFloat() + padY
            )
            if (!rect.contains(tap)) continue
            val d = hypot(tap.x - pt.x, tap.y - pt.y)
            if (best == null || d < best.second) {
                best = GlobeFocusCity(label, c.lon, c.lat) to d
            }
        }
        selectedGym = null
        stackedGyms = null
        pickedPerson = null
        if (best != null) {
            Haptics.tap(view)
            val target = best.first
            focusCity = target
            flyTo(target.lon, target.lat, max(zoom * 1.5, 110.0))
        }
    }

    // 固定深色星空全屏画布
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF1B1F3B), Color(0xFF05060F)),
                    center = Offset(widthPx.toFloat() * 0.5f, heightPx.toFloat() * 0.3f),
                    radius = max(widthPx, heightPx).toFloat() * 0.9f
                )
            )
            .onSizeChanged { canvasSize = it }
    ) {
        GlobeStarsCanvas()

        // 交互地球主体层
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(baseR, homeZoom) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        grabCamera()
                        if (gestureZoom != 1f) {
                            zoom = (zoom * gestureZoom.toDouble()).coerceIn(0.7, MAX_GLOBE_ZOOM)
                            if (zoom < homeZoom * 1.2) focusCity = null
                        }
                        if (pan != Offset.Zero) {
                            val k = 180.0 / (PI * baseR * zoom)
                            lon0 -= pan.x * k
                            lat0 = (lat0 + pan.y * k).coerceIn(-80.0, 80.0)
                        }
                        lastTouchMs = System.currentTimeMillis()
                    }
                }
                .pointerInput(baseR, homeZoom, isZh) {
                    detectTapGestures { offset -> handleTapEmpty(offset) }
                }
        ) {
            GlobeBallCanvas(
                proj = proj,
                landPolys = landPolys,
                flat = curZoom > FLAT_ZOOM,
                modifier = Modifier.fillMaxSize()
            )

            if (curZoom > FLAT_ZOOM) {
                val streetAlpha = ((curZoom - FLAT_ZOOM) / 15.0).coerceIn(0.0, 1.0).toFloat()
                val heat = clusters.flatMap { c ->
                    c.gyms.map { g ->
                        val pt = proj.p(g.lon, g.lat).pt
                        Offset(pt.x.toFloat(), pt.y.toFloat()) to min(6, g.count(range)).toDouble()
                    }
                }
                CityStreetsCanvas(proj = proj, heat = heat, alpha = streetAlpha)
            }

            GlobeCityLabelsCanvas(
                proj = proj,
                zoom = curZoom,
                isChinese = isZh,
                avoidRects = avoidRects,
                skipCoords = clusters.map { it.lon to it.lat }
            )

            // 聚类泡泡与单个健身房标注（按深度由远及近绘制）
            val pinBoxHalfW = with(density) { 68.dp.toPx() }
            val pinBoxH = with(density) { 144.dp.toPx() }
            val sortedClusters = remember(clusters) { clusters.sortedBy { it.dep } }

            sortedClusters.forEach { cluster ->
                val scale = (0.7 + 0.3 * cluster.dep).toFloat()
                val alpha = ((cluster.dep - 0.15) * 4.0).coerceIn(0.0, 1.0).toFloat()
                val px = (cluster.pt.x - pinBoxHalfW).roundToInt()
                val py = (cluster.pt.y - pinBoxH + with(density) { 26.dp.toPx() }).roundToInt()

                Box(
                    modifier = Modifier
                        .offset { IntOffset(px, py) }
                        .width(136.dp)
                        .height(144.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (cluster.gyms.size == 1) {
                        val g = cluster.gyms[0]
                        val offsetTime = animTimeSec + (abs(g.id.hashCode()) % 100) / 10.0
                        SingleGymPin(
                            gym = g,
                            gymState = gymState,
                            range = range,
                            showFigures = g.id in figureGymIds,
                            showCity = curZoom < DISTRICT_ZOOM,
                            timeSec = offsetTime,
                            reduceMotion = reduceMotion || staticPreviewTimeSec != null,
                            onTapGym = {
                                Haptics.tap(view)
                                lastTouchMs = System.currentTimeMillis()
                                stackedGyms = null
                                pickedPerson = null
                                selectedGym = g
                            },
                            onTapPerson = { p ->
                                Haptics.tap(view)
                                lastTouchMs = System.currentTimeMillis()
                                stackedGyms = null
                                selectedGym = null
                                pickedPerson = PersonPick(person = p, gym = g)
                            }
                        )
                    } else {
                        GymClusterBubble(
                            cluster = cluster,
                            gymState = gymState,
                            range = range,
                            showCities = curZoom < DISTRICT_ZOOM,
                            timeSec = animTimeSec,
                            reduceMotion = reduceMotion || staticPreviewTimeSec != null,
                            onTap = { handleTapCluster(cluster) }
                        )
                    }
                }
            }
        }

        // 顶部标题 + 副标题 + 关闭 + 「本周 / 本月 / 累计」分段切换
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = if (isZh) "打卡地球" else "Gym Globe",
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitleText,
                        color = Color(0xFFA5A8C2),
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable {
                            Haptics.tap(view)
                            onClose()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = if (isZh) "关闭" else "Close",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // 深色版分段切换（本周 / 本月 / 累计）
            DarkGlobeRangeSwitcher(
                options = if (isZh) listOf("本周", "本月", "累计") else listOf("This Week", "This Month", "All Time"),
                selectedIndex = range,
                onSelect = { idx ->
                    Haptics.tap(view)
                    range = idx
                }
            )
        }

        // 左下「回到默认视角」按钮
        if (offDefaultView) {
            val bottomPad = when {
                pickedPerson != null -> 320.dp
                selectedGym != null || stackedGyms != null -> 112.dp
                else -> 24.dp
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 18.dp, bottom = bottomPad)
                    .clip(CircleShape)
                    .background(Color(0xCC1E2244))
                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                    .clickable {
                        Haptics.tap(view)
                        focusCity = null
                        flyTo(homeLon, homeLat, homeZoom)
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Text(
                    text = if (isZh) "回到默认视角" else "Reset View",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // 底部叠加卡：点小人 TodayCard / 叠在一起列表 / 点单个健身房卡
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 16.dp)
        ) {
            when {
                pickedPerson != null -> {
                    val pk = pickedPerson!!
                    TodayPersonCard(
                        pick = pk,
                        gymState = gymState,
                        onFetchToday = onFetchUserToday,
                        onClose = { pickedPerson = null },
                        onOpenGym = {
                            val id = pk.gym.id
                            pickedPerson = null
                            onOpenGymPage(id)
                        },
                        onReport = { target -> reportTarget = target },
                        onBlock = { uid, nick ->
                            onBlockUser(uid, nick)
                            pickedPerson = null
                            onShowToast(if (isZh) "已屏蔽该用户" else "User blocked")
                        }
                    )
                }

                stackedGyms != null -> {
                    StackedGymsCard(
                        list = stackedGyms!!,
                        range = range,
                        onSelect = { g ->
                            stackedGyms = null
                            onOpenGymPage(g.id)
                        }
                    )
                }

                selectedGym != null -> {
                    SelectedGymCard(
                        gym = selectedGym!!,
                        onOpen = {
                            val id = selectedGym!!.id
                            selectedGym = null
                            onOpenGymPage(id)
                        }
                    )
                }
            }
        }
    }

    // 举报弹窗
    reportTarget?.let { target ->
        ReportBottomSheet(
            target = target,
            onSubmitReport = onSubmitReport,
            onReportedSuccess = onShowToast,
            onDismiss = { reportTarget = null }
        )
    }

    // 403 bad_key 设备校验失败弹窗
    gymState.keyAuthError?.let { errMsg ->
        AlertDialog(
            onDismissRequest = onClearBadKeyError,
            title = { Text(if (isZh) "设备校验失败" else "Verification Failed") },
            text = { Text(errMsg) },
            confirmButton = {
                TextButton(onClick = onClearBadKeyError) {
                    Text(if (isZh) "知道了" else "OK")
                }
            }
        )
    }
}

@Composable
private fun DarkGlobeRangeSwitcher(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable { onSelect(idx) },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (selected) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                    Text(
                        text = label,
                        color = if (selected) Color.White else Color(0xFFB5B8D4),
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SingleGymPin(
    gym: GymInfo,
    gymState: GymState,
    range: Int,
    showFigures: Boolean,
    showCity: Boolean,
    timeSec: Double,
    reduceMotion: Boolean,
    onTapGym: () -> Unit,
    onTapPerson: (GymPerson) -> Unit
) {
    val isZh = LocalIsChinese.current
    val cnt = gym.count(range)
    val cityShort = remember(gym, isZh) { GlobeCities.short(gym, isZh) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
        modifier = Modifier.clickable(onClick = onTapGym)
    ) {
        if (showFigures) {
            Text(
                text = cnt.toString(),
                color = Color(0xFFFFD1E6),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            val visible = gym.recent.filter { !gymState.isBlocked(it.uid) }
            val limit = when {
                cnt >= 6 -> 3
                cnt >= 3 -> 2
                else -> 1
            }
            val people = visible.take(limit)
            Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                if (people.isNotEmpty()) {
                    people.forEachIndexed { idx, p ->
                        val lifterChar = if (gymState.isMe(p.uid)) gymState.lifterChar else LifterChar.from(p.a)
                        PixelLifterView(
                            kind = LiftKind.of(p.parts.firstOrNull() ?: gym.top.firstOrNull()),
                            char = lifterChar,
                            timeSec = timeSec + idx * 0.7,
                            size = 34.dp,
                            reduceMotion = reduceMotion,
                            modifier = Modifier.clickable { onTapPerson(p) }
                        )
                    }
                } else {
                    PixelLifterView(
                        kind = LiftKind.of(gym.top.firstOrNull()),
                        char = LifterChar.BOY,
                        timeSec = timeSec,
                        size = 34.dp,
                        reduceMotion = reduceMotion
                    )
                }
            }
        }

        GymAvatar(
            url = gym.cover,
            seed = GymAvatarPalettes.seedFor(gym.id, gym.name),
            size = 30.dp,
            ring = true,
            ringBackground = Color(0xFF0E1338)
        )

        Text(
            text = gym.name,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 96.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.58f))
                .padding(horizontal = 6.dp, vertical = 1.dp)
        )

        if (cityShort.isNotEmpty() && showCity) {
            Text(
                text = cityShort,
                color = Color(0xFFFFD1E6),
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                style = TextStyle(shadow = Shadow(color = Color(0xE60B0F33), blurRadius = 4f))
            )
        }
    }
}

@Composable
private fun GymClusterBubble(
    cluster: GymCluster,
    gymState: GymState,
    range: Int,
    showCities: Boolean,
    timeSec: Double,
    reduceMotion: Boolean,
    onTap: () -> Unit
) {
    val isZh = LocalIsChinese.current
    val topGym = remember(cluster, range) {
        cluster.gyms.maxWithOrNull(compareBy<GymInfo> { it.count(range) }.thenBy { it.checkins }) ?: cluster.gyms[0]
    }
    val ppl = remember(cluster, range) { cluster.gyms.sumOf { it.count(range) } }
    val people = remember(cluster, gymState.blockedUids) {
        val seen = hashSetOf<String>()
        cluster.gyms
            .flatMap { g -> g.recent.filter { !gymState.isBlocked(it.uid) }.map { g to it } }
            .sortedByDescending { it.second.t }
            .filter { seen.add(it.second.uid) }
            .take(3)
    }
    val cities = remember(cluster, isZh) {
        cluster.gyms.map { GlobeCities.short(it, isZh) }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.clickable(onClick = onTap)
    ) {
        if (ppl > 0 && people.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy((-8).dp)
            ) {
                people.forEachIndexed { idx, (g, p) ->
                    val ch = if (gymState.isMe(p.uid)) gymState.lifterChar else LifterChar.from(p.a)
                    PixelLifterView(
                        kind = LiftKind.of(p.parts.firstOrNull() ?: g.top.firstOrNull()),
                        char = ch,
                        timeSec = timeSec + idx * 0.7,
                        size = 30.dp,
                        reduceMotion = reduceMotion
                    )
                }
                if (ppl > people.size) {
                    Text(
                        text = "+${ppl - people.size}",
                        color = Color(0xFFFFD1E6),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(start = 10.dp, bottom = 12.dp)
                    )
                }
            }
        }

        Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Color(0xFFDD2A7B).copy(alpha = 0.24f))
            )
            GymAvatar(
                url = topGym.cover,
                seed = GymAvatarPalettes.seedFor(topGym.id, topGym.name),
                size = 44.dp,
                ring = true,
                ringBackground = Color(0xFF0E1338)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-2).dp)
                    .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFDD2A7B))
                    .border(1.5.dp, Color.White, CircleShape)
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = cluster.gyms.size.toString(),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }

        val countLabel = if (isZh) "${cluster.gyms.size} 家 · $ppl 人" else "${cluster.gyms.size} gyms · $ppl"
        Text(
            text = countLabel,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.58f))
                .padding(horizontal = 7.dp, vertical = 2.dp)
        )

        if (cities.isNotEmpty() && showCities) {
            val head = cities.take(2).joinToString("·")
            val cityText = if (cities.size > 2) {
                if (isZh) "${head}等" else "$head & more"
            } else {
                cities.joinToString("·")
            }
            Text(
                text = cityText,
                color = Color(0xFFFFD1E6),
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                style = TextStyle(shadow = Shadow(color = Color(0xE60B0F33), blurRadius = 4f))
            )
        }
    }
}

@Composable
private fun SelectedGymCard(
    gym: GymInfo,
    onOpen: () -> Unit
) {
    val isZh = LocalIsChinese.current
    val cs = MaterialTheme.colorScheme
    val view = LocalView.current

    val subParts = buildList {
        val city = DataVocab.city(gym.city, isZh)
        if (city.isNotEmpty()) add(city)
        add(if (isZh) "本周 ${gym.week} 人" else "${gym.week} this week")
        gym.top.firstOrNull()?.let { topPart ->
            val pLabel = DataVocab.partLabel(topPart, isZh)
            add(if (isZh) "练${pLabel}最多" else "Most: $pLabel")
        }
    }.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xE6181C38))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
            .clickable {
                Haptics.tap(view)
                onOpen()
            }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GymAvatar(
            url = gym.cover,
            seed = GymAvatarPalettes.seedFor(gym.id, gym.name),
            size = 50.dp,
            ring = true,
            ringBackground = Color(0xFF181C38)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = gym.name,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subParts,
                color = Color(0xFFA5A8C2),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Button(
            onClick = {
                Haptics.tap(view)
                onOpen()
            },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            modifier = Modifier.height(36.dp)
        ) {
            Text(if (isZh) "查看" else "View", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun StackedGymsCard(
    list: List<GymInfo>,
    range: Int,
    onSelect: (GymInfo) -> Unit
) {
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xEB181C38))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
            .padding(vertical = 12.dp)
    ) {
        Text(
            text = if (isZh) "这里有 ${list.size} 家健身房" else "${list.size} gyms here",
            color = Color(0xFFA5A8C2),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp)
                .verticalScroll(rememberScrollState())
        ) {
            list.forEach { g ->
                val countTxt = when (range) {
                    0 -> if (isZh) "本周 ${g.count(range)} 人" else "${g.count(range)} this week"
                    1 -> if (isZh) "本月 ${g.count(range)} 人" else "${g.count(range)} this month"
                    else -> if (isZh) "累计 ${g.count(range)} 次" else "${g.count(range)} total"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            Haptics.tap(view)
                            onSelect(g)
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GymAvatar(
                        url = g.cover,
                        seed = GymAvatarPalettes.seedFor(g.id, g.name),
                        size = 36.dp,
                        ring = true,
                        ringBackground = Color(0xFF181C38)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = g.name,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = countTxt,
                            color = Color(0xFFA5A8C2),
                            fontSize = 12.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = Color(0xFFA5A8C2),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * 点小人弹出的「TA 今天练什么」卡片（对齐 iOS TodayCard）
 */
@Composable
private fun TodayPersonCard(
    pick: PersonPick,
    gymState: GymState,
    onFetchToday: suspend (String) -> TodayItem?,
    onClose: () -> Unit,
    onOpenGym: () -> Unit,
    onReport: (UgcReportTarget) -> Unit,
    onBlock: (String, String) -> Unit
) {
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val person = pick.person
    val isMe = gymState.isMe(person.uid)
    val char = if (isMe) gymState.lifterChar else LifterChar.from(person.a)

    val zone = remember { ZoneId.systemDefault() }
    val checkDate = remember(person.t) {
        Instant.ofEpochMilli(person.t.toLong()).atZone(zone)
    }
    val isToday = remember(checkDate) { checkDate.toLocalDate() == LocalDate.now(zone) }
    val whenText = remember(checkDate, isToday, isZh) {
        if (isToday) {
            val hhmm = checkDate.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
            if (isZh) "今天 $hhmm 打卡" else "Checked in today at $hhmm"
        } else {
            val dayStr = if (isZh) {
                checkDate.format(DateTimeFormatter.ofPattern("M月d日", Locale.SIMPLIFIED_CHINESE))
            } else {
                checkDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH))
            }
            if (isZh) "$dayStr 打卡" else "Checked in $dayStr"
        }
    }

    var todayItem by remember(pick.id) { mutableStateOf<TodayItem?>(null) }
    var loading by remember(pick.id) { mutableStateOf(true) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(pick.id, isToday) {
        loading = true
        todayItem = if (isToday) onFetchToday(person.uid) else null
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xEE181C38))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                PixelLifterView(kind = LiftKind.WAVE, char = char, timeSec = 0.0, size = 40.dp, reduceMotion = true)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = person.nick.ifBlank { if (isZh) "健身人" else "Lifter" },
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${pick.gym.name} · $whenText",
                    color = Color(0xFFA5A8C2),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!isMe) {
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = null, tint = Color(0xFFA5A8C2), modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(if (isZh) "举报" else "Report") },
                            leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onReport(
                                    UgcReportTarget(
                                        targetType = "user",
                                        targetId = person.uid,
                                        label = person.nick.ifBlank { if (isZh) "用户" else "User" }
                                    )
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isZh) "屏蔽此人" else "Block User", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuExpanded = false
                                Haptics.warning(view)
                                onBlock(person.uid, person.nick)
                            }
                        )
                    }
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = Color(0xFFA5A8C2), modifier = Modifier.size(18.dp))
            }
        }

        if (person.parts.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                person.parts.forEach { part ->
                    Text(
                        text = DataVocab.partLabel(part, isZh),
                        color = Color(0xFFFF8FAB),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFFFF5C8A).copy(alpha = 0.22f))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }

        when {
            loading -> {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                }
            }
            todayItem != null && todayItem!!.ex.isNotEmpty() -> {
                val exList = todayItem!!.ex
                val doneCount = exList.count { it.done > 0 }
                val progress = (doneCount.toFloat() / max(1, exList.size).toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (isZh) "今日 ${exList.size} 个动作" else "${exList.size} exercises today",
                            color = Color(0xFFC9CBE0),
                            fontSize = 12.sp
                        )
                        Text(
                            text = if (isZh) "$doneCount / ${exList.size} 已完成" else "$doneCount / ${exList.size} done",
                            color = Color(0xFFC9CBE0),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress)
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(Color(0xFFFF5C8A), Color(0xFFFFD43B))))
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        exList.forEachIndexed { idx, x ->
                            if (idx > 0) {
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (x.done > 0) Icons.Rounded.Check else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (x.done > 0) Color(0xFF51CF66) else Color(0xFF6C6F8A),
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = DataVocab.exerciseDisplayName(x.n, isZh),
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatTodayExDetail(x, isZh),
                                    color = Color(0xFFA5A8C2),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                Text(
                    text = if (isToday) {
                        if (isZh) "训练详情未公开" else "Workout details are not public"
                    } else {
                        if (isZh) "今天还没有记录训练" else "No workout logged today yet"
                    },
                    color = Color(0xFFA5A8C2),
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.09f))
                .clickable {
                    Haptics.tap(view)
                    onOpenGym()
                }
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isZh) "去这家健身房" else "View Gym Page",
                color = Color(0xFFFFD43B),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun formatTodayExDetail(x: TodayEx, isChinese: Boolean): String {
    if (x.done == 0) {
        return if (isChinese) "计划 ${x.plan} 组" else "${x.plan} sets planned"
    }
    val rawTop = x.top?.trim()
    if (!rawTop.isNullOrEmpty()) {
        val top = if (isChinese) rawTop else rawTop.replace(" 分钟", " min").replace(" 次", " reps")
        return if (x.plan > 1) {
            if (isChinese) "$top · ${x.done} 组" else "$top · ${x.done} sets"
        } else {
            top
        }
    }
    return if (isChinese) "${x.done} 组" else "${x.done} sets"
}
