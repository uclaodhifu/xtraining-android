package com.kaigreen.xtraining.model

import kotlinx.serialization.Serializable

/** 打卡地球：今天练了什么（点小人弹出） */
@Serializable
data class TodayEx(
    val n: String = "",
    val plan: Int = 0,
    val done: Int = 0,
    val top: String? = null
)

@Serializable
data class TodayItem(
    val gym: String = "",
    val level: Int = 1,
    val t: Double = 0.0,
    val ex: List<TodayEx> = emptyList()
)

@Serializable
data class TodayResp(
    val ok: Boolean = false,
    val item: TodayItem? = null
)

@Serializable
data class GymPerson(
    val uid: String = "",
    val nick: String = "",
    val parts: List<String> = emptyList(),
    val t: Double = 0.0,
    val a: String? = null,
    val p: String? = null
)

@Serializable
data class GymPending(
    val url: String = "",
    val uid: String = ""
)

@Serializable
data class GymInfo(
    val id: String = "",
    val name: String = "",
    val city: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val by: String = "",
    val uid: String = "",
    val total: Int = 0,
    val checkins: Int = 0,
    val week: Int = 0,
    val month: Int = 0,
    val top: List<String> = emptyList(),
    val cover: String? = null,
    val photos: List<String> = emptyList(),
    val pending: List<GymPending> = emptyList(),
    val recent: List<GymPerson> = emptyList(),
    // 兼容服务端抖音字段（需可解析，安卓端不展示）
    val dy: String? = null,
    val dyu: String? = null,
    val dyuid: String? = null,
    val dyn: String? = null,
    val dya: String? = null,
    val dyf: Int? = null
) {
    val ref: GymRef get() = GymRef(id = id, name = name, city = city, lat = lat, lon = lon)

    /** 0 = 本周, 1 = 本月, 2 = 累计 */
    fun count(range: Int): Int = when (range) {
        0 -> week
        1 -> month
        else -> total
    }
}

@Serializable
data class GymWorld(
    val t: Double = 0.0,
    val weekPeople: Int = 0,
    val weekGyms: Int = 0,
    val monthPeople: Int = 0,
    val monthGyms: Int = 0,
    val allPeople: Int = 0,
    val gyms: List<GymInfo> = emptyList()
) {
    /** 忽略时间戳 t，仅比较业务内容是否变化 */
    fun hasSameContent(other: GymWorld): Boolean =
        weekPeople == other.weekPeople &&
            weekGyms == other.weekGyms &&
            monthPeople == other.monthPeople &&
            monthGyms == other.monthGyms &&
            allPeople == other.allPeople &&
            gyms == other.gyms
}

/** 选健身房候选行 */
data class GymCandidate(
    val ref: GymRef,
    val totalCount: Int = 0,
    val weekCount: Int = 0,
    val cover: String? = null,
    val distMeters: Double? = null
) {
    val key: String get() = if (ref.id.isNotEmpty()) ref.id else "local:${ref.name}:${ref.lat}:${ref.lon}"
}

/** 点小人查看「TA 今天练什么」 */
data class PersonPick(
    val person: GymPerson,
    val gym: GymInfo
) {
    val id: String get() = "${person.uid}_${gym.id}"
}

/** 打卡队列条目（离线排队、隔天自动清理） */
@Serializable
data class PendingCheckinItem(
    val workoutId: String,
    val key: String,
    val gymId: String,
    val gymName: String,
    val gymCity: String,
    val lat: Double,
    val lon: Double,
    val parts: List<String>,
    val date: String
)

/** 6 种像素小人动作（严格对齐 iOS LiftKind） */
enum class LiftKind {
    SQUAT, FLEX, JACK, WAVE, JUMP, RUN;

    fun displayName(isChinese: Boolean): String = when (this) {
        SQUAT -> if (isChinese) "深蹲" else "Squat"
        FLEX -> if (isChinese) "秀肌肉" else "Flex"
        JACK -> if (isChinese) "开合跳" else "Jumping Jack"
        WAVE -> if (isChinese) "挥手" else "Wave"
        JUMP -> if (isChinese) "跳" else "Jump"
        RUN -> if (isChinese) "跑" else "Run"
    }

    companion object {
        val all: List<LiftKind> = listOf(SQUAT, FLEX, JACK, WAVE, JUMP, RUN)

        fun of(part: String?): LiftKind = when (part) {
            "腿" -> SQUAT
            "胸", "手臂" -> FLEX
            "背", "肩" -> JACK
            "有氧" -> RUN
            null -> WAVE
            else -> JUMP
        }
    }
}

/** 6 个可选像素人物 + 兼容 iOS 远程人物（blogger / photo） */
enum class LifterChar(val rawValue: String) {
    BOY("boy"),
    GIRL("girl"),
    BALD("bald"),
    CAP("cap"),
    PANDA("panda"),
    ROBOT("robot"),
    BLOGGER("blogger");

    fun displayName(isChinese: Boolean): String = when (this) {
        BOY -> "Ace"
        GIRL -> "Maya"
        BALD -> "Titan"
        CAP -> "Cap"
        PANDA -> "Panda"
        ROBOT -> "Bot"
        BLOGGER -> if (isChinese) "博主" else "Creator"
    }

    fun desc(isChinese: Boolean): String = when (this) {
        BOY -> if (isChinese) "短发少年" else "Short Hair"
        GIRL -> if (isChinese) "活力马尾" else "Ponytail"
        BALD -> if (isChinese) "壮硕猛男" else "Big Lifter"
        CAP -> if (isChinese) "反戴棒球帽" else "Backward Cap"
        PANDA -> if (isChinese) "功夫熊猫" else "Gym Panda"
        ROBOT -> if (isChinese) "铁馆机器" else "Gym Bot"
        BLOGGER -> if (isChinese) "健身博主" else "Fitness Creator"
    }

    companion object {
        /** 安卓第一版可选的 6 个人物（不含「我自己」照片头像） */
        val selectable: List<LifterChar> = listOf(BOY, GIRL, BALD, CAP, PANDA, ROBOT)

        fun from(raw: String?): LifterChar =
            entries.firstOrNull { it.rawValue == raw } ?: BOY
    }
}

/** 举报目标 */
data class UgcReportTarget(
    val targetType: String, // "user" | "photo" | "gym"
    val targetId: String,
    val label: String
)

enum class ReportReason(val apiValue: String) {
    PORN("Sexual or Explicit"),
    HARASSMENT("Harassment or Abuse"),
    SPAM("Spam or Ads"),
    COPYRIGHT("Copyright or Portrait Violation"),
    OTHER("Other");

    fun title(isChinese: Boolean): String = when (this) {
        PORN -> if (isChinese) "色情低俗" else "Sexual or Explicit"
        HARASSMENT -> if (isChinese) "骚扰辱骂" else "Harassment or Abuse"
        SPAM -> if (isChinese) "垃圾广告" else "Spam or Ads"
        COPYRIGHT -> if (isChinese) "侵权或肖像问题" else "Copyright or Portrait Violation"
        OTHER -> if (isChinese) "其他" else "Other"
    }
}
