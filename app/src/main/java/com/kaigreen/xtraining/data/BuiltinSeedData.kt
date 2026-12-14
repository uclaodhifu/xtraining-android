package com.kaigreen.xtraining.data

import com.kaigreen.xtraining.model.*
import java.util.Locale

/**
 * 离线兜底内置数据（常见健身食物库、国内外健美赛事、渐进超负荷顶刊参考文献）
 * 联网后会自动由 EventsCDN 增量刷新
 */
object BuiltinSeedData {
    val builtinFoods: List<BuiltinFood> = listOf(
        BuiltinFood("chicken_breast_raw", "鸡胸肉（生）", listOf("鸡胸", "鸡肉"), "Chicken Breast (Raw)", 133.0, 24.6, 2.5, 0.6, 55.0, "块", 150.0),
        BuiltinFood("chicken_breast_cooked", "鸡胸肉（水煮/煎）", listOf("熟鸡胸", "鸡胸肉"), "Chicken Breast (Cooked)", 165.0, 31.0, 3.6, 0.0, 74.0, "块", 150.0),
        BuiltinFood("rice_cooked", "白米饭（熟）", listOf("米饭", "大米饭"), "White Rice (Cooked)", 116.0, 2.6, 0.3, 25.9, 2.0, "碗", 150.0),
        BuiltinFood("brown_rice", "糙米饭（熟）", listOf("杂粮饭", "糙米"), "Brown Rice (Cooked)", 111.0, 2.6, 0.9, 23.0, 5.0, "碗", 150.0),
        BuiltinFood("egg_whole", "鸡蛋（全蛋）", listOf("水煮蛋", "煎蛋"), "Whole Egg", 144.0, 13.3, 8.8, 2.8, 131.0, "个", 50.0),
        BuiltinFood("egg_white", "鸡蛋白", listOf("蛋清"), "Egg White", 52.0, 10.9, 0.2, 0.7, 166.0, "个", 33.0),
        BuiltinFood("beef_lean", "牛腱肉/瘦牛肉", listOf("牛肉", "牛排"), "Lean Beef", 143.0, 24.4, 4.2, 0.0, 62.0, "份", 150.0),
        BuiltinFood("salmon", "三文鱼", listOf("挪威三文鱼"), "Salmon", 208.0, 20.4, 13.4, 0.0, 59.0, "块", 120.0),
        BuiltinFood("shrimp", "基围虾/虾仁", listOf("虾", "大虾"), "Shrimp", 93.0, 20.6, 0.8, 0.5, 165.0, "份", 100.0),
        BuiltinFood("pork_tenderloin", "猪里脊", listOf("瘦猪肉"), "Pork Tenderloin", 143.0, 20.2, 6.2, 1.5, 59.0, "份", 100.0),
        BuiltinFood("whey_protein", "乳清蛋白粉", listOf("蛋白粉", "whey"), "Whey Protein Powder", 390.0, 78.0, 5.0, 8.0, 220.0, "勺", 30.0),
        BuiltinFood("oats", "即食燕麦片", listOf("燕麦", "麦片"), "Rolled Oats", 377.0, 13.2, 6.5, 67.7, 6.0, "份", 40.0),
        BuiltinFood("sweet_potato", "红薯（蒸/烤）", listOf("地瓜", "番薯"), "Sweet Potato", 86.0, 1.6, 0.1, 20.1, 36.0, "个", 180.0),
        BuiltinFood("corn", "甜玉米（煮）", listOf("玉米棒"), "Sweet Corn", 106.0, 4.0, 1.2, 22.8, 1.0, "根", 160.0),
        BuiltinFood("whole_wheat_bread", "全麦吐司面包", listOf("全麦面包", "吐司"), "Whole Wheat Bread", 247.0, 10.5, 3.2, 43.0, 420.0, "片", 40.0),
        BuiltinFood("banana", "香蕉", listOf("大蕉"), "Banana", 89.0, 1.1, 0.3, 22.8, 1.0, "根", 120.0),
        BuiltinFood("apple", "苹果", listOf("红富士"), "Apple", 52.0, 0.3, 0.2, 13.8, 1.0, "个", 180.0),
        BuiltinFood("blueberry", "蓝莓", listOf("莓果"), "Blueberries", 57.0, 0.7, 0.3, 14.5, 1.0, "盒", 125.0),
        BuiltinFood("broccoli", "西兰花", listOf("绿花菜"), "Broccoli", 34.0, 2.8, 0.4, 6.6, 33.0, "份", 150.0),
        BuiltinFood("spinach", "菠菜", listOf("青菜"), "Spinach", 23.0, 2.9, 0.4, 3.6, 79.0, "份", 150.0),
        BuiltinFood("milk_whole", "纯牛奶（全脂）", listOf("牛奶"), "Whole Milk", 62.0, 3.2, 3.5, 4.8, 44.0, "盒", 250.0),
        BuiltinFood("milk_skim", "脱脂纯牛奶", listOf("脱脂奶"), "Skim Milk", 34.0, 3.4, 0.1, 4.9, 45.0, "盒", 250.0),
        BuiltinFood("greek_yogurt", "无糖希腊酸奶", listOf("酸奶", "希腊酸奶"), "Greek Yogurt (Plain)", 59.0, 10.0, 0.4, 3.6, 36.0, "杯", 150.0),
        BuiltinFood("tofu_firm", "北豆腐/老豆腐", listOf("豆腐"), "Firm Tofu", 98.0, 12.2, 4.8, 1.5, 7.0, "块", 150.0),
        BuiltinFood("soy_milk", "无糖豆浆", listOf("豆浆"), "Unsweetened Soy Milk", 31.0, 3.0, 1.6, 1.2, 10.0, "杯", 300.0),
        BuiltinFood("almonds", "原味杏仁/巴旦木", listOf("坚果", "巴旦木"), "Almonds", 579.0, 21.2, 49.9, 21.6, 1.0, "把", 20.0),
        BuiltinFood("peanut_butter", "无糖花生酱", listOf("花生酱"), "Peanut Butter", 588.0, 25.0, 50.0, 20.0, 17.0, "勺", 16.0),
        BuiltinFood("avocado", "牛油果", listOf("鳄梨"), "Avocado", 160.0, 2.0, 14.7, 8.5, 7.0, "半个", 75.0),
        BuiltinFood("pasta_cooked", "意大利面（熟）", listOf("意面"), "Pasta (Cooked)", 131.0, 5.0, 1.1, 25.0, 1.0, "碗", 180.0),
        BuiltinFood("protein_bar", "蛋白棒", listOf("能量棒"), "Protein Bar", 350.0, 32.0, 10.0, 34.0, 320.0, "根", 60.0),
        BuiltinFood("americano", "美式咖啡（无糖）", listOf("黑咖啡", "冰美式"), "Black Coffee / Americano", 2.0, 0.1, 0.0, 0.3, 5.0, "杯", 350.0),
        BuiltinFood("mantou", "白馒头", listOf("馒头"), "Steamed Bun", 223.0, 7.0, 1.1, 47.0, 165.0, "个", 100.0),
        BuiltinFood("potato", "土豆（蒸/煮）", listOf("马铃薯"), "Potato (Boiled)", 81.0, 2.0, 0.1, 18.0, 5.0, "个", 180.0),
        BuiltinFood("tuna_water", "水浸金枪鱼罐头", listOf("金枪鱼"), "Tuna in Water", 109.0, 25.5, 0.8, 0.0, 320.0, "罐", 140.0),
        BuiltinFood("cottage_cheese", "茅屋奶酪/干酪", listOf("低脂芝士"), "Cottage Cheese", 98.0, 11.1, 4.3, 3.4, 364.0, "份", 100.0)
    )

    fun searchFoods(query: String, foods: List<BuiltinFood>): List<BuiltinFood> {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return foods
        return foods.mapNotNull { f ->
            val nameL = f.name.lowercase(Locale.US)
            val enL = f.en?.lowercase(Locale.US) ?: ""
            val aliasesL = f.alias?.map { it.lowercase(Locale.US) } ?: emptyList()
            val tier = when {
                nameL.startsWith(q) -> 0
                nameL.contains(q) -> 1
                enL.contains(q) || aliasesL.any { it.contains(q) } -> 2
                else -> return@mapNotNull null
            }
            tier to f
        }.sortedWith(compareBy<Pair<Int, BuiltinFood>> { it.first }
            .thenBy { it.second.name.length }
            .thenBy { it.second.name }
        ).map { it.second }
    }

    val fallbackEvents: List<RaceEvent> = listOf(
        RaceEvent(
            id = "arnold-classic-2027",
            date = "2027-03-04",
            end = "2027-03-07",
            name = "2027 阿诺德传统赛 · 哥伦布",
            en = "2027 Arnold Classic Columbus",
            city = "哥伦布",
            country = "美国",
            org = "Arnold",
            level = "IFBB 职业赛",
            divs = "男子传统健美、古典健体、男子健体、比基尼",
            desc = "全球仅次于奥赛的顶级职业健美盛会。",
            url = "https://www.arnoldsports.com/",
            region = "world",
            lt = "12:00",
            tz = -5.0,
            est = true
        ),
        RaceEvent(
            id = "hj-spring-2027",
            date = "2027-04-18",
            end = "2027-04-19",
            name = "寰际中国职业资格赛 · 上海站",
            en = "Huanji China Pro Qualifier Shanghai",
            city = "上海",
            country = "中国",
            org = "寰际",
            level = "IFBB 资格赛",
            divs = "古典健体、男子健体、传统健美、比基尼",
            desc = "国内高规格 IFBB Pro 职业卡争夺战。",
            dy = "寰际中国职业赛",
            dyHome = "https://v.douyin.com/scMabjewGuw/",
            url = "https://open.musclegame.cn/",
            region = "cn",
            time = "10:00",
            est = true
        ),
        RaceEvent(
            id = "olympia-2027",
            date = "2027-10-08",
            end = "2027-10-11",
            name = "2027 奥林匹亚先生大赛",
            en = "2027 Mr. Olympia",
            city = "拉斯维加斯",
            country = "美国",
            org = "Olympia",
            level = "奥赛",
            divs = "男子公开组、212、古典健体、男子健体、比基尼",
            desc = "世界健美最高殿堂。",
            url = "https://mrolympia.com/",
            region = "world",
            lt = "18:00",
            tz = -7.0,
            est = true
        ),
        RaceEvent(
            id = "hj-bj-pro-2026",
            date = "2026-12-13",
            end = "2026-12-13",
            name = "寰际中国职业赛 · 北京站",
            en = "Huanji China Pro Beijing",
            city = "北京",
            country = "中国",
            org = "寰际",
            level = "IFBB 职业赛",
            divs = "古典健体、男子健体、比基尼",
            desc = "2026 年末北京职业赛收官站。",
            dy = "寰际中国职业赛 北京站",
            dyHome = "https://v.douyin.com/scMabjewGuw/",
            url = "https://open.musclegame.cn/",
            region = "cn",
            time = "10:00"
        )
    )

    val fallbackScience: ScienceDoc = ScienceDoc(
        updated = "2026-11-27",
        refs = listOf(
            ScienceRef("2026", "Phillips SM, et al. Resistance training volume & progression for hypertrophy.", "Med Sci Sports Exerc, 2026", "https://pubmed.ncbi.nlm.nih.gov/"),
            ScienceRef("2025", "Pelland JC, et al. The resistance training dose-response meta-regression.", "Sports Medicine, 2025", "https://pubmed.ncbi.nlm.nih.gov/"),
            ScienceRef("2024", "Robinson ZP, et al. Proximity to failure and muscular hypertrophy.", "Sports Medicine, 2024", "https://pubmed.ncbi.nlm.nih.gov/"),
            ScienceRef("2023", "Wolf M, et al. Partial vs full range of motion & lengthened partials.", "Int J Strength Cond, 2023", "https://pubmed.ncbi.nlm.nih.gov/"),
            ScienceRef("2022", "Plotkin D, et al. Progressive overload via load vs repetitions.", "PeerJ, 2022", "https://pubmed.ncbi.nlm.nih.gov/"),
            ScienceRef("2021", "Schoenfeld BJ, et al. Loading recommendations for muscle strength & hypertrophy.", "Sports, 2021", "https://pubmed.ncbi.nlm.nih.gov/")
        ),
        rules = ScienceRules()
    )
}
