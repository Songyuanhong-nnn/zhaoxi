package com.zhaoxi.app.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** v2.14：NLP 任务冲突 / 重复 / 时间对撞检测。纯 Kotlin 离线可单测。 */
enum class ConflictKind(val label: String) {
    TIME_OVERLAP("时间重叠"),
    DUPLICATE_SEMANTIC("疑似重复"),
    CONTRADICTION("语义冲突")
}

data class TaskConflict(
    val incoming: TaskItem,
    val existing: TaskItem,
    val kind: ConflictKind,
    val reason: String
)

object TaskConflictDetector {
    private val SYNONYMS = listOf(
        "投稿" to "交", "递交" to "交", "提交" to "交", "上传" to "交",
        "开会" to "会议", "碰头" to "会议", "组会" to "会议",
        "撰写" to "写", "编写" to "写", "完成一下" to "完成",
        "复习一下" to "复习", "准备一下" to "准备"
    )
    private val FILLERS = listOf(
        "今天下午", "今天晚上", "明天上午", "明天下午", "今晚", "今天下午", "需要", "我得", "我要", "记得", "麻烦",
        "帮我", "给我", "把", "一下", "的时候", "之前", "以前", "这件事", "任务", "事项", "一下"
    )
    private val GENERIC_LCS = setOf("作业", "会议", "学习", "工作", "论文", "复习", "考试")
    private val CORE_NOUNS = listOf(
        "论文", "开题", "毕设", "毕业设计", "实验报告", "实验", "组会", "答辩", "报销", "房租", "水电费", "体检",
        "高数", "数学", "英语", "物理", "化学", "线代", "概率论", "代码", "程序", "项目", "简历", "合同", "发票",
        "车票", "机票", "高铁", "搬家", "健身", "跑步", "牙医", "签证", "护照", "社保"
    )
    private val REST_WORDS = listOf("休息", "睡一觉", "睡觉", "放松", "躺平", "放空", "休息一天", "不安排")
    private val OCCUPY_WORDS = listOf("开会", "会议", "组会", "考试", "上课", "加班", "面试", "答辩", "汇报", "实验")

    fun durationMinutes(t: TaskItem): Int = ProcessSchedule.spanMinutes(t) ?: when (t.type) {
        TaskType.MEETING -> 60
        TaskType.EXAM -> 120
        TaskType.HOMEWORK -> 90
        else -> 60
    }

    private fun interval(t: TaskItem): Pair<LocalDateTime, LocalDateTime>? {
        val s = ScheduleOrdering.startDateTime(t) ?: return null
        return s to (ProcessSchedule.endDateTime(t) ?: s.plusMinutes(durationMinutes(t).toLong()))
    }

    private fun overlaps(a: TaskItem, b: TaskItem): Boolean {
        val ia = interval(a) ?: return false
        val ib = interval(b) ?: return false
        return ia.first.isBefore(ib.second) && ib.first.isBefore(ia.second)
    }

    fun cleanTitle(s: String): String {
        var out = s
        SYNONYMS.forEach { (a, b) -> out = out.replace(a, b) }
        FILLERS.forEach { out = out.replace(it, "") }
        return out.replace(Regex("""[，。！？、；：,.!?:;\s（）()\[\]【】""''「」]"""), "").trim()
    }

    private fun bigrams(s: String): Set<String> {
        if (s.length < 2) return if (s.isBlank()) emptySet() else setOf(s)
        return (0 until s.length - 1).map { s.substring(it, it + 2) }.toSet()
    }

    private fun lcsLen(a: String, b: String): Int {
        // 最长公共子串长度（标题很短，DP 代价极小）
        var best = 0
        val dp = IntArray(b.length + 1)
        for (i in 1..a.length) {
            for (j in b.length downTo 1) {
                if (a[i - 1] == b[j - 1]) {
                    dp[j] = dp[j - 1] + 1
                    if (dp[j] > best) best = dp[j]
                } else dp[j] = 0
            }
        }
        return best
    }

    fun isSemanticallyDuplicate(aTitle: String, bTitle: String): Boolean {
        val a = cleanTitle(aTitle)
        val b = cleanTitle(bTitle)
        if (a.isBlank() || b.isBlank()) return false
        if (a == b || (minOf(a.length, b.length) >= 3 && (a.contains(b) || b.contains(a)))) return true
        val nounsA = CORE_NOUNS.filter { a.contains(it) }.toSet()
        val nounsB = CORE_NOUNS.filter { b.contains(it) }.toSet()
        // 同核心名词 + 标题里也有相近动作（或一方就核心名词加动词）
        if (nounsA.isNotEmpty() && nounsA == nounsB) {
            val ba = bigrams(a); val bb = bigrams(b)
            val inter = (ba intersect bb).size
            val uni = (ba union bb).size.coerceAtLeast(1)
            if (inter.toFloat() / uni >= 0.20f || lcsLen(a.replace(nounsA.first(), ""), b.replace(nounsA.first(), "")) >= 1) return true
        }
        val common = lcsLen(a, b)
        if (common >= 3) {
            // 排除只有「作业/会议」这类通用尾词相同的情况：去掉通用尾词后仍有实质重合
            val stripA = a.replace("作业", "").replace("会议", "")
            val stripB = b.replace("作业", "").replace("会议", "")
            if (stripA.isNotEmpty() && stripB.isNotEmpty() && lcsLen(stripA, stripB) >= 2) return true
        }
        val ba = bigrams(a); val bb = bigrams(b)
        val union = (ba union bb).size.coerceAtLeast(1)
        return (ba intersect bb).size.toFloat() / union >= 0.62f
    }

    private fun isRest(t: TaskItem): Boolean = REST_WORDS.any { t.title.contains(it) }
    private fun isOccupied(t: TaskItem): Boolean = OCCUPY_WORDS.any { t.title.contains(it) } || t.type == TaskType.MEETING || t.type == TaskType.EXAM

    /** 检测新任务列表与现有任务列表之间的冲突；同一对 (incoming, existing) 只报一次，优先报告语义类原因。 */
    fun findConflicts(incoming: List<TaskItem>, existing: List<TaskItem>): List<TaskConflict> {
        val out = ArrayList<TaskConflict>()
        val activeExisting = existing.filter { !it.done }
        for (n in incoming) {
            val nd = runCatching { LocalDate.parse(n.date.take(10)) }.getOrNull() ?: continue
            for (e in activeExisting) {
                if (n.id == e.id) continue
                val ed = runCatching { LocalDate.parse(e.date.take(10)) }.getOrNull() ?: continue
                if (nd != ed) continue
                val dup = isSemanticallyDuplicate(n.title, e.title)
                val timeOv = overlaps(n, e)
                val contra = (isRest(n) && isOccupied(e) || isOccupied(n) && isRest(e)) &&
                    (timeOv || n.time == null || e.time == null)
                when {
                    dup && timeOv -> out.add(TaskConflict(n, e, ConflictKind.DUPLICATE_SEMANTIC, "疑似同一件事，且时间都排在 ${n.time}–${e.time}"))
                    dup -> out.add(TaskConflict(n, e, ConflictKind.DUPLICATE_SEMANTIC, "与今天已有的「${e.title.take(14)}」(${e.time ?: "全天"}) 内容很像"))
                    contra -> out.add(TaskConflict(n, e, ConflictKind.CONTRADICTION, "「${n.title.take(8)}」与「${e.title.take(10)}」在时段/性质上互相冲突"))
                    timeOv -> out.add(TaskConflict(n, e, ConflictKind.TIME_OVERLAP, "时间重叠：新 ${n.time} 撞上已有 ${e.time}「${e.title.take(12)}」"))
                }
            }
        }
        return out.distinctBy { it.incoming.id + "->" + it.existing.id }
    }

    /** 快捷辅助：新列表内部两两之间是否互撞（提示用户自己输入的一句里就有冲突）。 */
    fun findInternalConflicts(incoming: List<TaskItem>): List<TaskConflict> = findConflicts(incoming, incoming)
}
