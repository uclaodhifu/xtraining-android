package com.kaigreen.xtraining.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs

/**
 * 重量单位换算引擎（严格对齐 iOS Components.swift 的 WU）
 * - 内部永远以 kg 存储 SetRow.w
 * - 体重（WeightRow）永远固定 kg，绝不受此开关影响
 * - 统一使用 RoundingMode.HALF_UP 对齐 Swift Double.rounded()
 */
object WU {
    const val KG_PER_LB: Double = 0.45359237
    const val PER_KG: Double = 1.0 / KG_PER_LB

    fun defaultGlobalUnit(locale: Locale = Locale.getDefault()): String {
        if (locale.language.startsWith("zh")) return "kg"
        return when (locale.country.uppercase(Locale.US)) {
            "US", "LR", "MM" -> "lb"
            else -> "kg"
        }
    }

    fun isLbForExercise(
        exerciseName: String,
        globalLb: Boolean,
        perExerciseEnabled: Boolean,
        exerciseUnits: Map<String, String>
    ): Boolean {
        if (!perExerciseEnabled) return globalLb
        val custom = exerciseUnits[exerciseName] ?: return globalLb
        return custom == "lb"
    }

    fun isCustomUnit(
        exerciseName: String,
        globalLb: Boolean,
        perExerciseEnabled: Boolean,
        exerciseUnits: Map<String, String>
    ): Boolean = perExerciseEnabled && isLbForExercise(exerciseName, globalLb, perExerciseEnabled, exerciseUnits) != globalLb

    fun roundHalfUp(v: Double): Double {
        if (!v.isFinite()) return 0.0
        return BigDecimal.valueOf(v).setScale(0, RoundingMode.HALF_UP).toDouble()
    }

    fun round1HalfUp(v: Double): Double {
        if (!v.isFinite()) return 0.0
        return BigDecimal.valueOf(v).setScale(1, RoundingMode.HALF_UP).toDouble()
    }

    fun round2HalfUp(v: Double): Double {
        if (!v.isFinite()) return 0.0
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).toDouble()
    }

    fun toKg(value: Double, fromLb: Boolean): Double =
        if (fromLb) value * KG_PER_LB else value

    fun fromKg(kg: Double, toLb: Boolean): Double =
        if (toLb) kg * PER_KG else kg

    /** 显示换算：lb 取 0.5 精度，kg 取 0.01 精度 */
    fun display(kg: Double, inLb: Boolean): Double {
        if (!kg.isFinite()) return 0.0
        return if (inLb) {
            roundHalfUp((kg / KG_PER_LB) * 2.0) / 2.0
        } else {
            round2HalfUp(kg)
        }
    }

    /** 容量显示换算：lb 取 0.5 精度，kg 取 0.1 精度 */
    fun displayVolume(kgVol: Double, inLb: Boolean): Double {
        if (!kgVol.isFinite()) return 0.0
        return if (inLb) {
            roundHalfUp((kgVol / KG_PER_LB) * 2.0) / 2.0
        } else {
            round1HalfUp(kgVol)
        }
    }

    fun fmtNum(d: Double): String {
        if (!d.isFinite()) return "0"
        val r0 = roundHalfUp(d)
        if (abs(d - r0) < 1e-6) return r0.toLong().toString()
        val r1 = round1HalfUp(d)
        if (abs(d - r1) < 0.005) {
            return if (abs(r1 - roundHalfUp(r1)) < 1e-6) {
                roundHalfUp(r1).toLong().toString()
            } else {
                String.format(Locale.US, "%.1f", r1)
            }
        }
        return String.format(Locale.US, "%.2f", round2HalfUp(d))
    }

    /** 存盘 kg 字符串：保留 2 位小数并去掉末尾无意义 0 */
    fun storeKgString(kg: Double): String {
        val r = round2HalfUp(kg)
        val bd = BigDecimal.valueOf(r).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (bd.scale() <= 0) bd.toPlainString() else bd.toPlainString()
    }

    /** 把用户输入的训练重量转成内部存储 kg 字符串 */
    fun storedKgStringFromInput(raw: String, fromLb: Boolean): String {
        val cleaned = normalizeNumericInput(raw).replace(",", ".").trim()
        if (cleaned.isEmpty()) return ""
        val v = cleaned.toDoubleOrNull() ?: return cleaned
        return storeKgString(toKg(v, fromLb))
    }

    /** 显示换算文本：fmtNum(display(kg, inLb)) */
    fun displayText(kg: Double, inLb: Boolean): String = fmtNum(display(kg, inLb))

    /** 把内部存储 kg 字符串格式化为界面显示值 */
    fun displayStringFromStoredKg(raw: String, inLb: Boolean): String {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return ""
        val kg = cleaned.toDoubleOrNull() ?: return cleaned
        return fmtNum(display(kg, inLb))
    }

    fun deltaText(diffKg: Double, inLb: Boolean): String {
        val d = abs(fromKg(diffKg, inLb))
        return if (inLb) {
            fmtNum(roundHalfUp(d * 2.0) / 2.0)
        } else {
            fmtNum(round2HalfUp(d))
        }
    }

    /** 体重格式化（永远固定 kg） */
    fun formatBodyWeightKg(kg: Double): String = "${fmtNum(round2HalfUp(kg))} kg"

    /** 将全角数字、全角点/句号、全角加号转为半角 ASCII */
    fun normalizeNumericInput(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            val mapped = when (ch) {
                in '０'..'９' -> ('0'.code + (ch.code - '０'.code)).toChar()
                '。', '．', '，' -> '.'
                '＋' -> '+'
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
    }

    fun filterWeightInput(raw: String): String =
        normalizeNumericInput(raw).filter { it in '0'..'9' || it == '.' }

    fun filterRepsInput(raw: String): String =
        normalizeNumericInput(raw).filter { it in '0'..'9' || it == '.' || it == '+' }

    /** 可选挂片规格（与 iOS WU.plateWeights 保持一致） */
    fun plateWeights(inLb: Boolean): List<Double> =
        if (inLb) listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5)
        else listOf(20.0, 15.0, 10.0, 5.0, 2.5)

    /** 格式化单个动作的组摘要（力量写重量×次数，计时动作写 1:00 · 0:55，有氧写分钟） */
    fun setsSummary(
        ex: Exercise,
        inLb: Boolean,
        isChinese: Boolean,
        customPartMap: Map<String, String> = emptyMap(),
        timedMap: Map<String, Boolean> = emptyMap()
    ): String {
        if (ex.isCardio(customPartMap)) {
            val mins = ex.cardioMinutes
            return if (mins > 0) {
                if (isChinese) "${fmtNum(mins)} 分钟" else "${fmtNum(mins)} min"
            } else {
                if (isChinese) "有氧" else "Cardio"
            }
        }
        if (com.kaigreen.xtraining.data.TimedExercise.isTimed(ex.name, timedMap, customPartMap)) {
            val line = com.kaigreen.xtraining.data.TimedExercise.setsLine(ex.sets, inLb)
            return line.ifEmpty { "—" }
        }
        val active = ex.sets.filter { it.hasContent }.ifEmpty { ex.sets }
        val shown = active.take(5).map { s ->
            val pList = s.p?.takeIf { it.any { c -> c > 0 } }
            val wText = if (pList != null) pList.joinToString("/") else displayStringFromStoredKg(s.w, inLb).ifEmpty { "0" }
            val rText = s.r.trim().ifEmpty { "0" }
            "$wText × $rText"
        }
        val suffix = if (active.size > 5) " · …" else ""
        return shown.joinToString(" · ") + suffix
    }
}
