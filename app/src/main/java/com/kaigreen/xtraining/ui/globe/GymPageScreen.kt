package com.kaigreen.xtraining.ui.globe

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.kaigreen.xtraining.data.globe.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private sealed interface GymPhotoSlot {
    data class Approved(val url: String) : GymPhotoSlot
    data class LocalPending(val bytes: ByteArray) : GymPhotoSlot
    data class ServerPending(val url: String) : GymPhotoSlot
    data object AddTile : GymPhotoSlot
}

/**
 * 健身房主页（跟随白天 / 夜间 Pixel M3 风格，对齐效果图 ⑤ 与需求第 8 节）：
 * - 顶部返回 / 分享 / 举报菜单
 * - 96dp 大头像、名字、「城市 · 区 · 距离」、最常练部位 chips
 * - 三格数据条：本周 / 本月 / 累计打卡（中间 1dp outlineVariant 竖分隔线）
 * - 最近在这练的人（像素小人 + 昵称 + 部位标签 + 时间 + 举报/屏蔽菜单，自动过滤已屏蔽用户）
 * - 3 列照片网格（含本地/服务端「审核中」标签 + 虚线「上传照片」格，支持拍照或相册）
 * - 「今天在这里打卡」主按钮 + 底部「位置不对？纠正位置」Text 按钮
 * - 不显示抖音博主卡
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GymPageScreen(
    gymId: String,
    gymState: GymState,
    onBack: () -> Unit,
    onRefresh: (Boolean) -> Unit,
    onCheckInHere: (GymRef) -> Unit,
    onAgreeGuidelines: () -> Unit,
    onRequestPickPhotoFromGallery: (String) -> Unit,
    onRequestTakePhotoWithCamera: (String) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestFineLocationPermission: ((Boolean) -> Unit) -> Unit = {},
    onFetchFreshPreciseLocation: suspend () -> PreciseLocationResult = { PreciseLocationResult.NeedsFinePermission },
    onOpenAppSettings: () -> Unit = {},
    onFixGymLocation: suspend (gymId: String, lat: Double, lon: Double, fallbackCity: String) -> Boolean,
    onSubmitReport: suspend (UgcReportTarget, ReportReason) -> Boolean,
    onBlockUser: (String, String) -> Unit,
    onShowToast: (String) -> Unit,
    staticPreview: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var overflowExpanded by remember { mutableStateOf(false) }
    var photoPreviewUrl by remember { mutableStateOf<String?>(null) }
    var reportTarget by remember { mutableStateOf<UgcReportTarget?>(null) }
    var showPhotoSourceSheet by remember { mutableStateOf(false) }
    var pendingConsentAction by remember { mutableStateOf<String?>(null) } // "photo" | "checkin"
    var pendingFixLocation by remember { mutableStateOf<LatLon?>(null) }
    var locatingFix by remember { mutableStateOf(false) }
    var showNeedFineFixDialog by remember { mutableStateOf(false) }
    var fixingLocation by remember { mutableStateOf(false) }

    val gym = remember(gymId, gymState.world) { gymState.gym(gymId) }

    LaunchedEffect(gymId) {
        if (gym == null && !staticPreview) {
            onRefresh(false)
        }
    }

    BackHandler {
        when {
            photoPreviewUrl != null -> photoPreviewUrl = null
            showPhotoSourceSheet -> showPhotoSourceSheet = false
            pendingConsentAction != null -> pendingConsentAction = null
            reportTarget != null -> reportTarget = null
            pendingFixLocation != null -> pendingFixLocation = null
            showNeedFineFixDialog -> showNeedFineFixDialog = false
            else -> onBack()
        }
    }

    Scaffold(
        containerColor = cs.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background),
                navigationIcon = {
                    IconButton(onClick = {
                        Haptics.tap(view)
                        onBack()
                    }) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = if (isZh) "返回" else "Back")
                    }
                },
                title = {
                    Text(
                        text = gym?.name ?: (if (isZh) "健身房主页" else "Gym Page"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    if (gym != null) {
                        IconButton(onClick = {
                            Haptics.tap(view)
                            val city = GlobeCities.short(gym, isZh)
                            val shareText = if (isZh) {
                                "我在 X Training 打卡地球发现了「${gym.name}」${if (city.isNotEmpty()) "（$city）" else ""}：本周 ${gym.week} 人打卡，累计 ${gym.total} 次！"
                            } else {
                                "Check out ${gym.name}${if (city.isNotEmpty()) " ($city)" else ""} on X Training Gym Globe: ${gym.week} lifters this week, ${gym.total} total check-ins!"
                            }
                            runCatching {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, if (isZh) "分享健身房" else "Share Gym"))
                            }
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = if (isZh) "分享" else "Share")
                        }
                        Box {
                            IconButton(onClick = { overflowExpanded = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = null)
                            }
                            DropdownMenu(expanded = overflowExpanded, onDismissRequest = { overflowExpanded = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (isZh) "举报健身房" else "Report Gym", color = cs.error) },
                                    leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null, tint = cs.error) },
                                    onClick = {
                                        overflowExpanded = false
                                        reportTarget = UgcReportTarget("gym", gym.id, gym.name)
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (gym == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                if (gymState.loading) {
                    CircularProgressIndicator()
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            text = if (isZh) "暂时打不开这家健身房，稍后再试" else "Couldn't open this gym right now.",
                            color = cs.onSurfaceVariant,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                        PixelTonalButton(
                            text = if (isZh) "重试" else "Retry",
                            onClick = { onRefresh(true) }
                        )
                    }
                }
            }
            return@Scaffold
        }

        val cityShort = remember(gym, isZh) { GlobeCities.short(gym, isZh) }
        val districtName = remember(gym, isZh) {
            if (isZh) GlobeDistricts.nearestName(gym.lat, gym.lon) else null
        }
        val distStr = remember(gym, gymState.location) {
            gymState.distanceTo(gym.lat, gym.lon)?.let { ChinaCoord.fmtDist(it) }
        }
        val metaLine = remember(cityShort, districtName, distStr) {
            listOfNotNull(
                cityShort.takeIf { it.isNotBlank() },
                districtName?.takeIf { it.isNotBlank() },
                distStr
            ).joinToString(" · ")
        }
        val visiblePeople = remember(gym.recent, gymState.blockedUids) {
            gym.recent.filter { !gymState.isBlocked(it.uid) }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 头部：96dp 圆形大头像 + 名字 + 「城市 · 区 · 距离」 + 最常练部位 chips
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GymAvatar(
                    url = gym.cover,
                    seed = GymAvatarPalettes.seedFor(gym.id, gym.name),
                    size = 96.dp,
                    ring = true,
                    ringBackground = cs.background
                )
                Text(
                    text = gym.name,
                    color = cs.onBackground,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                if (metaLine.isNotEmpty()) {
                    Text(
                        text = metaLine,
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                if (gym.top.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        gym.top.take(4).forEach { part ->
                            Text(
                                text = DataVocab.partLabel(part, isZh),
                                color = cs.onPrimaryContainer,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(cs.primaryContainer)
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 2. 数据条：一张卡三格（本周 / 本月 / 累计打卡），中间 1dp outlineVariant 竖分隔线
            GlassCard(cornerRadius = 28.dp, padding = 16.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GymStatCell(
                        value = gym.week.toString(),
                        label = if (isZh) "本周打卡" else "This Week",
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider(
                        thickness = 1.dp,
                        color = cs.outlineVariant,
                        modifier = Modifier.fillMaxHeight().padding(vertical = 4.dp)
                    )
                    GymStatCell(
                        value = gym.month.toString(),
                        label = if (isZh) "本月打卡" else "This Month",
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider(
                        thickness = 1.dp,
                        color = cs.outlineVariant,
                        modifier = Modifier.fillMaxHeight().padding(vertical = 4.dp)
                    )
                    GymStatCell(
                        value = gym.total.toString(),
                        label = if (isZh) "累计打卡" else "All Time",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 3. 最近在这练的人（像素小人 + 昵称 + 部位小标签 + 时间 + ⋮ 举报/屏蔽）
            GlassCard(cornerRadius = 28.dp, padding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isZh) "最近在这练的人" else "Recent Lifters",
                        color = cs.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isZh) "仅公开打卡" else "Public only",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (visiblePeople.isEmpty()) {
                    Text(
                        text = if (isZh) "还没有公开打卡" else "No public check-ins yet",
                        color = cs.onSurfaceVariant,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                } else {
                    visiblePeople.forEachIndexed { idx, person ->
                        if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                        RecentLifterRow(
                            person = person,
                            gymTopPart = gym.top.firstOrNull(),
                            gymState = gymState,
                            onReport = {
                                reportTarget = UgcReportTarget(
                                    targetType = "user",
                                    targetId = person.uid,
                                    label = person.nick.ifBlank { if (isZh) "用户" else "User" }
                                )
                            },
                            onBlock = {
                                onBlockUser(person.uid, person.nick)
                                onShowToast(if (isZh) "已屏蔽该用户" else "User blocked")
                            }
                        )
                    }
                }
            }

            // 4. 照片：3 列网格，最后一格虚线「上传照片」
            GlassCard(cornerRadius = 28.dp, padding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isZh) "照片" else "Photos",
                        color = cs.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isZh) "用户共创 · 审核展示" else "Community · Reviewed",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                Spacer(Modifier.height(12.dp))

                val localUploads = gymState.myUploads[gym.id].orEmpty()
                val myServerPending = if (localUploads.isEmpty()) {
                    gym.pending.filter { gymState.isMe(it.uid) }
                } else emptyList()

                val slots = buildList<GymPhotoSlot> {
                    gym.photos.forEach { add(GymPhotoSlot.Approved(it)) }
                    localUploads.forEach { add(GymPhotoSlot.LocalPending(it)) }
                    myServerPending.forEach { add(GymPhotoSlot.ServerPending(it.url)) }
                    add(GymPhotoSlot.AddTile)
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    slots.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { slot ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                ) {
                                    when (slot) {
                                        is GymPhotoSlot.Approved -> {
                                            val rewritten = remember(slot.url) { GymApi.img(slot.url) }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(cs.surfaceContainerHighest)
                                                    .clickable {
                                                        Haptics.tap(view)
                                                        photoPreviewUrl = slot.url
                                                    }
                                            ) {
                                                AsyncImage(
                                                    model = rewritten,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }

                                        is GymPhotoSlot.LocalPending -> {
                                            val bmp = remember(slot.bytes) {
                                                runCatching { BitmapFactory.decodeByteArray(slot.bytes, 0, slot.bytes.size)?.asImageBitmap() }.getOrNull()
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(cs.surfaceContainerHighest)
                                            ) {
                                                if (bmp != null) {
                                                    Image(
                                                        bitmap = bmp,
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                PendingPhotoBadge(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
                                            }
                                        }

                                        is GymPhotoSlot.ServerPending -> {
                                            val rewritten = remember(slot.url) { GymApi.img(slot.url) }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(cs.surfaceContainerHighest)
                                            ) {
                                                AsyncImage(
                                                    model = rewritten,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                PendingPhotoBadge(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
                                            }
                                        }

                                        GymPhotoSlot.AddTile -> {
                                            val dashColor = cs.outline
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .clickable {
                                                        Haptics.tap(view)
                                                        if (gymState.ugcAgreed) {
                                                            showPhotoSourceSheet = true
                                                        } else {
                                                            pendingConsentAction = "photo"
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Canvas(modifier = Modifier.fillMaxSize()) {
                                                    val r = 16.dp.toPx()
                                                    drawRoundRect(
                                                        color = dashColor,
                                                        cornerRadius = CornerRadius(r, r),
                                                        style = Stroke(
                                                            width = 1.5.dp.toPx(),
                                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                                        )
                                                    )
                                                }
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Add,
                                                        contentDescription = null,
                                                        tint = cs.primary,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                    Text(
                                                        text = if (isZh) "上传照片" else "Add Photo",
                                                        color = cs.onSurfaceVariant,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (isZh) "第一张通过审核的照片会成为健身房头像，新上传照片审核通过后对所有人可见。"
                    else "The first approved photo becomes the gym avatar. New photos appear after review.",
                    color = cs.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }

            // 5. 今天在这里打卡 + 底部纠正位置 Text 按钮
            AccentCapsuleButton(
                text = if (isZh) "今天在这里打卡" else "Check In Here Today",
                icon = Icons.Rounded.LocationOn,
                onClick = {
                    Haptics.tap(view)
                    if (gymState.ugcAgreed) {
                        onCheckInHere(gym.ref)
                    } else {
                        pendingConsentAction = "checkin"
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            fun beginPreciseFix() {
                if (locatingFix || fixingLocation) return
                scope.launch {
                    locatingFix = true
                    when (val res = onFetchFreshPreciseLocation()) {
                        is PreciseLocationResult.Success -> {
                            pendingFixLocation = res.location
                        }
                        PreciseLocationResult.NeedsFinePermission -> {
                            showNeedFineFixDialog = true
                        }
                        PreciseLocationResult.InaccurateOrTimeout -> {
                            onShowToast(
                                if (isZh) "定位不够准，到室外或窗边再试"
                                else "Location isn't accurate enough. Try outdoors or near a window."
                            )
                        }
                    }
                    locatingFix = false
                }
            }

            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButton(
                    enabled = !fixingLocation && !locatingFix,
                    onClick = {
                        Haptics.tap(view)
                        if (gymState.fineLocPermissionGranted) {
                            beginPreciseFix()
                        } else {
                            onRequestFineLocationPermission { grantedFine ->
                                if (grantedFine) {
                                    beginPreciseFix()
                                } else {
                                    showNeedFineFixDialog = true
                                }
                            }
                        }
                    }
                ) {
                    Text(
                        text = when {
                            locatingFix -> if (isZh) "正在获取精确位置..." else "Getting precise location..."
                            fixingLocation -> if (isZh) "正在提交位置..." else "Updating location..."
                            else -> if (isZh) "位置不对？纠正位置" else "Wrong location? Fix it"
                        },
                        color = cs.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // 拍照 / 相册选择面板
        if (showPhotoSourceSheet) {
            ModalBottomSheet(
                onDismissRequest = { showPhotoSourceSheet = false },
                containerColor = cs.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isZh) "上传健身房照片" else "Upload Gym Photo",
                        color = cs.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    GlassCard(
                        cornerRadius = 20.dp,
                        padding = 14.dp,
                        onClick = {
                            showPhotoSourceSheet = false
                            onRequestTakePhotoWithCamera(gym.id)
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = cs.primary)
                            Text(if (isZh) "拍照上传" else "Take Photo", color = cs.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    GlassCard(
                        cornerRadius = 20.dp,
                        padding = 14.dp,
                        onClick = {
                            showPhotoSourceSheet = false
                            onRequestPickPhotoFromGallery(gym.id)
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = cs.primary)
                            Text(if (isZh) "从相册选择" else "Choose from Gallery", color = cs.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 纠正位置需要精确位置提示弹窗
        if (showNeedFineFixDialog) {
            AlertDialog(
                onDismissRequest = { showNeedFineFixDialog = false },
                title = { Text(if (isZh) "新建需要精确位置" else "Precise Location Required") },
                text = {
                    Text(
                        if (isZh) "纠正健身房坐标需要精确位置权限，请在系统设置中开启精确位置后再试。"
                        else "Precise location is needed to update a gym's coordinates. Please enable precise location in Settings."
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        showNeedFineFixDialog = false
                        onOpenAppSettings()
                    }) {
                        Text(if (isZh) "去设置" else "Settings")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showNeedFineFixDialog = false }) {
                        Text(if (isZh) "取消" else "Cancel")
                    }
                }
            )
        }

        // 纠正位置确认弹窗（使用刚采集到的 <= 100m 精确坐标，已转 GCJ-02 一次）
        pendingFixLocation?.let { loc ->
            AlertDialog(
                onDismissRequest = { pendingFixLocation = null },
                title = { Text(if (isZh) "纠正健身房位置？" else "Fix Gym Location?") },
                text = {
                    Text(
                        if (isZh) "将使用你当前精确位置更新「${gym.name}」在打卡地球上的坐标，方便大家准确找到这家健身房。"
                        else "Update ${gym.name}'s coordinates on Gym Globe to your current precise location."
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        pendingFixLocation = null
                        scope.launch {
                            fixingLocation = true
                            val ok = onFixGymLocation(gym.id, loc.lat, loc.lon, gym.city)
                            fixingLocation = false
                            if (ok) {
                                Haptics.success(view)
                                onShowToast(if (isZh) "已提交位置更新" else "Location updated")
                            } else {
                                onShowToast(if (isZh) "提交失败，请稍后重试" else "Failed to update location")
                            }
                        }
                    }) {
                        Text(if (isZh) "确认纠正" else "Update")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingFixLocation = null }) {
                        Text(if (isZh) "取消" else "Cancel")
                    }
                }
            )
        }

        // 大图预览 + 举报照片
        photoPreviewUrl?.let { rawUrl ->
            Dialog(
                onDismissRequest = { photoPreviewUrl = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    AsyncImage(
                        model = GymApi.img(rawUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { photoPreviewUrl = null },
                            modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White)
                        }
                        TextButton(
                            onClick = {
                                photoPreviewUrl = null
                                reportTarget = UgcReportTarget(
                                    targetType = "photo",
                                    targetId = rawUrl,
                                    label = if (isZh) "${gym.name} 照片" else "${gym.name} Photo"
                                )
                            }
                        ) {
                            Icon(Icons.Rounded.Flag, contentDescription = null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isZh) "举报照片" else "Report Photo", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 首次操作社区规则确认
        if (pendingConsentAction != null) {
            CommunityGuidelinesBottomSheet(
                onAgree = {
                    onAgreeGuidelines()
                    val act = pendingConsentAction
                    pendingConsentAction = null
                    when (act) {
                        "photo" -> showPhotoSourceSheet = true
                        "checkin" -> onCheckInHere(gym.ref)
                    }
                },
                onDismiss = { pendingConsentAction = null }
            )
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
    }
}

@Composable
private fun GymStatCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            color = cs.onSurface,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Text(
            text = label,
            color = cs.onSurfaceVariant,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun RecentLifterRow(
    person: GymPerson,
    gymTopPart: String?,
    gymState: GymState,
    onReport: () -> Unit,
    onBlock: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val isMe = gymState.isMe(person.uid)
    val char = if (isMe) gymState.lifterChar else LifterChar.from(person.a)
    val kind = LiftKind.of(person.parts.firstOrNull() ?: gymTopPart)
    var menuExpanded by remember { mutableStateOf(false) }

    val timeStr = remember(person.t, isZh) { formatCheckinTime(person.t, isZh) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(cs.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            PixelLifterView(
                kind = kind,
                char = char,
                timeSec = 0.0,
                size = 34.dp,
                reduceMotion = true
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isMe) (if (isZh) "我" else "Me") else person.nick.ifBlank { if (isZh) "健身人" else "Lifter" },
                    color = cs.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                person.parts.take(2).forEach { part ->
                    Text(
                        text = DataVocab.partLabel(part, isZh),
                        color = cs.onPrimaryContainer,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(cs.primaryContainer)
                            .padding(horizontal = 7.dp, vertical = 1.dp)
                    )
                }
            }
            Text(
                text = timeStr,
                color = cs.onSurfaceVariant,
                fontSize = 12.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }

        if (!isMe) {
            Box {
                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text(if (isZh) "举报" else "Report") },
                        leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onReport()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isZh) "屏蔽此人" else "Block User", color = cs.error) },
                        leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null, tint = cs.error) },
                        onClick = {
                            menuExpanded = false
                            Haptics.warning(view)
                            onBlock()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingPhotoBadge(modifier: Modifier = Modifier) {
    val isZh = LocalIsChinese.current
    Text(
        text = if (isZh) "审核中" else "In Review",
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFFE67700))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

private fun formatCheckinTime(epochMs: Double, isChinese: Boolean): String {
    if (epochMs <= 0.0) return ""
    val zone = ZoneId.systemDefault()
    val zdt = Instant.ofEpochMilli(epochMs.toLong()).atZone(zone)
    val today = LocalDate.now(zone)
    val d = zdt.toLocalDate()
    val hhmm = zdt.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
    return when {
        d == today -> if (isChinese) "今天 $hhmm" else "Today $hhmm"
        d == today.minusDays(1) -> if (isChinese) "昨天 $hhmm" else "Yesterday $hhmm"
        else -> if (isChinese) {
            zdt.format(DateTimeFormatter.ofPattern("M月d日", Locale.SIMPLIFIED_CHINESE))
        } else {
            zdt.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH))
        }
    }
}
