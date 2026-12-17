package com.kaigreen.xtraining.data.globe

import java.util.Locale
import kotlin.math.*

data class LatLon(
    val lat: Double,
    val lon: Double
)

/**
 * GPS (WGS-84) → 国内火星坐标 (GCJ-02)，与 iOS ChinaCoord.toMap 算法完全一致（误差 < 1e-6）
 * 仅在本机计算距离和新建/纠正健身房坐标时使用，绝不上传个人轨迹。
 */
object ChinaCoord {
    fun inChina(lat: Double, lon: Double): Boolean =
        lon > 73.66 && lon < 135.05 && lat > 3.86 && lat < 53.55

    fun toMap(lat: Double, lon: Double): LatLon {
        if (!inChina(lat, lon)) return LatLon(lat, lon)
        val a = 6378245.0
        val ee = 0.00669342162296594323
        val x = lon - 105.0
        val y = lat - 35.0
        var dLat = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        dLat += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        dLat += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        dLat += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0

        var dLon = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        dLon += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        dLon += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        dLon += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0

        val rad = lat / 180.0 * PI
        var m = sin(rad)
        m = 1.0 - ee * m * m
        val sm = sqrt(m)
        dLat = (dLat * 180.0) / ((a * (1.0 - ee)) / (m * sm) * PI)
        dLon = (dLon * 180.0) / (a / sm * cos(rad) * PI)
        return LatLon(lat + dLat, lon + dLon)
    }

    /** Haversine 球面距离（米） */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2.0 * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
        return r * c
    }

    /** 格式化距离（对齐 iOS fmtDist） */
    fun fmtDist(meters: Double): String =
        if (meters < 1000.0) "${(meters / 10.0).toInt() * 10} m"
        else String.format(Locale.US, "%.1f km", meters / 1000.0)
}
