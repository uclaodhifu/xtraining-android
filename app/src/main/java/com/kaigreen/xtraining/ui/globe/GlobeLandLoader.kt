package com.kaigreen.xtraining.ui.globe

import android.content.Context
import android.provider.Settings
import kotlinx.serialization.json.Json

/**
 * 地球陆地轮廓（Natural Earth 1:110m，assets/GlobeLand.json）懒加载缓存
 * 每个 DoubleArray 为交错的 [lon0, lat0, lon1, lat1, ...]，避免绘制期分配大量 Pair/Offset 对象
 */
object GlobeLandLoader {
    @Volatile
    private var cachedPolys: List<DoubleArray>? = null

    fun load(context: Context): List<DoubleArray> {
        cachedPolys?.let { return it }
        synchronized(this) {
            cachedPolys?.let { return it }
            val loaded = runCatching {
                val raw = context.assets.open("GlobeLand.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
                val ints = Json.decodeFromString<List<List<Int>>>(raw)
                ints.mapNotNull { row ->
                    val pairs = row.size / 2
                    if (pairs < 3) return@mapNotNull null
                    DoubleArray(pairs * 2) { idx -> row[idx] / 10.0 }
                }
            }.getOrDefault(emptyList())
            cachedPolys = loaded
            return loaded
        }
    }

    /** 检测系统是否开启「减少动画 / 关闭动画」（开启时地球不自转、小人停在静态帧） */
    fun isReduceMotion(context: Context): Boolean = runCatching {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale <= 0.01f
    }.getOrDefault(false)
}
