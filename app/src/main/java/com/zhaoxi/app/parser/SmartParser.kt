package com.zhaoxi.app.parser

import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.TaskType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/**
 * 朝夕 · 中文任务拆解逻辑门
 *
 * 管线：数字归一 → 分句/并句 → 时间门（Date Gate）→ 时限门（Deadline Gate）
 *      → 类型门（Type Gate）→ 对象门（Object Gate）→ 标题清洗 → 置信度。
 * 所有规则均为可解释的确定性规则，不依赖网络与大模型。
 */
object SmartParser {

    private const val CN_NUM = "零〇一二两三四五六七八九十百"
    private const val HAN = "[\\u4e00-\\u9fa5A-Za-z0-9·]"

    data class TypeResult(val type: TaskType, val hits: List<String>, val reason: String)

    // ------------------------------------------------------------------ 口语化预处理（v2.7.4）
    // 规则：去纯指令；日期区间 + 每天 → 每天一条；「11月底的一个星期之内」→ 日期 + 持续7天；
    //       跨句补时间（「…看电影大概。8点~9点」）；纯时间碎片挂在下一件事前面。
    private val CMD_ONLY_RE = Regex("(?:请|麻烦)?(?:你)?(?:帮我|帮忙)?(?:记一下|记一记|记下来|记住|记着|记录一下|备忘一下|备忘|存一下|提醒我一下|提醒一下)(?=[，,。；;！!？?\\s]|$)")
    private val DISC_LEAD_RE = Regex("^(?:并且|而且|并|同时|所以|不过|但是|可是|对了|然后呢?|接着|随后|另外|那么|嗯|呃|啊|那个|就是|唉|哦)[，,、\\s]*")

    private fun stripDiscourse(x0: String): String {
        var x = x0.trimStart('，', ',', '、', '；', ';', '：', ':', ' ')
        var guard = 0
        while (guard++ < 4) { val n = x.replace(DISC_LEAD_RE, "").trimStart('，', ',', '、', '；', ';', '：', ':', ' '); if (n == x) break; x = n }
        return x.trim()
    }

    private data class DateRangeMatch(val start: LocalDate, val end: LocalDate, val days: Int, val phrase: String)

    private fun dateRangeMatch(text: String, today: LocalDate): DateRangeMatch? {
        val m = Regex("(?:在|从)?\\s*(?:(\\d{4})年)?\\s*(\\d{1,2})月(\\d{1,2})[日号]?\\s*(?:到|至|~|～|-|—|–)\\s*(?:(\\d{4})年)?\\s*(?:(\\d{1,2})月)?\\s*(\\d{1,2})[日号]").find(text) ?: return null
        val sm = m.groupValues[2].toIntOrNull() ?: return null; val sd = m.groupValues[3].toIntOrNull() ?: return null
        if (sm !in 1..12 || sd !in 1..31) return null
        var sy = m.groupValues[1].toIntOrNull() ?: today.year
        var start = safeDate(sy, sm, sd) ?: return null
        if (m.groupValues[1].isEmpty() && start.isBefore(today)) { sy += 1; start = safeDate(sy, sm, sd) ?: return null }
        var ey = m.groupValues[4].toIntOrNull() ?: start.year
        var em = m.groupValues[5].toIntOrNull() ?: start.monthValue
        val ed = m.groupValues[6].toIntOrNull() ?: return null
        if (m.groupValues[5].isEmpty() && ed < sd) em += 1
        if (em > 12) { em -= 12; ey += 1 }
        var end = safeDate(ey, em, ed) ?: return null
        if (m.groupValues[4].isEmpty() && end.isBefore(start)) { ey += 1; end = safeDate(ey, em, ed) ?: return null }
        val days = java.time.temporal.ChronoUnit.DAYS.between(start, end).toInt() + 1
        if (days < 1) return null
        return DateRangeMatch(start, end, days, m.value)
    }

    private fun ymdCn(d: LocalDate): String = "${d.year}年${d.monthValue}月${d.dayOfMonth}日"

    private fun expandDateRanges(sen: String, today: LocalDate): List<String> {
        val dr = dateRangeMatch(sen, today) ?: return listOf(sen)
        if (dr.days > 62) return listOf(sen.replace(dr.phrase, ymdCn(dr.start)))
        val recurring = Regex("每天|每日|天天").containsMatchIn(sen)
        var rest = sen.replace(dr.phrase, " ").replace(Regex("每天|每日|天天"), " ")
        rest = rest.replace(Regex("\\s+"), " ").trim().trim('，', ',', '、', '；', ';', '：', ':', ' ')
        if (recurring) return (0 until dr.days).map { "${ymdCn(dr.start.plusDays(it.toLong()))}，$rest" }
        return listOf("${ymdCn(dr.start)}，${rest}，持续${dr.days}天")
    }

    private fun isTimeOnlyExpression(sen: String, today: LocalDate, relShift: Int): Boolean {
        var r = stripDiscourse(sen)
        var touched = false
        var guard = 0
        while (guard++ < 8) { val dm = parseDate(r, today, relShift) ?: break; r = r.replaceFirst(dm.phrase, " "); touched = true }
        guard = 0
        while (guard++ < 4) { val d = parseDuration(r) ?: break; r = r.replaceFirst(d.second, " "); touched = true }
        guard = 0
        while (guard++ < 5) {
            val rg = parseTimeRange(r)
            if (rg != null) { r = r.replaceFirst(rg.phrase, " "); touched = true; continue }
            val tm = parseTime(r, TaskType.TASK, false)
            val ph = tm.phrase
            if (ph != null) { r = r.replaceFirst(ph, " "); touched = true; continue }
            break
        }
        if (!touched) return false
        r = r.replace(Regex("[，,、。；;：:！!？?\\s]+"), "")
        r = r.replace(Regex("(?:大概|大约|差不多|左右|前后|上下|应该|可能|好像|是|的|了|在|到|从|并且|而且|同时|所以|不过|但是|每次|每天|每日|天天|之内|以内|内|期间|吧|呢|啊|呀|共|一共|一个|个|持续)"), "")
        return r.isEmpty()
    }

    internal fun preprocessColloquial(normalized: String, today: LocalDate, relShift: Int): List<String> {
        var s = normalized.replace(Regex("((?:周|星期)[一二三四五六日天]|今天|明天|后天)\\s*晚(?!上)"), "$1晚上").replace(CMD_ONLY_RE, " ").replace(Regex("([，,。；;！!？?])[，,、\\s]+(?=[，,。；;！!？?])"), "$1")
        // 「<日期>的一个星期之内」→ 「<日期>持续7天」
        val winRe = Regex("(?:的)?(?:一|1)?个?(?:星期|礼拜|周)(?:之内|以内|内|期间)")
        s = winRe.replace(s) { m ->
            val before = s.substring(0, m.range.first)
            val prevCh = before.lastOrNull()
            if (prevCh != null && prevCh in "下这这本上个每") return@replace m.value
            val dm = parseDate(before, today, relShift) ?: return@replace m.value
            val tail = before.substring((dm.index + dm.phrase.length).coerceAtMost(before.length)).replace(Regex("[的\\s，,]"), "")
            if (tail.length > 2) m.value else "持续7天"
        }
        val sents = splitSentences(s).map { stripDiscourse(it) }.filter { it.isNotBlank() }
        val expanded = mutableListOf<String>()
        for (sen in sents) expanded.addAll(expandDateRanges(sen, today))
        val out = mutableListOf<String>()
        var prefix = ""
        for (sen in expanded) {
            val clean = sen.trim(); if (clean.isEmpty()) continue
            if (isTimeOnlyExpression(clean, today, relShift)) {
                val tail = parseTime(clean, TaskType.TASK, false)
                val prev = out.lastOrNull()
                if (prev != null && tail.clock && looksLikeTask(prev) && !parseTime(prev, TaskType.TASK, false).clock && parseTimeRange(prev) == null) {
                    out[out.size - 1] = "$prev，$clean"; continue
                }
                prefix = if (prefix.isEmpty()) clean else "$prefix，$clean"; continue
            }
            out.add(if (prefix.isEmpty()) clean else "$prefix，$clean"); prefix = ""
        }
        return out
    }

    // ------------------------------------------------------------------ 入口

    fun parse(input: String, today: LocalDate = LocalDate.now(), nowHour: Int = if (today == LocalDate.now()) LocalTime.now().hour else 12): List<TaskItem> {
        // v2.14：改用时间框架 NLP 引擎（大概时间+具体时间合框 + 内容与框架语义配对，不靠逗号切分、不粘放假/时间碎片）
        val parsed = TimeFrameNlp.parse(input, today, nowHour)
        return com.zhaoxi.app.data.ReminderClassifier.postProcess(parsed, input, today)
    }

    @Deprecated("Kept private for reference; use TimeFrameNlp via parse()")
    private fun legacyParse(input: String, today: LocalDate, nowHour: Int): List<TaskItem> {
        // 凌晨 0–4 点说「明天 / 后天 / 大后天」时，人还没睡，默认指的是新一天里的今天 / 明天 / 后天
        val relShift = if (nowHour in 0..3) -1 else 0
        val original = input.trim()
        if (original.isEmpty()) return emptyList()
        val denoised = stripSpeechFillers(original).replace(Regex("的话(?=[，,。；;！!？?\\s]|$)"), "")
        if (denoised.isBlank()) return emptyList()
        val normalized = normalizeNumbers(denoised)
        val sentences = preprocessColloquial(normalized, today, relShift)

        val segments = mutableListOf<Pair<Int, String>>()
        sentences.forEachIndexed { sentenceIndex, sentence ->
            val fragments = splitClauses(sentence)
            mergeFragments(fragments, today).forEach { segments.add(sentenceIndex to it) }
        }

        val result = mutableListOf<TaskItem>()
        // v2.9.1：口语转折「今天下午没什么事，但是…」——事件归属与时间都需要用户核对，压低置信度
        val contrastIdle = Regex("(?:没有什么事|没什么事|没啥事|没有什么安排|没什么安排|没啥安排|没事|没有事|没有安排|没安排)[^。；;！!？?]*(?:但是|不过|可是)").containsMatchIn(original)
        var contrastPenalized = false
        var inheritedDate: LocalDate? = null
        var currentSentence = -1
        // v2.6：同一时间节点的锚点钟点 —— 「记得提醒我带一下耳机」这类承接句沿用该节点的钟点
        var anchorTime: LocalTime? = null
        var serial = 0
        val now = System.currentTimeMillis()
        val rawFull = original

        for ((sentenceIndex, segment) in segments) {
            if (sentenceIndex != currentSentence) {
                currentSentence = sentenceIndex
                inheritedDate = null
                anchorTime = null
            }
            val dateMatch = parseDate(segment, today, relShift)
            if (dateMatch != null) {
                inheritedDate = dateMatch.date
                anchorTime = null
            }
            val inherited = dateMatch == null && inheritedDate != null
            val baseDate = dateMatch?.date ?: inheritedDate ?: today
            var task = buildTask(
                segment = segment,
                date = baseDate,
                datePhrase = dateMatch?.phrase,
                inherited = inherited,
                rawFull = rawFull,
                today = today,
                serial = serial++,
                createdAt = now + serial
            )
            if (task != null) {
                if (task.time == null && dateMatch == null && inherited && anchorTime != null && REMIND_RE.containsMatchIn(segment.trim())) {
                    task = task.copy(time = anchorTime!!.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")))
                }
                task.time?.let { anchorTime = runCatching { LocalTime.parse(it) }.getOrNull() }
                if (contrastIdle && !contrastPenalized) {
                    contrastPenalized = true
                    val lowered = minOf(task.confidence, 58)
                    val extra = "口语转折句：已按后一句归类事件与时间，请核对"
                    task = task.copy(
                        confidence = lowered,
                        note = if (task.note.isBlank()) extra else task.note + "；" + extra
                    )
                }
                result.add(task)
            }
        }
        return result
    }

    // ------------------------------------------------------ 语音语气词与分隔符

    /** 语音输入常见的口水词：句首/句中填充、无意义语气词。整条去掉后若为空则放弃。 */
    private val SPEECH_FILLER = listOf(
        "嗯", "呃", "额", "啊", "哦", "噢", "唉", "诶", "欸", "呀", "哈", "嘿", "哎",
        "那个啥", "那个什么", "那个", "这个那个", "就是说", "然后呢", "就是", "我说", "我想说", "对了",
        "你知道吧", "你懂的", "怎么说呢", "反正", "其实吧", "总之", "嗯嗯", "对对",
        "稍微", "稍微那个", "顺便说一下", "顺便说一句"
    )

    /**
     * 去掉语音语气词。只处理独立成词的填充，避免误伤实义字：
     * 「那个会议室」里的「那个」是指示代词，后面跟名词时保留。
     */
    fun stripSpeechFillers(input: String): String {
        var s = input
        // 「帮我记一下」「记下来」这类纯指令：只去掉指令本身，不影响事件内容
        s = s.replace(CMD_ONLY_RE, " ")
        s = s.replace(Regex("^(?:并且|而且|同时|所以|不过|但是|可是|那么)[，,、\\s]+"), "")
        // 叠字语气：嗯嗯 / 啊啊 / 呃呃
        s = s.replace(Regex("(嗯|呃|额|啊|哦|噢|唉|诶|哈|嘿|哎){2,}"), " ")
        // 句首语气词（后面紧跟标点或空白时一定是填充）
        s = s.replace(Regex("^(?:[嗯呃额啊哦噢唉诶欸呀哈嘿哎]+[，,、\\s]+)+"), "")
        // 「那个/这个」只有后面跟标点、或紧跟「就是/然后/嗯」时才是填充；
        // 后接名词（那个会议室）时是指示代词，必须保留。
        s = s.replace(Regex("(?:^|[，,、\\s])(?:那个|这个)(?=[，,、。；;！!？?\\s]|就是|然后|嗯|呃)"), " ")
        // 明确的填充短语（不含「那个/这个」，避免误伤）
        for (w in SPEECH_FILLER) {
            if (w.length >= 2 && w != "那个" && w != "这个那个") s = s.replace(w, " ")
        }
        // 句中孤立语气词：前后都是标点或空白
        s = s.replace(Regex("(?<=[，,、\\s])(?:嗯|呃|额|啊|哦|噢|唉|诶|欸|呀|哈)(?=[，,、。；;！!？?\\s])"), " ")
        // 只剩语气词和标点时清空
        val rest = s.replace(Regex("[\\s，,、。；;：:！!？?]+"), "")
        if (rest.isEmpty() || rest.all { it in "嗯呃额啊哦噢唉诶欸呀哈嘿哎的了呢吧嘛" }) {
            return ""
        }
        s = s.replace(Regex("\\s{2,}"), " ").trim()
        s = s.replace(Regex("^[，,、。；;：:\\s]+"), "").trim()
        return s
    }

    /** 句末分隔：句号、问号、叹号、分号、换行（中英文都算）。 */
    private fun splitSentences(text: String): List<String> =
        text.split(Regex("[。；;！!？?\\n\\r]+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

    /** 并列/顺承连接词，常见于口语转写：即使没有标点，也应当断开。 */
    private val CONJUNCTIONS = listOf("然后", "接着", "随后", "另外", "但是", "不过", "可是")

    /**
     * 子句分隔：逗号（中英文）、顿号、冒号、「然后」等连接词，以及「引号/括号外的空格」。
     * 引号与括号内部的逗号/空格不切分，避免把「《高等数学》，第三章」拆坏。
     */
    private fun splitClauses(sentence: String): List<String> {
        val out = mutableListOf<String>()
        val buf = StringBuilder()
        var depth = 0
        var i = 0
        fun flush() {
            val piece = buf.toString().trim().trim('，', ',', '、', '：', ':')
            if (piece.isNotBlank()) out.add(piece)
            buf.setLength(0)
        }
        while (i < sentence.length) {
            val c = sentence[i]
            when {
                c in "（(《【[「『“\"" -> { depth++; buf.append(c) }
                c in "）)》】]」』”\"" -> { if (depth > 0) depth--; buf.append(c) }
                depth > 0 -> buf.append(c)
                depth == 0 && CONJUNCTIONS.any { sentence.startsWith(it, i) } && buf.isNotBlank() -> {
                    // 「然后 / 接着 / 随后 / 另外」是天然的句读：即使没有逗号也能断开
                    val hit = CONJUNCTIONS.first { sentence.startsWith(it, i) }
                    flush()
                    i += hit.length
                    continue
                }
                c in "，,、：:" -> {
                    // 冒号出现在「数字:数字」里是时间（14:00），不能当子句分隔
                    val isClockColon = (c == ':' || c == '：') &&
                        buf.isNotEmpty() && buf.last().isDigit() &&
                        sentence.getOrNull(i + 1)?.isDigit() == true
                    if (isClockColon) buf.append(':') else flush()
                }
                c == ' ' || c == '\t' || c == '\u3000' -> {
                    // 连续空格视作一个分隔；单个空格只有在两侧都是汉字时才切
                    var j = i
                    while (j < sentence.length && (sentence[j] == ' ' || sentence[j] == '\t' || sentence[j] == '\u3000')) j++
                    val spaces = j - i
                    val prev = buf.lastOrNull()
                    val next = sentence.getOrNull(j)
                    if (spaces >= 2 || (prev != null && next != null && isHan(prev) && isHan(next) && buf.length >= 4)) flush()
                    else buf.append(' ')
                    i = j
                    continue
                }
                else -> buf.append(c)
            }
            i++
        }
        flush()
        return out
    }

    private fun isHan(c: Char): Boolean = c in '\u4e00'..'\u9fa5'


    // ------------------------------------------------------------ 中文数字归一

    fun normalizeNumbers(input: String): String {
        var s = input.replace('\u3000', ' ').replace('：', ':')
        val clockMinute = Regex("([$CN_NUM]+)点([$CN_NUM]+)分")
        s = clockMinute.replace(s) { m ->
            "${cnToInt(m.groupValues[1])}点${cnToInt(m.groupValues[2])}分"
        }
        val withGe = Regex("([$CN_NUM]+)个(小时|星期|礼拜|月)")
        s = withGe.replace(s) { m -> "${cnToInt(m.groupValues[1])}个${m.groupValues[2]}" }
        val unit = Regex("([$CN_NUM]+)(个月|分钟|小时|星期|礼拜|周|天|日|号|月|点|时|刻|年)")
        s = unit.replace(s) { m -> "${cnToInt(m.groupValues[1])}${m.groupValues[2]}" }
        return s
    }

    internal fun cnToInt(s: String): Int {
        var total = 0
        var current = 0
        for (ch in s) {
            when (ch) {
                '零', '〇' -> Unit
                '一' -> current = 1
                '二', '两' -> current = 2
                '三' -> current = 3
                '四' -> current = 4
                '五' -> current = 5
                '六' -> current = 6
                '七' -> current = 7
                '八' -> current = 8
                '九' -> current = 9
                '十' -> {
                    total += if (current == 0) 10 else current * 10
                    current = 0
                }
                '百' -> {
                    total += if (current == 0) 100 else current * 100
                    current = 0
                }
            }
        }
        return total + current
    }

    // ---------------------------------------------------------------- 分句并句

    /** 「明天放假」「后天休息」「明天没什么事」这类只是陈述，不是待办。 */
    private val STATE_WORDS = Regex("^(?:是|有|要|会|安排)?(?:放假|休息(?:[0-9一两几半]天|一下|吧)?|歇(?:[0-9一两几半]天|一下|吧)?|没课|没有课|不上课|不用上课|不补课|不上班|休假|开学|调休|公休|没有什么事|没什么事|没啥事|没事|没有事|没有什么安排|没什么安排|没啥安排|没有安排|没安排|空闲|空着|自由安排|先?不用管(?:了)?|先?别管(?:了)?|先?不管(?:了)?|忽略)(?:的|了|啦|呀|吧|呢|啊|哦|哈)*$")
    // v2.6 词性库：提醒引导词 / 口水词与量词（与网页 parser.js 的 REMIND_RE / FILLER_IN_TITLE 同源）
    private val REMIND_RE = Regex("^(?:记得|请记得|要记得|别忘|别忘了|不要忘了|提醒我|提醒一下|顺便|对了|然后再?|还要)")
    private val FILLER_IN_TITLE = Regex("的时候|时候|的话|然后|接着|随后|另外|还有|以及|同时|所以|不过|但是|可是|并且|而且|就是|那个|这个|一下(?![午晚])|有一?场|有一?个|有一?次|一场|一个|一次|一项|一件|一门|一堂|每天|每日|天天|大概|大约|差不多|记得|提醒我|别忘了?|不要忘了|要记得|顺便|对了")
    private val KAI_LEAD_RE = Regex("^开\\s*(?=[\\u4e00-\\u9fa5]{1,}(?:组会|会议|讲座|班会|例会|课|会)|(?:组会|会议|班会|例会))")
    // v2.9.1：相对 / 模糊日期表达 —— 需要提示用户核对
    private val VAGUE_DATE_RE = Regex("周末|月底|月末|月初|月中|上旬|中旬|下旬|月内|(?:这周|本周|下周|下下周)(?![一二三四五六日天])|过几天|隔天|次日")

    /** 去掉句首的日期表达后，剩余部分只是「没什么事」之类的状态，整段丢弃。 */
    private fun isIdleStatement(frag: String, today: LocalDate): Boolean {
        var rest = frag.trim().trimEnd('。', '！', '!', '，', ',', '；', ';')
        val dm = parseDate(rest, today)
        if (dm != null) rest = rest.replaceFirst(dm.phrase, "").trim('，', ',', '、', ' ', '：', ':')
        // v2.9.1：「今天下午没有什么事」= 时间短语 + 空闲陈述，不是待办，也不能给下一件事当日期上下文
        parseTimeRange(rest)?.let { rest = rest.replace(it.phrase, " ") }
        parseTime(rest, TaskType.TASK, false).phrase?.let { rest = rest.replace(it, " ") }
        rest = rest.replace(Regex("(?:凌晨|早上|早晨|清晨|上午|中午|下午|傍晚|晚上|夜里|晚间|今天|明天|后天|大后天|整天|全天|一整天|一个下午|一个上午|一个晚上)"), " ")
        rest = rest.replace(Regex("[\\s，,、。；;：:！!？?]+"), "")
        rest = rest.trim('。', '！', '!', '呢', '啊', '呀', '吧', '了', '的')
        return rest.isNotEmpty() && STATE_WORDS.matches(rest)
    }

    private fun isStateStatement(frag: String): Boolean {
        if (looksLikeTask(frag)) return false
        return STATE_WORDS.containsMatchIn(frag.trim().trimEnd('。', '！', '!', '，', ','))
    }

    /**
     * 是否是「纯日期片段」：整段只有日期（如「明天」「这周末」），没有动作。
     * 这类片段应当作为下一项的日期上下文，而不是并进上一项的标题。
     */
    private fun isPureDateFragment(frag: String, today: LocalDate): Boolean {
        val dm = parseDate(frag, today) ?: return false
        val rest = frag.replaceFirst(dm.phrase, "").replace("的话", "")
            .replace(Regex("[\\s，,。；;、！!？?呀啊呢吧嘛哦哈]+"), "")
        return rest.isEmpty()
    }

    /**
     * 并句规则：
     *  - 有动作的片段 → 单独成项（若前面悬着日期上下文，一起带上）；
     *  - 纯日期片段（明天 / 这周末）→ 挂作下一项的日期上下文，下一项自带日期则以自带为准；
     *  - 放假 / 休息这类陈述 → 丢弃，不要变成待办，也不要污染上一项标题；
     *  - 其余（时长、地点、补充说明）→ 并入上一项。
     */
    private fun mergeFragments(fragments: List<String>, today: LocalDate): List<String> {
        val merged = mutableListOf<String>()
        var pending = ""
        var pendingPureDate = false
        for (raw in fragments) {
            var f = raw.trim().trimStart('，', ',', '、', ' ', '；', ';')
            // 分句后句首残留的「然后 / 接着 / 随后 / 另外」先剥掉，避免「然后明天」不被识别为纯日期
            var guardLead = 0
            while (guardLead++ < 3) {
                val hit = CONJUNCTIONS.firstOrNull { f.startsWith(it) } ?: break
                f = f.removePrefix(hit).trimStart('，', ',', '、', ' ', '；', ';')
            }
            if (f.isBlank()) continue
            if (FILLER_RE.matches(f) && classify(f).hits.isEmpty()) continue
            // v2.12：「明天休息一天」「后天歇两天」——纯休息句直接丢弃，绝不并进上一条标题
            if (Regex("^[\\u4e00-\\u9fa5]{0,7}(?:休息|歇)(?:[0-9一两几半]天|一下|了吧|了)?$").matches(f.trim().trimEnd('。','！','!'))) continue

            if (isStateStatement(f)) continue
            // 「明天，后天没什么事」：带日期的空闲陈述，同样丢弃，不污染上一条标题；
            // 若前面悬着纯日期（如「明天」），一并作废，不能粘到上一条标题末尾
            if (isIdleStatement(f, today)) {
                if (pendingPureDate) { pending = ""; pendingPureDate = false }
                continue
            }

            if (isPureDateFragment(f, today)) {
                // 后出现的纯日期覆盖先前悬着的纯日期（「明天，后天，开会」→ 后天）
                if (pending.isEmpty() || pendingPureDate) {
                    pending = f
                    pendingPureDate = true
                } else {
                    pending = "$pending，$f"
                }
                continue
            }

            if (pending.isNotEmpty()) {
                // 本片段自带日期 → 悬着的纯日期上下文作废，用本片段的日期
                val ownDate = parseDate(f, today) != null
                val combined = if (ownDate && pendingPureDate) f else "$pending，$f"
                pending = ""
                pendingPureDate = false
                if (looksLikeTask(combined)) {
                    merged.add(combined)
                } else {
                    pending = combined
                }
                continue
            }

            when {
                looksLikeTask(f) -> merged.add(f)
                merged.isNotEmpty() -> merged[merged.size - 1] = merged.last() + "，" + f
                else -> pending = f
            }
        }
        if (pending.isNotEmpty()) {
            if (merged.isNotEmpty()) merged[merged.size - 1] = merged.last() + "，" + pending
            else merged.add(pending)
        }
        return merged
    }

    private val FILLER_RE = Regex("^(?:(?:今天|昨天|明天|最近|现在|我|真的|实在|有点|好|很|太|比较|特别|快|还挺|挺)*)(?:累|困|忙|烦|开心|难过|无聊|饿|渴|舒服|辛苦|不错|还行|一般|算了|不用了|没事|好的|谢谢|晚安|早安|嗯|哦|行|可以)(?:了|啊|呀|吧|呢|啦|的)*$")

    private fun looksLikeTask(text: String): Boolean {
        if (FILLER_RE.matches(text.trim())) return false
        // 词库：出现学科 / 地点 / 文档 / 活动，即使没有类型词也算一件事
        if (ZhaoxiLexicon.find(text).any { it.cat == "subject" || it.cat == "place" || it.cat == "doc" || it.cat == "activity" }) return true
        if (ALL_KEYWORDS.any { text.contains(it) }) return true
        if (Regex("(要|需要|得|必须|需要|记得|别忘|提醒我|帮我|请在|打算|计划|准备)").containsMatchIn(text)) return true
        if (Regex("^(去|来|给|帮|把|将)").containsMatchIn(text)) return true
        if (Regex("(考(?!虑|察|古|证)|开会|面试|答辩|测验|小测|比赛|大赛|演出|提交|上交|写完|做完|复习|报名|取(?:快递|件|票|准考证|材料))").containsMatchIn(text)) return true
        return false
    }

    // ------------------------------------------------------------------ 时间门

    internal data class DateMatch(val date: LocalDate, val phrase: String, val index: Int = 0)

    private fun safeDate(year: Int, month: Int, day: Int): LocalDate? =
        runCatching { LocalDate.of(year, month, day) }.getOrNull()

    private fun ym(today: LocalDate, offset: Long = 0): YearMonth =
        YearMonth.from(today).plusMonths(offset)

    private fun nextMonthOrThis(today: LocalDate, day: Int): LocalDate {
        val thisMonth = runCatching { YearMonth.from(today).atDay(day) }.getOrNull()
        return if (thisMonth != null && !thisMonth.isBefore(today)) thisMonth
        else YearMonth.from(today).plusMonths(1).let { ym2 ->
            runCatching { ym2.atDay(day) }.getOrNull() ?: ym2.atEndOfMonth()
        }
    }

    internal fun parseDate(text: String, today: LocalDate, relShift: Int = 0): DateMatch? =
        dateCandidates(text, today, relShift).minWithOrNull(compareBy<DateMatch>({ it.index }, { -it.phrase.length }))

    /**
     * 收集文本里全部可能的日期表达，并带上它在原文中的位置。
     * 选日期时取「最早出现」而非「规则优先级最高」：否则
     * 「今天…，后天放假」里的「后天」会把前面的「今天」顶掉。
     */
    internal fun dateCandidates(text: String, today: LocalDate, relShift: Int = 0): List<DateMatch> {
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val out = mutableListOf<DateMatch>()
        fun add(d: LocalDate?, phrase: String, index: Int) {
            if (d != null) out.add(DateMatch(d, phrase, index))
        }

        // 1. 完整日期：2026年12月25日
        Regex("(\\d{4})年(\\d{1,2})月(\\d{1,2})[日号]").findAll(text).forEach { m ->
            add(safeDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()), m.value, m.range.first)
        }

        // 2. 月日：12月25日 / 12月25号（未写年份且已过期则顺延到明年）
        Regex("(\\d{1,2})月(\\d{1,2})[日号]").findAll(text).forEach { m ->
            val mo = m.groupValues[1].toInt()
            val day = m.groupValues[2].toInt()
            var d = safeDate(today.year, mo, day)
            if (d != null && d.isBefore(today)) d = safeDate(today.year + 1, mo, day)
            add(d, m.value, m.range.first)
        }

        // 3. 下个月25号 / 本月25日 / 这个月25号
        Regex("(下个?月|本月|这个?月|当月)(\\d{1,2})[日号]").findAll(text).forEach { m ->
            val offset = if (m.groupValues[1].startsWith("下")) 1L else 0L
            add(runCatching { ym(today, offset).atDay(m.groupValues[2].toInt()) }.getOrNull(), m.value, m.range.first)
        }

        // 3.5 指定月份：11月底 / 10月初 / 11月下旬（已过则顺延到明年）
        Regex("(\\d{1,2})月(初|底|末|上旬|中旬|下旬)").findAll(text).forEach { m ->
            val mo = m.groupValues[1].toIntOrNull() ?: return@forEach
            if (mo !in 1..12) return@forEach
            val kind = m.groupValues[2]
            fun dOf(y: Int): LocalDate = when (kind) {
                "初", "上旬" -> LocalDate.of(y, mo, 1)
                "中旬" -> LocalDate.of(y, mo, 15)
                else -> YearMonth.of(y, mo).atEndOfMonth()
            }
            var d = dOf(today.year)
            if (d.isBefore(today)) d = dOf(today.year + 1)
            add(d, m.value, m.range.first)
        }

        // 4. 月相：月底 / 月初 / 月中（含下个月、这个月、本月的各种写法）
        Regex("下个?月(?:的)?(?:月)?(?:底|末)").findAll(text).forEach { add(ym(today, 1).atEndOfMonth(), it.value, it.range.first) }
        Regex("下个?月(?:的)?(?:月)?(?:初|上旬)").findAll(text).forEach { add(ym(today, 1).atDay(1), it.value, it.range.first) }
        Regex("下个?月(?:的)?(?:月)?(?:中旬|中)").findAll(text).forEach { add(ym(today, 1).atDay(15), it.value, it.range.first) }
        Regex("下个?月(?:之)?内").findAll(text).forEach { add(ym(today, 1).atEndOfMonth(), it.value, it.range.first) }
        Regex("(?:这个?月|本月|当月)(?:的)?(?:月)?(?:底|末)").findAll(text).forEach { add(YearMonth.from(today).atEndOfMonth(), it.value, it.range.first) }
        Regex("(?:这个?月|本月|当月)(?:的)?(?:月)?(?:初|上旬)").findAll(text).forEach { add(nextMonthOrThis(today, 1), it.value, it.range.first) }
        Regex("(?:这个?月|本月|当月)(?:的)?(?:月)?(?:中旬|中)").findAll(text).forEach { add(nextMonthOrThis(today, 15), it.value, it.range.first) }
        Regex("(?:这个?月|本月|当月)(?:之)?内").findAll(text).forEach { add(YearMonth.from(today).atEndOfMonth(), it.value, it.range.first) }
        Regex("月底|月末").findAll(text).forEach { add(YearMonth.from(today).atEndOfMonth(), it.value, it.range.first) }
        Regex("月内").findAll(text).forEach { add(YearMonth.from(today).atEndOfMonth(), it.value, it.range.first) }
        Regex("月初|月上旬").findAll(text).forEach { add(nextMonthOrThis(today, 1), it.value, it.range.first) }
        Regex("月中|月中旬").findAll(text).forEach { add(nextMonthOrThis(today, 15), it.value, it.range.first) }
        Regex("(?:今|本)?年(?:底|末)").findAll(text).forEach { add(LocalDate.of(today.year, 12, 31), it.value, it.range.first) }
        Regex("(?:今|本)?年(?:之)?初").findAll(text).forEach {
            val d = LocalDate.of(today.year, 1, 1)
            add(if (d.isBefore(today)) LocalDate.of(today.year + 1, 1, 1) else d, it.value, it.range.first)
        }

        // 5. 相对日：大大前天 … 今天 … 大大后天
        //    「大后天」包含「后天」、 「大大后天」包含「大后天」，用位置 + 最长短语消歧。
        val dayWords = listOf(
            "大大后天" to 4L, "大大后日" to 4L,
            "大后天" to 3L, "大后日" to 3L,
            "后天" to 2L, "后日" to 2L,
            "明天" to 1L, "明日" to 1L, "明早" to 1L, "明晚" to 1L, "明儿" to 1L, "明儿个" to 1L,
            "今天" to 0L, "今日" to 0L, "今早" to 0L, "今晚" to 0L, "今儿" to 0L, "今儿个" to 0L,
            "大大前天" to -4L, "大大前日" to -4L,
            "大前天" to -3L, "大前日" to -3L,
            "前天" to -2L, "前日" to -2L,
            "昨天" to -1L, "昨日" to -1L, "昨晚" to -1L, "昨儿" to -1L
        )
        for ((word, offset) in dayWords) {
            val idx = text.indexOf(word)
            if (idx >= 0) out.add(DateMatch(today.plusDays(if (offset > 0) offset + relShift else offset), word, idx))
        }

        // 5.1 口语「隔天」「次日」「转天」
        Regex("隔天|次日|转天").findAll(text).forEach { add(today.plusDays(1), it.value, it.range.first) }

        // 5.3 「N 个工作日（后/内）」：跳过周末
        Regex("(\\d+)个?工作日(?:之)?(?:后|内)").findAll(text).forEach { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 0
            var d = today
            var left = n
            while (left > 0) {
                d = d.plusDays(1)
                if (d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY) left--
            }
            add(d, m.value, m.range.first)
        }

        // 6. 数量相对：3天后 / 两周后 / 三天内 / 半个月后 / 三个月内
        Regex("(\\d+)天(?:之)?后").findAll(text).forEach { add(today.plusDays(it.groupValues[1].toLong()), it.value, it.range.first) }
        Regex("过(\\d+)天").findAll(text).forEach { add(today.plusDays(it.groupValues[1].toLong()), it.value, it.range.first) }
        Regex("(\\d+)天(?:之)?内").findAll(text).forEach { add(today.plusDays(it.groupValues[1].toLong()), it.value, it.range.first) }
        Regex("(\\d+)周(?:之)?(?:后|内)").findAll(text).forEach { add(today.plusDays(it.groupValues[1].toLong() * 7), it.value, it.range.first) }
        Regex("(\\d+)个?(?:星期|礼拜)(?:之)?(?:后|内)").findAll(text).forEach { add(today.plusDays(it.groupValues[1].toLong() * 7), it.value, it.range.first) }
        Regex("半个月(?:之)?(?:后|内)").findAll(text).forEach { add(today.plusDays(15), it.value, it.range.first) }
        Regex("(\\d+)个?月(?:之)?(?:后|内)").findAll(text).forEach { add(today.plusMonths(it.groupValues[1].toLong()), it.value, it.range.first) }
        Regex("半年(?:之)?(?:后|内)").findAll(text).forEach { add(today.plusMonths(6), it.value, it.range.first) }
        Regex("(?:过)?几天(?:之)?(?:后|内)?").findAll(text).forEach { add(today.plusDays(3), it.value, it.range.first) }

        // 7. 星期：这周六 / 周天 / 下下周三 / 下个星期五 / 礼拜日
        Regex("(下下|下|本|这)?个?(?:周|星期|礼拜)([一二三四五六日天])").findAll(text).forEach { m ->
            val prefix = m.groupValues[1]
            val weekday = when (m.groupValues[2]) {
                "一" -> 1; "二" -> 2; "三" -> 3; "四" -> 4; "五" -> 5; "六" -> 6; else -> 7
            }
            val offsetWeeks = when (prefix) { "下下" -> 2L; "下" -> 1L; else -> 0L }
            var d = weekStart.plusWeeks(offsetWeeks).plusDays((weekday - 1).toLong())
            if (prefix != "下下" && prefix != "下" && d.isBefore(today)) d = d.plusWeeks(1)
            add(d, m.value, m.range.first)
        }

        // 8. 周末：这周末 / 下周末 / 下下周末 / 周末
        Regex("(下下|下|本|这)?个?周末").findAll(text).forEach { m ->
            val prefix = m.groupValues[1]
            val offsetWeeks = when (prefix) { "下下" -> 2L; "下" -> 1L; else -> 0L }
            // v2.9.1：用户习惯里「这周末 / 周末」= 本周日（不是周六）；周日当天说「这周末」就是今天
            val sunday = weekStart.plusWeeks(offsetWeeks).plusDays(6)
            val d = when {
                prefix == "下" || prefix == "下下" -> sunday
                sunday.isBefore(today) -> sunday.plusWeeks(1)
                else -> sunday
            }
            add(d, m.value, m.range.first)
        }

        // 9. 整周：这周内 / 下周内 / 下下周内
        Regex("(下下|下|本|这)个?(?:周|星期|礼拜)(?:之)?内").findAll(text).forEach { m ->
            val offsetWeeks = when (m.groupValues[1]) { "下下" -> 2L; "下" -> 1L; else -> 0L }
            add(weekStart.plusWeeks(offsetWeeks).plusDays(6), m.value, m.range.first)
        }

        // 10. 整周截止：这周 / 本周 / 下周 / 下下周
        Regex("(下下|下|本|这)个?(?:周|星期|礼拜)(?:之前|以前|前)?").findAll(text).forEach { m ->
            val offsetWeeks = when (m.groupValues[1]) { "下下" -> 2L; "下" -> 1L; else -> 0L }
            var d = weekStart.plusWeeks(offsetWeeks).plusDays(6)
            if (d.isBefore(today)) d = today
            add(d, m.value, m.range.first)
        }

        return out
    }

    // ------------------------------------------------------------------ 时限门

    private val deadlineRegex = Regex(
        "(?:之前|以前|截止|截至|(?:(?:周|星期|礼拜)[一二三四五六日天]|\\d{2}:\\d{2}|[点号日天周月底末晚午晨早])前|[天周月年]内)"
    )

    // ------------------------------------------------------------------ 时刻门

    internal data class TimeMatch(val time: LocalTime?, val phrase: String?, val clock: Boolean)

    /** 时间区间：起点用于排期，终点写进备注，避免只取到起点丢信息。 */
    internal data class TimeRange(
        val start: LocalTime,
        val end: LocalTime?,
        val phrase: String
    )

    private const val PERIOD_WORDS = "凌晨|早上|早晨|清晨|上午|中午|下午|傍晚|晚上|夜里|晚间|今晚|明晚|今早|明早"

    private fun cnOrDigitToInt(raw: String): Int? {
        if (raw.isBlank()) return null
        return raw.toIntOrNull() ?: runCatching { cnToInt(raw) }.getOrNull()
    }

    /**
     * 解析时间区间。支持：
     *   三点到五点半 / 下午两点至四点 / 14:00-16:00 / 9点到11点 / 晚上7点半到9点
     * 第二段没写时段时沿用第一段的时段（「下午两点到四点」= 14:00–16:00）；
     * 若第二段小于第一段且第一段是下午/晚上，自动 +12 小时。
     */
    /** 单点时间片段（H点M分 / H点半 / HH:mm），不含捕获组，便于拼接。 */
    private const val POINT_PATTERN =
        "(?:[0-9$CN_NUM]{1,3}\\s*(?:点|时)\\s*(?:[0-9$CN_NUM]{1,2})?\\s*(?:半|一刻|三刻)?|[0-9]{1,2}\\s*[:：]\\s*[0-9]{2})"

    /** 从一段文本里取出第一个时间点：返回 (时, 分, 时段词)。 */
    private fun firstPoint(text: String): Triple<Int, Int, String?>? {
        val clock = Regex(
            "($PERIOD_WORDS)?\\s*([0-9$CN_NUM]{1,3})\\s*(?:点|时)\\s*([0-9$CN_NUM]{1,2})?\\s*(半|一刻|三刻)?"
        ).find(text)
        if (clock != null) {
            val h = cnOrDigitToInt(clock.groupValues[2]) ?: return null
            val minute = when {
                clock.groupValues[3].isNotBlank() -> cnOrDigitToInt(clock.groupValues[3]) ?: 0
                clock.groupValues[4] == "半" -> 30
                clock.groupValues[4] == "一刻" -> 15
                clock.groupValues[4] == "三刻" -> 45
                else -> 0
            }
            return Triple(h, minute, clock.groupValues[1].ifBlank { null })
        }
        val colon = Regex("($PERIOD_WORDS)?\\s*([0-9]{1,2})\\s*[:：]\\s*([0-9]{2})").find(text) ?: return null
        val h = colon.groupValues[2].toIntOrNull() ?: return null
        val minute = colon.groupValues[3].toIntOrNull() ?: return null
        return Triple(h, minute, colon.groupValues[1].ifBlank { null })
    }

    /**
     * 解析时间区间：三点到五点半 / 下午两点至四点 / 14:00-16:00 / 晚上七点半到九点。
     * 第二段未写时段时沿用第一段；终点小于起点则按同一半天或跨午夜修正。
     */
    internal fun parseTimeRange(text: String): TimeRange? {
        val rangeRegex = Regex(
            "(?:$PERIOD_WORDS)?\\s*$POINT_PATTERN\\s*(?:分)?\\s*(?:到|至|—|–|~|～|－|-)\\s*(?:$PERIOD_WORDS)?\\s*$POINT_PATTERN"
        )
        val whole = rangeRegex.find(text) ?: return null
        val split = Regex("(?:到|至|—|–|~|～|－|-)").find(whole.value) ?: return null
        val headText = whole.value.substring(0, split.range.first)
        val tailText = whole.value.substring(split.range.last + 1)

        val head = firstPoint(headText) ?: return null
        val tail = firstPoint(tailText) ?: return null
        if (head.first !in 0..24 || tail.first !in 0..24) return null

        val startPeriod = head.third ?: resolvePeriod(null, text.substring(0, whole.range.first))
        var sh = adjustHour(head.first, startPeriod)
        var eh = adjustHour(tail.first, tail.third ?: startPeriod)
        // 「下午两点到四点」：第二段没写时段且小于起点 → 沿用同一半天
        if (tail.third == null && eh < sh) eh += 12
        if (eh < sh) eh += 24
        if (sh !in 0..23) return null

        val sm = head.second.coerceIn(0, 59)
        val em = tail.second.coerceIn(0, 59)
        val end = if (eh in 0..47) LocalTime.of(eh % 24, em) else null
        return TimeRange(LocalTime.of(sh, sm), end, whole.value.trim())
    }

    private fun resolvePeriod(explicit: String?, before: String): String? {
        if (!explicit.isNullOrBlank()) return explicit
        // 取前缀里「最靠后」出现的时段词：兼容「明天晚上…大概，8点~9点」这种隔着口语词的写法
        val candidates = listOf("凌晨", "早上", "早晨", "清晨", "上午", "中午", "下午", "傍晚", "晚上", "夜里", "晚间", "今晚", "明晚", "今早", "明早")
        var best: String? = null; var bestAt = -1
        for (c in candidates) { val at = before.lastIndexOf(c); if (at > bestAt) { bestAt = at; best = c } }
        return best
    }

    private fun adjustHour(hour: Int, period: String?): Int {
        var h = hour
        if (h == 24) h = 0
        when (period) {
            "下午", "傍晚", "晚上", "夜里", "晚间", "今晚", "明晚" -> if (h in 1..11) h += 12
            "中午" -> if (h in 1..5) h += 12
            "凌晨" -> if (h == 12) h = 0
            null -> if (h in 1..5) h += 12
        }
        return h
    }

    /** 时长表达：为时两个小时 / 持续 90 分钟 / 历时半小时 */
    private val DURATION_REGEX = Regex(
        "(?:为时|历时|时长|持续|用时)\\s*(?:(\\d+)\\s*个?\\s*(?:小时|钟头)(?:\\s*(\\d+)\\s*分(?:钟)?)?|半\\s*个?\\s*小时|(\\d+)\\s*分(?:钟)?)"
    )

    private val MULTI_WEEK_REGEX = Regex("(?:持续|为时|历时|时长|用时|一共|共|大约|大概|差不多)?\\s*(\\d+(?:\\.\\d+)?|[一二两三四五六七八九十]+)\\s*个?\\s*(?:星期|礼拜|周)(?!\\s*[一二三四五六日天])(?:之内|以内|内|左右|期间)?")
    private val MULTI_DAY_REGEX = Regex("(?:持续|为时|历时|时长|用时|一共|共|大约|大概|差不多)?\\s*(\\d+|[一二两三四五六七八九十]+)\\s*天(?:之内|以内|内|左右|的时间)?")

    /** 返回 (分钟数, 原短语)；认不出返回 null。 */
    internal fun parseDuration(text: String): Pair<Int, String>? {
        // 0) 多日 / 多周：持续7天、一个星期之内、两周（不匹配「周五」）
        run {
            var best: Pair<Int, String>? = null; var bestAt = Int.MAX_VALUE
            MULTI_WEEK_REGEX.findAll(text).forEach { m ->
                val n = cnOrDigitToInt(m.groupValues[1]) ?: return@forEach
                if (n > 0 && (m.range.first < bestAt || (m.range.first == bestAt && m.value.length > (best?.second?.length ?: 0)))) {
                    bestAt = m.range.first; best = n * 7 * 1440 to m.value
                }
            }
            MULTI_DAY_REGEX.findAll(text).forEach { m ->
                val n = cnOrDigitToInt(m.groupValues[1]) ?: return@forEach
                if (n > 0 && (m.range.first < bestAt || (m.range.first == bestAt && m.value.length > (best?.second?.length ?: 0)))) {
                    bestAt = m.range.first; best = n * 1440 to m.value
                }
            }
            if (best != null) return best
        }
        val m = DURATION_REGEX.find(text) ?: return null
        val v = m.groupValues
        val minutes = when {
            v[1].isNotEmpty() -> v[1].toInt() * 60 + (v[2].toIntOrNull() ?: 0)
            v[3].isNotEmpty() -> v[3].toInt()
            m.value.contains("半") -> 30
            else -> return null
        }
        if (minutes <= 0) return null
        return minutes to m.value
    }

    internal fun parseTime(text: String, type: TaskType, deadline: Boolean): TimeMatch {
        // 0. 时间区间优先：三点到五点半 / 14:00-16:00，取起点作为事项时刻
        parseTimeRange(text)?.let { r ->
            return TimeMatch(r.start, r.phrase, clock = true)
        }

        // 1. 点/时 表达：下午三点半 / 晚上8点 / 10点15分 / 3点一刻
        val clockRegex = Regex("(凌晨|早上|早晨|清晨|上午|中午|下午|傍晚|晚上|夜里|晚间)?\\s*(\\d{1,2})\\s*[点时](?:(\\d{1,2})\\s*分?|(半)|(一刻)|(三刻))?")
        for (m in clockRegex.findAll(text)) {
            val hourRaw = m.groupValues[2].toIntOrNull() ?: continue
            val minuteRaw = when {
                m.groupValues[3].isNotEmpty() -> m.groupValues[3].toIntOrNull() ?: continue
                m.groupValues[4].isNotEmpty() -> 30
                m.groupValues[5].isNotEmpty() -> 15
                m.groupValues[6].isNotEmpty() -> 45
                else -> 0
            }
            if (hourRaw !in 0..24 || minuteRaw !in 0..59) continue
            val period = resolvePeriod(m.groupValues[1].ifBlank { null }, text.substring(0, m.range.first))
            var hour = adjustHour(hourRaw, period)
            // 「今晚 12 点之前」「晚上 12 点前交」= 当天 23:59 截止，不能落到中午 12 点或直接丢弃
            val nightHint = text.contains("今晚") || text.contains("晚上") || text.contains("夜里") || text.contains("晚间")
            if (hourRaw == 12 && deadline && nightHint) hour = 23
            if (hourRaw == 24) hour = 0
            if (hourRaw == 12 && deadline && nightHint) {
                return TimeMatch(LocalTime.of(23, 59), m.value.trim(), clock = true)
            }
            if (hour !in 0..23) continue
            return TimeMatch(LocalTime.of(hour, minuteRaw), m.value.trim(), clock = true)
        }

        // 2. 冒号表达：10:30 / 下午3:05
        val colonRegex = Regex("(凌晨|早上|早晨|清晨|上午|中午|下午|傍晚|晚上|夜里|晚间)?\\s*(\\d{1,2})\\s*:\\s*(\\d{2})")
        for (m in colonRegex.findAll(text)) {
            val hourRaw = m.groupValues[2].toIntOrNull() ?: continue
            val minute = m.groupValues[3].toIntOrNull() ?: continue
            if (hourRaw !in 0..24 || minute !in 0..59) continue
            val period = resolvePeriod(m.groupValues[1].ifBlank { null }, text.substring(0, m.range.first))
            val hour = adjustHour(hourRaw, period)
            if (hour !in 0..23) continue
            return TimeMatch(LocalTime.of(hour, minute), m.value.trim(), clock = true)
        }

        // 3. 只有时段：上午 / 下午 / 晚上 / 明晚 / 睡前 ……
        val periodRegex = Regex("凌晨|早上|早晨|清晨|上午|中午|下午|傍晚|晚上|夜里|晚间|今晚|明晚|今早|明早|睡前|午饭前|下班前|放学前")
        periodRegex.find(text)?.let { m ->
            val hour = when (m.value) {
                "凌晨" -> 6
                "早上", "早晨", "清晨", "上午", "今早", "明早" -> 9
                "中午", "午饭前" -> 12
                "下午" -> 14
                "傍晚", "下班前" -> 18
                "放学前" -> 17
                "晚上", "夜里", "晚间", "今晚", "明晚" -> 20
                "睡前" -> 22
                else -> 20
            }
            val minute = if (m.value == "睡前") 30 else 0
            return TimeMatch(LocalTime.of(hour, minute), m.value, clock = false)
        }

        // 4. 缺省时刻：截止 → 23:59；会议 / 考试没写时间就保持全天，不臆造时间，由界面提示补充
        return when {
            deadline && text.contains("今晚") || deadline && text.contains("晚上") -> TimeMatch(LocalTime.of(23, 59), null, clock = false)
            deadline -> TimeMatch(LocalTime.of(23, 59), null, clock = false)
            type == TaskType.MEETING || type == TaskType.EXAM -> TimeMatch(null, null, clock = false)
            else -> TimeMatch(null, null, clock = false)
        }
    }

    // ------------------------------------------------------------------ 类型门

    private val MEETING_KW = listOf(
        "开会", "开个会", "开一个会", "会议", "组会", "例会", "班会", "周会", "晨会", "夕会",
        "答辩", "面试", "座谈", "研讨", "讨论", "碰头", "汇报", "路演", "团建", "面谈", "约谈",
        "会谈", "评审", "听证", "分享会", "培训", "讲座", "沙龙",
        "商量", "沟通", "对接", "洽谈", "视频会", "电话会", "教研会", "读书会"
    )

    private val HOMEWORK_KW = listOf(
        "作业", "习题", "练习", "试卷", "论文", "报告", "综述", "笔记", "复习", "预习",
        "背单词", "单词", "刷题", "阅读", "读书",
        "实验报告", "实验课", "实验预习", "课程", "网课", "慕课", "PPT", "课件", "展示",
        "毕设", "开题", "文献", "编程", "代码", "算法题", "听力", "作文", "翻译", "背诵",
        "默写", "错题", "课本", "教材", "章节", "自习", "学习", "课程论文", "读书笔记"
    )

    /** 考试类：单独成「考试」section，不再混进作业。 */
    private val EXAM_KW = listOf(
        "考试", "测验", "小测", "期中", "期末", "期末考", "期中考", "月考", "模考", "补考", "缓考",
        "重考", "体测", "四级", "六级", "四六级", "专业四级", "专业八级", "专四", "专八", "考研",
        "初试", "复试", "雅思", "托福", "GRE", "教资", "教师资格证", "计算机二级", "普通话测试",
        "竞赛", "初赛", "复赛", "决赛", "笔试", "机考", "口试", "答辩考核", "随堂考"
    )

    private val TASK_KW = listOf(
        "提交", "上交", "交给", "发给", "告知", "通知", "提醒", "联系", "打电话", "发消息",
        "发微信", "发邮件", "回复", "确认", "预约", "挂号", "购买", "买", "取快递", "取件",
        "拿快递", "寄", "快递", "打印", "复印", "缴费", "充值", "报名", "整理", "准备",
        "填写", "上传", "下载", "安装", "维修", "还书", "借书", "归还", "办理", "申请",
        "签字", "盖章", "核销", "订票", "预订", "搬", "打扫", "洗碗", "做饭", "接人", "送人",
        "送给", "带", "拿", "找", "询问", "问一下", "告诉", "转告", "安排", "核对", "检查",
        "更新", "备份", "打卡", "晨跑", "跑步", "健身", "运动", "喝水", "早睡", "记账",
        "冥想", "取消", "退", "换", "领取", "付款", "转账", "寄送", "拖地", "收拾", "采购",
        "剪", "拍照", "录制", "写完", "做完", "完成", "处理", "参加", "报到", "值日"
    )

    // v2.3：生活类事件（旅游 / 聚餐 / 电影 / 健身 / 购物 / 看病 / 纪念日 / 搬家维修 / 做饭烘焙 / 宠物 / 约会社交 / 通勤接送）
    private val TRIP_KW = listOf("旅游", "旅行", "出游", "自驾", "爬山", "徒步", "露营", "野餐", "景区", "航班", "机票", "高铁", "动车", "火车票", "酒店", "民宿", "景点", "行程", "出门玩", "出去玩")
    private val MEAL_KW = listOf("聚餐", "吃饭", "饭局", "早茶", "喝茶", "下午茶", "夜宵", "约饭", "火锅", "烧烤", "宴会", "酒席", "生日餐", "团建餐", "撸串")
    private val MOVIE_KW = listOf("电影", "看电影", "影院", "首映", "话剧", "演出", "演唱会", "音乐会", "看展", "展览", "追剧", "livehouse")
    private val FITNESS_KW = listOf("健身", "跑步", "晨跑", "夜跑", "游泳", "瑜伽", "篮球", "足球", "羽毛球", "乒乓球", "网球", "骑行", "锻炼", "撸铁", "健身房", "运动")
    private val SHOPPING_KW = listOf("购物", "逛街", "买衣服", "逛超市", "超市", "商场", "网购", "下单", "囤货", "采购", "买礼物", "血拼", "买菜")
    private val MEDICAL_KW = listOf("看病", "就医", "复诊", "拿药", "开药", "看医生", "牙医", "洗牙", "拔牙", "取报告", "复查", "医院", "门诊", "体检", "打针", "输液", "配眼镜")
    private val ANNIV_KW = listOf("纪念日", "生日", "周年", "纪念", "婚礼", "订婚", "满月", "节日", "跨年", "情人节", "圣诞节", "新年")
    private val MOVE_KW = listOf("搬家", "维修", "修水管", "修电脑", "换灯泡", "组装", "装修", "大扫除", "退房", "入住", "安装家具", "修理", "疏通", "换锁")
    private val COOK_KW = listOf("做饭", "烘焙", "烤蛋糕", "做菜", "包饺子", "煮饭", "下厨", "做甜品", "炖汤", "做蛋糕", "烤面包", "炒菜")
    private val PET_KW = listOf("宠物", "遛狗", "喂猫", "铲屎", "兽医", "洗澡美容")
    private val DATE_KW = listOf("约会", "见面", "相亲", "表白", "聚会", "KTV", "桌游", "剧本杀", "酒吧", "泡吧", "串门", "拜访")
    private val COMMUTE_KW = listOf("接送", "通勤", "赶车", "赶飞机", "赶高铁", "接机", "送机", "接站", "送站", "坐车去", "打车去", "开车去", "坐地铁")
    private val EVENT_TYPES: List<Pair<TaskType, List<String>>> = listOf(
        TaskType.TRIP to TRIP_KW, TaskType.MEAL to MEAL_KW, TaskType.MOVIE to MOVIE_KW,
        TaskType.FITNESS to FITNESS_KW, TaskType.SHOPPING to SHOPPING_KW, TaskType.MEDICAL to MEDICAL_KW,
        TaskType.ANNIVERSARY to ANNIV_KW, TaskType.MOVE to MOVE_KW, TaskType.COOK to COOK_KW,
        TaskType.PET to PET_KW, TaskType.DATE to DATE_KW, TaskType.COMMUTE to COMMUTE_KW
    )
    private val TIME_NEEDED: Set<TaskType> = setOf(
        TaskType.MEETING, TaskType.EXAM, TaskType.MEAL, TaskType.MOVIE, TaskType.TRIP,
        TaskType.DATE, TaskType.MEDICAL, TaskType.FITNESS, TaskType.COMMUTE
    )
    private val ALL_KEYWORDS: List<String> = (MEETING_KW + HOMEWORK_KW + EXAM_KW + TASK_KW + TRIP_KW + MEAL_KW + MOVIE_KW + FITNESS_KW + SHOPPING_KW + MEDICAL_KW + ANNIV_KW + MOVE_KW + COOK_KW + PET_KW + DATE_KW + COMMUTE_KW).distinct().sortedByDescending { it.length }

    private fun dedupeHits(text: String, words: List<String>): List<String> {
        val matched = words.filter { text.contains(it) }.sortedByDescending { it.length }
        val kept = mutableListOf<String>()
        for (w in matched) {
            if (kept.none { it.contains(w) }) kept.add(w)
        }
        return kept
    }

    internal fun classify(text: String): TypeResult {
        val meeting = dedupeHits(text, MEETING_KW)
        val exam0 = dedupeHits(text, EXAM_KW)
        // 口语「11点考线性代数」：时间段 + 考（非考虑/参考）也按考试识别
        val exam = if (exam0.isEmpty() && Regex("[\\d点分周星期上下晚晨早]\\s*考(?!虑|察|古|证|研)").containsMatchIn(text)) listOf("考") else exam0
        fun dedupeList(words: List<String>): List<String> {
            val kept = mutableListOf<String>()
            for (w in words.sortedByDescending { it.length }) if (kept.none { it.contains(w) }) kept.add(w)
            return kept
        }
        // v2.5 词库：学科 / 文档 → 作业类；地点 → 任务类（与网页端 classify 一致）
        val lxSubj = ZhaoxiLexicon.find(text, "subject")
        val lxDoc = ZhaoxiLexicon.find(text, "doc")
        val lxPlace = ZhaoxiLexicon.find(text, "place")
        val homework = dedupeList(dedupeHits(text, HOMEWORK_KW) + lxSubj + lxDoc)
        val task = dedupeList(dedupeHits(text, TASK_KW) + lxPlace)
        val scored = mutableListOf<Triple<TaskType, List<String>, Double>>()
        if (exam.isNotEmpty()) scored.add(Triple(TaskType.EXAM, exam, exam.size * 3.5))
        if (meeting.isNotEmpty()) scored.add(Triple(TaskType.MEETING, meeting, meeting.size * 3.2))
        if (homework.isNotEmpty()) scored.add(Triple(TaskType.HOMEWORK, homework, homework.size * 3.0))
        for ((ty, kws) in EVENT_TYPES) {
            val h = dedupeHits(text, kws)
            if (h.isNotEmpty()) scored.add(Triple(ty, h, h.size * 2.6))
        }
        if (task.isNotEmpty()) scored.add(Triple(TaskType.TASK, task, task.size * 1.5))
        val best = scored.maxByOrNull { it.third }
        return if (best != null) TypeResult(best.first, best.second, "命中「${best.second.joinToString(" / ")}」")
        else TypeResult(TaskType.TASK, emptyList(), "未命中专项词，按普通任务处理")
    }

    // ------------------------------------------------------------------ 对象门

    private val personPatterns: List<Regex> = listOf(
        Regex("(?:告知|通知|告诉|转告)(?:一下|一声)?($HAN{1,8}?)(?=\$|[，,。；;！!？?\\s]|这|那|此|一下|一声|关于|有关|去|来|到|要|在|于|并|和|跟|把|将|交|提交|发|参加|准备|完成|处理|给|说|讲|明天|今天|后天|周|星期|礼拜|上午|下午|中午|晚上|早上|[0-9])"),
        Regex("(?:发给|交给|递给|转给|送给|寄给|归还给|分给|留给)(?:一下)?($HAN{1,8}?)(?=\$|[，,。；;！!？?\\s]|一下|吧|这|那|并|和|跟|去|来|要|在|于|之前|以前|前|看|检查|核对|确认|审核|批改|处理|签字|保存|存档)"),
        Regex("(?:给|帮|向|朝)($HAN{1,6}?)(?:打电话|打个电话|打一个电话|发消息|发个消息|发微信|发个微信|发邮件|发个邮件|发短信|捎句话|带个话|说一声|说一下|送|带|买|捎|转交|转告)"),
        Regex("(?:找|问|联系|约(?:了)?|叫上|喊上|请教)($HAN{1,6}?)(?=要|去|来|在|于|谈|聊|讨论|开会|确认|一下|帮忙|请教|问|还|借|拿|取|签|批|审核|处理|交|领|吃|玩|看|\$|[，,。；;！!？?\\s])"),
        Regex("(?:和|与|跟|同)($HAN{1,8}?)(?:一起)?(?:开|讨论|商量|面谈|见面|碰头|聊|谈|沟通|汇报|吃饭|聚餐|复习|核对|确认|对接|开会|组会|周会|例会|打电话|视频)"),
        Regex("(?:提醒|提醒一下)($HAN{1,4}?)(?=要|去|记得|别忘|给|把|在|交|提交|发|参加|准备|完成|\$|[，,。；;！!？?\\s])")
    )

    private val thingRegex = Regex(
        "($HAN{1,12}?(?:项目计划书|项目申报书|项目任务书|项目书|项目报告|开题报告|结项报告|调研报告|实验报告|设计文档|需求文档|说明书|建议书|策划书|任务书|申报书|计划书|作业|报告|论文|笔记|习题|试卷|课件|综述|PPT|ppt|展示|项目|文档|清单|流程图|思维导图|原型图|代码|方案|材料|台账|表格|门票|车票|机票|高铁票|火车票|快递单号|快递|提纲|会议纪要|议程|签到表|报名表|演讲稿|份额|简历|证明|介绍信|读后感|心得|小结|总结|翻译|作文)(?:初稿|定稿|终稿|草稿|提纲|终版|修改版|[一二三]稿)?)"
    )
    private val topicRegex = Regex(
        "(?:复习|预习|学习|阅读|看|背|写|整理|准备|完成|做|刷|练习|修改|润色|翻译|背诵|默写|核对|检查|打印|确认|梳理|购买|买|取|订|收|还|借)(?:一下|下|好)?\\s*($HAN{2,12})"
    )
    private val objectVerbPrefix = Regex("^(?:请|帮我|麻烦|把|将|完成|提交|上交|补交|写完|做完|修改|整理|打印|上传|下载|检查|核对|填写|复习|预习|准备|撰写|购买|买|取|订|收拾|收|写|做)+")
    // 量词前缀必须与数词/指示词绑定（「一份」「这个」才剥），绝不单独剥裸「份/个/张」——防「份额」→「额」词首残缺
    private val objectQuantPrefix = Regex("^(?:(?:一|两|这|那)(?:个|份|篇|张|本|套)?|我的)")
    private val pronouns = setOf(
        "我", "你", "他", "她", "它", "我们", "你们", "他们", "她们", "自己",
        "一下", "一声", "这", "那", "这个", "那个", "这件事", "此事", "这件事。"
    )

    private fun cleanPerson(raw: String): String? {
        var s = raw.trim().trim('，', ',', '。', '；', ';')
        s = s.replace(Regex("^(?:给|向|朝|和|与|跟|同|找|问|提醒|通知|告知|告诉|转告|发给|交给|联系|约)+"), "")
        s = s.replace(Regex("(?:一下|一声|这个|那个|这件事|此事|吧|呢|啊|呀)+$"), "")
        s = s.removePrefix("了").trim()
        if (s.length < 2 || s in pronouns || s.length > 8 || s in setOf("人", "事", "东西", "别人")) return null
        return s
    }

    private val giveObjectRe = listOf(
        Regex("把([\\u4e00-\\u9fa5A-Za-z0-9]{2,16}?)(?:交给|发给|递给|送给|提交给)(?!\\s|$)"),
        Regex("(?:^|[\\s，,、：:])\\s*([\\u4e00-\\u9fa5A-Za-z0-9]{2,16}?)(?:交给|发给|递给|提交给)")
    )

    private fun cleanObjectCandidate(raw: String): String? {
        var s = raw.trim().trim('，', ',', '、', '。', '；', ';', ' ', '的')
        s = s.replace(objectVerbPrefix, "").trim()
        s = s.replace(objectQuantPrefix, "").trim()
        for (sep in listOf("交给", "发给", "递给", "送给", "提交给", "需要", "顺便", "记得", "然后", "打印", "准备", "提前", "别忘", "别拖", "再")) {
            val idx = s.indexOf(sep)
            if (idx >= 1) s = s.substring(0, idx)
        }
        if (s.startsWith("出来") || s.startsWith("起来")) return null
        // 位置+动词取物（「去门口取快递」→「快递」）只剥明确前缀段，不剥离句中完整宾语「买菜」的动词
        s = s.replace(Regex("^去[\\u4e00-\\u9fa5]{1,4}?(?:取|拿)(?=[\\u4e00-\\u9fa5]{2,4}$)"), "")
        if (s.startsWith("带") && !s.startsWith("带鱼") && !s.startsWith("带薪") && s.length in 3..6) s = s.substring(1)
        s = s.replace(Regex("(?:的内容|这部分|一下|吧|呢|啊|呀)+$"), "")
            .replace(Regex("(?:一|两|二|三|四|五|六|几|\\d+)(?:张|份|个|本|件|套)$"), "")
            .trim('，', ',', '、', '的', ' ')
        if (s.length < 2 || s.length > 18 || s in setOf("人", "事", "东西", "一下")) return null
        return s
    }

    internal fun extractObject(segment: String, title: String): String? {
        val cleanSeg = segment
            .replace(Regex("(?:今天|明天|后天|大后天|今晚|明晚|今早|明早)"), " ")
            .replace(Regex("凌晨|早上|早晨|清晨|上午|中午|下午|傍晚|晚上|夜里|晚间|睡前"), " ")

        val baResultRe = Regex("把([\\u4e00-\\u9fa5A-Za-z0-9]{2,16}?)(?:写出来|整理出来|列出来|列一下|完成|写完|做完|做好|搞定|过一遍|列好|排好|改好|定稿|核对完)")
        baResultRe.find(cleanSeg)?.let { m ->
            cleanObjectCandidate(m.groupValues[1])?.let { return it }
        }
        for (rx in giveObjectRe) {
            rx.find(" $cleanSeg ")?.let { m ->
                val cleaned = cleanObjectCandidate(m.groupValues[1])
                if (cleaned != null) return cleaned
            }
        }

        thingRegex.find(cleanSeg)?.let { m ->
            val cleaned = cleanObjectCandidate(m.groupValues[1])
            if (cleaned != null) return cleaned
        }

        Regex("([\\u4e00-\\u9fa5]{2,10}(?:核对表|统计表|一览表|报表|清单|表格))").find(cleanSeg)?.let { m ->
            cleanObjectCandidate(m.groupValues[1])?.let { return it }
        }
        Regex("(?:开|组织)([\\u4e00-\\u9fa5]{2,10}(?:评审会|组会|班会|例会|会议))").find(cleanSeg)?.let { m ->
            cleanObjectCandidate(m.groupValues[1])?.let { return it }
        }

        topicRegex.find(title)?.let { m ->
            val cleaned = cleanObjectCandidate(m.groupValues[1])
            if (cleaned != null) return cleaned
        }

        for (rx in personPatterns) {
            val m = rx.find(segment) ?: continue
            val cleaned = cleanPerson(m.groupValues[1])
            if (cleaned != null) return cleaned
        }

        topicRegex.find(cleanSeg.replace(Regex("\\s+"), ""))?.let { m ->
            val cleaned = cleanObjectCandidate(m.groupValues[1])
            if (cleaned != null) return cleaned
        }
        val titleClean = title.trim()
        if (titleClean.length in 3..16) {
            val stripped = titleClean.replace(Regex("^(?:调试|参加|组织|去|开)"), "").trim()
            cleanObjectCandidate(stripped)?.let { it ->
                if (!it.endsWith("打印")) return it
            }
        }
        Regex("(体验课|钢琴课|评审会|投影仪|核对表|食材|租约|邮件|早餐|快递|门票|签字)").find(cleanSeg)?.let { m ->
            return m.value
        }
        return null
    }


    // ------------------------------------------------------------------ 标题清洗

    internal fun cleanTitle(segment: String, datePhrase: String?, timePhrase: String?, type: TaskType? = null): String {
        var s = " $segment "
        if (!datePhrase.isNullOrBlank()) s = s.replaceFirst(datePhrase, " ")
        if (!timePhrase.isNullOrBlank() && timePhrase != datePhrase) s = s.replaceFirst(timePhrase, " ")
        // 时长表达（为时2个小时 / 持续90分钟 / 持续7天 / 一个星期）不进标题
        s = s.replace(DURATION_REGEX, " ")
        s = s.replace(Regex("[\\u4e00-\\u9fa5]{1,8}(?:开会|上课|考试|汇报|演示)(?:要用|要交|要准备)的"), " ")
        s = s.replace(Regex("(?:别|不要|先别)(?:再)?拖(?:到|至).*?$"), " ")
        parseDuration(s)?.let { d -> s = s.replace(d.second, " ") }
        s = s.replace(Regex("在?\\s*(?:之前|以前|截止到?|截至|最晚|最迟|以内)"), " ")
        s = s.replace(Regex("(?:在|到)?\\s*(?<!提)前(?=\\s*(?:把|将|交|提交|上交|完成|发|发给|交给|告知|通知|上传|做完|写完|搞定|结束|到))"), " ")
        s = s.replace(Regex("(?<=[点号日天周月底末晚午晨早])\\s*前"), " ")

        // 动词残留：删掉时间词后剩下的「是…开始」「开考」「举行」等
        s = s.replace(Regex("[，,\\s]*(?:是|从|在)?\\s*(?:就)?(?:开始|开考|开讲|开课|举行|进行)(?:考试|上课|开会)?[，,。.;；\\s]*$"), " ")
        s = s.replace(Regex("[，,\\s]*是[，,。.;；\\s]*$"), " ")

        // v2.9.1：「跟室友去操场跑步」→「操场跑步」（同行人归入对象，不进标题）；「开个会」这种也按语气词剥离
        s = s.replace(Regex("^\\s*(?:跟|和|与|同)[\\u4e00-\\u9fa5]{1,4}?(?:一起|去|来|到)\\s*"), " ")
        s = s.replace(Regex("^\\s*[吧呀啊嘛哦哈啦]+\\s*"), " ")
        s = s.replace(Regex("(?<=[\\s，,。；;：:])(?:吧|呀|啊|嘛|哦|哈|啦)(?=[\\s，,。；;：:]|$)"), " ")
        // 「把物理作业完成」「把英语作业写完」→ 去掉「把…完成」外壳，只留对象作标题；
        // 「把实验报告交给学委」这类保留「把」的交给对象句式不动。
        s = s.replace(Regex("^\\s*[把将]\\s*(.+?)\\s*(?:完成|做完|写完|做好|搞定|提交|上交|交掉|复习完|改完|背完|写|做|背)(?:一下|好|掉|了吧?)?\\s*$"), "$1 ")
        // v2.29.0：量词只与数词绑定剥离（「一项/一场」整体剥），移除裸量词字符类——
        // 根治「完成项目书」剥掉「完成」后又把「项目书」的「项」误当量词删成「目书」，以及「去门口」→「口」等同类残缺。
        val leadRegex = Regex(
            "^(?:请|麻烦你?|帮我|帮忙|我想要?|我需要去?|我要去?|需要|想要|要|得|必须|记得|别忘了?|不要忘了|提醒我|然后|接着|另外|还有|以及|顺便|先去|去|来|在家|在|于|到|截止到?|截至|关于|前|以内|内|后|之前|以前|以后|之后|把时间定在|时间定在|定在|安排在|的时候|时候|的话|的|话|晚上|早上|上午|下午|中午|凌晨|我|有(?:一(?:个|场|次|节|项|件|份|门|堂)|[个场次节项件份门])|开(?:一个|一场|一次|个|场)(?=\\S)|举行|举办|参加|参与|完成|做完|写完|弄完|考(?![研公雅思托福])(?=\\S{2,})|交(?:一下|掉)?(?=\\S{3,})|上交|提交|写|做|背|看|读|复习|预习|准备|一(?:篇|张|本|套|道|期)|关于|这个|那个|这些|那些|一下|呃|嗯|额(?=\\s)|就是|那么|一(?:个|场|份|次|节|项|件|门|堂))+" )
        var guard = 0
        while (guard++ < 16) {
            s = s.trimStart { it.isWhitespace() || it == '，' || it == ',' || it == '、' || it == '：' || it == ':' }
            val next = s.replaceFirst(leadRegex, "")
            if (next == s) break
            s = next
        }
        // 日期词后残余的单字「晚」与句尾数量词（两张/三份）不进标题；「清单列一下」归一为「清单」
        s = s.replace("清单列", "清单").trim()
        if (s.length >= 3 && s.startsWith("晚") && !s.startsWith("晚会")) s = s.removePrefix("晚")
        s = s.replace(Regex("(?:一|两|二|三|四|五|六|几|\\d+)\\s*(?:张|份|个|本|件|套)$"), "").trim()
        s = s.replace(Regex("((?:清单|列表|材料|报告|论文|方案|稿件))(?:列|写|做|改|过|发)$"), "$1")
        // 时间「十点整」残余的「整」不进标题
        if (segment.contains("点整") && s.trimStart().startsWith("整")) s = s.trimStart().removePrefix("整")
        // 主谓剥离后再处理一次「把…完成」外壳（前面可能还挂着「我需要」）
        s = s.replace(Regex("^\\s*[把将]\\s*(.+?)\\s*(?:完成|做完|写完|做好|搞定|提交|上交|交掉|复习完|改完|背完|写|做|背)(?:一下|好|掉|了吧?)?\\s*$"), "$1 ")
        // v2.9.1：「把论文投出去」→「论文投出去」；但「把材料交给学委 / 把任务告知某人」保留「把」字句式
        if (!Regex("交给|告知|通知|发给|转给|递给|送给|寄给|归还给|分给|留给|告诉|转告|汇报给").containsMatchIn(s)) {
            s = s.replace(Regex("^\\s*[把将]\\s*(?=[\\u4e00-\\u9fa5A-Za-z0-9])"), " ")
        }
        // 句尾动词残留：「物理作业完成」「物理作业做完」→「物理作业」
        s = s.replace(Regex("(?:(?:要写|要交|要背|要做|要完成|要复习|没写|没做|完成|做完|写完|做好|弄完|搞定|交掉|提交|上交|发掉|背完|看完|复习完|改完|处理完|准备好|全部|统统)(?:一下|好|掉|了吧?)?|改一下|改下|弄一下|搞一下|处理一下|整理一下|看一下|写一下|做一下|背一下)\\s*$"), " ")
        // 「开一个组会」去掉「开一个」后若只剩「会」则保留原词由 leadRegex 处理
        s = s.replace(Regex("^[，,、：:\\s]+|[，,、：:\\s]+$"), "")
        // 去口语词 / 量词 / 逗号，「实验室的会议」→「实验室会议」；标题里不该出现逗号
        s = s.replace(Regex("([\\u4e00-\\u9fa5A-Za-z0-9])的(?=(?:最新|期末|期中|课后|课堂|会议|考试|作业|任务|组会|测验|课程|答辩|汇报|实验|讲座|论文|报告|综述|习题|练习|笔记|PPT|ppt))"), "$1")
        s = s.replace(Regex("[，,]"), "、")
        s = s.replace(Regex("(?:呃|嗯|那个|这个|然后|就是|那么|一下)"), " ")
        s = s.replace(Regex("([把将])\\s+"), "$1")
        s = s.replace(Regex("\\s+"), " ").trim()
        s = s.trim('，', ',', '、', '：', ':', '。', '；', ';', '-', '—', ' ')
        if (s.isNotBlank()) return finalizeTitle(s, type)
        // 兜底：先剥日期/时间短语与前置介词再清洗，不再把整句原文当标题（会把两件事并成一条）
        var base = " $segment "
        if (!datePhrase.isNullOrBlank()) base = base.replaceFirst(datePhrase, " ")
        if (!timePhrase.isNullOrBlank()) base = base.replaceFirst(timePhrase, " ")
        base = base.replace(DURATION_REGEX, " ")
        base = base.trim().trimStart('，', ',', '、', '：', ':', '。', '；', ';')
        base = base.replace(Regex("^(?:在|于|去|到)\\s*"), "")
        val fb = finalizeTitle(base, type)
        return fb.ifBlank { finalizeTitle(segment, type).ifBlank { segment.trim() } }
    }

    private val TITLE_KW = listOf("实验报告","课程论文","课后习题","读书笔记","文献综述","作业","习题","练习","报告","论文","综述","笔记","试卷","组会","会议","考试","测验","小测","答辩","课设","大作业","慕课","网课","实验","课程")
    private val TITLE_HEAD = Regex("^(?:(?:老师|导师|教授|班主任|辅导员)(?:今天|昨天|刚刚?|上午|下午|晚上)?(?:布置|留|发|安排|要求)的?|(?:今天|昨天|明天|今晚|这周|本周|这学期|本学期|最近)(?:的|要|需要)?|所有|全部|一(?:个|篇|份|张|本|套|道|章|节)|关于|有关|最新|新的|这次的|这次)+")

    /** v2.1：标题必须是干净的短名词短语——去所有标点符号、去修饰语、超长时保留含核心关键词的尾段（最多 18 字）。 */
    internal fun finalizeTitle(raw: String, type: TaskType? = null): String {
        var s: String = raw.replace(Regex("^给([\\u4e00-\\u9fa5]{1,6}?)过(生日|纪念日|周年|节日)"), "$1$2")
        if (type == TaskType.TASK) {
            // 普通任务（如「买牛奶、鸡蛋、面包」）保留顿号分隔，其他符号换成空格
            s = s.replace(Regex("[，,、；;]+"), "、").replace(Regex("[。.!！？?：:…·\"'“”‘’（）()【】\\[\\]《》<>\\-—~～/+|]+"), " ").replace(Regex("、+"), "、").trim('、', ' ')
        } else {
            s = s.replace(Regex("[^\\u4e00-\\u9fa5A-Za-z0-9]+"), " ").trim()
        }
        repeat(4) { s = s.replace(Regex("([\\u4e00-\\u9fa5])\\s+([\\u4e00-\\u9fa5])"), "$1$2") }
        s = s.replace(Regex("\\s+"), " ")
        s = s.replace("有有", "有").replace("的的", "的")
        // 词性清洗：口水词 / 量词 / 「开…会」外壳（带一下耳机→带耳机，一场物理考试→物理考试，要开实验室组会→实验室组会）
        s = FILLER_IN_TITLE.replace(s, " ")
        s = KAI_LEAD_RE.replaceFirst(s, "")
        repeat(4) { s = s.replace(Regex("([\\u4e00-\\u9fa5])\\s+([\\u4e00-\\u9fa5])"), "$1$2") }
        s = s.replace(Regex("\\s+"), " ").trim()
        s = s.replace(Regex("[吧呀啊嘛哦哈啦]+$"), "").trim()
        repeat(6) { val n = s.replace(TITLE_HEAD, ""); if (n == s || n.isEmpty()) return@repeat; s = n }
        s = s.replace(Regex("^有(?![机关效趣用名利些点])(?=[\\u4e00-\\u9fa5]{2,})"), "")
        val max = 18
        if (s.length > max && type != TaskType.TASK) {
            var cut = -1
            for (kw in TITLE_KW) { val at = s.lastIndexOf(kw); if (at >= 0) { val e = at + kw.length; if (cut < 0 || e > cut) cut = e } }
            s = if (cut > 0) s.substring(maxOf(0, cut - max), cut).replace(TITLE_HEAD, "") else s.substring(0, max)
        }
        s = s.trim().trimStart('的').trimEnd('的', '和', '与', '及').trim()
        return s.ifBlank { raw.trim() }
    }

    // ------------------------------------------------------------------ 组装任务

    internal fun buildTask(
        segment: String,
        date: LocalDate,
        datePhrase: String?,
        inherited: Boolean,
        rawFull: String,
        today: LocalDate,
        serial: Int,
        createdAt: Long
    ): TaskItem? {
        val seg = segment.trim()
        if (seg.isBlank()) return null
        val typeResult = classify(seg)
        val deadline = deadlineRegex.containsMatchIn(seg)
        val timeMatch = parseTime(seg, typeResult.type, deadline)
        val range = parseTimeRange(seg)
        val duration = parseDuration(seg)
        // 没有写起止区间时，用「为时 X 小时」推出结束时间；跨天时长只算天数不推钟点
        val dayDur: Int = if (duration != null && duration.first >= 1440) (duration.first + 720) / 1440 else 0
        val endTime: java.time.LocalTime? = range?.end
            ?: if (duration != null && timeMatch.time != null && dayDur == 0) timeMatch.time!!.plusMinutes(duration.first.toLong()) else null
        val periodWin = if (!timeMatch.clock && !deadline && range == null && duration == null) PeriodWindows.windowForPhrase(timeMatch.phrase) ?: PeriodWindows.windowForText(seg) else null
        val effStartTime = periodWin?.start ?: timeMatch.time
        val effEndTime = endTime ?: periodWin?.end
        val title = cleanTitle(seg, datePhrase, timeMatch.phrase, typeResult.type)
        val obj = extractObject(seg, title)

        val dateKnown = datePhrase != null
        // v2.9.1：置信度按「日期 / 时刻 / 类型 / 标题干净度 / 时间模糊度」多项加减，不再一律 90+
        var score = 45
        score += when {
            dateKnown && timeMatch.clock -> 34
            dateKnown -> 28
            inherited -> 15
            else -> 0
        }
        score += when {
            typeResult.hits.size >= 2 -> 17
            typeResult.hits.size == 1 -> 12
            else -> 0
        }
        val vagueDate = datePhrase != null && VAGUE_DATE_RE.containsMatchIn(datePhrase)
        val recurring = Regex("每周|每星期|每月|每天|每日|每晚|每早").containsMatchIn(seg)
        // 标题质量：像一句没洗完的话 / 只是空闲陈述 / 被原句兜底 → 大幅扣分
        val residual = Regex("(?:没有什么事|没什么事|没啥事|没什么安排|没事|没有事|但是|不过|可是|然后|那个|这个|啥|弄一下|搞一下|不用管)").containsMatchIn(title)
        val cleanEnough = title.length in 2..18 && !residual && !title.contains("，") && !title.contains(",")
        score += if (cleanEnough) 10 else -24
        if (vagueDate) score -= 12
        if (recurring) score -= 12
        if (seg.contains("，") || seg.contains(",")) score -= 6
        // 句中夹带「记得带…」这类提醒子句，被并进标题 → 多意图，降低置信度提示核对
        if (Regex("(?:记得|别忘了?|不要忘了|提醒我)").containsMatchIn(seg.trim().removePrefix("记得")) && !seg.trim().startsWith("记得提醒我")) score -= 26
        if (title.isBlank() || title == seg) score -= 18
        val confidence = score.coerceIn(32, 98)

        val note = buildString {
            when {
                !dateKnown && !inherited -> append("未发现时间词，已默认排到今天，可点击调整")
                inherited -> append("承接上一项的时间表达")
                vagueDate -> append("时间表达较模糊（「").append(datePhrase).append("」），已按 ")
                    .append("${date.monthValue}月${date.dayOfMonth}日").append(" 排期，请核对")
            }
            if (vagueDate && datePhrase != null && datePhrase.contains("周末")) {
                append("；「周末」按周日安排，如指周六请点开修改")
            }
            // 终点保留在备注里，界面上显示为「08:00–10:00」
            if (effEndTime != null && effStartTime != null) {
                if (isNotEmpty()) append("；")
                append("时段 ").append(String.format(java.util.Locale.US, "%02d:%02d", effStartTime.hour, effStartTime.minute)).append("–").append(String.format(java.util.Locale.US, "%02d:%02d", effEndTime.hour, effEndTime.minute))
                if (periodWin != null && timeMatch.phrase != null) append("（按「").append(periodWin.displayLabel).append("」常见时段窗口，非精确钟点）")
            }
            if (dayDur > 0) {
                if (isNotEmpty()) append("；")
                append("共 ").append(dayDur).append(" 天（至 ").append(date.plusDays((dayDur - 1).toLong())).append("）")
            }
            // v2.9.1：没有具体时刻 → 设为全天并提醒补充（所有类型都提示，不只会议/考试）
            if (timeMatch.time == null && !deadline && dayDur == 0) {
                if (isNotEmpty()) append("；")
                append("未说明具体时刻，已按全天安排，可点开补充")
            }
            if (recurring) {
                if (isNotEmpty()) append("；")
                append("重复安排暂按最近一次排期，请核对")
            }
            if (confidence < 70) {
                if (isNotEmpty()) append("；")
                append("置信度较低，请核对标题与时间")
            }
        }
        val remindMinutes = when (typeResult.type) {
            TaskType.MEETING -> 30
            TaskType.EXAM -> 60
            TaskType.HOMEWORK -> 60
            else -> 30
        }
        return TaskItem(
            id = TaskStore.newId(),
            title = com.zhaoxi.app.data.TitleRefiner.refineSmart(title, obj).let { rt -> if (seg.contains("点整") && rt.startsWith("整")) rt.removePrefix("整") else rt },
            type = typeResult.type,
            date = date.toString(),
            time = effStartTime?.toString()?.take(5),
            isDeadline = deadline,
            objectName = obj,
            raw = rawFull,
            rawSegment = seg,
            timePhrase = timeMatch.phrase,
            datePhrase = datePhrase,
            typePhrase = typeResult.hits.firstOrNull(),
            typeReason = typeResult.reason,
            confidence = confidence,
            done = false,
            createdAt = createdAt,
            remindMinutes = remindMinutes,
            advanceRemindMins = com.zhaoxi.app.data.AdvanceReminders.parseFromText(seg),
            note = note,
            source = "smart",
            explicitDate = dateKnown || inherited,
            itemKind = if (periodWin != null) com.zhaoxi.app.data.ProcessSchedule.KIND_TASK else com.zhaoxi.app.data.ProcessSchedule.classifyKind(
                typeResult.type, effStartTime?.toString()?.take(5), effEndTime?.toString()?.take(5),
                range != null || (duration != null && dayDur == 0), deadline, seg
            ),
            endTime = effEndTime?.toString()?.take(5)
        )
    }
}
