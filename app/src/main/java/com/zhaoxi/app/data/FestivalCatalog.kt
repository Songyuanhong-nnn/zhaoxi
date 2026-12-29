package com.zhaoxi.app.data

import java.time.DayOfWeek
import java.time.LocalDate

/** 新增节日的地面/立体模型道具种类（由 TownFestivalModels 统一绘制立体模型）。 */
enum class FestivalPropKind {
    LANTERN_FAIR, FLOWER_ARCH, BUNTING_STAGE, GIFT_STALL, FOOD_FEAST, TEA_TABLE,
    PLANT_TREE, BOOK_STALL, MUSIC_STAGE, CAT_HOUSE, ICE_CREAM_TRUCK, BEER_GARDEN,
    MASK_PARADE, SKY_LANTERN_RACK, BAMBOO_GROVE, WATER_DRUM, HORSE_STATUE, MILK_POT,
    SNOW_MAN, EGG_NEST, HEART_BALLOON, FARM_HARVEST, RICE_SHOOT, LOTUS_RIVER, SEEDLING_POT,
    RAIN_UMBRELLA, SUNFLOWER_FIELD, MAPLE_BONFIRE, CHILI_BRAID, OSMANTHUS_POT, CHRYSANTHEMUM_BED
}

/** 新增节日的空中粒子/天象特效种类。 */
enum class FestivalSkyKind {
    PETALS, CONFETTI, FIREFLIES, RAIN_DROP, LEAVES, GOLD_SPARK, SNOW, HEARTS,
    LANTERN_FLOAT, STARS, BALLOONS, BUBBLES, RAINBOW, METEOR
}

data class FestivalCatalogItem(
    val theme: TownTheme,
    val group: String, // CHINESE / WORLD / SOLAR_TERM
    val zh: String,
    val en: String,
    val glyph: String,
    val c1: Long,
    val c2: Long,
    val prop: FestivalPropKind,
    val sky: FestivalSkyKind,
    val blessZh: String,
    val blessEn: String,
    val tagZh: String,
    val tagEn: String,
    val descZh: String,
    val actZh: String,
    val actEn: String,
    val makeRanges: (Int) -> List<Pair<LocalDate, LocalDate>>
)

/**
 * 扩充中外节日与二十四节气目录（53 个新增主题，连同原有 22 个共 75 个主题）。
 * 所有日期区间均由公历/农历换算/天文节气公式计算，可纯 JVM 验证；中国节日在优先级上先于世界节日与节气。
 */
object FestivalCatalog {
    private fun md(y: Int, m: Int, d: Int, days: Int = 1): Pair<LocalDate, LocalDate> {
        val s = LocalDate.of(y, m, d)
        return s to s.plusDays(days - 1L)
    }

    private fun nth(y: Int, m: Int, dow: DayOfWeek, n: Int): LocalDate {
        val first = LocalDate.of(y, m, 1)
        val off = (dow.value - first.dayOfWeek.value + 7) % 7
        return first.plusDays((off + (n - 1) * 7).toLong())
    }

    private fun solarRule(m: Int, d: Int, days: Int = 1): (Int) -> List<Pair<LocalDate, LocalDate>> =
        { y -> listOf(md(y, m, d, days)) }

    /** 农历节日：遍历上一年与本年，返回所有与公历 year 相交的展示区间（处理跨年腊月/正月不丢节日）。 */
    private fun lunarRule(m: Int, d: Int, spanDays: Int = 1, startOffsetDays: Int = 0): (Int) -> List<Pair<LocalDate, LocalDate>> =
        { y ->
            val res = ArrayList<Pair<LocalDate, LocalDate>>()
            for (ly in listOf(y - 1, y)) {
                val base = LunarCalendar.lunarToSolar(ly, m, d) ?: continue
                val s = base.plusDays(startOffsetDays.toLong())
                val e = s.plusDays(spanDays - 1L)
                if (s.year <= y && e.year >= y) res.add(s to e)
            }
            res.distinctBy { it.first }
        }

    private fun solarSpanRule(monthStart: Int, dayStart: Int, dayEnd: Int): (Int) -> List<Pair<LocalDate, LocalDate>> =
        { y -> listOf(LocalDate.of(y, monthStart, dayStart) to LocalDate.of(y, monthStart, dayEnd)) }

    private val cnNew = listOf(
        FestivalCatalogItem(TownTheme.XIAONIAN, "CHINESE", "小年", "Little New Year", "🧹", 0xFFC62828L, 0xFFFFD86BL, FestivalPropKind.LANTERN_FAIR, FestivalSkyKind.GOLD_SPARK,
            "小年快乐！掸尘扫房迎新春，灶糖甜甜日子黏", "Happy Little New Year! Sweep away the old and welcome spring.",
            "🧹 小年纳福", "🧹 Little NY", "广场挂起红灯笼与糖瓜祭灶小摊，年味渐浓，大扫除迎新年。",
            "掸尘扫房、贴窗花、吃灶糖，预备过大年。", "Spring cleaning, window paper-cuts and malt candy.", lunarRule(12, 23, spanDays = 2)),
        FestivalCatalogItem(TownTheme.REN_DAY, "CHINESE", "人日节", "Renri (Human Day)", "🎋", 0xFFE91E63L, 0xFFFFD86BL, FestivalPropKind.FLOWER_ARCH, FestivalSkyKind.PETALS,
            "正月初七人日快乐！愿你人勤春早、平安康健", "Happy Renri! May you be healthy and thriving.",
            "🎋 人日安康", "🎋 Human Day", "正月初七「人胜节」，广场悬挂五彩人胜花胜与迎春花环。",
            "戴人胜、吃七宝羹、登高祈福。", "Wearing festive ornaments, seven-herb soup and wishing for good health.", lunarRule(1, 7)),
        FestivalCatalogItem(TownTheme.FLOWER_DAY, "CHINESE", "花朝节", "Flower Festival", "🌸", 0xFFEC407AL, 0xFFB2DFDBL,
            FestivalPropKind.FLOWER_ARCH, FestivalSkyKind.PETALS,
            "花朝节快乐！百花生日，愿你如花盛放、明媚如春", "Happy Flower Day! May your life bloom brightly.",
            "🌸 花朝踏青", "🌸 Flower Fest", "花朝节百花生辰，广场立起鲜花拱门与花神花篮，落英缤纷。",
            "赏红护花、扑蝶游园、酿百花酒。", "Admiring blossoms, tying red ribbons on flowers.", lunarRule(2, 12, spanDays = 2)),
        FestivalCatalogItem(TownTheme.SHANGSI, "CHINESE", "上巳节", "Shangsi Festival", "🌿", 0xFF43A047L, 0xFF26C6DAL,
            FestivalPropKind.TEA_TABLE, FestivalSkyKind.BUBBLES,
            "上巳节快乐！曲水流觞，愿春风拂去烦忧", "Happy Shangsi! May the spring breeze wash away worries.",
            "🌿 曲水流觞", "🌿 Shangsi", "上巳春浴踏青，广场摆起曲水流觞茶席与兰草香囊摊。",
            "祓禊踏青、曲水流觞、佩兰祈祥。", "Spring outings, flowing-cup poetry and orchid sachets.", lunarRule(3, 3, spanDays = 2)),
        FestivalCatalogItem(TownTheme.COLD_FOOD, "CHINESE", "寒食节", "Cold Food Festival", "🍃", 0xFF558B2FL, 0xFF90A4AEL,
            FestivalPropKind.FOOD_FEAST, FestivalSkyKind.RAIN_DROP,
            "寒食安康！青团寒食冷亦香，心静春更长", "Peaceful Cold Food Festival — cool greens, warm heart.",
            "🍃 寒食青团", "🍃 Cold Food", "寒食禁烟取新火，广场摆上寒食糕点与柳叶冷盘。",
            "吃寒食青团、插柳、禁火冷食思古。", "Cold food, qingtuan and willow branches.", { y -> val d = LunarCalendar.qingmingDate(y).minusDays(1); listOf(d to d) }),
        FestivalCatalogItem(TownTheme.SUN_BATH, "CHINESE", "六月六晒书节", "Sun Bath & Book Drying", "📚", 0xFFF59E0BL, 0xFF10B981L,
            FestivalPropKind.BOOK_STALL, FestivalSkyKind.GOLD_SPARK,
            "六月六快乐！晒书晒被晒心情，万物明朗", "Happy Sixth-of-June! Sun-kissed books and bright moods.",
            "📚 六月六晒书", "📚 Sun & Books", "天贶晒书节，广场支起竹书架晾晒古籍，红绳彩旗点缀。",
            "晒书防蠹、晒伏姜、尝新面。", "Drying books in sunlight and tasting seasonal noodles.", lunarRule(6, 6, spanDays = 2)),
        FestivalCatalogItem(TownTheme.ZHONGYUAN, "CHINESE", "中元河灯节", "Zhongyuan Lanterns", "🏮", 0xFF7C4DFFL, 0xFFFFB74DL,
            FestivalPropKind.SKY_LANTERN_RACK, FestivalSkyKind.LANTERN_FLOAT,
            "中元河灯寄思：愿思念有处安放，平安常伴", "May river lanterns carry warm thoughts and peace.",
            "🏮 河灯寄思", "🏮 River Lanterns", "西池漂起暖色荷花河灯，广场设素荷灯架，温柔静谧。",
            "放河灯、寄思念、祈安宁。", "Floating lotus lanterns for remembrance and peace.", lunarRule(7, 15, spanDays = 2)),
        FestivalCatalogItem(TownTheme.HANYI, "CHINESE", "寒衣节", "Cold-Coat Festival", "🧥", 0xFF5C6BCL, 0xFFFFD54FL,
            FestivalPropKind.FLOWER_ARCH, FestivalSkyKind.LEAVES,
            "寒衣节添暖：天冷了，记得加衣，愿温暖常伴你左右", "As cold arrives, wrap up warm and stay cared for.",
            "🧥 添衣保暖", "🧥 Keep Warm", "初冬添衣日，广场挂起织物暖彩与菊花暖炉小景。",
            "添衣保暖、祭祖追思、念亲恩。", "Putting on warm clothes and remembering loved ones.", lunarRule(10, 1, spanDays = 2)),
        FestivalCatalogItem(TownTheme.XIAYUAN, "CHINESE", "下元节", "Xiayuan Festival", "🌕", 0xFF3949ABL, 0xFFFFD86BL,
            FestivalPropKind.LANTERN_FAIR, FestivalSkyKind.LANTERN_FLOAT,
            "下元解厄，愿烦恼消散、好运连连、水逆退散", "May troubles fade and good fortune flow to you.",
            "🌕 下元祈福", "🌕 Xiayuan", "农历十月十五下元节，广场悬挂水色与金色宫灯祈安。",
            "祭水官解厄、吃豆沙包、祈平安。", "Water-officer blessings, red-bean buns and peace.", lunarRule(10, 15, spanDays = 2)),
        FestivalCatalogItem(TownTheme.ARBOR_DAY, "CHINESE", "植树节", "Arbor Day", "🌳", 0xFF2E7D32L, 0xFF8BC34AL,
            FestivalPropKind.PLANT_TREE, FestivalSkyKind.PETALS,
            "植树节快乐！种下一棵树，收获一片绿荫与希望", "Happy Arbor Day! Plant a tree, grow hope.",
            "🌳 植树造林", "🌳 Arbor Day", "广场立起树苗培育架与铁锹水桶，新栽小树苗迎风成长。",
            "植树护绿、种花浇水、亲近自然。", "Planting saplings, watering greens and loving nature.", solarRule(3, 12)),
        FestivalCatalogItem(TownTheme.YOUTH_DAY, "CHINESE", "五四青年节", "Youth Day", "🔥", 0xFFE53935L, 0xFFFFD54FL,
            FestivalPropKind.BUNTING_STAGE, FestivalSkyKind.CONFETTI,
            "青年节快乐！愿你心中有火、眼里有光、脚下有风", "Happy Youth Day! Fire in heart, light in eyes.",
            "🔥 青春当燃", "🔥 Youth Day", "青春主题彩旗舞台搭起，红旗与金色星章闪耀。",
            "青春宣言、读书会、运动奔跑。", "Youth pledges, reading clubs and running.", solarRule(5, 4)),
        FestivalCatalogItem(TownTheme.TEACHERS_DAY, "CHINESE", "教师节", "Teachers' Day", "🌻", 0xFFFF8F00L, 0xFFFFECB3L,
            FestivalPropKind.BOOK_STALL, FestivalSkyKind.GOLD_SPARK,
            "教师节快乐！三尺讲台育桃李，致敬每一位引路人", "Happy Teachers' Day! Thank you to every mentor.",
            "🌻 师恩难忘", "🌻 Teachers", "讲台花束与向日葵花篮摆满广场，致敬师恩。",
            "献花谢师、贺卡留言、重温课堂。", "Flowers for teachers, cards and gratitude.", solarRule(9, 10)),
        FestivalCatalogItem(TownTheme.SAN_YUE_SAN, "CHINESE", "壮族三月三", "Zhuang March 3 Song Fest", "🎵", 0xFF00ACC1L, 0xFFFFD54FL,
            FestivalPropKind.MUSIC_STAGE, FestivalSkyKind.CONFETTI,
            "三月三歌圩快乐！山歌唱起来，绣球抛起来", "Happy Zhuang Song Festival! Sing and throw embroidered balls.",
            "🎵 壮族三月三", "🎵 Song Fest", "壮族歌圩开台，铜鼓彩衣舞台与五色糯米饭桌亮相。",
            "唱山歌、抛绣球、吃五色糯米饭。", "Antiphonal folk songs, embroidered balls and five-color rice.", lunarRule(3, 3, spanDays = 2)),
        FestivalCatalogItem(TownTheme.SISTERS_FEST, "CHINESE", "苗族姊妹节", "Miao Sisters Festival", "🦋", 0xFFD81B60L, 0xFFFDD835L,
            FestivalPropKind.FLOWER_ARCH, FestivalSkyKind.PETALS,
            "姊妹节快乐！银饰叮当、姊妹情深，友谊长存", "Happy Sisters Festival! Silver ornaments and lasting friendship.",
            "🦋 姊妹情深", "🦋 Sisters", "苗族银饰与刺绣花带拱门，彩蝶纷飞，姊妹共聚。",
            "盛装对歌、共食姊妹饭、刺绣传情。", "Silver dress, antiphonal singing and sister rice.", lunarRule(3, 15, spanDays = 2)),
        FestivalCatalogItem(TownTheme.WATER_SPLASH, "CHINESE", "傣族泼水节", "Water-Splashing Festival", "💦", 0xFF039BE5L, 0xFF4DB6ACL,
            FestivalPropKind.WATER_DRUM, FestivalSkyKind.BUBBLES,
            "泼水节快乐！水花吉祥，泼走烦恼泼来好运", "Happy Water-Splashing Festival! Wash away worries with joy.",
            "💦 泼水狂欢", "💦 Water Fun", "水花鼓台与洒水铜盆就位，广场溅起清凉水花粒子。",
            "互相泼水祝福、孔雀舞、放高升。", "Water blessings, peacock dance and joy.", solarSpanRule(4, 13, 15)),
        FestivalCatalogItem(TownTheme.TORCH_FEST, "CHINESE", "彝族火把节", "Torch Festival", "🔥", 0xFFE65100L, 0xFFFFB300L,
            FestivalPropKind.MAPLE_BONFIRE, FestivalSkyKind.GOLD_SPARK,
            "火把节快乐！熊熊火把照亮丰收，驱散阴霾", "Happy Torch Festival! Bonfires light the harvest night.",
            "🔥 火把狂欢", "🔥 Torches", "广场燃起熊熊篝火火盆，红橙火星飞舞，热烈欢腾。",
            "点火把、跳达体舞、庆丰收。", "Lighting torches, circle dances and harvest feasts.", lunarRule(6, 24, spanDays = 2)),
        FestivalCatalogItem(TownTheme.NAADAM, "CHINESE", "那达慕大会", "Naadam Festival", "🐎", 0xFF1565C0L, 0xFFFFC107L,
            FestivalPropKind.HORSE_STATUE, FestivalSkyKind.CONFETTI,
            "那达慕快乐！草原雄风，愿你勇敢驰骋、一往无前", "Happy Naadam! Gallop boldly across the grassland.",
            "🐎 草原那达慕", "🐎 Naadam", "那达慕迎宾牌坊与蒙古包毡帐小景，骏马雕塑威武挺立（公历参考时段）。",
            "赛马、摔跤、射箭（日期以草原各地区公告为准）。", "Horse racing, wrestling, archery (local dates vary).", solarSpanRule(7, 15, 18)),
    )

    private val worldNew = listOf(
        FestivalCatalogItem(TownTheme.ADULT_DAY, "WORLD", "成人节", "Coming of Age Day", "🎓", 0xFF3949ABL, 0xFFF48FB1L,
            FestivalPropKind.BUNTING_STAGE, FestivalSkyKind.CONFETTI,
            "成人节快乐！新的一岁肩上有担当、眼里有星辰", "Happy Coming of Age Day! Responsibility and dreams.",
            "🎓 成人之礼", "🎓 Coming of Age", "成人礼绶带与纪念旗帜拱台，见证成长时刻（日本 1 月第 2 个周一）。",
            "成人式典礼、穿上传统礼服纪念成长。", "Seijin-shiki ceremonies celebrating adulthood.", { y -> val d = nth(y, 1, DayOfWeek.MONDAY, 2); listOf(d to d) }),
        FestivalCatalogItem(TownTheme.WOMENS_DAY, "WORLD", "国际妇女节", "International Women's Day", "💜", 0xFF8E24AAL, 0xFFF48FB1L,
            FestivalPropKind.FLOWER_ARCH, FestivalSkyKind.PETALS,
            "妇女节快乐！愿你自由生长、自在发光、自成光芒", "Happy International Women's Day! Bloom freely and shine.",
            "💜 自在闪光", "💜 Women's Day", "紫金色主题花墙与巾帼花束绽放，温柔而坚定。",
            "致敬女性力量、鲜花与心意表达。", "Celebrating women's achievements with flowers and appreciation.", solarRule(3, 8)),
        FestivalCatalogItem(TownTheme.WHITE_VALENTINE, "WORLD", "白色情人节", "White Day", "🤍", 0xFFB0BEC5L, 0xFFECEFF1L,
            FestivalPropKind.HEART_BALLOON, FestivalSkyKind.HEARTS,
            "白色情人节快乐！甜甜的回礼，温柔的回应", "Happy White Day! Sweet returns and gentle replies.",
            "🤍 纯白心意", "🤍 White Day", "白色棉花糖气球与白色回礼礼盒亭，纯白浪漫。",
            "回赠曲奇棉花糖、表达感谢与心意。", "Returning cookies, marshmallows and gratitude.", solarRule(3, 14)),
        FestivalCatalogItem(TownTheme.ST_PATRICK, "WORLD", "圣帕特里克节", "St. Patrick's Day", "☘️", 0xFF2E7D32L, 0xFFFFD54FL,
            FestivalPropKind.BUNTING_STAGE, FestivalSkyKind.GOLD_SPARK,
            "圣帕特里克节快乐！四叶草的好运统统带给你", "Happy St. Patrick's Day! Luck of the four-leaf clover to you.",
            "☘️ 幸运草绿", "☘️ Shamrock", "翠绿三叶草与彩虹金币小景，帽子装饰一片绿意。",
            "穿戴绿色、三叶草游行与爱尔兰音乐。", "Wearing green, shamrocks and Irish music.", solarRule(3, 17)),
        FestivalCatalogItem(TownTheme.CARNIVAL, "WORLD", "巴西狂欢节", "Carnival", "🎭", 0xFFD50000L, 0xFFFFEA00L,
            FestivalPropKind.MASK_PARADE, FestivalSkyKind.CONFETTI,
            "狂欢节快乐！桑巴热浪，把烦恼抛在彩带雨中", "Happy Carnival! Samba rhythms and confetti rain.",
            "🎭 桑巴狂欢", "🎭 Carnival", "狂欢节羽毛面具彩车与彩羽舞台登场，彩带漫天（复活节前 47 天）。",
            "桑巴舞、彩车游行、面具狂欢。", "Samba parades, feathered floats and masks.", { y -> val ea = TownFestival.easterDate(y); listOf(ea.minusDays(49) to ea.minusDays(47)) }),
        FestivalCatalogItem(TownTheme.SAKURA, "WORLD", "樱花花见季", "Sakura Blossom Viewing", "🌸", 0xFFF48FB1L, 0xFFFCE4ECL,
            FestivalPropKind.FLOWER_ARCH, FestivalSkyKind.PETALS,
            "樱花季快乐！花期虽短，愿你不错过每一场美好", "Enjoy the sakura! Don't miss every beautiful moment.",
            "🌸 春日花见", "🌸 Sakura", "粉白樱花大道与花见野餐垫、便当盒铺开，粉瓣飘雪。",
            "赏花野餐、樱花便当、春日摄影。", "Hanami picnics, sakura bento and spring photos.", { y -> listOf(LocalDate.of(y, 3, 27) to LocalDate.of(y, 4, 2)) }),
        FestivalCatalogItem(TownTheme.EARTH_DAY, "WORLD", "世界地球日", "Earth Day", "🌍", 0xFF00897BL, 0xFF66BB6AL,
            FestivalPropKind.PLANT_TREE, FestivalSkyKind.BUBBLES,
            "世界地球日：爱护这颗蓝色星球，也爱护身边的绿意", "Happy Earth Day! Care for our blue planet.",
            "🌍 守护地球", "🌍 Earth Day", "蓝色地球雕塑与绿植环绕花坛，倡导低碳环保。",
            "低碳出行、垃圾分类、节约水电。", "Low-carbon travel, recycling and saving energy.", solarRule(4, 22)),
        FestivalCatalogItem(TownTheme.WORLD_BOOK_DAY, "WORLD", "世界读书日", "World Book Day", "📖", 0xFF5D4037L, 0xFFFFD54FL,
            FestivalPropKind.BOOK_STALL, FestivalSkyKind.STARS,
            "世界读书日快乐！愿书籍带你去更远的地方", "Happy World Book Day! May books take you further.",
            "📖 悦读时光", "📖 Book Day", "流动书摊与翻页雕塑立起，书页如白鸽飞舞。",
            "读书一小时、交换书单、捐书分享。", "Read for an hour, share booklists and donate books.", solarRule(4, 23)),
        FestivalCatalogItem(TownTheme.NURSES_DAY, "WORLD", "国际护士节", "International Nurses Day", "🩺", 0xFFEC407AL, 0xFFE0F7FAL,
            FestivalPropKind.GIFT_STALL, FestivalSkyKind.STARS,
            "国际护士节致敬白衣天使：辛苦了，愿你平安顺遂", "Happy Nurses Day! Salute to every dedicated nurse.",
            "🩺 致敬天使", "🩺 Nurses Day", "粉白爱心护理站小景与红十字花篮，温暖致敬。",
            "致敬护理工作者、健康科普。", "Honoring nurses and promoting health care.", solarRule(5, 12)),
        FestivalCatalogItem(TownTheme.CAT_DAY, "WORLD", "国际猫咪日", "International Cat Day", "🐱", 0xFFF57C00L, 0xFFFFF3E0L,
            FestivalPropKind.CAT_HOUSE, FestivalSkyKind.GOLD_SPARK,
            "国际猫咪日！愿你和猫咪一样慵懒自在、可爱无敌", "Happy International Cat Day! Stay cozy and curious.",
            "🐱 喵星日", "🐱 Cat Day", "三层猫爬架与毛线球乐园搬上广场，几只小猫追逐打闹。",
            "陪猫玩耍、给流浪猫添粮、云吸猫。", "Playing with cats, feeding strays and cute moments.", solarRule(8, 8)),
        FestivalCatalogItem(TownTheme.OBON, "WORLD", "盂兰盆灯节", "Obon Lantern Festival", "🏮", 0xFF303F9FL, 0xFFFFB300L,
            FestivalPropKind.SKY_LANTERN_RACK, FestivalSkyKind.LANTERN_FLOAT,
            "灯节安好：一盏灯照亮归途，心有所念皆有回应", "Lanterns light the way home and warm remembrance.",
            "🏮 灯笼流照", "🏮 Obon", "蓝紫暮色下高挂日式提灯串，荷花盆灯点亮广场。",
            "挂提灯、盆踊舞、追思先人。", "Paper lanterns, Bon Odori dance and remembrance.", solarSpanRule(8, 13, 15)),
        FestivalCatalogItem(TownTheme.ICE_CREAM_DAY, "WORLD", "国际冰淇淋日", "Ice Cream Day", "🍦", 0xFFFF7043L, 0xFF4DD0E1L,
            FestivalPropKind.ICE_CREAM_TRUCK, FestivalSkyKind.BALLOONS,
            "冰淇淋日快乐！今天允许自己甜一点、凉一点", "Happy Ice Cream Day! Treat yourself to something sweet.",
            "🍦 甜蜜暴击", "🍦 Ice Cream", "粉蓝冰淇淋车与巨型甜筒模型开进广场，彩色糖针撒落。",
            "吃一支冰淇淋、DIY 圣代、分享甜筒。", "Enjoying ice cream, sundaes and sharing scoops.", { y -> val d = nth(y, 7, DayOfWeek.SUNDAY, 3); listOf(d to d) }),
        FestivalCatalogItem(TownTheme.BEER_FEST, "WORLD", "啤酒节季", "Oktoberfest Season", "🥨", 0xFFFBC02DL, 0xFF795548L,
            FestivalPropKind.BEER_GARDEN, FestivalSkyKind.GOLD_SPARK,
            "啤酒节季快乐！举杯庆祝丰收与相聚（适量小酌哦）", "Happy Oktoberfest season! Toast to harvest and togetherness.",
            "🥨 金秋举杯", "🥨 Prost!", "蓝白格纹帐篷条纹与木酒桶长桌摆开，椒盐卷饼飘香（日期以慕尼黑官方公布为准）。",
            "传统巴伐利亚音乐、椒盐卷饼、丰收举杯。", "Bavarian music, pretzels and harvest toasts.", { y -> val s = nth(y, 9, DayOfWeek.SATURDAY, 3); listOf(s to s.plusDays(6)) }),
        FestivalCatalogItem(TownTheme.DAY_OF_DEAD, "WORLD", "墨西哥亡灵节", "Day of the Dead", "💀", 0xFFFF6F00L, 0xFFAB47BCL,
            FestivalPropKind.EGG_NEST, FestivalSkyKind.PETALS,
            "亡灵节：用万寿菊与烛光纪念爱过的生命，温暖不悲伤", "Warm remembrance with marigolds and candlelight.",
            "💐 万寿菊夜", "💐 Marigold", "金橙万寿菊花桥与彩绘糖骷髅供台，紫色剪纸旗高挂。",
            "万寿菊铺桥、烛光守夜、亡灵面包。", "Marigold paths, candlelit altars and sweet bread.", solarSpanRule(11, 1, 2)),
    )

    // 22 个未在主节日表中的节气（清明=QINGMING、冬至=WINTER_SOLSTICE 已有专属主题，不重复建枚举）
    private val termDefs: List<QuadrupleData> = listOf(
        QuadrupleData(TownTheme.LICHUN, 0, "立春", "Start of Spring", "🌱", 0xFF66BB6AL, 0xFFFDD835L, FestivalPropKind.SEEDLING_POT, FestivalSkyKind.PETALS, "春回大地、万物复苏，愿你一年之计开好头"),
        QuadrupleData(TownTheme.YUSHUI, 1, "雨水", "Rain Water", "💧", 0xFF29B6F6L, 0xFFB3E5FCL, FestivalPropKind.RAIN_UMBRELLA, FestivalSkyKind.RAIN_DROP, "好雨知时节、当春乃发生，润物细无声"),
        QuadrupleData(TownTheme.JINGZHE, 2, "惊蛰", "Awakening of Insects", "🐞", 0xFF43A047L, 0xFFFFD54FL, FestivalPropKind.SUNFLOWER_FIELD, FestivalSkyKind.FIREFLIES, "春雷响、万物长，叫醒沉睡的活力"),
        QuadrupleData(TownTheme.CHUNFEN, 3, "春分", "Spring Equinox", "🥚", 0xFFEC407AL, 0xFFFFD54FL, FestivalPropKind.EGG_NEST, FestivalSkyKind.PETALS, "昼夜均分春色浓，立个鸡蛋迎好运"),
        QuadrupleData(TownTheme.GUAYU, 5, "谷雨", "Grain Rain", "🌾", 0xFF26A69AL, 0xFFC5E1A5L, FestivalPropKind.RICE_SHOOT, FestivalSkyKind.RAIN_DROP, "雨生百谷，春天的最后一个节气，抓紧播种"),
        QuadrupleData(TownTheme.LIXIA, 6, "立夏", "Start of Summer", "🍉", 0xFFE53935L, 0xFF66BB6AL, FestivalPropKind.FOOD_FEAST, FestivalSkyKind.BUBBLES, "立夏尝新、斗蛋迎夏，西瓜和冰淇淋的季节到啦"),
        QuadrupleData(TownTheme.XIAOMAN, 7, "小满", "Grain Buds", "🌾", 0xFF9CCC65L, 0xFFFFF176L, FestivalPropKind.RICE_SHOOT, FestivalSkyKind.GOLD_SPARK, "小满未满，恰是最好；愿你小得盈满、知足常乐"),
        QuadrupleData(TownTheme.MANGZHONG, 8, "芒种", "Grain in Ear", "🌱", 0xFF7CB342L, 0xFFFFEE58L, FestivalPropKind.RICE_SHOOT, FestivalSkyKind.GOLD_SPARK, "芒种忙种，一分耕耘一分收获，忙而不茫"),
        QuadrupleData(TownTheme.XIAZHI, 9, "夏至", "Summer Solstice", "☀️", 0xFFFFA726L, 0xFFFF5252L, FestivalPropKind.SUNFLOWER_FIELD, FestivalSkyKind.GOLD_SPARK, "夏至昼最长，树荫最浓，吃碗夏至面消暑纳凉"),
        QuadrupleData(TownTheme.XIAOSHU, 10, "小暑", "Minor Heat", "🪭", 0xFFFF7043L, 0xFF4DB6ACL, FestivalPropKind.RAIN_UMBRELLA, FestivalSkyKind.BUBBLES, "小暑至、温风来，摇扇吃冰西瓜，心静自然凉"),
        QuadrupleData(TownTheme.DASHU, 11, "大暑", "Major Heat", "🍧", 0xFFF4511EL, 0xFFFFD54FL, FestivalPropKind.FOOD_FEAST, FestivalSkyKind.BUBBLES, "大暑酷热，注意防暑降温，一碗绿豆汤最解暑"),
        QuadrupleData(TownTheme.LIQIU, 12, "立秋", "Start of Autumn", "🍂", 0xFFD84315L, 0xFFFFB74DL, FestivalPropKind.MAPLE_BONFIRE, FestivalSkyKind.LEAVES, "一叶知秋，立秋贴秋膘，暑去凉来好个秋"),
        QuadrupleData(TownTheme.CHUSHU, 13, "处暑", "End of Heat", "🍃", 0xFF7E57C2L, 0xFFA5D6A7L, FestivalPropKind.BAMBOO_GROVE, FestivalSkyKind.LEAVES, "处暑出暑，暑气渐止，清风徐来天地澄明"),
        QuadrupleData(TownTheme.BAILU, 14, "白露", "White Dew", "💎", 0xFF26C6DAL, 0xFFE0F7FAL, FestivalPropKind.OSMANTHUS_POT, FestivalSkyKind.FIREFLIES, "蒹葭苍苍，白露为霜，早晚微凉记得添衣"),
        QuadrupleData(TownTheme.QIUFEN, 15, "秋分", "Autumn Equinox", "🌰", 0xFFBF360CL, 0xFFFFB74DL, FestivalPropKind.FARM_HARVEST, FestivalSkyKind.LEAVES, "秋分平昼夜，丰收正当时，蟹肥菊黄好时节"),
        QuadrupleData(TownTheme.HANLU, 16, "寒露", "Cold Dew", "🌼", 0xFF455A64L, 0xFFFFCA28L, FestivalPropKind.CHRYSANTHEMUM_BED, FestivalSkyKind.LEAVES, "寒露凝珠，菊有黄华，登高赏菊喝杯菊花茶"),
        QuadrupleData(TownTheme.SHUANGJIANG, 17, "霜降", "Frost's Descent", "🍁", 0xFFC62828L, 0xFFFF7043L, FestivalPropKind.MAPLE_BONFIRE, FestivalSkyKind.LEAVES, "霜叶红于二月花，秋天最后一个节气，柿柿如意"),
        QuadrupleData(TownTheme.LIDONG, 18, "立冬", "Start of Winter", "🥟", 0xFF3949ABL, 0xFFB0BEC5L, FestivalPropKind.FOOD_FEAST, FestivalSkyKind.SNOW, "立冬补冬、饺子热腾，万物收藏准备过冬啦"),
        QuadrupleData(TownTheme.XIAOXUE, 19, "小雪", "Minor Snow", "❄️", 0xFF64B5F6L, 0xFFECEFF1L, FestivalPropKind.SNOW_MAN, FestivalSkyKind.SNOW, "小雪初飘，腌肉晒鱼干，围炉煮茶暖意生"),
        QuadrupleData(TownTheme.DAXUE, 20, "大雪", "Major Snow", "☃️", 0xFF5C6BCL, 0xFFFFFFFFL, FestivalPropKind.SNOW_MAN, FestivalSkyKind.SNOW, "大雪纷飞兆丰年，银装素裹、瑞雪迎春"),
        QuadrupleData(TownTheme.XIAOHAN, 22, "小寒", "Minor Cold", "🧣", 0xFF1E88E5L, 0xFFB3E5FCL, FestivalPropKind.SNOW_MAN, FestivalSkyKind.SNOW, "小寒大寒冻成一团，裹紧围巾喝碗热鸡汤"),
        QuadrupleData(TownTheme.DAHAN, 23, "大寒", "Major Cold", "🧤", 0xFF1565C0L, 0xFFB3E5FCL, FestivalPropKind.LANTERN_FAIR, FestivalSkyKind.SNOW, "大寒过后又是一年，岁末大寒至、静候春归来"),
    )

    private data class QuadrupleData(
        val theme: TownTheme, val termIndex: Int, val zh: String, val en: String, val glyph: String,
        val c1: Long, val c2: Long, val prop: FestivalPropKind, val sky: FestivalSkyKind, val bless: String
    )

    private val solarTermItems: List<FestivalCatalogItem> = termDefs.map { td ->
        FestivalCatalogItem(
            td.theme, "SOLAR_TERM", td.zh, td.en, td.glyph, td.c1, td.c2, td.prop, td.sky,
            "${td.zh}快乐！${td.bless}", "${td.en} solar term — ${td.bless}",
            "${td.glyph} ${td.zh}", "${td.glyph} ${td.en}", "二十四节气「${td.zh}」物候小景：广场立起 ${td.zh} 主题物候模型与展牌。",
            td.bless, td.bless
        ) { y ->
            val s = SolarTerms.dateOfIndex(y, td.termIndex)
            listOf(s to s.plusDays(1))
        }
    }

    val CHINESE_NEW: List<TownTheme> = cnNew.map { it.theme }
    val WORLD_NEW: List<TownTheme> = worldNew.map { it.theme }
    val SOLAR_TERM_THEMES: List<TownTheme> = solarTermItems.map { it.theme }

    val ITEMS: List<FestivalCatalogItem> = cnNew + worldNew + solarTermItems
    private val BY_THEME: Map<TownTheme, FestivalCatalogItem> = ITEMS.associateBy { it.theme }

    fun item(theme: TownTheme): FestivalCatalogItem? = BY_THEME[theme]

    fun rangesForYear(year: Int): List<FestivalInfo> {
        val out = ArrayList<FestivalInfo>(60)
        for (it in ITEMS) {
            val spans = runCatching { it.makeRanges(year) }.getOrDefault(emptyList())
            for ((s, e) in spans) {
                val dText = if (s == e) "${s.monthValue}月${s.dayOfMonth}日" else "${s.monthValue}月${s.dayOfMonth}日–${if (e.year != s.year) "${e.year}年" else ""}${e.monthValue}月${e.dayOfMonth}日"
                out.add(FestivalInfo(it.theme, it.zh, it.en, dText, it.actZh, it.actEn, s, e))
            }
        }
        return out
    }
}
