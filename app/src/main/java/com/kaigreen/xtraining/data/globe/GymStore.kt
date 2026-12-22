package com.kaigreen.xtraining.data.globe

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.kaigreen.xtraining.model.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.max

/** 新建 / 纠正健身房时的精确定位校验策略 */
object PreciseLocationPolicy {
    const val MAX_ACCURACY_METERS: Float = 100f
    const val TIMEOUT_MS: Long = 15_000L

    fun isAcceptableAccuracy(accuracyMeters: Float, hasAccuracy: Boolean = true): Boolean =
        hasAccuracy && accuracyMeters > 0f && accuracyMeters <= MAX_ACCURACY_METERS

    fun canCreateOrFix(hasFinePermission: Boolean): Boolean = hasFinePermission
}

sealed interface PreciseLocationResult {
    data class Success(val location: LatLon, val accuracyMeters: Float) : PreciseLocationResult
    data object NeedsFinePermission : PreciseLocationResult
    data object InaccurateOrTimeout : PreciseLocationResult
}

data class GymState(
    val world: GymWorld? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val location: LatLon? = null,
    val locPermissionGranted: Boolean = false,
    val fineLocPermissionGranted: Boolean = false,
    val locDenied: Boolean = false,
    val isPublic: Boolean = true,
    val shareLevel: Int = 1, // 1=部位, 2=动作, 3=动作与重量
    val ugcAgreed: Boolean = false,
    val lastGym: GymRef? = null,
    val lifterChar: LifterChar = LifterChar.BOY,
    val uid: String = "",
    val pid: String = "",
    val blockedUids: Set<String> = emptySet(),
    val blockedNames: Map<String, String> = emptyMap(),
    val myUploads: Map<String, List<ByteArray>> = emptyMap(),
    val seenCount: Int = 0,
    val keyAuthError: String? = null
) {
    val myGymWeek: Int
        get() {
            val g = lastGym ?: return 0
            val w = world ?: return 0
            return w.gyms.firstOrNull { it.id == g.id }?.checkins ?: 0
        }

    val hasNew: Boolean
        get() = myGymWeek > seenCount && seenCount > 0

    fun isMe(targetId: String): Boolean {
        if (targetId.isBlank()) return false
        if (targetId == uid) return true
        return pid.isNotBlank() && targetId == pid
    }

    fun isBlocked(targetUid: String): Boolean {
        if (targetUid.isBlank() || isMe(targetUid)) return false
        return targetUid in blockedUids
    }

    fun gym(id: String): GymInfo? = world?.gyms?.firstOrNull { it.id == id }

    fun distanceTo(lat: Double, lon: Double): Double? {
        val loc = location ?: return null
        return ChinaCoord.distanceMeters(loc.lat, loc.lon, lat, lon)
    }

    /** 打开记录面板时：人在上次那家 1.5 公里内自动填上 */
    fun suggestion(): GymRef? {
        val g = lastGym ?: return null
        val d = distanceTo(g.lat, g.lon) ?: return null
        return if (d < 1500.0) g else null
    }
}

/**
 * 打卡地球状态仓库（对齐 iOS GymStore）：
 * - 管理缓存的 GymWorld（5 分钟节流）、本机 uid/pid/设备密钥、离线打卡队列、今日训练公开同步、
 *   系统 LocationManager 粗略定位（无 GMS / 无第三方地图 SDK）、屏蔽列表与照片审核占位
 */
class GymStore(
    private val context: Context,
    private val scope: CoroutineScope,
    private val nicknameProvider: () -> String,
    private val customPartMapProvider: () -> Map<String, String>,
    private val isLbForProvider: (String) -> Boolean
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
    private val keyStore = DeviceKeyStore(AndroidKeystoreDeviceKeyStorage(appContext))

    private var lastRefreshMs: Long = 0L
    private var flushing = false

    val api: GymApi = GymApi(
        keyProvider = { keyStore.current() },
        onPidReceived = { newPid -> updatePid(newPid) },
        onBadKeyError = { reportBadKeyError() }
    )

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<GymState> = _state.asStateFlow()

    private fun loadInitialState(): GymState {
        val uid = prefs.getString(KEY_UID, null)?.takeIf { it.isNotBlank() } ?: run {
            val fresh = UUID.randomUUID().toString().lowercase(Locale.US)
            prefs.edit().putString(KEY_UID, fresh).apply()
            fresh
        }
        // 确保设备密钥首次初始化
        keyStore.current()

        val pid = prefs.getString(KEY_PID, "") ?: ""
        val cachedWorld = prefs.getString(KEY_WORLD, null)?.let { raw ->
            runCatching { json.decodeFromString(GymWorld.serializer(), raw) }.getOrNull()
        }
        val lastGym = prefs.getString(KEY_LAST_GYM, null)?.let { raw ->
            runCatching { json.decodeFromString(GymRef.serializer(), raw) }.getOrNull()
        }
        val blockedUids = prefs.getStringSet(KEY_BLOCKED_UIDS, emptySet())?.toSet() ?: emptySet()
        val blockedNames = prefs.getString(KEY_BLOCKED_NAMES, null)?.let { raw ->
            runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull()
        } ?: emptyMap()

        return GymState(
            world = cachedWorld,
            locPermissionGranted = hasCoarseLocationPermission(),
            fineLocPermissionGranted = hasFineLocationPermission(),
            isPublic = prefs.getBoolean(KEY_IS_PUBLIC, true),
            shareLevel = prefs.getInt(KEY_SHARE_LEVEL, 1).coerceIn(1, 3),
            ugcAgreed = prefs.getBoolean(KEY_UGC_AGREED, false),
            lastGym = lastGym,
            lifterChar = LifterChar.from(prefs.getString(KEY_LIFTER_CHAR, null)),
            uid = uid,
            pid = pid,
            blockedUids = blockedUids,
            blockedNames = blockedNames,
            seenCount = prefs.getInt(KEY_SEEN_COUNT, 0)
        )
    }

    fun hasCoarseLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED || hasFineLocationPermission()

    fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun updatePid(newPid: String) {
        val clean = newPid.trim()
        if (clean.isEmpty() || _state.value.pid == clean) return
        prefs.edit().putString(KEY_PID, clean).apply()
        _state.update { it.copy(pid = clean) }
    }

    private fun reportBadKeyError() {
        val isZh = Locale.getDefault().language.startsWith("zh")
        val msg = if (isZh) "设备校验失败，请到 设置 → 联系我们"
        else "Device verification failed. Please go to Settings → Contact Us."
        _state.update { it.copy(keyAuthError = msg) }
    }

    fun clearBadKeyError() {
        _state.update { it.copy(keyAuthError = null) }
    }

    fun markGlobeSeen() {
        val next = max(1, _state.value.myGymWeek)
        prefs.edit().putInt(KEY_SEEN_COUNT, next).apply()
        _state.update { it.copy(seenCount = next) }
    }

    fun agreeCommunityGuidelines() {
        prefs.edit().putBoolean(KEY_UGC_AGREED, true).apply()
        _state.update { it.copy(ugcAgreed = true) }
    }

    fun setPublic(on: Boolean) {
        prefs.edit().putBoolean(KEY_IS_PUBLIC, on).apply()
        _state.update { it.copy(isPublic = on) }
        reshareToday()
    }

    fun setShareLevel(level: Int) {
        val clamped = level.coerceIn(1, 3)
        prefs.edit().putInt(KEY_SHARE_LEVEL, clamped).apply()
        _state.update { it.copy(shareLevel = clamped) }
        reshareToday()
    }

    /** 统一档位设置：0=不公开，1=只公开部位，2=公开动作，3=公开动作和重量 */
    fun setShareOption(option: Int) {
        if (option == 0) {
            setPublic(false)
        } else {
            val clamped = option.coerceIn(1, 3)
            prefs.edit()
                .putBoolean(KEY_IS_PUBLIC, true)
                .putInt(KEY_SHARE_LEVEL, clamped)
                .apply()
            _state.update { it.copy(isPublic = true, shareLevel = clamped) }
            reshareToday()
        }
    }

    fun setLastGym(gym: GymRef) {
        prefs.edit().putString(KEY_LAST_GYM, json.encodeToString(gym)).apply()
        _state.update { it.copy(lastGym = gym) }
    }

    fun setChar(char: LifterChar) {
        prefs.edit()
            .putString(KEY_LIFTER_CHAR, char.rawValue)
            .putString(KEY_CHAR_PENDING, char.rawValue)
            .apply()
        _state.update { it.copy(lifterChar = char) }
        scope.launch {
            if (api.setChar(_state.value.uid, char.rawValue)) {
                prefs.edit().remove(KEY_CHAR_PENDING).apply()
                refresh(force = true)
            }
        }
    }

    // ---- 定位（仅系统 LocationManager + ACCESS_COARSE_LOCATION，无 GMS，仅本地 GCJ-02 换算） ----

    fun onLocationPermissionResult(granted: Boolean) {
        val fine = hasFineLocationPermission()
        val coarse = granted || hasCoarseLocationPermission()
        _state.update {
            it.copy(
                locPermissionGranted = coarse,
                fineLocPermissionGranted = fine,
                locDenied = !coarse
            )
        }
        if (coarse) {
            locateOnce()
        }
    }

    fun refreshLocationPermissionFlags() {
        val fine = hasFineLocationPermission()
        val coarse = hasCoarseLocationPermission()
        _state.update {
            it.copy(
                locPermissionGranted = coarse,
                fineLocPermissionGranted = fine,
                locDenied = if (coarse) false else it.locDenied
            )
        }
    }

    fun locateOnce() {
        val fine = hasFineLocationPermission()
        val granted = hasCoarseLocationPermission()
        _state.update { it.copy(locPermissionGranted = granted, fineLocPermissionGranted = fine) }
        if (!granted) return
        scope.launch {
            val raw = fetchCoarseLocation()
            if (raw != null) {
                val mapped = ChinaCoord.toMap(raw.latitude, raw.longitude)
                _state.update { it.copy(location = mapped, locDenied = false) }
            }
        }
    }

    /**
     * 专用于新建 / 纠正健身房：必须拥有 ACCESS_FINE_LOCATION，重新采样（不用缓存），
     * 最多等待 15 秒，只接受精度 <= 100 米的定位结果；返回已转为火星坐标（GCJ-02）的坐标（仅转一次）。
     */
    @Suppress("MissingPermission")
    suspend fun fetchFreshPreciseLocation(timeoutMs: Long = PreciseLocationPolicy.TIMEOUT_MS): PreciseLocationResult {
        refreshLocationPermissionFlags()
        if (!PreciseLocationPolicy.canCreateOrFix(hasFineLocationPermission())) {
            return PreciseLocationResult.NeedsFinePermission
        }
        val raw = withContext(Dispatchers.Main) {
            val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return@withContext null
            val providers = buildList {
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lm.allProviders.contains(LocationManager.FUSED_PROVIDER)) {
                    add(LocationManager.FUSED_PROVIDER)
                }
                if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
            }
            if (providers.isEmpty()) return@withContext null

            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val listeners = mutableListOf<LocationListener>()
                    fun cleanup() {
                        listeners.forEach { l -> runCatching { lm.removeUpdates(l) } }
                        listeners.clear()
                    }
                    cont.invokeOnCancellation { cleanup() }

                    var registeredAny = false
                    for (provider in providers) {
                        val listener = object : LocationListener {
                            override fun onLocationChanged(location: Location) {
                                if (PreciseLocationPolicy.isAcceptableAccuracy(location.accuracy, location.hasAccuracy())) {
                                    cleanup()
                                    if (cont.isActive) cont.resume(location)
                                }
                            }
                            @Deprecated("Deprecated in API 29")
                            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                            override fun onProviderEnabled(provider: String) = Unit
                            override fun onProviderDisabled(provider: String) = Unit
                        }
                        val ok = runCatching {
                            lm.requestLocationUpdates(provider, 500L, 0f, listener, Looper.getMainLooper())
                            true
                        }.getOrDefault(false)
                        if (ok) {
                            listeners.add(listener)
                            registeredAny = true
                        }
                    }
                    if (!registeredAny && cont.isActive) {
                        cont.resume(null)
                    }
                }
            }
        } ?: return PreciseLocationResult.InaccurateOrTimeout

        if (!PreciseLocationPolicy.isAcceptableAccuracy(raw.accuracy, raw.hasAccuracy())) {
            return PreciseLocationResult.InaccurateOrTimeout
        }
        val mapped = ChinaCoord.toMap(raw.latitude, raw.longitude)
        _state.update { it.copy(location = mapped, locDenied = false, fineLocPermissionGranted = true, locPermissionGranted = true) }
        return PreciseLocationResult.Success(mapped, raw.accuracy)
    }

    @Suppress("MissingPermission")
    private suspend fun fetchCoarseLocation(): Location? = withContext(Dispatchers.Main) {
        if (!hasCoarseLocationPermission()) return@withContext null
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return@withContext null

        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lm.allProviders.contains(LocationManager.FUSED_PROVIDER)) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
            if (lm.isProviderEnabled(LocationManager.PASSIVE_PROVIDER)) add(LocationManager.PASSIVE_PROVIDER)
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
        }

        // 1. 先尝试最近 30 分钟内的缓存粗略位置（极速响应，零耗电）
        val bestCached = providers.mapNotNull { p ->
            runCatching { lm.getLastKnownLocation(p) }.getOrNull()
        }.maxByOrNull { it.time }
        if (bestCached != null && System.currentTimeMillis() - bestCached.time < 30 * 60_000L) {
            return@withContext bestCached
        }

        val activeProvider = providers.firstOrNull { p ->
            runCatching { lm.isProviderEnabled(p) }.getOrDefault(false)
        } ?: return@withContext bestCached

        // 2. 拉取单次粗略位置（超时 5 秒降级到 bestCached）
        val fresh = withTimeoutOrNull(5000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    runCatching {
                        lm.getCurrentLocation(activeProvider, signal, appContext.mainExecutor) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            runCatching { lm.removeUpdates(this) }
                            if (cont.isActive) cont.resume(location)
                        }
                        @Deprecated("Deprecated in API 29")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                        override fun onProviderEnabled(provider: String) = Unit
                        override fun onProviderDisabled(provider: String) = Unit
                    }
                    cont.invokeOnCancellation { runCatching { lm.removeUpdates(listener) } }
                    runCatching {
                        @Suppress("DEPRECATION")
                        lm.requestSingleUpdate(activeProvider, listener, Looper.getMainLooper())
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }
        fresh ?: bestCached
    }

    /** 反向地理编码获取城市名（失败返回空串，由用户手填） */
    suspend fun reverseGeocodeCity(lat: Double, lon: Double): String = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext ""
        runCatching {
            val geocoder = Geocoder(appContext, Locale.getDefault())
            @Suppress("DEPRECATION")
            val list = geocoder.getFromLocation(lat, lon, 1)
            val addr = list?.firstOrNull()
            (addr?.locality ?: addr?.adminArea ?: "").trim()
        }.getOrDefault("")
    }

    // ---- 刷新地球世界 + 队列补传 ----

    fun refreshAsync(force: Boolean = false) {
        scope.launch { refresh(force) }
    }

    suspend fun refresh(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && lastRefreshMs > 0L && now - lastRefreshMs < REFRESH_THROTTLE_MS) return
        if (_state.value.loading) return

        _state.update { it.copy(loading = true) }
        try {
            val fetched = api.fetchWorld()
            if (fetched != null) {
                lastRefreshMs = System.currentTimeMillis()
                val (newWorld, rawJson) = fetched
                prefs.edit().putString(KEY_WORLD, rawJson).apply()
                _state.update { st ->
                    val same = st.world?.hasSameContent(newWorld) == true
                    val updatedWorld = if (same) st.world else newWorld
                    val nextSeen = if (st.seenCount == 0) max(1, newWorld.gyms.firstOrNull { it.id == st.lastGym?.id }?.checkins ?: 0) else st.seenCount
                    if (st.seenCount == 0) prefs.edit().putInt(KEY_SEEN_COUNT, nextSeen).apply()
                    st.copy(world = updatedWorld, failed = false, seenCount = nextSeen)
                }
            } else {
                _state.update { it.copy(failed = true) }
            }

            flushQueue()

            val pendingChar = prefs.getString(KEY_CHAR_PENDING, null)
            if (!pendingChar.isNullOrBlank() && api.setChar(_state.value.uid, pendingChar)) {
                prefs.edit().remove(KEY_CHAR_PENDING).apply()
            }
            if (_state.value.pid.isBlank() && _state.value.keyAuthError == null) {
                api.setChar(_state.value.uid, _state.value.lifterChar.rawValue)
            }
        } finally {
            _state.update { it.copy(loading = false) }
        }
    }

    // ---- 新建健身房 / 打卡 / 队列补传 / 今日公开 ----

    private fun safeNick(): String {
        val raw = nicknameProvider().trim()
        if (raw.isNotEmpty() && NickFilter.isValidNickname(raw)) return raw
        val isZh = Locale.getDefault().language.startsWith("zh")
        return if (isZh) "健身人" else "Lifter"
    }

    suspend fun ensureGymId(ref: GymRef): GymRef? {
        if (ref.id.isNotBlank()) return ref
        if (!NickFilter.isValidGymName(ref.name)) return null
        val id = api.createGym(ref, by = safeNick(), uid = _state.value.uid) ?: return null
        return ref.copy(id = id)
    }

    /** 保存训练时调用：记住 lastGym；公开 + 已同意社区规则 + 今天才入队打卡 */
    fun checkin(workoutId: String, gym: GymRef, parts: List<String>, date: String) {
        setLastGym(gym)
        val st = _state.value
        val curQueue = readQueue()
        val sentSet = readSentKeys().toSet()
        val nextQueue = CheckinQueueLogic.enqueueIfEligible(
            queue = curQueue,
            sentKeys = sentSet,
            workoutId = workoutId,
            gym = gym,
            parts = parts,
            date = date,
            today = Day.today,
            isPublic = st.isPublic,
            ugcAgreed = st.ugcAgreed
        )
        if (nextQueue != curQueue) {
            writeQueue(nextQueue)
            scope.launch { flushQueue() }
        }
    }

    fun shareToday(workout: Workout) {
        if (workout.date != Day.today || workout.gym == null) return
        prefs.edit().putString(KEY_TODAY_WORKOUT, json.encodeToString(workout)).apply()
        reshareToday()
    }

    fun reshareToday() {
        val st = _state.value
        if (!st.ugcAgreed) return
        val raw = prefs.getString(KEY_TODAY_WORKOUT, null) ?: return
        val w = runCatching { json.decodeFromString(Workout.serializer(), raw) }.getOrNull() ?: return
        if (w.date != Day.today) return
        val g = w.gym ?: return
        val level = if (st.isPublic) st.shareLevel else 1
        val isZh = Locale.getDefault().language.startsWith("zh")
        val ex = TodayShareLogic.todayEx(
            workout = w,
            level = level,
            customPartMap = customPartMapProvider(),
            isLbFor = isLbForProvider,
            isChinese = isZh
        )
        val gymId = g.id.ifBlank {
            if (st.lastGym?.name == g.name) st.lastGym.id else ""
        }
        scope.launch {
            api.shareToday(uid = st.uid, gymId = gymId, level = level, ex = ex)
        }
    }

    suspend fun flushQueue() {
        if (flushing) return
        flushing = true
        try {
            val today = Day.today
            var q = CheckinQueueLogic.pruneStale(readQueue(), today)
            writeQueue(q)
            if (q.isEmpty()) return

            var sentList = readSentKeys()
            var anySuccess = false
            for (item in q.toList()) {
                val ref = GymRef(
                    id = item.gymId,
                    name = item.gymName,
                    city = item.gymCity,
                    lat = item.lat,
                    lon = item.lon
                )
                val resolved = ensureGymId(ref) ?: return
                if (_state.value.lastGym?.name == resolved.name && _state.value.lastGym?.id.isNullOrBlank()) {
                    setLastGym(resolved)
                }
                val ok = api.checkin(
                    gymId = resolved.id,
                    uid = _state.value.uid,
                    nick = safeNick(),
                    parts = item.parts,
                    charRaw = _state.value.lifterChar.rawValue
                )
                if (!ok) return
                q = q.filterNot { it == item }
                writeQueue(q)
                sentList = CheckinQueueLogic.appendSentKey(sentList, item.key)
                writeSentKeys(sentList)
                anySuccess = true
            }
            if (anySuccess) {
                reshareToday()
                val fetched = api.fetchWorld()
                if (fetched != null) {
                    lastRefreshMs = System.currentTimeMillis()
                    prefs.edit().putString(KEY_WORLD, fetched.second).apply()
                    _state.update { it.copy(world = fetched.first, failed = false) }
                }
            }
        } finally {
            flushing = false
        }
    }

    // ---- 照片上传、位置纠正、屏蔽、举报、删除地球数据 ----

    suspend fun uploadGymPhoto(gymId: String, jpegBytes: ByteArray): Boolean {
        val ok = api.uploadPhoto(gymId = gymId, uid = _state.value.uid, jpegBytes = jpegBytes)
        if (ok) {
            _state.update { st ->
                val cur = st.myUploads[gymId].orEmpty()
                st.copy(myUploads = st.myUploads + (gymId to (cur + jpegBytes)))
            }
            refresh(force = true)
        }
        return ok
    }

    suspend fun fixGymLocation(gymId: String, lat: Double, lon: Double, fallbackCity: String): Boolean {
        val city = reverseGeocodeCity(lat, lon).ifBlank { fallbackCity }
        val ok = api.fixGym(gymId = gymId, uid = _state.value.uid, lat = lat, lon = lon, city = city)
        if (ok) refresh(force = true)
        return ok
    }

    suspend fun reportTarget(target: UgcReportTarget, reason: ReportReason): Boolean =
        api.report(
            uid = _state.value.uid,
            targetType = target.targetType,
            targetId = target.targetId,
            reason = reason.apiValue
        )

    fun blockUser(targetUid: String, nick: String) {
        if (targetUid.isBlank() || _state.value.isMe(targetUid)) return
        val nextUids = _state.value.blockedUids + targetUid
        val nextNames = _state.value.blockedNames.toMutableMap().apply {
            val clean = nick.trim()
            if (clean.isNotEmpty()) put(targetUid, clean)
        }
        prefs.edit()
            .putStringSet(KEY_BLOCKED_UIDS, nextUids)
            .putString(KEY_BLOCKED_NAMES, json.encodeToString(nextNames))
            .apply()
        _state.update { it.copy(blockedUids = nextUids, blockedNames = nextNames) }
        scope.launch {
            api.report(uid = _state.value.uid, targetType = "user", targetId = targetUid, reason = "block")
        }
    }

    fun unblockUser(targetUid: String) {
        val nextUids = _state.value.blockedUids - targetUid
        val nextNames = _state.value.blockedNames - targetUid
        prefs.edit()
            .putStringSet(KEY_BLOCKED_UIDS, nextUids)
            .putString(KEY_BLOCKED_NAMES, json.encodeToString(nextNames))
            .apply()
        _state.update { it.copy(blockedUids = nextUids, blockedNames = nextNames) }
    }

    /** 删除服务器上的全部地球数据：成功后换新 uid、清空 pid、重新生成设备密钥 */
    suspend fun deleteMyGlobeData(): Boolean {
        val ok = api.deleteMe(_state.value.uid)
        if (!ok) return false
        keyStore.regenerate()
        val newUid = UUID.randomUUID().toString().lowercase(Locale.US)
        prefs.edit()
            .putString(KEY_UID, newUid)
            .remove(KEY_PID)
            .putBoolean(KEY_UGC_AGREED, false)
            .remove(KEY_QUEUE)
            .remove(KEY_SENT)
            .remove(KEY_TODAY_WORKOUT)
            .remove(KEY_CHAR_PENDING)
            .apply()
        _state.update {
            it.copy(
                uid = newUid,
                pid = "",
                ugcAgreed = false,
                myUploads = emptyMap(),
                keyAuthError = null
            )
        }
        refresh(force = true)
        return true
    }

    // ---- 队列与已发送持久化 ----

    private fun readQueue(): List<PendingCheckinItem> {
        val raw = prefs.getString(KEY_QUEUE, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<PendingCheckinItem>>(raw) }.getOrDefault(emptyList())
    }

    private fun writeQueue(items: List<PendingCheckinItem>) {
        prefs.edit().putString(KEY_QUEUE, json.encodeToString(items)).apply()
    }

    private fun readSentKeys(): List<String> {
        val raw = prefs.getString(KEY_SENT, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    private fun writeSentKeys(keys: List<String>) {
        prefs.edit().putString(KEY_SENT, json.encodeToString(keys)).apply()
    }

    companion object {
        const val REFRESH_THROTTLE_MS = 300_000L // 5 分钟
        private const val PREF_NAME = "xt_gym_store"
        private const val KEY_UID = "xt.uid"
        private const val KEY_PID = "xt.pid"
        private const val KEY_WORLD = "xt.gymWorld"
        private const val KEY_IS_PUBLIC = "xt.gymPublic"
        private const val KEY_SHARE_LEVEL = "xt.shareLevel"
        private const val KEY_UGC_AGREED = "xt.ugcAgreed"
        private const val KEY_LAST_GYM = "xt.lastGym"
        private const val KEY_LIFTER_CHAR = "xt.lifter"
        private const val KEY_CHAR_PENDING = "xt.charPending"
        private const val KEY_SEEN_COUNT = "xt.gymSeen"
        private const val KEY_QUEUE = "xt.gymQueue"
        private const val KEY_SENT = "xt.gymSent"
        private const val KEY_TODAY_WORKOUT = "xt.todayWorkout"
        private const val KEY_BLOCKED_UIDS = "xt.blockedUIDs"
        private const val KEY_BLOCKED_NAMES = "xt.blockedNames"

        /** 按 EXIF 方向（1–8）转正 Bitmap */
        fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_NORMAL, ExifInterface.ORIENTATION_UNDEFINED -> return bitmap
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                else -> return bitmap
            }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            return rotated
        }

        /** 压缩健身房照片：长边 <= 1280px，JPEG 质量 80（重新编码，不保留任何 EXIF / GPS 位置信息） */
        fun compressBitmapToJpeg(bitmap: Bitmap, maxEdge: Int = 1280, quality: Int = 80): ByteArray {
            val w = bitmap.width
            val h = bitmap.height
            val longest = max(w, h)
            val scaled = if (longest > maxEdge && longest > 0) {
                val scale = maxEdge.toFloat() / longest.toFloat()
                Bitmap.createScaledBitmap(bitmap, (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), true)
            } else bitmap
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (scaled !== bitmap) scaled.recycle()
            return out.toByteArray()
        }

        /** 读取本地照片文件（含 EXIF 方向转正，输出不含 GPS 等 EXIF 位置信息的 JPEG） */
        fun compressFileToJpeg(file: File, maxEdge: Int = 1280, quality: Int = 80): ByteArray? =
            runCatching {
                val orientation = runCatching {
                    ExifInterface(file.absolutePath).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val rawLongest = max(bounds.outWidth, bounds.outHeight)
                var sample = 1
                while (rawLongest > 0 && rawLongest / sample > maxEdge * 2) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
                val upright = applyExifOrientation(decoded, orientation)
                val bytes = compressBitmapToJpeg(upright, maxEdge, quality)
                upright.recycle()
                bytes
            }.getOrNull()

        /** 读取 Uri 照片（含 EXIF 方向转正，输出不含 GPS 等 EXIF 位置信息的 JPEG） */
        fun compressUriToJpeg(context: Context, uri: Uri, maxEdge: Int = 1280, quality: Int = 80): ByteArray? =
            runCatching {
                val orientation = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        ExifInterface(stream).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    }
                }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                val rawLongest = max(bounds.outWidth, bounds.outHeight)
                var sample = 1
                while (rawLongest > 0 && rawLongest / sample > maxEdge * 2) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                    ?: return@runCatching null
                val upright = applyExifOrientation(decoded, orientation)
                val bytes = compressBitmapToJpeg(upright, maxEdge, quality)
                upright.recycle()
                bytes
            }.getOrNull()
    }
}
