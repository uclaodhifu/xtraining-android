package com.kaigreen.xtraining.data

import com.kaigreen.xtraining.BuildConfig
import com.kaigreen.xtraining.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max

sealed class BarcodeLookupResult {
    data class Found(val food: FoodItem, val brand: String?, val imageUrl: String?) : BarcodeLookupResult()
    data class NotFound(val barcode: String) : BarcodeLookupResult()
    data class NetworkError(val barcode: String, val message: String) : BarcodeLookupResult()
}

/**
 * 静态数据多线路 CDN + 赛事直播 API + Open Food Facts 条码查库（国内代理优先，失败直连 OFF）
 */
object EventsCdn {
    private val bases = listOf(
        "https://events.linshan.cloud",
        "https://fastly.jsdelivr.net/gh/uclaodhifu/xtraining-events@main/public",
        "https://testingcf.jsdelivr.net/gh/uclaodhifu/xtraining-events@main/public",
        "https://cdn.jsdelivr.net/gh/uclaodhifu/xtraining-events@main/public",
        "https://xtraining-events.vercel.app"
    )

    @Volatile
    private var activeBase: String = bases.first()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun orderedBases(): List<String> =
        listOf(activeBase) + bases.filter { it != activeBase }

    suspend fun fetchText(path: String): String? = withContext(Dispatchers.IO) {
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        for (base in orderedBases()) {
            val req = Request.Builder()
                .url("$base$cleanPath")
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .build()
            val body = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string()?.takeIf { it.isNotBlank() } else null
                }
            }.getOrNull()
            if (body != null) {
                activeBase = base
                return@withContext body
            }
        }
        null
    }

    suspend fun fetchEvents(): EventsPayload? {
        val text = fetchText("/events.json") ?: return null
        return runCatching { json.decodeFromString(EventsPayload.serializer(), text) }.getOrNull()
    }

    suspend fun fetchScience(): ScienceDoc? {
        val text = fetchText("/science.json") ?: return null
        return runCatching { json.decodeFromString(ScienceDoc.serializer(), text) }.getOrNull()
    }

    suspend fun fetchBuiltinFoods(): List<BuiltinFood>? {
        val text = fetchText("/foods/foods.json") ?: return null
        return runCatching {
            json.decodeFromString<List<BuiltinFood>>(text)
        }.getOrNull()
    }

    suspend fun fetchDouyinRank(): Pair<String, DouyinRankPayload>? {
        val text = fetchText("/douyin-rank.json") ?: return null
        val payload = runCatching {
            json.decodeFromString(DouyinRankPayload.serializer(), text)
        }.getOrNull() ?: return null
        if (payload.items.isEmpty()) return null
        return text to payload
    }

    /** 将封面或头像 URL 改写到当前最快线路（严格对齐 iOS EventsCDN.rewriteCoverURL） */
    fun rewriteCoverURL(raw: String?): String? {
        val s = raw?.trim() ?: return null
        if (!s.startsWith("http")) return null
        for (prefix in listOf("https://xtraining-events.vercel.app", "https://events.linshan.cloud")) {
            if (s.startsWith(prefix)) {
                return activeBase + s.removePrefix(prefix)
            }
        }
        return s
    }

    suspend fun fetchLiveStatus(): Map<String, LiveInfo> = withContext(Dispatchers.IO) {
        val urls = listOf(
            "https://api.linshan.cloud/api/live",
            "https://xt-bugs.vercel.app/api/live"
        )
        for (url in urls) {
            val parsed = runCatching {
                val req = Request.Builder().url(url).header("Accept", "application/json").build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string() ?: return@use null
                    json.decodeFromString(LivePayload.serializer(), body).live
                }
            }.getOrNull()
            if (parsed != null) return@withContext parsed
        }
        emptyMap()
    }

    /**
     * 扫条码查询 Open Food Facts：先走国内代理 https://api.linshan.cloud/api/off/{code}，
     * 仅在网络异常/超时/5xx 时降级直连 world.openfoodfacts.org
     */
    suspend fun lookupBarcode(rawCode: String, isChinese: Boolean): BarcodeLookupResult = withContext(Dispatchers.IO) {
        val code = rawCode.filter { it.isDigit() }
        if (code.length < 6) return@withContext BarcodeLookupResult.NotFound(code)

        val userAgent = "XTraining/${BuildConfig.VERSION_NAME} (support@linshan.cloud)"
        val proxyUrl = "https://api.linshan.cloud/api/off/$code"
        val directUrl = "https://world.openfoodfacts.org/api/v2/product/$code.json" +
            "?fields=code,product_name,product_name_zh,brands,nutriments,serving_size,serving_quantity,image_front_url,image_front_small_url"

        // 1. 首选国内转发代理
        val proxyRes = queryOffUrl(proxyUrl, userAgent, code, isChinese)
        when (proxyRes) {
            is OffHttpOutcome.Parsed -> return@withContext BarcodeLookupResult.Found(proxyRes.food, proxyRes.brand, proxyRes.imageUrl)
            is OffHttpOutcome.DefinitiveNotFound -> return@withContext BarcodeLookupResult.NotFound(code)
            is OffHttpOutcome.RetryableError -> {
                // 2. 降级直连 OFF
                when (val directRes = queryOffUrl(directUrl, userAgent, code, isChinese)) {
                    is OffHttpOutcome.Parsed -> BarcodeLookupResult.Found(directRes.food, directRes.brand, directRes.imageUrl)
                    is OffHttpOutcome.DefinitiveNotFound -> BarcodeLookupResult.NotFound(code)
                    is OffHttpOutcome.RetryableError -> BarcodeLookupResult.NetworkError(code, directRes.reason)
                }
            }
        }
    }

    private sealed class OffHttpOutcome {
        data class Parsed(val food: FoodItem, val brand: String?, val imageUrl: String?) : OffHttpOutcome()
        data object DefinitiveNotFound : OffHttpOutcome()
        data class RetryableError(val reason: String) : OffHttpOutcome()
    }

    private fun queryOffUrl(url: String, userAgent: String, code: String, isChinese: Boolean): OffHttpOutcome {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) return OffHttpOutcome.DefinitiveNotFound
                if (resp.code >= 500 || !resp.isSuccessful) {
                    return OffHttpOutcome.RetryableError("HTTP ${resp.code}")
                }
                val body = resp.body?.string() ?: return OffHttpOutcome.RetryableError("Empty body")
                val parsed = parseOpenFoodFactsJson(body, code, isChinese)
                if (parsed != null) {
                    OffHttpOutcome.Parsed(parsed.first, parsed.second, parsed.third)
                } else {
                    OffHttpOutcome.DefinitiveNotFound
                }
            }
        } catch (e: Exception) {
            OffHttpOutcome.RetryableError(e.message ?: "Network error")
        }
    }

    /** 解析 Open Food Facts JSON 响应（支持独立单测） */
    fun parseOpenFoodFactsJson(
        jsonText: String,
        barcode: String,
        isChinese: Boolean
    ): Triple<FoodItem, String?, String?>? {
        val root = runCatching { json.parseToJsonElement(jsonText) as? JsonObject }.getOrNull() ?: return null
        val status = (root["status"] as? JsonPrimitive)?.content?.toIntOrNull() ?: return null
        if (status != 1) return null
        val product = root["product"] as? JsonObject ?: return null
        val nutriments = product["nutriments"] as? JsonObject ?: return null

        val kcalDirect = numVal(nutriments["energy-kcal_100g"])
        val kjVal = numVal(nutriments["energy-kj_100g"]) ?: numVal(nutriments["energy_100g"])
        val kcal = when {
            kcalDirect != null && kcalDirect > 0.0 -> WU.roundHalfUp(kcalDirect)
            kjVal != null && kjVal > 0.0 -> WU.roundHalfUp(kjVal / 4.184)
            else -> return null
        }

        val protein = max(0.0, WU.round1HalfUp(numVal(nutriments["proteins_100g"]) ?: 0.0))
        val fat = max(0.0, WU.round1HalfUp(numVal(nutriments["fat_100g"]) ?: 0.0))
        val carb = max(0.0, WU.round1HalfUp(numVal(nutriments["carbohydrates_100g"]) ?: 0.0))
        val sodiumMg = numVal(nutriments["sodium_100g"])?.let { WU.roundHalfUp(max(0.0, it * 1000.0)) }

        val nameZh = strVal(product["product_name_zh"])
        val nameEn = strVal(product["product_name"])
        val chosenName = if (isChinese) {
            nameZh ?: nameEn ?: "未知商品"
        } else {
            nameEn ?: nameZh ?: "Unknown Product"
        }

        val brand = strVal(product["brands"])?.split(",")?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        val img = strVal(product["image_front_url"]) ?: strVal(product["image_front_small_url"])
        val servingQty = numVal(product["serving_quantity"])?.takeIf { it > 0.0 }
        val servingSize = strVal(product["serving_size"]) ?: ""
        val unitName = servingQty?.let { inferServingUnit("$servingSize $chosenName", isChinese) }

        val food = FoodItem(
            name = if (brand != null && !chosenName.contains(brand, ignoreCase = true)) "$brand $chosenName" else chosenName,
            per = Nutrition(kcal = kcal, protein = protein, fat = fat, carb = carb, sodiumMg = sodiumMg),
            unitName = unitName,
            unitGrams = servingQty,
            source = if (isChinese) "扫码" else "Barcode",
            barcode = barcode
        )
        return Triple(food, brand, img)
    }

    private fun inferServingUnit(hint: String, isChinese: Boolean): String {
        val l = hint.lowercase(Locale.US)
        return if (isChinese) {
            when {
                l.contains("bar") || l.contains("棒") || l.contains("根") -> "根"
                l.contains("bottle") || l.contains("瓶") -> "瓶"
                l.contains("can") || l.contains("罐") -> "罐"
                l.contains("cup") || l.contains("杯") -> "杯"
                l.contains("slice") || l.contains("片") -> "片"
                l.contains("pack") || l.contains("bag") || l.contains("袋") || l.contains("包") -> "包"
                l.contains("scoop") || l.contains("勺") -> "勺"
                else -> "份"
            }
        } else {
            when {
                l.contains("bar") -> "bar"
                l.contains("bottle") -> "bottle"
                l.contains("can") -> "can"
                l.contains("cup") -> "cup"
                l.contains("slice") -> "slice"
                l.contains("scoop") -> "scoop"
                else -> "serving"
            }
        }
    }

    private fun numVal(el: JsonElement?): Double? =
        (el as? JsonPrimitive)?.content?.trim()?.toDoubleOrNull()

    private fun strVal(el: JsonElement?): String? =
        (el as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim()?.takeIf { it.isNotEmpty() }
}
