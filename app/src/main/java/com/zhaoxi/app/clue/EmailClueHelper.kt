package com.zhaoxi.app.clue

import java.time.LocalDate

/**
 * 邮件线索的标题/正文组装、空泛标题识别与正文细节补全策略（纯 Kotlin，可直接 JVM 单测）。
 *
 * 核心规则（不改变非邮件 App 的严格行程筛选逻辑）：
 * 1. 标题有具体内容（如「12月30日14:00答辩会议室改到教学楼B-304」）→ 以标题为主进行本地/AI 智能拆解，正文用于补全地点、时间；
 * 2. 标题空泛或没意义（如「出来玩」「通知」「在吗」「hi」）→ 忽略原标题干扰，从通知展开正文 / MessagingStyle 消息 /
 *    可选 IMAP 拉取的信件正文中找具体时间、地点与事项，并拟出明确的新标题；
 * 3. 广告促销、验证码、账单噪声对所有来源（含邮件）一律一票否决，保持原有防打扰底线。
 */
object EmailClueHelper {

    data class EmailClueInput(
        val pkg: String,
        val subjectTitle: String,     // 邮件标题（若 android.title 更像发件人、subText 更像主题，会自动换正）
        val senderHint: String,       // 发件人提示（用于 IMAP 匹配）
        val bodyText: String,         // 通知里能拿到的全部正文（bigText + MessagingStyle + text）
        val bodySource: String        // body_only 正文来源描述：「通知展开正文」「通知摘要」等
    ) {
        val combined: String get() = buildString {
            if (subjectTitle.isNotBlank()) append("邮件标题：").append(subjectTitle).append('\n')
            if (bodyText.isNotBlank()) append("邮件正文：").append(bodyText)
        }.trim()

        val titleVague: Boolean get() = isVagueTitle(subjectTitle)
        /** 当前已有正文是否足够包含时间要素（不够时才建议/触发 IMAP 正文拉取）。 */
        val bodyHasTimeHint: Boolean get() = hasTimeOrDateHint(bodyText)
    }

    private val VAGUE_EXACT = setOf(
        "出来玩", "出来", "玩", "在吗", "在么", "看一下", "看看", "通知", "重要通知", "紧急通知", "提醒", "请查收",
        "速看", "紧急", "开会", "聚餐", "聚会", "约饭", "吃饭", "活动", "邀请", "请柬", "邮件", "新邮件", "无主题",
        "无主题邮件", "谢谢", "感谢", "辛苦", "回见", "有事", "找你", "商量", "说个事", "事情", "帮忙", "帮个忙",
        "hi", "hihi", "hello", "hey", "yo", "test", "测试", "re", "fw", "fwd", "回复", "转发", "ok", "好的", "好",
        "是的", "对", "嗯", "恩", "见", "聊聊", "说话", "讨论", "沟通", "联系", "注意", "注意了"
    )

    /** 判断邮件标题是否空泛/没意义（看不出具体时间、地点或明确事项）。 */
    fun isVagueTitle(rawTitle: String?): Boolean {
        var t = (rawTitle ?: "").trim()
        if (t.isEmpty()) return true
        // 循环剥掉「Re: / 回复： / Fwd: / 转发：」等邮件前缀
        var prev = ""
        while (prev != t) {
            prev = t
            t = t.replace(Regex("""^(?i:re|fw|fwd|回复|答复|转发)\s*[:：]\s*"""), "").trim()
        }
        val stripped = t.filter { it.isLetterOrDigit() }
        if (stripped.isEmpty() || stripped.length <= 2) return true
        if (stripped.all { it.isDigit() }) return true
        if (stripped.lowercase() in VAGUE_EXACT || stripped in VAGUE_EXACT) return true
        // 标题极短且不含任何时间/数字/明确日程词（如「玩一下」「吃个饭」「那件事」）
        if (stripped.length <= 4 && !hasTimeOrDateHint(stripped) &&
            !Regex("答辩|组会|上课|考试|面试|提交|截止|报到|签到|值班|体检|挂号|手术|复诊|出差|航班|高铁|火车|车票|汇报|讲座|课|作业|论文").containsMatchIn(stripped)
        ) return true
        return false
    }

    fun isMailPackage(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p in setOf(
            "com.tencent.androidqqmail", "com.netease.mobimail", "com.netease.mail", "com.google.android.gm",
            "com.microsoft.office.outlook", "com.android.email", "com.samsung.android.email.provider",
            "com.huawei.email", "com.xiaomi.email", "com.baidu.youavideo", "com.vivo.email", "com.coloros.email", "com.oppo.email"
        ) || "mail" in p
    }

    fun hasTimeOrDateHint(text: String): Boolean {
        if (text.isBlank()) return false
        return Regex("""(今天|今晚|明天|明晚|后天|大后天|周[一二三四五六日天]|星期[一二三四五六日天]|下周[一二三四五六日天]?|\d{1,2}月\d{1,2}日?|\d{1,2}:\d{2}|\d{1,2}[点时](半|\d+分?)?|20\d{2}[-/.]\d{1,2}[-/.]\d{1,2}|(?i:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\s+\d{1,2})""").containsMatchIn(text)
    }

    /** 简单 HTML 邮件片段转纯文本（QQ邮箱/Outlook 通知常带 HTML 标签与实体）。 */
    fun stripHtmlToPlain(raw: String): String {
        // RFC 2045 quoted-printable 软换行（= 后紧跟换行）必须在纯文本快速通道之前就清理
        val unwrapped = raw.replace(Regex("=[ \\t]*\\r?\\n"), "")
        if (!unwrapped.contains('<') && !unwrapped.contains("&")) return unwrapped.replace(Regex("[\\r\\n]+"), "\n").trim()
        var s = raw
            .replace(Regex("(?is)<br\\s*/?>"), "\n")
            .replace(Regex("(?is)</p>|</div>|</tr>|</li>"), "\n")
            .replace(Regex("(?is)<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("=[ \\t]*\\r?\\n"), "") // quoted-printable 软换行
        s = s.replace(Regex("[ \\t\\u00A0]+"), " ")
        s = s.replace(Regex("\\n\\s*\\n+"), "\n")
        return s.trim()
    }

    /**
     * 组装邮件通知里的标题与正文。
     * 兼容各家邮箱通知栏字段差异：
     * - QQ邮箱/网易邮箱：android.title 通常是邮件主题，android.text 是发件人，android.bigText 是正文摘要；
     * - Gmail/Outlook：android.title 有时是发件人姓名，subText 或 text 才是主题；
     * - MessagingStyle 邮件会话：android.messages 内含多条 Bundle["text"]。
     */
    fun buildMailInput(
        pkg: String,
        androidTitle: String,
        subText: String,
        text: String,
        bigText: String,
        messages: List<String>,
        ticker: String = ""
    ): EmailClueInput {
        val title = androidTitle.trim()
        val sub = subText.trim()
        val txt = stripHtmlToPlain(text)
        val big = stripHtmlToPlain(bigText)
        val msgJoined = stripHtmlToPlain(messages.filter { it.isNotBlank() }.joinToString("\n"))

        // 判断 android.title 是否其实是发件人（特征：像纯人名/邮箱且 subText 或 text 里另有更像主题的内容）
        val titleLooksSender = title.contains("@") || (title.length in 2..4 && !hasTimeOrDateHint(title) && sub.isNotBlank() && sub.length > title.length && hasTimeOrDateHint(sub))
        val subject: String
        val senderHint: String
        if (titleLooksSender && sub.isNotBlank()) {
            subject = sub
            senderHint = title
        } else {
            subject = if (title.isNotBlank()) title else sub
            // text 如果与正文/标题都不同且比较短，常是发件人名称
            senderHint = when {
                txt.isNotBlank() && txt != subject && txt != big && txt.length <= 40 && !hasTimeOrDateHint(txt) -> txt
                else -> ticker.take(40)
            }
        }

        // 合并正文：优先 bigText / MessagingStyle，把 text 中不同于标题和正文的部分作为补充（若 text 只是发件人名则不进正文干扰）
        val bodyParts = LinkedHashSet<String>()
        if (big.isNotBlank() && big != subject) bodyParts.add(big)
        if (msgJoined.isNotBlank() && msgJoined != subject && msgJoined != big) bodyParts.add(msgJoined)
        if (txt.isNotBlank() && txt != subject && txt != big && txt != senderHint && txt.length > 4) bodyParts.add(txt)
        if (big.isBlank() && msgJoined.isBlank() && txt.isNotBlank() && txt != senderHint && txt != subject) bodyParts.add(txt)

        val body = bodyParts.joinToString("\n").replace(Regex("\\n{3,}"), "\n\n").trim().take(8000)
        return EmailClueInput(
            pkg = pkg, subjectTitle = subject.take(200), senderHint = senderHint,
            bodyText = body, bodySource = if (msgJoined.isNotBlank()) "通知会话消息" else if (big.isNotBlank()) "通知展开正文" else "通知摘要"
        )
    }

    /** 非广告前提下，邮件是否值得进入行程线索确认（比通用通知略放宽私人邀约，但仍要求时间或明确日程线索）。 */
    fun looksLikeEmailSchedule(input: EmailClueInput): Boolean {
        val text = input.combined
        if (text.length < 2) return false
        // 广告促销 / 验证码账单 / 新闻资讯硬拦截（统一走 ScheduleClue 与 ClueNoiseFilter 双保险）
        if (ScheduleClue.isAdOrNoise(text) || AD_BLOCK.containsMatchIn(text)) return false
        if (ClueNoiseFilter.isAdOrNews(input.subjectTitle)) return false
        if (ScheduleClue.looksLikeScheduleClue(input.pkg, text)) return true
        // 私人邀约类邮件：标题或正文有「玩/约/聚餐/见面/集合/出发/一起」等私人事项词 + 正文或标题有时间线索
        val personalHint = PERSONAL_INVITE_HINT.containsMatchIn(text)
        val timeOk = input.bodyHasTimeHint || hasTimeOrDateHint(input.subjectTitle)
        if (personalHint && timeOk) return true
        // 邮件正文明确写「时间：」「地点：」「会议」或含明确钟点时刻
        if (Regex("""(时间|地点|地点：|会议|议程|流程|报到|集合|签到)[:：]""").containsMatchIn(text) && (input.bodyHasTimeHint || input.titleVague)) return true
        return false
    }

    private val AD_BLOCK = Regex("优惠|折扣|促销|秒杀|限时|开抢|抢购|抢券|领券|满减|立减|红包|福利|拼团|砍价|返利|清仓|特卖|大促|狂欢|免费领|免费领|抽奖|店庆|年货节|退订|退订回T")
    private val PERSONAL_INVITE_HINT = Regex("出来玩|一起玩|聚餐|吃饭|约饭|约你吃饭|见面|碰头|聚一聚|聚聚|集合|出发|看电影|逛街|打球|爬山|旅游|旅行|露营|唱K|剧本杀|密逃|不见不散|来找我|去找你|来我家|去你那儿|一块儿|一起吃")

    /**
     * 构造交给智能拆解的文本：标题具体则以标题为核心、正文作补充；标题空泛则明确要求以正文为准。
     */
    fun buildSmartInputText(input: EmailClueInput): String = buildSmartInputText(input.subjectTitle, input.bodyText)

    fun buildSmartInputText(title: String, body: String): String {
        val t = title.trim()
        val b = body.trim().take(6000)
        return if (!isVagueTitle(t)) {
            buildString {
                append("邮件标题：").append(t)
                if (b.isNotBlank()) append("\n邮件正文（供补充地点、具体时刻与备注细节）：\n").append(b)
            }
        } else {
            buildString {
                append("这是一封标题空泛的邮件，原标题为「").append(t.ifBlank { "无标题" }).append("」。请忽略原标题，以邮件正文里的具体安排为准拟出清晰简短的任务标题。\n")
                append("邮件正文：\n").append(b.ifBlank { "（暂未获取到正文）" })
            }
        }
    }

    /**
     * 本地兜底邮件/文本拆解（不调 AI 时的纯本机智能拆解）：
     * - 标题具体：以标题事项为核心，正文补全日期、时刻与干净地点；若正文另有其他独立时刻的活动可附为第 2 项；
     * - 标题空泛：按中文标点与承接词（然后/之后/吃完去/随后等）把正文切成活动分句，过滤问候语与「座位X排X座/别迟到」等尾注，
     *   为每个活动分句独立提取标题、24h 时间（支持 19:00 / 晚上7点 / 七点半）、共享或本句日期、干净地点，杜绝「们在新街口…」残句。
     */
    fun localSmartBreakdown(title: String, body: String, today: LocalDate = LocalDate.now()): List<com.zhaoxi.app.data.TaskItem> {
        val bodyClean = body.replace(Regex("\\s+"), " ").trim()
        val bodyDate = explicitDateFromText(bodyClean, today)
        val defaultTime = firstClockOrChineseTime(bodyClean)

        if (!isVagueTitle(title)) {
            val tTitle = cleanTitleFromText(title, title.take(16))
            val tTime = firstClockOrChineseTime(title) ?: defaultTime
            val tDate = explicitDateFromText(title, today)?.toString() ?: (bodyDate?.toString() ?: today.toString())
            val place = extractPlaceHint(title).ifBlank { extractPlaceHint(bodyClean) }
            val main = com.zhaoxi.app.data.TaskItem(
                id = com.zhaoxi.app.data.TaskStore.newId("c"),
                title = tTitle, type = inferClueType(tTitle + " " + bodyClean.take(40)),
                date = tDate, time = tTime, place = place.take(24), explicitDate = explicitDateFromText(title, today) != null || bodyDate != null,
                source = "clue_local", note = bodyClean.take(120)
            )
            val out = mutableListOf(main)
            // 正文若有与主标题时刻不同的第二个明确活动，补入候选（最多 3 条）
            if (bodyClean.isNotEmpty()) {
                for (it in parseActivityClauses(bodyClean, today, bodyDate)) {
                    if (out.none { o -> (o.time != null && o.time == it.time) || o.title == it.title }) out.add(it)
                    if (out.size >= 3) break
                }
            }
            return out
        }

        val fromBody = parseActivityClauses(bodyClean, today, bodyDate)
        if (fromBody.isNotEmpty()) return fromBody.take(5)
        val fallback = ScheduleClue.parseBest(bodyClean.take(180), today)
        return listOfNotNull(fallback).map { it.copy(title = cleanTitleFromText(it.title, it.title.take(12)), source = "clue_local") }
    }

    /** 按标点与承接词切分活动分句并结构化。 */
    private fun parseActivityClauses(body: String, today: LocalDate, sharedDate: LocalDate?): List<com.zhaoxi.app.data.TaskItem> {
        if (body.isBlank()) return emptyList()
        // 在标点或「然后/之后/接着/吃完去/随后/再去看/再去」前切分（分隔符保留到前句末尾或去掉，不影响信息提取）
        val rawParts = body.split(Regex("""[，,。；;！!?\n]+|(?:然后|之后|接着|随后|吃完再|吃完去|再去)"""))
            .map { it.trim('，', ',', '。', '、', ' ', '（', '）', '(', ')') }
            .filter { it.isNotBlank() }

        data class Built(val task: com.zhaoxi.app.data.TaskItem, val rankScore: Int)
        val out = mutableListOf<com.zhaoxi.app.data.TaskItem>()
        for (part in rawParts) {
            val p = part.replace(Regex("""[（(][^）)]*周?[一二三四五六日天]?[）)]"""), " ")
            val cleanP = p.replace(Regex("""\s+"""), " ").trim()
            // 过滤纯问候、称呼、结尾寒暄与座位尾注（座位信息若上一项存在就并入备注）
            if (isGreetingOrFiller(cleanP)) continue
            if (cleanP.startsWith("座位") || cleanP.startsWith("座号")) {
                if (out.isNotEmpty()) out[out.lastIndex] = out.last().copy(note = (out.last().note + " " + cleanP).trim().take(160))
                continue
            }
            val tm = firstClockOrChineseTime(cleanP)
            val hasActivity = ACTIVITY_WORD_RE.containsMatchIn(cleanP)
            if (tm == null && !hasActivity) continue
            // 若这只是一个很短的修饰/时间碎片（如「20:40那场的《星河漫游》」却含书名号动作「看」则保留）
            val place = extractPlaceHint(cleanP)
            val itemTitle = buildClauseTitle(cleanP, place)
            if (itemTitle.isBlank()) continue
            val date = explicitDateFromText(cleanP, today)?.toString() ?: (sharedDate?.toString() ?: today.toString())
            val task = com.zhaoxi.app.data.TaskItem(
                id = com.zhaoxi.app.data.TaskStore.newId("c"),
                title = itemTitle, type = inferClueType(itemTitle + " " + cleanP),
                date = date, time = tm, place = place.take(24), explicitDate = date != today.toString() || sharedDate != null,
                source = "clue_local", note = cleanP.take(120)
            )
            if (out.none { o -> (o.title == task.title && o.time == task.time) || (tm != null && o.time == tm && kotlin.math.abs(o.title.length - task.title.length) <= 4 && shareCoreWord(o.title, task.title)) }) {
                out.add(task)
            }
        }
        // 按当天时刻先后排序（无时间排最后）
        return out.sortedWith(compareBy({ it.time ?: "99:99" })).take(5)
    }

    private val ACTIVITY_WORD_RE = Regex("聚餐|吃饭|约饭|看电影|观影|看《|看电影|见面|碰头|聚会|聚一聚|开会|组会|会议|集合|出发|报到|签到|上车|检票|登机|考试|答辩|复诊|体检|演出|讲座|逛街|打球|爬山|旅游|出发|实验|上课|值班")

    private fun isGreetingOrFiller(s: String): Boolean {
        val t = s.trim('，', ',', '。', '!', '！', '~', '～', ' ')
        if (t.length <= 4 && Regex("(?i)(hi|hello|嗨|哈喽|你好|您好|在吗|在么|大家好)").containsMatchIn(t)) return true
        if (t.matches(Regex("""^[\u4e00-\u9fa5A-Za-z]{2,8}(?:你好|您好|哈喽|哥|姐|老师|同学|学长|学姐)$"""))) return true
        if (Regex("^(别迟到|请准时|准时参加|不见不散|收到请回复|谢谢|辛苦了|祝好|不见不散|请勿|务必准时|欢迎参加)").containsMatchIn(t) && !t.contains(Regex("\\d"))) return true
        return false
    }

    private fun shareCoreWord(a: String, b: String): Boolean {
        for (w in listOf("聚餐", "电影", "组会", "开会", "见面", "高铁", "航班", "答辩")) if (a.contains(w) && b.contains(w)) return true
        return false
    }

    /** 分句级干净标题提炼：优先《作品名》→「看《X》」、已知活动名词+品牌/动词，再做语气壳与时间去壳。 */
    private fun buildClauseTitle(part: String, place: String): String {
        val book = Regex("""《([^》]{1,16})》""").find(part)?.groupValues?.get(1)
        if (!book.isNullOrBlank()) return ("看《" + book + "》").take(18)

        val hasMeal = part.contains(Regex("聚餐|吃饭|约饭"))
        val venueCore = when {
            place.contains("海底捞") -> "海底捞"
            place.contains("星巴克") -> "星巴克"
            else -> ""
        }
        if (hasMeal && venueCore.isNotBlank()) return venueCore + "聚餐"
        if (part.contains("看电影") || part.contains("观影")) return "看电影"

        var s = part
        // 去称呼问候前缀
        s = s.replace(Regex("""^[^！!，,]{1,10}(?:你好|您好|哈喽)[！!，,~\s]*"""), "")
        s = s.replace(Regex("^(?i:hi|hello|hey)[，,\\s]*"), "")
        // 去括号里的日期/补充说明
        s = s.replace(Regex("""[（(][^）)]{1,20}[）)]"""), " ")
        // 去时间片段与相对日期词
        s = s.replace(Regex("""(20\d{2}[-/.]\d{1,2}[-/.]\d{1,2}|\d{1,2}月\d{1,2}[日号]?|这?周[一二三四五六日天]|下周[一二三四五六日天]?|今天|今晚|明天|明晚|后天|\d{1,2}[:：]\d{2}|[上下晚早中]午?\s*\d{1,2}[点时](半|\d+分)?|\d{1,2}[点时](半|[一二三四五六七八九十\d]+分)?)"""), " ")
        s = s.replace(Regex("那场的|那场|的票|电影票|车票"), " ")
        // 去主语与人称引导（必须整词「我们」去掉，避免留下「们」）
        s = s.replace(Regex("^(大家好|我们|咱们|你们|大家|我)[\\s]*"), "")
        s = s.replace(Regex("^(?:在|于|去|到|和|跟|与|一起|要|来|想|约你|和你|与你)\\s*"), "")
        s = s.replace(Regex("^(?:在|于)\\s*"), "")
        // 截断座位/提醒等尾巴
        s = s.split(Regex("座位|座号|别迟到|请准时|不见不散|带上|记得带"))[0].orEmpty().trim()
        // 去掉句尾虚词「聚餐」已保留；清理非标题标点
        s = s.replace(Regex("""[\s，,、。;；:：~～\-—]+"""), "").trim('（', '(', '）', ')', '的')
        if (s.length > 14) {
            // 超长时优先保留活动动词前的短语
            val cut = Regex("""(.{2,12}?(?:聚餐|吃饭|看电影|会议|组会|集合|见面|出发|报到|复诊))""").find(s)
            s = if (cut != null) cut.groupValues[1] else s.take(14)
        }
        return s.take(18)
    }

    private fun inferClueType(s: String): com.zhaoxi.app.data.TaskType = when {
        s.contains(Regex("聚餐|吃饭|约饭|火锅|海底捞")) -> com.zhaoxi.app.data.TaskType.MEAL
        s.contains(Regex("电影|观影|影城|影院")) -> com.zhaoxi.app.data.TaskType.MOVIE
        s.contains(Regex("旅游|旅行|出差|出发去.*(玩|游)")) -> com.zhaoxi.app.data.TaskType.TRIP
        s.contains(Regex("考试|答辩|测验")) -> com.zhaoxi.app.data.TaskType.EXAM
        s.contains(Regex("组会|开会|会议|例会")) -> com.zhaoxi.app.data.TaskType.MEETING
        s.contains(Regex("体检|复诊|看病|门诊|挂号")) -> com.zhaoxi.app.data.TaskType.MEDICAL
        else -> com.zhaoxi.app.data.TaskType.TASK
    }

    /** 中文数字小时转阿拉伯（支持 一二三四五六七八九十 两 零，最多处理「十二/十一」这类 ≤ 24 的小时数）。 */
    private fun cnSmallInt(s: String): Int? {
        if (s.isEmpty()) return null
        s.toIntOrNull()?.let { return it }
        val map = mapOf('零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9)
        if (s == "十") return 10
        if (s.startsWith("十")) {
            val tail = map[s[1]] ?: return 10
            return 10 + tail
        }
        if (s.contains("十")) {
            val parts = s.split('十')
            val tens = map[parts[0].firstOrNull() ?: '零'] ?: return null
            val ones = if (parts.size > 1 && parts[1].isNotEmpty()) (map[parts[1].first()] ?: 0) else 0
            return tens * 10 + ones
        }
        return if (s.length == 1) map[s[0]] else null
    }

    /** 提取 HH:mm 24h 时刻：优先显式 HH:mm（结合上午/下午/晚上修正），其次中文「晚上7点/七点半/下午三点」。 */
    fun firstClockOrChineseTime(text: String): String? {
        if (text.isBlank()) return null
        val explicit = Regex("""(?<!\d)([01]?\d|2[0-3])[:：]([0-5]\d)(?!\d)""").find(text)
        if (explicit != null) {
            var h = explicit.groupValues[1].toInt()
            val mm = explicit.groupValues[2].toInt()
            val pre = text.substring(maxOf(0, explicit.range.first - 4), explicit.range.first)
            if ((pre.contains("下午") || pre.contains("晚上")) && h in 1..11) h += 12
            return "%02d:%02d".format(h, mm)
        }
        val cn = Regex("""(早上|上午|中午|下午|晚上|今晚|明晚)?\s*([零一二两三四五六七八九十\d]{1,3})[点时](半|[零一二两三四五六七八九十\d]{1,3}分?)?""").find(text)
        if (cn != null) {
            val period = cn.groupValues[1]
            val hRaw = cnSmallInt(cn.groupValues[2]) ?: return null
            var h = hRaw
            val m = when (val mm = cn.groupValues[3]) {
                "半" -> 30
                "", "分" -> 0
                else -> cnSmallInt(mm.removeSuffix("分")) ?: 0
            }
            if (h !in 0..23 || m !in 0..59) return null
            if ((period.contains("下午") || period.contains("晚上") || period.contains("今晚") || period.contains("明晚")) && h in 1..11) h += 12
            else if (period == "中午" && h < 11) h += 12
            return "%02d:%02d".format(h, m)
        }
        return null
    }

    private fun explicitDateFromText(text: String, today: LocalDate): LocalDate? {
        val iso = Regex("""(20\d{2})[-/.](\d{1,2})[-/.](\d{1,2})""").find(text)
        if (iso != null) return runCatching { LocalDate.of(iso.groupValues[1].toInt(), iso.groupValues[2].toInt(), iso.groupValues[3].toInt()) }.getOrNull()
        val cn = Regex("""(\d{1,2})月(\d{1,2})[日号]?""").find(text)
        if (cn != null) {
            val mo = cn.groupValues[1].toInt(); val d = cn.groupValues[2].toInt()
            return runCatching {
                LocalDate.of(today.year, mo, d).let { dt -> if (dt.isBefore(today.minusDays(2))) dt.plusYears(1) else dt }
            }.getOrNull()
        }
        val wd = Regex("""下周([一二三四五六日天])""").find(text)
        if (wd != null) {
            val target = mapOf('一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '日' to 7, '天' to 7)[wd.groupValues[1][0]] ?: 1
            val cur = today.dayOfWeek.value
            val plus = (7 - cur) + target
            return today.plusDays(plus.toLong())
        }
        val w = Regex("""(?:这)?周([一二三四五六日天])""").find(text)
        if (w != null) {
            val target = mapOf('一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '日' to 7, '天' to 7)[w.groupValues[1][0]] ?: 1
            val plus = (target - today.dayOfWeek.value + 7) % 7
            return today.plusDays(plus.toLong())
        }
        return null
    }

    /** 独立地点抽取（干净地名，不带「吃完去」「我们在」等动词前缀）：支持「地点改在 xxx」「理工楼201会议室」「新街口海底捞」「万达影城」。 */
    fun extractPlaceHint(text: String): String {
        if (text.isBlank()) return ""
        fun clean(v: String): String {
            var s = v.trim()
            s = s.replace(Regex("^(地点|地址|位置)\\s*[:：]?"), "")
            // 循环剥除残余的主语与介词前缀（如「们在新街口…」→「在新街口…」→「新街口…」）
            val lead = Regex("^(我们|咱们|人们|们|改为|改在|变更到|位于|吃完去|在|去|到|于)")
            var prev = ""
            while (prev != s) { prev = s; s = s.replace(lead, "").trim() }
            return s.trim('，', ',', '。', ' ', '、').take(24)
        }
        val m1 = Regex("""(?:地点|地址|位置)\s*(?:改为|改在|变更到|是|为|：|:)?\s*([^\s，。,；;、（）()]{2,24})""").find(text)
        if (m1 != null) {
            val c = clean(m1.groupValues[1])
            if (c.length >= 2) return c
        }
        val mBrand = Regex("""([\u4e00-\u9fa5]{1,5}(?:海底捞|星巴克|麦当劳|肯德基|万达影城))""").find(text)
        if (mBrand != null) return clean(mBrand.groupValues[1]).let { if (it.length > 8) it.takeLast(8) else it }
        val mCinema = Regex("""([\u4e00-\u9fa5]{1,6}(?:影城|影院|电影院))""").find(text)
        if (mCinema != null) return clean(mCinema.groupValues[1])
        val m2 = Regex("""([\u4e00-\u9fa5]{2,6}(?:楼|馆|厅|中心|广场|酒店|公园)[A-Za-z0-9-]{0,8}(?:会议室|教室|室)?)""").find(text)
        if (m2 != null) return clean(m2.groupValues[1])
        return ""
    }

    private fun hasExplicitDateInText(s: String): Boolean =
        Regex("""(\d{4}[-/.年]\d{1,2}[-/.月]\d{1,2}|\d{1,2}月\d{1,2}日?|明天|后天|大后天|下周)""").containsMatchIn(s)

    private fun cleanTitleFromText(title: String, fallback: String): String {
        var t = title.replace(Regex("^(?i:re|fw|fwd|回复|转发)\\s*[:：]\\s*"), "").trim()
        t = t.replace(Regex("^【[^】]{1,16}】"), "").trim()
        // 去掉标题里的明确时间前缀，保留事项主体（如「12月30日14:00答辩」→「答辩」保留场所？保留 2~20 字，尽量短）
        val removedTime = t.replace(Regex("""(20\d{2}[-/.年]\d{1,2}[-/.月]\d{1,2}日?|\d{1,2}月\d{1,2}日?|今天|今晚|明天|明晚|后天)\s*(\d{1,2}[:：点时]\d{0,2}分?)?"""), " ").trim()
        val pick = if (removedTime.length in 2..24) removedTime else t
        val cleaned = pick.replace(Regex("\\s+"), "").take(20)
        return cleaned.ifBlank { fallback.take(20) }
    }
}
