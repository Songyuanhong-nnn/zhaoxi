package com.zhaoxi.app.town

import com.zhaoxi.app.data.TownTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

// ============================================================================
// 1. NPC 双手持物槽位（每人只有两只手：左手、右手，最多各持 1 件，绝不出现 3+ 件）
// ============================================================================
enum class HeldProp {
    UMBRELLA,          // 雨伞（由天气层绘制伞面，计入左手/右手槽位）
    LANTERN,           // 手提暖光灯笼（照明灯，雾/夜专用暖芯）
    RABBIT_LANTERN,    // 中秋兔子灯
    PALACE_LANTERN,    // 元宵宫灯
    PUMPKIN_LANTERN,   // 万圣南瓜提灯
    SPARKLER,          // 跨年/庆典仙女棒
    FU_CARD,           // 福字斗方
    RED_PACKET,        // 红包
    ZONGZI,            // 粽子
    MUGWORT,           // 艾草菖蒲束
    MOONCAKE,          // 月饼
    OSMANTHUS,         // 桂花枝/菊枝
    FLOWER,            // 鲜花单枝
    BOUQUET,           // 花束
    QINGTUAN,          // 青团小碟
    CANDY_CANE,        // 圣诞拐杖糖
    GIFT_BOX,          // 礼盒
    CANDY_PAIL,        // 讨糖桶
    BALLOON,           // 气球
    MINI_FLAG,         // 小旗
    BOOK,              // 书卷
    HOT_BOWL,          // 热汤圆/粥碗（带热气）
    TEA_CUP            // 热茶盏
}

object HandSlots {
    /** 照明灯类手持道具（本身已是灯，无需再叠加普通手提灯）。 */
    val LANTERN_PROPS = setOf(HeldProp.LANTERN, HeldProp.RABBIT_LANTERN, HeldProp.PALACE_LANTERN, HeldProp.PUMPKIN_LANTERN)

    /**
     * 双手仲裁（返回 Pair(左手道具, 右手道具)，非空数量恒 ≤ 2）：
     * - 冰雹抱头逃命：双手必须空出来护头（两手都 null，伞也收掉）；
     * - 优先级：雨伞（雨天刚需）→ 照明手提灯（雾/夜/灯节刚需）→ 节日民俗小物；
     * - 若节日物本身是灯（宫灯/兔灯/南瓜灯），即使处于照明时段也不重复发普通手提灯。
     */
    fun assignTwoHands(
        wantsUmbrella: Boolean,
        wantsLantern: Boolean,
        festivalProp: HeldProp?,
        hailing: Boolean
    ): Pair<HeldProp?, HeldProp?> {
        if (hailing) return Pair(null, null)
        val effectiveLantern = wantsLantern && (festivalProp == null || festivalProp !in LANTERN_PROPS)
        val ordered = ArrayList<HeldProp>(3)
        if (wantsUmbrella) ordered.add(HeldProp.UMBRELLA)
        if (effectiveLantern) ordered.add(HeldProp.LANTERN)
        if (festivalProp != null) ordered.add(festivalProp)
        val picked = ordered.distinct().take(2)
        return Pair(picked.getOrNull(0), picked.getOrNull(1))
    }

    fun nonNullCount(hands: Pair<HeldProp?, HeldProp?>): Int = (if (hands.first != null) 1 else 0) + (if (hands.second != null) 1 else 0)
}

// ============================================================================
// 2. 主城秩序：行程物件密度分流、居民间与玩家间防拥堵分离、观赏扇形错位站位
// ============================================================================
object TownCrowdControl {
    /** 主城核心活动区（广场与中央街心）同时最多摆放的大体量临时行程摆件上限。 */
    const val MAX_PLAZA_DAY_PROPS_NORMAL = 3
    const val MAX_PLAZA_DAY_PROPS_FESTIVAL = 2
    const val MIN_PROP_SPACING = 48f

    /**
     * 行程氛围物件密度治理（不改原任务数据，只收敛地图同时摆放数量）：
     * - 按优先级排序：未完成的进程/临近带时间的行程优先于其它，同类型去重由上游负责；
     * - 节日当天装饰已多，主城最多同时摆 2 个大体量行程摆件（普通日 3 个）；
     * - 任意保留摆件两两间距必须 ≥ MIN_PROP_SPACING（不满足则跳过该件，不往广场硬塞）。
     */
    fun limitDayProps(
        props: List<TownDayAmbienceProp>,
        festivalActive: Boolean
    ): List<TownDayAmbienceProp> {
        val cap = if (festivalActive) MAX_PLAZA_DAY_PROPS_FESTIVAL else MAX_PLAZA_DAY_PROPS_NORMAL
        val kept = ArrayList<TownDayAmbienceProp>()
        for (p in props) {
            if (kept.size >= cap) break
            val tooClose = kept.any { hypot(p.x - it.x, p.y - it.y) < MIN_PROP_SPACING }
            if (!tooClose) kept.add(p)
        }
        return kept
    }

    /** 庆典围观扇形错位站位（环绕广场观赏点北侧两排弧线，8 个居民一人一位，互不重叠不堵路）。 */
    fun gatherSlot(index: Int, centerX: Float = 420f, centerY: Float = 196f): Pair<Float, Float> {
        val frontRow = intArrayOf(390, 414, 438, 462)
        val backRow = intArrayOf(378, 402, 426, 450, 474)
        return if (index < 4) {
            val x = frontRow[index % 4].toFloat()
            (x to (centerY - 20f - (index % 2) * 4f))
        } else {
            val x = backRow[(index - 4) % 5].toFloat()
            (x to (centerY - 40f - ((index - 4) % 2) * 5f))
        }
    }

    /**
     * 居民防重叠分离力计算（纯函数，便于 JVM 单测）：
     * 给定所有居民当前位置 (x,y)，返回每人本帧应加的位移 (dx,dy)（不含对地形合法性判断，调用方校验 walkable）。
     */
    fun separationVectors(
        positions: List<Pair<Float, Float>>,
        minDist: Float = 12f,
        maxPush: Float = 2.4f
    ): List<Pair<Float, Float>> {
        val n = positions.size
        val dxs = FloatArray(n)
        val dys = FloatArray(n)
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val ax = positions[i].first; val ay = positions[i].second
                val bx = positions[j].first; val by = positions[j].second
                var dx = ax - bx; var dy = ay - by
                var d = sqrt(dx * dx + dy * dy)
                if (d < 0.001f) {
                    // 完全重叠时按编号方向确定性散开，不产生 NaN
                    val ang = (i * 2.399 + j * 0.7).toFloat()
                    dx = cos(ang); dy = sin(ang); d = 1f
                }
                if (d < minDist) {
                    val push = ((minDist - d) / minDist * maxPush).coerceAtMost(maxPush) * 0.5f
                    val ux = dx / d; val uy = dy / d
                    dxs[i] += ux * push; dys[i] += uy * push
                    dxs[j] -= ux * push; dys[j] -= uy * push
                }
            }
        }
        return (0 until n).map { i ->
            val len = sqrt(dxs[i] * dxs[i] + dys[i] * dys[i])
            if (len > maxPush && len > 0.0001f) Pair(dxs[i] / len * maxPush, dys[i] / len * maxPush) else Pair(dxs[i], dys[i])
        }
    }

    /**
     * 玩家与 NPC 防叠人软避让（玩家移动目标点若落在静止 NPC 身体半径 innerR 内，沿切线滑开而不硬堵死玩家）：
     * 返回最终允许的偏移坐标（调用方仍需校验 walkable）。
     */
    fun resolvePlayerNpcAvoidance(
        fromX: Float, fromY: Float, wantX: Float, wantY: Float,
        npcPositions: List<Pair<Float, Float>>,
        innerR: Float = 5.5f
    ): Pair<Float, Float> {
        for ((nx, ny) in npcPositions) {
            val dx = wantX - nx; val dy = wantY - ny
            val d = sqrt(dx * dx + dy * dy)
            if (d < innerR) {
                // 优先保留玩家移动方向的切向分量，沿圆周边缘滑开
                val mvx = wantX - fromX; val mvy = wantY - fromY
                val rx: Float; val ry: Float
                if (d < 0.01f) {
                    val ml = sqrt(mvx * mvx + mvy * mvy)
                    if (ml > 0.001f) { rx = -mvy / ml; ry = mvx / ml } else { rx = 1f; ry = 0f }
                } else {
                    val ux = dx / d; val uy = dy / d
                    // 切向 (-uy, ux)，取与移动方向同向的一侧
                    val tx = -uy; val ty = ux
                    val sign = if (mvx * tx + mvy * ty >= 0f) 1f else -1f
                    rx = tx * sign; ry = ty * sign
                }
                // 外推到半径 innerR 的圆周切点并向外略移 0.6px，再沿移动方向推进一小段
                val candX = nx + (if (d >= 0.01f) dx / d else rx) * innerR + rx * 1.6f
                val candY = ny + (if (d >= 0.01f) dy / d else ry) * innerR + ry * 1.6f
                return Pair(candX, candY)
            }
        }
        return Pair(wantX, wantY)
    }
}

// ============================================================================
// 3. 全年节庆彩蛋目录（浓墨色彩、烟花形态、民俗天景、手持物与专属台词；覆盖全部非 NONE 主题）
// ============================================================================
enum class FireworkStyle { PEONY, CHRYSANTHEMUM, RING, HEART, STAR, WILLOW, BROCADE }

enum class SkyMotif {
    NONE_EXTRA, KONGMING, GALAXY_MAGPIE, FULL_MOON, REINDEER_SLEIGH, HALLOWEEN_NIGHT,
    ROSE_PETALS, GOLDEN_FALL, CANDY_RAIN, FESTIVE_CONFETTI, DRAGON_CLOUD, RIVER_LIGHTS, BOOK_PAGES
}

data class FestivalEggSpec(
    val theme: TownTheme,
    val nameZh: String,
    val colors: List<Long>,          // 浓墨主色（0xFFRRGGBB 不透明色值）
    val fireworkStyle: FireworkStyle,
    val motif: SkyMotif,
    val handProps: List<HeldProp>,
    val detailZh: String,            // 小镇里的民俗细节说明（彩蛋导览与台词）
    val lines: List<String>,         // 居民专属彩蛋气泡台词池（轮流冒泡，细节丰富）
    val midnightCountdown: Boolean = false // 是否启用午夜跨年/除夕守岁倒计时（其余节日显示距下一场烟花秀倒计时）
)

object FestivalEggCatalog {
    private fun c(vararg hex: Long) = hex.toList()

    private val SPECS: Map<TownTheme, FestivalEggSpec> = mapOf(
        TownTheme.NEW_YEAR to FestivalEggSpec(
            TownTheme.NEW_YEAR, "元旦跨年", c(0xFFFF2E4C, 0xFFFFD54A, 0xFFFFFFFF, 0xFF67E8F9), FireworkStyle.BROCADE, SkyMotif.KONGMING,
            listOf(HeldProp.SPARKLER, HeldProp.FU_CARD, HeldProp.RED_PACKET),
            "星愿小庙前立起祖师祈福灯龛，长明灯与红烛通宵不灭；跨年夜全镇居民到庙前广场守岁，午夜钟声敲响后燃放金红锦冠烟花，漫天花雨里互道新年好。",
            listOf("新年第一天，许个踏实的好愿望！", "我把去年的烦恼折成纸船放进溪里啦。", "新年第一支烟花，要站在最亮的地方看！", "祈福灯龛的长明灯亮了一整夜，新的一年稳稳的！"),
            midnightCountdown = true
        ),
        TownTheme.LUNAR_NEW_YEAR to FestivalEggSpec(
            TownTheme.LUNAR_NEW_YEAR, "春节", c(0xFFE53935, 0xFFFFD700, 0xFFFF8F00, 0xFFFF5252), FireworkStyle.PEONY, SkyMotif.DRAGON_CLOUD,
            listOf(HeldProp.FU_CARD, HeldProp.RED_PACKET, HeldProp.SPARKLER),
            "红金牡丹大烟花映亮飞檐，金龙灯影在云间游走；小庙前供起「巧圣·文运祖师」祈福灯龛，老匠人与社婆婆主礼，人人手持福字与红包互道恭喜。",
            listOf("恭喜发财，红包拿来！给你留了个福字～", "年夜饭吃得好饱，出来看金龙烟花消消食。", "我手里的福字是正着贴还是倒着贴呀？", "爆竹声里一岁除，春风送暖入屠苏！"),
            midnightCountdown = true
        ),
        TownTheme.LANTERN to FestivalEggSpec(
            TownTheme.LANTERN, "元宵节", c(0xFFFF3D3D, 0xFFFFB300, 0xFFFF6F91, 0xFFFFE082), FireworkStyle.CHRYSANTHEMUM, SkyMotif.KONGMING,
            listOf(HeldProp.PALACE_LANTERN, HeldProp.HOT_BOWL, HeldProp.SPARKLER),
            "夜空升起成群的暖橘孔明灯与金色菊瓣烟花，居民手提六角宫灯、捧热汤圆在灯谜架下穿梭，兔灯与莲花灯交相辉映。",
            listOf("刚出锅的汤圆，黑芝麻馅的最香！", "这个灯谜我猜了三次才猜中——是「团圆」！", "提着宫灯走百病，今晚不怕夜路黑。", "快看天上的孔明灯，每一盏都带着心愿！"),
            midnightCountdown = false
        ),
        TownTheme.QIXI to FestivalEggSpec(
            TownTheme.QIXI, "七夕", c(0xFFFF5C8A, 0xFFFFC2E2, 0xFFB388FF, 0xFFFFD54F), FireworkStyle.HEART, SkyMotif.GALAXY_MAGPIE,
            listOf(HeldProp.FLOWER, HeldProp.FLOWER, HeldProp.FU_CARD),
            "银汉横贯夜空，喜鹊列队搭桥，牛郎星与织女星遥遥呼应；粉紫金的心形烟花在天幕绽开，居民手持玫瑰与乞巧红绳祈愿。",
            listOf("你看喜鹊排成桥的样子，像不像一条会飞的彩虹？", "今天乞巧，我把针穿得又快又直！", "心形烟花下面许愿，听说特别灵。", "星星隔得那么远都在互相照亮呢。")
        ),
        TownTheme.MID_AUTUMN to FestivalEggSpec(
            TownTheme.MID_AUTUMN, "中秋节", c(0xFFFFD54F, 0xFFFFA000, 0xFFFFF8E1, 0xFFFF7043), FireworkStyle.PEONY, SkyMotif.FULL_MOON,
            listOf(HeldProp.RABBIT_LANTERN, HeldProp.MOONCAKE, HeldProp.OSMANTHUS),
            "天幕升起一轮带桂影玉兔的大满月，金黄桂花雨随风飘落；居民手提兔子灯、捧着花纹月饼分食团圆，月门边摆满桂花灯串。",
            listOf("月饼咸蛋黄馅最好吃，你拿一块！", "今晚的月亮圆得像刚出笼的团子。", "闻到了吗？广场的风里全是桂花香。", "提着兔子灯走一圈，月亮都会跟着你走。")
        ),
        TownTheme.DRAGON_BOAT to FestivalEggSpec(
            TownTheme.DRAGON_BOAT, "端午节", c(0xFF1B8A5A, 0xFF7CB342, 0xFFFFD54F, 0xFFE53935), FireworkStyle.RING, SkyMotif.FESTIVE_CONFETTI,
            listOf(HeldProp.ZONGZI, HeldProp.MUGWORT),
            "青绿粽叶色与金红鼓点烟花在碧空连绽，水面鼓声阵阵，居民手拿三角粽和菖蒲艾草束，门楣挂满驱邪纳福的香囊。",
            listOf("咸肉粽还是蜜枣粽？我两个都要！", "艾草挂门边，蚊虫远远躲开。", "听！河那边的龙舟鼓点越来越密了！", "彩绳系在手腕上，平平安安过端午。")
        ),
        TownTheme.DOUBLE_NINTH to FestivalEggSpec(
            TownTheme.DOUBLE_NINTH, "重阳节", c(0xFFFFB300, 0xFFE65100, 0xFF8D6E63, 0xFFFFD54F), FireworkStyle.WILLOW, SkyMotif.GOLDEN_FALL,
            listOf(HeldProp.OSMANTHUS, HeldProp.TEA_CUP, HeldProp.FLOWER),
            "橙金垂柳烟花如金丝瀑布垂落，漫天金黄菊瓣飞舞，居民手捧菊花茶、簪插茱萸登高望远，小庙旁摆出菊花酒与重阳糕。",
            listOf("登高望远，今年的心愿也要往上长！", "菊花酒温一温更香，敬长辈一杯。", "这枝茱萸红得像小灯笼，别在衣襟上最好看。", "九月初九，久久长长的好日子。")
        ),
        TownTheme.CHRISTMAS to FestivalEggSpec(
            TownTheme.CHRISTMAS, "圣诞节", c(0xFFE53935, 0xFF2E7D32, 0xFFFFD54F, 0xFFFFFFFF), FireworkStyle.STAR, SkyMotif.REINDEER_SLEIGH,
            listOf(HeldProp.CANDY_CANE, HeldProp.GIFT_BOX, HeldProp.SPARKLER),
            "驯鹿拉着载满礼盒的雪橇拖着金色星尘从夜空掠过，红绿金三色星芒烟花与雪花同落，居民手拿拐杖糖与丝带礼盒在圣诞树下交换惊喜。",
            listOf("烟囱里好像有铃铛声！雪橇刚刚飞过去了！", "圣诞树下那个系绿丝带的盒子是不是给我的？", "拐杖糖是薄荷味的，舔一口凉丝丝甜滋滋。", "雪橇划过的地方会掉亮晶晶的星尘！")
        ),
        TownTheme.VALENTINE to FestivalEggSpec(
            TownTheme.VALENTINE, "情人节", c(0xFFE91E63, 0xFFFF80AB, 0xFFD81B60, 0xFFFFD1DC), FireworkStyle.HEART, SkyMotif.ROSE_PETALS,
            listOf(HeldProp.FLOWER, HeldProp.GIFT_BOX, HeldProp.BALLOON),
            "漫天花粉玫瑰花瓣随风旋落，粉金心形烟花在夜空成对绽放，居民手捧红玫瑰与缎带礼盒互赠心意。",
            listOf("这朵玫瑰开得刚刚好，像今天的心情。", "接住这片花瓣，今年会有好运气哦。", "连烟花都是爱心的形状，太犯规了！", "情书我写了三遍，还是觉得当面说更好。")
        ),
        TownTheme.QINGMING to FestivalEggSpec(
            TownTheme.QINGMING, "清明节", c(0xFF66BB6A, 0xFFB2DFDB, 0xFFFFE082, 0xFF81C784), FireworkStyle.WILLOW, SkyMotif.FESTIVE_CONFETTI,
            listOf(HeldProp.QINGTUAN, HeldProp.OSMANTHUS),
            "沙燕风筝牵着长线在春风里摇曳，嫩绿柳芽光点如细雨飘洒，居民手提青团竹屉踏青，春意盎然。",
            listOf("青团蒸好了，艾草汁揉的面就是清香。", "我的沙燕风筝飞得比柳树尖还高！", "春风一吹，柳枝都变软了。", "踏青回来鞋底沾了草籽，春天跟着回家了。")
        ),
        TownTheme.HALLOWEEN to FestivalEggSpec(
            TownTheme.HALLOWEEN, "万圣节", c(0xFFFF6D00, 0xFF8E24AA, 0xFFFFAB00, 0xFF4A148C), FireworkStyle.RING, SkyMotif.HALLOWEEN_NIGHT,
            listOf(HeldProp.PUMPKIN_LANTERN, HeldProp.CANDY_PAIL),
            "橘紫南瓜烟花炸开成鬼脸光环，蝙蝠群掠过紫月，提南瓜灯的小居民挨家挨户讨糖，糖果篮堆得冒尖。",
            listOf("不给糖就捣蛋！我的南瓜桶已经准备好啦！", "看我的南瓜灯，里面的小蜡烛一闪一闪。", "刚才有只蝙蝠从我帽子上飞过去了！", "紫月亮升起来了，幽灵也开始排队领糖喽。")
        ),
        TownTheme.NATIONAL_DAY to FestivalEggSpec(
            TownTheme.NATIONAL_DAY, "国庆节", c(0xFFD32F2F, 0xFFFFD700, 0xFFFF5252, 0xFFFFEB3B), FireworkStyle.STAR, SkyMotif.FESTIVE_CONFETTI,
            listOf(HeldProp.MINI_FLAG, HeldProp.FLOWER),
            "漫天金色五角星礼花与红金彩带齐放，居民挥舞小红旗，红旗花坛映着秋色格外鲜亮。",
            listOf("五星红旗迎风飘扬，胜利歌声多么响亮！", "五角星的烟花太漂亮了，快许愿！", "山河锦绣，今天风都是暖的。", "看我手里的小红旗，挥起来！"),
            midnightCountdown = false
        ),
        TownTheme.LABA to FestivalEggSpec(
            TownTheme.LABA, "腊八节", c(0xFFC62828, 0xFFFF8F00, 0xFFFFE082, 0xFF6D4C41), FireworkStyle.CHRYSANTHEMUM, SkyMotif.NONE_EXTRA,
            listOf(HeldProp.HOT_BOWL, HeldProp.RED_PACKET),
            "腊八粥锅热气腾腾冒香气，红灯笼映着暖光，居民捧热粥碗分享红枣桂圆的甜香，年味从这一碗开始。",
            listOf("腊八粥熬了两个时辰，红枣都煮开花啦！", "腊八蒜泡得翠绿，配饺子最香。", "喝完这碗腊八粥，年就越来越近喽！", "小心烫嘴，吹一吹再喝。")
        ),
        TownTheme.WINTER_SOLSTICE to FestivalEggSpec(
            TownTheme.WINTER_SOLSTICE, "冬至", c(0xFF42A5F5, 0xFFFFCC80, 0xFFFFFFFF, 0xFFFF8A65), FireworkStyle.RING, SkyMotif.NONE_EXTRA,
            listOf(HeldProp.HOT_BOWL, HeldProp.TEA_CUP),
            "暖橘色团圆烟花在冬日晴空绽放，居民围坐吃热腾腾的饺子汤圆，捧着热茶暖手。",
            listOf("冬至大如年，饺子汤圆都上桌啦！", "吃了汤圆又长一岁，团团圆圆。", "北边吃饺子，南边吃汤圆，在我这儿都能吃到！", "数九消寒图今天可以涂上第一笔了。")
        ),
        TownTheme.XIAONIAN to FestivalEggSpec(
            TownTheme.XIAONIAN, "小年", c(0xFFD32F2F, 0xFFFFA000, 0xFFFFD54F, 0xFFFF7043), FireworkStyle.CHRYSANTHEMUM, SkyMotif.KONGMING,
            listOf(HeldProp.FU_CARD, HeldProp.SPARKLER),
            "灶糖瓜甜香飘满小巷，红灯笼糖瓜架点亮暖光，小烟花伴着掸尘迎年的笑声升空。",
            listOf("灶糖又甜又黏牙，吃一块粘住好运！", "掸尘扫房咯，窗花今天也要贴起来！", "小年一到，回家的车票就攥热乎了。", "糖瓜祭灶，新年快要开场啦！")
        ),
        TownTheme.LABOR_DAY to FestivalEggSpec(
            TownTheme.LABOR_DAY, "劳动节", c(0xFFFF7043, 0xFFFFD54F, 0xFF66BB6A, 0xFFFFCA28), FireworkStyle.BROCADE, SkyMotif.FESTIVE_CONFETTI,
            listOf(HeldProp.BOUQUET, HeldProp.MINI_FLAG),
            "金红锦冠礼花献给每一位认真生活的人，鲜花礼篮与奖章光点在街角闪耀。",
            listOf("双手创造价值，今天给自己放个假！", "劳动奖章送给最勤劳的人！", "去郊外走走吧，五一的风最舒服。", "把工具擦得亮亮的，明天继续加油！")
        ),
        TownTheme.CHILDRENS_DAY to FestivalEggSpec(
            TownTheme.CHILDRENS_DAY, "儿童节", c(0xFFFF5D8F, 0xFF42A5F5, 0xFFFFD54F, 0xFF66BB6A), FireworkStyle.RING, SkyMotif.CANDY_RAIN,
            listOf(HeldProp.BALLOON, HeldProp.CANDY_CANE),
            "彩色气球与糖果雨从天而降，双环彩虹烟花一圈套一圈，小风车迎着风呼呼转。",
            listOf("糖果雨下下来啦，快拿帽子接！", "我的风车转得比谁都快！", "今天不想长大，只想吹泡泡！", "纸飞机飞得最高的人赢一颗糖！")
        ),
        TownTheme.MOTHERS_DAY to FestivalEggSpec(
            TownTheme.MOTHERS_DAY, "母亲节", c(0xFFFF80AB, 0xFFF06292, 0xFFFFF0F5, 0xFFFFD54F), FireworkStyle.HEART, SkyMotif.ROSE_PETALS,
            listOf(HeldProp.BOUQUET, HeldProp.FLOWER),
            "康乃馨粉红花雨轻柔飘落，暖心形烟花绽放，居民手捧康乃馨花束把感谢说出口。",
            listOf("这束康乃馨送给世界上最温柔的人。", "妈妈总把最好的留给我，今天换我宠她。", "粉红花雨落下来了，像她的围巾一样暖。", "写一张贺卡，把平时不好意思说的话写上。")
        ),
        TownTheme.FATHERS_DAY to FestivalEggSpec(
            TownTheme.FATHERS_DAY, "父亲节", c(0xFF1E88E5, 0xFFFFD54F, 0xFF90CAF9, 0xFFFFA726), FireworkStyle.STAR, SkyMotif.FESTIVE_CONFETTI,
            listOf(HeldProp.GIFT_BOX, HeldProp.BOOK),
            "蓝金星芒烟花稳稳升起，蓝金丝带礼盒摆放在长桌上，把敬意送给沉默可靠的肩膀。",
            listOf("爸爸话不多，但每次都稳稳接住我。", "蓝金丝带的礼盒里装着自制的钥匙扣。", "带爸爸去喝一壶他最喜欢的茶吧。", "他修的椅子从来都不会晃。")
        ),
        TownTheme.TEACHERS_DAY to FestivalEggSpec(
            TownTheme.TEACHERS_DAY, "教师节", c(0xFFFFCA28, 0xFF26A69A, 0xFFFFF59D, 0xFFEF5350), FireworkStyle.BROCADE, SkyMotif.BOOK_PAGES,
            listOf(HeldProp.BOUQUET, HeldProp.BOOK),
            "书页如白鸽在晨光里翻飞，暖金书卷烟花绽放，居民捧着书卷花束与手写贺卡感谢师恩。",
            listOf("三尺讲台育桃李，一支粉笔写春秋。", "贺卡里我写了那年考试失利时老师对我说的话。", "粉笔灰落在袖口上，都是认真讲过的痕迹。", "今天把办公室的花浇透水再送去。")
        ),
        TownTheme.THANKSGIVING to FestivalEggSpec(
            TownTheme.THANKSGIVING, "感恩节", c(0xFFD84315, 0xFFFFB300, 0xFFFFE0B2, 0xFF8D6E63), FireworkStyle.CHRYSANTHEMUM, SkyMotif.GOLDEN_FALL,
            listOf(HeldProp.FLOWER, HeldProp.HOT_BOWL),
            "金橘秋叶与暖色菊瓣烟花洒满长桌上空，居民带着亲手烤的南瓜派围坐分享今年最想感谢的人。",
            listOf("今年最想感谢的人，就坐在对面。", "烤南瓜派的肉桂香飘了一整条街！", "把感恩的话说出口，一点都不肉麻。", "丰收花环是用晒干的麦穗编成的。")
        )
    )

    // 其余所有非 NONE 主题（小众传统节、民族节、国际日与二十四节气）的精细分组映射（仍保证每节独特配色与民俗词）
    private val EXTRA_PROPS: Map<String, HeldProp> = mapOf(
        "DRAGON_HEAD" to HeldProp.BALLOON, "SHANGSI" to HeldProp.FLOWER, "COLD_FOOD" to HeldProp.QINGTUAN,
        "WATER_SPLASH" to HeldProp.BALLOON, "TORCH_FEST" to HeldProp.SPARKLER, "NAADAM" to HeldProp.MINI_FLAG,
        "ZONG" to HeldProp.ZONGZI, "EASTER" to HeldProp.GIFT_BOX, "APRIL_FOOLS" to HeldProp.GIFT_BOX,
        "ST_PATRICK" to HeldProp.FLOWER, "SAKURA" to HeldProp.FLOWER, "OBON" to HeldProp.PALACE_LANTERN,
        "ZHONGYUAN" to HeldProp.PALACE_LANTERN, "HANYI" to HeldProp.FLOWER, "XIAYUAN" to HeldProp.PALACE_LANTERN,
        "CAT_DAY" to HeldProp.BALLOON, "ICE_CREAM_DAY" to HeldProp.HOT_BOWL, "BEER_FEST" to HeldProp.TEA_CUP,
        "DAY_OF_DEAD" to HeldProp.PUMPKIN_LANTERN, "WORLD_BOOK_DAY" to HeldProp.BOOK, "ADULT_DAY" to HeldProp.FLOWER,
        "WOMENS_DAY" to HeldProp.BOUQUET, "WHITE_VALENTINE" to HeldProp.FLOWER, "CARNIVAL" to HeldProp.BALLOON,
        "NURSES_DAY" to HeldProp.BOUQUET, "YOUTH_DAY" to HeldProp.BOUQUET, "ARBOR_DAY" to HeldProp.OSMANTHUS,
        "EARTH_DAY" to HeldProp.OSMANTHUS, "SAN_YUE_SAN" to HeldProp.FLOWER, "SISTERS_FEST" to HeldProp.BOUQUET,
        "REN_DAY" to HeldProp.HOT_BOWL, "FLOWER_DAY" to HeldProp.BOUQUET, "SUN_BATH" to HeldProp.BOOK
    )

    private val ALL_SPECS: Map<TownTheme, FestivalEggSpec> by lazy {
        val out = LinkedHashMap<TownTheme, FestivalEggSpec>()
        out.putAll(SPECS)
        for (theme in TownTheme.values()) {
            if (theme == TownTheme.NONE || out.containsKey(theme)) continue
            val info = com.zhaoxi.app.data.TownFestival.label(theme)
            val nm = info?.first ?: theme.name
            val yearNow = java.time.LocalDate.now().year
            val zhActMap = (com.zhaoxi.app.data.TownFestival.rangesForYear(yearNow) + com.zhaoxi.app.data.TownFestival.rangesForYear(yearNow + 1))
                .associate { it.theme to it.activityZh }
            val act = zhActMap[theme]?.takeIf { it.isNotBlank() } ?: (nm + "民俗游园")
            val isSolar = theme in setOf(
                TownTheme.LICHUN, TownTheme.YUSHUI, TownTheme.JINGZHE, TownTheme.CHUNFEN, TownTheme.GUAYU, TownTheme.LIXIA,
                TownTheme.XIAOMAN, TownTheme.MANGZHONG, TownTheme.XIAZHI, TownTheme.XIAOSHU, TownTheme.DASHU, TownTheme.LIQIU,
                TownTheme.CHUSHU, TownTheme.BAILU, TownTheme.QIUFEN, TownTheme.HANLU, TownTheme.SHUANGJIANG, TownTheme.LIDONG,
                TownTheme.XIAOXUE, TownTheme.DAXUE, TownTheme.XIAOHAN, TownTheme.DAHAN
            )
            val basePalette = when {
                nm.contains("春") || nm.contains("桃") || nm.contains("花") || nm.contains("樱") -> c(0xFFFF6B9D, 0xFFFFC1E3, 0xFF81C784, 0xFFFFD54F)
                nm.contains("夏") || nm.contains("暑") || nm.contains("小满") || nm.contains("芒种") -> c(0xFF26A69A, 0xFFFF7043, 0xFFFFD54F, 0xFF66BB6A)
                nm.contains("秋") || nm.contains("白露") || nm.contains("寒露") || nm.contains("霜降") -> c(0xFFFFA726, 0xFFD84315, 0xFFFFD54F, 0xFFFFECB3)
                nm.contains("冬") || nm.contains("雪") || nm.contains("寒") -> c(0xFF42A5F5, 0xFF90CAF9, 0xFFFFFFFF, 0xFFFFB74D)
                nm.contains("水") || nm.contains("海") || nm.contains("地球") || nm.contains("环境") -> c(0xFF29B6F6, 0xFF26C6DA, 0xFFB2EBF2, 0xFF66BB6A)
                else -> c(0xFFFF5D73, 0xFFFFD54F, 0xFF4CC9F0, 0xFFB388FF)
            }
            val style = when (theme.ordinal % 5) {
                0 -> FireworkStyle.CHRYSANTHEMUM
                1 -> FireworkStyle.RING
                2 -> FireworkStyle.STAR
                3 -> FireworkStyle.WILLOW
                else -> FireworkStyle.BROCADE
            }
            val prop = EXTRA_PROPS[theme.name] ?: if (isSolar) {
                when (theme.name) {
                    "LICHUN", "JINGZHE", "CHUNFEN" -> HeldProp.FLOWER
                    "XIAZHI", "XIAOSHU", "DASHU" -> HeldProp.LANTERN
                    "BAILU", "QIUFEN", "HANLU" -> HeldProp.TEA_CUP
                    "LIDONG", "XIAOXUE", "DAXUE", "XIAOHAN", "DAHAN" -> HeldProp.HOT_BOWL
                    else -> HeldProp.OSMANTHUS
                }
            } else {
                listOf(HeldProp.LANTERN, HeldProp.FLOWER, HeldProp.GIFT_BOX, HeldProp.SPARKLER)[theme.ordinal % 4]
            }
            val motif = when {
                isSolar && basePalette[2] == 0xFFFFFFFFL -> SkyMotif.GOLDEN_FALL
                isSolar -> SkyMotif.ROSE_PETALS
                theme == TownTheme.OBON || theme == TownTheme.ZHONGYUAN -> SkyMotif.RIVER_LIGHTS
                theme == TownTheme.SAKURA || theme == TownTheme.FLOWER_DAY -> SkyMotif.ROSE_PETALS
                else -> SkyMotif.FESTIVE_CONFETTI
            }
            out[theme] = FestivalEggSpec(
                theme = theme, nameZh = nm, colors = basePalette, fireworkStyle = style, motif = motif,
                handProps = listOf(prop, HeldProp.SPARKLER),
                detailZh = "${nm}彩蛋：小镇换上「$act」主题色彩，夜空绽放专属配色烟花，居民手持应节小物互相道贺，街角灯火与民俗陈设同步点亮。",
                lines = listOf("今天是${nm}，$act！", "小镇也换上${nm}的节日颜色啦，快看天上！", "应节小物拿在手里，节日仪式感满满。", "把${nm}的祝福也送给你，天天顺遂！")
            )
        }
        out
    }

    fun specFor(theme: TownTheme): FestivalEggSpec? = if (theme == TownTheme.NONE) null else ALL_SPECS[theme]

    /** 给定时间计算「午夜守岁倒计时」剩余毫秒（仅跨年/除夕/元旦守岁场景返回非空，其余返回 null）。 */
    fun midnightCountdownRemainingMs(nowMs: Long, theme: TownTheme, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val spec = specFor(theme) ?: return null
        if (!spec.midnightCountdown) return null
        val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMs), zone)
        val nextMidnight = dt.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return (nextMidnight - nowMs).coerceAtLeast(0L)
    }

    /**
     * 下一场「烟花盛典」倒计时（每 5 分钟一场：整 0、5、10… 分钟绽放一轮主题烟花，左上角实时显示 mm:ss）。
     * 返回 Pair(距下一场秒数, 当前周期起点毫秒)。
     */
    fun nextFireworkShow(nowMs: Long): Pair<Int, Long> {
        val period = 5 * 60 * 1000L
        val nextBoundary = ((nowMs / period) + 1) * period
        val sec = ((nextBoundary - nowMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        return Pair(sec, nextBoundary - period)
    }

    /** 格式化 mm:ss。 */
    fun formatMmSs(totalSec: Int): String {
        val s = totalSec.coerceAtLeast(0)
        return "%02d:%02d".format(s / 60, s % 60)
    }
}
