package com.kaigreen.xtraining.ui.races

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.model.Day
import com.kaigreen.xtraining.model.LiveInfo
import com.kaigreen.xtraining.model.RaceEvent
import com.kaigreen.xtraining.ui.UiState
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.max

/**
 * 赛事日历页：国内 / 全球 / 我追的 / 已结束（HorizontalPager 左右滑动）
 * 顶部追剧日历黑色翻页倒计时大卡 + 实时直播状态轮询 + CalendarContract 加系统日历提醒
 */
@Composable
fun RacesScreen(
    state: UiState,
    onToggleFollow: (String) -> Unit,
    onRefreshLive: () -> Unit,
    enableLivePolling: Boolean = true
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val context = LocalContext.current
    val initialTab = if (isZh) 0 else 1
    val pagerState = rememberPagerState(initialPage = initialTab, pageCount = { 4 })
    val scope = rememberCoroutineScope()

    // 停留在赛事页每 60s 刷新直播状态
    LaunchedEffect(enableLivePolling) {
        if (!enableLivePolling) return@LaunchedEffect
        while (true) {
            onRefreshLive()
            delay(60_000L)
        }
    }

    val tabs = if (isZh) listOf("国内", "全球", "我追的", "已结束") else listOf("China", "Global", "Following", "Past")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isZh) "赛事" else "Races",
                color = p.textPrimary,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tabs.forEachIndexed { idx, label ->
                    GlassPillButton(
                        text = label,
                        selected = pagerState.currentPage == idx,
                        onClick = { scope.launch { pagerState.animateScrollToPage(idx) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val filtered = remember(state.events, state.settings.followedRaces, page, state.today) {
                when (page) {
                    0 -> state.events.filter { !it.isPast(state.today) && it.effectiveRegion == "cn" }.sortedBy { it.date ?: "9" }
                    1 -> state.events.filter { !it.isPast(state.today) && it.effectiveRegion != "cn" }.sortedBy { it.date ?: "9" }
                    2 -> state.events.filter { !it.isPast(state.today) && it.id in state.settings.followedRaces }.sortedBy { it.date ?: "9" }
                    else -> state.events.filter { it.isPast(state.today) }.sortedByDescending { it.date ?: "" }
                }
            }

            // 追剧日历大卡：优先展示已追且直播中/最近的赛事
            val heroRace = remember(filtered, state.settings.followedRaces, state.liveStatus, page) {
                if (page == 3) null else {
                    val followed = filtered.filter { it.id in state.settings.followedRaces }
                    followed.firstOrNull { state.liveStatus[it.id]?.s == "live" }
                        ?: followed.firstOrNull()
                        ?: filtered.firstOrNull()
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (heroRace != null) {
                    item(key = "hero_${heroRace.id}") {
                        RaceFlipCountdownCard(
                            race = heroRace,
                            today = state.today,
                            live = state.liveStatus[heroRace.id],
                            followed = heroRace.id in state.settings.followedRaces,
                            onToggleFollow = { onToggleFollow(heroRace.id) },
                            onAddCalendar = { addRaceToCalendar(context, heroRace, isZh) },
                            onOpenUrl = { url -> openExternalUrl(context, url) }
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        GlassCard {
                            Text(
                                text = when (page) {
                                    2 -> if (isZh) "还没有追任何赛事，点赛事右侧「追赛」即可开启倒计时" else "Not following any races yet"
                                    else -> if (isZh) "暂无赛事安排" else "No races listed"
                                },
                                color = p.textSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { race ->
                        RaceListRow(
                            race = race,
                            today = state.today,
                            live = state.liveStatus[race.id],
                            followed = race.id in state.settings.followedRaces,
                            onToggleFollow = { onToggleFollow(race.id) },
                            onAddCalendar = { addRaceToCalendar(context, race, isZh) },
                            onOpenUrl = { url -> openExternalUrl(context, url) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RaceFlipCountdownCard(
    race: RaceEvent,
    today: String,
    live: LiveInfo?,
    followed: Boolean,
    onToggleFollow: () -> Unit,
    onAddCalendar: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val isZh = LocalIsChinese.current
    val isPast = race.isPast(today)
    val isLive = !isPast && live?.s == "live"
    val days = max(0, race.daysUntil(today) ?: 0)
    val months = (days / 30).coerceAtMost(99)
    val weeks = ((days % 30) / 7).coerceAtMost(99)
    val remDays = (days % 7).coerceAtMost(99)

    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(listOf(Color(0xFF1A1A20), Color(0xFF0E0E12)))
            )
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isLive) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFF3B30)))
                    Text(if (isZh) "正在直播" else "LIVE NOW", color = Color(0xFFFF453A), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                } else {
                    Text(
                        text = race.level.ifBlank { race.org },
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Text(
                text = race.date ?: "",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 12.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = race.displayName(isZh),
                color = Color.White,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val loc = listOfNotNull(race.country, race.city).filter { it.isNotBlank() }.joinToString(" · ")
            if (loc.isNotBlank()) {
                Text(
                    text = "$loc  ${race.timeText(isZh)}",
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 13.sp
                )
            }
        }

        // 翻页倒计时方块（月 / 周 / 天）或直播按钮
        if (isLive) {
            val url = live?.url ?: race.url
            AccentCapsuleButton(
                text = if (isZh) "进入直播间" else "Watch Live",
                onClick = { if (!url.isNullOrBlank()) onOpenUrl(url) },
                modifier = Modifier.fillMaxWidth()
            )
        } else if (days == 0 && !isPast) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (isZh) "今天开赛" else "Starts Today", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FlipDigitBox(months, if (isZh) "月" else "MO", Modifier.weight(1f))
                FlipDigitBox(weeks, if (isZh) "周" else "WK", Modifier.weight(1f))
                FlipDigitBox(remDays, if (isZh) "天" else "DAY", Modifier.weight(1f))
            }
        }

        // 底部动作条：追赛 / 加日历 / 官网
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RaceActionChip(
                label = if (followed) (if (isZh) "已追" else "Following") else (if (isZh) "追赛" else "Follow"),
                icon = if (followed) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                highlight = followed,
                onClick = onToggleFollow,
                modifier = Modifier.weight(1f)
            )
            RaceActionChip(
                label = if (isZh) "加日历" else "Calendar",
                icon = Icons.Rounded.Event,
                highlight = false,
                onClick = onAddCalendar,
                modifier = Modifier.weight(1f)
            )
            if (!race.url.isNullOrBlank()) {
                RaceActionChip(
                    label = if (isZh) "官网" else "Web",
                    icon = Icons.Rounded.OpenInNew,
                    highlight = false,
                    onClick = { onOpenUrl(race.url) },
                    modifier = Modifier.weight(0.9f)
                )
            }
        }
    }
}

@Composable
private fun FlipDigitBox(value: Int, label: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .border(0.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = String.format(Locale.US, "%02d", value),
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Text(label, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
    }
}

@Composable
private fun RaceActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalXtPalette.current
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (highlight) p.accent else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun RaceListRow(
    race: RaceEvent,
    today: String,
    live: LiveInfo?,
    followed: Boolean,
    onToggleFollow: () -> Unit,
    onAddCalendar: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    var expanded by remember { mutableStateOf(false) }
    val isPast = race.isPast(today)
    val isLive = !isPast && live?.s == "live"
    val days = race.daysUntil(today)

    GlassCard(
        cornerRadius = 24.dp,
        padding = 14.dp,
        onClick = { expanded = !expanded }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 左侧倒计时方块
            Column(
                modifier = Modifier
                    .width(54.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isLive) Color(0xFFFF3B30).copy(alpha = 0.18f) else p.inputBg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                when {
                    isLive -> Text("LIVE", color = Color(0xFFFF3B30), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    isPast -> Text(if (isZh) "已结束" else "Past", color = p.textSecondary, fontSize = 12.sp)
                    days == null -> Text("TBD", color = p.textSecondary, fontSize = 12.sp)
                    days <= 0 -> Text(if (isZh) "今天" else "Now", color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    else -> {
                        Text("$days", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                        Text(if (isZh) "天" else "d", color = p.textSecondary, fontSize = 12.sp)
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = race.displayName(isZh),
                    color = p.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(race.date, race.city, race.level.takeIf { it.isNotBlank() }).joinToString(" · ")
                Text(meta, color = p.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Icon(
                imageVector = if (followed) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                contentDescription = null,
                tint = if (followed) p.accent else p.textTertiary,
                modifier = Modifier
                    .size(22.dp)
                    .clickable(onClick = onToggleFollow)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassDivider()
                if (!race.divs.isNullOrBlank()) {
                    Text(
                        text = (if (isZh) "组别：" else "Divisions: ") + race.divs,
                        color = p.textSecondary,
                        fontSize = 13.sp
                    )
                }
                if (!race.desc.isNullOrBlank()) {
                    Text(text = race.desc, color = p.textSecondary, fontSize = 13.sp)
                }
                if (!race.res.isNullOrEmpty()) {
                    race.res.take(3).forEach { grp ->
                        Text(
                            text = "${grp.d}: ${grp.t.joinToString(" / ")}",
                            color = p.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPillButton(
                        text = if (isZh) "加入系统日历" else "Add to Calendar",
                        icon = Icons.Rounded.Event,
                        onClick = onAddCalendar
                    )
                    val targetUrl = live?.url ?: race.url
                    if (!targetUrl.isNullOrBlank()) {
                        GlassPillButton(
                            text = if (isLive) (if (isZh) "看直播" else "Watch") else (if (isZh) "查看官网" else "Website"),
                            icon = Icons.Rounded.OpenInNew,
                            onClick = { onOpenUrl(targetUrl) }
                        )
                    }
                }
            }
        }
    }
}

private fun addRaceToCalendar(context: Context, race: RaceEvent, isChinese: Boolean) {
    val startMs = race.startEpochMillis() ?: System.currentTimeMillis()
    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, race.displayName(isChinese))
        val loc = listOfNotNull(race.country, race.city).filter { it.isNotBlank() }.joinToString(" ")
        if (loc.isNotBlank()) putExtra(CalendarContract.Events.EVENT_LOCATION, loc)
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
        if (race.isMultiDay()) {
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
            val endDay = race.end?.let { Day.add(it, 1) }?.let { Day.parse(it) }
            val endMs = endDay?.atStartOfDay(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                ?: (startMs + 86_400_000L)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
        } else {
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMs + 8 * 3_600_000L)
        }
        val desc = listOfNotNull(race.divs, race.desc, race.url).filter { it.isNotBlank() }.joinToString("\n")
        if (desc.isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, desc)
    }
    runCatching { context.startActivity(intent) }
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
