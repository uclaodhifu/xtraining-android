package com.kaigreen.xtraining.data

import com.kaigreen.xtraining.model.*
import kotlinx.serialization.json.*
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

sealed class BackupImportException(message: String) : Exception(message) {
    class NotJson : BackupImportException("Not valid JSON backup")
    class Empty : BackupImportException("Backup contains no workouts or weights")
}

data class BackupImportResult(
    val newWorkouts: List<Workout>,
    val importedWeights: List<WeightRow>,
    val mergedWorkouts: List<Workout>,
    val mergedWeights: List<WeightRow>,
    val skippedBadItems: Int
)

/**
 * 与 iOS Store.swift `importBackup` / `exportBackup` 100% 兼容的宽松互导编解码器
 * - 去除 UTF-8 BOM 与前导杂字符
 * - 同时支持顶层 JSON Array（纯训练列表）和 Object ({entries, weights, ink})
 * - 宽松读取 flex：数字或字符串都接受
 * - dropJunk：过滤长度 >= 20 且含 '-' 的历史误贴 UUID
 * - 自动从训练动作中抽取「体重/称重/晨重/bodyweight/weight/bw」并移除该动作
 * - 坏条目跳过不中断；Workout 按 id 去重不覆盖；WeightRow 过滤 kg > 0 同日覆盖并按 date 升序
 */
object BackupCodec {
    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
    }

    private val bwNames = setOf("体重", "称重", "晨重", "bodyweight", "weight", "bw")

    fun exportBackup(
        workouts: List<Workout>,
        weights: List<WeightRow>,
        ink: Map<String, String>? = null
    ): String {
        val root = buildJsonObject {
            put("entries", buildJsonArray {
                workouts.forEach { w -> add(encodeWorkout(w)) }
            })
            if (!ink.isNullOrEmpty()) {
                put("ink", buildJsonObject {
                    ink.toSortedMap().forEach { (k, v) -> put(k, JsonPrimitive(v)) }
                })
            }
            put("weights", buildJsonArray {
                weights.sortedBy { it.date }.forEach { r ->
                    add(buildJsonObject {
                        put("date", JsonPrimitive(r.date))
                        put("kg", JsonPrimitive(r.kg))
                    })
                }
            })
        }
        return prettyJson.encodeToString(JsonObject.serializer(), root)
    }

    private fun encodeWorkout(w: Workout): JsonObject = buildJsonObject {
        put("createdAt", JsonPrimitive(w.createdAt))
        put("date", JsonPrimitive(w.date))
        put("editedAt", JsonPrimitive(w.editedAt))
        put("exercises", buildJsonArray {
            w.exercises.forEach { ex -> add(encodeExercise(ex)) }
        })
        w.gym?.let { g ->
            put("gym", buildJsonObject {
                put("city", JsonPrimitive(g.city))
                put("id", JsonPrimitive(g.id))
                put("lat", JsonPrimitive(g.lat))
                put("lon", JsonPrimitive(g.lon))
                put("name", JsonPrimitive(g.name))
            })
        }
        put("id", JsonPrimitive(w.id))
        w.mood?.let { put("mood", JsonPrimitive(it)) }
        put("note", JsonPrimitive(w.note))
        put("parts", buildJsonArray { w.parts.forEach { add(JsonPrimitive(it)) } })
        put("title", JsonPrimitive(w.title))
    }

    private fun encodeExercise(ex: Exercise): JsonObject = buildJsonObject {
        ex.inkName?.let { put("inkName", JsonPrimitive(it)) }
        put("name", JsonPrimitive(ex.name))
        put("sets", buildJsonArray {
            ex.sets.forEach { s -> add(encodeSetRow(s)) }
        })
        if (!ex.setup.isNullOrEmpty()) {
            put("setup", JsonPrimitive(ex.setup))
        }
    }

    private fun encodeSetRow(s: SetRow): JsonObject = buildJsonObject {
        s.done?.let { put("done", JsonPrimitive(it)) }
        s.inkR?.let { put("inkR", JsonPrimitive(it)) }
        s.inkW?.let { put("inkW", JsonPrimitive(it)) }
        if (s.min.isNotEmpty()) {
            put("min", JsonPrimitive(s.min))
        }
        s.p?.let { plates ->
            put("p", buildJsonArray { plates.forEach { add(JsonPrimitive(it)) } })
        }
        put("r", JsonPrimitive(s.r))
        s.tag?.takeIf { it.isNotBlank() }?.let { put("tag", JsonPrimitive(it)) }
        put("w", JsonPrimitive(s.w))
    }

    fun importBackup(
        rawBytes: ByteArray,
        existingWorkouts: List<Workout>,
        existingWeights: List<WeightRow>
    ): BackupImportResult {
        // 1. 去 UTF-8 BOM
        val cleanBytes = if (rawBytes.size >= 3 &&
            rawBytes[0] == 0xEF.toByte() &&
            rawBytes[1] == 0xBB.toByte() &&
            rawBytes[2] == 0xBF.toByte()
        ) {
            rawBytes.copyOfRange(3, rawBytes.size)
        } else {
            rawBytes
        }

        val text = cleanBytes.toString(Charsets.UTF_8).trim()
        val firstBrace = text.indexOf('{')
        val firstBracket = text.indexOf('[')
        val startIdx = listOf(firstBrace, firstBracket).filter { it >= 0 }.minOrNull()
            ?: throw BackupImportException.NotJson()
        val slice = text.substring(startIdx)

        val rootElement = runCatching { Json.parseToJsonElement(slice) }.getOrElse {
            throw BackupImportException.NotJson()
        }

        val entriesArray: JsonArray
        val weightsArray: JsonArray
        when (rootElement) {
            is JsonArray -> {
                entriesArray = rootElement
                weightsArray = JsonArray(emptyList())
            }
            is JsonObject -> {
                entriesArray = (rootElement["entries"] as? JsonArray) ?: JsonArray(emptyList())
                weightsArray = (rootElement["weights"] as? JsonArray) ?: JsonArray(emptyList())
            }
            else -> throw BackupImportException.NotJson()
        }

        if (entriesArray.isEmpty() && weightsArray.isEmpty()) {
            throw BackupImportException.Empty()
        }

        val existingIds = existingWorkouts.map { it.id }.toHashSet()
        val seenFreshIds = HashSet<String>()
        val newWorkouts = mutableListOf<Workout>()
        val weightMap = linkedMapOf<String, WeightRow>()
        existingWeights.forEach { weightMap[it.date] = it }
        val importedWeights = mutableListOf<WeightRow>()
        var skippedBad = 0

        // 2. 逐条解析 entries，坏条目跳过
        for (elem in entriesArray) {
            val obj = elem as? JsonObject
            if (obj == null) {
                skippedBad++
                continue
            }
            val parsed = runCatching { decodeWorkoutLenient(obj) }.getOrNull()
            if (parsed == null) {
                skippedBad++
                continue
            }
            // 备忘录体重动作抽取
            val keptExercises = mutableListOf<Exercise>()
            for (ex in parsed.exercises) {
                val norm = ex.name.replace(" ", "").lowercase(Locale.US)
                if (norm in bwNames) {
                    val extracted = ex.sets.firstNotNullOfOrNull { s ->
                        s.w.trim().toDoubleOrNull() ?: s.r.trim().toDoubleOrNull()
                    }
                    if (extracted != null && extracted > 20.0 && extracted < 300.0) {
                        val wr = WeightRow(date = parsed.date, kg = WU.round2HalfUp(extracted))
                        weightMap[wr.date] = wr
                        importedWeights += wr
                    }
                } else {
                    keptExercises += ex
                }
            }
            val cleanedWorkout = parsed.copy(exercises = keptExercises)
            if (cleanedWorkout.id !in existingIds && cleanedWorkout.id !in seenFreshIds) {
                seenFreshIds += cleanedWorkout.id
                newWorkouts += cleanedWorkout
            }
        }

        // 3. 逐条解析 weights，坏条目跳过，仅导入 kg > 0
        for (elem in weightsArray) {
            val obj = elem as? JsonObject
            if (obj == null) {
                skippedBad++
                continue
            }
            val wr = runCatching { decodeWeightLenient(obj) }.getOrNull()
            if (wr == null || wr.kg <= 0.0) {
                if (wr == null) skippedBad++
                continue
            }
            weightMap[wr.date] = wr
            importedWeights += wr
        }

        val mergedWorkouts = (existingWorkouts + newWorkouts)
            .sortedWith(compareByDescending<Workout> { it.date }.thenByDescending { it.createdAt })
        val mergedWeights = weightMap.values.sortedBy { it.date }

        return BackupImportResult(
            newWorkouts = newWorkouts,
            importedWeights = importedWeights,
            mergedWorkouts = mergedWorkouts,
            mergedWeights = mergedWeights,
            skippedBadItems = skippedBad
        )
    }

    fun importBackup(
        rawJson: String,
        existingWorkouts: List<Workout>,
        existingWeights: List<WeightRow>
    ): BackupImportResult = importBackup(rawJson.toByteArray(Charsets.UTF_8), existingWorkouts, existingWeights)

    private fun decodeWorkoutLenient(obj: JsonObject): Workout {
        val rawId = flex(obj["id"]).trim()
        val id = rawId.ifEmpty { UUID.randomUUID().toString() }
        val date = flex(obj["date"]).trim().ifEmpty { Day.today }
        val parts = (obj["parts"] as? JsonArray)?.mapNotNull {
            flex(it).trim().takeIf { s -> s.isNotEmpty() }
        } ?: emptyList()
        val title = flex(obj["title"])
        val note = flex(obj["note"])
        val mood = flexDouble(obj["mood"])?.toInt()
        val createdAt = flexDouble(obj["createdAt"]) ?: 0.0
        val editedAt = flexDouble(obj["editedAt"]) ?: 0.0

        val exercises = (obj["exercises"] as? JsonArray)?.mapNotNull { exElem ->
            val exObj = exElem as? JsonObject ?: return@mapNotNull null
            decodeExerciseLenient(exObj)
        } ?: emptyList()

        val gym = (obj["gym"] as? JsonObject)?.let { g ->
            val gName = flex(g["name"])
            if (gName.isEmpty()) null else GymRef(
                id = flex(g["id"]),
                name = gName,
                city = flex(g["city"]),
                lat = flexDouble(g["lat"]) ?: 0.0,
                lon = flexDouble(g["lon"]) ?: 0.0
            )
        }

        return Workout(
            id = id,
            date = date,
            parts = parts,
            title = title,
            exercises = exercises,
            note = note,
            mood = mood,
            createdAt = createdAt,
            editedAt = editedAt,
            gym = gym
        )
    }

    private fun decodeExerciseLenient(obj: JsonObject): Exercise {
        val name = flex(obj["name"])
        val inkName = obj["inkName"]?.let { flex(it).takeIf { s -> s.isNotEmpty() } }
        val setup = obj["setup"]?.let { flex(it).takeIf { s -> s.isNotEmpty() } }
        val sets = (obj["sets"] as? JsonArray)?.mapNotNull { sElem ->
            val sObj = sElem as? JsonObject ?: return@mapNotNull null
            decodeSetRowLenient(sObj)
        } ?: emptyList()
        return Exercise(name = name, sets = sets, inkName = inkName, setup = setup)
    }

    private fun decodeSetRowLenient(obj: JsonObject): SetRow {
        val w = dropJunk(flex(obj["w"]))
        val r = dropJunk(flex(obj["r"]))
        val min = dropJunk(flex(obj["min"]))
        val p = (obj["p"] as? JsonArray)?.mapNotNull { flexDouble(it)?.toInt() }
        val inkW = obj["inkW"]?.let { flex(it).takeIf { s -> s.isNotEmpty() } }
        val inkR = obj["inkR"]?.let { flex(it).takeIf { s -> s.isNotEmpty() } }
        val done = flexBoolean(obj["done"])
        val tag = obj["tag"]?.let { flex(it).trim().takeIf { s -> s.isNotEmpty() } }
        return SetRow(w = w, r = r, min = min, p = p, inkW = inkW, inkR = inkR, done = done, tag = tag)
    }

    private fun decodeWeightLenient(obj: JsonObject): WeightRow {
        val date = flex(obj["date"]).trim().ifEmpty { Day.today }
        val kg = flex(obj["kg"]).trim().toDoubleOrNull() ?: 0.0
        return WeightRow(date = date, kg = kg)
    }

    /** 宽松解码：接受 String 或 Number（整数不带 .0） */
    fun flex(element: JsonElement?): String {
        val prim = element as? JsonPrimitive ?: return ""
        if (prim is JsonNull) return ""
        if (prim.isString) return prim.content
        val d = prim.content.toDoubleOrNull() ?: return prim.content
        val r = WU.roundHalfUp(d)
        return if (abs(d - r) < 1e-9) r.toLong().toString() else prim.content
    }

    private fun flexDouble(element: JsonElement?): Double? {
        val prim = element as? JsonPrimitive ?: return null
        if (prim is JsonNull) return null
        return prim.content.trim().toDoubleOrNull()
    }

    private fun flexBoolean(element: JsonElement?): Boolean? {
        val prim = element as? JsonPrimitive ?: return null
        if (prim is JsonNull) return null
        prim.booleanOrNull?.let { return it }
        return when (prim.content.trim().lowercase(Locale.US)) {
            "true", "1" -> true
            "false", "0" -> false
            else -> null
        }
    }

    /** 清洗历史拖拽误粘贴的 UUID 字符串 */
    fun dropJunk(s: String): String =
        if (s.length >= 20 && s.contains("-")) "" else s
}
