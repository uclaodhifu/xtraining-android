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
    val cuesEn: String,
    val stepsZh: List<String> = emptyList(),
    val stepsEn: List<String> = emptyList(),
    val tipsZh: List<String> = emptyList(),
    val tipsEn: List<String> = emptyList(),
    val motionKey: String = ""
) {
    fun displayName(isChinese: Boolean): String = if (isChinese) name else enName
    fun equipment(isChinese: Boolean): String = if (isChinese) equipmentZh else equipmentEn
    fun cues(isChinese: Boolean): String = if (isChinese) cuesZh else cuesEn
    fun steps(isChinese: Boolean): List<String> = if (isChinese) stepsZh else stepsEn
    fun tips(isChinese: Boolean): List<String> = if (isChinese) tipsZh else tipsEn
}

/**
 * 40 个内置标准动作要领库（steps / tips 中英文与 iOS ExerciseLib.swift @ 8b58926 完全同步）
 */
object ExerciseLib {
    val all: List<ExerciseInfo> = listOf(
        ExerciseInfo(
            part = "胸",
            name = "卧推",
            enName = "Bench Press",
            secondary = listOf("肩", "手臂"),
            equipmentZh = "杠铃 · 平凳",
            equipmentEn = "Barbell · Flat Bench",
            cuesZh = "躺平，眼睛在杠下方，双脚踩实地面；握距比肩宽一拳，肩胛骨往后下收紧，胸挺起；吸气，杠慢慢落到乳头下沿，小臂保持垂直；脚蹬地，呼气把杠推回起点",
            cuesEn = "Lie flat with eyes under the bar and feet planted firmly on the floor. Grip slightly wider than shoulders, retract and depress shoulder blades, and lift your chest. Inhale and lower the bar under control to your lower chest while keeping forearms vertical. Drive through your feet and exhale as you press the bar back up.",
            stepsZh = listOf("躺平，眼睛在杠下方，双脚踩实地面", "握距比肩宽一拳，肩胛骨往后下收紧，胸挺起", "吸气，杠慢慢落到乳头下沿，小臂保持垂直", "脚蹬地，呼气把杠推回起点"),
            stepsEn = listOf("Lie flat with eyes under the bar and feet planted firmly on the floor.", "Grip slightly wider than shoulders, retract and depress shoulder blades, and lift your chest.", "Inhale and lower the bar under control to your lower chest while keeping forearms vertical.", "Drive through your feet and exhale as you press the bar back up."),
            tipsZh = listOf("手肘和身体大约 45°，别完全打开", "臀部不要离开凳子"),
            tipsEn = listOf("Keep elbows tucked at roughly 45° rather than flared straight out.", "Keep your glutes on the bench throughout the press."),
            motionKey = "bench"
        ),
        ExerciseInfo(
            part = "胸",
            name = "上斜卧推",
            enName = "Incline Bench Press",
            secondary = listOf("肩", "手臂"),
            equipmentZh = "杠铃/哑铃 · 上斜凳 30°",
            equipmentEn = "Barbell / Dumbbells · 30° Incline Bench",
            cuesZh = "凳子调到 30° 左右；肩胛收紧，杠落在锁骨下方；向上推到手臂接近伸直",
            cuesEn = "Set the bench to about a 30° incline. Retract your shoulder blades and lower the weight just below your collarbone. Press upward until your arms are nearly locked out.",
            stepsZh = listOf("凳子调到 30° 左右", "肩胛收紧，杠落在锁骨下方", "向上推到手臂接近伸直"),
            stepsEn = listOf("Set the bench to about a 30° incline.", "Retract your shoulder blades and lower the weight just below your collarbone.", "Press upward until your arms are nearly locked out."),
            tipsZh = listOf("角度太高会变成练肩", "下放控制 2 秒"),
            tipsEn = listOf("A steeper angle shifts the load onto your front delts.", "Control the lowering phase for about 2 seconds."),
            motionKey = "incline"
        ),
        ExerciseInfo(
            part = "胸",
            name = "哑铃卧推",
            enName = "Dumbbell Bench Press",
            secondary = listOf("肩", "手臂"),
            equipmentZh = "哑铃 · 平凳",
            equipmentEn = "Dumbbells · Flat Bench",
            cuesZh = "哑铃放大腿上，躺下时顺势送到胸前；掌心朝前，下放到胸两侧有拉伸感；向上推并稍微向内合拢",
            cuesEn = "Rest the dumbbells on your thighs and kick them up as you lie back. Lower the weights beside your chest until you feel a deep stretch. Press upward and slightly inward without banging the dumbbells together.",
            stepsZh = listOf("哑铃放大腿上，躺下时顺势送到胸前", "掌心朝前，下放到胸两侧有拉伸感", "向上推并稍微向内合拢"),
            stepsEn = listOf("Rest the dumbbells on your thighs and kick them up as you lie back.", "Lower the weights beside your chest until you feel a deep stretch.", "Press upward and slightly inward without banging the dumbbells together."),
            tipsZh = listOf("比杠铃行程更大，重量先轻一点"),
            tipsEn = listOf("Range of motion is greater than a barbell—start with a lighter weight."),
            motionKey = "dbbench"
        ),
        ExerciseInfo(
            part = "胸",
            name = "蝴蝶机夹胸",
            enName = "Pec Deck Fly",
            secondary = listOf("肩"),
            equipmentZh = "蝴蝶机",
            equipmentEn = "Pec Deck Machine",
            cuesZh = "座椅调到把手与胸同高；手肘微屈固定，像抱大树一样向内合拢；顶峰停 1 秒，慢慢打开",
            cuesEn = "Adjust the seat so the handles align with mid-chest. Keep a slight fixed bend in your elbows and bring the handles together in an arc. Squeeze for 1 second at the center, then open back under control.",
            stepsZh = listOf("座椅调到把手与胸同高", "手肘微屈固定，像抱大树一样向内合拢", "顶峰停 1 秒，慢慢打开"),
            stepsEn = listOf("Adjust the seat so the handles align with mid-chest.", "Keep a slight fixed bend in your elbows and bring the handles together in an arc.", "Squeeze for 1 second at the center, then open back under control."),
            tipsZh = listOf("打开时别超过身体平面太多，保护肩"),
            tipsEn = listOf("Don't let your arms drift too far behind your torso to protect your shoulders."),
            motionKey = "pecdeck"
        ),
        ExerciseInfo(
            part = "胸",
            name = "双杠臂屈伸",
            enName = "Chest Dip",
            secondary = listOf("手臂", "肩"),
            equipmentZh = "双杠",
            equipmentEn = "Dip Bars",
            cuesZh = "撑起身体，手臂伸直；身体略前倾，屈肘下放到大臂与地面平行；推回起点",
            cuesEn = "Support yourself on the parallel bars with arms extended. Lean your torso slightly forward and lower until your upper arms are parallel to the floor. Press back up to the starting position.",
            stepsZh = listOf("撑起身体，手臂伸直", "身体略前倾，屈肘下放到大臂与地面平行", "推回起点"),
            stepsEn = listOf("Support yourself on the parallel bars with arms extended.", "Lean your torso slightly forward and lower until your upper arms are parallel to the floor.", "Press back up to the starting position."),
            tipsZh = listOf("身体越前倾越练胸，越直越练三头", "肩不舒服就别放太深"),
            tipsEn = listOf("More forward lean targets chest; staying upright emphasizes triceps.", "Stop short of any front-shoulder discomfort."),
            motionKey = "dip"
        ),
        ExerciseInfo(
            part = "胸",
            name = "绳索夹胸",
            enName = "Cable Crossover",
            secondary = listOf("肩"),
            equipmentZh = "龙门架",
            equipmentEn = "Cable Machine",
            cuesZh = "滑轮调到高位，一手一个把手，向前一步；手肘微屈，向前下方合拢到腹前；慢慢回到胸部打开",
            cuesEn = "Set both pulleys high, grab a handle in each hand, and step forward. With a slight bend in your elbows, sweep your hands forward and down to meet in front of your torso. Return slowly until your chest is stretched open.",
            stepsZh = listOf("滑轮调到高位，一手一个把手，向前一步", "手肘微屈，向前下方合拢到腹前", "慢慢回到胸部打开"),
            stepsEn = listOf("Set both pulleys high, grab a handle in each hand, and step forward.", "With a slight bend in your elbows, sweep your hands forward and down to meet in front of your torso.", "Return slowly until your chest is stretched open."),
            tipsZh = listOf("上身稳定，别靠身体前后晃"),
            tipsEn = listOf("Keep your torso steady instead of swinging with momentum."),
            motionKey = "cablecross"
        ),
        ExerciseInfo(
            part = "胸",
            name = "俯卧撑",
            enName = "Push-Up",
            secondary = listOf("手臂", "肩"),
            equipmentZh = "徒手",
            equipmentEn = "Bodyweight",
            cuesZh = "双手略宽于肩，身体从头到脚一条直线；屈肘下放到胸接近地面；推回起点",
            cuesEn = "Place hands slightly wider than shoulder-width with a straight line from head to heels. Lower under control until your chest nearly touches the floor. Press back up to full extension.",
            stepsZh = listOf("双手略宽于肩，身体从头到脚一条直线", "屈肘下放到胸接近地面", "推回起点"),
            stepsEn = listOf("Place hands slightly wider than shoulder-width with a straight line from head to heels.", "Lower under control until your chest nearly touches the floor.", "Press back up to full extension."),
            tipsZh = listOf("收紧腹部和臀部，别塌腰"),
            tipsEn = listOf("Brace your core and glutes so your hips don't sag."),
            motionKey = "pushup"
        ),
        ExerciseInfo(
            part = "肩",
            name = "推举",
            enName = "Overhead Press",
            secondary = listOf("手臂"),
            equipmentZh = "杠铃",
            equipmentEn = "Barbell",
            cuesZh = "站立，杠放在锁骨前，握距略宽于肩；收紧腹部和臀部；把杠垂直推过头顶，头从两臂间穿出；控制着放回锁骨",
            cuesEn = "Stand with the bar resting across your upper chest, grip just outside shoulder-width. Brace your abs and squeeze your glutes tightly. Press the bar straight overhead, pushing your head slightly through at the top. Lower back to your collarbone under control.",
            stepsZh = listOf("站立，杠放在锁骨前，握距略宽于肩", "收紧腹部和臀部", "把杠垂直推过头顶，头从两臂间穿出", "控制着放回锁骨"),
            stepsEn = listOf("Stand with the bar resting across your upper chest, grip just outside shoulder-width.", "Brace your abs and squeeze your glutes tightly.", "Press the bar straight overhead, pushing your head slightly through at the top.", "Lower back to your collarbone under control."),
            tipsZh = listOf("别后仰借力"),
            tipsEn = listOf("Avoid leaning back excessively to turn it into an incline press."),
            motionKey = "ohp"
        ),
        ExerciseInfo(
            part = "肩",
            name = "哑铃推举",
            enName = "Dumbbell Shoulder Press",
            secondary = listOf("手臂"),
            equipmentZh = "哑铃 · 凳子",
            equipmentEn = "Dumbbells · Bench",
            cuesZh = "坐直，哑铃举到耳朵两侧；向上推到手臂接近伸直；慢慢放回耳侧",
            cuesEn = "Sit upright on a bench and hold the dumbbells at ear level. Press upward until your arms are nearly straight overhead. Lower slowly back to ear level.",
            stepsZh = listOf("坐直，哑铃举到耳朵两侧", "向上推到手臂接近伸直", "慢慢放回耳侧"),
            stepsEn = listOf("Sit upright on a bench and hold the dumbbells at ear level.", "Press upward until your arms are nearly straight overhead.", "Lower slowly back to ear level."),
            tipsZh = listOf("背靠稳，腰不要过度反弓"),
            tipsEn = listOf("Keep your back braced against the pad without arching your lower back."),
            motionKey = "dbpress"
        ),
        ExerciseInfo(
            part = "肩",
            name = "侧平举",
            enName = "Lateral Raise",
            secondary = emptyList(),
            equipmentZh = "哑铃",
            equipmentEn = "Dumbbells",
            cuesZh = "站立，哑铃垂在身体两侧，手肘微屈；向两侧抬起到与肩同高；顶峰停一下，慢慢放下",
            cuesEn = "Stand with dumbbells at your sides and a soft bend in your elbows. Raise your arms out to the sides until parallel with your shoulders. Pause briefly at the top, then lower slowly.",
            stepsZh = listOf("站立，哑铃垂在身体两侧，手肘微屈", "向两侧抬起到与肩同高", "顶峰停一下，慢慢放下"),
            stepsEn = listOf("Stand with dumbbells at your sides and a soft bend in your elbows.", "Raise your arms out to the sides until parallel with your shoulders.", "Pause briefly at the top, then lower slowly."),
            tipsZh = listOf("想象用手肘带动，不是用手", "重量轻一点，别耸肩"),
            tipsEn = listOf("Lead with your elbows rather than your hands.", "Use a lighter weight and keep your traps relaxed."),
            motionKey = "lateral"
        ),
        ExerciseInfo(
            part = "肩",
            name = "面拉",
            enName = "Face Pull",
            secondary = listOf("背"),
            equipmentZh = "绳索",
            equipmentEn = "Cable Rope",
            cuesZh = "滑轮调到脸的高度，双手反握绳子；向脸部拉，手肘高于手腕，向两边分开；顶峰时肩胛收紧，再慢慢回放",
            cuesEn = "Set a rope attachment at face height and grip it with thumbs pointing back. Pull the rope toward your face while flaring elbows high and separating your hands. Squeeze your rear delts and upper back at the peak, then return slowly.",
            stepsZh = listOf("滑轮调到脸的高度，双手反握绳子", "向脸部拉，手肘高于手腕，向两边分开", "顶峰时肩胛收紧，再慢慢回放"),
            stepsEn = listOf("Set a rope attachment at face height and grip it with thumbs pointing back.", "Pull the rope toward your face while flaring elbows high and separating your hands.", "Squeeze your rear delts and upper back at the peak, then return slowly."),
            tipsZh = listOf("练后束和肩袖，对肩健康很好"),
            tipsEn = listOf("Great for rear delts and rotator cuff health—focus on control over heavy load."),
            motionKey = "facepull"
        ),
        ExerciseInfo(
            part = "肩",
            name = "反向飞鸟",
            enName = "Reverse Fly",
            secondary = listOf("背"),
            equipmentZh = "哑铃/蝴蝶机",
            equipmentEn = "Dumbbells / Reverse Pec Deck",
            cuesZh = "俯身或坐在蝴蝶机上面朝机器；手肘微屈，向两侧打开到与身体平齐；慢慢回到起点",
            cuesEn = "Hinge forward with dumbbells or sit facing a reverse pec deck machine. With elbows slightly bent, sweep your arms out to the sides in line with your shoulders. Control the return back to the start.",
            stepsZh = listOf("俯身或坐在蝴蝶机上面朝机器", "手肘微屈，向两侧打开到与身体平齐", "慢慢回到起点"),
            stepsEn = listOf("Hinge forward with dumbbells or sit facing a reverse pec deck machine.", "With elbows slightly bent, sweep your arms out to the sides in line with your shoulders.", "Control the return back to the start."),
            tipsZh = listOf("别用背去夹，感受肩后侧"),
            tipsEn = listOf("Push outward rather than pinching your shoulder blades to keep tension on rear delts."),
            motionKey = "reversefly"
        ),
        ExerciseInfo(
            part = "肩",
            name = "前平举",
            enName = "Front Raise",
            secondary = emptyList(),
            equipmentZh = "哑铃/杠铃片",
            equipmentEn = "Dumbbells / Weight Plate",
            cuesZh = "站立，重量放在大腿前；手臂微屈向前抬到与肩同高；慢慢放下",
            cuesEn = "Stand holding dumbbells or a plate in front of your thighs. With a slight elbow bend, raise the weight straight forward to shoulder height. Lower slowly without swinging.",
            stepsZh = listOf("站立，重量放在大腿前", "手臂微屈向前抬到与肩同高", "慢慢放下"),
            stepsEn = listOf("Stand holding dumbbells or a plate in front of your thighs.", "With a slight elbow bend, raise the weight straight forward to shoulder height.", "Lower slowly without swinging."),
            tipsZh = listOf("推类动作多的话，这个可以少练"),
            tipsEn = listOf("If you already do plenty of pressing, keep volume light on front raises."),
            motionKey = "frontraise"
        ),
        ExerciseInfo(
            part = "背",
            name = "引体向上",
            enName = "Pull-Up",
            secondary = listOf("手臂"),
            equipmentZh = "单杠",
            equipmentEn = "Pull-Up Bar",
            cuesZh = "握距比肩宽，悬挂时肩胛先往下沉；用背把身体拉起，下巴过杠；控制着下放到手臂伸直",
            cuesEn = "Grip slightly wider than shoulder-width and depress your shoulder blades from a dead hang. Pull your chest toward the bar until your chin clears it. Lower smoothly back to a full stretch.",
            stepsZh = listOf("握距比肩宽，悬挂时肩胛先往下沉", "用背把身体拉起，下巴过杠", "控制着下放到手臂伸直"),
            stepsEn = listOf("Grip slightly wider than shoulder-width and depress your shoulder blades from a dead hang.", "Pull your chest toward the bar until your chin clears it.", "Lower smoothly back to a full stretch."),
            tipsZh = listOf("拉不起来先用助力带或助力器械", "别荡身体"),
            tipsEn = listOf("Use an assisted machine or resistance band if needed to keep clean reps.", "Avoid kipping or swinging your legs."),
            motionKey = "pullup"
        ),
        ExerciseInfo(
            part = "背",
            name = "高位下拉",
            enName = "Lat Pulldown",
            secondary = listOf("手臂"),
            equipmentZh = "下拉器械",
            equipmentEn = "Lat Pulldown Machine",
            cuesZh = "坐好压住大腿，握距比肩宽；胸挺起，把杆拉到锁骨附近；慢慢放回，感受背部拉长",
            cuesEn = "Lock your thighs under the pad and grip the bar slightly wider than shoulders. Lift your chest and pull the bar down to your upper chest. Extend your arms back up slowly to get a full lat stretch.",
            stepsZh = listOf("坐好压住大腿，握距比肩宽", "胸挺起，把杆拉到锁骨附近", "慢慢放回，感受背部拉长"),
            stepsEn = listOf("Lock your thighs under the pad and grip the bar slightly wider than shoulders.", "Lift your chest and pull the bar down to your upper chest.", "Extend your arms back up slowly to get a full lat stretch."),
            tipsZh = listOf("手只是钩子，用手肘往下往后带"),
            tipsEn = listOf("Think of your hands as hooks and drive your elbows down toward your hips."),
            motionKey = "latpulldown"
        ),
        ExerciseInfo(
            part = "背",
            name = "杠铃划船",
            enName = "Barbell Row",
            secondary = listOf("手臂"),
            equipmentZh = "杠铃",
            equipmentEn = "Barbell",
            cuesZh = "俯身约 45°，背挺直，膝盖微屈；把杠拉向肚脐方向；顶峰挤压背部，再慢慢放下",
            cuesEn = "Hinge forward about 45° with a flat back and soft knees. Row the barbell toward your lower ribs or navel. Squeeze your back at the top, then lower under control.",
            stepsZh = listOf("俯身约 45°，背挺直，膝盖微屈", "把杠拉向肚脐方向", "顶峰挤压背部，再慢慢放下"),
            stepsEn = listOf("Hinge forward about 45° with a flat back and soft knees.", "Row the barbell toward your lower ribs or navel.", "Squeeze your back at the top, then lower under control."),
            tipsZh = listOf("腰要保持中立，别弓背"),
            tipsEn = listOf("Keep your spine neutral and avoid rounding your lower back."),
            motionKey = "bbrow"
        ),
        ExerciseInfo(
            part = "背",
            name = "坐姿划船",
            enName = "Seated Cable Row",
            secondary = listOf("手臂"),
            equipmentZh = "划船器械",
            equipmentEn = "Seated Cable Row",
            cuesZh = "坐直，双脚踩稳，抓住把手；把把手拉向腹部，肩胛向后夹；慢慢伸直手臂回去",
            cuesEn = "Sit tall with feet braced on the footplates and grab the handle. Pull the handle toward your midsection while squeezing your shoulder blades together. Extend your arms back slowly for a controlled stretch.",
            stepsZh = listOf("坐直，双脚踩稳，抓住把手", "把把手拉向腹部，肩胛向后夹", "慢慢伸直手臂回去"),
            stepsEn = listOf("Sit tall with feet braced on the footplates and grab the handle.", "Pull the handle toward your midsection while squeezing your shoulder blades together.", "Extend your arms back slowly for a controlled stretch."),
            tipsZh = listOf("上身别前后摇"),
            tipsEn = listOf("Keep your torso steady instead of rocking back and forth."),
            motionKey = "cablerow"
        ),
        ExerciseInfo(
            part = "背",
            name = "硬拉",
            enName = "Deadlift",
            secondary = listOf("腿"),
            equipmentZh = "杠铃",
            equipmentEn = "Barbell",
            cuesZh = "双脚与髋同宽，杠贴着小腿；屈髋屈膝抓杠，背挺直，胸挺起；脚蹬地，杠贴着腿往上拉到站直；屈髋把杠沿着腿放回地面",
            cuesEn = "Stand hip-width with the bar over mid-foot and close to your shins. Hinge and bend knees to grip the bar, brace your core, and flatten your back. Push the floor away and keep the bar close to your legs until standing tall. Hinge at the hips to lower the bar back down along your legs.",
            stepsZh = listOf("双脚与髋同宽，杠贴着小腿", "屈髋屈膝抓杠，背挺直，胸挺起", "脚蹬地，杠贴着腿往上拉到站直", "屈髋把杠沿着腿放回地面"),
            stepsEn = listOf("Stand hip-width with the bar over mid-foot and close to your shins.", "Hinge and bend knees to grip the bar, brace your core, and flatten your back.", "Push the floor away and keep the bar close to your legs until standing tall.", "Hinge at the hips to lower the bar back down along your legs."),
            tipsZh = listOf("全程背部中立，宁可轻一点", "不要在顶端后仰"),
            tipsEn = listOf("Maintain a neutral spine throughout—drop the weight if your back rounds.", "Lock out by squeezing your glutes, not leaning backward."),
            motionKey = "deadlift"
        ),
        ExerciseInfo(
            part = "背",
            name = "单臂哑铃划船",
            enName = "Single-Arm Dumbbell Row",
            secondary = listOf("手臂"),
            equipmentZh = "哑铃 · 平凳",
            equipmentEn = "Dumbbell · Flat Bench",
            cuesZh = "一手一膝撑在凳上，背平；另一只手把哑铃拉向髋部；慢慢放下到手臂伸直",
            cuesEn = "Brace one hand and knee on a bench with a flat back. Row the dumbbell back toward your hip in a slight arc. Lower slowly until your arm and lat are fully stretched.",
            stepsZh = listOf("一手一膝撑在凳上，背平", "另一只手把哑铃拉向髋部", "慢慢放下到手臂伸直"),
            stepsEn = listOf("Brace one hand and knee on a bench with a flat back.", "Row the dumbbell back toward your hip in a slight arc.", "Lower slowly until your arm and lat are fully stretched."),
            tipsZh = listOf("往髋的方向拉，比往胸拉更练背阔"),
            tipsEn = listOf("Pulling toward your hip targets the lats much better than pulling straight up to your chest."),
            motionKey = "dbrow"
        ),
        ExerciseInfo(
            part = "背",
            name = "单臂下拉",
            enName = "Single-Arm Lat Pulldown",
            secondary = listOf("手臂"),
            equipmentZh = "绳索",
            equipmentEn = "Cable Machine",
            cuesZh = "单手握把手，身体侧对或面对器械；手肘往下往身体侧边拉；慢慢放回，背部充分拉伸",
            cuesEn = "Grip a single handle with one hand, seated or kneeling facing the stack. Drive your elbow down and tight toward your side. Control the handle back up for a deep lat stretch.",
            stepsZh = listOf("单手握把手，身体侧对或面对器械", "手肘往下往身体侧边拉", "慢慢放回，背部充分拉伸"),
            stepsEn = listOf("Grip a single handle with one hand, seated or kneeling facing the stack.", "Drive your elbow down and tight toward your side.", "Control the handle back up for a deep lat stretch."),
            tipsZh = listOf("适合找背阔发力的感觉"),
            tipsEn = listOf("Ideal for building a strong mind-muscle connection with each lat independently."),
            motionKey = "salatpd"
        ),
        ExerciseInfo(
            part = "背",
            name = "T杠划船",
            enName = "T-Bar Row",
            secondary = listOf("手臂"),
            equipmentZh = "T 杠",
            equipmentEn = "T-Bar / Landmine",
            cuesZh = "跨在杠两侧，俯身背挺直；把杠拉向胸腹之间；慢慢放下",
            cuesEn = "Straddle the bar, hinge at the hips, and keep your back flat. Pull the handle toward your lower chest or upper abs. Lower slowly under control.",
            stepsZh = listOf("跨在杠两侧，俯身背挺直", "把杠拉向胸腹之间", "慢慢放下"),
            stepsEn = listOf("Straddle the bar, hinge at the hips, and keep your back flat.", "Pull the handle toward your lower chest or upper abs.", "Lower slowly under control."),
            tipsZh = listOf("窄握偏中背，宽握偏上背"),
            tipsEn = listOf("A narrow neutral grip hits mid-back and lats; a wider grip emphasizes upper back."),
            motionKey = "tbar"
        ),
        ExerciseInfo(
            part = "腿",
            name = "深蹲",
            enName = "Squat",
            secondary = listOf("背"),
            equipmentZh = "杠铃 · 深蹲架",
            equipmentEn = "Barbell · Squat Rack",
            cuesZh = "杠放在斜方肌上，双脚略宽于肩，脚尖微向外；吸气收紧腹部，屈髋屈膝往下坐；蹲到大腿至少与地面平行；脚掌发力站起来",
            cuesEn = "Rest the bar across your upper back, stand slightly wider than shoulder-width with toes turned slightly out. Inhale, brace your core, and sit down by breaking at hips and knees together. Descend until your thighs are at least parallel to the floor. Drive evenly through your feet to stand back up.",
            stepsZh = listOf("杠放在斜方肌上，双脚略宽于肩，脚尖微向外", "吸气收紧腹部，屈髋屈膝往下坐", "蹲到大腿至少与地面平行", "脚掌发力站起来"),
            stepsEn = listOf("Rest the bar across your upper back, stand slightly wider than shoulder-width with toes turned slightly out.", "Inhale, brace your core, and sit down by breaking at hips and knees together.", "Descend until your thighs are at least parallel to the floor.", "Drive evenly through your feet to stand back up."),
            tipsZh = listOf("膝盖跟脚尖同一方向", "全程脚跟不离地"),
            tipsEn = listOf("Track your knees in line with your toes.", "Keep your whole foot—especially your heels—planted flat."),
            motionKey = "squat"
        ),
        ExerciseInfo(
            part = "腿",
            name = "腿举",
            enName = "Leg Press",
            secondary = emptyList(),
            equipmentZh = "腿举机",
            equipmentEn = "Leg Press Machine",
            cuesZh = "背和臀贴紧靠垫，脚放在踏板中间；放下到膝盖接近 90°；蹬回去，膝盖别锁死",
            cuesEn = "Press your back and glutes firmly into the pad with feet centered on the sled. Lower the sled until your knees reach roughly 90° (or as deep as your lower back stays flat). Press back up without hyperextending your knees.",
            stepsZh = listOf("背和臀贴紧靠垫，脚放在踏板中间", "放下到膝盖接近 90°", "蹬回去，膝盖别锁死"),
            stepsEn = listOf("Press your back and glutes firmly into the pad with feet centered on the sled.", "Lower the sled until your knees reach roughly 90° (or as deep as your lower back stays flat).", "Press back up without hyperextending your knees."),
            tipsZh = listOf("脚放高偏臀腿后侧，放低偏股四头"),
            tipsEn = listOf("Higher foot placement targets glutes and hamstrings; lower placement emphasizes quads."),
            motionKey = "legpress"
        ),
        ExerciseInfo(
            part = "腿",
            name = "罗马尼亚硬拉",
            enName = "Romanian Deadlift",
            secondary = listOf("背"),
            equipmentZh = "杠铃/哑铃",
            equipmentEn = "Barbell / Dumbbells",
            cuesZh = "站立持杠，膝盖微屈；屈髋把臀往后送，杠沿着腿下滑；大腿后侧有明显拉伸时，夹臀站起",
            cuesEn = "Stand holding the weight with a slight, soft bend in your knees. Push your hips straight back as the weight glides close down your thighs. Once you feel a strong hamstring stretch, drive your hips forward to stand tall.",
            stepsZh = listOf("站立持杠，膝盖微屈", "屈髋把臀往后送，杠沿着腿下滑", "大腿后侧有明显拉伸时，夹臀站起"),
            stepsEn = listOf("Stand holding the weight with a slight, soft bend in your knees.", "Push your hips straight back as the weight glides close down your thighs.", "Once you feel a strong hamstring stretch, drive your hips forward to stand tall."),
            tipsZh = listOf("练的是腘绳肌和臀，不是腰"),
            tipsEn = listOf("Focus on pushing your hips back rather than bending forward from your lower back."),
            motionKey = "rdl"
        ),
        ExerciseInfo(
            part = "腿",
            name = "臀推",
            enName = "Hip Thrust",
            secondary = emptyList(),
            equipmentZh = "杠铃 · 平凳",
            equipmentEn = "Barbell · Flat Bench",
            cuesZh = "上背靠在凳边，杠放在髋部（垫个垫子）；脚踩实，用臀把髋推起到身体成一条直线；顶峰夹臀 1 秒，慢慢放下",
            cuesEn = "Rest your upper back against a bench with a padded barbell across your hips. Plant your feet so shins are vertical at the top, and drive your hips up until torso is level. Squeeze your glutes hard for 1 second, then lower under control.",
            stepsZh = listOf("上背靠在凳边，杠放在髋部（垫个垫子）", "脚踩实，用臀把髋推起到身体成一条直线", "顶峰夹臀 1 秒，慢慢放下"),
            stepsEn = listOf("Rest your upper back against a bench with a padded barbell across your hips.", "Plant your feet so shins are vertical at the top, and drive your hips up until torso is level.", "Squeeze your glutes hard for 1 second, then lower under control."),
            tipsZh = listOf("下巴微收，别过度挺腰"),
            tipsEn = listOf("Keep your chin tucked and ribs down to avoid hyperextending your lower back."),
            motionKey = "hipthrust"
        ),
        ExerciseInfo(
            part = "腿",
            name = "腿弯举",
            enName = "Leg Curl",
            secondary = emptyList(),
            equipmentZh = "腿弯举机",
            equipmentEn = "Leg Curl Machine",
            cuesZh = "趴或坐在器械上，垫子压在脚踝上方；屈膝把垫子勾向臀部；慢慢放回",
            cuesEn = "Adjust the pad just above your heels on a lying or seated leg curl machine. Curl your legs smoothly through a full range of motion. Return the weight slowly without letting the stack slam.",
            stepsZh = listOf("趴或坐在器械上，垫子压在脚踝上方", "屈膝把垫子勾向臀部", "慢慢放回"),
            stepsEn = listOf("Adjust the pad just above your heels on a lying or seated leg curl machine.", "Curl your legs smoothly through a full range of motion.", "Return the weight slowly without letting the stack slam."),
            tipsZh = listOf("放回时控制速度"),
            tipsEn = listOf("Control the eccentric phase and keep your hips pressed into the pad."),
            motionKey = "legcurl"
        ),
        ExerciseInfo(
            part = "腿",
            name = "腿屈伸",
            enName = "Leg Extension",
            secondary = emptyList(),
            equipmentZh = "腿屈伸机",
            equipmentEn = "Leg Extension Machine",
            cuesZh = "坐好，垫子在脚踝前侧；伸膝把腿抬直；顶峰停 1 秒，慢慢放下",
            cuesEn = "Sit with your knees aligned with the machine pivot and the pad over your lower shins. Extend your knees smoothly until your legs are straight. Pause for 1 second at the top, then lower under control.",
            stepsZh = listOf("坐好，垫子在脚踝前侧", "伸膝把腿抬直", "顶峰停 1 秒，慢慢放下"),
            stepsEn = listOf("Sit with your knees aligned with the machine pivot and the pad over your lower shins.", "Extend your knees smoothly until your legs are straight.", "Pause for 1 second at the top, then lower under control."),
            tipsZh = listOf("膝盖不舒服就减重、减小幅度"),
            tipsEn = listOf("If you feel knee discomfort, lower the load and adjust the range of motion."),
            motionKey = "legext"
        ),
        ExerciseInfo(
            part = "腿",
            name = "保加利亚分腿蹲",
            enName = "Bulgarian Split Squat",
            secondary = emptyList(),
            equipmentZh = "哑铃 · 凳子",
            equipmentEn = "Dumbbells · Bench",
            cuesZh = "后脚脚背放在凳子上，前脚向前一大步；身体下沉到前腿大腿接近水平；前脚发力站起",
            cuesEn = "Place the top of your back foot on a bench and take a long stance forward. Lower straight down until your front thigh is roughly parallel to the floor. Drive through your front foot to stand back up.",
            stepsZh = listOf("后脚脚背放在凳子上，前脚向前一大步", "身体下沉到前腿大腿接近水平", "前脚发力站起"),
            stepsEn = listOf("Place the top of your back foot on a bench and take a long stance forward.", "Lower straight down until your front thigh is roughly parallel to the floor.", "Drive through your front foot to stand back up."),
            tipsZh = listOf("身体前倾多练臀，直立多练股四头"),
            tipsEn = listOf("A slight forward torso lean shifts focus to glutes; staying upright hits quads harder."),
            motionKey = "bss"
        ),
        ExerciseInfo(
            part = "腿",
            name = "提踵",
            enName = "Calf Raise",
            secondary = emptyList(),
            equipmentZh = "器械/台阶",
            equipmentEn = "Machine / Step",
            cuesZh = "前脚掌站在台阶边缘；脚跟尽量往下放；踮到最高，停 1 秒",
            cuesEn = "Stand with the balls of your feet on the edge of a step or calf block. Lower your heels all the way down into a full stretch. Press up onto your toes as high as possible and pause for 1 second.",
            stepsZh = listOf("前脚掌站在台阶边缘", "脚跟尽量往下放", "踮到最高，停 1 秒"),
            stepsEn = listOf("Stand with the balls of your feet on the edge of a step or calf block.", "Lower your heels all the way down into a full stretch.", "Press up onto your toes as high as possible and pause for 1 second."),
            tipsZh = listOf("小腿要全程幅度才有效"),
            tipsEn = listOf("Avoid bouncing—pause briefly at the bottom stretch for better calf growth."),
            motionKey = "calf"
        ),
        ExerciseInfo(
            part = "手臂",
            name = "二头弯举",
            enName = "Bicep Curl",
            secondary = emptyList(),
            equipmentZh = "杠铃/哑铃",
            equipmentEn = "Barbell / Dumbbells",
            cuesZh = "站立，掌心向前，大臂贴紧身体；屈肘把重量举到肩前；慢慢放下到手臂伸直",
            cuesEn = "Stand tall with palms facing forward and upper arms tucked by your sides. Curl the weight up toward your shoulders by bending only at the elbows. Lower slowly all the way back to full extension.",
            stepsZh = listOf("站立，掌心向前，大臂贴紧身体", "屈肘把重量举到肩前", "慢慢放下到手臂伸直"),
            stepsEn = listOf("Stand tall with palms facing forward and upper arms tucked by your sides.", "Curl the weight up toward your shoulders by bending only at the elbows.", "Lower slowly all the way back to full extension."),
            tipsZh = listOf("别甩身体，大臂别往前跑"),
            tipsEn = listOf("Don't swing your torso or let your elbows drift forward."),
            motionKey = "curl"
        ),
        ExerciseInfo(
            part = "手臂",
            name = "锤式弯举",
            enName = "Hammer Curl",
            secondary = emptyList(),
            equipmentZh = "哑铃",
            equipmentEn = "Dumbbells",
            cuesZh = "掌心相对握哑铃；屈肘举到肩前；慢慢放下",
            cuesEn = "Hold dumbbells at your sides with palms facing each other (neutral grip). Curl the weights up while keeping your elbows steady. Lower slowly back to full extension.",
            stepsZh = listOf("掌心相对握哑铃", "屈肘举到肩前", "慢慢放下"),
            stepsEn = listOf("Hold dumbbells at your sides with palms facing each other (neutral grip).", "Curl the weights up while keeping your elbows steady.", "Lower slowly back to full extension."),
            tipsZh = listOf("顺便练到小臂和肱肌，手臂看起来更粗"),
            tipsEn = listOf("Targets the brachialis and forearms, adding thickness to your arms."),
            motionKey = "hammer"
        ),
        ExerciseInfo(
            part = "手臂",
            name = "三头下压",
            enName = "Triceps Pushdown",
            secondary = emptyList(),
            equipmentZh = "绳索",
            equipmentEn = "Cable Machine",
            cuesZh = "面对龙门架，大臂贴紧身体；伸肘把把手压到大腿前；慢慢回到小臂与地面平行",
            cuesEn = "Face the cable stack and pin your upper arms against your sides. Extend your elbows to press the handle down until your arms are straight. Return slowly under control until forearms are slightly above parallel.",
            stepsZh = listOf("面对龙门架，大臂贴紧身体", "伸肘把把手压到大腿前", "慢慢回到小臂与地面平行"),
            stepsEn = listOf("Face the cable stack and pin your upper arms against your sides.", "Extend your elbows to press the handle down until your arms are straight.", "Return slowly under control until forearms are slightly above parallel."),
            tipsZh = listOf("只动小臂，大臂不动"),
            tipsEn = listOf("Keep your elbows locked in place—only your forearms should move."),
            motionKey = "pushdown"
        ),
        ExerciseInfo(
            part = "手臂",
            name = "窄距卧推",
            enName = "Close-Grip Bench Press",
            secondary = listOf("胸"),
            equipmentZh = "杠铃 · 平凳",
            equipmentEn = "Barbell · Flat Bench",
            cuesZh = "握距与肩同宽；杠落到胸下方，手肘贴近身体；推起",
            cuesEn = "Grip the barbell about shoulder-width apart. Lower the bar to your lower chest while keeping elbows tucked close to your ribs. Press straight back up, locking out through the triceps.",
            stepsZh = listOf("握距与肩同宽", "杠落到胸下方，手肘贴近身体", "推起"),
            stepsEn = listOf("Grip the barbell about shoulder-width apart.", "Lower the bar to your lower chest while keeping elbows tucked close to your ribs.", "Press straight back up, locking out through the triceps."),
            tipsZh = listOf("握得太窄会伤手腕"),
            tipsEn = listOf("Avoid gripping narrower than shoulder-width to prevent unnecessary wrist strain."),
            motionKey = "cgbench"
        ),
        ExerciseInfo(
            part = "手臂",
            name = "过头臂屈伸",
            enName = "Overhead Triceps Extension",
            secondary = emptyList(),
            equipmentZh = "哑铃/绳索",
            equipmentEn = "Dumbbell / Cable",
            cuesZh = "双手握哑铃举过头顶；屈肘把哑铃放到脑后；伸肘推回头顶",
            cuesEn = "Hold a dumbbell or cable overhead with arms extended. Bend your elbows to lower the weight behind your head into a deep stretch. Extend your elbows to press the weight back up.",
            stepsZh = listOf("双手握哑铃举过头顶", "屈肘把哑铃放到脑后", "伸肘推回头顶"),
            stepsEn = listOf("Hold a dumbbell or cable overhead with arms extended.", "Bend your elbows to lower the weight behind your head into a deep stretch.", "Extend your elbows to press the weight back up."),
            tipsZh = listOf("拉伸位练三头长头，效果好"),
            tipsEn = listOf("The overhead position stretches the long head of the triceps for great hypertrophy."),
            motionKey = "ohext"
        ),
        ExerciseInfo(
            part = "腹肌",
            name = "卷腹",
            enName = "Crunch",
            secondary = emptyList(),
            equipmentZh = "徒手 · 垫子",
            equipmentEn = "Bodyweight · Mat",
            cuesZh = "仰卧屈膝，双手放耳侧；腹部发力把肩胛抬离地面；停 1 秒，慢慢放下",
            cuesEn = "Lie on your back with knees bent and fingertips lightly by your ears. Curl your ribs toward your pelvis to lift your shoulder blades off the mat. Hold for 1 second at the top, then lower slowly.",
            stepsZh = listOf("仰卧屈膝，双手放耳侧", "腹部发力把肩胛抬离地面", "停 1 秒，慢慢放下"),
            stepsEn = listOf("Lie on your back with knees bent and fingertips lightly by your ears.", "Curl your ribs toward your pelvis to lift your shoulder blades off the mat.", "Hold for 1 second at the top, then lower slowly."),
            tipsZh = listOf("别用手拉脖子，下巴和胸口留一拳"),
            tipsEn = listOf("Don't pull on your neck—keep a fist-sized gap between chin and chest."),
            motionKey = "crunch"
        ),
        ExerciseInfo(
            part = "腹肌",
            name = "悬垂举腿",
            enName = "Hanging Leg Raise",
            secondary = emptyList(),
            equipmentZh = "单杠",
            equipmentEn = "Pull-Up Bar",
            cuesZh = "双手抓杠悬垂；收腹把腿举到水平或更高；慢慢放下，别晃",
            cuesEn = "Hang from a pull-up bar with straight arms and engaged shoulders. Curl your pelvis up as you raise your legs to parallel or higher. Lower smoothly without swinging.",
            stepsZh = listOf("双手抓杠悬垂", "收腹把腿举到水平或更高", "慢慢放下，别晃"),
            stepsEn = listOf("Hang from a pull-up bar with straight arms and engaged shoulders.", "Curl your pelvis up as you raise your legs to parallel or higher.", "Lower smoothly without swinging."),
            tipsZh = listOf("骨盆往上卷才练到下腹，只抬腿主要是髂腰肌"),
            tipsEn = listOf("Tuck your pelvis at the top to hit your abs rather than just your hip flexors."),
            motionKey = "hangraise"
        ),
        ExerciseInfo(
            part = "腹肌",
            name = "平板支撑",
            enName = "Plank",
            secondary = listOf("肩"),
            equipmentZh = "徒手 · 垫子",
            equipmentEn = "Bodyweight · Mat",
            cuesZh = "小臂撑地，肘在肩正下方；身体从头到脚一条直线；收紧腹部和臀部，保持",
            cuesEn = "Rest on your forearms with elbows directly beneath your shoulders. Form a straight line from head to heels. Brace your abs and squeeze your glutes while breathing steadily.",
            stepsZh = listOf("小臂撑地，肘在肩正下方", "身体从头到脚一条直线", "收紧腹部和臀部，保持"),
            stepsEn = listOf("Rest on your forearms with elbows directly beneath your shoulders.", "Form a straight line from head to heels.", "Brace your abs and squeeze your glutes while breathing steadily."),
            tipsZh = listOf("塌腰或撅屁股就停，质量比时间重要"),
            tipsEn = listOf("Stop as soon as your lower back sags or hips pike up—form beats duration."),
            motionKey = "plank"
        ),
        ExerciseInfo(
            part = "腹肌",
            name = "健腹轮",
            enName = "Ab Wheel Rollout",
            secondary = listOf("背", "肩"),
            equipmentZh = "健腹轮",
            equipmentEn = "Ab Wheel",
            cuesZh = "跪姿双手握轮；腹部收紧慢慢往前推；推到能控制的最远处，再收回来",
            cuesEn = "Kneel on a mat gripping the ab wheel directly below your shoulders. Tuck your pelvis, brace your core, and roll forward slowly. Go only as far as you can without arching your lower back, then pull back in.",
            stepsZh = listOf("跪姿双手握轮", "腹部收紧慢慢往前推", "推到能控制的最远处，再收回来"),
            stepsEn = listOf("Kneel on a mat gripping the ab wheel directly below your shoulders.", "Tuck your pelvis, brace your core, and roll forward slowly.", "Go only as far as you can without arching your lower back, then pull back in."),
            tipsZh = listOf("腰不要塌，刚开始推短一点"),
            tipsEn = listOf("Never let your lower back collapse—start with shorter rollouts."),
            motionKey = "abwheel"
        ),
        ExerciseInfo(
            part = "腹肌",
            name = "绳索卷腹",
            enName = "Cable Crunch",
            secondary = emptyList(),
            equipmentZh = "绳索",
            equipmentEn = "Cable Rope",
            cuesZh = "跪在龙门架前，双手握绳放头两侧；卷腹把手肘往大腿方向带；慢慢回到起始",
            cuesEn = "Kneel in front of a high cable with the rope held beside your temples. Round your spine to crunch your elbows down toward your thighs. Return slowly while keeping tension on your abs.",
            stepsZh = listOf("跪在龙门架前，双手握绳放头两侧", "卷腹把手肘往大腿方向带", "慢慢回到起始"),
            stepsEn = listOf("Kneel in front of a high cable with the rope held beside your temples.", "Round your spine to crunch your elbows down toward your thighs.", "Return slowly while keeping tension on your abs."),
            tipsZh = listOf("是脊柱往下卷，不是屁股往后坐"),
            tipsEn = listOf("Keep your hips still—flex your spine rather than hinging at the hips."),
            motionKey = "cablecrunch"
        ),
        ExerciseInfo(
            part = "腹肌",
            name = "俄罗斯转体",
            enName = "Russian Twist",
            secondary = emptyList(),
            equipmentZh = "徒手/哑铃",
            equipmentEn = "Bodyweight / Dumbbell",
            cuesZh = "坐姿，身体稍后仰，双脚离地或踩地；上身左右转动，手跟着到身体两侧；左右算一次",
            cuesEn = "Sit with knees bent, lean back slightly, and keep heels planted or lifted. Rotate your ribcage smoothly from side to side. Count one rep after rotating both left and right.",
            stepsZh = listOf("坐姿，身体稍后仰，双脚离地或踩地", "上身左右转动，手跟着到身体两侧", "左右算一次"),
            stepsEn = listOf("Sit with knees bent, lean back slightly, and keep heels planted or lifted.", "Rotate your ribcage smoothly from side to side.", "Count one rep after rotating both left and right."),
            tipsZh = listOf("转的是胸口，不只是甩手"),
            tipsEn = listOf("Rotate your torso and shoulders—don't just wave your arms side to side."),
            motionKey = "rtwist"
        )
    )

    fun find(name: String): ExerciseInfo? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase(Locale.US)
        DataVocab.englishToChineseExercise[lower]?.let { zh ->
            all.firstOrNull { it.name == zh }?.let { return it }
        }
        all.firstOrNull { it.name == trimmed || it.enName.equals(trimmed, ignoreCase = true) }?.let { return it }
        return all.firstOrNull {
            trimmed.contains(it.name) || it.name.contains(trimmed) ||
                lower.contains(it.enName.lowercase(Locale.US)) || it.enName.lowercase(Locale.US).contains(lower)
        }
    }

    /** 精确匹配（用于动作库/列表缩略图，避免拿相近动作图冒充未知动作） */
    fun findExact(name: String): ExerciseInfo? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase(Locale.US)
        DataVocab.englishToChineseExercise[lower]?.let { zh ->
            all.firstOrNull { it.name == zh }?.let { return it }
        }
        return all.firstOrNull { it.name == trimmed || it.enName.equals(trimmed, ignoreCase = true) }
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
