package com.kaigreen.xtraining.ui.exlib

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.ProgressJudge
import com.kaigreen.xtraining.data.TimedExercise
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.globe.GlobeLandLoader
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.delay
import java.net.URLEncoder
import java.util.Locale

/**
 * 动作图 WebP 帧缓存（从 assets/exlib/<motionKey>/f00.webp..f11.webp 读取）：
 * - 找不到素材的动作返回 null，由 UI 展示部位首字，绝不拿相近动作图冒充
 */
object ExerciseWebpCache {
    private const val FRAME_COUNT = 12
    private val bitmapCache = object : LruCache<String, ImageBitmap>(64) {}
    private val missingKeys = HashSet<String>()

    fun hasAsset(context: Context, motionKey: String): Boolean {
        if (motionKey.isBlank()) return false
        if (motionKey in missingKeys) return false
        val cacheKey = "$motionKey/0"
        if (bitmapCache.get(cacheKey) != null) return true
        return loadFrame(context, motionKey, 0) != null
    }

    fun loadFrame(context: Context, motionKey: String, frameIndex: Int): ImageBitmap? {
        if (motionKey.isBlank() || motionKey in missingKeys) return null
        val idx = frameIndex.coerceIn(0, FRAME_COUNT - 1)
        val cacheKey = "$motionKey/$idx"
        bitmapCache.get(cacheKey)?.let { return it }
        val path = String.format(Locale.US, "exlib/%s/f%02d.webp", motionKey, idx)
        return try {
            context.assets.open(path).use { input ->
                val bmp = BitmapFactory.decodeStream(input)?.asImageBitmap()
                if (bmp != null) {
                    bitmapCache.put(cacheKey, bmp)
                }
                bmp
            }
        } catch (_: Throwable) {
            if (idx == 0) missingKeys.add(motionKey)
            null
        }
    }

    /** 来回 ping-pong 播放帧序：0..11..1 */
    fun pingPongFrame(tick: Int): Int {
        val period = (FRAME_COUNT - 1) * 2
        val pos = ((tick % period) + period) % period
        return if (pos < FRAME_COUNT) pos else period - pos
    }
}

/**
 * 通用动作缩略图/动图组件：
 * - 动作库精确匹配且存在 WebP 素材时展示透明底 WebP（列表只展示第 0 帧，详情页来回播放）
 * - 系统关动画或传入 staticFrameIndex 时固定静止帧
 * - 动作库里没有的动作或尚未打包素材的动作：展示部位首字，绝不冒充
 */
@Composable
fun ExerciseThumbImage(
    exerciseName: String,
    part: String?,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    cornerRadius: Dp = 14.dp,
    animate: Boolean = false,
    staticFrameIndex: Int? = null
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val info = remember(exerciseName) { ExerciseLib.findExact(exerciseName) }
    val motionKey = info?.motionKey.orEmpty()
    val reduceMotion = remember(context) { GlobeLandLoader.isReduceMotion(context) }

    val frame0 = remember(motionKey) {
        if (motionKey.isNotEmpty()) ExerciseWebpCache.loadFrame(context, motionKey, 0) else null
    }

    var currentFrameIdx by remember(motionKey, staticFrameIndex) {
        mutableIntStateOf(staticFrameIndex ?: 0)
    }

    val shouldAnimate = animate && frame0 != null && !reduceMotion && staticFrameIndex == null
    LaunchedEffect(motionKey, shouldAnimate) {
        if (!shouldAnimate) return@LaunchedEffect
        var tick = 0
        while (true) {
            currentFrameIdx = ExerciseWebpCache.pingPongFrame(tick)
            tick++
            delay(110L)
        }
    }

    val displayBitmap = remember(motionKey, currentFrameIdx, frame0) {
        if (frame0 == null) null
        else if (currentFrameIdx == 0) frame0
        else ExerciseWebpCache.loadFrame(context, motionKey, currentFrameIdx) ?: frame0
    }

    val resolvedPart = part ?: info?.part ?: ""
    val partInitial = remember(resolvedPart, isZh) {
        when (resolvedPart) {
            "胸" -> if (isZh) "胸" else "C"
            "肩" -> if (isZh) "肩" else "S"
            "背" -> if (isZh) "背" else "B"
            "腿" -> if (isZh) "腿" else "L"
            "手臂" -> if (isZh) "臂" else "A"
            "腹肌" -> if (isZh) "腹" else "Ab"
            "有氧" -> if (isZh) "氧" else "Ca"
            else -> resolvedPart.take(1).ifEmpty { if (isZh) "练" else "X" }
        }
    }
    val partColor = XtColors.PetalColors[resolvedPart] ?: p.accent

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                if (displayBitmap != null) {
                    if (p.isDark) cs.surfaceContainerHigh else Color(0xFFF0EEF3)
                } else {
                    partColor.copy(alpha = if (p.isDark) 0.22f else 0.14f)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (displayBitmap != null) {
            Image(
                bitmap = displayBitmap,
                contentDescription = exerciseName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
            )
        } else {
            Text(
                text = partInitial,
                color = partColor,
                fontSize = if (size >= 80.dp) 30.sp else if (size >= 52.dp) 20.sp else 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

/**
 * 动作库主标签页（PR 5.4）：
 * - 搜索（中英文、器械都能搜）+ 部位筛选 + 两列图网格（列表仅显示第 0 帧）
 * - 点击进入全屏动作详情页
 */
@Composable
fun ExerciseLibScreen(
    state: UiState,
    onOpenExercise: (ExerciseInfo) -> Unit,
    staticFrameIndex: Int? = null
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    var query by remember { mutableStateOf("") }
    var selectedPart by remember { mutableStateOf("全部") }

    val filtered = remember(query, selectedPart) {
        val q = query.trim().lowercase(Locale.US)
        ExerciseLib.all.filter { info ->
            val partMatch = selectedPart == "全部" || info.part == selectedPart
            val queryMatch = q.isEmpty() ||
                info.name.lowercase(Locale.US).contains(q) ||
                info.enName.lowercase(Locale.US).contains(q) ||
                info.equipmentZh.lowercase(Locale.US).contains(q) ||
                info.equipmentEn.lowercase(Locale.US).contains(q) ||
                info.part.lowercase(Locale.US).contains(q)
            partMatch && queryMatch
        }
    }

    val partFilters = remember { listOf("全部") + Parts.strength }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "动作库" else "Exercises",
                color = cs.onBackground,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isZh) "${filtered.size} 个动作" else "${filtered.size} exercises",
                color = cs.onSurfaceVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(Modifier.height(12.dp))

        // 中英文搜索框
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp))
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = if (isZh) "清除搜索" else "Clear", modifier = Modifier.size(18.dp))
                    }
                }
            },
            placeholder = {
                Text(
                    text = if (isZh) "搜中英文动作名或器械" else "Search exercise or equipment",
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(10.dp))

        // 部位筛选条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            partFilters.forEach { part ->
                val label = if (part == "全部") {
                    if (isZh) "全部" else "All"
                } else {
                    DataVocab.partLabel(part, isZh)
                }
                PixelFilterChip(
                    text = label,
                    selected = selectedPart == part,
                    onClick = { selectedPart = part }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isZh) "没有找到匹配的动作" else "No matching exercises",
                    color = cs.onSurfaceVariant,
                    fontSize = 15.sp
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 108.dp)
            ) {
                items(filtered, key = { it.name }) { info ->
                    val isTimed = TimedExercise.isTimed(info.name, state.settings.timedMap, state.settings.customPartMap)
                    val recordCount = remember(state.workouts, info.name) {
                        state.workouts.count { w -> w.exercises.any { it.name == info.name } }
                    }
                    GlassCard(
                        cornerRadius = 22.dp,
                        padding = 12.dp,
                        onClick = {
                            Haptics.tap(view)
                            onOpenExercise(info)
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.15f),
                            contentAlignment = Alignment.Center
                        ) {
                            ExerciseThumbImage(
                                exerciseName = info.name,
                                part = info.part,
                                size = 104.dp,
                                cornerRadius = 18.dp,
                                animate = false,
                                staticFrameIndex = staticFrameIndex ?: 0,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (isTimed) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .clip(CircleShape)
                                        .background(cs.primaryContainer)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (isZh) "计时" else "Timed",
                                        color = cs.onPrimaryContainer,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Text(
                            text = info.displayName(isZh),
                            color = cs.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${DataVocab.partLabel(info.part, isZh)} · ${info.equipment(isZh)}",
                            color = cs.onSurfaceVariant,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (recordCount > 0) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isZh) "练过 $recordCount 次" else "$recordCount sessions",
                                color = cs.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
                item(span = { GridItemSpan(2) }) {
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

/**
 * 动作详情全屏页（支持系统返回键退一层，PR 1.2 + PR 5.4）：
 * - 顶部动图演示（透明底 WebP 12 帧来回播放；系统关动画静止；无素材展示部位首字）
 * - 器械、主练与辅助肌肉标签 + BodyFigureCanvas 示意图（练背自动显示背面）
 * - 要领步骤（steps）与注意点（tips）
 * - 我的记录（历史最佳、次数、最近 3 次；计时动作显示时长，绝不写成「60 次」）
 * - 看抖音教学（中文跳抖音，英文跳 YouTube）
 */
@Composable
fun ExerciseDetailOverlay(
    info: ExerciseInfo,
    state: UiState,
    onBack: () -> Unit,
    staticFrameIndex: Int? = null
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    val isTimed = TimedExercise.isTimed(info.name, state.settings.timedMap, state.settings.customPartMap)
    val inLb = state.isLbFor(info.name)
    val unitStr = if (inLb) "lb" else "kg"

    val sessions = remember(state.workouts, info.name) {
        state.workouts
            .sortedByDescending { it.date }
            .mapNotNull { w ->
                val ex = w.exercises.firstOrNull { it.name == info.name } ?: return@mapNotNull null
                w.date to ex
            }
    }

    val bestSummary = remember(sessions, isTimed, inLb, isZh) {
        if (sessions.isEmpty()) null
        else if (isTimed) {
            val bestSec = sessions.maxOfOrNull { TimedExercise.bestSeconds(it.second.sets) } ?: 0.0
            if (bestSec > 0.0) TimedExercise.text(bestSec.toInt()) else null
        } else {
            val bestSet = sessions.mapNotNull { ProgressJudge.best(it.second.sets) }
                .maxByOrNull { it.score }
            if (bestSet != null && bestSet.weight > 0.0) {
                "${WU.fmtNum(WU.display(bestSet.weight, inLb))} $unitStr × ${WU.fmtNum(bestSet.reps)}"
            } else null
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = cs.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // 顶栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        Haptics.tap(view)
                        onBack()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = if (isZh) "返回" else "Back"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = info.displayName(isZh),
                        color = cs.onBackground,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isZh) info.enName else info.name,
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. 动图演示 + 肌肉示意图
                GlassCard(cornerRadius = 24.dp, padding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExerciseThumbImage(
                            exerciseName = info.name,
                            part = info.part,
                            size = 156.dp,
                            cornerRadius = 20.dp,
                            animate = true,
                            staticFrameIndex = staticFrameIndex,
                            modifier = Modifier.weight(1.3f).height(168.dp)
                        )
                        Column(
                            modifier = Modifier.weight(0.9f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BodyFigureCanvas(
                                back = info.part == "背",
                                partLevel = { partName ->
                                    when {
                                        partName == info.part -> 1.0
                                        partName in info.secondary -> 0.35
                                        else -> 0.0
                                    }
                                },
                                modifier = Modifier.size(width = 76.dp, height = 148.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // 器械 & 主练/辅助肌肉标签
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MuscleBadge(
                            text = if (isZh) "主练 · ${info.part}" else "Primary · ${DataVocab.partLabel(info.part, false)}",
                            bg = cs.primaryContainer,
                            fg = cs.onPrimaryContainer
                        )
                        info.secondary.forEach { sec ->
                            MuscleBadge(
                                text = if (isZh) "辅助 · $sec" else "Assist · ${DataVocab.partLabel(sec, false)}",
                                bg = cs.secondaryContainer,
                                fg = cs.onSecondaryContainer
                            )
                        }
                        MuscleBadge(
                            text = info.equipment(isZh),
                            bg = cs.surfaceContainerHigh,
                            fg = cs.onSurfaceVariant
                        )
                    }
                }

                // 2. 动作要领步骤
                val steps = info.steps(isZh).ifEmpty { listOf(info.cues(isZh)) }
                GlassCard(cornerRadius = 24.dp, padding = 16.dp) {
                    Text(
                        text = if (isZh) "动作要领" else "How To",
                        color = cs.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    steps.forEachIndexed { idx, step ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(cs.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    color = cs.onPrimaryContainer,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = step,
                                color = cs.onSurface,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    val tips = info.tips(isZh)
                    if (tips.isNotEmpty()) {
                        GlassDivider(modifier = Modifier.padding(vertical = 12.dp))
                        Text(
                            text = if (isZh) "注意点" else "Key Tips",
                            color = cs.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        tips.forEach { tip ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = p.accent,
                                    modifier = Modifier.size(16.dp).padding(top = 2.dp)
                                )
                                Text(
                                    text = tip,
                                    color = cs.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // 3. 我的记录
                GlassCard(cornerRadius = 24.dp, padding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isZh) "我的记录" else "My History",
                            color = cs.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (sessions.isNotEmpty()) {
                            Text(
                                text = if (isZh) "共 ${sessions.size} 次" else "${sessions.size} sessions",
                                color = cs.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (sessions.isEmpty()) {
                        Text(
                            text = if (isZh) "还没练过这个动作" else "Not logged yet",
                            color = cs.onSurfaceVariant,
                            fontSize = 14.sp
                        )
                    } else {
                        if (bestSummary != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(cs.surfaceContainerHigh)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isZh) "历史最佳" else "Personal Best",
                                    color = cs.onSurfaceVariant,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = bestSummary,
                                    color = cs.primary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        sessions.take(3).forEachIndexed { idx, (date, ex) ->
                            if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = Day.shortLabel(date, isZh),
                                    color = cs.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = WU.setsSummary(ex, inLb, isZh, state.settings.customPartMap, state.settings.timedMap),
                                    color = cs.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }
                }

                // 4. 看抖音教学（现有逻辑）
                PixelOutlinedButton(
                    text = if (isZh) "看抖音教学" else "Watch Video Tutorial",
                    icon = Icons.Rounded.PlayCircle,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        Haptics.tap(view)
                        openExerciseVideoTutorial(context, info, isZh)
                    }
                )
            }
        }
    }
}

@Composable
private fun MuscleBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** 打开动作教学搜索（中文走抖音，英文走 YouTube，未装客户端自动回退浏览器） */
fun openExerciseVideoTutorial(context: Context, info: ExerciseInfo, isChinese: Boolean) {
    val query = if (isChinese) "${info.name} 动作教学" else "${info.enName} form tutorial"
    val encoded = URLEncoder.encode(query, "UTF-8")
    if (isChinese) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("snssdk1128://search/result?keyword=$encoded"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        } catch (_: ActivityNotFoundException) {
            // 未安装抖音时回退到网页版抖音搜索
        } catch (_: Throwable) {
        }
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.douyin.com/search/$encoded"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    } else {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
