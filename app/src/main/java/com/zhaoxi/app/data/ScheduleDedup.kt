package com.zhaoxi.app.data

/**
 * 跨入口（云端 MCP / 本机 Agent MCP / 手机日历反向导入 / 手动录入）统一的内容级日程去重规则。
 *
 * 背景：同一个事件若被「手机 Agent 调 MCP」+「Agent 写手机系统日历再被自动导入」两条链路各写一次，
 * 会得到不同 id（t-… / mcp_… / dc_…）但标题和时间高度一致的两条日程。
 * 仅靠 id 去重或 精确字符串 title == title 都无法拦截，因此统一用：
 *   同日期 + 清洗标题互相重叠 + 开始时间相容（相等，或其中一方缺省） 判定为同一事项。
 */
object ScheduleDedup {

    private val FILLER_PREFIX = Regex("^(?:请帮我|帮我|请|麻烦|记得|提醒我|提醒|记一下|记录一下|我要|我想)+" )

    fun cleanTitle(s: String): String {
        val base = s
            .replace(Regex("[\\p{So}\\p{Sk}\\s\\p{Punct}（）()【】\\[\\]·:：,，。！!？?]+"), "")
            .trim()
        val stripped = base.replace(FILLER_PREFIX, "")
        return stripped.ifBlank { base }
    }

    fun normTime(t: String?): String? = ProcessSchedule.normalizeHm(t)

    fun titlesOverlap(a: String, b: String): Boolean {
        val na = cleanTitle(a)
        val nb = cleanTitle(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        if (na.length < 2 || nb.length < 2) return na == nb
        return na == nb || na.contains(nb) || nb.contains(na)
    }

    /** 时间相容：双方都给了开始时间时必须精确到 HH:mm 一致；任一方未给时间则视为相容（避免 MCP 丢时间后双写）。 */
    fun timesCompatible(a: String?, b: String?): Boolean {
        val ta = normTime(a)
        val tb = normTime(b)
        if (ta == null || tb == null) return true
        return ta == tb
    }

    /** 同槽内容判重（不做来源限制；调用方按需过滤 done 状态）。 */
    fun sameSlot(a: TaskItem, b: TaskItem): Boolean {
        if (a.date != b.date) return false
        return titlesOverlap(a.title, b.title) && timesCompatible(a.time, b.time)
    }

    /** 持久防复活黑名单内容指纹（精确到日期+清洗标题+开始时间，匹配时兼容缺失时间）。 */
    fun fingerprintOf(t: TaskItem): String = fingerprintOfParts(t.date, t.title, t.time)

    fun fingerprintOfParts(date: String, title: String, time: String?): String =
        "$date|${cleanTitle(title)}|${normTime(time).orEmpty()}"

    /** 判断草稿 item 是否命中用户已删除的防复活指纹（允许标题略加装饰或一侧时间缺失，但同日且标题重叠）。 */
    fun isBlockedByFingerprints(item: TaskItem, blocked: Collection<String>): Boolean {
        if (blocked.isEmpty()) return false
        val cTitle = cleanTitle(item.title)
        val cTime = normTime(item.time).orEmpty()
        for (fp in blocked) {
            val parts = fp.split("|")
            if (parts.size < 3) continue
            val fDate = parts[0]
            if (fDate != item.date) continue
            val fTitle = parts[1]
            val fTime = parts[2]
            val titleHit = if (fTitle.isEmpty() || cTitle.isEmpty()) false
                else fTitle == cTitle || (fTitle.length >= 2 && cTitle.length >= 2 && (fTitle.contains(cTitle) || cTitle.contains(fTitle)))
            if (!titleHit) continue
            if (fTime.isEmpty() || cTime.isEmpty() || fTime == cTime) return true
        }
        return false
    }
}
