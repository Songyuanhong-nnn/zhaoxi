package com.zhaoxi.app.data

/**
 * 节奏板块 · 像素作坊的工分与万物目录。
 *
 * 规则（纯函数，便于测试）：
 *  - 投入专注 1 分钟 = 1 枚工分；
 *  - 单次满 25 分钟额外 +10，满 50 分钟再 +10；
 *  - 强制模式（离开会被悬浮窗拉回）工分 ×1.2（四舍五入）；
 *  - 中断或放弃不发工分。
 * 工分只能在作坊里兑换器物，不支持充值，也不做任何联网交易。
 */
data class WorkshopItem(
    val id: String,
    val name: String,
    val desc: String,
    val cost: Int,
    val tier: Int,
    val glyph: String,
    val colorHex: String
)

object Workshop {

    val items: List<WorkshopItem> = listOf(
        // 1 木工坊
        WorkshopItem("pen_holder", "松木笔筒", "边角料钉成的小筒，插满刚好", 15, 1, "笔", "#B9803F"),
        WorkshopItem("stool", "矮木凳", "作坊里第一件自己做的家具", 20, 1, "凳", "#A66A2E"),
        WorkshopItem("book_rack", "竹板书架", "两层，放得下三本教材", 25, 1, "架", "#8FA65A"),
        WorkshopItem("tool_wall", "工具墙", "凿子、锯子、卷尺各归其位", 30, 1, "凿", "#7A6A55"),
        // 2 陶窑
        WorkshopItem("clay_cup", "粗陶杯", "第一次拉坯，口有点歪", 40, 2, "杯", "#C4693E"),
        WorkshopItem("tea_pot", "小陶壶", "窑火里滚过一遍的温润", 48, 2, "壶", "#A45A3A"),
        WorkshopItem("glaze_vase", "窑变花瓶", "开窑那刻才知道颜色", 56, 2, "瓶", "#6C63FF"),
        WorkshopItem("tile", "手绘花砖", "给窗台添一块图案", 65, 2, "砖", "#2F8F83"),
        // 3 织造坊
        WorkshopItem("loom", "小织机", "经纬之间，一下午就过去了", 80, 3, "织", "#D65DB1"),
        WorkshopItem("bookmark", "流苏书签", "夹在概率论第 74 页", 92, 3, "签", "#E0556F"),
        WorkshopItem("lamp", "纸罩台灯", "灯一亮，桌角就暖了", 105, 3, "灯", "#E8A31C"),
        WorkshopItem("curtain", "粗布门帘", "挡住走廊的灯，也挡住嘈杂", 120, 3, "帘", "#3B7A57"),
        // 4 巧工阁
        WorkshopItem("ink_bottle", "铜墨水瓶", "写字的人总缺一个趁手的小瓶", 140, 4, "墨", "#2C3E50"),
        WorkshopItem("gear_clock", "齿轮小钟", "每小时响一下，不吵", 165, 4, "钟", "#5B6B73"),
        WorkshopItem("music_box", "八音盒", "上满弦，放一段旧曲子", 190, 4, "音", "#7C5CBF"),
        // 5 星象台
        WorkshopItem("sand_glass", "星砂沙漏", "沙粒里掺了一点夜光粉", 240, 5, "砂", "#3FB8C4"),
        WorkshopItem("star_atlas", "旋转星图", "把课表外的夜晚还给自己", 300, 5, "星", "#4C6FFF"),
        WorkshopItem("lamp_long", "长明灯", "给每个还要熬夜的期末周", 380, 5, "明", "#FFB020")
    )

    fun item(id: String): WorkshopItem? = items.firstOrNull { it.id == id }

    /** 本次专注可获得的工分。 */
    fun rewardCoins(minutes: Int, enforced: Boolean): Int {
        if (minutes <= 0) return 0
        var base = minutes
        if (minutes >= 25) base += 10
        if (minutes >= 50) base += 10
        return if (enforced) Math.round(base * 1.2).toInt() else base
    }

    val tierNames = listOf("木工坊", "陶窑", "织造坊", "巧工阁", "星象台")

    /** 每日订单：按当日累计专注分钟分三档，领取后额外发工分。 */
    data class DailyQuest(val id: String, val targetMinutes: Int, val reward: Int, val zh: String, val en: String)

    val quests = listOf(
        DailyQuest("q1", 25, 15, "专注满 25 分钟", "Focus for 25 minutes"),
        DailyQuest("q2", 50, 25, "专注满 50 分钟", "Focus for 50 minutes"),
        DailyQuest("q3", 75, 35, "专注满 75 分钟", "Focus for 75 minutes")
    )

    /** 中断 / 放弃的罚分：强制模式更重；余额不足时只扣到 0。 */
    fun abandonPenalty(enforced: Boolean): Int = if (enforced) 15 else 8
}
