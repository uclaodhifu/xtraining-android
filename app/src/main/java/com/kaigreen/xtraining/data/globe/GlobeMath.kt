package com.kaigreen.xtraining.data.globe

import com.kaigreen.xtraining.model.*
import kotlin.math.*

data class GlobePoint(val x: Double, val y: Double)

data class ProjectedPoint(val pt: GlobePoint, val visible: Boolean)

/**
 * 正射投影（1:1 对齐 iOS GlobeProj）：
 * - 中心点 (lon0, lat0) 精确落在圆心 (cx, cy)，visible = true
 * - 背面点 cosc < 0，visible = false（压至球面边缘便于多边形闭合）
 */
data class GlobeProj(
    val lon0: Double,
    val lat0: Double,
    val r: Double,
    val cx: Double,
    val cy: Double
) {
    private val f0 = lat0 * PI / 180.0
    private val sinF0 = sin(f0)
    private val cosF0 = cos(f0)

    fun p(lon: Double, lat: Double): ProjectedPoint {
        val l = (lon - lon0) * PI / 180.0
        val f = lat * PI / 180.0
        val sinF = sin(f)
        val cosF = cos(f)
        val cosL = cos(l)
        val cosc = sinF0 * sinF + cosF0 * cosF * cosL
        var x = cosF * sin(l)
        var y = cosF0 * sinF - sinF0 * cosF * cosL
        if (cosc < 0.0) {
            val n = max(1e-9, sqrt(x * x + y * y))
            x /= n
            y /= n
        }
        return ProjectedPoint(GlobePoint(cx + x * r, cy - y * r), cosc >= 0.0)
    }

    fun depth(lon: Double, lat: Double): Double {
        val l = (lon - lon0) * PI / 180.0
        val f = lat * PI / 180.0
        return sinF0 * sin(f) + cosF0 * cos(f) * cos(l)
    }
}

/** 屏幕上距离过近（< 70dp）的健身房并查集聚类泡泡 */
data class GymCluster(
    val gyms: List<GymInfo>,
    val pt: GlobePoint,
    val lon: Double,
    val lat: Double,
    val dep: Double
) {
    val id: String get() = gyms.map { it.id }.sorted().joinToString(",")
}

object GlobeClusterEngine {
    fun cluster(
        gyms: List<GymInfo>,
        proj: GlobeProj,
        thresholdPx: Double = 70.0
    ): List<GymCluster> {
        data class Vis(val gym: GymInfo, val pt: GlobePoint, val dep: Double)
        val vis = gyms.mapNotNull { g ->
            val d = proj.depth(g.lon, g.lat)
            if (d <= 0.15) null else Vis(g, proj.p(g.lon, g.lat).pt, d)
        }
        val n = vis.size
        if (n == 0) return emptyList()

        val parent = IntArray(n) { it }
        fun find(start: Int): Int {
            var i = start
            while (parent[i] != i) {
                parent[i] = parent[parent[i]]
                i = parent[i]
            }
            return i
        }
        for (i in 0 until n) {
            for (j in (i + 1) until n) {
                val dist = hypot(vis[i].pt.x - vis[j].pt.x, vis[i].pt.y - vis[j].pt.y)
                if (dist < thresholdPx) {
                    parent[find(i)] = find(j)
                }
            }
        }
        val groups = linkedMapOf<Int, MutableList<Int>>()
        for (i in 0 until n) {
            groups.getOrPut(find(i)) { mutableListOf() }.add(i)
        }
        return groups.values.map { idxs ->
            val k = idxs.size.toDouble()
            GymCluster(
                gyms = idxs.map { vis[it].gym },
                pt = GlobePoint(
                    x = idxs.sumOf { vis[it].pt.x } / k,
                    y = idxs.sumOf { vis[it].pt.y } / k
                ),
                lon = idxs.sumOf { vis[it].gym.lon } / k,
                lat = idxs.sumOf { vis[it].gym.lat } / k,
                dep = idxs.maxOf { vis[it].dep }
            )
        }
    }
}

data class GlobeCity(val name: String, val lon: Double, val lat: Double, val tier: Int)
data class GlobeDistrict(val name: String, val lon: Double, val lat: Double)

/** 地球城市名（1:1 同步 iOS GlobeCities，tier 1 默认显示，tier 2 zoom > 1.8 显示） */
object GlobeCities {
    val all: List<GlobeCity> = listOf(
        GlobeCity("北京", 116.40, 39.90, 1), GlobeCity("上海", 121.47, 31.23, 1), GlobeCity("广州", 113.26, 23.13, 1), GlobeCity("深圳", 114.06, 22.54, 2),
        GlobeCity("成都", 104.07, 30.67, 1), GlobeCity("重庆", 106.55, 29.56, 2), GlobeCity("西安", 108.94, 34.34, 1), GlobeCity("武汉", 114.31, 30.59, 1),
        GlobeCity("哈尔滨", 126.63, 45.75, 1), GlobeCity("沈阳", 123.43, 41.80, 2), GlobeCity("长春", 125.32, 43.82, 2), GlobeCity("乌鲁木齐", 87.62, 43.83, 1),
        GlobeCity("拉萨", 91.11, 29.65, 1), GlobeCity("昆明", 102.83, 24.88, 1), GlobeCity("大理", 100.23, 25.61, 2), GlobeCity("南宁", 108.37, 22.82, 2),
        GlobeCity("贵阳", 106.63, 26.65, 2), GlobeCity("长沙", 112.94, 28.23, 2), GlobeCity("南昌", 115.86, 28.68, 2), GlobeCity("杭州", 120.16, 30.27, 2),
        GlobeCity("南京", 118.80, 32.06, 2), GlobeCity("合肥", 117.23, 31.82, 2), GlobeCity("福州", 119.30, 26.08, 2), GlobeCity("厦门", 118.09, 24.48, 2),
        GlobeCity("郑州", 113.63, 34.75, 2), GlobeCity("济南", 117.00, 36.67, 2), GlobeCity("青岛", 120.38, 36.07, 2), GlobeCity("天津", 117.20, 39.13, 2),
        GlobeCity("石家庄", 114.51, 38.04, 2), GlobeCity("太原", 112.55, 37.87, 2), GlobeCity("呼和浩特", 111.75, 40.84, 2), GlobeCity("兰州", 103.83, 36.06, 2),
        GlobeCity("西宁", 101.78, 36.62, 2), GlobeCity("银川", 106.23, 38.49, 2), GlobeCity("海口", 110.35, 20.02, 2), GlobeCity("三亚", 109.51, 18.25, 2),
        GlobeCity("台北", 121.56, 25.04, 1), GlobeCity("香港", 114.17, 22.32, 1), GlobeCity("澳门", 113.54, 22.19, 2), GlobeCity("大连", 121.61, 38.91, 2),
        GlobeCity("苏州", 120.59, 31.30, 2), GlobeCity("宁波", 121.55, 29.87, 2), GlobeCity("东莞", 113.75, 23.02, 2), GlobeCity("佛山", 113.12, 23.02, 2),
        GlobeCity("东京", 139.69, 35.69, 1), GlobeCity("首尔", 126.98, 37.57, 1), GlobeCity("新加坡", 103.82, 1.35, 1), GlobeCity("曼谷", 100.50, 13.76, 1),
        GlobeCity("乌兰巴托", 106.91, 47.92, 1), GlobeCity("大阪", 135.50, 34.69, 2), GlobeCity("河内", 105.85, 21.03, 2), GlobeCity("马尼拉", 120.98, 14.60, 2),
        GlobeCity("吉隆坡", 101.69, 3.14, 2), GlobeCity("新德里", 77.21, 28.61, 1), GlobeCity("迪拜", 55.27, 25.20, 1), GlobeCity("莫斯科", 37.62, 55.75, 1),
        GlobeCity("伦敦", -0.13, 51.51, 1), GlobeCity("巴黎", 2.35, 48.86, 1), GlobeCity("柏林", 13.40, 52.52, 2), GlobeCity("罗马", 12.50, 41.90, 2),
        GlobeCity("纽约", -74.01, 40.71, 1), GlobeCity("洛杉矶", -118.24, 34.05, 1), GlobeCity("旧金山", -122.42, 37.77, 2), GlobeCity("温哥华", -123.12, 49.28, 2),
        GlobeCity("多伦多", -79.38, 43.65, 2), GlobeCity("悉尼", 151.21, -33.87, 1), GlobeCity("墨尔本", 144.96, -37.81, 2), GlobeCity("圣保罗", -46.63, -23.55, 1)
    )

    fun short(g: GymInfo, isChinese: Boolean): String {
        if (g.city.isNotEmpty()) {
            all.firstOrNull { g.city.startsWith(it.name) }?.let { return DataVocab.city(it.name, isChinese) }
        }
        val nearest = all.minByOrNull { hypot(it.lon - g.lon, it.lat - g.lat) }
        if (nearest != null && hypot(nearest.lon - g.lon, nearest.lat - g.lat) < 0.6) {
            return DataVocab.city(nearest.name, isChinese)
        }
        var s = g.city
        for (suf in listOf("白族自治州", "自治州", "地区", "盟", "市")) {
            if (s.endsWith(suf) && s.length > suf.length + 1) {
                s = s.dropLast(suf.length)
                break
            }
        }
        return DataVocab.city(s, isChinese)
    }
}

/** 中文界面放大到 > 40 倍时显示的区县名（同步 iOS GlobeDistricts） */
object GlobeDistricts {
    val all: List<GlobeDistrict> = listOf(
        // 北京
        GlobeDistrict("东城区", 116.42, 39.93), GlobeDistrict("西城区", 116.37, 39.91), GlobeDistrict("朝阳区", 116.49, 39.95),
        GlobeDistrict("海淀区", 116.30, 39.96), GlobeDistrict("丰台区", 116.29, 39.86), GlobeDistrict("石景山区", 116.22, 39.91),
        GlobeDistrict("通州区", 116.66, 39.91), GlobeDistrict("顺义区", 116.65, 40.13), GlobeDistrict("昌平区", 116.23, 40.22),
        GlobeDistrict("大兴区", 116.34, 39.73), GlobeDistrict("房山区", 116.14, 39.75), GlobeDistrict("门头沟区", 116.10, 39.94),
        // 上海
        GlobeDistrict("黄浦区", 121.49, 31.23), GlobeDistrict("徐汇区", 121.44, 31.19), GlobeDistrict("长宁区", 121.42, 31.22),
        GlobeDistrict("静安区", 121.45, 31.24), GlobeDistrict("普陀区", 121.40, 31.25), GlobeDistrict("虹口区", 121.50, 31.26),
        GlobeDistrict("杨浦区", 121.53, 31.26), GlobeDistrict("浦东新区", 121.57, 31.22), GlobeDistrict("闵行区", 121.38, 31.11),
        GlobeDistrict("宝山区", 121.49, 31.40), GlobeDistrict("嘉定区", 121.27, 31.38), GlobeDistrict("松江区", 121.23, 31.03),
        // 广州
        GlobeDistrict("越秀区", 113.27, 23.13), GlobeDistrict("天河区", 113.36, 23.12), GlobeDistrict("海珠区", 113.32, 23.08),
        GlobeDistrict("荔湾区", 113.24, 23.11), GlobeDistrict("白云区", 113.27, 23.18), GlobeDistrict("番禺区", 113.38, 22.94),
        // 深圳
        GlobeDistrict("福田区", 114.05, 22.54), GlobeDistrict("罗湖区", 114.13, 22.55), GlobeDistrict("南山区", 113.93, 22.53),
        GlobeDistrict("宝安区", 113.88, 22.56), GlobeDistrict("龙岗区", 114.25, 22.72), GlobeDistrict("龙华区", 114.04, 22.69),
        // 成都 / 杭州 / 武汉 / 南京 / 西安 / 重庆 / 长沙 / 厦门 / 天津 / 郑州 / 苏州 / 青岛 / 哈尔滨 / 大理
        GlobeDistrict("锦江区", 104.08, 30.66), GlobeDistrict("武侯区", 104.04, 30.64), GlobeDistrict("青羊区", 104.06, 30.67),
        GlobeDistrict("上城区", 120.17, 30.25), GlobeDistrict("西湖区", 120.13, 30.26), GlobeDistrict("滨江区", 120.21, 30.21),
        GlobeDistrict("余杭区", 120.30, 30.42), GlobeDistrict("拱墅区", 120.14, 30.32),
        GlobeDistrict("江岸区", 114.31, 30.60), GlobeDistrict("武昌区", 114.32, 30.55), GlobeDistrict("洪山区", 114.34, 30.50),
        GlobeDistrict("玄武区", 118.80, 32.05), GlobeDistrict("鼓楼区", 118.77, 32.07), GlobeDistrict("建邺区", 118.73, 32.00),
        GlobeDistrict("雁塔区", 108.95, 34.22), GlobeDistrict("碑林区", 108.94, 34.25), GlobeDistrict("未央区", 108.95, 34.31),
        GlobeDistrict("渝中区", 106.57, 29.55), GlobeDistrict("江北区", 106.57, 29.61), GlobeDistrict("渝北区", 106.63, 29.72),
        GlobeDistrict("岳麓区", 112.93, 28.23), GlobeDistrict("芙蓉区", 113.03, 28.19), GlobeDistrict("雨花区", 113.04, 28.13),
        GlobeDistrict("思明区", 118.08, 24.45), GlobeDistrict("湖里区", 118.15, 24.51),
        GlobeDistrict("和平区", 117.20, 39.12), GlobeDistrict("南开区", 117.15, 39.14), GlobeDistrict("滨海新区", 117.70, 39.03),
        GlobeDistrict("金水区", 113.66, 34.80), GlobeDistrict("郑东新区", 113.73, 34.77),
        GlobeDistrict("姑苏区", 120.62, 31.31), GlobeDistrict("工业园区", 120.72, 31.32),
        GlobeDistrict("市南区", 120.41, 36.07), GlobeDistrict("崂山区", 120.47, 36.11),
        GlobeDistrict("道里区", 126.62, 45.76), GlobeDistrict("南岗区", 126.67, 45.76),
        GlobeDistrict("下关", 100.24, 25.59), GlobeDistrict("大理古城", 100.16, 25.69)
    )

    fun nearestName(lat: Double, lon: Double): String? {
        val d = all.minByOrNull { hypot(it.lon - lon, it.lat - lat) } ?: return null
        return if (hypot(d.lon - lon, d.lat - lat) < 0.18) d.name else null
    }
}

/** 首页「打卡地球」卡副标题纯函数（3 种状态，严格对齐 iOS GlobeHomeCard.subtitle） */
object GlobeHomeCardLogic {
    fun subtitle(
        world: GymWorld?,
        hasLastGym: Boolean,
        myGymWeek: Int,
        isChinese: Boolean
    ): String {
        if (world == null) {
            return if (isChinese) "看看大家在哪练" else "See where others train"
        }
        if (!hasLastGym) {
            return if (isChinese) "本周 ${world.weekPeople} 人打卡 · 去看看"
            else "${world.weekPeople} checked in this week · Explore"
        }
        return if (isChinese) "本周 ${world.weekPeople} 人 · 我的健身房 $myGymWeek 人"
        else "${world.weekPeople} checked in this week · $myGymWeek at my gym"
    }
}

/**
 * 「今天练了什么」公开档位纯函数（1:1 对齐 iOS GymStore.todayEx）：
 * - level 1: 只公开部位（返回空列表）
 * - level 2: 公开动作名与组数进度（不含重量）
 * - level 3: 公开动作、组数及最重一组（有氧显示分钟数、不算力量组数）
 * - 身体体重绝不上传
 */
object TodayShareLogic {
    private val bwNames = setOf("体重", "称重", "晨重", "bodyweight", "weight", "bw")

    fun todayEx(
        workout: Workout,
        level: Int,
        customPartMap: Map<String, String> = emptyMap(),
        isLbFor: (String) -> Boolean = { false },
        isChinese: Boolean = true
    ): List<TodayEx> {
        if (level < 2) return emptyList()
        return workout.exercises
            .filter { ex ->
                val n = ex.name.trim()
                n.isNotEmpty() && n.replace(" ", "").lowercase() !in bwNames
            }
            .take(30)
            .map { ex ->
                val isCardio = ex.isCardio(customPartMap)
                val doneSets = ex.sets.filter { s ->
                    s.r.trim().isNotEmpty() || (isCardio && s.min.trim().isNotEmpty())
                }
                var top: String? = null
                if (level >= 3 && doneSets.isNotEmpty()) {
                    if (isCardio) {
                        val mins = doneSets.sumOf { it.min.trim().toDoubleOrNull() ?: 0.0 }
                        if (mins > 0.0) {
                            top = if (isChinese) "${mins.toInt()} 分钟" else "${mins.toInt()} min"
                        }
                    } else {
                        val best = doneSets.maxByOrNull { it.weight }
                        if (best != null) {
                            val inLb = isLbFor(ex.name)
                            val unit = if (inLb) "lb" else "kg"
                            top = if (best.weight > 0.0) {
                                "${WU.fmtNum(WU.display(best.weight, inLb))}$unit × ${best.r.trim()}"
                            } else {
                                if (isChinese) "${best.r.trim()} 次" else "${best.r.trim()} reps"
                            }
                        }
                    }
                }
                TodayEx(
                    n = ex.name.trim(),
                    plan = if (isCardio) 1 else max(ex.sets.size, doneSets.size),
                    done = if (isCardio) (if (doneSets.isEmpty()) 0 else 1) else doneSets.size,
                    top = top
                )
            }
    }
}

/** 打卡去重与离线队列纯函数 */
object CheckinQueueLogic {
    const val MAX_SENT_KEYS = 300

    fun dedupKey(workoutId: String, gymName: String, parts: List<String>): String =
        "$workoutId|$gymName|${parts.joinToString(",")}"

    fun enqueueIfEligible(
        queue: List<PendingCheckinItem>,
        sentKeys: Set<String>,
        workoutId: String,
        gym: GymRef,
        parts: List<String>,
        date: String,
        today: String,
        isPublic: Boolean,
        ugcAgreed: Boolean
    ): List<PendingCheckinItem> {
        if (!isPublic || !ugcAgreed || date != today) return queue
        val key = dedupKey(workoutId, gym.name, parts)
        if (key in sentKeys) return queue
        val filtered = queue.filterNot { it.workoutId == workoutId }
        return filtered + PendingCheckinItem(
            workoutId = workoutId,
            key = key,
            gymId = gym.id,
            gymName = gym.name,
            gymCity = gym.city,
            lat = gym.lat,
            lon = gym.lon,
            parts = parts,
            date = date
        )
    }

    /** 队列里不是今天的直接丢掉（打卡只算当天） */
    fun pruneStale(queue: List<PendingCheckinItem>, today: String): List<PendingCheckinItem> =
        queue.filter { it.date == today }

    fun appendSentKey(sentKeys: List<String>, key: String): List<String> {
        val next = (sentKeys.filterNot { it == key } + key)
        return if (next.size > MAX_SENT_KEYS) next.takeLast(MAX_SENT_KEYS) else next
    }
}
