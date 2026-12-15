package com.kaigreen.xtraining.ui.hot

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kaigreen.xtraining.data.EventsCdn
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.theme.*

/**
 * 热门视频榜（B1，对照 iOS DouyinRank.swift，不做顶部「我关注的博主」栏）
 * Pixel M3 风格：大标题 + 榜单 SegmentedButton + 排序 FilterChip + 分类下拉 + 9:16 竖屏封面 + 抖音直达/网页回退
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HotScreen(
    state: UiState,
    onRefresh: (Boolean) -> Unit
) {
    val p = LocalXtPalette.current
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val context = LocalContext.current
    val view = LocalView.current

    val payload = state.douyinRank
    val boards = remember(payload) { DouyinRankLogic.resolvedBoards(payload) }
    var selectedBoardIdx by remember { mutableIntStateOf(0) }
    val activeBoard = boards.getOrElse(selectedBoardIdx) { boards.first() }

    var sort by remember { mutableStateOf(DouyinSort.HOT) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var showCategoryMenu by remember { mutableStateOf(false) }

    val categories = remember(payload.items, activeBoard) {
        DouyinRankLogic.categories(payload.items, activeBoard)
    }
    LaunchedEffect(activeBoard.id) {
        if (selectedCategory != null && selectedCategory !in categories) {
            selectedCategory = null
        }
    }
    LaunchedEffect(Unit) {
        onRefresh(false)
    }

    val ranked = remember(payload.items, activeBoard, sort, selectedCategory) {
        DouyinRankLogic.ranked(payload.items, activeBoard, sort, selectedCategory)
    }

    PullToRefreshBox(
        isRefreshing = state.douyinRankRefreshing,
        onRefresh = {
            Haptics.tap(view)
            onRefresh(true)
        },
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 标题与榜单切换 SegmentedButton
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column {
                        Text(
                            text = if (isZh) "热门视频" else "Trending Videos",
                            color = cs.onBackground,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val sub = activeBoard.subtitle ?: payload.weekLabel.orEmpty()
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                color = cs.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                    }

                    if (boards.size >= 2) {
                        PixelSegmentedRow(
                            options = boards.map { it.title },
                            selectedIndex = selectedBoardIdx.coerceIn(0, boards.lastIndex),
                            onSelect = { selectedBoardIdx = it }
                        )
                    }

                    // 排序 FilterChip（热度 / 点赞 / 收藏）+ 分类下拉菜单
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DouyinSort.entries.forEach { s ->
                                PixelFilterChip(
                                    text = s.label(isZh),
                                    selected = sort == s,
                                    onClick = { sort = s }
                                )
                            }
                        }

                        if (categories.isNotEmpty()) {
                            Box {
                                PixelFilterChip(
                                    text = selectedCategory ?: (if (isZh) "全部分类" else "All"),
                                    selected = selectedCategory != null,
                                    onClick = { showCategoryMenu = true },
                                    icon = Icons.Rounded.KeyboardArrowDown
                                )
                                DropdownMenu(
                                    expanded = showCategoryMenu,
                                    onDismissRequest = { showCategoryMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(if (isZh) "全部分类" else "All Categories") },
                                        onClick = {
                                            selectedCategory = null
                                            showCategoryMenu = false
                                        }
                                    )
                                    categories.forEach { cat ->
                                        DropdownMenuItem(
                                            text = { Text(cat) },
                                            onClick = {
                                                selectedCategory = cat
                                                showCategoryMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (ranked.isEmpty()) {
                item(key = "empty") {
                    GlassCard {
                        Text(
                            text = if (isZh) "暂无上榜视频，下拉刷新试试" else "No trending videos yet. Pull to refresh",
                            color = cs.onSurfaceVariant,
                            fontSize = 15.sp
                        )
                    }
                }
            } else {
                itemsIndexed(ranked, key = { _, v -> v.id }) { idx, video ->
                    HotVideoRow(
                        rank = idx + 1,
                        video = video,
                        showTrend = activeBoard.showTrend == true,
                        sort = sort,
                        onClick = {
                            Haptics.tap(view)
                            openDouyinVideo(context, video)
                        }
                    )
                }

                if (!payload.updated.isNullOrBlank()) {
                    item(key = "footer") {
                        Text(
                            text = if (isZh) "榜单更新于 ${payload.updated} · 共 ${ranked.size} 条 · 下拉刷新"
                            else "Updated ${payload.updated} · ${ranked.size} videos · Pull to refresh",
                            color = p.textTertiary,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HotVideoRow(
    rank: Int,
    video: DouyinVideo,
    showTrend: Boolean,
    sort: DouyinSort,
    onClick: () -> Unit
) {
    val p = LocalXtPalette.current
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current

    GlassCard(
        cornerRadius = 24.dp,
        padding = 12.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 名次列 + 趋势变化（前 3 名使用主题色）
            Column(
                modifier = Modifier.width(30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "$rank",
                    color = if (rank <= 3) cs.primary else cs.onSurfaceVariant,
                    fontSize = if (rank <= 3) 20.sp else 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                if (showTrend) {
                    when {
                        video.isNew == true -> {
                            Text(
                                text = if (isZh) "新" else "NEW",
                                color = cs.onPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(cs.primary)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        (video.trend ?: 0) > 0 -> {
                            Text(
                                text = "▲${video.trend}",
                                color = p.trendUp,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        (video.trend ?: 0) < 0 -> {
                            Text(
                                text = "▼${-(video.trend ?: 0)}",
                                color = p.trendDown,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }

            // 9:16 竖屏封面（54 x 96 dp），优先加载改写后的封面图，否则分类渐变色块
            VideoCover9x16(video = video)

            // 标题（最多 2 行）+ 博主名 + 点赞/热度指标
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = video.title,
                    color = cs.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 20.sp
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = video.creator,
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (video.category.isNotBlank()) {
                        Text(
                            text = video.category,
                            color = cs.onSecondaryContainer,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(cs.secondaryContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricChip(
                        icon = Icons.Rounded.Favorite,
                        text = DouyinRankLogic.formatCount(video.likes),
                        highlighted = sort == DouyinSort.LIKES
                    )
                    MetricChip(
                        icon = Icons.Rounded.LocalFireDepartment,
                        text = DouyinRankLogic.formatCount(video.hot),
                        highlighted = sort == DouyinSort.HOT
                    )
                    MetricChip(
                        icon = Icons.Rounded.Bookmark,
                        text = DouyinRankLogic.formatCount(video.collects),
                        highlighted = sort == DouyinSort.COLLECTS
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    highlighted: Boolean
) {
    val cs = MaterialTheme.colorScheme
    val tint = if (highlighted) cs.primary else cs.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        Text(
            text = text,
            color = tint,
            fontSize = 12.sp,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun VideoCover9x16(video: DouyinVideo) {
    val coverUrl = remember(video.cover) { EventsCdn.rewriteCoverURL(video.cover) }
    val palette = when (video.category) {
        "增肌教学" -> listOf(Color(0xFFFF6B35), Color(0xFFD62976))
        "减脂跟练" -> listOf(Color(0xFF00B894), Color(0xFF0984E3))
        "健美备赛" -> listOf(Color(0xFF3A353F), Color(0xFFB8860B))
        "力量科普" -> listOf(Color(0xFF5E5CE6), Color(0xFF0A84FF))
        else -> listOf(Color(0xFF3A3A3C), Color(0xFF1C1C1E))
    }
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = Modifier
            .width(54.dp)
            .height(96.dp)
            .clip(shape)
            .background(Brush.linearGradient(palette)),
        contentAlignment = Alignment.Center
    ) {
        if (coverUrl != null) {
            AsyncImage(
                model = coverUrl,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.28f))
                    .padding(4.dp)
            )
        }
        if (!video.duration.isNullOrBlank()) {
            Text(
                text = video.duration,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}

/**
 * 打开抖音视频：有 videoId 优先 snssdk1128://aweme/detail/<id>，未装抖音回退网页，否则打开 url
 */
private fun openDouyinVideo(context: Context, video: DouyinVideo) {
    val vid = video.videoId?.trim().orEmpty()
    if (vid.isNotEmpty() && vid.all { it.isDigit() }) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("snssdk1128://aweme/detail/$vid")))
            return
        } catch (_: ActivityNotFoundException) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.douyin.com/video/$vid")))
            }
            return
        }
    }
    val url = video.url?.trim().orEmpty()
    if (url.startsWith("http")) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    } else {
        val q = Uri.encode("${video.creator} ${video.title}".trim())
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.douyin.com/search/$q")))
        }
    }
}
