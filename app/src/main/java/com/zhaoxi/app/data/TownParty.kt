package com.zhaoxi.app.data

import kotlin.math.pow

/**
 * 小镇节庆、生日与彩花球庆祝文案 + 高对比配色标准。
 * 覆盖全部 22 个节日主题（14 个中国节日优先 + 8 个世界大节），纯 Kotlin 可单测校验对比度与完整性。
 */
object TownParty {
    /** 地图文字高对比标签：深墨绿底 + 暖白字（草地/路面/湖面/夜色上都清晰）。 */
    const val LABEL_BG: Long = 0xF214231DL
    const val LABEL_FG: Long = 0xFFFFF6D6L
    const val LIGHT_LABEL_BG: Long = 0xF7F7F4ECL
    const val LIGHT_LABEL_FG: Long = 0xFF14231DL
    const val SIGN_BG: Long = 0xFF14231DL
    const val SIGN_LIT_FG: Long = 0xFFDDF26BL
    const val SIGN_LOCKED_FG: Long = 0xFFD3DDD6L

    val CONFETTI_COLORS: List<Long> = listOf(
        0xFFFF5D73L, 0xFFFFC93CL, 0xFF4CC9F0L, 0xFF9B5DE5L, 0xFF6EDB8BL, 0xFFFF9F43L, 0xFFF15BB5L
    )

    fun festivalBlessing(theme: TownTheme): Pair<String, String>? = when (theme) {
        // ---------------- 中国节日 ----------------
        TownTheme.LUNAR_NEW_YEAR -> "新春大吉！祝你阖家团圆、万事顺遂、福气满满" to "Happy Spring Festival! Reunion and good fortune to you."
        TownTheme.LANTERN -> "元宵快乐！愿花灯照亮前路，汤圆甜甜蜜蜜，团团圆圆" to "Happy Lantern Festival! Sweet dumplings and bright lanterns."
        TownTheme.DRAGON_HEAD -> "二月二龙抬头！祝你鸿运当头、抬头见喜、精神百倍" to "Dragon Head Day! May good luck rise with the spring dragon."
        TownTheme.QINGMING -> "清明安康！柳绿春深，愿你珍惜眼前春光与身边人" to "Qingming wishes — cherish spring and those beside you."
        TownTheme.DRAGON_BOAT -> "端午安康！祝你粽有好事发生，一帆风顺，平安喜乐" to "Happy Dragon Boat Festival! Zongzi, health and smooth sailing."
        TownTheme.QIXI -> "七夕快乐！愿有人与你立黄昏、问你粥可温，也愿你好好爱自己" to "Happy Qixi! May love and kindness surround you."
        TownTheme.MID_AUTUMN -> "中秋快乐！花好月圆人团圆，月饼甜甜、日子圆圆满满" to "Happy Mid-Autumn Festival! Reunion under the full moon."
        TownTheme.DOUBLE_NINTH -> "重阳安康！愿你登高望远步步高升，家中长辈健康长寿" to "Happy Double Ninth Festival! Health and high spirits."
        TownTheme.LABA -> "腊八快乐！喝碗热腊八粥，暖身暖心，年味越来越近了" to "Happy Laba Festival! A warm bowl of congee against the winter cold."
        TownTheme.WINTER_SOLSTICE -> "冬至快乐！饺子汤圆都热乎，愿你这个冬天暖暖和和、团圆安康" to "Happy Winter Solstice! Warm dumplings and a cozy winter."
        TownTheme.NEW_YEAR -> "新年快乐！愿你新岁所愿皆成，岁岁平安，日日有进步" to "Happy New Year! May every wish find its way to you."
        TownTheme.LABOR_DAY -> "劳动节快乐！你的每一分认真都值得被看见，假期好好休息吧" to "Happy Labour Day! Rest well — your effort matters."
        TownTheme.CHILDRENS_DAY -> "六一快乐！愿你眼里有光、心里有糖，永远保有好奇心" to "Happy Children's Day! Keep wonder in your heart."
        TownTheme.NATIONAL_DAY -> "国庆快乐！假期好好放松，去看看山河，也给生活充充电" to "Happy National Day holiday! Enjoy the holiday."

        // ---------------- 世界节日 ----------------
        TownTheme.VALENTINE -> "情人节快乐！愿你被人温柔惦记，也好好爱自己" to "Happy Valentine's Day! Loved by others, and kind to yourself."
        TownTheme.APRIL_FOOLS -> "愚人节快乐！开个善意的小玩笑，愿你今天笑声不断" to "Happy April Fools' Day! Smiles and kind surprises today."
        TownTheme.EASTER -> "复活节快乐！彩蛋里藏着春天，也藏着新的希望与勇气" to "Happy Easter! Eggs and springtime carry new hope."
        TownTheme.MOTHERS_DAY -> "母亲节快乐！祝妈妈平安喜乐、永远被爱，也替你说声辛苦了" to "Happy Mother's Day! Grateful for every mother's love."
        TownTheme.FATHERS_DAY -> "父亲节快乐！祝爸爸们健康顺遂，肩上的担子也有人分担" to "Happy Father's Day! Health and warmth to fathers."
        TownTheme.HALLOWEEN -> "万圣夜快乐！不给糖就捣蛋～今晚点亮南瓜灯吧" to "Happy Halloween! Trick or treat — pumpkins aglow!"
        TownTheme.THANKSGIVING -> "感恩节快乐！感谢每一次努力、每一份陪伴，愿你心怀感恩、收获满满" to "Happy Thanksgiving! Grateful for every step and every friend."
        TownTheme.CHRISTMAS -> "圣诞快乐！愿你平安喜乐，灯下常有暖茶" to "Merry Christmas! Peace, joy and warm tea by the light."
        TownTheme.NONE -> null
        else -> FestivalCatalog.item(theme)?.let { Pair(it.blessZh, it.blessEn) }
    }

    fun festivalGreetingTag(theme: TownTheme): Pair<String, String>? = when (theme) {
        TownTheme.LUNAR_NEW_YEAR -> "🧧 新春大吉" to "🧧 Happy CNY"
        TownTheme.LANTERN -> "🏮 元宵快乐" to "🏮 Lantern Fest"
        TownTheme.DRAGON_HEAD -> "🐉 龙抬头" to "🐉 Dragon Head"
        TownTheme.QINGMING -> "🌿 清明安康" to "🌿 Qingming"
        TownTheme.DRAGON_BOAT -> "🐲 端午安康" to "🐲 Dragon Boat"
        TownTheme.QIXI -> "💫 七夕快乐" to "💫 Qixi"
        TownTheme.MID_AUTUMN -> "🌕 中秋快乐" to "🌕 Mid-Autumn"
        TownTheme.DOUBLE_NINTH -> "🌼 重阳安康" to "🌼 Double Ninth"
        TownTheme.LABA -> "🥣 腊八快乐" to "🥣 Laba"
        TownTheme.WINTER_SOLSTICE -> "🥟 冬至快乐" to "🥟 Solstice"
        TownTheme.NEW_YEAR -> "🎆 新年快乐" to "🎆 Happy New Year"
        TownTheme.LABOR_DAY -> "🌺 劳动光荣" to "🌺 Labour Day"
        TownTheme.CHILDRENS_DAY -> "🍭 六一快乐" to "🍭 Kids' Day"
        TownTheme.NATIONAL_DAY -> "🇨🇳 国庆快乐" to "🇨🇳 National Day"
        TownTheme.VALENTINE -> "💌 情人节快乐" to "💌 Valentine"
        TownTheme.APRIL_FOOLS -> "🤡 愚人节快乐" to "🤡 April Fools"
        TownTheme.EASTER -> "🐣 复活节快乐" to "🐣 Happy Easter"
        TownTheme.MOTHERS_DAY -> "🌷 母亲节快乐" to "🌷 Mother's Day"
        TownTheme.FATHERS_DAY -> "🎖 父亲节快乐" to "🎖 Father's Day"
        TownTheme.HALLOWEEN -> "🎃 万圣快乐" to "🎃 Halloween"
        TownTheme.THANKSGIVING -> "🍁 感恩有你" to "🍁 Thanksgiving"
        TownTheme.CHRISTMAS -> "🎄 圣诞快乐" to "🎄 Merry Xmas"
        TownTheme.NONE -> null
        else -> FestivalCatalog.item(theme)?.let { Pair(it.tagZh, it.tagEn) }
    }

    fun labelShort(theme: TownTheme): String = when (theme) {
        TownTheme.LUNAR_NEW_YEAR -> "春节"
        TownTheme.LANTERN -> "元宵节"
        TownTheme.DRAGON_HEAD -> "龙抬头"
        TownTheme.QINGMING -> "清明节"
        TownTheme.DRAGON_BOAT -> "端午节"
        TownTheme.QIXI -> "七夕节"
        TownTheme.MID_AUTUMN -> "中秋节"
        TownTheme.DOUBLE_NINTH -> "重阳节"
        TownTheme.LABA -> "腊八节"
        TownTheme.WINTER_SOLSTICE -> "冬至"
        TownTheme.NEW_YEAR -> "元旦新年"
        TownTheme.LABOR_DAY -> "劳动节"
        TownTheme.CHILDRENS_DAY -> "儿童节"
        TownTheme.NATIONAL_DAY -> "国庆"
        TownTheme.VALENTINE -> "情人节"
        TownTheme.APRIL_FOOLS -> "愚人节"
        TownTheme.EASTER -> "复活节"
        TownTheme.MOTHERS_DAY -> "母亲节"
        TownTheme.FATHERS_DAY -> "父亲节"
        TownTheme.HALLOWEEN -> "万圣夜"
        TownTheme.THANKSGIVING -> "感恩节"
        TownTheme.CHRISTMAS -> "圣诞节"
        TownTheme.NONE -> ""
        else -> FestivalCatalog.item(theme)?.zh ?: ""
    }

    fun decorDesc(theme: TownTheme): String = when (theme) {
        TownTheme.LUNAR_NEW_YEAR -> "红灯笼挂满灯柱、春联与福字上墙、夜空烟花绽放，居民戴围巾送新春祝福。"
        TownTheme.LANTERN -> "广场上空挂满五彩宫灯与灯串，西池漂起粉白荷花灯，居民互祝「元宵快乐」。"
        TownTheme.DRAGON_HEAD -> "一条金色长龙风筝在广场上空翻腾盘旋，春绿彩带飘扬，鸿运抬头。"
        TownTheme.QINGMING -> "细雨如丝、柳枝低垂抽新芽，广场摆上竹屉青团，清新雅致。"
        TownTheme.DRAGON_BOAT -> "镜湖上红金龙舟破浪前行、健儿整齐划桨溅水花，屋檐下挂艾草与粽子串。"
        TownTheme.QIXI -> "西池上飞起鹊桥剪影，粉色与紫色星带横跨夜空，孔明天灯缓缓升空。"
        TownTheme.MID_AUTUMN -> "夜空高悬金黄满月与月晕，玉兔望月、月饼竹蒸笼上桌，金桂花瓣飘落。"
        TownTheme.DOUBLE_NINTH -> "广场摆起金黄、紫红菊花盆栽与茱萸红果枝，橙红秋叶随风飘落。"
        TownTheme.LABA -> "广场灶上熬着一大锅红枣莲子腊八粥，热气袅袅、红灯笼添暖。"
        TownTheme.WINTER_SOLSTICE -> "热气腾腾的饺子盘与汤圆碗上桌，雪花轻飘，暖炉微光映着雪地。"
        TownTheme.NEW_YEAR -> "跨年夜挂满红灯笼、放绚丽烟花，广场贴上金色福字，居民互祝「新年快乐」。"
        TownTheme.LABOR_DAY -> "广场插起红旗与金色麦穗花环，齿轮与奖章装饰亮眼，致敬劳动者。"
        TownTheme.CHILDRENS_DAY -> "彩色纸风车随风飞转、糖果与棒棒糖装饰、缤纷气球升空，童趣满满。"
        TownTheme.NATIONAL_DAY -> "路灯挂上五星红旗、广场红花环绕，金光闪烁，居民互祝「国庆快乐」。"
        TownTheme.VALENTINE -> "玫瑰拱门与爱心气球飘在广场，粉色花瓣飘落，居民送上温柔祝福。"
        TownTheme.APRIL_FOOLS -> "小丑尖帽与搞怪问号彩旗挂起，彩花球不时喷洒彩带，居民说幽默玩笑话。"
        TownTheme.EASTER -> "彩色复活蛋藏在草坪，小兔子蹦蹦跳跳，居民互祝「复活节快乐」。"
        TownTheme.MOTHERS_DAY -> "广场摆满粉色康乃馨花束与爱心花墙，粉色心形花瓣缓缓飘落。"
        TownTheme.FATHERS_DAY -> "蓝金双色丝带与荣誉星章装饰广场，稳重又温暖，祝爸爸们节日快乐。"
        TownTheme.HALLOWEEN -> "南瓜灯在广场亮起火苗，小幽灵与蝙蝠出没，居民闹着「不给糖就捣蛋」。"
        TownTheme.THANKSGIVING -> "广场摆出金黄南瓜、麦穗与火鸡丰收篮，金红枫叶漫天飘落，暖意融融。"
        TownTheme.CHRISTMAS -> "圣诞树挂彩灯与礼盒、门窗圣诞花环、全镇飘雪，居民戴圣诞帽互道「圣诞快乐」，面包房还有限定姜饼。"
        TownTheme.NONE -> "今天不是装饰节日，广场挂着日常彩旗；节日到来时会自动换上节日装扮，也可以先在下面预览看看。"
        else -> FestivalCatalog.item(theme)?.descZh ?: ""
    }

    val BIRTHDAY_WISHES: List<Pair<String, String>> = listOf(
        "生日快乐！愿新的一岁心想事成" to "Happy birthday! Wishing you every joy this year.",
        "生日快乐！蛋糕甜甜，好运连连" to "Happy birthday! Sweet cake, sweeter luck!",
        "祝你生日快乐，天天都有好心情" to "Wishing you a birthday full of smiles.",
        "吹蜡烛许愿啦，愿望一定实现！" to "Make a wish — may it come true!",
        "生日快乐！愿你眼里有光、脚下有路" to "Happy birthday! Light in your eyes, road under your feet."
    )

    val CHEER_LINES: List<Pair<String, String>> = listOf(
        "彩带飞起来啦！天天开心！" to "Confetti flying! Happiness every day!",
        "撒花庆祝～今天也是闪闪发亮的一天！" to "Pom-poms up! Shine bright today!",
        "砰——彩花球开出彩虹啦！" to "Pop! The confetti cannon bloomed into a rainbow!",
        "一起欢呼吧！好事正在发生～" to "Cheer together — good things are on their way!"
    )

    fun cheerForTheme(theme: TownTheme, birthdayNames: List<String>): Pair<String, String> {
        if (birthdayNames.isNotEmpty()) {
            val who = birthdayNames.take(2).joinToString("、")
            return "祝${who}生日快乐！" to "Happy birthday, ${who}!"
        }
        return festivalGreetingTag(theme)?.first?.let { Pair(it, it) } ?: CHEER_LINES.first()
    }

    fun hasFestivalDecor(theme: TownTheme): Boolean = theme != TownTheme.NONE

    // ---------------- WCAG 相对亮度与对比度（纯数学，不依赖 Android Color） ----------------
    private fun srgbChannel(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    fun relativeLuminance(argb: Long): Double {
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return 0.2126 * srgbChannel(r) + 0.7152 * srgbChannel(g) + 0.0722 * srgbChannel(b)
    }

    fun contrastRatio(fg: Long, bg: Long): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }
}
