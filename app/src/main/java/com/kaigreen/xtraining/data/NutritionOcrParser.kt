package com.kaigreen.xtraining.data

import com.kaigreen.xtraining.model.Nutrition
import com.kaigreen.xtraining.model.WU
import kotlin.math.abs

data class OcrNutritionResult(
    val guessedName: String,
    val per100: Nutrition,
    val basisGrams: Double,
    val basisLabel: String,
    val unitName: String?,
    val unitGrams: Double?,
    val displayKJ: Double?,
    val rawText: String,
    val recognizedEnergy: Boolean
)

/**
 * 中国国标 GB 28050 营养成分表本地离线正则解析器（1:1 复刻 iOS DietScan.swift）
 * - 支持 每份(Xg/Xml) / 每100毫升 / 每100克 / 每X克 基准克数换算
 * - 千焦自动 ÷ 4.184 转千卡
 * - 支持跨行双行窗口提取
 * - 脂肪严格排除「反式脂肪 / 饱和脂肪」
 */
object NutritionOcrParser {
    private val perServingRegex = Regex("""每\s*份\s*[（(]?\s*(\d+(?:\.\d+)?)\s*(克|g|G|毫升|ml|mL|ML)\s*[）)]?""")
    private val per100MlRegex = Regex("""每\s*100\s*(毫升|ml|mL|ML)""")
    private val per100GRegex = Regex("""每\s*100\s*(克|g|G)""")
    private val perOtherRegex = Regex("""每\s*(\d+(?:\.\d+)?)\s*(克|g|G|毫升|ml|mL|ML)""")

    private val kjRegex = Regex("""(\d+(?:\.\d+)?)\s*(千焦|kJ|KJ|kj)""")
    private val kcalRegex = Regex("""(\d+(?:\.\d+)?)\s*(千卡|大卡|kcal|KCAL|Kcal)""")
    private val gramRegex = Regex("""(\d+(?:\.\d+)?)\s*(克|g|G)(?!\w)""")
    private val mgRegex = Regex("""(\d+(?:\.\d+)?)\s*(毫克|mg|MG)""")

    private val headerExcludeWords = listOf(
        "营养成分表", "项目", "每100", "每份", "NRV", "能量", "蛋白质", "脂肪", "碳水", "钠",
        "配料", "成分", "Nutrition", "Calories", "Energy", "Protein", "Fat", "Carb"
    )

    fun parse(linesInput: List<String>, isChinese: Boolean = true): OcrNutritionResult {
        val lines = linesInput.map { it.trim() }.filter { it.isNotEmpty() }
        val full = lines.joinToString("\n")

        // 1. 解析基准克数
        var basisGrams = 100.0
        var basisLabel = if (isChinese) "每100克" else "Per 100g"
        var unitName: String? = null
        var unitGrams: Double? = null

        val mServing = perServingRegex.find(full)
        val m100Ml = per100MlRegex.find(full)
        val m100G = per100GRegex.find(full)
        val mOther = perOtherRegex.find(full)

        when {
            mServing != null -> {
                val v = mServing.groupValues[1].toDoubleOrNull() ?: 100.0
                val u = mServing.groupValues[2]
                if (v > 0.0) {
                    basisGrams = v
                    unitName = if (isChinese) "份" else "serving"
                    unitGrams = v
                    basisLabel = if (isChinese) "每份(${WU.fmtNum(v)}$u)" else "Per serving (${WU.fmtNum(v)}$u)"
                }
            }
            m100Ml != null -> {
                basisGrams = 100.0
                basisLabel = if (isChinese) "每100毫升" else "Per 100ml"
            }
            m100G != null -> {
                basisGrams = 100.0
                basisLabel = if (isChinese) "每100克" else "Per 100g"
            }
            mOther != null -> {
                val v = mOther.groupValues[1].toDoubleOrNull() ?: 100.0
                val u = mOther.groupValues[2]
                if (v > 0.0 && abs(v - 100.0) > 0.1) {
                    basisGrams = v
                    unitName = if (isChinese) "份" else "serving"
                    unitGrams = v
                    basisLabel = if (isChinese) "每${WU.fmtNum(v)}$u" else "Per ${WU.fmtNum(v)}$u"
                }
            }
        }

        // 2. 逐行 + 双行窗口提取能量与三大宏量
        var rawKJ: Double? = null
        var rawKcal: Double? = null
        var rawProtein: Double? = null
        var rawFat: Double? = null
        var rawCarb: Double? = null
        var rawSodium: Double? = null

        for (i in lines.indices) {
            val line = lines[i]
            val lower = line.lowercase()
            val window = if (i + 1 < lines.size) "$line ${lines[i + 1]}" else line

            // 能量
            if (rawKcal == null && (line.contains("能量") || line.contains("热量") || lower.contains("energy") || lower.contains("calories"))) {
                val mKj = kjRegex.find(line) ?: kjRegex.find(window)
                val mKc = kcalRegex.find(line) ?: kcalRegex.find(window)
                if (mKc != null) {
                    rawKcal = mKc.groupValues[1].toDoubleOrNull()?.let { WU.roundHalfUp(it) }
                } else if (mKj != null) {
                    val kj = mKj.groupValues[1].toDoubleOrNull()
                    if (kj != null) {
                        rawKJ = kj
                        rawKcal = WU.roundHalfUp(kj / 4.184)
                    }
                }
            }

            // 蛋白质
            if (rawProtein == null && (line.contains("蛋白质") || line.contains("蛋白") || lower.contains("protein"))) {
                val m = gramRegex.find(line) ?: gramRegex.find(window)
                rawProtein = m?.groupValues?.get(1)?.toDoubleOrNull()
            }

            // 脂肪（严格排除反式脂肪、饱和脂肪）
            if (rawFat == null &&
                (line.contains("脂肪") || lower.contains("fat")) &&
                !line.contains("反式") && !line.contains("饱和") &&
                !lower.contains("trans") && !lower.contains("saturated")
            ) {
                val m = gramRegex.find(line) ?: gramRegex.find(window)
                rawFat = m?.groupValues?.get(1)?.toDoubleOrNull()
            }

            // 碳水化合物
            if (rawCarb == null && (line.contains("碳水") || lower.contains("carb"))) {
                val m = gramRegex.find(line) ?: gramRegex.find(window)
                rawCarb = m?.groupValues?.get(1)?.toDoubleOrNull()
            }

            // 钠
            if (rawSodium == null && (line.contains("钠") || lower.contains("sodium"))) {
                val m = mgRegex.find(line) ?: mgRegex.find(window)
                rawSodium = m?.groupValues?.get(1)?.toDoubleOrNull()
            }
        }

        // 能量兜底：全文直接查找 kJ 或 kcal 单位
        if (rawKcal == null) {
            val mKc = kcalRegex.find(full)
            val mKj = kjRegex.find(full)
            if (mKc != null) {
                rawKcal = mKc.groupValues[1].toDoubleOrNull()?.let { WU.roundHalfUp(it) }
            } else if (mKj != null) {
                val kj = mKj.groupValues[1].toDoubleOrNull()
                if (kj != null) {
                    rawKJ = kj
                    rawKcal = WU.roundHalfUp(kj / 4.184)
                }
            }
        }

        val rawNutrition = Nutrition(
            kcal = rawKcal ?: 0.0,
            protein = rawProtein ?: 0.0,
            fat = rawFat ?: 0.0,
            carb = rawCarb ?: 0.0,
            sodiumMg = rawSodium
        )

        val per100 = if (abs(basisGrams - 100.0) > 0.1) {
            rawNutrition.normalizedPer100(basisGrams)
        } else {
            rawNutrition
        }

        val displayKJ = rawKJ?.let { kj ->
            if (abs(basisGrams - 100.0) > 0.1) WU.roundHalfUp(kj * 100.0 / basisGrams) else WU.roundHalfUp(kj)
        }

        return OcrNutritionResult(
            guessedName = guessFoodName(lines, isChinese),
            per100 = per100,
            basisGrams = basisGrams,
            basisLabel = basisLabel,
            unitName = unitName,
            unitGrams = unitGrams,
            displayKJ = displayKJ,
            rawText = full,
            recognizedEnergy = (rawKcal ?: 0.0) > 0.0
        )
    }

    private fun guessFoodName(lines: List<String>, isChinese: Boolean): String {
        for (line in lines.take(4)) {
            val trimmed = line.trim()
            if (trimmed.length !in 2..20) continue
            if (headerExcludeWords.any { trimmed.contains(it, ignoreCase = true) }) continue
            if (trimmed.length <= 6 && trimmed.all { it.isDigit() || it == '.' || it == '%' }) continue
            return trimmed
        }
        return if (isChinese) "未命名食物" else "Unnamed Food"
    }
}
