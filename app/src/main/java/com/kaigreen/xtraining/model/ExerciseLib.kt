package com.kaigreen.xtraining.model

import java.util.Locale

data class ExerciseInfo(
    val part: String,
    val name: String,
    val enName: String,
    val secondary: List<String>,
    val equipmentZh: String,
    val equipmentEn: String,
    val cuesZh: String,
    val cuesEn: String
) {
    fun displayName(isChinese: Boolean): String = if (isChinese) name else enName
    fun equipment(isChinese: Boolean): String = if (isChinese) equipmentZh else equipmentEn
    fun cues(isChinese: Boolean): String = if (isChinese) cuesZh else cuesEn
}

/**
 * 40 个内置标准动作要领库（与 iOS ExerciseLib.swift 完全同步）
 */
object ExerciseLib {
    val all: List<ExerciseInfo> = listOf(
        // 胸 (7)
        ExerciseInfo("胸", "卧推", "Bench Press", listOf("肩", "手臂"), "杠铃 · 平凳", "Barbell · Flat Bench", "眼在杠下、脚踩实、肩胛后下收紧，落乳头下沿小臂垂直推起；肘约45°不离臀。", "Eyes under bar, feet planted, retract scapula, lower to lower chest and press straight up."),
        ExerciseInfo("胸", "上斜卧推", "Incline Bench Press", listOf("肩", "手臂"), "杠铃/哑铃 · 上斜凳 30°", "Barbell/DB · 30° Incline", "凳调30°，落锁骨下推至近直；太陡变练肩，下放控2秒。", "Set bench to 30°, lower to upper chest below collarbone with a 2s eccentric."),
        ExerciseInfo("胸", "哑铃卧推", "Dumbbell Bench Press", listOf("肩", "手臂"), "哑铃 · 平凳", "Dumbbells · Flat Bench", "大腿助力送上，落胸两侧充分拉伸，上推微内合；行程大先轻重量。", "Kick dumbbells up with thighs, stretch deep at chest level, press smoothly without clanking."),
        ExerciseInfo("胸", "蝴蝶机夹胸", "Pec Deck Fly", listOf("肩"), "蝴蝶机", "Pec Deck Machine", "把手与胸同高，肘微屈固定抱树内合，顶峰停1秒慢开；勿过度超身体平面。", "Align handles with chest, keep soft elbows, squeeze for 1s at peak contraction."),
        ExerciseInfo("胸", "双杠臂屈伸", "Chest Dip", listOf("手臂", "肩"), "双杠", "Parallel Bars", "微前倾下放至大臂平行地面推起；前倾偏胸、直立偏三头，肩不适勿太深。", "Lean slightly forward, descend until upper arms are parallel to floor, press back up."),
        ExerciseInfo("胸", "绳索夹胸", "Cable Crossover", listOf("肩"), "龙门架", "Cable Station", "高位滑轮前进一步，微屈肘向前下方合拢至腹前；上身稳勿晃。", "Step forward from high pulleys, bring hands together in front of torso with steady posture."),
        ExerciseInfo("胸", "俯卧撑", "Push-Up", listOf("手臂", "肩"), "徒手", "Bodyweight", "手略宽于肩身体成直线，下放近地面推起；收紧腹臀勿塌腰。", "Hands slightly wider than shoulders, brace core and glutes, lower chest near floor."),

        // 肩 (6)
        ExerciseInfo("肩", "推举", "Overhead Press", listOf("手臂"), "杠铃", "Barbell", "站立杠置锁骨前，收腹夹臀垂直推过头顶头前穿；勿后仰借力。", "Bar on front delts, brace core and glutes, press vertically overhead and push head through."),
        ExerciseInfo("肩", "哑铃推举", "Dumbbell Shoulder Press", listOf("手臂"), "哑铃 · 凳子", "Dumbbells · Bench", "坐直哑铃耳侧上推近直慢放；背靠稳勿过度反弓腰。", "Sit upright with back supported, press dumbbells from ear level smoothly without arching."),
        ExerciseInfo("肩", "侧平举", "Lateral Raise", emptyList(), "哑铃", "Dumbbells", "站立微屈肘向两侧抬至肩高停一下慢放；肘带动、轻重勿耸肩。", "Lead with elbows out to shoulder height, pause briefly, control down without shrugging."),
        ExerciseInfo("肩", "面拉", "Face Pull", listOf("背"), "绳索", "Cable Rope", "脸高滑轮反握拉向面部，肘高于腕并外分夹肩胛；练后束肩袖重控制。", "Pull rope to face height, keep elbows high and externally rotate at the finish."),
        ExerciseInfo("肩", "反向飞鸟", "Reverse Fly", listOf("背"), "哑铃/蝴蝶机", "Dumbbells / Reverse Pec Deck", "俯身或反坐蝴蝶机，微屈肘外展与身平齐慢回；勿用背夹，感肩后侧。", "Sweep arms wide with soft elbows, focus on rear delts rather than squeezing traps."),
        ExerciseInfo("肩", "前平举", "Front Raise", emptyList(), "哑铃/杠铃片", "Dumbbell / Plate", "站立大腿前微屈臂前抬至肩高慢放；推类多则少练。", "Raise weight in front of body to shoulder height with controlled lowering."),

        // 背 (8)
        ExerciseInfo("背", "引体向上", "Pull-Up", listOf("手臂"), "单杠", "Pull-Up Bar", "握略宽于肩，先下沉肩胛用背拉至下巴过杠控放；勿荡身，可借助力。", "Depress scapula first, pull chest toward bar without swinging, lower under control."),
        ExerciseInfo("背", "高位下拉", "Lat Pulldown", listOf("手臂"), "下拉器械", "Lat Pulldown Machine", "压实大腿宽握挺胸，拉杆至锁骨慢放拉长；手为钩、肘往下后带。", "Lock thighs under pad, pull bar to upper chest driving elbows down and slightly back."),
        ExerciseInfo("背", "杠铃划船", "Barbell Row", listOf("手臂"), "杠铃", "Barbell", "俯身约45°背直微屈膝，拉向肚脐顶峰挤压慢放；腰中立勿弓背。", "Hinge ~45° with neutral spine, row barbell toward navel and squeeze lats."),
        ExerciseInfo("背", "坐姿划船", "Seated Cable Row", listOf("手臂"), "划船器械", "Seated Row Cable", "坐直踩稳拉向腹部夹肩胛慢伸直；上身稳勿前后摇。", "Sit tall, pull handle to lower torso squeezing shoulder blades without rocking."),
        ExerciseInfo("背", "硬拉", "Deadlift", listOf("腿"), "杠铃", "Barbell", "脚与髋宽杠贴小腿，屈髋膝抓杠挺背蹬地贴腿拉起；全程中立勿顶端后仰。", "Bar over mid-foot, brace hard, push floor away keeping bar close to shins; lock out tall."),
        ExerciseInfo("背", "单臂哑铃划船", "Single-Arm Dumbbell Row", listOf("手臂"), "哑铃 · 平凳", "Dumbbell · Bench", "一手一膝撑凳背平，哑铃拉向髋部慢放；往髋拉更练背阔。", "Support with one hand/knee on bench, arc dumbbell back toward hip to engage lats."),
        ExerciseInfo("背", "单臂下拉", "Single-Arm Lat Pulldown", listOf("手臂"), "绳索", "Cable", "单手握把侧对/面对器械，肘往下往身侧拉慢回；适合找背阔体感。", "Drive elbow down toward hip on a single cable for strong lat stretch and contraction."),
        ExerciseInfo("背", "T杠划船", "T-Bar Row", listOf("手臂"), "T 杠", "T-Bar", "跨杠俯身挺背拉向胸腹间慢放；窄握偏中背、宽握偏上背。", "Straddle bar with flat back, pull to lower chest; neutral grip targets mid-back."),

        // 腿 (8)
        ExerciseInfo("腿", "深蹲", "Squat", listOf("背"), "杠铃 · 深蹲架", "Barbell · Rack", "杠置斜方肌略宽肩脚微外展，吸气收腹蹲至大腿平行蹬起；膝脚同向脚跟不离地。", "Brace core, sit between hips to parallel or below, track knees over toes, drive through full foot."),
        ExerciseInfo("腿", "腿举", "Leg Press", emptyList(), "腿举机", "Leg Press Machine", "背臀贴 pad 脚放踏板中，下放近90°蹬回不锁膝；脚高偏臀后、脚低偏股四。", "Keep lower back pressed against pad, lower sled smoothly, press without locking knees."),
        ExerciseInfo("腿", "罗马尼亚硬拉", "Romanian Deadlift", listOf("背"), "杠铃/哑铃", "Barbell / Dumbbells", "站立微屈膝屈髋后送臀，杠沿腿下滑至腘绳肌拉伸夹臀起；练臀腿后侧非腰。", "Soft knees, push hips straight back sliding bar down thighs until hamstring stretch, drive hips through."),
        ExerciseInfo("腿", "臀推", "Hip Thrust", emptyList(), "杠铃 · 平凳", "Barbell · Bench", "上背靠凳杠放髋部，脚踩实推至身体直线顶峰夹臀1秒；微收下巴勿挺腰。", "Upper back on bench, tuck chin, drive hips to full extension and squeeze glutes for 1s."),
        ExerciseInfo("腿", "腿弯举", "Leg Curl", emptyList(), "腿弯举机", "Leg Curl Machine", "垫压踝上屈膝勾向臀部慢放回；控制离心速度。", "Align knee with pivot, curl pad smoothly toward glutes, resist slowly on the return."),
        ExerciseInfo("腿", "腿屈伸", "Leg Extension", emptyList(), "腿屈伸机", "Leg Extension Machine", "垫在踝前伸膝抬直顶峰停1秒慢放；膝不适减重减幅。", "Extend knees to full contraction, pause 1s at top, lower slowly under control."),
        ExerciseInfo("腿", "保加利亚分腿蹲", "Bulgarian Split Squat", emptyList(), "哑铃 · 凳子", "Dumbbells · Bench", "后脚背放凳前脚大步，下沉至前大腿近水平前脚蹬起；前倾偏臀直立偏股四。", "Rear foot elevated, drop straight down until front thigh is parallel, drive through front foot."),
        ExerciseInfo("腿", "提踵", "Calf Raise", emptyList(), "器械/台阶", "Machine / Step", "前脚掌站台阶边，脚跟充分下放再踮最高停1秒；全程幅度勿借弹力。", "Full stretch at bottom with brief pause, press onto balls of feet and squeeze at top."),

        // 手臂 (5)
        ExerciseInfo("手臂", "二头弯举", "Bicep Curl", emptyList(), "杠铃/哑铃", "Barbell / Dumbbells", "站立掌心向前大臂贴身，屈肘举至肩前慢放全伸；勿甩身大臂勿前移。", "Pin elbows at sides, curl smoothly to shoulder height, lower to full extension without swinging."),
        ExerciseInfo("手臂", "锤式弯举", "Hammer Curl", emptyList(), "哑铃", "Dumbbells", "掌心相对握铃屈肘举至肩前慢放；兼练肱肌小臂增粗。", "Keep neutral palms-in grip, curl smoothly to target brachialis and forearms."),
        ExerciseInfo("手臂", "三头下压", "Triceps Pushdown", emptyList(), "绳索", "Cable", "面龙门架大臂贴身，伸肘压至大腿前慢回小臂平行；只动小臂。", "Lock upper arms to sides, extend elbows completely downward and control upward return."),
        ExerciseInfo("手臂", "窄距卧推", "Close-Grip Bench Press", listOf("胸"), "杠铃 · 平凳", "Barbell · Flat Bench", "与肩同宽握距落胸下，肘贴身推起；握过窄伤腕。", "Grip shoulder-width, tuck elbows close to torso, lower to lower chest and press."),
        ExerciseInfo("手臂", "过头臂屈伸", "Overhead Triceps Extension", emptyList(), "哑铃/绳索", "Dumbbell / Cable", "举过头顶屈肘放脑后伸肘推回；拉伸位练三头长头。", "Keep elbows pointing up, stretch long head behind head, extend smoothly overhead."),

        // 腹肌 (6)
        ExerciseInfo("腹肌", "卷腹", "Crunch", emptyList(), "徒手 · 垫子", "Bodyweight · Mat", "仰卧屈膝手置耳侧，腹发力抬肩胛离地停1秒慢放；勿拉脖子下巴留一拳。", "Curl shoulder blades off mat using abs without pulling neck; pause 1s at top."),
        ExerciseInfo("腹肌", "悬垂举腿", "Hanging Leg Raise", emptyList(), "单杠", "Pull-Up Bar", "抓杠悬垂收腹举腿至水平或更高慢放不晃；卷骨盆才练下腹。", "Hang steady, curl pelvis upward as legs rise to horizontal or higher without swinging."),
        ExerciseInfo("腹肌", "平板支撑", "Plank", listOf("肩"), "徒手 · 垫子", "Bodyweight · Mat", "小臂撑地肘在肩正下身体直线收腹夹臀；塌腰撅臀即停重质量。", "Elbows under shoulders, squeeze glutes and brace core in a straight line."),
        ExerciseInfo("腹肌", "健腹轮", "Ab Wheel Rollout", listOf("背", "肩"), "健腹轮", "Ab Wheel", "跪姿握轮收腹缓推至可控最远收回；勿塌腰初期推短。", "Tuck pelvis slightly, roll out under full control without sagging lower back."),
        ExerciseInfo("腹肌", "绳索卷腹", "Cable Crunch", emptyList(), "绳索", "Cable Rope", "跪龙门架前握绳置头两侧，卷脊柱肘向大腿带慢回；非屁股后坐。", "Kneel with hips fixed, flex spine bringing elbows toward thighs using abs."),
        ExerciseInfo("腹肌", "俄罗斯转体", "Russian Twist", emptyList(), "徒手/哑铃", "Bodyweight / Dumbbell", "坐姿微后仰脚离地/踩地，上身左右转动左右算一次；转胸口非甩手。", "Lean back slightly with braced core, rotate torso smoothly side to side.")
    )

    fun find(name: String): ExerciseInfo? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase(Locale.US)
        val mapped = DataVocab.englishToChineseExercise[lower]
        if (mapped != null) {
            all.firstOrNull { it.name == mapped }?.let { return it }
        }
        all.firstOrNull { it.name == trimmed || it.enName.equals(trimmed, ignoreCase = true) }?.let { return it }
        return all.firstOrNull {
            trimmed.contains(it.name) || it.name.contains(trimmed) ||
                lower.contains(it.enName.lowercase(Locale.US)) || it.enName.lowercase(Locale.US).contains(lower)
        }
    }
}

object DataVocab {
    private val partEn = mapOf(
        "胸" to "Chest",
        "肩" to "Shoulders",
        "背" to "Back",
        "腿" to "Legs",
        "手臂" to "Arms",
        "腹肌" to "Abs",
        "有氧" to "Cardio",
        "休息" to "Rest Day",
        "休息日" to "Rest Day"
    )

    val englishToChineseExercise: Map<String, String> = buildMap {
        ExerciseLib.all.forEach { put(it.enName.lowercase(Locale.US), it.name) }
        put("bench", "卧推")
        put("barbell bench", "卧推")
        put("barbell bench press", "卧推")
        put("incline bench", "上斜卧推")
        put("db bench", "哑铃卧推")
        put("pec deck", "蝴蝶机夹胸")
        put("dip", "双杠臂屈伸")
        put("dips", "双杠臂屈伸")
        put("ohp", "推举")
        put("shoulder press", "推举")
        put("pullup", "引体向上")
        put("pull-up", "引体向上")
        put("pulldown", "高位下拉")
        put("rdl", "罗马尼亚硬拉")
        put("squat", "深蹲")
        put("deadlift", "硬拉")
        put("curl", "二头弯举")
        put("tricep pushdown", "三头下压")
        put("running", "跑步")
        put("walking", "快走")
        put("cycling", "单车")
        put("swimming", "游泳")
    }

    fun partLabel(part: String, isChinese: Boolean): String =
        if (isChinese) part else (partEn[part] ?: part)

    fun partsJoined(parts: List<String>, separator: String, isChinese: Boolean): String =
        parts.joinToString(separator) { partLabel(it, isChinese) }

    fun exerciseDisplayName(name: String, isChinese: Boolean): String {
        if (isChinese) return name
        return ExerciseLib.find(name)?.enName ?: name
    }

    fun moodLabel(mood: Int?, isChinese: Boolean): String = when (mood) {
        0 -> if (isChinese) "很累" else "Exhausted"
        1 -> if (isChinese) "一般" else "Meh"
        2 -> if (isChinese) "还行" else "Okay"
        3 -> if (isChinese) "不错" else "Good"
        4 -> if (isChinese) "爆表" else "On Fire"
        else -> if (isChinese) "未选" else "None"
    }

    private val cityEnglishMap: Map<String, String> = mapOf(
        "北京" to "Beijing", "上海" to "Shanghai", "广州" to "Guangzhou", "深圳" to "Shenzhen",
        "成都" to "Chengdu", "重庆" to "Chongqing", "西安" to "Xi'an", "武汉" to "Wuhan",
        "哈尔滨" to "Harbin", "沈阳" to "Shenyang", "长春" to "Changchun", "乌鲁木齐" to "Urumqi",
        "拉萨" to "Lhasa", "昆明" to "Kunming", "大理" to "Dali", "南宁" to "Nanning",
        "贵阳" to "Guiyang", "长沙" to "Changsha", "南昌" to "Nanchang", "杭州" to "Hangzhou",
        "南京" to "Nanjing", "合肥" to "Hefei", "福州" to "Fuzhou", "厦门" to "Xiamen",
        "郑州" to "Zhengzhou", "济南" to "Jinan", "青岛" to "Qingdao", "天津" to "Tianjin",
        "石家庄" to "Shijiazhuang", "太原" to "Taiyuan", "呼和浩特" to "Hohhot", "兰州" to "Lanzhou",
        "西宁" to "Xining", "银川" to "Yinchuan", "海口" to "Haikou", "三亚" to "Sanya",
        "台北" to "Taipei", "香港" to "Hong Kong", "澳门" to "Macau", "大连" to "Dalian",
        "苏州" to "Suzhou", "宁波" to "Ningbo", "东莞" to "Dongguan", "佛山" to "Foshan",
        "珠海" to "Zhuhai", "台湾" to "Taiwan", "衢州" to "Quzhou", "濮阳" to "Puyang",
        "东京" to "Tokyo", "首尔" to "Seoul", "新加坡" to "Singapore", "曼谷" to "Bangkok",
        "乌兰巴托" to "Ulaanbaatar", "大阪" to "Osaka", "河内" to "Hanoi", "马尼拉" to "Manila",
        "吉隆坡" to "Kuala Lumpur", "新德里" to "New Delhi", "迪拜" to "Dubai", "莫斯科" to "Moscow",
        "伦敦" to "London", "巴黎" to "Paris", "柏林" to "Berlin", "罗马" to "Rome",
        "纽约" to "New York", "洛杉矶" to "Los Angeles", "旧金山" to "San Francisco", "温哥华" to "Vancouver",
        "多伦多" to "Toronto", "悉尼" to "Sydney", "墨尔本" to "Melbourne", "圣保罗" to "São Paulo"
    )

    fun city(raw: String, isChinese: Boolean): String {
        val trimmed = raw.trim()
        if (isChinese || trimmed.isEmpty()) return trimmed
        cityEnglishMap[trimmed]?.let { return it }
        for ((zh, en) in cityEnglishMap) {
            if (trimmed.startsWith(zh)) return en
        }
        return trimmed
    }
}
