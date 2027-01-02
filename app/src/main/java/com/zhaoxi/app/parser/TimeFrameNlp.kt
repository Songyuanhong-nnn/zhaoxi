package com.zhaoxi.app.parser

import com.zhaoxi.app.data.AdvanceReminders
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import java.time.LocalDate
import java.time.LocalTime

/**
 * 时间框架 NLP 引擎（纯本地 Kotlin，零联网保护个人隐私；不靠逗号/句号切任务，不靠符号粘连标题）。
 * 状态块屏蔽 + TimeFrame（大概时间+具体时间合框）+ 一对一语义配对 + buildTask 字段构造 + 去过程话术 note。
 */
object TimeFrameNlp {

    data class TimeFrame(
        val startIdx: Int,
        val endIdx: Int,
        val rawText: String,
        val timeExpr: String,
        val date: LocalDate,
        val approxLabel: String,
        val time: LocalTime?,
        val endTime: LocalTime?,
        val hasExactClock: Boolean,
        val datePhrase: String?,
        val explicitDate: Boolean
    )

    data class ContentSpan(val startIdx: Int, val endIdx: Int, val text: String)

    private data class Lexeme(val s: Int, val e: Int, val kind: String, val phrase: String)

    private val PERIOD_WORDS = listOf("今晚", "明晚", "今早", "明早", "凌晨", "早上", "早晨", "清晨", "上午", "中午", "下午", "傍晚", "晚上", "夜里", "晚间", "睡前")
    private val PERIOD_RE = Regex("(${PERIOD_WORDS.joinToString("|")})")
    private const val P_WORD = "(?:凌晨|早上|早晨|清晨|上午|中午|下午|傍晚|晚上|夜里|晚间)"
    private const val P_POINT = "\\d{1,2}(?:[:：]\\d{2}|[点时](?:半|\\d{1,2}分?|一刻|三刻)?)"
    private val RANGE_RE = Regex("(?:$P_WORD\\s*)?$P_POINT\\s*(?:到|至|—|–|~|～|－|-)\\s*(?:$P_WORD\\s*)?$P_POINT(?:\\s*(?:之前|以前|前))?")
    private val CLOCK_RE = Regex("(?:$P_WORD\\s*)?$P_POINT(?:\\s*(?:之前|以前|前))?")

    private val DAY_SEQ = "(?:(?:今天|今晚|明天|明晚|后天|大后天|明后天|周[一二三四五六日天]|星期[一二三四五六日天]|周天|\\d{1,2}月\\d{1,2}[日号])(?:[、，,\\s]+)?)+"
    private val STATUS_RES = listOf(
        Regex("""$DAY_SEQ?(?:我)?(?:很|有点|太|好|非常|挺)?(?:累|困|烦|疲惫|无聊|饿|渴|烦躁)(?:了|死)?"""),
        Regex("$DAY_SEQ(?:的)?(?:是)?(?:放假|休假|休息|歇)(?:[一二两几\\d半]+天|一天|一下)?(?:了|啦|呢|吧|啊)?(?:的)?"),
        Regex("(?:(?:今天|明天|后天|今晚|明晚)(?:上午|下午|晚上)?|(?:上午|下午|晚上))(?:都)?(?:没有什么事|没什么事|没啥事|没事|没事儿|没有事|没有什么安排|没什么安排|没啥安排|没有安排|没安排)(?:了)?"),
        Regex("(?:是)?(?:放假|休假|休息|歇)(?:[一二两几\\d半]+天|一天|一下)?(?:了|啦|呢|吧|啊)?(?:的)?"),
        Regex("(?:没有什么事|没什么事|没啥事|没事|没事儿|没有事|没有什么安排|没什么安排|没啥安排|没有安排|没安排|没有啥安排)(?:了|啦|呢|吧)?"),
        Regex("(?:$DAY_SEQ)?(?:先)?(?:不用管|别管|不用处理)(?:了)?"),
        Regex("(?:别|不要|先别)(?:再)?拖(?:到|至)[^，,。；;！!]{0,8}")
    )

    private val HARD_BOUNDARY_RE = Regex("但是|不过|可是|然而")
    private val STRONG_SPLIT_RE = Regex("(?:然后|接着|随后|再然后|另外|再有就是|还有就是|并且|记得提醒我|记得提醒|请记得|顺便提醒|别忘了|别忘|记得|每天(?=背|读|练|学))")
    private val WEAK_CONNECTOR_RE = Regex("^[\\s，,、·]*(?:的|在)?[\\s，,、·]*$")

    private val LEAD_TRIM = Regex("^[\\s，,、：:；;。]+")
    private val TRAIL_TRIM = Regex("[\\s，,、。；;：:!！?？]+$")
    private val LEAD_CONNECTOR = Regex("^(?:然后|接着|还有|并且|而且|再)+")
    private val TAIL_PARTICLE = Regex("(?:呢|吧|啊|呀|嘛|哈)+$")
    private val EMO_STATUS_RE = Regex("^(?:我)?(?:今天|明天|后天|最近|现在)?(?:很|有点|太|好|非常|挺)?(?:累|困|烦|疲惫|无聊|饿|渴|忙|辛苦|烦躁)(?:了|死)?$")
    private val FILLER_CONTENT_RE = Regex("^(?:好的?|行|可以|那个|这个|嗯|哦|对|是的?|没事|算了|不用了?|谢谢|没问题|知道了|收到|顺便|这样|那样)+$")

    private val PROCESS_NOTE_PREFIXES = listOf(
        "未说明", "置信", "未发现", "已默认", "承接", "时间表达较模糊", "口语转折", "周末按", "重复安排", "如指周六", "请核对", "请补充"
    )

    private fun isHan(c: Char): Boolean = c in '\u4e00'..'\u9fa5'

    fun parse(input: String, today: LocalDate = LocalDate.now(), nowHour: Int = LocalTime.now().hour): List<TaskItem> {
        val original = input.trim()
        if (original.isBlank()) return emptyList()
        val relShift = if (nowHour in 0..3) -1 else 0
        val denoised = SmartParser.stripSpeechFillers(original)
        if (denoised.isBlank()) return emptyList()
        val normalized = SmartParser.normalizeNumbers(denoised).replace(Regex("""还有\s*(\d+)\s*天(?!\s*后)"""), "$1天后")
        val sentences = SmartParser.preprocessColloquial(normalized, today, relShift)

        val out = ArrayList<TaskItem>()
        var serial = 0
        val nowMs = System.currentTimeMillis()
        val seenKeys = HashSet<String>()
        for (sen in sentences) {
            for (item in processSentence(sen, today, relShift, nowHour, original) { serial++ }) {
                val k = "${item.title}|${item.date}|${item.time}|${item.type}"
                if (seenKeys.add(k)) out.add(item.copy(createdAt = nowMs + out.size))
            }
        }
        return out
    }

    private fun processSentence(
        text: String,
        today: LocalDate,
        relShift: Int,
        nowHour: Int,
        original: String,
        nextSerial: () -> Int
    ): List<TaskItem> {
        val n = text.length
        if (n == 0) return emptyList()
        val masked = BooleanArray(n) { false }
        val hardPos = BooleanArray(n) { false }

        for (m in HARD_BOUNDARY_RE.findAll(text)) {
            for (k in m.range) { hardPos[k] = true; masked[k] = true }
        }
        fun crossesHard(a: Int, b: Int): Boolean {
            val s = a.coerceIn(0, n - 1)
            val e = b.coerceIn(0, n)
            for (k in minOf(s, e) until maxOf(s, e)) if (hardPos[k]) return true
            return false
        }

        // 1. 状态块屏蔽
        for (rx in STATUS_RES) {
            for (m in rx.findAll(text)) {
                if (m.range.first >= n || m.range.last >= n) continue
                var ok = true
                for (k in m.range) if (masked[k]) { ok = false; break }
                if (ok) for (k in m.range) masked[k] = true
            }
        }

        // 2. 时间原子扫描
        val lexemes = ArrayList<Lexeme>()
        val taken = BooleanArray(n) { false }
        fun free(s: Int, e: Int): Boolean {
            if (s < 0 || e > n || s >= e) return false
            for (k in s until e) if (masked[k] || taken[k]) return false
            return true
        }

        val dateCands = SmartParser.dateCandidates(text, today, relShift).sortedWith(compareBy({ it.index }, { -it.phrase.length }))
        for (dc in dateCands) {
            val s = dc.index; val e = (dc.index + dc.phrase.length).coerceAtMost(n)
                val isAttrDate = s > 0 && isHan(text[s - 1]) && text[s - 1] !in "了过在到往从自" &&
                run {
                    val after = text.substring(e).take(14)
                    val deAt = after.indexOf('的')
                    val cleanHead = !after.take(2).any { it in "，,。；; " }
                    val modifierHead = Regex("^(?:布置|发|通知|给|写|做|讲|定|预约|约|开会|上课|考试|用)").containsMatchIn(after)
                    (deAt in 0..12 && cleanHead && (modifierHead || after.take(deAt.coerceAtLeast(0)).contains("开会")))
                }
            if (isAttrDate) continue
            if (free(s, e)) {
                for (k in s until e) taken[k] = true
                lexemes.add(Lexeme(s, e, "DATE", dc.phrase))
            }
        }
        for (pair in listOf(RANGE_RE to "RANGE", CLOCK_RE to "CLOCK")) {
            for (m in pair.first.findAll(text)) {
                val s = m.range.first; val e = m.range.last + 1
                if (free(s, e)) {
                    for (k in s until e) taken[k] = true
                    lexemes.add(Lexeme(s, e, pair.second, m.value.trim()))
                }
            }
        }
        for (m in PERIOD_RE.findAll(text)) {
            val s = m.range.first; val e = m.range.last + 1
            if (free(s, e)) {
                for (k in s until e) taken[k] = true
                lexemes.add(Lexeme(s, e, "PERIOD", m.value))
            }
        }

        // 3. 相邻原子合成 TimeFrame
        val sortedLex = lexemes.sortedBy { it.s }
        val groups = ArrayList<MutableList<Lexeme>>()
        for (lx in sortedLex) {
            val lastG = groups.lastOrNull()
            if (lastG != null) {
                val prev = lastG.last()
                val between = text.substring(prev.e, lx.s)
                val bClean = between.replace(Regex("[\\s，,、·]"), "")
                val bridgeOnly = bClean.isEmpty() || bClean.matches(Regex("^(?:的|在|我需要在|我需要|需要|我要|我要在|我想|我想在|想在|要|得|的话){1,3}$"))
                val weak = bridgeOnly && !crossesHard(prev.e, lx.s)
                val bothDatesDiff = prev.kind == "DATE" && lx.kind == "DATE"
                val twoClocks = (prev.kind == "CLOCK" || prev.kind == "RANGE") && (lx.kind == "CLOCK" || lx.kind == "RANGE")
                if (weak && !bothDatesDiff && !twoClocks) { lastG.add(lx); continue }
            }
            groups.add(mutableListOf(lx))
        }

        val timeFrames = ArrayList<TimeFrame>()
        var prevDate: LocalDate? = null
        for (g in groups) {
            val s = g.first().s
            var e = g.last().e
            val sufRe = Regex("^(?:[，,、\\s]*)(?:之前|以前|前|开始上课|开始|(?:是)?为时\\s*\\d+(?:\\s*个)?(?:半小时|小时|分钟|钟头|天)|持续\\s*\\d+\\s*天)")
            var guardSuf = 0
            while (guardSuf++ < 4) {
                val mS = sufRe.find(text.substring(e)) ?: break
                val absStart = e + mS.value.takeWhile { it in "，,、 \t" }.length
                val absEnd = e + mS.value.length
                if (!free(absStart, absEnd)) break
                for (k in absStart until absEnd) taken[k] = true
                e = absEnd
            }
            val rawSpanFull = text.substring(s, e)
            val cleanSpan = rawSpanFull.replace(Regex("我需要在|我需要|我要在|我要|我想在|想在|的话|[，,、\\s]"), "").trim('的')
            val dm = SmartParser.parseDate(cleanSpan, today, relShift)
            val date = dm?.date ?: prevDate ?: today
            val explicitDate = dm != null
            val datePhrase = dm?.phrase
            val tm = SmartParser.parseTime(cleanSpan, TaskType.TASK, false)
            val range = SmartParser.parseTimeRange(cleanSpan)
            val endTime = range?.end
            val hasExactClock = tm.clock && tm.time != null
            val approx = buildApproxLabel(g, g.firstOrNull { it.kind == "DATE" }?.phrase, cleanSpan, tm.time, nowHour)
            timeFrames.add(TimeFrame(s, e, cleanSpan, cleanSpan.replace("开始上课", "").replace("开始", ""), date, approx, tm.time, endTime, hasExactClock, datePhrase, explicitDate))
            prevDate = date
        }
        for (tf in timeFrames) {
            for (k in tf.startIdx until tf.endIdx.coerceAtMost(n)) masked[k] = true
        }

        // 4. 内容块抽取
        val contents = ArrayList<ContentSpan>()
        var i = 0
        while (i < n) {
            while (i < n && masked[i]) i++
            if (i >= n) break
            val s = i
            while (i < n && !masked[i]) i++
            val chunk = text.substring(s, i)
            var last = 0
            for (m in STRONG_SPLIT_RE.findAll(chunk)) {
                if (m.range.first > last) addContentSpan(contents, s + last, s + m.range.first, chunk.substring(last, m.range.first))
                last = m.range.last + 1
            }
            if (last < chunk.length) addContentSpan(contents, s + last, s + chunk.length, chunk.substring(last))
        }
        if (contents.isEmpty()) return emptyList()

        // 5. 框架-内容配对
        data class Cand(val tfIdx: Int, val cIdx: Int, val gap: Int, val dirOrder: Int)
        val cands = ArrayList<Cand>()
        for (ti in timeFrames.indices) {
            val tf = timeFrames[ti]
            for (ci in contents.indices) {
                val c = contents[ci]
                if (crossesHard(tf.endIdx, c.startIdx) || crossesHard(tf.startIdx, c.endIdx)) continue
                val gapRaw = when {
                    tf.endIdx <= c.startIdx -> text.substring(tf.endIdx, c.startIdx)
                    c.endIdx <= tf.startIdx -> text.substring(c.endIdx, tf.startIdx)
                    else -> ""
                }
                // 时间与内容之间隔着「放假/休息/没事」状态块时禁止配对（悬空时段不得跨状态块抢任务）
                if (Regex("放假|休假|休息|没事|不用管|没啥安排").containsMatchIn(gapRaw)) continue
                val gapReal = gapRaw.count { !it.isWhitespace() && it !in "，,、。；;：:·" }
                if (gapReal > 22) continue
                cands.add(Cand(ti, ci, gapReal, if (tf.endIdx <= c.startIdx) 0 else 1))
            }
        }
        cands.sortWith(compareBy({ it.gap }, { it.dirOrder }))
        val tfUsed = BooleanArray(timeFrames.size)
        val cUsed = IntArray(contents.size) { -1 }
        for (cd in cands) {
            if (!tfUsed[cd.tfIdx] && cUsed[cd.cIdx] == -1) { tfUsed[cd.tfIdx] = true; cUsed[cd.cIdx] = cd.tfIdx }
        }

        // 5b. 时间框架互补合并：把同一任务附近未认领的「显式日期锚点」或「具体时间框架」合成同一个 TimeFrame（不跨硬边界）
        for (ci in contents.indices) {
            var guard = 0
            while (guard++ < 3) {
                val ti = cUsed[ci]
                if (ti == -1) break
                val base = timeFrames[ti]
                val c = contents[ci]
                // 需要补什么：若缺显式日期，找前面/附近的显式日期锚点；若缺精确时刻，找附近的精确时刻框架
                val needDate = base.datePhrase == null && !base.explicitDate
                val needClock = !base.hasExactClock
                if (!needDate && !needClock) break
                val candidates = (0 until tfUsed.size).filter { j -> !tfUsed[j] }.mapNotNull { j ->
                    val t2 = timeFrames[j]
                    val suppliesDate = needDate && t2.explicitDate && t2.datePhrase != null
                    val suppliesClock = needClock && t2.hasExactClock
                    if (!suppliesDate && !suppliesClock) return@mapNotNull null
                    // 严禁合并不同日期的显式时间框架（如「今天晚上」与「后天的下午1点~4点」）
                    if (t2.explicitDate && base.datePhrase != null && t2.date != base.date) return@mapNotNull null
                    // 严禁时段冲突（晚上 vs 下午）
                    val basePeriod = listOf("晚上", "下午", "上午", "中午", "凌晨").firstOrNull { base.approxLabel.contains(it) }
                    val t2Period = listOf("晚上", "下午", "上午", "中午", "凌晨").firstOrNull { t2.approxLabel.contains(it) }
                    if (basePeriod != null && t2Period != null && basePeriod != t2Period) return@mapNotNull null
                    val gapRaw = when {
                        t2.endIdx <= c.startIdx -> text.substring(t2.endIdx, c.startIdx)
                        c.endIdx <= t2.startIdx -> text.substring(c.endIdx, t2.startIdx)
                        else -> return@mapNotNull null
                    }
                    if (Regex("放假|休假|休息|没事|不用管|没啥安排").containsMatchIn(gapRaw)) return@mapNotNull null
                    if (crossesHard(t2.startIdx, c.endIdx) || crossesHard(t2.endIdx, c.startIdx)) return@mapNotNull null
                    // 两个合并对象之间（或到内容之间）不能隔着其它未参与合并的时间框架，防止跨框架错抢日期
                    val segA = minOf(t2.endIdx, base.startIdx)
                    val segB = maxOf(t2.startIdx, base.endIdx)
                    if (segB > segA) {
                        val intervening = timeFrames.filterIndexed { k, mid -> k != ti && k != j && mid.startIdx >= segA && mid.endIdx <= segB }
                        if (intervening.isNotEmpty()) return@mapNotNull null
                    }
                    val gr = gapRaw.count { !it.isWhitespace() && it !in "，,、。；;：:·" }
                    if (gr > 16) return@mapNotNull null
                    Triple(j, gr + (if (suppliesDate) 1 else 0), t2)
                }.sortedBy { it.second }
                if (candidates.isEmpty()) break
                val (j, _, t2) = candidates.first()
                // 合成 TimeFrame：日期取显式日期方，时刻取精确时刻方
                val useDateFromT2 = t2.datePhrase != null && (base.datePhrase == null)
                val mergedDate = if (useDateFromT2) t2.date else base.date
                val mergedDatePhrase = if (useDateFromT2) t2.datePhrase else base.datePhrase
                val mergedApprox = t2.approxLabel.takeIf { t2.explicitDate && base.approxLabel !in t2.approxLabel }?.let { if (t2.hasExactClock) base.approxLabel + t2.approxLabel else t2.approxLabel } ?: base.approxLabel
                val clockSource = if (t2.hasExactClock) t2 else base
                // timeExpr 构造：保留 clockSource 的原始时间原文并前置显式日期（若 clockSource 自身不含日期）
                val rawClockBase = (RANGE_RE.find(clockSource.rawText)?.value ?: CLOCK_RE.find(clockSource.rawText)?.value ?: clockSource.rawText).trim()
                val durPart = Regex("""(?:为时|持续)\s*\d+(?:\.\d+)?(?:\s*个)?(?:半小时|小时|分钟|钟头|天)""").find(clockSource.rawText)?.value
                val rawClock0 = if (durPart != null && rawClockBase.contains(durPart).not()) rawClockBase + durPart else rawClockBase
                val hasPerInRaw = Regex("凌晨|早上|上午|中午|下午|晚上|傍晚|明晚|今晚").containsMatchIn(rawClock0)
                val clockRawClean = if (!hasPerInRaw && !base.hasExactClock) {
                    val pSuffix = when { base.approxLabel.endsWith("晚上") || base.approxLabel.endsWith("今晚") || base.approxLabel.endsWith("明晚") -> "晚上"; base.approxLabel.endsWith("下午") -> "下午"; base.approxLabel.endsWith("上午") -> "上午"; else -> "" }
                    if (pSuffix.isNotBlank()) pSuffix + rawClock0 else rawClock0
                } else rawClock0
                val hasDateInClockRaw = clockRawClean.any { it == '月' || it == '周' || it == '星' || clockRawClean.contains("今天") || clockRawClean.contains("明天") || clockRawClean.contains("后天") }
                val datePrefixForExpr = when {
                    hasDateInClockRaw -> ""
                    useDateFromT2 && t2.datePhrase != null -> t2.datePhrase
                    !useDateFromT2 && base.datePhrase != null -> base.datePhrase
                    else -> ""
                }
                // 去掉 clockRaw 尾部的开始/之前供 approx，但 timeExpr 保留原时长后缀给 buildTask 解析 duration
                val expr = (datePrefixForExpr + clockRawClean).replace("开始", "开始")
                val tm = SmartParser.parseTime(expr, TaskType.TASK, false)
                val rg = SmartParser.parseTimeRange(expr)
                val mergedTf = TimeFrame(
                    minOf(base.startIdx, t2.startIdx), maxOf(base.endIdx, t2.endIdx), expr, expr,
                    mergedDate, if (useDateFromT2 && !t2.hasExactClock) t2.approxLabel else (if (base.explicitDate || base.approxLabel.isNotBlank()) base.approxLabel else mergedDatePhrase.orEmpty()),
                    tm.time, rg?.end, tm.clock && tm.time != null, mergedDatePhrase, mergedDatePhrase != null
                )
                timeFrames.add(mergedTf)
                tfUsed[j] = true; tfUsed[ti] = true
                cUsed[ci] = timeFrames.size - 1
            }
        }

        val out = ArrayList<TaskItem>()
        for (ci in contents.indices) {
            val c = contents[ci]
            val assigned = cUsed[ci]
            val inherited = assigned == -1
            var inheritedClock: String? = null
            val frame: TimeFrame = if (!inherited) {
                timeFrames[assigned]
            } else {
                val prev = timeFrames.filter { it.endIdx <= c.startIdx && !crossesHard(it.endIdx, c.startIdx) }.maxByOrNull { it.endIdx }
                if (prev != null) {
                    val isRemindLike = Regex("^(?:记得|提醒|帮我|顺便|带)").containsMatchIn(c.text)
                    inheritedClock = if (isRemindLike && prev.time != null) prev.time.toString().take(5) else null
                    TimeFrame(c.startIdx, c.startIdx, prev.approxLabel, prev.approxLabel, prev.date, prev.approxLabel, prev.time, prev.endTime, isRemindLike, prev.datePhrase, false)
                } else {
                    val approx = when (nowHour) { in 6..11 -> "上午"; in 12..17 -> "下午"; else -> "晚上" }
                    val hourDefault = when (nowHour) { in 6..11 -> 9; in 12..17 -> 14; else -> 20 }
                    TimeFrame(c.startIdx, c.startIdx, approx, approx, today, approx, LocalTime.of(hourDefault, 0), null, false, null, false)
                }
            }

            val cClean = c.text.replace(Regex("(?:是|为)$"), "").trim()
            // 纯收件人短句（如「十点前发我」「交给学委」无独立宾语）不拆成垃圾任务
            if (cClean.matches(Regex("^(?:发|交|给|送|递)(?:我|你|他|她|大家)$"))) continue
            val segForBuild = if (!inherited) (frame.timeExpr + cClean).trim() else cClean
            val built = SmartParser.buildTask(
                segment = segForBuild,
                date = frame.date,
                datePhrase = frame.datePhrase,
                inherited = inherited || !frame.explicitDate,
                rawFull = original.take(240),
                today = today,
                serial = nextSerial(),
                createdAt = System.currentTimeMillis()
            ) ?: continue

            var title = built.title.removePrefix("开始").trim(' ', '，', ',', '、', '的')
            if (title.contains("，") || title.contains(",")) title = title.split(Regex("[，,]")).firstOrNull { it.length >= 2 } ?: title.replace("，", "").replace(",", "")
            if (title.isBlank() || Regex("^(?:是|在|的|了|假|事|休息|放假|完成|弄)$").matches(title)) continue

            val noteParts = ArrayList<String>()
            built.note.split("；").map { it.trim() }.forEach { part ->
                if (part.isBlank()) return@forEach
                if (PROCESS_NOTE_PREFIXES.none { part.contains(it) } && (part.startsWith("时段") || part.contains("天（至") || Regex("^共 \\d+ 天").matches(part))) {
                    noteParts.add(part)
                }
            }
            if (frame.endTime != null && frame.time != null) {
                val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
                val spanStr = "时段 " + frame.time.format(fmt) + "–" + frame.endTime.format(fmt)
                if (noteParts.none { it.contains(frame.time.format(fmt) + "–") }) noteParts.add(spanStr)
            }

            var conf = built.confidence
            if (Regex("没什么事|没有什么事|没啥事|不过|但是|可是|那个啥").containsMatchIn(original)) conf = minOf(conf, 65)
            if (Regex("""(^|\s)那个(\s|$)""").containsMatchIn(original)) conf = minOf(conf, 60)
            if (Regex("""还有[一二三四五六七八九十\d]+天""").containsMatchIn(original) && !frame.hasExactClock) conf = minOf(conf, 65)
            if (Regex("^(?:把那个|这个)").containsMatchIn(c.text)) conf = minOf(conf, 60)
            if (Regex("每周|每星期|每天|每月|每晚|每早").containsMatchIn(original) || Regex("过几天|下周$|这周末|下周末|月底|月初").containsMatchIn(frame.approxLabel + built.datePhrase.orEmpty())) conf = minOf(conf, 82)
            if ((built.datePhrase.orEmpty().contains("周末") || frame.approxLabel.contains("周末")) && noteParts.none { it.contains("周日") }) noteParts.add("周日安排")
            val hmFmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
            val effTime = if (inherited) inheritedClock else built.time
            val effEnd = if (effTime != null && frame.endTime != null && frame.time?.format(hmFmt) == effTime) {
                frame.endTime.format(hmFmt)
            } else if (effTime != null) built.endTime else null
            val effKind = if (built.note.contains("常见时段窗口") || (inherited && effTime == null)) com.zhaoxi.app.data.ProcessSchedule.KIND_TASK
            else com.zhaoxi.app.data.ProcessSchedule.classifyKind(built.type, effTime, effEnd, frame.endTime != null, built.isDeadline, segForBuild)
            out.add(
                built.copy(
                    itemKind = effKind,
                    endTime = effEnd,
                    isDeadline = if (effKind == com.zhaoxi.app.data.ProcessSchedule.KIND_PROCESS) false else built.isDeadline,
                    confidence = conf.coerceIn(40, 98),
                    title = title,
                    objectName = SmartParser.extractObject(c.text, title),
                    date = frame.date.toString(),
                    time = if (inherited) inheritedClock else built.time,
                    timePhrase = frame.approxLabel,
                    datePhrase = frame.datePhrase ?: built.datePhrase,
                    explicitDate = frame.explicitDate,
                    note = noteParts.filter { it.isNotBlank() }.distinct().joinToString("；"),
                    advanceRemindMins = AdvanceReminders.parseFromText(original)
                )
            )
        }
        return out
    }

    private fun addContentSpan(list: MutableList<ContentSpan>, s: Int, e: Int, raw: String) {
        val firstNon = raw.indexOfFirst { !it.isWhitespace() && it !in "，,、：:；;。" }.let { if (it < 0) e - s else it }
        val clean = cleanMinimal(raw)
        if (clean.length < 2) return
        if (Regex("^(?:交给|发给|送给|递给)(?:导师|老师|学委|大家|同事|负责人)?(?:看|审|批|签字|确认)?$").matches(clean)) return
        if (FILLER_CONTENT_RE.matches(clean) || EMO_STATUS_RE.matches(clean)) return
        if (clean in listOf("开始", "结束", "截止")) return
        val hanCount = clean.count { isHan(it) }
        if (hanCount < 2) return
        if (clean.all { !isHan(it) && !it.isLetterOrDigit() }) return
        if (Regex("^(?:放假|休息|休假|是|假|闲)$").matches(clean)) return
        list.add(ContentSpan(s + firstNon, e, clean))
    }

    private fun cleanMinimal(raw: String): String {
        var s = LEAD_TRIM.replace(raw, "")
        var guard = 0
        var prev: String
        do {
            prev = s
            s = LEAD_CONNECTOR.replace(s, "")
            s = LEAD_TRIM.replace(s, "")
            s = TAIL_PARTICLE.replace(s, "")
            s = TRAIL_TRIM.replace(s, "")
        } while (s != prev && guard++ < 5)
        return s.trim()
    }

    private fun buildApproxLabel(g: List<Lexeme>, datePartRaw: String?, cleanSpan: String, time: LocalTime?, nowHour: Int): String {
        val d = datePartRaw?.let { dp ->
            if (dp.matches(Regex("\\d{4}年\\d{1,2}月\\d{1,2}[日号]?"))) {
                Regex("(\\d{1,2})月(\\d{1,2})").find(dp)?.let { "${it.groupValues[1]}月${it.groupValues[2]}日" } ?: dp
            } else dp
        } ?: ""
        var p = g.firstOrNull { it.kind == "PERIOD" }?.phrase
        if (p == null) p = PERIOD_WORDS.firstOrNull { it !in listOf("今晚", "明晚", "今早", "明早") && cleanSpan.contains(it) }
        if (d in listOf("今天", "明天") && p in listOf("晚上", "今晚", "明晚")) {
            if (d == "今天" && p in listOf("晚上", "今晚")) return "今晚"
            if (d == "明天" && p in listOf("晚上", "明晚")) return "明晚"
        }
        val base = buildString {
            append(d)
            if (p != null && !d.contains(p) && !p.contains(d)) append(p)
        }
        if (base.isNotBlank()) return base
        val h = time?.hour ?: nowHour
        return when (h) {
            in 5..8 -> "早上"
            in 9..11 -> "上午"
            12 -> "中午"
            in 13..17 -> "下午"
            else -> "晚上"
        }
    }
}
