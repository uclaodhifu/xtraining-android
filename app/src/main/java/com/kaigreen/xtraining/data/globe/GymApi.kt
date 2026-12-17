package com.kaigreen.xtraining.data.globe

import com.kaigreen.xtraining.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * 打卡地球后端 API（与 iOS 共用同一服务器，字段名、头信息、重试顺序与 403 bad_key 行为 1:1 对齐 Gym.swift）
 */
class GymApi(
    private val keyProvider: () -> String,
    private val onPidReceived: (String) -> Unit,
    private val onBadKeyError: () -> Unit
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val uploadClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(40, TimeUnit.SECONDS)
        .build()

    private suspend fun send(
        path: String,
        method: String = "GET",
        jsonBody: JsonObject? = null,
        rawBytes: ByteArray? = null,
        contentType: String? = null,
        longTimeout: Boolean = false
    ): String? = withContext(Dispatchers.IO) {
        val httpClient = if (longTimeout) uploadClient else client
        val deviceKey = keyProvider()

        for (base in BASES) {
            val builder = Request.Builder()
                .url(base + path)
                .header("X-App", "xtraining")
                .header("X-Key", deviceKey)
                .header("Accept", "application/json")

            when (method) {
                "POST" -> {
                    val body = when {
                        jsonBody != null -> jsonBody.toString().toRequestBody(JSON_MEDIA)
                        rawBytes != null -> rawBytes.toRequestBody((contentType ?: "application/octet-stream").toMediaType())
                        else -> ByteArray(0).toRequestBody(null)
                    }
                    builder.post(body)
                }
                else -> builder.get()
            }

            val outcome = runCatching {
                httpClient.newCall(builder.build()).execute().use { resp ->
                    val respText = resp.body?.string().orEmpty()
                    when (resp.code) {
                        200 -> SendOutcome.Ok(respText)
                        403 -> {
                            val why = runCatching {
                                json.parseToJsonElement(respText).jsonObject["why"]?.jsonPrimitive?.contentOrNull
                            }.getOrNull()
                            if (why == "bad_key") SendOutcome.BadKey else SendOutcome.Retry
                        }
                        else -> SendOutcome.Retry
                    }
                }
            }.getOrElse { SendOutcome.Retry }

            when (outcome) {
                is SendOutcome.Ok -> return@withContext outcome.body
                SendOutcome.BadKey -> {
                    onBadKeyError()
                    return@withContext null
                }
                SendOutcome.Retry -> continue
            }
        }
        null
    }

    private sealed class SendOutcome {
        data class Ok(val body: String) : SendOutcome()
        data object BadKey : SendOutcome()
        data object Retry : SendOutcome()
    }

    private suspend fun callOkJson(
        path: String,
        method: String = "POST",
        jsonBody: JsonObject? = null,
        rawBytes: ByteArray? = null,
        contentType: String? = null,
        longTimeout: Boolean = false
    ): JsonObject? {
        val text = send(path, method, jsonBody, rawBytes, contentType, longTimeout) ?: return null
        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        val ok = obj["ok"]?.jsonPrimitive?.booleanOrNull == true
        if (!ok) return null
        val pid = obj["pid"]?.jsonPrimitive?.contentOrNull?.trim()
        if (!pid.isNullOrEmpty()) {
            onPidReceived(pid)
        }
        return obj
    }

    suspend fun fetchWorld(): Pair<GymWorld, String>? {
        val text = send("gyms", method = "GET") ?: return null
        val decoded = runCatching { json.decodeFromString(GymWorld.serializer(), text) }.getOrNull() ?: return null
        return decoded to text
    }

    suspend fun createGym(g: GymRef, by: String, uid: String): String? {
        val payload = buildJsonObject {
            put("name", g.name)
            put("city", g.city)
            put("lat", g.lat)
            put("lon", g.lon)
            put("by", by)
            put("uid", uid)
        }
        return callOkJson("gyms", jsonBody = payload)?.get("id")?.jsonPrimitive?.contentOrNull
    }

    suspend fun checkin(gymId: String, uid: String, nick: String, parts: List<String>, charRaw: String): Boolean {
        val payload = buildJsonObject {
            put("gym", gymId)
            put("uid", uid)
            put("nick", nick)
            put("parts", buildJsonArray { parts.forEach { add(JsonPrimitive(it)) } })
            put("a", charRaw)
        }
        return callOkJson("checkin", jsonBody = payload) != null
    }

    suspend fun setChar(uid: String, charRaw: String): Boolean {
        val payload = buildJsonObject {
            put("uid", uid)
            put("a", charRaw)
        }
        return callOkJson("me", jsonBody = payload) != null
    }

    suspend fun fixGym(gymId: String, uid: String, lat: Double, lon: Double, city: String): Boolean {
        val payload = buildJsonObject {
            put("gym", gymId)
            put("uid", uid)
            put("lat", lat)
            put("lon", lon)
            put("city", city)
        }
        return callOkJson("gymfix", jsonBody = payload) != null
    }

    suspend fun shareToday(uid: String, gymId: String, level: Int, ex: List<TodayEx>): Boolean {
        val payload = buildJsonObject {
            put("uid", uid)
            put("gym", gymId)
            put("level", level)
            put("ex", buildJsonArray {
                ex.forEach { item ->
                    add(buildJsonObject {
                        put("n", item.n)
                        put("plan", item.plan)
                        put("done", item.done)
                        item.top?.let { put("top", it) }
                    })
                }
            })
        }
        return callOkJson("today", jsonBody = payload) != null
    }

    suspend fun fetchToday(uid: String): TodayItem? {
        val enc = URLEncoder.encode(uid, "UTF-8")
        val text = send("today?uid=$enc", method = "GET") ?: return null
        val resp = runCatching { json.decodeFromString(TodayResp.serializer(), text) }.getOrNull() ?: return null
        return if (resp.ok) resp.item else null
    }

    suspend fun uploadPhoto(gymId: String, uid: String, jpegBytes: ByteArray): Boolean {
        val gEnc = URLEncoder.encode(gymId, "UTF-8")
        val uEnc = URLEncoder.encode(uid, "UTF-8")
        return callOkJson(
            path = "photo?gym=$gEnc&uid=$uEnc",
            method = "POST",
            rawBytes = jpegBytes,
            contentType = "image/jpeg",
            longTimeout = true
        ) != null
    }

    suspend fun report(uid: String, targetType: String, targetId: String, reason: String): Boolean {
        val payload = buildJsonObject {
            put("uid", uid)
            put("target_type", targetType)
            put("target_id", targetId)
            put("reason", reason)
        }
        return callOkJson("report", jsonBody = payload) != null
    }

    suspend fun deleteMe(uid: String): Boolean {
        val payload = buildJsonObject { put("uid", uid) }
        return callOkJson("delete-me", jsonBody = payload) != null
    }

    companion object {
        val BASES = listOf(
            "https://api.linshan.cloud/api/",
            "https://xt-bugs.vercel.app/api/"
        )
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val BLOB_MARKER = ".public.blob.vercel-storage.com/"

        /** 图片代理改写（1:1 对齐 iOS GymAPI.img） */
        fun img(url: String): String {
            val idx = url.indexOf(BLOB_MARKER)
            if (idx < 0) return url
            return "https://api.linshan.cloud/img/" + url.substring(idx + BLOB_MARKER.length)
        }
    }
}
