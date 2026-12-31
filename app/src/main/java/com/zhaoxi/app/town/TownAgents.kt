package com.zhaoxi.app.town

import com.zhaoxi.app.ui.screens.TownScene
import com.zhaoxi.app.ui.screens.TownWorldGeometry
import java.time.Instant
import java.time.ZoneId
import kotlin.math.pow
import kotlin.random.Random

/**
 * 朝夕镇 · 生成式居民引擎（参照 Stanford generative_agents / Smallville 的四件套：
 * 记忆流 memory stream → 检索 retrieval → 反思 reflection → 规划/日程 planning）。
 *
 * 完全离线、确定性运行：不依赖网络与大模型，双端（Android / Web）共享同一套数据与规则；
 * 居民按真实时钟的日程在小镇里走动、互相搭话、记住玩家说过的话，并在记忆累积到阈值时形成反思。
 */
interface TownMemoryStore {
    fun load(): String?
    fun save(data: String)
}

const val KIND_OBS = "obs"
const val KIND_CHAT = "chat"
const val KIND_DIALOG = "dialog"
const val KIND_REFLECT = "reflect"

data class Block(val fromMin: Int, val loc: String, val actZh: String, val actEn: String)

data class Seed(val kind: String, val zh: String, val en: String, val tags: List<String>, val imp: Int)

data class AgentDef(
    val id: String,
    val zh: String,
    val en: String,
    val roleZh: String,
    val roleEn: String,
    val shirt: Long,
    val hair: Long,
    val pants: Long,
    val skin: Long,
    val hat: Boolean,
    val blocks: List<Block>,
    val seeds: List<Seed>
)

data class Spot(val id: String, val zh: String, val en: String, val x: Float, val y: Float, val topic: String)

class Mem(
    var kind: String,
    var zh: String,
    var en: String,
    var tags: MutableList<String>,
    var importance: Int,
    var ts: Long,
    var lastAccess: Long
)

data class AgentLine(val zh: String, val en: String)

data class Topic(val id: String, val zh: String, val en: String)

data class PlanRow(val zh: String, val en: String, val current: Boolean)

data class ExtraPlan(val zh: String, val en: String, val at: Long)

class TimedLine(val at: Long, val until: Long, val line: AgentLine)

/** 运行时的一个居民：位置、当前日程、记忆流、反思、对话气泡。 */
class Person(val def: AgentDef, val index: Int) {
    var x: Float = 0f
    var y: Float = 0f
    var facing: Int = 1
    var locId: String = "dorm"
    var blockFrom: Int = -1
    var actZh: String = ""
    var actEn: String = ""
    var arrived: Boolean = true
    var walking: Boolean = false
    internal val path = ArrayDeque<Pair<Float, Float>>()
    val memories = mutableListOf<Mem>()
    val reflections = mutableListOf<Mem>()
    val extras = mutableListOf<ExtraPlan>()
    var lastReflectAt: Long = 0L
    var metPlayer: Boolean = false
    var bubbleZh: String? = null
    var bubbleEn: String? = null
    var bubbleUntil: Long = 0L
    val queue = ArrayDeque<TimedLine>()
    var chatBusyUntil: Long = 0L
    var lastPlayerTalk: Long = 0L
    var affinity: Int = 0
    var giftLevel: Int = 0
    var followUntil: Long = 0L
    var nextGreetAt: Long = 0L
    /** 原地微散步目标与下次散步时刻：到了日程地点后也会每隔几秒走两步、看看四周，不再傻站着。 */
    internal var wanderX: Float? = null
    internal var wanderY: Float? = null
    internal var stuckDetours: Int = 0
    internal var navGoalX: Float = Float.NaN
    internal var navGoalY: Float = Float.NaN
    internal var navStallMs: Float = 0f
    internal var navLastRepathAt: Long = 0L
    var nextWanderAt: Long = 0L
    internal var headingToDorm: Boolean = false

    val isAsleep: Boolean get() = actZh.contains("睡")
}

data class TownItem(val id: String, val zh: String, val en: String, val glyph: String)

/** 背包 / 钓获 / 委托 / 好感系统用到的物品目录。 */
val TOWN_ITEMS: List<TownItem> = (listOf(
    // 采集 / 钓获 / 材料
    TownItem("flower", "小野花", "Wildflower", "🌼"),
    TownItem("fish_carp", "鲫鱼", "Crucian carp", "🐟"),
    TownItem("fish_koi", "锦鲤", "Koi", "🎏"),
    TownItem("old_boot", "旧靴子", "Old boot", "🥾"),
    TownItem("star_sand", "星砂", "Star sand", "✨"),
    TownItem("book_note", "读书笔记", "Reading notes", "📖"),
    TownItem("veggie", "时蔬", "Fresh vegetables", "🥬"),
    TownItem("wood_scrap", "边角木料", "Wood offcut", "🪵"),
    TownItem("clay_lump", "陶土", "Clay lump", "🧱"),
    TownItem("yarn", "线团", "Ball of yarn", "🧶"),
    TownItem("gear", "小齿轮", "Small gear", "⚙️"),
    // 食材
    TownItem("tomato", "番茄", "Tomato", "🍅"),
    TownItem("egg", "鸡蛋", "Egg", "🥚"),
    TownItem("greens", "青菜", "Greens", "🥬"),
    TownItem("rice", "米饭", "Bowl of rice", "🍚"),
    TownItem("noodle", "面条", "Noodles", "🍜"),
    TownItem("chicken", "鸡腿", "Chicken leg", "🍗"),
    TownItem("pork", "五花肉", "Pork belly", "🥓"),
    TownItem("potato", "土豆", "Potato", "🥔"),
    TownItem("carrot", "胡萝卜", "Carrot", "🥕"),
    TownItem("mushroom", "香菇", "Shiitake", "🍄"),
    TownItem("tofu", "豆腐", "Tofu", "🧊"),
    TownItem("seaweed", "紫菜", "Seaweed", "🌿"),
    // 饮品
    TownItem("coffee_cup", "外带咖啡", "Takeaway coffee", "☕"),
    TownItem("americano", "美式咖啡", "Americano", "☕"),
    TownItem("latte", "拿铁", "Latte", "🥛"),
    TownItem("mocha", "摩卡", "Mocha", "🍫"),
    TownItem("cocoa", "热可可", "Hot cocoa", "🍫"),
    // 成品菜
    TownItem("tomato_egg", "番茄炒蛋", "Tomato & egg", "🍳"),
    TownItem("tomato_egg_rice", "番茄炒蛋盖饭", "Tomato-egg rice bowl", "🍛"),
    TownItem("chicken_rice", "红烧鸡腿饭", "Braised chicken rice", "🍗"),
    TownItem("noodle_soup", "阳春面", "Plain noodle soup", "🍜"),
    TownItem("seaweed_soup", "紫菜蛋花汤", "Seaweed egg-drop soup", "🥣"),
    TownItem("egg_fried_rice", "蛋炒饭", "Egg fried rice", "🍚"),
    TownItem("pork_rice", "红烧肉盖饭", "Braised pork rice", "🍱"),
    TownItem("mushroom_tofu", "香菇豆腐汤", "Mushroom tofu soup", "🍲"),
    TownItem("veggie_stir", "清炒时蔬", "Stir-fried greens", "🥬"),
    TownItem("fish_soup", "鲫鱼汤", "Crucian carp soup", "🍲"),
    TownItem("home_cooked", "家常菜", "Home-style dish", "🥘"),
    // v2.13：大农场与果园新增物产
    TownItem("strawberry", "草莓", "Strawberry", "🍓"),
    TownItem("pumpkin", "南瓜", "Pumpkin", "🎃"),
    TownItem("apple", "苹果", "Apple", "🍎"),
    TownItem("honey", "百花蜂蜜", "Wildflower honey", "🍯"),
    TownItem("bread", "蜂蜜小面包", "Honey bread roll", "🍞"),
    TownItem("gingerbread", "圣诞姜饼", "Gingerbread cookie", "🍪")
) + FishingGame.SPECIES.map { TownItem(it.itemId, it.zh, it.en, it.glyph) }
).distinctBy { it.id }

fun itemOf(id: String): TownItem = TOWN_ITEMS.firstOrNull { it.id == id } ?: TownItem(id, id, id, "•")

/** v2.6：小镇生活 2.0 —— 菜谱 / 吃喝 / 菜单 / 摊位（与网页端 town_agents.js 同一套 id 与数值）。 */
data class TownRecipe(val id: String, val need: List<Pair<String, Int>>, val zh: String, val en: String, val glyph: String, val descZh: String, val descEn: String)
data class TownMenuEntry(val id: String, val price: Int, val zh: String, val en: String)
data class TownEatMeta(val full: Int, val exp: Int, val lineZh: String, val lineEn: String)

val TOWN_RECIPES: List<TownRecipe> = listOf(
    TownRecipe("tomato_egg", listOf("tomato" to 1, "egg" to 2), "番茄炒蛋", "Tomato & egg", "🍳", "番茄炒出沙，鸡蛋滑嫩，拌饭最香", "Tomato cooked down, eggs still soft"),
    TownRecipe("noodle_soup", listOf("noodle" to 1, "greens" to 1), "阳春面", "Plain noodle soup", "🍜", "一勺猪油一撮葱花，汤清面弹", "Clear broth, springy noodles"),
    TownRecipe("seaweed_soup", listOf("seaweed" to 1, "egg" to 1), "紫菜蛋花汤", "Seaweed egg-drop soup", "🥣", "紫菜一撕，蛋液一淋，汤花就开了", "Seaweed torn, egg drizzled"),
    TownRecipe("egg_fried_rice", listOf("rice" to 1, "egg" to 1, "carrot" to 1), "蛋炒饭", "Egg fried rice", "🍚", "隔夜饭粒粒分明，锅气十足", "Day-old rice, one smoky wok"),
    TownRecipe("chicken_rice", listOf("chicken" to 1, "rice" to 1), "红烧鸡腿饭", "Braised chicken rice", "🍗", "鸡腿收汁浇在饭上，油亮亮的一份", "Glossy chicken leg over rice"),
    TownRecipe("pork_rice", listOf("pork" to 1, "rice" to 1, "potato" to 1), "红烧肉盖饭", "Braised pork rice", "🍱", "五花肉炖到入口即化，土豆吸满汤汁", "Melt-in-mouth pork belly"),
    TownRecipe("mushroom_tofu", listOf("mushroom" to 1, "tofu" to 1), "香菇豆腐汤", "Mushroom tofu soup", "🍲", "蘑菇的鲜和豆腐的嫩都化在汤里", "Mushroom umami and soft tofu"),
    TownRecipe("veggie_stir", listOf("greens" to 1, "tomato" to 1), "清炒时蔬", "Stir-fried greens", "🥬", "旺火快炒，颜色刚变得透亮就起锅", "Flash-fried greens"),
    TownRecipe("fish_soup", listOf("fish_carp" to 1), "鲫鱼汤", "Crucian carp soup", "🍲", "鲫鱼下锅，小火煨成奶白的汤", "Simmer carp into a milky soup")
)
val TOWN_CANTEEN_MENU: List<TownMenuEntry> = listOf(
    TownMenuEntry("tomato_egg_rice", 8, "番茄炒蛋盖饭", "Tomato-egg rice bowl"),
    TownMenuEntry("chicken_rice", 12, "红烧鸡腿饭", "Braised chicken rice"),
    TownMenuEntry("noodle_soup", 6, "阳春面", "Plain noodle soup"),
    TownMenuEntry("seaweed_soup", 4, "紫菜蛋花汤", "Seaweed egg-drop soup"),
    TownMenuEntry("egg_fried_rice", 7, "蛋炒饭", "Egg fried rice"),
    TownMenuEntry("veggie_stir", 5, "清炒时蔬", "Stir-fried greens")
)
val TOWN_CAFE_MENU: List<TownMenuEntry> = listOf(
    TownMenuEntry("americano", 6, "美式咖啡", "Americano"),
    TownMenuEntry("latte", 8, "拿铁", "Latte"),
    TownMenuEntry("mocha", 8, "摩卡", "Mocha"),
    TownMenuEntry("cocoa", 6, "热可可", "Hot cocoa"),
    TownMenuEntry("coffee_cup", 6, "外带咖啡", "Takeaway coffee")
)
val TOWN_MARKET: Map<String, List<Pair<String, Int>>> = mapOf(
    "veg" to listOf("tomato" to 2, "greens" to 2, "potato" to 2, "carrot" to 2, "mushroom" to 3, "tofu" to 2),
    "store" to listOf("egg" to 1, "rice" to 2, "noodle" to 3, "chicken" to 5, "pork" to 6, "seaweed" to 2)
)
val TOWN_EAT: Map<String, TownEatMeta> = mapOf(
    "tomato_egg" to TownEatMeta(28, 14, "酸甜的茄汁裹着嫩蛋，就着米饭能吃下两碗。", "Sweet-tangy tomato coats soft eggs — easily two bowls of rice."),
    "tomato_egg_rice" to TownEatMeta(38, 16, "一大勺番茄炒蛋浇在米饭上，汤汁把米粒都浸透了。", "A big spoonful of tomato-egg over rice, sauce soaking every grain."),
    "chicken_rice" to TownEatMeta(42, 18, "鸡腿炖得脱骨，酱汁拌饭咸香正好。", "The chicken falls off the bone; the sauce is just right on rice."),
    "noodle_soup" to TownEatMeta(32, 14, "面汤清亮，一口下去从嗓子暖到胃里。", "Clear broth — warmth runs from throat to stomach."),
    "seaweed_soup" to TownEatMeta(20, 10, "紫菜滑，蛋花嫩，汤是咸鲜的。", "Slippery seaweed, silky egg ribbons, savoury broth."),
    "egg_fried_rice" to TownEatMeta(38, 16, "米粒裹着蛋液，一口下去有锅气。", "Each grain coated in egg — a proper wok breath."),
    "pork_rice" to TownEatMeta(46, 20, "红烧肉入口即化，土豆吸满了肉汁。", "Pork belly melts in the mouth; the potato drinks up the gravy."),
    "mushroom_tofu" to TownEatMeta(28, 13, "香菇的鲜和豆腐的嫩都在汤里了。", "Mushroom savour and soft tofu in one bowl."),
    "veggie_stir" to TownEatMeta(24, 12, "旺火快炒，青菜还带着脆。", "Flash-fried — the greens still have a crunch."),
    "fish_soup" to TownEatMeta(34, 18, "汤已经熬成奶白色，鲜得舌头都打颤。", "Simmered milky white — the flavour makes your tongue tingle."),
    "home_cooked" to TownEatMeta(36, 16, "家里的味道，吃着吃着就想起妈妈的手艺。", "The taste of home — with every bite you think of Mum's cooking."),
    "americano" to TownEatMeta(4, 8, "苦味干净，脑子一下子醒了。", "Clean bitterness — your mind snaps awake."),
    "latte" to TownEatMeta(8, 10, "奶泡绵密，咖啡的苦被温柔地包住。", "Velvety foam softens the coffee bite."),
    "mocha" to TownEatMeta(10, 10, "可可和咖啡混在一起，甜得很踏实。", "Cocoa meets coffee — grounding sweetness."),
    "cocoa" to TownEatMeta(10, 8, "热可可捧在手里，整个人都暖了。", "A cup of hot cocoa warms you through."),
    "coffee_cup" to TownEatMeta(3, 6, "纸杯外带，边走边喝，脚步都快了些。", "A takeaway cup — you walk a little faster."),
    "bread" to TownEatMeta(22, 10, "麦香混着蜂蜜甜味，外皮微脆里面松软。", "Warm crust with soft honey-sweet crumb."),
    "apple" to TownEatMeta(12, 6, "咔嚓一口脆响，汁水很足。", "Crisp and juicy."),
    "strawberry" to TownEatMeta(10, 7, "酸甜刚好，一口一颗停不下来。", "Sweet and tart, one after another."),
    "gingerbread" to TownEatMeta(18, 12, "姜香混着肉桂甜味，酥脆暖心，一口就有圣诞的味道。", "Spiced, sweet and crisp — pure Christmas in a bite.")
) + FishingGame.SPECIES.associate { it.itemId to TownEatMeta(it.fullness, it.exp, it.eatLineZh, it.eatLineEn) }

/** 每位居民的礼物偏好、回礼与「手艺小课」。 */
data class AgentExtra(
    val favGift: String,
    val likedGifts: List<String>,
    val returnGift: String,
    val lessonZh: String,
    val lessonEn: String
)

val AGENT_EXTRAS: Map<String, AgentExtra> = mapOf(
    "mo" to AgentExtra("coffee_cup", listOf("book_note", "fish_carp"), "book_note",
        "刨木头讲究顺着纹理走，急着逆纹推，木头会崩口。", "Plane with the grain — force it against the grain and the wood tears."),
    "tao" to AgentExtra("flower", listOf("fish_koi", "coffee_cup"), "flower",
        "拉坯的时候手要稳、心要慢，坯子才不会歪。", "Keep your hands steady and your mind slow on the wheel, and the pot stays true."),
    "zhi" to AgentExtra("coffee_cup", listOf("flower", "book_note"), "coffee_cup",
        "换线的时候先松经，再一点一点收紧，布面才平。", "Loosen the warp before changing thread, then tighten it bit by bit to keep the cloth even."),
    "jiang" to AgentExtra("book_note", listOf("coffee_cup", "fish_carp"), "book_note",
        "修东西先别急着拆，先看它是怎么动起来的。", "Before taking something apart, watch how it moves."),
    "xing" to AgentExtra("star_sand", listOf("coffee_cup", "book_note"), "star_sand",
        "看星星先别贪多，认准一颗，记牢它的位置。", "Don't chase every star — learn one well and remember where it sits."),
    "he" to AgentExtra("book_note", listOf("flower", "coffee_cup"), "book_note",
        "整理书架时按你看它的方式摆，下一次就能顺手找到。", "Shelve books the way you'd look for them, and you'll find them easily next time."),
    "man" to AgentExtra("fish_carp", listOf("fish_koi", "flower"), "fish_koi",
        "炖汤要先大火烧开，再小火慢慢煨，急不得。", "Bring soup to a boil, then let it simmer low — no rushing."),
    "tang" to AgentExtra("flower", listOf("book_note", "coffee_cup"), "flower",
        "手冲的时候水温别太高，九十度出头，苦味就少一点。", "Keep pour-over water just over ninety degrees — the bitterness stays gentle.")
)

/** 好感度等级：0 陌生 / 1 点头之交 / 2 朋友 / 3 好友 / 4 挚友。 */
fun affinityLevel(a: Int): Int = when {
    a >= 85 -> 4
    a >= 60 -> 3
    a >= 30 -> 2
    a >= 10 -> 1
    else -> 0
}

fun affinityLevelName(a: Int): Pair<String, String> = when (affinityLevel(a)) {
    4 -> ("挚友" to "Best friend")
    3 -> ("好友" to "Close friend")
    2 -> ("朋友" to "Friend")
    1 -> ("点头之交" to "Acquaintance")
    else -> ("陌生" to "Stranger")
}

data class Gain(val line: AgentLine, val itemId: String? = null)

data class TownQuest(val id: String, val zh: String, val en: String, val progress: Int, val target: Int, val reward: Int, val claimed: Boolean, val ready: Boolean)

data class FishLine(val zh: String, val en: String)

private fun b(h: Int, m: Int, loc: String, zh: String, en: String) = Block(h * 60 + m, loc, zh, en)
private fun obs(zh: String, en: String, tags: List<String>, imp: Int) = Seed(KIND_OBS, zh, en, tags, imp)
private fun refl(zh: String, en: String, tags: List<String>) = Seed(KIND_REFLECT, zh, en, tags, 8)

/** 可去的地方（落脚点坐标在 480×300 的小镇世界里）。 */
val SPOTS: List<Spot> = listOf(
    Spot("workshop", "木工坊", "Carpentry", 46f, 120f, "craft"),
    Spot("kiln", "陶窑", "Kiln", 112f, 120f, "craft"),
    Spot("weaving", "织造坊", "Weaving Mill", 178f, 120f, "craft"),
    Spot("shop", "巧工阁", "Gadget Shop", 244f, 120f, "craft"),
    Spot("star", "星象台", "Observatory", 310f, 120f, "stars"),
    Spot("library", "图书馆", "Library", 400f, 124f, "books"),
    Spot("cafe", "咖啡馆", "Café", 84f, 232f, "food"),
    Spot("canteen", "食堂", "Canteen", 238f, 232f, "food"),
    Spot("dorm", "宿舍", "Dorm", 396f, 232f, "dorm"),
    Spot("plaza", "广场", "Plaza", 286f, 190f, "plaza"),
    Spot("pond", "池塘", "Pond", 124f, 208f, "pond")
)

fun spotOf(id: String): Spot = SPOTS.firstOrNull { it.id == id } ?: SPOTS.last()
fun locName(id: String, en: Boolean): String = if (en) spotOf(id).en else spotOf(id).zh

// ------------------------------------------------------------------ 八位居民与日程
val AGENT_DEFS: List<AgentDef> = listOf(
    AgentDef(
        "mo", "阿墨", "Mo", "木工坊学徒", "carpentry apprentice",
        0xFFB9803F, 0xFF2A1F1A, 0xFF33465E, 0xFFF5CDA6, false,
        listOf(
            b(0, 0, "dorm", "睡着了", "fast asleep"),
            b(7, 0, "canteen", "吃早饭", "having breakfast"),
            b(8, 0, "workshop", "刨木头，做今天的订单", "planing wood for today's orders"),
            b(12, 0, "canteen", "吃午饭", "having lunch"),
            b(12, 40, "workshop", "接着做木工活", "back at the workbench"),
            b(18, 0, "canteen", "吃晚饭", "having dinner"),
            b(19, 0, "plaza", "溜达消食", "strolling around the plaza"),
            b(21, 30, "dorm", "睡下了", "fast asleep")
        ),
        listOf(
            obs("我答应今天把那张小木凳的榫头打磨好。", "I promised to finish sanding the tenons on that little stool today.", listOf("craft", "plan"), 5),
            obs("广场那棵树下很凉快，午休去那儿坐过。", "The tree by the plaza is nice and shady — I sat there at noon.", listOf("plaza"), 3),
            refl("做木工最要紧的是耐心，急不得。", "Carpentry is mostly patience — rushing never helps.", listOf("craft"))
        )
    ),
    AgentDef(
        "tao", "小陶", "Tao", "陶窑学徒", "pottery apprentice",
        0xFFC4693E, 0xFF4A3427, 0xFF5B3A22, 0xFFF0C39B, false,
        listOf(
            b(0, 0, "dorm", "睡着了", "fast asleep"),
            b(7, 20, "pond", "发呆找灵感", "daydreaming by the pond for ideas"),
            b(8, 30, "kiln", "拉坯，给陶罐找形状", "throwing clay and shaping pots"),
            b(12, 0, "canteen", "吃午饭", "having lunch"),
            b(13, 0, "kiln", "给陶坯上釉", "glazing the unfired clay"),
            b(17, 30, "pond", "洗手，看一会儿鱼", "washing up and watching the fish"),
            b(19, 0, "canteen", "吃晚饭", "having dinner"),
            b(20, 0, "plaza", "看大家聊天", "watching people chat on the plaza"),
            b(22, 5, "dorm", "回宿舍睡觉", "back to dorm to sleep")
        ),
        listOf(
            obs("今天拉坯的时候，泥总想歪到一边去。", "The clay kept leaning to one side on the wheel today.", listOf("craft"), 4),
            obs("池塘的锦鲤今天游得特别慢。", "The koi in the pond were swimming extra slowly today.", listOf("pond"), 3),
            refl("慢一点，东西才做得细。", "Go slower and the work comes out finer.", listOf("craft"))
        )
    ),
    AgentDef(
        "zhi", "阿织", "Zhi", "织造坊学徒", "weaving apprentice",
        0xFFD65DB1, 0xFF2E2320, 0xFF4A3F63, 0xFFF5CDA6, false,
        listOf(
            b(0, 0, "dorm", "睡着了", "fast asleep"),
            b(7, 0, "cafe", "喝一杯拿铁，理一理今天的线", "sipping a latte and sorting today's threads"),
            b(8, 30, "weaving", "织布，换新花样", "weaving a new pattern"),
            b(12, 0, "canteen", "吃午饭", "having lunch"),
            b(12, 40, "weaving", "整理经线", "tending the warp threads"),
            b(18, 0, "plaza", "散步", "taking a walk"),
            b(19, 30, "cafe", "坐在窗边看人来人往", "watching people pass from the café window"),
            b(21, 45, "dorm", "回宿舍睡觉", "back to dorm for sleep")
        ),
        listOf(
            obs("新染的茜红很衬秋天的颜色。", "The newly dyed madder red suits the autumn light.", listOf("craft"), 4),
            obs("咖啡馆窗边的位置很安静。", "The window seat at the café is nice and quiet.", listOf("food", "cafe"), 3),
            refl("把一根线织进布里，日子就有了纹路。", "Weave one thread into the cloth and the day gains a texture.", listOf("craft"))
        )
    ),
    AgentDef(
        "jiang", "老匠", "Jiang", "巧工阁店主", "gadget shop owner",
        0xFF2F7E78, 0xFFE8E4DC, 0xFF3B3B3B, 0xFFE8B98E, true,
        listOf(
            b(0, 0, "dorm", "睡着了", "fast asleep"),
            b(6, 30, "pond", "打太极，活动筋骨", "practising tai chi by the pond"),
            b(8, 0, "shop", "开门修钟表、卖小器物", "opening up to fix clocks and sell gadgets"),
            b(11, 30, "canteen", "吃午饭", "having lunch"),
            b(12, 30, "shop", "教人修小齿轮", "teaching people to fix small gears"),
            b(17, 0, "library", "翻旧图纸", "digging through old blueprints"),
            b(18, 30, "canteen", "吃晚饭", "having dinner"),
            b(19, 30, "plaza", "和人下棋聊天", "playing chess and chatting on the plaza"),
            b(22, 20, "dorm", "关铺回宿舍睡觉", "closing shop, heading to dorm")
        ),
        listOf(
            obs("图书馆的旧图纸里有一张水车图，很有意思。", "There is a lovely waterwheel drawing among the old blueprints at the library.", listOf("books", "craft"), 5),
            obs("修东西之前，先弄清它是怎么坏的。", "Before fixing something, find out how it broke.", listOf("craft"), 4),
            refl("东西旧了不可怕，修一修还能陪人很多年。", "Old things are not scary — fix them and they stay with you for years.", listOf("craft"))
        )
    ),
    AgentDef(
        "xing", "星野", "Xing", "星象台观测员", "observatory keeper",
        0xFF3D5DBF, 0xFF1E1A17, 0xFF2C3E55, 0xFFF0C39B, false,
        listOf(
            b(0, 0, "dorm", "在宿舍睡觉", "asleep in the dorm"),
            b(0, 40, "dorm", "补觉，天亮才睡", "catching up on sleep until late morning"),
            b(9, 30, "cafe", "早午餐，配一杯咖啡", "having brunch with a coffee"),
            b(10, 30, "library", "查星历，做观测记录", "checking ephemerides at the library"),
            b(12, 30, "canteen", "吃午饭", "having lunch"),
            b(13, 20, "library", "整理观测数据", "sorting observation data"),
            b(17, 0, "star", "调试望远镜，等天黑", "tuning the telescope for dusk"),
            b(21, 30, "plaza", "下来透口气，准备收星图", "coming down for fresh air before bedtime"),
            b(22, 30, "dorm", "收星图回宿舍睡觉", "back to dorm to sleep")
        ),
        listOf(
            obs("昨晚云散得晚，只记下了木星的纹路。", "The clouds cleared late last night — I only logged Jupiter's bands.", listOf("stars"), 5),
            obs("星图桌的灯太暗了，该换一个。", "The lamp on the star-chart table is too dim — it needs replacing.", listOf("stars", "craft"), 3),
            refl("和宇宙比起来，今天的烦恼真的很小。", "Next to the universe, today's worries are very small.", listOf("stars"))
        )
    ),
    AgentDef(
        "he", "小禾", "He", "图书馆管理员", "librarian",
        0xFF8FA65A, 0xFF4A3427, 0xFF3B4A5A, 0xFFF5CDA6, false,
        listOf(
            b(0, 0, "dorm", "睡着了", "fast asleep"),
            b(7, 30, "cafe", "买一杯燕麦拿铁", "grabbing an oat latte"),
            b(8, 30, "library", "整理书架，登记新书", "shelving books and logging new arrivals"),
            b(12, 0, "canteen", "吃午饭", "having lunch"),
            b(13, 0, "library", "在借阅台值班", "on the circulation desk"),
            b(18, 0, "pond", "下班后绕池塘走一圈", "a lap around the pond after work"),
            b(19, 0, "plaza", "去广场坐坐", "sitting on the plaza"),
            b(21, 0, "dorm", "回宿舍看书，准备睡觉", "reading in the dorm before bed")
        ),
        listOf(
            obs("新到的图鉴要摆在靠窗那排。", "The new illustrated guides go on the window shelf.", listOf("books"), 4),
            obs("昨天有人借走了《陶艺入门》，还没还。", "Someone borrowed 'Pottery Basics' yesterday and hasn't returned it yet.", listOf("books", "craft"), 4),
            refl("书要有人翻才有意义，跟人一样。", "A book means something only when someone opens it — like people.", listOf("books"))
        )
    ),
    AgentDef(
        "man", "阿满", "Man", "食堂掌勺", "canteen chef",
        0xFFE8A31C, 0xFF2A1F1A, 0xFF5B4636, 0xFFE8B98E, true,
        listOf(
            b(0, 0, "dorm", "睡着了", "fast asleep"),
            b(6, 0, "canteen", "生火熬粥，准备早饭", "lighting the stove for breakfast"),
            b(10, 0, "canteen", "揉面备午饭", "prepping dough for lunch"),
            b(12, 30, "canteen", "给大伙打菜", "serving lunch"),
            b(14, 0, "cafe", "歇一会，喝杯茶", "taking a tea break at the café"),
            b(16, 0, "canteen", "切菜备晚饭", "chopping vegetables for dinner"),
            b(18, 0, "canteen", "开饭，打菜", "serving dinner"),
            b(19, 30, "plaza", "饭后溜达", "a walk after dinner"),
            b(21, 15, "dorm", "收工回宿舍睡觉", "done for the day, heading to dorm")
        ),
        listOf(
            obs("今天的汤炖得够火候。", "Today's soup simmered just right.", listOf("food"), 4),
            obs("食堂的番茄炒蛋最受欢迎，几乎每桌都点。", "Tomato and egg is the canteen favourite — nearly every table orders it.", listOf("food"), 4),
            refl("把一顿饭做好，就是最实在的心意。", "Cooking a good meal is the most down-to-earth kind of care.", listOf("food"))
        )
    ),
    AgentDef(
        "tang", "糖糖", "Tang", "咖啡馆店主", "café owner",
        0xFFE0556F, 0xFF4A2A1E, 0xFF3A2F4F, 0xFFF5CDA6, false,
        listOf(
            b(0, 0, "dorm", "睡着了", "fast asleep"),
            b(6, 40, "cafe", "开门磨豆，热咖啡机", "opening up and grinding beans"),
            b(10, 0, "cafe", "给熟客做手冲", "pouring pour-overs for regulars"),
            b(14, 0, "canteen", "去食堂随便吃点", "grabbing a quick bite at the canteen"),
            b(15, 0, "library", "翻一翻杂志", "browsing magazines at the library"),
            b(17, 0, "cafe", "准备傍晚的生意", "prepping for the evening rush"),
            b(21, 30, "plaza", "收摊后透透气", "unwinding on the plaza after closing"),
            b(22, 40, "dorm", "打烊回宿舍睡觉", "heading to dorm after closing")
        ),
        listOf(
            obs("阿织总点拿铁，老匠喝茶。", "Zhi always orders a latte; Jiang takes tea.", listOf("food", "cafe"), 4),
            obs("窗边的位置下午三点会有阳光照进来。", "At three in the afternoon the sun comes in through the window seat.", listOf("food", "cafe"), 3),
            refl("记住客人的口味，是开店最重要的小事。", "Remembering a regular's order is the most important small thing in running a café.", listOf("food"))
        )
    )
)

// ------------------------------------------------------------------ 智能体互聊脚本
private data class ChatLine(val a: Boolean, val zh: String, val en: String)
private data class ChatScript(val topic: String, val lines: List<ChatLine>)

private val CHAT_SCRIPTS: Map<String, List<ChatScript>> = mapOf(
    "craft" to listOf(
        ChatScript("craft", listOf(
            ChatLine(true, "今天手里的活儿有点磨人。", "The work in my hands is being stubborn today."),
            ChatLine(false, "慢慢来，手熟了它就听话了。", "Take it slow — it behaves once your hands know it."),
            ChatLine(true, "说得对，再磨一会儿。", "Fair enough. A little more patience then."),
            ChatLine(false, "做完记得歇会儿眼睛。", "Rest your eyes when you're done.")
        )),
        ChatScript("craft", listOf(
            ChatLine(true, "手艺是练出来的，还是悟出来的？", "Is craft practised, or is it something you come to see?"),
            ChatLine(false, "多半是练出来的。", "Mostly practised, I'd say."),
            ChatLine(true, "那我回去再多练几遍。", "Then I'll go practise a few more rounds."),
            ChatLine(false, "哈哈，一起。", "Ha — same here.")
        ))
    ),
    "books" to listOf(
        ChatScript("books", listOf(
            ChatLine(true, "图书馆新到的那批书你翻了吗？", "Have you looked at the new books at the library?"),
            ChatLine(false, "翻了两本，插图很好看。", "Two of them — the illustrations are lovely."),
            ChatLine(true, "回头借我看看。", "Mind if I borrow one after you?"),
            ChatLine(false, "当然，我帮你留着。", "Of course — I'll hold it for you.")
        )),
        ChatScript("books", listOf(
            ChatLine(true, "看得进书的时候，时间过得特别快。", "Time flies when a book really pulls you in."),
            ChatLine(false, "所以我总舍不得关灯。", "That's why I hate turning off the lamp."),
            ChatLine(true, "别熬太晚。", "Don't stay up too late."),
            ChatLine(false, "知道啦。", "I know, I know.")
        ))
    ),
    "food" to listOf(
        ChatScript("food", listOf(
            ChatLine(true, "今天的味道闻着真不错。", "It smells great today."),
            ChatLine(false, "刚出锅的，趁热。", "Fresh off the stove — eat it while it's hot."),
            ChatLine(true, "那我待会也来一份。", "I'll grab a portion in a bit."),
            ChatLine(false, "给你留着。", "I'll save you some.")
        )),
        ChatScript("food", listOf(
            ChatLine(true, "一杯热的，比什么都要提神。", "Something hot wakes you up better than anything."),
            ChatLine(false, "对，尤其在下午。", "True — especially in the afternoon."),
            ChatLine(true, "那明天也这个点见。", "Same time tomorrow, then."),
            ChatLine(false, "好，老规矩。", "Deal — the usual.")
        ))
    ),
    "stars" to listOf(
        ChatScript("stars", listOf(
            ChatLine(true, "昨晚云散得晚，星星出来得也晚。", "The clouds cleared late last night, and so did the stars."),
            ChatLine(false, "我抬头的时候只看见月亮。", "When I looked up I only saw the moon."),
            ChatLine(true, "今晚应该更好看。", "Tonight should be better."),
            ChatLine(false, "那晚上一起去看看。", "Let's go look tonight, then.")
        ))
    ),
    "plaza" to listOf(
        ChatScript("plaza", listOf(
            ChatLine(true, "今天镇上挺热闹的。", "The town feels lively today."),
            ChatLine(false, "是啊，来散步的人不少。", "It is — plenty of people out strolling."),
            ChatLine(true, "忙完来坐一会儿？", "Care to sit for a while when you're done?"),
            ChatLine(false, "好，我待会儿过来。", "Sure, I'll come by in a bit.")
        )),
        ChatScript("plaza", listOf(
            ChatLine(true, "长椅那边风比较凉快。", "It's cooler over by the bench."),
            ChatLine(false, "对着广场，看人来人往。", "Facing the plaza, watching people pass."),
            ChatLine(true, "这日子真不错。", "That's the good life."),
            ChatLine(false, "是啊，慢慢过。", "It is. Take it slow.")
        ))
    ),
    "pond" to listOf(
        ChatScript("pond", listOf(
            ChatLine(true, "池塘的水今天很静。", "The pond is very still today."),
            ChatLine(false, "站一会儿，心也跟着静了。", "Stand here a moment and your mind settles too."),
            ChatLine(true, "鱼好像也慢悠悠的。", "The fish seem to be taking their time."),
            ChatLine(false, "慢慢来，比较快。", "Slow is smooth, smooth is fast.")
        ))
    ),
    "dorm" to listOf(
        ChatScript("dorm", listOf(
            ChatLine(true, "回来啦？", "Back already?"),
            ChatLine(false, "嗯，歇口气再出门。", "Yeah, catching my breath before heading out."),
            ChatLine(true, "别忘了吃饭。", "Don't forget to eat."),
            ChatLine(false, "记着呢。", "It's on my mind.")
        ))
    )
)

private val TOPIC_LABEL: Map<String, Pair<String, String>> = mapOf(
    "craft" to ("手艺" to "craft"),
    "books" to ("书" to "books"),
    "food" to ("吃的" to "food"),
    "stars" to ("星星" to "the stars"),
    "plaza" to ("镇上的日子" to "life in town"),
    "pond" to ("池塘" to "the pond"),
    "dorm" to ("休息" to "resting"),
    "study" to ("学习" to "studying"),
    "player" to ("你" to "you"),
    "name" to ("你的名字" to "your name")
)

private val TAG_WORDS: List<Pair<String, List<String>>> = listOf(
    "name" to listOf("名字", "叫什么", "怎么称呼", "name"),
    "plan" to listOf("计划", "打算", "安排", "准备", "接下来", "plan", "going to", "schedule", "tomorrow"),
    "busy" to listOf("忙", "在干", "做什么", "干什么", "在干嘛", "忙什么", "doing", "busy", "up to"),
    "study" to listOf("学习", "考试", "作业", "复习", "专注", "背单词", "study", "exam", "homework", "focus", "revision"),
    "craft" to listOf("木工", "陶", "织", "器物", "工分", "作坊", "手艺", "craft", "wood", "pottery", "weav", "coin", "bench"),
    "food" to listOf("咖啡", "吃饭", "食堂", "饿", "好吃", "茶", "拿铁", "food", "coffee", "eat", "hungry", "canteen", "lunch", "dinner", "cafe", "café"),
    "books" to listOf("书", "图书馆", "阅读", "图纸", "library", "book", "read"),
    "stars" to listOf("星", "夜空", "月亮", "星象", "望远镜", "star", "night", "moon", "telescope"),
    "cat" to listOf("猫", "小猫", "cat", "kitten"),
    "pond" to listOf("池塘", "鱼", "pond", "fish"),
    "weather" to listOf("天气", "下雨", "晴", "风", "冷", "热", "weather", "rain", "sunny", "wind"),
    "town" to listOf("小镇", "镇上", "新鲜事", "town", "new"),
    "plaza" to listOf("广场", "散步", "长椅", "plaza", "bench"),
    "dorm" to listOf("宿舍", "睡觉", "休息", "dorm", "sleep", "rest"),
    "player" to listOf("我", "记得", "认识", "me", "remember", "know")
)

private val LESSONS: Map<String, Pair<String, String>> = mapOf(
    "player" to ("认识的人，会慢慢变成日子的一部分。" to "The people you meet slowly become part of your days."),
    "craft" to ("手艺和专注一样，都是一点点攒出来的。" to "Craft, like focus, is built one small step at a time."),
    "books" to ("书里总有答案，慢慢读就好。" to "Books always have an answer — just read slowly."),
    "food" to ("好好吃饭，才有力气做想做的事。" to "Eat well, and you'll have the strength for the things you love."),
    "stars" to ("抬头看看星星，很多烦恼就没那么大了。" to "Look up at the stars; troubles shrink a little."),
    "study" to ("把大目标拆小，一步步来反而更快。" to "Break big goals into small steps — it's faster that way."),
    "plaza" to ("慢下来的时候，才看得见身边的小事。" to "Slow down, and you start to see the little things."),
    "pond" to ("慢下来的时候，才看得见身边的小事。" to "Slow down, and you start to see the little things."),
    "likes" to ("能记住别人喜欢什么，是件很温柔的事。" to "Remembering what others like is a quiet kindness.")
)

private val NEWS: List<Pair<String, String>> = listOf(
    "图书馆靠窗那排换了新书，听说插图很好看。" to "The library put new books on the window shelf — lovely illustrations, they say.",
    "木工坊的刨花今天堆得老高，阿墨忙了一整天。" to "Sawdust piled high at the Carpentry today — Mo has been busy all day.",
    "陶窑开了一炉新釉，小陶说颜色每一只都不一样。" to "A new glaze batch came out of the Kiln — Tao says no two pieces match.",
    "广场的长椅旁新搬来一盆花，傍晚坐着正舒服。" to "A new planter appeared by the plaza bench — lovely at dusk.",
    "星象台的灯昨晚亮到很晚，星野又记了半本星图。" to "The Observatory lamp burned late — Xing filled half a notebook with charts."
)

private val GENERIC_REPLIES: List<Pair<String, String>> = listOf(
    "嗯……让我想想。" to "Hmm… let me think about that.",
    "这个我倒没想过，不过挺有意思的。" to "I haven't thought about that — but it's interesting.",
    "你这么一说，我记下了。" to "Now that you mention it, I'll keep it in mind.",
    "说不好，但我愿意听你多讲两句。" to "Not sure, but I'd like to hear more.",
    "原来是这样。" to "Ah, I see.",
    "我大概明白你的意思了。" to "I think I get what you mean."
)

// ------------------------------------------------------------------ 引擎
class TownAgents(
    private val store: TownMemoryStore? = null,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    var playerName: String = "小朝"
        private set
    val people: List<Person> = AGENT_DEFS.mapIndexed { i, d -> Person(d, i) }
    private val lastPairTalk = HashMap<String, Long>()
    private var lastTick = 0L
    // 庆典围观模式（纯内存运行态，不落盘）：居民齐聚广场扇形观赏位看主题烟花
    var gatheringUntil: Long = 0L
    var gatheringCenterX: Float = 424f
    var gatheringCenterY: Float = 196f
    var gatheringTheme: com.zhaoxi.app.data.TownTheme = com.zhaoxi.app.data.TownTheme.NONE
    private var dirty = false
    private var lastSaveAt = 0L
    /** 小镇背包：itemId -> 数量。 */
    val bag = LinkedHashMap<String, Int>()
    /** 当日计数： "dayEpoch|key" -> 值（次日自动失效）。 */
    private val daily = HashMap<String, Int>()
    private val claimed = HashSet<String>()

    init {
        val now = clock()
        if (!loadState(now)) seedAll(now)
        placeAll(now)
    }

    fun setPlayerName(name: String) {
        val n = name.trim().take(12)
        if (n.isNotEmpty() && n != playerName) {
            playerName = n
            dirty = true
        }
    }

    fun person(id: String): Person? = people.firstOrNull { it.def.id == id }

    // ---------------------------------------------------------- 时间与日程
    fun minuteOfDay(ms: Long): Int {
        val z = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        return z.hour * 60 + z.minute
    }

    private fun hhmm(min: Int): String {
        val m = ((min % 1440) + 1440) % 1440
        return "${(m / 60).toString().padStart(2, '0')}:${(m % 60).toString().padStart(2, '0')}"
    }

    fun blockAt(def: AgentDef, minute: Int): Block {
        var cur = def.blocks.last()
        for (b in def.blocks) {
            if (minute >= b.fromMin) cur = b else break
        }
        return cur
    }

    fun nextBlock(def: AgentDef, minute: Int): Block? {
        for (b in def.blocks) if (b.fromMin > minute) return b
        return def.blocks.firstOrNull()
    }

    /** 微散步避开池塘、喷泉与边界。 */
    private fun ambientSafe(x: Float, y: Float): Boolean {
        if (x < 16f || x > 1250f || y < 108f || y > 785f) return false
        val pdx = (x - 72f) / 52f; val pdy = (y - 193f) / 33f
        if (pdx * pdx + pdy * pdy < 1f) return false
        val fdx = x - 256f; val fdy = y - 187f
        if (fdx * fdx + fdy * fdy < 28f * 28f) return false
        return TownWorldGeometry.walkable(TownScene.TOWN, x, y)
    }

    private fun tickAmbientWander(p: Person, nowMs: Long, dt: Float, indoor: Boolean) {
        if (indoor || p.locId == "dorm" || p.isAsleep || p.chatBusyUntil > nowMs) {
            p.wanderX = null; p.wanderY = null; p.walking = false; p.arrived = true
            return
        }
        var tx = p.wanderX; var ty = p.wanderY
        if (tx == null || ty == null) {
            if (p.nextWanderAt == 0L) p.nextWanderAt = nowMs + 900L + p.index * 420L
            if (nowMs < p.nextWanderAt) { p.walking = false; p.arrived = true; return }
            val home = anchorOf(p.locId, p.index)
            for (attempt in 0..5) {
                val seed = ((nowMs / 1000L) + p.index * 37L + attempt * 17L)
                val ox = ((seed * 13L + p.index * 11L) % 45L - 22L).toFloat()
                val oy = ((seed * 7L + p.index * 5L) % 15L - 7L).toFloat()
                val candX = if (p.locId == "pond") (home.first + kotlin.math.abs(ox)).coerceAtMost(138f) else (home.first + ox)
                val candY = if (p.locId in listOf("cafe", "canteen", "dorm")) (home.second + oy * 0.45f) else (home.second + oy)
                if (ambientSafe(candX, candY) && TownNav.canWalkLine(TownScene.TOWN, p.x, p.y, candX, candY)) { tx = candX; ty = candY; break }
            }
            if (tx == null || ty == null) { p.nextWanderAt = nowMs + 2500L; p.walking = false; return }
            p.wanderX = tx; p.wanderY = ty
        }
        val dx = tx - p.x; val dy = ty - p.y
        val dist = kotlin.math.sqrt(dx * dx + dy * dy)
        val step = SPEED * 0.58f * dt
        if (dist <= kotlin.math.max(1.4f, step)) {
            p.x = tx; p.y = ty; p.wanderX = null; p.wanderY = null
            p.nextWanderAt = nowMs + 5200L + ((p.index * 1731L + nowMs / 100L) % 5800L)
            p.walking = false; p.arrived = true
        } else if (step > 0f) {
            val nx = p.x + dx / dist * step; val ny = p.y + dy / dist * step
            var moved = false
            if (ambientSafe(nx, ny)) { p.x = nx; p.y = ny; moved = true }
            if (moved) {
                if (kotlin.math.abs(dx) > 0.2f) p.facing = if (dx > 0) 1 else -1
                p.walking = true; p.arrived = false
            } else {
                p.wanderX = null; p.wanderY = null; p.walking = false
                p.nextWanderAt = nowMs + 3000L
            }
        }
    }

    internal fun anchorOf(locId: String, index: Int): Pair<Float, Float> {
        val s = spotOf(locId)
        val spreadX = if (locId == "pond") 9f else 20f
        val dx = ((index % 5) - 2f) * spreadX
        val dy = ((index / 5) - 0.5f) * 12f
        val w = TownWorldGeometry.nearestWalkable(TownScene.TOWN, s.x + dx, s.y + dy, 80f)
        return Pair(w.x, w.y)
    }

    private fun placeAll(now: Long) {
        val minute = minuteOfDay(now)
        for (p in people) {
            val blk = blockAt(p.def, minute)
            p.blockFrom = blk.fromMin
            p.locId = blk.loc
            p.actZh = blk.actZh
            p.actEn = blk.actEn
            val a = anchorOf(blk.loc, p.index)
            p.x = a.first; p.y = a.second
            p.arrived = true; p.walking = false
            p.headingToDorm = false
            p.path.clear()
            p.wanderX = null; p.wanderY = null; p.nextWanderAt = 0L
        }
    }

    /** 从当前位置走到目标落脚点的路径：使用网格 A* + 视线平滑，绝不穿障碍或斜顶墙脚。 */
    private fun routeTo(p: Person, locId: String): List<Pair<Float, Float>> {
        val t = anchorOf(locId, p.index)
        p.navGoalX = t.first; p.navGoalY = t.second
        p.navStallMs = 0f; p.navLastRepathAt = 0L
        return TownNav.findPath(TownScene.TOWN, p.x, p.y, t.first, t.second)
    }

    /** 开启庆典聚集围观：指定时长内户外清醒居民前往广场扇形错位槽位一起看烟花，并轮流说出节日专属台词。 */
    fun startCelebrationGathering(nowMs: Long, durationMs: Long, theme: com.zhaoxi.app.data.TownTheme, customLine: String? = null) {
        if (theme == com.zhaoxi.app.data.TownTheme.NONE) return
        gatheringUntil = nowMs + durationMs
        gatheringTheme = theme
        val spec = FestivalEggCatalog.specFor(theme)
        val pool = customLine?.let { listOf(it) } ?: (spec?.lines ?: listOf("节日好！一起看烟花！"))
        for (p in people) {
            if (p.isAsleep) continue
            p.queue.clear()
            val line = pool[p.index % pool.size]
            p.queue.addLast(TimedLine(nowMs + p.index * 420L, nowMs + 5200L + p.index * 420L, AgentLine(line, line)))
            p.nextGreetAt = nowMs + 60_000L
        }
    }

    // ---------------------------------------------------------- 主循环
    fun tick(nowMs: Long, playerX: Float, playerY: Float, indoor: Boolean, running: Boolean, panicHail: Boolean = false, simScheduleMinute: Int? = null) {
        val dt = if (lastTick == 0L) 0f else ((nowMs - lastTick) / 1000f).coerceIn(0f, 0.1f)
        lastTick = nowMs
        // simScheduleMinute 仅用于天气模拟测试覆盖排班分钟（时钟 nowMs/dt 保持真实，避免关闭模拟后 lastTick 错位冻结）
        val minute = simScheduleMinute ?: minuteOfDay(nowMs)
        for (p in people) {
            // 冰雹天气：居民双手护头惊慌逃窜（沿广场可行走区域高频变向跑动），冰雹停后自动恢复作息
            if (panicHail && !indoor && !p.isAsleep) {
                val dirPair = TownWeatherFx.hailFleeVector(p.index, nowMs)
                val runStep = (SPEED * 2.7f * dt).coerceAtMost(14f)
                val nx = p.x + dirPair.first * runStep
                val ny = p.y + dirPair.second * runStep
                var moved = false
                if (TownWorldGeometry.walkable(TownScene.TOWN, nx, ny)) { p.x = nx; p.y = ny; moved = true }
                else if (TownWorldGeometry.walkable(TownScene.TOWN, p.x + dirPair.second * runStep, p.y - dirPair.first * runStep)) {
                    p.x += dirPair.second * runStep; p.y -= dirPair.first * runStep; moved = true
                }
                p.facing = if (dirPair.first >= 0f) 1 else -1
                p.walking = moved
                p.arrived = false
                p.headingToDorm = false
                continue
            }
            // 庆典围观：走向自己的扇形观赏槽位（错位分散不堆叠），到位后安静看烟花并面朝观赏中心
            if (!indoor && nowMs < gatheringUntil && !p.isAsleep && p.followUntil <= nowMs && !p.headingToDorm) {
                val slot = TownCrowdControl.gatherSlot(p.index, gatheringCenterX, gatheringCenterY)
                val gdx = slot.first - p.x; val gdy = slot.second - p.y
                val gd = kotlin.math.sqrt(gdx * gdx + gdy * gdy)
                val gStep = (SPEED * 1.35f * dt).coerceAtMost(6f)
                if (gd > 2.2f && gStep > 0f) {
                    val mv = kotlin.math.min(gStep, gd)
                    val ntx = p.x + gdx / gd * mv; val nty = p.y + gdy / gd * mv
                    if (TownWorldGeometry.walkable(TownScene.TOWN, ntx, nty)) {
                        p.x = ntx; p.y = nty
                    } else {
                        val gx2 = p.x + gdx / gd * mv
                        if (TownWorldGeometry.walkable(TownScene.TOWN, gx2, p.y)) p.x = gx2
                        else {
                            val gy2 = p.y + gdy / gd * mv
                            if (TownWorldGeometry.walkable(TownScene.TOWN, p.x, gy2)) p.y = gy2
                        }
                    }
                    if (kotlin.math.abs(gdx) > 0.3f) p.facing = if (gdx > 0) 1 else -1
                    p.walking = true; p.arrived = false
                } else {
                    p.walking = false; p.arrived = true
                    p.facing = if (gatheringCenterX >= p.x) 1 else -1
                }
                p.locId = "plaza"
                p.actZh = "看${FestivalEggCatalog.specFor(gatheringTheme)?.nameZh ?: "节日"}庆典"
                p.actEn = "watching festival fireworks"
                p.blockFrom = -3
                val gh = p.queue.firstOrNull()
                if (gh != null && nowMs >= gh.at) {
                    p.queue.removeFirst()
                    p.bubbleZh = gh.line.zh; p.bubbleEn = gh.line.en; p.bubbleUntil = gh.until
                }
                continue
            }
            // 同行：被邀请后跟着玩家走，结束后回到自己的日程
            if (p.followUntil > 0L) {
                if (indoor || nowMs >= p.followUntil) {
                    p.followUntil = 0L
                    p.blockFrom = -1
                } else {
                    val tx = playerX + ((p.index % 3) - 1) * 13f
                    val ty = playerY + 12f + (p.index % 2) * 7f
                    val fdx = tx - p.x; val fdy = ty - p.y
                    val fd = kotlin.math.sqrt(fdx * fdx + fdy * fdy)
                    val stepF = SPEED * 1.25f * dt
                    val oxF = p.x; val oyF = p.y
                    if (fd > 16f && stepF > 0f) {
                        val mv = kotlin.math.min(stepF, fd - 14f)
                        if (TownNav.canWalkLine(TownScene.TOWN, p.x, p.y, tx, ty)) {
                            val nfx = p.x + fdx / fd * mv; val nfy = p.y + fdy / fd * mv
                            if (TownWorldGeometry.walkable(TownScene.TOWN, nfx, nfy)) { p.x = nfx; p.y = nfy }
                        } else if (nowMs - p.navLastRepathAt > 900L || p.path.isEmpty()) {
                            p.navLastRepathAt = nowMs
                            p.path.clear()
                            p.path.addAll(TownNav.findPath(TownScene.TOWN, p.x, p.y, tx, ty))
                        }
                        if (p.path.isNotEmpty()) {
                            val w0 = p.path.first()
                            val wdx = w0.first - p.x; val wdy = w0.second - p.y
                            val wd = kotlin.math.sqrt(wdx * wdx + wdy * wdy)
                            if (wd <= stepF || wd < 0.8f) { if (TownWorldGeometry.walkable(TownScene.TOWN, w0.first, w0.second)) { p.x = w0.first; p.y = w0.second }; p.path.removeFirst() }
                            else if (wd > 0.01f) {
                                val nfx = p.x + wdx / wd * stepF; val nfy = p.y + wdy / wd * stepF
                                if (TownWorldGeometry.walkable(TownScene.TOWN, nfx, nfy)) { p.x = nfx; p.y = nfy }
                            }
                            if (kotlin.math.abs(wdx) > 0.5f) p.facing = if (wdx > 0) 1 else -1
                        }
                    }
                    val movedF = kotlin.math.hypot(p.x - oxF, p.y - oyF)
                    p.walking = movedF > 0.05f; p.arrived = !p.walking
                    p.locId = "plaza"
                    p.headingToDorm = false
                    p.actZh = "陪你散步"; p.actEn = "walking with you"
                    p.blockFrom = -2
                    val fh = p.queue.firstOrNull()
                    if (fh != null && nowMs >= fh.at) {
                        p.queue.removeFirst()
                        p.bubbleZh = fh.line.zh; p.bubbleEn = fh.line.en; p.bubbleUntil = fh.until
                    }
                    continue
                }
            }
            val blk = blockAt(p.def, minute)
            if (blk.fromMin != p.blockFrom) {
                p.blockFrom = blk.fromMin
                p.arrived = false
                p.path.clear()
                p.path.addAll(routeTo(p, blk.loc))
                if (blk.loc == "dorm" && p.locId != "dorm") {
                    // 太晚回寝不瞬移消失：先沿 A* 走回宿舍，走到宿舍后再隐藏入睡
                    p.headingToDorm = true
                    p.actZh = "回宿舍的路上"
                    p.actEn = "heading back to dorm"
                } else {
                    p.headingToDorm = false
                    p.locId = blk.loc
                    p.actZh = blk.actZh
                    p.actEn = blk.actEn
                }
            }
            // 沿 A* 平滑路径行走：每段已校验可行走；若意外受阻立即重算 A*，不斜顶墙脚；只有真实位移才播走路动作
            val startX = p.x; val startY = p.y
            var step = SPEED * dt
            var replanned = false
            while (step > 0f && p.path.isNotEmpty()) {
                val to = p.path.first()
                val dx = to.first - p.x; val dy = to.second - p.y
                val d = kotlin.math.sqrt(dx * dx + dy * dy)
                if (d <= step || d < 0.5f) {
                    if (TownWorldGeometry.walkable(TownScene.TOWN, to.first, to.second)) {
                        p.x = to.first; p.y = to.second
                    }
                    p.path.removeFirst()
                    step -= d
                } else {
                    val npx = p.x + dx / d * step; val npy = p.y + dy / d * step
                    var didMove = false
                    if (TownWorldGeometry.walkable(TownScene.TOWN, npx, npy)) { p.x = npx; p.y = npy; didMove = true }
                    else {
                        // 分轴微试一步找出口，都不行则立刻 A* 重寻路
                        if (TownWorldGeometry.walkable(TownScene.TOWN, npx, p.y)) { p.x = npx; didMove = true }
                        if (TownWorldGeometry.walkable(TownScene.TOWN, p.x, npy)) { p.y = npy; didMove = true }
                    }
                    if (kotlin.math.abs(dx) > 0.5f) p.facing = if (dx > 0) 1 else -1
                    step = 0f
                    val actual = kotlin.math.hypot(p.x - startX, p.y - startY)
                    if (!didMove || actual < 0.15f) {
                        p.navStallMs += 100f
                        if (!replanned && (p.navStallMs > 400f || p.stuckDetours > 0)) {
                            replanned = true
                            p.stuckDetours++
                            val gx = if (!p.navGoalX.isNaN()) p.navGoalX else to.first
                            val gy = if (!p.navGoalY.isNaN()) p.navGoalY else to.second
                            val fresh = TownNav.findPath(TownScene.TOWN, p.x, p.y, gx, gy)
                            if (fresh.isNotEmpty()) { p.path.clear(); p.path.addAll(fresh) }
                            else { p.path.removeFirst() }
                            if (p.stuckDetours > 8) { p.path.clear(); p.stuckDetours = 0 }
                        }
                    } else {
                        p.navStallMs = 0f; p.stuckDetours = 0
                    }
                }
            }
            p.arrived = p.path.isEmpty()
            if (p.headingToDorm) {
                val homePt = anchorOf("dorm", p.index)
                val distHome = kotlin.math.hypot(p.x - homePt.first, p.y - homePt.second)
                if (p.arrived || distHome < 26f) {
                    p.headingToDorm = false
                    p.locId = "dorm"
                    p.actZh = blk.actZh
                    p.actEn = blk.actEn
                    p.path.clear()
                }
            }
            p.walking = !p.arrived && kotlin.math.hypot(p.x - startX, p.y - startY) > 0.05f
            // v2.13：日程地点内的「微散步」——每隔 5–11 秒在周边走几步，动作与朝向持续变化
            if (p.path.isEmpty() && p.followUntil <= nowMs && !p.headingToDorm) tickAmbientWander(p, nowMs, dt, indoor)
            // 投放排队的发言
            val head = p.queue.firstOrNull()
            if (head != null && nowMs >= head.at) {
                p.queue.removeFirst()
                p.bubbleZh = head.line.zh
                p.bubbleEn = head.line.en
                p.bubbleUntil = head.until
            }
            // 好感度高了，居民会主动打招呼
            if (!indoor && p.affinity >= 30 && !p.isAsleep && nowMs >= p.nextGreetAt && p.queue.isEmpty() && nowMs >= p.bubbleUntil) {
                val gx = playerX - p.x; val gy = playerY - p.y
                if (gx * gx + gy * gy < 62f * 62f) {
                    val warm = when (((nowMs / 1000L).toInt() + p.index) % 3) {
                        0 -> AgentLine("嘿，${playerName}！又见面啦。", "Hey ${playerName}! Good to see you again.")
                        1 -> AgentLine("${playerName}，今天也来镇上逛逛？", "${playerName}, out for a stroll today too?")
                        else -> AgentLine("${playerName}，我正想着你呢。", "${playerName} — I was just thinking about you.")
                    }
                    p.queue.addLast(TimedLine(nowMs, nowMs + 2300L, warm))
                    p.nextGreetAt = nowMs + 100_000L
                    p.facing = if (gx > 0) 1 else -1
                }
            }
        }
        // 人群防拥堵：两两身体间距 < 11.5px 时轻推分开（含冰雹乱跑与庆典围观），同时与玩家保持最小身体间距避免叠人
        if (!indoor) {
            val posList = people.map { it.x to it.y }
            val pushes = TownCrowdControl.separationVectors(posList, minDist = 11.5f, maxPush = 1.8f)
            for (i in people.indices) {
                val p = people[i]
                if (p.isAsleep) continue
                var dx = pushes[i].first
                var dy = pushes[i].second
                val pdx = p.x - playerX; val pdy = p.y - playerY
                val pd = kotlin.math.hypot(pdx, pdy)
                if (pd < 8.5f && p.followUntil <= nowMs) {
                    val ux = if (pd > 0.01f) pdx / pd else 1f
                    val uy = if (pd > 0.01f) pdy / pd else 0f
                    dx += ux * 1.2f; dy += uy * 1.2f
                }
                if (kotlin.math.abs(dx) > 0.01f || kotlin.math.abs(dy) > 0.01f) {
                    val candX = p.x + dx; val candY = p.y + dy
                    if (TownWorldGeometry.walkable(TownScene.TOWN, candX, candY)) {
                        p.x = candX; p.y = candY
                    } else if (TownWorldGeometry.walkable(TownScene.TOWN, p.x + dx, p.y)) {
                        p.x += dx
                    } else if (TownWorldGeometry.walkable(TownScene.TOWN, p.x, p.y + dy)) {
                        p.y += dy
                    }
                }
            }
        }
        // 居民擦肩：同一地点、都安顿下来、不在睡觉 → 聊几句并写入双方记忆流
        if (!indoor) {
            for (i in people.indices) for (j in i + 1 until people.size) {
                val a = people[i]; val c = people[j]
                if (a.locId != c.locId) continue
                if (!a.arrived || !c.arrived) continue
                if (a.isAsleep || c.isAsleep) continue
                if (nowMs < a.chatBusyUntil || nowMs < c.chatBusyUntil) continue
                if (nowMs < a.lastPlayerTalk + 6000L || nowMs < c.lastPlayerTalk + 6000L) continue
                val key = a.def.id + "|" + c.def.id
                val last = lastPairTalk[key] ?: 0L
                if (nowMs - last < PAIR_COOLDOWN) continue
                lastPairTalk[key] = nowMs
                startAgentChat(a, c, nowMs)
            }
        }
        if (dirty && nowMs - lastSaveAt > 4000L) saveState()
    }

    private fun startAgentChat(a: Person, bPerson: Person, nowMs: Long) {
        val spot = spotOf(a.locId)
        val scripts = CHAT_SCRIPTS[spot.topic] ?: CHAT_SCRIPTS.getValue("plaza")
        val script = scripts[((nowMs / 60000L).toInt() + a.index + bPerson.index) % scripts.size]
        var at = nowMs + 200L
        for (ln in script.lines) {
            val p = if (ln.a) a else bPerson
            val dur = (ln.zh.length * 95L).coerceIn(1900L, 3800L)
            p.queue.addLast(TimedLine(at, at + dur, AgentLine(ln.zh, ln.en)))
            at += dur + 150L
        }
        a.chatBusyUntil = at + 4000L
        bPerson.chatBusyUntil = at + 4000L
        val label = TOPIC_LABEL[script.topic] ?: ("日常" to "everyday things")
        addMem(a, KIND_DIALOG, "我和${bPerson.def.zh}在${spot.zh}聊了几句${label.first}的事。", "I chatted with ${bPerson.def.en} about ${label.second} at the ${spot.en}.", listOf(script.topic, "chat", bPerson.def.id), 4, nowMs)
        addMem(bPerson, KIND_DIALOG, "我和${a.def.zh}在${spot.zh}聊了几句${label.first}的事。", "I chatted with ${a.def.en} about ${label.second} at the ${spot.en}.", listOf(script.topic, "chat", a.def.id), 4, nowMs)
        maybeReflect(a, nowMs)
        maybeReflect(bPerson, nowMs)
    }

    fun nearAgent(x: Float, y: Float, radius: Float = 30f): Person? {
        var best: Person? = null; var bd = radius * radius
        for (p in people) {
            val dx = p.x - x; val dy = p.y - y
            val d = dx * dx + dy * dy
            if (d < bd) { bd = d; best = p }
        }
        return best
    }

    fun activeBubble(p: Person, nowMs: Long): AgentLine? =
        if (nowMs < p.bubbleUntil && p.bubbleZh != null) AgentLine(p.bubbleZh!!, p.bubbleEn ?: p.bubbleZh!!) else null

    /** 让居民头顶冒出一句台词（玩家对话后的回应也会出现在小镇里）。 */
    fun pushBubble(id: String, line: AgentLine, nowMs: Long, durMs: Long = 4200L) {
        val p = person(id) ?: return
        p.bubbleZh = line.zh; p.bubbleEn = line.en; p.bubbleUntil = nowMs + durMs
        p.lastPlayerTalk = nowMs
    }

    // ---------------------------------------------------------- 记忆流：写入 / 检索 / 反思
    private fun addMem(p: Person, kind: String, zh: String, en: String, tags: List<String>, importance: Int, nowMs: Long) {
        val mem = Mem(kind, zh, en, tags.distinct().toMutableList(), importance.coerceIn(1, 10), nowMs, nowMs)
        p.memories.add(mem)
        if (kind == KIND_REFLECT) {
            p.reflections.add(mem)
            if (p.reflections.size > 8) p.reflections.removeAt(0)
        }
        if (p.memories.size > 72) {
            val idx = p.memories.indexOfFirst { it.kind != KIND_REFLECT && it.importance <= 4 }
            if (idx >= 0) p.memories.removeAt(idx) else p.memories.removeAt(0)
        }
        dirty = true
    }

    /** 检索评分 = 相关性 × 1.4 + 时效（0.995^小时）× 0.7 + 重要度/10 × 0.9，并更新命中记忆的最近访问时间。 */
    fun recall(p: Person, qTags: List<String>, k: Int, nowMs: Long): List<Mem> {
        data class Hit(val m: Mem, val score: Float, val overlap: Int)
        val hits = p.memories.filter { it.kind != KIND_REFLECT }.map { m ->
            val overlap = m.tags.count { it in qTags }
            val rel = if (qTags.isEmpty()) 0f else overlap.toFloat() / qTags.size
            val hours = ((nowMs - m.lastAccess).coerceAtLeast(0L)) / 3_600_000f
            val rec = 0.995f.pow(hours)
            val imp = m.importance / 10f
            Hit(m, rel * 1.4f + rec * 0.7f + imp * 0.9f, overlap)
        }.filter { if (qTags.isEmpty()) true else it.overlap > 0 }
            .sortedWith(compareByDescending<Hit> { it.score }.thenByDescending { it.m.importance }.thenByDescending { it.m.ts })
            .take(k)
        val now = nowMs
        hits.forEach { it.m.lastAccess = now }
        return hits.map { it.m }
    }

    private fun maybeReflect(p: Person, nowMs: Long) {
        val pending = p.memories.filter { it.kind != KIND_REFLECT && it.ts > p.lastReflectAt }
        if (pending.sumOf { it.importance } < REFLECT_THRESHOLD) return
        val top = pending.sortedByDescending { it.importance * 10.0 + (it.ts - p.lastReflectAt) / 600000.0 }.take(3)
        val tagWeight = HashMap<String, Int>()
        for (m in top) for (t in m.tags) tagWeight[t] = (tagWeight[t] ?: 0) + m.importance
        val dominant = tagWeight.entries.filter { it.key !in listOf("chat", "meet", "plan", KIND_REFLECT) && it.key.length in 3..12 }
            .sortedByDescending { it.value }.firstOrNull()?.key ?: "default"
        val lesson = LESSONS[dominant] ?: ("把每天的小事做好，日子就会亮起来。" to "Do the small things well, and the days light up.")
        val partsZh = top.joinToString(" ") { it.zh }
        val partsEn = top.joinToString(" ") { it.en }
        val zh = "最近我常想起：$partsZh 我想，${lesson.first}"
        val en = "Lately I keep thinking about: $partsEn I suppose ${lesson.second}"
        val tags = (top.flatMap { it.tags } + dominant + "reflect").distinct()
        addMem(p, KIND_REFLECT, zh, en, tags, 8, nowMs)
        p.lastReflectAt = nowMs
        dirty = true
    }

    // ---------------------------------------------------------- 玩家互动
    private fun greetingWord(minute: Int): Pair<String, String> = when {
        minute < 300 -> ("夜深了，" to "It's late. ")
        minute < 660 -> ("早上好！" to "Good morning! ")
        minute < 840 -> ("中午好！" to "Good afternoon! ")
        minute < 1080 -> ("下午好！" to "Good afternoon! ")
        minute < 1380 -> ("晚上好！" to "Good evening! ")
        else -> ("夜深了，" to "It's late. ")
    }

    fun greet(id: String, nowMs: Long): AgentLine {
        val p = person(id) ?: return AgentLine("……", "…")
        val minute = minuteOfDay(nowMs)
        val g = greetingWord(minute)
        val spot = spotOf(p.locId)
        val tail = when {
            p.affinity >= 60 -> Pair("见到你真开心。", " I'm really glad to see you.")
            p.affinity >= 30 -> Pair("今天也来啦，真好。", " You're here again — nice.")
            else -> Pair("", "")
        }
        val zh = "${g.first}我是${p.def.zh}，${p.def.roleZh}。这会儿我在${spot.zh}${p.actZh}。" + tail.first
        val en = "${g.second}I'm ${p.def.en}, ${p.def.roleEn}. Right now I'm at the ${spot.en} — ${p.actEn}." + tail.second
        p.lastPlayerTalk = nowMs
        if (!p.metPlayer) {
            p.metPlayer = true
            addMem(p, KIND_CHAT, "${playerName}第一次来和我说话，我们算是认识了。", "${playerName} came over to talk for the first time — we're properly acquainted now.", listOf("player", "meet"), 4, nowMs)
            maybeReflect(p, nowMs)
        }
        return AgentLine(zh, en)
    }

    fun topics(): List<Topic> = listOf(
        Topic("busy", "你在忙什么？", "What are you up to?"),
        Topic("plan", "今天有什么打算？", "Any plans for today?"),
        Topic("recall", "你还记得我吗？", "Do you remember me?"),
        Topic("town", "镇上有什么新鲜事？", "What's new in town?")
    )

    fun ask(id: String, topicId: String, nowMs: Long): AgentLine {
        val p = person(id) ?: return AgentLine("……", "…")
        val ans = when (topicId) {
            "busy" -> busyReply(p, nowMs)
            "plan" -> dayReply(p, nowMs)
            "recall" -> recallReply(p, listOf("player"), nowMs)
            "town" -> townReply(p, nowMs)
            else -> busyReply(p, nowMs)
        }
        bump(nowMs, "talk_$id")
        val topicZh = when (topicId) { "busy" -> "忙什么"; "plan" -> "今天的打算"; "recall" -> "还记不记得我"; "town" -> "镇上的新鲜事"; else -> "近况" }
        val tags = when (topicId) { "busy", "plan" -> listOf("player", "plan"); "recall" -> listOf("player"); else -> listOf("player", "town") }
        addMem(p, KIND_CHAT, "${playerName}来问我$topicZh。", "${playerName} asked me about ${when (topicId) { "busy" -> "what I'm up to"; "plan" -> "today's plans"; "recall" -> "whether I remember them"; "town" -> "what's new in town"; else -> "how things are going" }}.", tags, 2, nowMs)
        p.lastPlayerTalk = nowMs
        maybeReflect(p, nowMs)
        return ans
    }

    private fun busyReply(p: Person, nowMs: Long): AgentLine {
        val minute = minuteOfDay(nowMs)
        val spot = spotOf(p.locId)
        val next = nextBlock(p.def, minute)
        val zh = StringBuilder()
        val en = StringBuilder()
        zh.append("这会儿我在${spot.zh}${p.actZh}。")
        en.append("Right now I'm at the ${spot.en} — ${p.actEn}.")
        if (next != null) {
            val ns = spotOf(next.loc)
            val isTomorrow = next.fromMin <= minute
            zh.append(if (isTomorrow) "等明天${hhmm(next.fromMin)}，我打算去${ns.zh}${next.actZh}。" else "等 ${hhmm(next.fromMin)} 过后，我打算去${ns.zh}${next.actZh}。")
            en.append(if (isTomorrow) " Tomorrow around ${hhmm(next.fromMin)} I plan to be at the ${ns.en} — ${next.actEn}." else " After ${hhmm(next.fromMin)} I plan to head to the ${ns.en} — ${next.actEn}.")
        }
        p.extras.lastOrNull()?.takeIf { nowMs - it.at < 12 * 3600_000L }?.let {
            zh.append("对了，${it.zh}")
            en.append(" Oh, and ${it.en}")
        }
        return AgentLine(zh.toString(), en.toString())
    }

    private fun dayReply(p: Person, nowMs: Long): AgentLine {
        val minute = minuteOfDay(nowMs)
        val rest = p.def.blocks.filter { it.fromMin > minute }.take(4)
        if (rest.isEmpty()) {
            val spot = spotOf(p.locId)
            return AgentLine("今天剩下的时间我打算留在${spot.zh}${p.actZh}。", "For the rest of today I'll stay at the ${spot.en} — ${p.actEn}.")
        }
        val zh = "今天的安排大概是：" + rest.joinToString("；") { "${hhmm(it.fromMin)} ${spotOf(it.loc).zh}${it.actZh}" } + "。"
        val en = "My plan today: " + rest.joinToString("; ") { "${hhmm(it.fromMin)} · ${spotOf(it.loc).en} — ${it.actEn}" } + "."
        return AgentLine(zh, en)
    }

    private fun recallReply(p: Person, tags: List<String>, nowMs: Long): AgentLine {
        val hits = recall(p, tags, 1, nowMs)
        if (hits.isEmpty()) {
            val spot = spotOf(p.locId)
            return AgentLine(
                "我们好像还没好好聊过？我是${p.def.zh}，${p.def.roleZh}，常在${spot.zh}。",
                "I don't think we've really talked yet? I'm ${p.def.en}, ${p.def.roleEn} — usually around the ${spot.en}."
            )
        }
        val zh = "当然记得。" + hits.joinToString(" ") { it.zh }
        val en = "Of course I remember. " + hits.joinToString(" ") { it.en }
        return AgentLine(zh, en)
    }

    private fun townReply(p: Person, nowMs: Long): AgentLine {
        val r = p.reflections.lastOrNull()
        if (r != null) return AgentLine("要说新鲜事……${r.zh}", "What's new… ${r.en}")
        val n = NEWS[(p.memories.size + p.index) % NEWS.size]
        return AgentLine(n.first, n.second)
    }

    private fun detectTags(text: String): List<String> {
        val low = text.lowercase()
        val out = ArrayList<String>()
        for ((tag, words) in TAG_WORDS) if (words.any { low.contains(it) }) out.add(tag)
        if (out.isEmpty() && text.any { it.code > 0x2E80 }) out.add("chat")
        return out
    }

    fun say(id: String, raw: String, nowMs: Long): AgentLine {
        val p = person(id) ?: return AgentLine("……", "…")
        val text = raw.trim().replace("\n", " ").take(120)
        if (text.isEmpty()) return AgentLine("嗯？你刚才想说什么？", "Hm? What were you going to say?")
        val low = text.lowercase()
        val tags = detectTags(text).toMutableList()
        p.lastPlayerTalk = nowMs
        bump(nowMs, "talk_$id")

        // 1) 自我介绍：记住名字（「我叫什么」这类提问不算自我介绍）
        val nameMatch = Regex("(?:我叫|我的名字是|叫我|我是)\\s*([^\\s，。,.!?！？~]{1,10})").find(text)
        val nameMatchEn = Regex("(?i)(?:my name is|i am|i'm|call me)\\s+([a-z][a-z0-9 _-]{0,14})").find(text)
        val rawName = (nameMatch?.groupValues?.get(1) ?: nameMatchEn?.groupValues?.get(1))?.trim().orEmpty()
        val badName = rawName.isEmpty() || rawName.any { it in "什么谁哪啥吗？?" } ||
            rawName.lowercase() in setOf("what", "who", "how", "where", "when", "why", "which", "your", "my")
        if ((nameMatch != null || nameMatchEn != null) && !badName) {
            val nm = rawName.take(14)
            addMem(p, KIND_CHAT, "${playerName}告诉我，ta叫$nm。", "${playerName} told me their name is $nm.", (tags + listOf("player", "name")).distinct(), 7, nowMs)
            maybeReflect(p, nowMs)
            return AgentLine("记住啦，$nm。很高兴认识你，以后在镇上碰到就打个招呼。", "Got it — $nm. Nice to meet you; I'll say hi whenever we pass in town.")
        }

        // 2) 喜欢 / 讨厌：当作个人偏好记住
        val likes = listOf("喜欢", "最爱", "热爱", "讨厌", "不喜欢", "爱", "like", "love", "hate", "favorite", "favourite").any { low.contains(it) }
        if (likes) {
            addMem(p, KIND_CHAT, "${playerName}告诉我：$text", "${playerName} told me: $text", (tags + listOf("player", "likes")).distinct(), 6, nowMs)
            maybeReflect(p, nowMs)
            return AgentLine("原来是这样，我记下了。以后再聊到，我会想起你说过的话。", "Good to know — I'll remember that. I'll think of it next time we talk about it.")
        }

        // 3) 先写入记忆流，再决定怎么接话（提问 → 检索；别的 → 通用回应）
        addMem(p, KIND_CHAT, "${playerName}跟我说：$text", "${playerName} told me: $text", (tags + "player").distinct(), if (tags.isEmpty()) 3 else 4, nowMs)
        maybeReflect(p, nowMs)
        val isQuestion = text.any { it in "？?" } || listOf("吗", "呢", "什么", "怎么", "为什么", "记得", "认识", "哪").any { text.contains(it) } ||
            Regex("(?i)\\b(what|why|how|when|where|who|do you|did you|remember|know)\\b").containsMatchIn(text)
        val queryTags = tags.filter { it != "player" && it != "chat" }
        if (isQuestion) {
            if (queryTags.any { it == "busy" }) return busyReply(p, nowMs)
            if (queryTags.any { it == "plan" }) return dayReply(p, nowMs)
            val q = if (queryTags.isEmpty()) listOf("player") else queryTags
            val hits = recall(p, q, 1, nowMs)
            if (hits.isNotEmpty()) {
                val label = TOPIC_LABEL[q.first()] ?: ("这个" to "that")
                return AgentLine("说到${label.first}，我想起：" + hits.joinToString(" ") { it.zh }, "Speaking of ${label.second}, I remember: " + hits.joinToString(" ") { it.en })
            }
        }
        val g = GENERIC_REPLIES[(p.memories.size + tags.size) % GENERIC_REPLIES.size]
        return AgentLine(g.first, g.second)
    }

    // ---------------------------------------------------------- 观察玩家行为
    fun observeStartFocus(nowMs: Long) {
        for (p in people) {
            addMem(p, KIND_OBS, "${playerName}在木工坊开工，要专注一会儿。", "${playerName} just started a focus session at the Carpentry.", listOf("player", "focus", "craft", "study"), 3, nowMs)
        }
        val mo = person("mo"); val he = person("he")
        mo?.let { p ->
            p.extras.removeAll { it.zh.contains("专注得怎么样") }
            p.extras.add(ExtraPlan("晚点我想去木工坊看看${playerName}专注得怎么样。", "I want to check on ${playerName}'s focus session at the Carpentry later.", nowMs))
            if (p.extras.size > 3) p.extras.removeAt(0)
        }
        he?.let { p ->
            p.extras.removeAll { it.zh.contains("番茄") }
            p.extras.add(ExtraPlan("晚饭给${playerName}留一份番茄炒蛋，专注完会饿。", "Save ${playerName} a portion of tomato and egg for dinner — focusing works up an appetite.", nowMs))
            if (p.extras.size > 3) p.extras.removeAt(0)
        }
        dirty = true
    }

    fun observeCraft(itemZh: String, itemEn: String, nowMs: Long) {
        for (p in people) {
            addMem(p, KIND_OBS, "广场上多了一件${itemZh}，是${playerName}摆出来的。", "A new ${itemEn} is on display on the plaza — ${playerName} put it there.", listOf("player", "craft", "plaza"), 4, nowMs)
            maybeReflect(p, nowMs)
        }
        dirty = true
    }

    // ---------------------------------------------------------- 面板数据
    fun planRows(id: String, nowMs: Long): List<PlanRow> {
        val p = person(id) ?: return emptyList()
        val minute = minuteOfDay(nowMs)
        val rows = ArrayList<PlanRow>()
        val blk = blockAt(p.def, minute)
        rows.add(PlanRow("现在 · ${spotOf(blk.loc).zh} · ${blk.actZh}", "Now · ${spotOf(blk.loc).en} · ${blk.actEn}", true))
        for (b in p.def.blocks.filter { it.fromMin > minute }.take(4)) {
            rows.add(PlanRow("${hhmm(b.fromMin)} · ${spotOf(b.loc).zh} · ${b.actZh}", "${hhmm(b.fromMin)} · ${spotOf(b.loc).en} · ${b.actEn}", false))
        }
        for (e in p.extras.takeLast(2)) rows.add(PlanRow("额外计划 · ${e.zh}", "Extra plan · ${e.en}", false))
        return rows
    }

    fun memoriesOf(id: String, limit: Int = 14): List<Mem> =
        person(id)?.memories?.filter { it.kind != KIND_REFLECT }?.sortedByDescending { it.ts }?.take(limit) ?: emptyList()

    fun reflectionsOf(id: String): List<Mem> =
        person(id)?.reflections?.sortedByDescending { it.ts }?.take(4) ?: emptyList()

    // ---------------------------------------------------------- 小镇生活：背包 · 好感 · 委托 · 钓鱼 · 采集
    fun dayEpoch(nowMs: Long): Long = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    private fun cnt(nowMs: Long, key: String): Int = daily[dayEpoch(nowMs).toString() + "|" + key] ?: 0

    private fun bump(nowMs: Long, key: String, n: Int = 1) {
        val k = dayEpoch(nowMs).toString() + "|" + key
        daily[k] = (daily[k] ?: 0) + n
        dirty = true
    }

    fun bagCount(itemId: String): Int = bag[itemId] ?: 0

    fun bagList(): List<Pair<TownItem, Int>> = TOWN_ITEMS.mapNotNull { it to bagCount(it.id) }.filter { it.second > 0 }

    fun addItem(itemId: String, n: Int = 1) {
        if (n == 0) return
        val cur = bagCount(itemId) + n
        if (cur <= 0) bag.remove(itemId) else bag[itemId] = cur
        dirty = true
    }

    fun affinityLevelOf(id: String): Int = affinityLevel(person(id)?.affinity ?: 0)

    /** 送礼：偏好礼物 +12（每日首次）/ 喜欢 +6 / 其他 +3；好感升级时居民回礼。 */
    // ---- v2.6：做菜 / 吃饭 ----
    fun canCook(rec: TownRecipe): Boolean = rec.need.all { (id, n) -> bagCount(id) >= n }

    fun cook(recId: String, nowMs: Long): AgentLine {
        val rec = TOWN_RECIPES.firstOrNull { it.id == recId } ?: return AgentLine("没有这道菜。", "No such recipe.")
        if (!canCook(rec)) return AgentLine("材料不够，做不了${rec.zh}。", "Not enough ingredients for ${rec.en}.")
        rec.need.forEach { (id, n) -> addItem(id, -n) }
        addItem(rec.id, 1)
        bump(nowMs, "cook"); bump(nowMs, "cook_${rec.id}")
        return AgentLine("灶上的水咕嘟咕嘟响，一碗热腾腾的${rec.zh}出锅了。（${rec.zh} +1）", "The pot bubbles away — a hot bowl of ${rec.en} is ready. (+1)")
    }

    /** 吃掉背包里的一份饭菜 / 饮品；返回 null 表示没有或不认识。 */
    fun eatItem(itemId: String): TownEatMeta? {
        val meta = TOWN_EAT[itemId] ?: return null
        if (bagCount(itemId) <= 0) return null
        addItem(itemId, -1)
        bump(System.currentTimeMillis(), "eat")
        return meta
    }

    fun give(id: String, itemId: String, nowMs: Long): AgentLine {
        val p = person(id) ?: return AgentLine("……", "…")
        val item = itemOf(itemId)
        if (bagCount(itemId) <= 0) return AgentLine("你包里没有${item.zh}。", "You don't have any ${item.en} in your bag.")
        val ex = AGENT_EXTRAS[id] ?: return AgentLine("……", "…")
        val favored = ex.favGift == itemId
        val liked = favored || itemId in ex.likedGifts
        val favKey = "giftfav_$id"
        val firstFavToday = favored && cnt(nowMs, favKey) == 0
        val delta = when { firstFavToday -> 12; liked -> 6; else -> 3 }
        if (favored) bump(nowMs, favKey)
        addItem(itemId, -1)
        p.lastPlayerTalk = nowMs
        addMem(p, KIND_CHAT, "${playerName}送了我一份${item.zh}。", "${playerName} gave me a ${item.en}.", listOf("player", "gift", "likes"), if (favored) 8 else 6, nowMs)
        bump(nowMs, "talk_$id")
        bump(nowMs, "gift_$id")
        p.affinity = (p.affinity + delta).coerceIn(0, 100)
        val after = affinityLevel(p.affinity)
        val sbZh = StringBuilder(); val sbEn = StringBuilder()
        when {
            firstFavToday -> { sbZh.append("哇，是${item.zh}！你怎么知道我喜欢这个……谢谢你，我会好好收着的。"); sbEn.append("Oh — a ${item.en}! How did you know I love this? Thank you, I'll keep it safe.") }
            liked -> { sbZh.append("谢谢你，${item.zh}我挺喜欢的！"); sbEn.append("Thank you — I quite like this ${item.en}!") }
            else -> { sbZh.append("谢谢你送我的${item.zh}，很贴心。"); sbEn.append("Thanks for the ${item.en} — that's thoughtful of you.") }
        }
        if (after > p.giftLevel) {
            p.giftLevel = after
            val back = itemOf(ex.returnGift)
            addItem(ex.returnGift, 1)
            sbZh.append("对了，这个${back.zh}送给你，算我的回礼。"); sbEn.append(" Here — take this ${back.en} as a little something back.")
            addMem(p, KIND_OBS, "我们的关系更近了一步（${affinityLevelName(p.affinity).first}），我送了${playerName}一份${back.zh}。", "We grew closer (${affinityLevelName(p.affinity).second}); I gave ${playerName} a ${back.en}.", listOf("player", "meet"), 7, nowMs)
        }
        maybeReflect(p, nowMs)
        return AgentLine(sbZh.toString(), sbEn.toString())
    }

    /** 邀请同行：好感 ≥ 15 时居民陪玩家走 45 秒。 */
    fun invite(id: String, nowMs: Long): AgentLine {
        val p = person(id) ?: return AgentLine("……", "…")
        p.lastPlayerTalk = nowMs
        bump(nowMs, "talk_$id")
        val reply = when {
            p.affinity < 15 -> AgentLine("我们还没那么熟呢……先多聊几次，或者送我点小东西吧？", "We're not that close yet… chat with me a few more times, or bring me a little something?")
            p.isAsleep -> AgentLine("我已经回宿舍准备睡啦，明天再一起走吧。", "I'm already back at the dorm for the night — let's walk tomorrow.")
            p.followUntil > nowMs -> AgentLine("我正跟着你呢，走慢一点。", "I'm already walking with you — slow down a little.")
            else -> {
                p.followUntil = nowMs + 45_000L
                p.affinity = (p.affinity + 2).coerceIn(0, 100)
                addMem(p, KIND_CHAT, "${playerName}邀我一起走走，我答应了。", "${playerName} invited me for a walk — I said yes.", listOf("player", "walk", "plaza"), 5, nowMs)
                AgentLine("好呀，我陪你走一会儿，想去哪儿？", "Sure — I'll walk with you for a bit. Where to?")
            }
        }
        maybeReflect(p, nowMs)
        return reply
    }

    /** 请居民教一手：好感 ≥ 10，每位居民每天一次，好感 +3。 */
    fun teach(id: String, nowMs: Long): AgentLine {
        val p = person(id) ?: return AgentLine("……", "…")
        val ex = AGENT_EXTRAS[id] ?: return AgentLine("……", "…")
        p.lastPlayerTalk = nowMs
        bump(nowMs, "talk_$id")
        if (p.affinity < 10) return AgentLine("我们才刚认识，等再熟一点，我就把压箱底的本事讲给你听。", "We've only just met — once we know each other a bit better, I'll share my best tricks.")
        if (cnt(nowMs, "teach_$id") >= 1) return AgentLine("今天已经教过你一遍了，先消化消化，明天再讲新的。", "I've already taught you once today — let that settle, and come back tomorrow.")
        bump(nowMs, "teach_$id")
        p.affinity = (p.affinity + 3).coerceIn(0, 100)
        addMem(p, KIND_CHAT, "${playerName}请我教TA一点${p.def.roleZh}的本事，我讲了「${ex.lessonZh}」。", "${playerName} asked me to teach them a trick of the ${p.def.roleEn} — I told them: ${ex.lessonEn}", listOf("player", "study", "craft"), 6, nowMs)
        maybeReflect(p, nowMs)
        return AgentLine("这个我在行。记住了：${ex.lessonZh}", "This I know. Remember: ${ex.lessonEn}")
    }

    fun collectFlower(nowMs: Long): AgentLine {
        if (cnt(nowMs, "flower") >= 3) return AgentLine("今天的花圃已经被你采过了，明天再来吧。", "You've picked the flower bed clean for today — come back tomorrow.")
        bump(nowMs, "flower")
        addItem("flower", 1)
        return AgentLine("你在花圃里挑了一小束开得最好的野花。（小野花 +1）", "You pick the best blooms from the flower bed. (Wildflower +1)")
    }

    fun readBook(nowMs: Long): AgentLine {
        if (cnt(nowMs, "read") >= 2) return AgentLine("今天已经读得够多了，让眼睛歇一歇吧。", "That's plenty of reading for today — give your eyes a rest.")
        bump(nowMs, "read")
        addItem("book_note", 1)
        return AgentLine("你在靠窗的位置读了一会儿书，随手记下一篇读书笔记。（读书笔记 +1）", "You read for a while by the window and jot down a reading note. (Reading notes +1)")
    }

    /** 钓鱼成功时的随机渔获：鲫鱼 55% / 锦鲤 25% / 星砂 10% / 旧靴子 10%。 */
    fun fish(nowMs: Long, roll: Float = Random.nextFloat()): Gain {
        val itemId = when {
            roll < 0.55f -> "fish_carp"
            roll < 0.80f -> "fish_koi"
            roll < 0.90f -> "star_sand"
            else -> "old_boot"
        }
        addItem(itemId, 1)
        if (itemId == "fish_carp" || itemId == "fish_koi") bump(nowMs, "fish_good")
        bump(nowMs, "fish_any")
        return when (itemId) {
            "old_boot" -> Gain(AgentLine("提上来一只旧靴子……也算没空军。（旧靴子 +1）", "Up comes an old boot… at least it wasn't nothing. (Old boot +1)"), itemId)
            "star_sand" -> Gain(AgentLine("钩上来一小撮亮晶晶的星砂！（星砂 +1）", "You hook up a pinch of glittering star sand! (Star sand +1)"), itemId)
            "fish_koi" -> Gain(AgentLine("是条红白锦鲤！今天运气不错。（锦鲤 +1）", "A red-and-white koi! Luck is on your side today. (Koi +1)"), itemId)
            else -> Gain(AgentLine("钓上来一条活蹦乱跳的鲫鱼。（鲫鱼 +1）", "A lively crucian carp flops onto the bank. (Crucian carp +1)"), itemId)
        }
    }

    data class SellResult(val ok: Boolean, val coins: Int, val zh: String, val en: String)

    fun priceOf(itemId: String): Int = FishingGame.speciesOf(itemId)?.price ?: when (itemId) {
        "old_boot" -> 2; "star_sand" -> 6; "flower" -> 3; "book_note" -> 4; "veggie" -> 4
        else -> 4
    }

    /** 卖一件背包物品换工分（目前主要用于渔获出售）。 */
    fun sell(itemId: String, nowMs: Long): SellResult {
        if (bagCount(itemId) <= 0) return SellResult(false, 0, "背包里没有这件东西可卖。", "Nothing in your bag to sell.")
        val price = priceOf(itemId)
        addItem(itemId, -1)
        bump(nowMs, "sell_item")
        val nm = itemOf(itemId)
        return SellResult(true, price, "卖掉了 1 份${nm.zh}，工分 +$price。", "Sold 1 ${nm.en} for +$price coins.")
    }

    /** 看漂提杆命中后入包（记录鱼种、尺寸与钓鱼委托计数）。 */
    fun catchFish(itemId: String, nowMs: Long, sizeCm: Int? = null, headlineZh: String? = null, headlineEn: String? = null): Gain {
        addItem(itemId, 1)
        val sp = FishingGame.speciesOf(itemId)
        if (sp != null) bump(nowMs, "fish_good")
        bump(nowMs, "fish_any")
        val nm = itemOf(itemId)
        val zh = headlineZh ?: buildString {
            append("钓上来一条${nm.zh}")
            if (sizeCm != null) append("（长约 ${sizeCm}cm）")
            append("！放进鱼篓了，可卖可吃可送朋友。")
        }
        val en = headlineEn ?: "Caught a ${nm.en}${if (sizeCm != null) " (~${sizeCm}cm)" else ""}! Kept in your creel — sell, cook or gift it."
        return Gain(AgentLine(zh, en), itemId)
    }

    fun observeFocus(minutes: Int, nowMs: Long) {
        if (minutes <= 0) return
        bump(nowMs, "focus_min", minutes)
    }

    // ---------------------------------------------------------- 今日委托（每天 3 条，按日期确定性生成）
    private val questTemplates = listOf("deliver", "chat", "focus", "fish", "read", "flower")

    fun quests(nowMs: Long): List<TownQuest> {
        val d = dayEpoch(nowMs)
        val seed = ((d * 2654435761L) and 0x7fffffffL).toInt()
        val out = ArrayList<TownQuest>()
        for (k in 0 until 3) {
            val tpl = questTemplates[((seed % 6) + k * 2) % 6]
            val ag = people[(((seed / 7) + k * 5) % people.size + people.size) % people.size]
            val qid = "q$d-$tpl"
            val q = when (tpl) {
                "deliver" -> {
                    val ex = AGENT_EXTRAS[ag.def.id]!!
                    val g = itemOf(ex.favGift)
                    val prog = cnt(nowMs, "gift_${ag.def.id}").coerceAtMost(1)
                    TownQuest(qid, "给${ag.def.zh}送一份TA喜欢的${g.zh}", "Give ${ag.def.en} a ${g.en} they love", prog, 1, 12, qid in claimed, prog >= 1 && qid !in claimed)
                }
                "chat" -> {
                    val prog = cnt(nowMs, "talk_${ag.def.id}").coerceAtMost(2)
                    TownQuest(qid, "和${ag.def.zh}聊两次天", "Chat with ${ag.def.en} twice", prog, 2, 10, qid in claimed, prog >= 2 && qid !in claimed)
                }
                "focus" -> {
                    val prog = cnt(nowMs, "focus_min").coerceAtMost(25)
                    TownQuest(qid, "专注满 25 分钟", "Focus for 25 minutes", prog, 25, 15, qid in claimed, prog >= 25 && qid !in claimed)
                }
                "fish" -> {
                    val prog = cnt(nowMs, "fish_good").coerceAtMost(1)
                    TownQuest(qid, "在池塘钓到一条鱼", "Catch a fish at the pond", prog, 1, 8, qid in claimed, prog >= 1 && qid !in claimed)
                }
                "read" -> {
                    val prog = cnt(nowMs, "read").coerceAtMost(1)
                    TownQuest(qid, "在图书馆读一次书", "Read once in the Library", prog, 1, 6, qid in claimed, prog >= 1 && qid !in claimed)
                }
                else -> {
                    val prog = cnt(nowMs, "flower").coerceAtMost(1)
                    TownQuest(qid, "在花圃采一次小野花", "Pick wildflowers once", prog, 1, 6, qid in claimed, prog >= 1 && qid !in claimed)
                }
            }
            out.add(q)
        }
        return out
    }

    fun claimQuest(id: String, nowMs: Long): Int {
        val q = quests(nowMs).firstOrNull { it.id == id } ?: return 0
        if (!q.ready) return 0
        claimed.add(id)
        dirty = true
        return q.reward
    }

    // ---------------------------------------------------------- 持久化（自定义行格式，双端通用）
    private fun esc(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (ch in s) when (ch) {
            '\\' -> sb.append("\\\\")
            '\t' -> sb.append("\\t")
            '\n' -> sb.append("\\n")
            '\r' -> {}
            else -> sb.append(ch)
        }
        return sb.toString()
    }

    private fun unesc(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    't' -> sb.append('\t'); 'n' -> sb.append('\n'); '\\' -> sb.append('\\')
                    else -> sb.append(s[i + 1])
                }
                i += 2
            } else { sb.append(ch); i++ }
        }
        return sb.toString()
    }

    fun serialize(): String {
        val sb = StringBuilder()
        sb.append("ZTA1\n")
        sb.append("n\t").append(esc(playerName)).append('\n')
        for ((k, v) in bag) if (v > 0) sb.append("b\t").append(k).append('\t').append(v).append('\n')
        for (p in people) {
            sb.append("a\t").append(p.def.id).append('\t').append(p.lastReflectAt).append('\t').append(if (p.metPlayer) 1 else 0)
                .append('\t').append(p.affinity).append('\t').append(p.giftLevel).append('\n')
            for (m in p.memories) {
                sb.append("m\t").append(m.kind).append('\t').append(m.importance).append('\t').append(m.ts).append('\t').append(m.lastAccess)
                    .append('\t').append(m.tags.joinToString(",")).append('\t').append(esc(m.zh)).append('\t').append(esc(m.en)).append('\n')
            }
        }
        val today = dayEpoch(clock())
        for ((k, v) in daily) {
            val d = k.substringBefore("|").toLongOrNull() ?: continue
            if (d >= today - 1) sb.append("d\t").append(k).append('\t').append(v).append('\n')
        }
        for (q in claimed) sb.append("c\t").append(q).append('\n')
        return sb.toString()
    }

    fun deserialize(data: String, now: Long): Boolean {
        val lines = data.split("\n")
        if (lines.isEmpty() || lines[0].trim() != "ZTA1") return false
        val loaded = HashSet<String>()
        var anyAgent = false
        var current: Person? = null
        bag.clear(); daily.clear(); claimed.clear()
        try {
            for (i in 1 until lines.size) {
                val ln = lines[i]
                if (ln.isEmpty()) continue
                val f = ln.split("\t")
                when (f[0]) {
                    "n" -> if (f.size > 1) playerName = unesc(f[1]).ifBlank { playerName }
                    "a" -> {
                        val p = people.firstOrNull { it.def.id == f[1] }
                        if (p == null) { current = null; continue }
                        anyAgent = true
                        p.memories.clear(); p.reflections.clear(); p.extras.clear()
                        p.lastReflectAt = f.getOrNull(2)?.toLongOrNull() ?: 0L
                        p.metPlayer = (f.getOrNull(3) ?: "0") == "1"
                        p.affinity = (f.getOrNull(4)?.toIntOrNull() ?: 0).coerceIn(0, 100)
                        p.giftLevel = (f.getOrNull(5)?.toIntOrNull() ?: 0).coerceIn(0, 4)
                        p.followUntil = 0L
                        loaded.add(p.def.id)
                        current = p
                    }
                    "b" -> {
                        if (f.size >= 3) {
                            val n = f[2].toIntOrNull() ?: 0
                            if (n > 0) bag[f[1]] = n
                        }
                    }
                    "d" -> {
                        if (f.size >= 3) daily[f[1]] = f[2].toIntOrNull() ?: 0
                    }
                    "c" -> if (f.size >= 2) claimed.add(f[1])
                    "m" -> {
                        val p = current ?: continue
                        if (f.size < 8) continue
                        val m = Mem(
                            f[1], unesc(f[6]), unesc(f[7]),
                            if (f[5].isBlank()) mutableListOf() else f[5].split(",").toMutableList(),
                            f[2].toIntOrNull() ?: 3, f[3].toLongOrNull() ?: now, f[4].toLongOrNull() ?: now
                        )
                        p.memories.add(m)
                        if (m.kind == KIND_REFLECT) p.reflections.add(m)
                    }
                }
            }
        } catch (e: Exception) {
            return false
        }
        if (!anyAgent) return false
        // 新增的居民（旧存档里没有）补种初始记忆
        for (p in people) if (p.def.id !in loaded) seedPerson(p, now)
        return true
    }

    private fun seedPerson(p: Person, now: Long) {
        p.memories.clear(); p.reflections.clear()
        var k = 0
        for (s in p.def.seeds) {
            val isReflect = s.kind == KIND_REFLECT
            val ts = if (isReflect) now - (p.index + 2) * 3_600_000L else now - (p.index + 1) * 3_600_000L - k * 1_800_000L
            val m = Mem(s.kind, s.zh, s.en, s.tags.toMutableList(), s.imp, ts, ts)
            p.memories.add(m)
            if (isReflect) p.reflections.add(m)
            k++
        }
        p.lastReflectAt = now - 1000L
    }

    private fun seedAll(now: Long) {
        for (p in people) seedPerson(p, now)
        dirty = true
    }

    private fun loadState(now: Long): Boolean {
        val raw = try { store?.load() } catch (e: Exception) { null } ?: return false
        if (raw.isBlank()) return false
        return deserialize(raw, now)
    }

    fun saveState() {
        try { store?.save(serialize()) } catch (e: Exception) { }
        dirty = false
        lastSaveAt = clock()
    }

    fun saveIfDirty() {
        if (dirty) saveState()
    }

    companion object {
        const val SPEED = 42f
        const val PAIR_COOLDOWN = 65_000L
        const val REFLECT_THRESHOLD = 14
    }
}
