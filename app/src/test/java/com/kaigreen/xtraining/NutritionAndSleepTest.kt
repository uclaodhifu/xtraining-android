package com.kaigreen.xtraining

import com.kaigreen.xtraining.data.EventsCdn
import com.kaigreen.xtraining.data.NutritionOcrParser
import com.kaigreen.xtraining.data.SleepMerger
import com.kaigreen.xtraining.model.Supplement
import com.kaigreen.xtraining.model.SupplementRules
import com.kaigreen.xtraining.model.SupplementSlot
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 额外核心算法单测：GB 28050 配料表 OCR 正则、Open Food Facts 解析、睡眠并集去重、补剂冲突检测
 */
class NutritionAndSleepTest {

    @Test
    fun gb28050Ocr_convertsKjToKcal_normalizesPerServing_andExcludesTransFat() {
        val lines = listOf(
            "零糖乳清蛋白棒",
            "营养成分表",
            "项目 每份(50g) NRV%",
            "能量 837千焦 10%",
            "蛋白质 15.0克 25%",
            "脂肪 4.0克 7%",
            "饱和脂肪 1.2克",
            "反式脂肪 0克",
            "碳水化合物 18.0克 6%",
            "钠 120毫克 6%"
        )
        val res = NutritionOcrParser.parse(lines, isChinese = true)
        assertEquals("零糖乳清蛋白棒", res.guessedName)
        assertTrue(res.recognizedEnergy)
        assertEquals(50.0, res.basisGrams, 0.01)
        // 837 kJ / 4.184 ≈ 200 kcal per 50g -> 400 kcal per 100g
        assertEquals(400.0, res.per100.kcal, 1.0)
        assertEquals(30.0, res.per100.protein, 0.1)
        assertEquals(8.0, res.per100.fat, 0.1)
        assertEquals(36.0, res.per100.carb, 0.1)
        assertEquals(240.0, res.per100.sodiumMg ?: 0.0, 1.0)
    }

    @Test
    fun openFoodFactsParser_parsesKjFallbackAndServingUnit() {
        val offJson = """
            {
              "status": 1,
              "product": {
                "product_name": "Oat Milk",
                "product_name_zh": "燕麦奶",
                "brands": "Oatly, Other",
                "serving_size": "1 bottle 250ml",
                "serving_quantity": 250,
                "nutriments": {
                  "energy-kj_100g": 190,
                  "proteins_100g": 1.0,
                  "fat_100g": 1.5,
                  "carbohydrates_100g": 6.5,
                  "sodium_100g": 0.04
                }
              }
            }
        """.trimIndent()
        val parsed = EventsCdn.parseOpenFoodFactsJson(offJson, "7394376616501", isChinese = true)
        assertNotNull(parsed)
        val food = parsed!!.first
        assertEquals("Oatly 燕麦奶", food.name)
        assertEquals(45.0, food.per.kcal, 1.0)
        assertEquals("瓶", food.unitName)
        assertEquals(250.0, food.unitGrams ?: 0.0, 0.01)
        assertEquals(40.0, food.per.sodiumMg ?: 0.0, 0.1)
    }

    @Test
    fun sleepMerger_deduplicatesOverlappingPhoneAndWatchIntervals() {
        val zone = ZoneId.of("Asia/Shanghai")
        fun ms(day: Int, hour: Int, min: Int): Long =
            LocalDateTime.of(2026, 12, day, hour, min).atZone(zone).toInstant().toEpochMilli()

        // 手机记录 23:00-07:00 (8h)，手表同时记录 23:30-07:15 (重叠 7.5h) -> 并集总计应为 8h15m = 495 分钟
        val intervals = listOf(
            ms(13, 23, 0) to ms(14, 7, 0),
            ms(13, 23, 30) to ms(14, 7, 15)
        )
        val night = SleepMerger.mergeForNight("2026-12-14", intervals, zone)
        assertEquals(495, night.asleepMinutes)
    }

    @Test
    fun supplementConflict_detectsIronAndCalciumInSameSlot() {
        val list = listOf(
            Supplement(name = "补铁胶囊", slot = SupplementSlot.breakfast),
            Supplement(name = "柠檬酸钙", slot = SupplementSlot.breakfast)
        )
        val conflicts = SupplementRules.detectConflicts(list)
        assertEquals(1, conflicts.size)
        assertEquals(SupplementSlot.bedtime, conflicts[0].suggestedSlot)
    }
}
