package com.zhaoxi.app.town

import kotlin.random.Random

/**
 * 抛掷圣杯（掷筊 / 圣筊）纯逻辑引擎——中国传统民俗问卜，两片月牙形木筊杯。
 *
 * 民俗规则：
 * - 平面为阳（字面/平面朝上），凸面为阴（隆起背面朝上）；
 * - 一阴一阳（一正一反）= 「圣杯」（圣筊）；
 * - 两面皆阳（两平面朝上）= 「笑杯」（笑筊）；
 * - 两面皆阴（两凸面朝上）= 「阴杯」。
 * 两片独立各 50% 概率：圣杯 50%，笑杯 25%，阴杯 25%。
 *
 * v2.21.0：保留原单次 cast/judge 兼容接口，新增「三掷成签」纯函数 buildDivination（10 种三掷组合固定签局 + 分主题行动解签）。
 * 定位为传统民俗趣味参考与行动建议，不宣扬迷信断言。
 */
object JiaoCupEngine {

    const val COOLDOWN_MS = 15_000L
    const val BONUS_PER_SHENG = 3
    const val DAILY_BONUS_CAP = 9

    enum class JiaoOutcome(val code: String, val zh: String, val badge: String, val advice: String) {
        SHENG("sheng", "圣杯", "一阴一阳 · 顺遂之象", "请示的事方向对路，先把眼前第一步落地推进。"),
        XIAO("xiao", "笑杯", "双阳面 · 一笑斟酌", "信息还不够充分，把事情再拆小一点、换个角度问。"),
        YIN("yin", "阴杯", "双阴面 · 稍安勿躁", "时机未稳，先停下来核对条件，准备好再出发。")
    }

    data class CastResult(
        val accepted: Boolean,
        val reason: String,
        val outcome: JiaoOutcome?,
        val faceA: Boolean,
        val faceB: Boolean,
        val coinBonus: Int,
        val dailyBonusAfter: Int,
        val remainingCooldownMs: Long
    )

    fun judge(flatUpA: Boolean, flatUpB: Boolean): JiaoOutcome = when {
        flatUpA != flatUpB -> JiaoOutcome.SHENG
        flatUpA && flatUpB -> JiaoOutcome.XIAO
        else -> JiaoOutcome.YIN
    }

    fun cooldownLeft(lastCastMs: Long, nowMs: Long): Long =
        (COOLDOWN_MS - (nowMs - lastCastMs)).coerceAtLeast(0L)

    fun cast(
        nowMs: Long,
        lastCastMs: Long,
        todayBonusEarned: Int,
        random: Random = Random.Default
    ): Pair<CastResult, Long> {
        val left = cooldownLeft(lastCastMs, nowMs)
        if (left > 0L) {
            return Pair(CastResult(false, "cooldown", null, true, true, 0, todayBonusEarned, left), lastCastMs)
        }
        val a = random.nextBoolean()
        val b = random.nextBoolean()
        val outcome = judge(a, b)
        val bonus = if (outcome == JiaoOutcome.SHENG && todayBonusEarned < DAILY_BONUS_CAP) BONUS_PER_SHENG else 0
        val after = (todayBonusEarned + bonus).coerceAtMost(DAILY_BONUS_CAP)
        return Pair(CastResult(true, "ok", outcome, a, b, bonus, after, COOLDOWN_MS), nowMs)
    }

    // ---------------- v2.21.0 三掷成签与清婆婆解签 ----------------

    enum class QuestionTopic(val code: String, val zh: String) {
        STUDY("study", "学业考试"),
        CAREER("career", "工作事业"),
        TRAVEL("travel", "出行行程"),
        LIFE("life", "生活心绪")
    }

    data class DivinationCard(
        val lotNo: Int,
        val level: String,
        val title: String,
        val poem: String,
        val grannyLine: String,
        val actionTip: String,
        val shengCount: Int,
        val comboLabel: String
    )

    data class DivinationInput(val topic: QuestionTopic, val question: String, val rounds: List<JiaoOutcome>) {
        val isComplete: Boolean get() = rounds.size >= 3
    }

    private fun canonKey(rounds: List<JiaoOutcome>): String {
        val names = rounds.take(3).map {
            when (it) { JiaoOutcome.SHENG -> "S"; JiaoOutcome.XIAO -> "X"; JiaoOutcome.YIN -> "Y" }
        }.sorted()
        return names.joinToString("")
    }

    /** 三掷一次奖励：至少 2 个圣杯给 +3 福缘工分（受每日上限约束），由调用方传入今日已领额。 */
    fun roundCoinReward(rounds: List<JiaoOutcome>, todayBonusEarned: Int): Int {
        if (rounds.size < 3) return 0
        val sheng = rounds.take(3).count { it == JiaoOutcome.SHENG }
        val raw = if (sheng >= 2) 3 else if (sheng == 1) 1 else 0
        return raw.coerceAtMost((DAILY_BONUS_CAP - todayBonusEarned).coerceAtLeast(0))
    }

    fun grannyGreeting(topic: QuestionTopic): String = when (topic) {
        QuestionTopic.STUDY -> "我是清婆婆。念书不怕慢，怕心浮。默念你关心的考试或课业，咱们三掷成签看看路子。"
        QuestionTopic.CAREER -> "清婆婆在这儿。活儿再多也得分个先后，把手头最难啃的那块想清楚再掷。"
        QuestionTopic.TRAVEL -> "出门在外，时辰和行李最要紧。想好是哪段行程，三掷看看宜急还是宜稳。"
        QuestionTopic.LIFE -> "日子里的烦心事别憋着。默念一件事就好，婆婆陪你把思路理顺。"
    }

    fun buildDivination(topic: QuestionTopic, question: String, rounds: List<JiaoOutcome>): DivinationCard {
        require(rounds.size >= 3) { "三掷齐后才成签" }
        val three = rounds.take(3)
        val sheng = three.count { it == JiaoOutcome.SHENG }
        val comboLabel = three.joinToString(" → ") { it.zh }
        val (lotNo, level, title, poem) = when (canonKey(three)) {
            "SSS" -> LotSpec(1, "上上签", "三星拱照", "三阳开泰启新程，一鼓作气事竟成")
            "SSX" -> LotSpec(2, "上吉签", "顺风满帆", "风正帆悬宜早发，乘胜落子莫迟疑")
            "SSY" -> LotSpec(3, "上吉签", "稳中求进", "七分笃定三分慎，稳扎根基步步深")
            "SXX" -> LotSpec(4, "中吉签", "先明后行", "先问来路与去处，心有定盘再开弓")
            "SXY" -> LotSpec(5, "中平签", "阴阳相济", "有顺有缓寻常道，张弛有度自从容")
            "SYY" -> LotSpec(6, "守心签", "蓄势待时", "小往大来须守正，厚积方能薄发时")
            "XXX" -> LotSpec(7, "斟酌签", "一笑三叠", "三笑非关运气浅，是把心事看分明")
            "XXY" -> LotSpec(8, "斟酌签", "澄清再进", "雾里看花须拂去，删繁就简见真章")
            "XYY" -> LotSpec(9, "守心签", "养精蓄锐", "火候未到莫强揭，静水深流自有时")
            else -> LotSpec(10, "沉淀签", "归零重整", "三息归心尘念去，重整行装再出发")
        }

        val tip = when (topic) {
            QuestionTopic.STUDY -> when {
                sheng >= 2 -> "接下来 25 分钟别贪多：挑你最容易错的那 3 道题独立重做一遍，做完立刻对答案总结卡点。"
                sheng == 1 -> "先花 5 分钟把复习范围列成清单，删掉今天来不及做的部分，只留 2 个核心章节开始第一轮。"
                else -> "今天先别追求刷题量：把课本目录或错题本翻 10 分钟，找出最生疏的一小节，弄懂它的一个例题就算赢。"
            }
            QuestionTopic.CAREER -> when {
                sheng >= 2 -> "方向清晰度不错：把最关键的那项产出压缩到一版可交付草稿，先发给同事或导师对齐方向。"
                sheng == 1 -> "把任务拆成「今天要交的」「本周要交的」两列，先做交期最近那一项的第一个 30 分钟小步骤。"
                else -> "动手前先用 5 句话写清需求边界（要什么、不要什么、什么时候交），信息补齐了效率自然上来。"
            }
            QuestionTopic.TRAVEL -> when {
                sheng >= 2 -> "行程条件顺：现在就把车票/航班时间、进站或登机口预留时间核对一遍，行李按清单一次装好。"
                sheng == 1 -> "大方向可行但别卡太紧：提前 15–20 分钟出门，给安检、换乘或堵车留出缓冲段。"
                else -> "别急着卡点出发：先检查证件、车次日期与天气路况，必要时把行程往后挪半小时换从容。"
            }
            QuestionTopic.LIFE -> when {
                sheng >= 2 -> "心气顺的时候最适合处理拖了很久的小事：现在就挑一件 5 分钟内能办完的先清掉。"
                sheng == 1 -> "给情绪留个出口：出门走 10 分钟或写下三行字把在意的事说清楚，再决定要不要行动。"
                else -> "先照顾身体的基本节奏：喝一杯温水、早点洗漱放下屏幕，睡饱了明天再处理那件难事。"
            }
        }

        val q = question.trim().take(24).ifBlank { topic.zh }
        val granny = when (level) {
            "上上签" -> "哟，${three.joinToString("、")}，三圣齐了！问「$q」是有心也有运，别辜负这股劲儿，趁手热赶紧干。"
            "上吉签" -> "婆婆给你看着呢：问「$q」底子是好的，但好签不替人走路，第一步今天就得迈出去。"
            "中吉签" -> "「$q」这事啊，别急。先把方向再确认一遍，心里那杆秤稳了，后面就顺了。"
            "中平签" -> "一阴一阳一相伴，有顺有缓才是过日子。问「$q」，按计划走，别被一时情绪带偏。"
            else -> "「$q」先缓缓不丢人。把节奏放小一点，睡好吃好，等心气顺了再使大力气。"
        }

        return DivinationCard(lotNo, level, title, poem, granny, tip, sheng, comboLabel)
    }

    private data class LotSpec(val lotNo: Int, val level: String, val title: String, val poem: String)
}
