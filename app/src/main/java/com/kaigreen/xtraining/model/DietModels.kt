package com.kaigreen.xtraining.model

import com.kaigreen.xtraining.R
import kotlinx.serialization.Serializable
import java.time.LocalTime
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max

@Serializable
data class Nutrition(
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val fat: Double = 0.0,
    val carb: Double = 0.0,
    val sodiumMg: Double? = null
) {
    fun scaled(grams: Double): Nutrition {
        val ratio = max(0.0, grams) / 100.0
        return Nutrition(
            kcal = WU.roundHalfUp(kcal * ratio),
            protein = WU.round1HalfUp(protein * ratio),
            fat = WU.round1HalfUp(fat * ratio),
            carb = WU.round1HalfUp(carb * ratio),
            sodiumMg = sodiumMg?.let { WU.roundHalfUp(it * ratio) }
        )
    }

    fun normalizedPer100(fromGrams: Double): Nutrition {
        if (fromGrams <= 0.0) return this
        val ratio = 100.0 / fromGrams
        return Nutrition(
            kcal = WU.roundHalfUp(kcal * ratio),
            protein = WU.round1HalfUp(protein * ratio),
            fat = WU.round1HalfUp(fat * ratio),
            carb = WU.round1HalfUp(carb * ratio),
            sodiumMg = sodiumMg?.let { WU.roundHalfUp(it * ratio) }
        )
    }

    val macroKcal: Double get() = protein * 4.0 + carb * 4.0 + fat * 9.0

    val hasMacroMismatch: Boolean
        get() = kcal > 20.0 && macroKcal > 0.0 && abs(macroKcal - kcal) / kcal > 0.25

    operator fun plus(other: Nutrition): Nutrition = Nutrition(
        kcal = kcal + other.kcal,
        protein = WU.round1HalfUp(protein + other.protein),
        fat = WU.round1HalfUp(fat + other.fat),
        carb = WU.round1HalfUp(carb + other.carb),
        sodiumMg = if (sodiumMg != null || other.sodiumMg != null) (sodiumMg ?: 0.0) + (other.sodiumMg ?: 0.0) else null
    )
}

@Serializable
enum class DietMeal {
    breakfast, lunch, dinner, snack;

    fun label(isChinese: Boolean): String = when (this) {
        breakfast -> if (isChinese) "早餐" else "Breakfast"
        lunch -> if (isChinese) "午餐" else "Lunch"
        dinner -> if (isChinese) "晚餐" else "Dinner"
        snack -> if (isChinese) "加餐" else "Snack"
    }

    companion object {
        fun defaultForHour(hour: Int = LocalTime.now().hour): DietMeal = when (hour) {
            in 5..9 -> breakfast
            in 10..14 -> lunch
            in 17..20 -> dinner
            else -> snack
        }

        fun currentForHour(hour: Int = LocalTime.now().hour): DietMeal = when (hour) {
            in 5..9 -> breakfast
            in 10..14 -> lunch
            in 15..20 -> dinner
            else -> snack
        }
    }
}

@Serializable
data class FoodItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val per: Nutrition,
    val unitName: String? = null,
    val unitGrams: Double? = null,
    val source: String = "手动",
    val barcode: String? = null,
    val builtinId: String? = null
)

@Serializable
data class MealEntry(
    val id: String = UUID.randomUUID().toString(),
    val day: String = Day.today,
    val meal: DietMeal = DietMeal.defaultForHour(),
    val name: String,
    val grams: Double,
    val total: Nutrition,
    val foodId: String? = null,
    val source: String = "手动",
    val createdAt: Long = System.currentTimeMillis(),
    val supplementId: String? = null,
    val unitLabel: String? = null
) {
    val isFromSupplement: Boolean get() = source == "supplement" || supplementId != null
}

@Serializable
data class BuiltinFood(
    val id: String,
    val name: String,
    val alias: List<String>? = null,
    val en: String? = null,
    val kcal: Double,
    val protein: Double,
    val fat: Double,
    val carb: Double,
    val sodium: Double? = null,
    val unit: String? = null,
    val unitGrams: Double? = null,
    val src: String? = null
) {
    fun toFoodItem(): FoodItem = FoodItem(
        id = "builtin_$id",
        name = name,
        per = Nutrition(kcal = kcal, protein = protein, fat = fat, carb = carb, sodiumMg = sodium),
        unitName = unit,
        unitGrams = unitGrams,
        source = "常见食物",
        builtinId = id
    )
}

enum class DietTrainingTier(val rank: Int, val defaultOffset: Double) {
    legBack(3, 200.0),
    upper(2, 50.0),
    cardio(1, -50.0),
    rest(0, -250.0);

    fun label(isChinese: Boolean): String = when (this) {
        legBack -> if (isChinese) "腿背日" else "Leg/Back Day"
        upper -> if (isChinese) "上肢日" else "Upper Day"
        cardio -> if (isChinese) "有氧日" else "Cardio Day"
        rest -> if (isChinese) "休息日" else "Rest Day"
    }

    companion object {
        fun fromParts(parts: List<String>): DietTrainingTier {
            if (parts.isEmpty()) return rest
            return parts.map { p ->
                val l = p.lowercase(Locale.US)
                when {
                    l.contains("腿") || l.contains("背") || l.contains("leg") || l.contains("back") -> legBack
                    l.contains("胸") || l.contains("肩") || l.contains("手") || l.contains("臂") || l.contains("腹") ||
                        l.contains("chest") || l.contains("shoulder") || l.contains("arm") || l.contains("abs") -> upper
                    l.contains("有氧") || l.contains("cardio") -> cardio
                    else -> upper
                }
            }.maxByOrNull { it.rank } ?: rest
        }
    }
}

@Serializable
data class DietGoal(
    val kcal: Double = 2200.0,
    val protein: Double? = null,
    val carb: Double? = null,
    val fat: Double? = null,
    val splitByTraining: Boolean = false,
    val legBackKcal: Double? = null,
    val upperKcal: Double? = null,
    val cardioKcal: Double? = null,
    val restKcal: Double? = null
) {
    fun kcalForTier(tier: DietTrainingTier): Double {
        if (!splitByTraining) return kcal
        val custom = when (tier) {
            DietTrainingTier.legBack -> legBackKcal
            DietTrainingTier.upper -> upperKcal
            DietTrainingTier.cardio -> cardioKcal
            DietTrainingTier.rest -> restKcal
        }
        return custom ?: max(800.0, roundTo50(kcal + tier.defaultOffset))
    }

    /** 自动/手动三大营养素目标联动计算 */
    fun resolvedTargets(tier: DietTrainingTier, latestWeightKg: Double?): Nutrition {
        val dayKcal = kcalForTier(tier)
        val p = when {
            protein != null && protein > 0.0 -> protein
            latestWeightKg != null && latestWeightKg > 0.0 -> WU.roundHalfUp(latestWeightKg * 1.6)
            else -> 120.0
        }
        val f = if (fat != null && fat >= 0.0) fat else WU.roundHalfUp(dayKcal * 0.25 / 9.0)
        val c = if (carb != null && carb >= 0.0) carb else max(0.0, WU.roundHalfUp((dayKcal - p * 4.0 - f * 9.0) / 4.0))
        return Nutrition(kcal = dayKcal, protein = p, fat = f, carb = c)
    }

    companion object {
        fun roundTo50(v: Double): Double = WU.roundHalfUp(v / 50.0) * 50.0
    }
}

@Serializable
enum class SupplementSlot(val defaultMinutes: Int?, val mappedDietMeal: DietMeal) {
    wake(450, DietMeal.breakfast),          // 07:30
    breakfast(510, DietMeal.breakfast),     // 08:30
    lunch(750, DietMeal.lunch),             // 12:30
    dinner(1110, DietMeal.dinner),          // 18:30
    postWorkout(null, DietMeal.snack),      // 练后
    bedtime(1350, DietMeal.snack);          // 22:30

    fun label(isChinese: Boolean): String = when (this) {
        wake -> if (isChinese) "起床空腹" else "Empty Stomach"
        breakfast -> if (isChinese) "早饭后" else "After Breakfast"
        lunch -> if (isChinese) "午饭后" else "After Lunch"
        dinner -> if (isChinese) "晚饭后" else "After Dinner"
        postWorkout -> if (isChinese) "练后" else "Post-Workout"
        bedtime -> if (isChinese) "睡前" else "Bedtime"
    }

    fun timeText(isChinese: Boolean): String {
        val m = defaultMinutes ?: return if (isChinese) "练完提醒" else "After workout"
        return String.format(Locale.US, "%d:%02d", m / 60, m % 60)
    }
}

@Serializable
data class SupplementNutrient(
    val key: String,
    val amount: Double,
    val unit: String = "mg"
)

@Serializable
data class Supplement(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val nutrients: List<SupplementNutrient> = emptyList(),
    val perServing: String = "粒",
    val dose: Double = 1.0,
    val slot: SupplementSlot = SupplementSlot.breakfast,
    val remaining: Int? = null,
    val active: Boolean = true,
    val nutrition: Nutrition? = null,
    val note: String = ""
)

@Serializable
enum class IntakeStatus { taken, skipped, missed }

@Serializable
data class IntakeLog(
    val date: String = Day.today,
    val supplementId: String,
    val status: IntakeStatus = IntakeStatus.taken
)

data class SupplementConflict(
    val slot: SupplementSlot,
    val nutrientA: String,
    val nutrientB: String,
    val suppNameA: String,
    val suppNameB: String,
    val suggestedSlot: SupplementSlot,
    val messageZh: String,
    val messageEn: String
)

object SupplementRules {
    /** 12 种核心营养素每日耐受上限 UL */
    val ulMap: Map<String, Pair<Double, String>> = mapOf(
        "vitD" to (4000.0 to "IU"),
        "iron" to (45.0 to "mg"),
        "calcium" to (2500.0 to "mg"),
        "magnesium" to (350.0 to "mg"),
        "zinc" to (40.0 to "mg"),
        "vitC" to (2000.0 to "mg"),
        "folate" to (1000.0 to "μg"),
        "b6" to (100.0 to "mg"),
        "vitA" to (3000.0 to "μg")
    )

    private val conflictPairs = listOf(
        Triple("iron", "calcium", SupplementSlot.bedtime),
        Triple("iron", "zinc", SupplementSlot.dinner),
        Triple("calcium", "zinc", SupplementSlot.dinner)
    )

    fun detectConflicts(supplements: List<Supplement>): List<SupplementConflict> {
        val active = supplements.filter { it.active }
        val bySlot = active.groupBy { it.slot }
        val result = mutableListOf<SupplementConflict>()
        for ((slot, list) in bySlot) {
            for ((a, b, prefSlot) in conflictPairs) {
                val sa = list.firstOrNull { s -> s.nutrients.any { it.key == a } || inferKey(s.name) == a }
                val sb = list.firstOrNull { s -> s.id != sa?.id && (s.nutrients.any { it.key == b } || inferKey(s.name) == b) }
                if (sa != null && sb != null) {
                    val alt = if (slot == prefSlot) {
                        if (prefSlot == SupplementSlot.bedtime) SupplementSlot.lunch else SupplementSlot.bedtime
                    } else prefSlot
                    result += SupplementConflict(
                        slot = slot,
                        nutrientA = a,
                        nutrientB = b,
                        suppNameA = sa.name,
                        suppNameB = sb.name,
                        suggestedSlot = alt,
                        messageZh = "${sa.name} 与 ${sb.name} 同服可能影响吸收，建议把 ${sb.name} 移至${alt.label(true)}",
                        messageEn = "${sa.name} & ${sb.name} may compete for absorption; move ${sb.name} to ${alt.label(false)}"
                    )
                }
            }
        }
        return result
    }

    fun inferKey(name: String): String? {
        val l = name.lowercase(Locale.US)
        return when {
            l.contains("铁") || l.contains("iron") -> "iron"
            l.contains("钙") || l.contains("calcium") -> "calcium"
            l.contains("锌") || l.contains("zinc") -> "zinc"
            l.contains("镁") || l.contains("magnesium") -> "magnesium"
            l.contains("d3") || l.contains("维生素d") || l.contains("vit d") -> "vitD"
            l.contains("维生素c") || l.contains("维c") || l.contains("vit c") -> "vitC"
            l.contains("鱼油") || l.contains("fish oil") || l.contains("omega") -> "fishOil"
            l.contains("肌酸") || l.contains("creatine") -> "creatine"
            else -> null
        }
    }

    fun presetNutritionForSupplement(name: String): Nutrition? {
        val l = name.lowercase(Locale.US)
        return when {
            l.contains("增肌粉") || l.contains("mass gainer") -> Nutrition(380.0, 30.0, 2.0, 60.0)
            l.contains("蛋白粉") || l.contains("乳清") || l.contains("酪蛋白") || l.contains("whey") || l.contains("casein") ->
                Nutrition(120.0, 24.0, 1.5, 3.0)
            l.contains("鱼油") || l.contains("fish oil") || l.contains("omega") -> Nutrition(18.0, 0.0, 2.0, 0.0)
            else -> null
        }
    }
}

object FoodArtMapper {
    fun drawableFor(name: String): Int {
        val l = name.lowercase(Locale.US)
        return when {
            l.contains("蛋") && !l.contains("蛋白粉") && !l.contains("蛋白棒") || l.contains("egg") -> R.drawable.food_egg
            l.contains("蛋白粉") || l.contains("乳清") || l.contains("whey") || l.contains("protein") -> R.drawable.food_protein
            l.contains("米饭") || l.contains("糙米") || l.contains("饭") || l.contains("rice") -> R.drawable.food_rice
            l.contains("鸡") || l.contains("chicken") || l.contains("鸭") -> R.drawable.food_chicken
            l.contains("牛") || l.contains("beef") || l.contains("steak") -> R.drawable.food_beef
            l.contains("猪") || l.contains("排骨") || l.contains("pork") -> R.drawable.food_pork
            l.contains("鱼") || l.contains("虾") || l.contains("三文鱼") || l.contains("seafood") || l.contains("salmon") -> R.drawable.food_seafood
            l.contains("燕麦") || l.contains("麦片") || l.contains("oat") -> R.drawable.food_oats
            l.contains("面包") || l.contains("吐司") || l.contains("馒头") || l.contains("包子") || l.contains("bread") -> R.drawable.food_bread
            l.contains("面") || l.contains("粉") || l.contains("意面") || l.contains("noodle") || l.contains("pasta") -> R.drawable.food_noodle
            l.contains("奶") || l.contains("酸奶") || l.contains("milk") || l.contains("yogurt") -> R.drawable.food_dairy
            l.contains("芝士") || l.contains("奶酪") || l.contains("cheese") -> R.drawable.food_cheese
            l.contains("豆腐") || l.contains("豆浆") || l.contains("毛豆") || l.contains("soy") || l.contains("tofu") -> R.drawable.food_soy
            l.contains("西兰花") || l.contains("花菜") || l.contains("broccoli") -> R.drawable.food_cruciferous
            l.contains("生菜") || l.contains("菠菜") || l.contains("青菜") || l.contains("油麦菜") || l.contains("spinach") -> R.drawable.food_leafy
            l.contains("瓜") || l.contains("椒") || l.contains("番茄") || l.contains("西红柿") || l.contains("萝卜") || l.contains("土豆") || l.contains("红薯") || l.contains("玉米") -> R.drawable.food_veggie
            l.contains("苹果") || l.contains("香蕉") || l.contains("蓝莓") || l.contains("橙") || l.contains("果") || l.contains("banana") || l.contains("apple") -> R.drawable.food_fruit
            l.contains("坚果") || l.contains("核桃") || l.contains("杏仁") || l.contains("花生") || l.contains("nut") -> R.drawable.food_nuts
            l.contains("咖啡") || l.contains("茶") || l.contains("饮") || l.contains("可乐") || l.contains("drink") -> R.drawable.food_drink
            l.contains("补剂") || l.contains("胶囊") || l.contains("肌酸") || l.contains("维生素") -> R.drawable.food_capsule
            l.contains("饼干") || l.contains("薯片") || l.contains("蛋白棒") || l.contains("零食") || l.contains("bar") -> R.drawable.food_snack
            else -> R.drawable.food_plate
        }
    }
}
