package com.kaigreen.xtraining.ui.globe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.data.globe.ChinaCoord
import com.kaigreen.xtraining.data.globe.GlobeCities
import com.kaigreen.xtraining.data.globe.GymState
import com.kaigreen.xtraining.data.globe.LatLon
import com.kaigreen.xtraining.data.globe.NickFilter
import com.kaigreen.xtraining.data.globe.PreciseLocationResult
import com.kaigreen.xtraining.model.DataVocab
import com.kaigreen.xtraining.model.GymCandidate
import com.kaigreen.xtraining.model.GymInfo
import com.kaigreen.xtraining.model.GymRef
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.launch

/**
 * 健身房选择列表过滤与排序纯函数：
 * - 无搜索词且有定位：只显示 5 公里内的健身房，但已选中的那家始终保留；按距离近→远排序
 * - 输入搜索词时：不限距离，按名称/中英文城市过滤
 * - 无定位时：不过滤距离，按人气（本周/累计）排序
 */
object GymPickerLogic {
    const val NEARBY_RADIUS_METERS: Double = 5_000.0

    fun isSameGym(a: GymRef, b: GymRef?): Boolean {
        if (b == null) return false
        if (a.id.isNotBlank() && b.id.isNotBlank()) return a.id == b.id
        return a.name == b.name && a.city == b.city
    }

    fun filterAndSort(
        gyms: List<GymInfo>,
        location: LatLon?,
        query: String,
        selectedGym: GymRef?
    ): List<GymCandidate> {
        val q = query.trim().lowercase()
        val mapped = gyms.map { g ->
            val dist = location?.let { ChinaCoord.distanceMeters(it.lat, it.lon, g.lat, g.lon) }
            GymCandidate(
                ref = g.ref,
                totalCount = g.total,
                weekCount = g.week,
                cover = g.cover,
                distMeters = dist
            )
        }.filter { c ->
            if (q.isEmpty()) {
                if (location == null) {
                    true
                } else {
                    val withinRadius = (c.distMeters ?: Double.MAX_VALUE) <= NEARBY_RADIUS_METERS
                    withinRadius || isSameGym(c.ref, selectedGym)
                }
            } else {
                val cityEn = DataVocab.city(c.ref.city, false).lowercase()
                c.ref.name.lowercase().contains(q) ||
                    c.ref.city.lowercase().contains(q) ||
                    cityEn.contains(q)
            }
        }

        val sorted = if (location != null) {
            mapped.sortedWith(compareBy<GymCandidate> { it.distMeters ?: Double.MAX_VALUE }.thenByDescending { it.weekCount })
        } else {
            mapped.sortedWith(compareByDescending<GymCandidate> { it.weekCount }.thenByDescending { it.totalCount })
        }

        if (selectedGym != null &&
            sorted.none { isSameGym(it.ref, selectedGym) } &&
            (q.isEmpty() ||
                selectedGym.name.lowercase().contains(q) ||
                selectedGym.city.lowercase().contains(q) ||
                DataVocab.city(selectedGym.city, false).lowercase().contains(q))
        ) {
            val dist = location?.let { ChinaCoord.distanceMeters(it.lat, it.lon, selectedGym.lat, selectedGym.lon) }
            return listOf(GymCandidate(ref = selectedGym, totalCount = 0, weekCount = 0, distMeters = dist)) + sorted
        }
        return sorted
    }
}

/**
 * 记录面板「本次训练地点」卡（放在备注卡上方，对齐效果图 ② 与 iOS GymLocationCard）
 */
@Composable
fun GymLocationCard(
    gym: GymRef?,
    gymState: GymState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    val matchedInfo = remember(gym, gymState.world) {
        if (gym == null) null
        else gymState.world?.gyms?.firstOrNull {
            (gym.id.isNotBlank() && it.id == gym.id) || (it.name == gym.name && it.city == gym.city)
        }
    }

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 28.dp,
        padding = 16.dp,
        onClick = {
            Haptics.tap(view)
            onClick()
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "本次训练地点" else "Workout Location",
                color = cs.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (gym != null) {
                val showPublic = gymState.isPublic && gymState.ugcAgreed
                val badgeBg = if (showPublic) p.trendUp.copy(alpha = 0.16f) else cs.surfaceContainerHighest
                val badgeFg = if (showPublic) p.trendUp else cs.onSurfaceVariant
                Text(
                    text = if (showPublic) (if (isZh) "公开" else "Public") else (if (isZh) "仅自己" else "Only Me"),
                    color = badgeFg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeBg)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (gym == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.size(44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val dashColor = cs.outline
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = dashColor,
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isZh) "选择健身房" else "Select Gym",
                        color = cs.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (isZh) "在打卡地球上打卡，看看还有谁在这练" else "Check in on Gym Globe and see who else trains here",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            val cityDisp = matchedInfo?.let { GlobeCities.short(it, isZh) }
                ?: DataVocab.city(gym.city, isZh)
            val total = matchedInfo?.total ?: 0
            val subText = when {
                total > 0 && cityDisp.isNotBlank() ->
                    if (isZh) "$total 次打卡 · $cityDisp" else "$total check-ins · $cityDisp"
                total > 0 ->
                    if (isZh) "$total 次打卡" else "$total check-ins"
                cityDisp.isNotBlank() ->
                    if (isZh) "新健身房 · $cityDisp" else "New Gym · $cityDisp"
                else ->
                    if (isZh) "新健身房" else "New Gym"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GymAvatar(
                    url = matchedInfo?.cover,
                    seed = GymAvatarPalettes.seedFor(matchedInfo?.id?.ifBlank { null } ?: gym.id, gym.name),
                    size = 44.dp,
                    ring = true,
                    ringBackground = cs.surfaceContainer
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = gym.name,
                        color = cs.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subText,
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * 选健身房底部面板（对齐效果图 ③ 与需求第 2 节）：
 * - 不接任何第三方地图 SDK，使用服务器上已有的健身房 + 本机粗略定位算距离
 * - 首次打开时由调用方触发 ACCESS_COARSE_LOCATION 权限申请；拒绝也能按本周人数浏览与搜索
 * - 公开到打卡地球开关默认开；开启且未同意过社区规则时先弹社区规则弹窗
 * - 底部 Outlined 按钮支持「找不到？用当前位置新建」（无定位权限时引导申请权限）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GymPickerBottomSheet(
    selectedGym: GymRef?,
    gymState: GymState,
    onSelectGym: (GymRef?) -> Unit,
    onSetPublic: (Boolean) -> Unit,
    onAgreeGuidelines: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestFineLocationPermission: ((Boolean) -> Unit) -> Unit = {},
    onFetchFreshPreciseLocation: suspend () -> PreciseLocationResult = { PreciseLocationResult.NeedsFinePermission },
    onOpenAppSettings: () -> Unit = {},
    onShowToast: (String) -> Unit = {},
    onReverseGeocodeCity: suspend (Double, Double) -> String,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.padding(top = 48.dp)
    ) {
        GymPickerSheetContent(
            selectedGym = selectedGym,
            gymState = gymState,
            onSelectGym = onSelectGym,
            onSetPublic = onSetPublic,
            onAgreeGuidelines = onAgreeGuidelines,
            onRequestLocationPermission = onRequestLocationPermission,
            onRequestFineLocationPermission = onRequestFineLocationPermission,
            onFetchFreshPreciseLocation = onFetchFreshPreciseLocation,
            onOpenAppSettings = onOpenAppSettings,
            onShowToast = onShowToast,
            onReverseGeocodeCity = onReverseGeocodeCity,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun GymPickerSheetContent(
    selectedGym: GymRef?,
    gymState: GymState,
    onSelectGym: (GymRef?) -> Unit,
    onSetPublic: (Boolean) -> Unit,
    onAgreeGuidelines: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestFineLocationPermission: ((Boolean) -> Unit) -> Unit = {},
    onFetchFreshPreciseLocation: suspend () -> PreciseLocationResult = { PreciseLocationResult.NeedsFinePermission },
    onOpenAppSettings: () -> Unit = {},
    onShowToast: (String) -> Unit = {},
    onReverseGeocodeCity: suspend (Double, Double) -> String,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var pendingSelect by remember { mutableStateOf(selectedGym) }
    var showGuidelines by remember { mutableStateOf(false) }
    var afterAgreeAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingCreateLocation by remember { mutableStateOf<LatLon?>(null) }
    var locatingPrecise by remember { mutableStateOf(false) }
    var showNeedFineLocationDialog by remember { mutableStateOf(false) }

    val candidates = remember(gymState.world, gymState.location, query, selectedGym) {
        GymPickerLogic.filterAndSort(
            gyms = gymState.world?.gyms.orEmpty(),
            location = gymState.location,
            query = query,
            selectedGym = selectedGym
        )
    }

    fun confirmPick(ref: GymRef) {
        if (gymState.isPublic && !gymState.ugcAgreed) {
            afterAgreeAction = {
                onSelectGym(ref)
                onDismiss()
            }
            showGuidelines = true
        } else {
            onSelectGym(ref)
            onDismiss()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.9f)
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 顶栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "选择健身房" else "Select Gym",
                color = cs.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedGym != null) {
                    TextButton(onClick = {
                        Haptics.tap(view)
                        onSelectGym(null)
                        onDismiss()
                    }) {
                        Text(if (isZh) "移除" else "Clear", color = cs.onSurfaceVariant)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(if (isZh) "关闭" else "Close")
                }
            }
        }

        // Pixel 搜索框
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(CircleShape)
                .background(cs.surfaceContainerHighest)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = if (isZh) "搜索健身房名称或城市" else "Search gym name or city",
                        color = cs.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 15.sp,
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = cs.onSurface, fontSize = 15.sp),
                    cursorBrush = SolidColor(cs.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { query = "" }
                )
            }
        }

        // 「公开到打卡地球」开关卡
        GlassCard(cornerRadius = 22.dp, padding = 14.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = if (isZh) "公开到打卡地球" else "Public on Gym Globe",
                        color = cs.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (isZh) "完成训练后在打卡地球上点亮这家健身房" else "Show your check-in at this gym on Gym Globe",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = gymState.isPublic,
                    onCheckedChange = { checked ->
                        Haptics.tap(view)
                        if (checked && !gymState.ugcAgreed) {
                            afterAgreeAction = { onSetPublic(true) }
                            showGuidelines = true
                        } else {
                            onSetPublic(checked)
                        }
                    }
                )
            }
        }

        // 列表分组标题
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    query.isNotBlank() -> if (isZh) "搜索结果" else "Search Results"
                    gymState.location != null -> if (isZh) "附近" else "Nearby"
                    else -> if (isZh) "已有健身房" else "Gyms"
                },
                color = cs.onSurfaceVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (gymState.location == null && !gymState.locPermissionGranted) {
                Text(
                    text = if (isZh) "未授权定位 · 按人气排序" else "No location · Sorted by activity",
                    color = cs.onSurfaceVariant.copy(alpha = 0.75f),
                    fontSize = 12.sp
                )
            }
        }

        // 健身房列表
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (candidates.isEmpty()) {
                GlassCard(
                    cornerRadius = 24.dp,
                    padding = 24.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = if (query.isNotBlank()) {
                                if (isZh) "没有找到匹配的健身房" else "No matching gyms found"
                            } else {
                                if (isZh) "附近还没有健身房，可以点下方新建" else "No gyms yet. Create one below"
                            },
                            color = cs.onSurfaceVariant,
                            fontSize = 14.sp
                        )
                    }
                }
            } else {
                GlassCard(cornerRadius = 24.dp, padding = 10.dp, modifier = Modifier.fillMaxSize()) {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(candidates, key = { _, c -> c.key }) { idx, item ->
                            if (idx > 0) GlassDivider(modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp))
                            val isSelected = pendingSelect != null &&
                                ((item.ref.id.isNotBlank() && pendingSelect?.id == item.ref.id) ||
                                    (pendingSelect?.name == item.ref.name && pendingSelect?.city == item.ref.city))

                            val subtitle = buildGymCandidateSubtitle(item, isZh)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        Haptics.tap(view)
                                        pendingSelect = item.ref
                                        confirmPick(item.ref)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                GymAvatar(
                                    url = item.cover,
                                    seed = GymAvatarPalettes.seedFor(item.ref.id, item.ref.name),
                                    size = 44.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.ref.name,
                                        color = cs.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = subtitle,
                                        color = cs.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                                Icon(
                                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (isSelected) cs.primary else cs.outline,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 底部 Outlined 按钮：只在点「在当前位置新建」时才申请精确定位并重新取 <= 100m 坐标
        fun beginPreciseCreate() {
            if (locatingPrecise) return
            scope.launch {
                locatingPrecise = true
                when (val res = onFetchFreshPreciseLocation()) {
                    is PreciseLocationResult.Success -> {
                        pendingCreateLocation = res.location
                    }
                    PreciseLocationResult.NeedsFinePermission -> {
                        showNeedFineLocationDialog = true
                    }
                    PreciseLocationResult.InaccurateOrTimeout -> {
                        onShowToast(
                            if (isZh) "定位不够准，到室外或窗边再试"
                            else "Location isn't accurate enough. Try outdoors or near a window."
                        )
                    }
                }
                locatingPrecise = false
            }
        }

        PixelOutlinedButton(
            text = if (locatingPrecise) {
                if (isZh) "正在获取精确位置..." else "Getting precise location..."
            } else {
                if (isZh) "找不到？在当前位置新建" else "Can't find it? Add at current location"
            },
            icon = if (locatingPrecise) Icons.Rounded.MyLocation else Icons.Rounded.Add,
            onClick = {
                if (locatingPrecise) return@PixelOutlinedButton
                Haptics.tap(view)
                if (gymState.fineLocPermissionGranted) {
                    beginPreciseCreate()
                } else {
                    onRequestFineLocationPermission { grantedFine ->
                        if (grantedFine) {
                            beginPreciseCreate()
                        } else {
                            showNeedFineLocationDialog = true
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = if (isZh) "位置用来找附近的健身房；新建时会把健身房的位置传到地球"
            else "Location is used to find nearby gyms; creating a gym sends its location to Gym Globe",
            color = cs.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }

    if (showNeedFineLocationDialog) {
        AlertDialog(
            onDismissRequest = { showNeedFineLocationDialog = false },
            title = { Text(if (isZh) "新建需要精确位置" else "Precise Location Required") },
            text = {
                Text(
                    if (isZh) "新建健身房需要精确位置权限，才能把坐标准确标到打卡地球上。仍可直接选择列表中已有的健身房。"
                    else "Precise location is needed to place a new gym accurately on Gym Globe. You can still pick existing gyms from the list."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showNeedFineLocationDialog = false
                    onOpenAppSettings()
                }) {
                    Text(if (isZh) "去设置" else "Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNeedFineLocationDialog = false }) {
                    Text(if (isZh) "取消" else "Cancel")
                }
            }
        )
    }

    if (showGuidelines) {
        CommunityGuidelinesBottomSheet(
            onAgree = {
                onAgreeGuidelines()
                showGuidelines = false
                afterAgreeAction?.invoke()
                afterAgreeAction = null
            },
            onDismiss = {
                showGuidelines = false
                afterAgreeAction = null
            }
        )
    }

    pendingCreateLocation?.let { loc ->
        CreateGymAtLocationDialog(
            lat = loc.lat,
            lon = loc.lon,
            initialName = query.trim(),
            onReverseGeocodeCity = onReverseGeocodeCity,
            onDismiss = { pendingCreateLocation = null },
            onCreate = { name, city ->
                pendingCreateLocation = null
                val ref = GymRef(
                    id = "",
                    name = name,
                    city = city,
                    lat = loc.lat,
                    lon = loc.lon
                )
                confirmPick(ref)
            }
        )
    }
}

private fun buildGymCandidateSubtitle(item: GymCandidate, isChinese: Boolean): String {
    val parts = mutableListOf<String>()
    item.distMeters?.let { d -> parts.add(ChinaCoord.fmtDist(d)) }
    if (item.weekCount > 0) {
        parts.add(if (isChinese) "本周 ${item.weekCount} 人" else "${item.weekCount} this week")
    } else if (item.totalCount == 0) {
        parts.add(if (isChinese) "新健身房" else "New Gym")
    } else {
        parts.add(if (isChinese) "累计 ${item.totalCount} 次" else "${item.totalCount} total")
    }
    if (item.distMeters == null && item.ref.city.isNotBlank()) {
        parts.add(0, DataVocab.city(item.ref.city, isChinese))
    }
    return parts.joinToString(" · ")
}

@Composable
private fun CreateGymAtLocationDialog(
    lat: Double,
    lon: Double,
    initialName: String,
    onReverseGeocodeCity: suspend (Double, Double) -> String,
    onDismiss: () -> Unit,
    onCreate: (name: String, city: String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current

    var name by remember { mutableStateOf(initialName.take(40)) }
    var city by remember { mutableStateOf("") }
    var geocoding by remember { mutableStateOf(true) }

    LaunchedEffect(lat, lon) {
        geocoding = true
        val resolved = onReverseGeocodeCity(lat, lon)
        if (city.isBlank() && resolved.isNotBlank()) {
            city = resolved
        }
        geocoding = false
    }

    val trimmed = name.trim()
    val badName = trimmed.isNotEmpty() && !NickFilter.isValidGymName(trimmed)
    val canSave = trimmed.isNotEmpty() && !badName

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isZh) "新建健身房" else "Add New Gym") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isZh) "使用当前位置创建新健身房，完成训练后会自动同步到打卡地球。"
                    else "Create a gym at your current location. It syncs to Gym Globe when you finish your workout.",
                    color = cs.onSurfaceVariant,
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    singleLine = true,
                    isError = badName,
                    label = { Text(if (isZh) "健身房名称（必填）" else "Gym Name (Required)") },
                    placeholder = { Text(if (isZh) "例如：乐刻健身（朝阳大悦城店）" else "e.g. Gold's Gym Downtown") },
                    supportingText = if (badName) {
                        { Text(if (isZh) "名称不能包含联系方式、链接或敏感词" else "Name cannot contain links, phone numbers, or inappropriate words") }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it.take(24) },
                    singleLine = true,
                    label = {
                        Text(
                            if (geocoding) (if (isZh) "城市（识别中...）" else "City (detecting...)")
                            else (if (isZh) "城市" else "City")
                        )
                    },
                    placeholder = { Text(if (isZh) "例如：北京" else "e.g. Beijing") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    Haptics.success(view)
                    onCreate(trimmed, city.trim())
                }
            ) {
                Text(if (isZh) "创建并选择" else "Add & Select")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isZh) "取消" else "Cancel")
            }
        }
    )
}
