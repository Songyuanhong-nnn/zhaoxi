package com.zhaoxi.app.data

data class BadgeDef(
    val id: String,
    val title: String,
    val days: Int,
    val iconKey: String,
    val colorHex: String,
    val description: String
)

data class BadgeTier(
    val id: String,
    val title: String,
    val rangeLabel: String,
    val subtitle: String,
    val badges: List<BadgeDef>
)

/** 12 枚坚持徽章，覆盖 1 天 → 10 年；按历史最长连续签到解锁，永久保留。 */
object Badges {
    val tiers: List<BadgeTier> = listOf(
        BadgeTier(
            id = "start", title = "起步", rangeLabel = "1 – 7 天", subtitle = "把签到变成一件自然的小事",
            badges = listOf(
                BadgeDef("b-1", "初见", 1, "sun", "#FF6B4A", "完成第 1 天签到"),
                BadgeDef("b-3", "晨光", 3, "flash", "#E89A1C", "连续签到 3 天"),
                BadgeDef("b-7", "一周之约", 7, "week", "#0E9B82", "连续签到 7 天")
            )
        ),
        BadgeTier(
            id = "habit", title = "习惯", rangeLabel = "15 – 60 天", subtitle = "习惯开始有了自己的形状",
            badges = listOf(
                BadgeDef("b-15", "半月不辍", 15, "leaf", "#0E9B82", "连续签到 15 天"),
                BadgeDef("b-30", "月度全勤", 30, "calendar", "#6C63FF", "连续签到 30 天"),
                BadgeDef("b-60", "双月成习", 60, "fire", "#FF6B4A", "连续签到 60 天")
            )
        ),
        BadgeTier(
            id = "long", title = "长期", rangeLabel = "100 – 365 天", subtitle = "长期主义者的路标",
            badges = listOf(
                BadgeDef("b-100", "百日之约", 100, "medal", "#6C63FF", "连续签到 100 天"),
                BadgeDef("b-180", "半年成习", 180, "tree", "#2E7D5B", "连续签到 180 天"),
                BadgeDef("b-365", "年度同行", 365, "trophy", "#E89A1C", "连续签到 365 天")
            )
        ),
        BadgeTier(
            id = "life", title = "终身", rangeLabel = "3 – 10 年", subtitle = "把一件小事，做成一生的事",
            badges = listOf(
                BadgeDef("b-1095", "三年之志", 1095, "mountain", "#0E9B82", "连续签到 3 年"),
                BadgeDef("b-1825", "五年之约", 1825, "diamond", "#6C63FF", "连续签到 5 年"),
                BadgeDef("b-3650", "十年之功", 3650, "crown", "#FF6B4A", "连续签到 10 年")
            )
        )
    )

    val all: List<BadgeDef> = tiers.flatMap { it.badges }

    fun unlockedCount(bestStreak: Int): Int = all.count { bestStreak >= it.days }

    fun isUnlocked(badge: BadgeDef, bestStreak: Int): Boolean = bestStreak >= badge.days

    fun nextLocked(bestStreak: Int): BadgeDef? = all.firstOrNull { bestStreak < it.days }

    fun tierOf(badge: BadgeDef): BadgeTier = tiers.first { tier -> tier.badges.any { it.id == badge.id } }

    fun rangeLabel(days: Int): String = when {
        days < 30 -> "$days 天"
        days < 365 -> "${days / 30} 个月"
        days % 365 == 0 -> "${days / 365} 年"
        else -> "$days 天"
    }
}
