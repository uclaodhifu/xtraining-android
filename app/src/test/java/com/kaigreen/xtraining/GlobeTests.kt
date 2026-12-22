package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.BackupCodec
import com.kaigreen.xtraining.data.globe.*
import com.kaigreen.xtraining.model.*
import com.kaigreen.xtraining.ui.globe.GlobeLabelAvoidance
import com.kaigreen.xtraining.ui.globe.GymAvatarPalettes
import com.kaigreen.xtraining.ui.globe.GymPickerLogic
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

/**
 * 打卡地球核心纯函数单测（覆盖需求第 11 节全部 8 类测试 + 备份 gym 互通校验）
 */
class GlobeTests {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // 1. GymInfo 解析：旧 JSON（无 dy* 字段）与新 JSON（含 dy* 字段）均可正常解析
    @Test
    fun gymInfoParsesLegacyAndNewDouyinJson() {
        val legacyJson = """
            {
              "id": "g_legacy",
              "name": "铁馆一号",
              "city": "北京",
              "lat": 39.92,
              "lon": 116.45,
              "by": "Kai",
              "uid": "u1",
              "total": 42,
              "checkins": 12,
              "week": 8,
              "month": 20,
              "top": ["胸", "背"],
              "cover": null,
              "photos": [],
              "pending": [],
              "recent": []
            }
        """.trimIndent()

        val legacy = json.decodeFromString(GymInfo.serializer(), legacyJson)
        assertEquals("g_legacy", legacy.id)
        assertEquals("铁馆一号", legacy.name)
        assertEquals(8, legacy.count(0))
        assertEquals(20, legacy.count(1))
        assertEquals(42, legacy.count(2))
        assertNull(legacy.dy)
        assertNull(legacy.dyn)
        assertNull(legacy.dyf)

        val withDouyinJson = """
            {
              "id": "g_new",
              "name": "力量工厂",
              "city": "上海",
              "lat": 31.23,
              "lon": 121.47,
              "by": "Steve",
              "uid": "u2",
              "total": 100,
              "checkins": 30,
              "week": 15,
              "month": 50,
              "top": ["腿"],
              "cover": "https://abc.public.blob.vercel-storage.com/gym1.jpg",
              "photos": ["https://abc.public.blob.vercel-storage.com/gym1.jpg"],
              "pending": [{"url": "https://abc.public.blob.vercel-storage.com/p1.jpg", "uid": "u2"}],
              "recent": [{"uid": "u2", "nick": "铁人", "parts": ["腿"], "t": 1734300000000, "a": "panda"}],
              "dy": "https://v.douyin.com/abc",
              "dyu": "sec_123",
              "dyuid": "uid_456",
              "dyn": "力量工厂官方",
              "dya": "https://example.com/av.jpg",
              "dyf": 128000
            }
        """.trimIndent()

        val parsed = json.decodeFromString(GymInfo.serializer(), withDouyinJson)
        assertEquals("g_new", parsed.id)
        assertEquals("https://v.douyin.com/abc", parsed.dy)
        assertEquals("力量工厂官方", parsed.dyn)
        assertEquals(128000, parsed.dyf)
        assertEquals(1, parsed.recent.size)
        assertEquals("panda", parsed.recent[0].a)
        assertEquals("https://api.linshan.cloud/img/gym1.jpg", GymApi.img(parsed.cover!!))
    }

    // 2. 首页打卡地球卡副标题 3 种情况（对齐 iOS testGlobeHomeCardSubtitleRules）
    @Test
    fun globeHomeCardSubtitleThreeCases() {
        // 情况 1：没数据
        assertEquals("看看大家在哪练", GlobeHomeCardLogic.subtitle(null, false, 0, isChinese = true))
        assertEquals("See where others train", GlobeHomeCardLogic.subtitle(null, false, 0, isChinese = false))

        val world = GymWorld(weekPeople = 48, weekGyms = 12, monthPeople = 120, monthGyms = 30, allPeople = 500)

        // 情况 2：有数据但没去过健身房
        assertEquals("本周 48 人打卡 · 去看看", GlobeHomeCardLogic.subtitle(world, hasLastGym = false, myGymWeek = 0, isChinese = true))
        assertEquals("48 checked in this week · Explore", GlobeHomeCardLogic.subtitle(world, hasLastGym = false, myGymWeek = 0, isChinese = false))

        // 情况 3：有数据且去过健身房
        assertEquals("本周 48 人 · 我的健身房 7 人", GlobeHomeCardLogic.subtitle(world, hasLastGym = true, myGymWeek = 7, isChinese = true))
        assertEquals("48 checked in this week · 7 at my gym", GlobeHomeCardLogic.subtitle(world, hasLastGym = true, myGymWeek = 7, isChinese = false))
    }

    // 3. 正射投影 GlobeProj.p：中心点落在圆心；背面点 visible = false
    @Test
    fun globeProjectionCenterAndBackside() {
        val proj = GlobeProj(lon0 = 106.0, lat0 = 33.0, r = 200.0, cx = 300.0, cy = 400.0)

        val center = proj.p(106.0, 33.0)
        assertTrue(center.visible)
        assertEquals(300.0, center.pt.x, 1e-6)
        assertEquals(400.0, center.pt.y, 1e-6)
        assertEquals(1.0, proj.depth(106.0, 33.0), 1e-6)

        // 对跖点在背面
        val antipode = proj.p(-74.0, -33.0)
        assertFalse(antipode.visible)
        assertTrue(proj.depth(-74.0, -33.0) < 0.0)
    }

    // 4. 并查集聚类 cluster：屏幕距离近的合成一组，远的不合
    @Test
    fun globeClusterMergesCloseAndSeparatesFar() {
        val proj = GlobeProj(lon0 = 116.4, lat0 = 39.9, r = 700.0, cx = 500.0, cy = 500.0)
        val g1 = GymInfo(id = "bj1", name = "北京朝阳A", city = "北京", lat = 39.91, lon = 116.45, week = 5)
        val g2 = GymInfo(id = "bj2", name = "北京朝阳B", city = "北京", lat = 39.92, lon = 116.46, week = 3)
        val g3 = GymInfo(id = "sh1", name = "上海静安", city = "上海", lat = 31.23, lon = 121.45, week = 9)
        val gBack = GymInfo(id = "ny1", name = "NYC Gym", city = "New York", lat = 40.71, lon = -74.00, week = 4)

        val clusters = GlobeClusterEngine.cluster(listOf(g1, g2, g3, gBack), proj, thresholdPx = 70.0)
        // 背面纽约不出现；北京两家合成 1 组；上海独立 1 组
        assertEquals(2, clusters.size)
        val sizes = clusters.map { it.gyms.size }.sorted()
        assertEquals(listOf(1, 2), sizes)
        val mergedIds = clusters.first { it.gyms.size == 2 }.gyms.map { it.id }.toSet()
        assertEquals(setOf("bj1", "bj2"), mergedIds)
    }

    // 5. ChinaCoord.toMap：国内点有精确 GCJ-02 偏移（与 iOS 同输入误差 < 1e-6），国外点不变
    @Test
    fun chinaCoordMatchesIosWithin1e6() {
        val bj = ChinaCoord.toMap(39.9042, 116.4074)
        assertEquals(39.9056033432, bj.lat, 1e-6)
        assertEquals(116.4136422538, bj.lon, 1e-6)
        assertTrue(abs(bj.lat - 39.9042) > 1e-4)
        assertTrue(abs(bj.lon - 116.4074) > 1e-4)

        val sh = ChinaCoord.toMap(31.2304, 121.4737)
        assertEquals(31.2284577376, sh.lat, 1e-6)
        assertEquals(121.4782230593, sh.lon, 1e-6)

        val sz = ChinaCoord.toMap(22.5431, 114.0579)
        assertEquals(22.5403828142, sz.lat, 1e-6)
        assertEquals(114.0630139986, sz.lon, 1e-6)

        // 国外坐标原样不变
        val nyc = ChinaCoord.toMap(40.7128, -74.0060)
        assertEquals(40.7128, nyc.lat, 0.0)
        assertEquals(-74.0060, nyc.lon, 0.0)

        val tokyo = ChinaCoord.toMap(35.6762, 139.6503)
        assertEquals(35.6762, tokyo.lat, 0.0)
        assertEquals(139.6503, tokyo.lon, 0.0)
    }

    // 6. 打卡去重与队列：同一 key 不重复；不公开/未同意/隔天队列被过滤与丢弃
    @Test
    fun checkinQueueDedupAndStalePruning() {
        val gym = GymRef(id = "g1", name = "乐刻健身", city = "北京", lat = 39.91, lon = 116.45)
        val today = "2026-12-17"
        val yesterday = "2026-12-16"

        // 关闭公开不入队
        val qPriv = CheckinQueueLogic.enqueueIfEligible(
            queue = emptyList(), sentKeys = emptySet(),
            workoutId = "w1", gym = gym, parts = listOf("胸"), date = today, today = today,
            isPublic = false, ugcAgreed = true
        )
        assertTrue(qPriv.isEmpty())

        // 未同意社区规则不入队
        val qNoConsent = CheckinQueueLogic.enqueueIfEligible(
            queue = emptyList(), sentKeys = emptySet(),
            workoutId = "w1", gym = gym, parts = listOf("胸"), date = today, today = today,
            isPublic = true, ugcAgreed = false
        )
        assertTrue(qNoConsent.isEmpty())

        // 正常入队
        val q1 = CheckinQueueLogic.enqueueIfEligible(
            queue = emptyList(), sentKeys = emptySet(),
            workoutId = "w1", gym = gym, parts = listOf("胸"), date = today, today = today,
            isPublic = true, ugcAgreed = true
        )
        assertEquals(1, q1.size)

        // 同一 key 已在 sentKeys 中则不再重复入队
        val sentKey = CheckinQueueLogic.dedupKey("w1", gym.name, listOf("胸"))
        val qDup = CheckinQueueLogic.enqueueIfEligible(
            queue = emptyList(), sentKeys = setOf(sentKey),
            workoutId = "w1", gym = gym, parts = listOf("胸"), date = today, today = today,
            isPublic = true, ugcAgreed = true
        )
        assertTrue(qDup.isEmpty())

        // 隔天队列项被自动丢掉
        val staleItem = q1[0].copy(workoutId = "w_old", date = yesterday)
        val pruned = CheckinQueueLogic.pruneStale(listOf(staleItem, q1[0]), today = today)
        assertEquals(1, pruned.size)
        assertEquals("w1", pruned[0].workoutId)

        // sent 上限 300 条
        var sentList = emptyList<String>()
        for (i in 1..320) {
            sentList = CheckinQueueLogic.appendSentKey(sentList, "k$i")
        }
        assertEquals(300, sentList.size)
        assertEquals("k320", sentList.last())
        assertEquals("k21", sentList.first())
    }

    // 7. todayEx 三个档位输出；有氧不算力量组数；体重绝不出现
    @Test
    fun todayExRespectsShareLevelsCardioAndNeverIncludesBodyWeight() {
        val workout = Workout(
            id = "w_today",
            date = "2026-12-17",
            parts = listOf("胸", "有氧"),
            exercises = listOf(
                Exercise(
                    name = "卧推",
                    sets = listOf(SetRow(w = "80", r = "10"), SetRow(w = "90", r = "8"), SetRow(w = "", r = ""))
                ),
                Exercise(
                    name = "跑步机",
                    sets = listOf(SetRow(min = "20"), SetRow(min = "10"))
                ),
                Exercise(
                    name = "体重",
                    sets = listOf(SetRow(w = "78.5", r = "1"))
                )
            )
        )

        // 档位 1：只公开部位，动作列表为空
        val l1 = TodayShareLogic.todayEx(workout, level = 1, isChinese = true)
        assertTrue(l1.isEmpty())

        // 档位 2：公开动作与进度，不含重量 top，体重被剔除
        val l2 = TodayShareLogic.todayEx(workout, level = 2, isChinese = true)
        assertEquals(2, l2.size)
        assertTrue(l2.none { it.n == "体重" })
        assertEquals("卧推", l2[0].n)
        assertEquals(3, l2[0].plan)
        assertEquals(2, l2[0].done)
        assertNull(l2[0].top)
        // 有氧不算多组力量组数（plan=1, done=1）
        assertEquals("跑步机", l2[1].n)
        assertEquals(1, l2[1].plan)
        assertEquals(1, l2[1].done)
        assertNull(l2[1].top)

        // 档位 3：带最重一组重量/次数与有氧总分钟数，体重仍不出现
        val l3 = TodayShareLogic.todayEx(workout, level = 3, isChinese = true)
        assertEquals(2, l3.size)
        assertTrue(l3.none { it.n.contains("体重") })
        assertEquals("90kg × 8", l3[0].top)
        assertEquals("30 分钟", l3[1].top)
        assertEquals(1, l3[1].done)
    }

    // 8. 设备密钥：64 位小写 hex，生成一次后保持不变；regenerate 后换新且仍合法
    @Test
    fun deviceKeyIsStable64HexAndRegeneratesCleanly() {
        val memStorage = object : DeviceKeyStorage {
            private val map = mutableMapOf<String, String>()
            override fun get(account: String): String? = map[account]
            override fun set(account: String, value: String): Boolean {
                map[account] = value
                return true
            }
            override fun delete(account: String) {
                map.remove(account)
            }
        }
        val store = DeviceKeyStore(memStorage)
        val first = store.current()
        val second = store.current()

        assertEquals(64, first.length)
        assertTrue(first.all { it in '0'..'9' || it in 'a'..'f' })
        assertTrue(DeviceKeyStore.isValidKey(first))
        assertEquals(first, second)

        val rotated = store.regenerate()
        assertEquals(64, rotated.length)
        assertTrue(DeviceKeyStore.isValidKey(rotated))
        assertNotEquals(first, rotated)
        assertEquals(rotated, store.current())
    }

    // 9. 附加校验：NickFilter 敏感词/联系方式过滤 + BackupCodec 完整保留 Workout.gym（与 iOS 互通）
    @Test
    fun nickFilterAndBackupGymRoundTrip() {
        assertTrue(NickFilter.isValidGymName("铁馆力量中心"))
        assertFalse(NickFilter.isValidGymName("加微13800138000"))
        assertFalse(NickFilter.isValidGymName("https://spam.com"))
        assertTrue(NickFilter.isValidNickname("KaiGreen"))
        assertFalse(NickFilter.isValidNickname(""))

        val gym = GymRef(id = "gym_bj_1", name = "奥体力量馆", city = "北京", lat = 39.98, lon = 116.40)
        val w = Workout(
            id = "w_gym_rt",
            date = "2026-12-17",
            parts = listOf("胸"),
            exercises = listOf(Exercise(name = "卧推", sets = listOf(SetRow(w = "100", r = "5")))),
            gym = gym
        )
        val exported = BackupCodec.exportBackup(listOf(w), emptyList())
        val imported = BackupCodec.importBackup(exported.toByteArray(Charsets.UTF_8), emptyList(), emptyList())
        assertEquals(1, imported.mergedWorkouts.size)
        assertEquals(gym, imported.mergedWorkouts[0].gym)
    }

    // 10. PR 1 精确定位精度与权限门禁：100m 可提交，101m 不可；仅粗略定位不能新建
    @Test
    fun preciseLocationPolicyChecksAccuracyAndFinePermission() {
        assertTrue(PreciseLocationPolicy.isAcceptableAccuracy(100f))
        assertTrue(PreciseLocationPolicy.isAcceptableAccuracy(15.5f))
        assertFalse(PreciseLocationPolicy.isAcceptableAccuracy(100.1f))
        assertFalse(PreciseLocationPolicy.isAcceptableAccuracy(101f))
        assertFalse(PreciseLocationPolicy.isAcceptableAccuracy(0f))
        assertFalse(PreciseLocationPolicy.isAcceptableAccuracy(20f, hasAccuracy = false))

        assertTrue(PreciseLocationPolicy.canCreateOrFix(hasFinePermission = true))
        assertFalse(PreciseLocationPolicy.canCreateOrFix(hasFinePermission = false))
    }

    // 11. PR 1 附近 5 公里过滤 + 已选中始终保留 + 搜索不过滤 + 无定位按人气排 + 头像统一用 id 取色
    @Test
    fun gymPickerNearby5kmFilterSearchUnfilteredAndAvatarSeedConsistency() {
        val userLoc = LatLon(39.920, 116.453) // 北京朝阳
        val nearGym = GymInfo(id = "g-near", name = "朝阳铁馆", city = "北京", lat = 39.930, lon = 116.460, week = 5, total = 20)
        val farGymSelected = GymInfo(id = "g-far-sel", name = "上海老馆", city = "上海", lat = 31.230, lon = 121.452, week = 20, total = 100)
        val farGymOther = GymInfo(id = "g-far-other", name = "深圳力量", city = "深圳", lat = 22.533, lon = 113.930, week = 30, total = 200)
        val gyms = listOf(nearGym, farGymSelected, farGymOther)

        // 空搜索 + 有定位：仅 5km 内 + 已选中的那家
        val nearby = GymPickerLogic.filterAndSort(gyms, userLoc, query = "", selectedGym = farGymSelected.ref)
        assertEquals(listOf("g-near", "g-far-sel"), nearby.map { it.ref.id })

        // 空搜索 + 有定位 + 未选中远处：只剩 5km 内的
        val nearbyOnly = GymPickerLogic.filterAndSort(gyms, userLoc, query = "", selectedGym = null)
        assertEquals(listOf("g-near"), nearbyOnly.map { it.ref.id })

        // 输入搜索词：不过滤距离，能搜到上千公里外的深圳
        val searched = GymPickerLogic.filterAndSort(gyms, userLoc, query = "深圳", selectedGym = null)
        assertEquals(listOf("g-far-other"), searched.map { it.ref.id })

        // 无定位：全部显示，按本周人气降序
        val noLoc = GymPickerLogic.filterAndSort(gyms, location = null, query = "", selectedGym = null)
        assertEquals(listOf("g-far-other", "g-far-sel", "g-near"), noLoc.map { it.ref.id })

        // 同一家健身房头像取色统一用 id，id 为空时回退 name
        assertEquals("g-near", GymAvatarPalettes.seedFor("g-near", "朝阳铁馆"))
        assertEquals("朝阳铁馆", GymAvatarPalettes.seedFor("", "朝阳铁馆"))
        assertEquals(
            GymAvatarPalettes.palette(GymAvatarPalettes.seedFor("g-near", "朝阳铁馆")),
            GymAvatarPalettes.palette(GymAvatarPalettes.seedFor("g-near", "改名后的铁馆"))
        )

        // 地球标签避让矩形完整覆盖 136x144dp 小人框（顶部到 anchorY - 126dp）
        val rect = GlobeLabelAvoidance.pinAvoidRect(anchorX = 500f, anchorY = 600f, tall = true, densityPxPerDp = 3f)
        assertTrue(rect.top <= 600f - 120f * 3f)
        assertTrue(rect.right - rect.left >= 136f * 3f)
    }
}
