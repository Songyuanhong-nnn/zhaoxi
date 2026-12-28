package com.zhaoxi.app.data

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** v2.12 纯逻辑工具：请假调休平移、会议信息解析、微信/支付宝 CSV 账单导入、DDL 倒计时。 */
object ScheduleTools {

    /** 把 [fromStart, fromEnd] 之间（含首尾）的事项整体平移到以 toStart 为首天的区间，保持相对天数与时刻。 */
    fun shiftRange(tasks: List<TaskItem>, fromStart: LocalDate, fromEnd: LocalDate, toStart: LocalDate, nowMs: Long = System.currentTimeMillis()): List<TaskItem> {
        if (fromEnd.isBefore(fromStart)) return tasks
        return tasks.map { t ->
            val d = runCatching { LocalDate.parse(t.date) }.getOrNull() ?: return@map t
            if (d.isBefore(fromStart) || d.isAfter(fromEnd)) t
            else {
                val nd = toStart.plusDays(java.time.temporal.ChronoUnit.DAYS.between(fromStart, d))
                t.copy(date = nd.toString(), updatedAt = nowMs, note = if (t.note.contains("调休平移")) t.note else (t.note.ifBlank { "" } + (if (t.note.isBlank()) "" else "；") + "调休平移自 ${t.date}").take(90))
            }
        }
    }

    data class MeetingDraft(val title: String, val date: String, val time: String?, val meetingNo: String, val link: String, val platform: String, val raw: String)

    /** 从 OCR 文本提取会议号 / 会议链接 / 时间 / 会议主题（腾讯会议、钉钉、飞书、Zoom 等）。 */
    fun parseMeetingText(raw: String, today: LocalDate = LocalDate.now()): MeetingDraft? {
        val clean = raw.replace("\r", "\n")
        val platform = when {
            Regex("腾讯会议|VooV|meeting\\.tencent", RegexOption.IGNORE_CASE).containsMatchIn(clean) -> "腾讯会议"
            Regex("钉钉|DingTalk", RegexOption.IGNORE_CASE).containsMatchIn(clean) -> "钉钉"
            Regex("飞书|Lark", RegexOption.IGNORE_CASE).containsMatchIn(clean) -> "飞书"
            Regex("Zoom", RegexOption.IGNORE_CASE).containsMatchIn(clean) -> "Zoom"
            Regex("welink|云视讯|瞩目|小鱼易连", RegexOption.IGNORE_CASE).containsMatchIn(clean) -> "视频会议"
            else -> "线上会议"
        }
        val link = Regex("https?://[^\\s，,；;]+").find(clean)?.value.orEmpty().take(180)
        var no = Regex("(?:会议号|会议号ID|会议ID|会议ID/密码|Meeting\\s*ID|ID)\\s*[:：#]?\\s*([0-9]{3,4}[\\s-]?[0-9]{3,4}(?:[\\s-]?[0-9]{2,4})?)", RegexOption.IGNORE_CASE)
            .find(clean)?.groupValues?.get(1)?.replace(Regex("[\\s-]"), "").orEmpty()
        if (no.isBlank()) {
            val seg = noBlankSegment(clean)
            if (seg != null) no = seg
        }
        val no2 = no
        val topic = Regex("(?:会议主题|主题|会议名称)\\s*[:：]\\s*([^\\n]+)").find(clean)?.groupValues?.get(1)?.trim()
        val tasks = com.zhaoxi.app.parser.SmartParser.parse(clean.take(180), today, 20)
        val first = tasks.firstOrNull { it.explicitDate } ?: tasks.firstOrNull()
        val date = first?.date ?: today.toString()
        val time = tasks.firstOrNull { it.time != null }?.time ?: first?.time
        val title = (topic?.take(28)?.ifBlank { null } ?: if (platform != "线上会议") "${platform}会议" else "线上会议")
        if (no2.isBlank() && link.isBlank() && time == null) return null
        return MeetingDraft(title, date, time, no2, link, platform, clean.take(400))
    }

    private fun noBlankSegment(clean: String): String? {
        // 兜底：3-3-3 或 9-11 位连续数字（排除日期 20xxxxxx）
        val m = Regex("(?<!\\d)(\\d{3}[ -]\\d{3}[ -]\\d{3})(?!\\d)").find(clean) ?: return null
        return m.groupValues[1].replace(Regex("[\\s-]"), "")
    }

    data class BillRow(val date: String, val amount: Double, val category: String, val note: String, val dedupe: String)

    /** 解析微信 / 支付宝导出的 CSV 账单（UTF-8 / GBK 由调用方解码，按行识别表头）。 */
    fun parseBillCsv(text: String, today: LocalDate = LocalDate.now()): List<BillRow> {
        val lines = text.replace("\r", "\n").lines().map { it.trim() }.filter { it.isNotBlank() }
        val headerIdx = lines.indexOfFirst { (it.contains("交易时间") || it.contains("记账时间") || it.contains("交易日期")) && it.contains("金额") }
        if (headerIdx < 0) return emptyList()
        val header = splitCsvLine(lines[headerIdx]).map { it.trim().trim('"') }
        fun idx(vararg keys: String): Int = header.indexOfFirst { h -> keys.any { h.contains(it) } }
        val iTime = idx("交易时间", "记账时间", "交易日期")
        val iAmt = idx("交易金额", "金额(元)", "金额", "支出")
        val iName = idx("商品说明", "商品名称", "商品", "交易对方", "商户全称", "备注")
        val iCat = idx("交易分类", "交易类型", "类型", "类别")
        val iDir = idx("收/支", "收/支/其他", "收支类型")
        val out = LinkedHashMap<String, BillRow>()
        for (k in headerIdx + 1 until lines.size) {
            val cols = splitCsvLine(lines[k]).map { it.trim().trim('"') }
            if (cols.size <= iAmt || iTime < 0) continue
            if (iDir >= 0 && iDir < cols.size) {
                val dir = cols[iDir]
                if (dir.contains("收") && !dir.contains("支出")) continue
                if (dir.contains("不计") || dir.contains("退款")) continue
            }
            val dm = Regex("(\\d{4})[-/年](\\d{1,2})[-/月](\\d{1,2})").find(cols[iTime]) ?: continue
            val date = "%04d-%02d-%02d".format(dm.groupValues[1].toInt(), dm.groupValues[2].toInt(), dm.groupValues[3].toInt())
            val amtRaw = cols[iAmt].replace("¥", "").replace("￥", "").replace(",", "").replace("元", "").trim()
            val amt = amtRaw.toDoubleOrNull() ?: continue
            if (amt <= 0 || amt > 10_000_000) continue
            val name = if (iName in cols.indices) cols[iName] else "账单导入"
            val catRaw = if (iCat in cols.indices) cols[iCat] else ""
            val cat = mapCategory(name, catRaw)
            val key = "$date|${"%.2f".format(amt)}|$name"
            out[key] = BillRow(date, Math.round(amt * 100) / 100.0, cat, name.take(20), key)
        }
        return out.values.toList()
    }

    private fun splitCsvLine(line: String): List<String> {
        val out = ArrayList<String>(); val sb = StringBuilder(); var q = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && q && line.getOrNull(i + 1) == '"' -> { sb.append('"'); i += 2; continue }
                c == '"' -> q = !q
                (c == ',' || c == '，') && !q -> { out.add(sb.toString()); sb.setLength(0) }
                else -> sb.append(c)
            }
            i++
        }
        out.add(sb.toString()); return out
    }

    private fun mapCategory(name: String, cat: String): String = when {
        cat.contains("餐饮") || cat.contains("外卖") || name.contains("餐") || name.contains("饭") -> "餐饮"
        cat.contains("交通") || name.contains("地铁") || name.contains("打车") || name.contains("高铁") -> "交通"
        cat.contains("购物") || name.contains("超市") || name.contains("淘宝") || name.contains("京东") -> "购物"
        cat.contains("学习") || name.contains("书") || name.contains("课程") -> "学习"
        cat.contains("娱乐") || name.contains("电影") || name.contains("游戏") -> "娱乐"
        cat.contains("住") || name.contains("房") -> "住宿"
        else -> "其他"
    }

    /** 往期任务（日期早于今天）：集中放进「历史」分区，不删除用户数据。 */
    fun pastTasks(tasks: List<TaskItem>, today: LocalDate = LocalDate.now()): List<TaskItem> = tasks
        .filter { t -> runCatching { LocalDate.parse(t.date).isBefore(today) }.getOrDefault(false) }
        .sortedWith(compareByDescending<TaskItem> { it.date }.thenBy { it.time ?: "99:99" })

    /** 把往期未完成事项批量移到今天，保持原时刻与标题。 */
    fun movePastToToday(tasks: List<TaskItem>, today: LocalDate = LocalDate.now()): Pair<List<TaskItem>, Int> {
        var moved = 0
        val out = tasks.map { t ->
            val past = runCatching { !t.done && LocalDate.parse(t.date).isBefore(today) }.getOrDefault(false)
            if (past) { moved++; t.copy(date = today.toString(), updatedAt = System.currentTimeMillis()) } else t
        }
        return out to moved
    }

    /** DDL 倒计时文案：距截止 X 天 / X 小时。 */
    fun ddlRemainText(now: LocalDateTime, date: String, time: String?): String {
        val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return date
        val t = time?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: LocalTime.of(23, 59)
        val target = LocalDateTime.of(d, t)
        val diff = Duration.between(now, target).toMinutes()
        return when {
            diff < 0 -> "已过期 ${maxOf(1, -diff / 60)}h"
            diff < 60 -> "${diff} 分钟"
            diff < 24 * 60 -> "${diff / 60} 小时"
            else -> "${diff / (24 * 60)} 天"
        }
    }

    /** DDL 漏斗：今天/3 天内/7 天内/30 天内排序前 limit 个未完成事项。 */
    fun ddlFunnel(tasks: List<TaskItem>, today: LocalDate, limit: Int = 5): List<TaskItem> =
        tasks.filter { t ->
            !t.done && runCatching { val d = LocalDate.parse(t.date); !d.isBefore(today) && !d.isAfter(today.plusDays(30)) }.getOrDefault(false)
        }.sortedWith(compareBy<TaskItem>({ !it.isDeadline }, { it.date }, { it.time ?: "23:59" }, { !it.important })).take(limit)
}
