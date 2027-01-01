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

    /**
     * 通用同槽去重分区（纯函数）：
     * - 针对未完成任务（done 条目保持原样入池，不阻止历史同名归档）；
     * - 同日期 + 清洗标题重叠 + 开始时间相容（含一方全天无时间）判为重复；
     * - forceKeepIds 中的条目为用户在冲突弹窗中显式选择「都保留」的新条目，允许放行。
     * 返回 Pair(允许写入列表, 因重复跳过列表)。
     */
    fun partitionDuplicates(
        existing: List<TaskItem>,
        incoming: List<TaskItem>,
        forceKeepIds: Set<String> = emptySet()
    ): Pair<List<TaskItem>, List<TaskItem>> {
        val accepted = ArrayList<TaskItem>()
        val skipped = ArrayList<TaskItem>()
        for (it in incoming) {
            val dup = !it.done && (existing + accepted).any { ex -> ex.id != it.id && !ex.done && sameSlot(ex, it) }
            if (dup && it.id !in forceKeepIds) skipped.add(it) else accepted.add(it)
        }
        return Pair(accepted, skipped)
    }

    /** 持久防复活黑名单内容指纹（精确到日期+清洗标题+开始时间，匹配时兼容缺失时间）。 */
    fun fingerprintOf(t: TaskItem): String = fingerprintOfParts(t.date, t.title, t.time)

    fun fingerprintOfParts(date: String, title: String, time: String?): String =
        "$date|${cleanTitle(title)}|${normTime(time).orEmpty()}"

    private val AUTO_SOURCES = setOf("device_calendar", "festival", "mcp", "mcp_agent", "mcp_cloud", "clue", "clue_auto", "work_schedule")

    /** 是否为自动同步/外部线索来源（区别于用户在 App 里手输的 manual 任务；mock 永不视为普通自动源）。 */
    fun isAutoSyncSource(t: TaskItem): Boolean {
        if (MockTaskLogic.isMock(t)) return false
        return t.source in AUTO_SOURCES || t.source.startsWith("mcp") || t.id.startsWith("dc_") || t.id.startsWith("mcp") || t.id.startsWith("t-")
    }

    private fun minutesOfDay(hm: String?): Int? {
        val n = normTime(hm) ?: return null
        val parts = n.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return h * 60 + m
    }

    /**
     * 跨源同步判重（用于 MCP / 日历自动同步链路，比手动 partitionDuplicates 更防重）：
     * - 同日期 + 清洗标题重叠；
     * - 时间相容（相等或一方无时间），或双方均为自动源且一方为 MCP 来源、开始时间差 ≤ 20 分钟（容忍 Agent 两次解析微差）；
     * - 纯手动两条不互相判重；mock 绝不参与跨源合并。
     */
    fun crossSourceDuplicate(a: TaskItem, b: TaskItem): Boolean {
        if (a.id == b.id || a.date != b.date) return false
        if (MockTaskLogic.isMock(a) || MockTaskLogic.isMock(b)) return false
        if (!isAutoSyncSource(a) && !isAutoSyncSource(b)) return false
        if (!titlesOverlap(a.title, b.title)) return false
        if (timesCompatible(a.time, b.time)) return true
        val ma = minutesOfDay(a.time)
        val mb = minutesOfDay(b.time)
        if (ma != null && mb != null) {
            val oneMcp = a.source.startsWith("mcp") || b.source.startsWith("mcp")
            if (oneMcp && kotlin.math.abs(ma - mb) <= 20) return true
        }
        return false
    }

    /**
     * 折叠已存在的跨来源同槽重复（典型：MCP 同步一条 + 手机日历自动导入一条、或同一事件被写成「09:00 进程 + 全天任务」两份）。
     * 规则：
     * - 只折叠未完成任务；两条都是纯手动 manual 来源时绝不自动合并（尊重用户手录意愿）；至少一方为自动来源才合并；
     * - 同日期 + 清洗标题重叠 + 时间相容（一方全天无时间即相容）；
     * - 优先保留带具体开始时间、且为进程（自动结束）的条目，避免留下含糊的全天版本。
     * 返回 Pair(折叠后列表, 被丢弃 id -> 保留 id 映射)。
     */
    fun collapseAutoSourceDuplicates(tasks: List<TaskItem>, forceKeepIds: Set<String> = emptySet()): Pair<List<TaskItem>, Map<String, String>> {
        val kept = ArrayList<TaskItem>()
        val removedMap = LinkedHashMap<String, String>()
        fun score(t: TaskItem): Int =
            (if (t.done) 40 else 0) +   // 已完成状态优先保留，防止已完成日程/进程/节日被未完成副本顶掉或并存
                (if (ProcessSchedule.normalizeHm(t.time) != null) 20 else 0) +
                (if (t.isProcessItem) 6 else 0) +
                (if (t.source != "device_calendar" && t.source != "festival") 3 else 0) +
                (if (ProcessSchedule.normalizeHm(t.endTime) != null) 2 else 0)

        for (t in tasks) {
            if (MockTaskLogic.isMock(t)) { kept.add(t); continue }
            if (t.id in forceKeepIds) { kept.add(t); continue }
            val idx = kept.indices.firstOrNull { i ->
                val k = kept[i]
                k.id !in forceKeepIds && (if (t.done) isAutoSyncSource(t) && isAutoSyncSource(k) else isAutoSyncSource(k) || isAutoSyncSource(t)) &&
                    (crossSourceDuplicate(k, t) || (k.id != t.id && !k.done && !t.done && sameSlot(k, t) && (isAutoSyncSource(k) || isAutoSyncSource(t))))
            }
            if (idx == null) {
                kept.add(t)
            } else {
                val old = kept[idx]
                val preferNew = score(t) > score(old)
                val winner = if (preferNew) t else old
                val loser = if (preferNew) old else t
                val mergedDone = winner.done || loser.done
                val mergedBase = if (winner.endTime.isNullOrBlank() && loser.endTime != null) winner.copy(endTime = loser.endTime) else winner
                val merged = if (mergedBase.done != mergedDone) mergedBase.copy(done = mergedDone) else mergedBase
                kept[idx] = merged
                removedMap[loser.id] = winner.id
                val chainKeys = removedMap.entries.filter { it.value == loser.id }.map { it.key }
                for (k in chainKeys) removedMap[k] = winner.id
            }
        }
        return Pair(kept, removedMap)
    }

    /** 沿映射链解析最终保留的任务 id（防多级合并时指到已被丢弃的中间 id）。 */
    fun resolveKeptId(id: String, remap: Map<String, String>): String {
        var cur = id
        val seen = HashSet<String>()
        while (remap.containsKey(cur) && seen.add(cur)) cur = remap[cur]!!
        return cur
    }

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
