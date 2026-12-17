package com.kaigreen.xtraining.data.globe

import java.util.Locale

/**
 * 昵称与健身房名称敏感词过滤（1:1 对齐 iOS UGCSafety.swift 的 NickFilter）
 */
object NickFilter {
    private val urlRegex = Regex(
        """(?:https?://|www\.|[a-z0-9-]+\.(?:com|cn|net|org|io|vip|xyz|top|cc|tv|me|app|gg|info|biz|shop|site|online|club|icu|work)\b|t\.me/|wa\.me/)""",
        RegexOption.IGNORE_CASE
    )
    private val phoneRegex = Regex("""(?:\+?\d[\s\-._]*){7,}""")
    private val contactRegex = Regex(
        """(?:加[v微]|微[信x信号]|vx|wx|wechat|扣扣|qq号?|电报|telegram|tg群|代购|兼职|刷单|办证|贷款|博彩|赌博|菠菜|裸聊|约炮|色情|av女|成人视频|卖片|看片|招嫖|一夜情|迷药|枪支|冰毒|海洛因|大麻|毒品|代孕|发票代开)""",
        RegexOption.IGNORE_CASE
    )

    private val cjkBadWords = listOf(
        "操你", "草泥马", "艹你", "肏", "傻逼", "沙比", "煞笔", "傻b", "妈逼", "妈的", "他妈", "你妈死", "死全家",
        "尼玛", "操蛋", "滚蛋", "去死", "婊子", "贱人", "贱货", "骚货", "荡妇", "妓女", "鸡巴", "几把", "屌",
        "逼养", "阳痿", "口交", "肛交", "性交", "做爱", "强奸", "轮奸", "乱伦", "嫖娼", "卖淫", "自慰", "阴茎", "阴道",
        "奶子", "乳交", "裸照", "色情", "黄片", "毛片", "约炮", "一夜情", "法轮功", "纳粹", "希特勒", "恐怖袭击"
    )
    private val asciiBadWords = listOf(
        "sb", "jb", "av",
        "fuck", "shit", "bitch", "cunt", "asshole", "bastard", "dick", "pussy", "whore", "slut",
        "porn", "hentai", "nude", "xxx", "sexchat", "onlyfans", "nigger", "faggot", "retard", "nazi", "hitler", "rape"
    )

    fun containsBadContent(raw: String): Boolean {
        val s = raw.trim()
        if (s.isEmpty()) return false
        if (urlRegex.containsMatchIn(s)) return true
        if (phoneRegex.containsMatchIn(s)) return true
        if (contactRegex.containsMatchIn(s)) return true

        val lower = s.lowercase(Locale.US)
        val compact = buildString(lower.length) {
            for (ch in lower) {
                val type = Character.getType(ch)
                val isPunct = type == Character.CONNECTOR_PUNCTUATION.toInt() ||
                    type == Character.DASH_PUNCTUATION.toInt() ||
                    type == Character.START_PUNCTUATION.toInt() ||
                    type == Character.END_PUNCTUATION.toInt() ||
                    type == Character.OTHER_PUNCTUATION.toInt() ||
                    type == Character.INITIAL_QUOTE_PUNCTUATION.toInt() ||
                    type == Character.FINAL_QUOTE_PUNCTUATION.toInt()
                val isSymbol = type == Character.MATH_SYMBOL.toInt() ||
                    type == Character.CURRENCY_SYMBOL.toInt() ||
                    type == Character.MODIFIER_SYMBOL.toInt() ||
                    type == Character.OTHER_SYMBOL.toInt()
                if (!ch.isWhitespace() && !isPunct && !isSymbol) {
                    append(ch)
                }
            }
        }

        for (w in cjkBadWords) {
            if (lower.contains(w) || compact.contains(w)) return true
        }
        for (w in asciiBadWords) {
            if (w.length <= 3) {
                val re = Regex("""(^|[^a-z0-9])${Regex.escape(w)}([^a-z0-9]|$)""", RegexOption.IGNORE_CASE)
                if (re.containsMatchIn(lower)) return true
            } else if (lower.contains(w) || compact.contains(w)) {
                return true
            }
        }
        return false
    }

    fun isValidNickname(raw: String): Boolean {
        val s = raw.trim()
        if (s.length !in 1..16) return false
        return !containsBadContent(s)
    }

    fun isValidGymName(raw: String): Boolean {
        val s = raw.trim()
        if (s.length !in 1..40) return false
        return !containsBadContent(s)
    }
}
