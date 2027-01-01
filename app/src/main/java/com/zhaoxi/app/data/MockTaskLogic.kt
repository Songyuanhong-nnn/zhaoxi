package com.zhaoxi.app.data

/**
 * 模拟录入智能拆解产生的「MOCK 模拟」任务规则（纯逻辑，JVM 可单测）。
 *
 * 铁律：
 * 1. 全部打 MOCK 标识（source = mock、id 前缀 mock_、note 带 [MOCK 模拟] 标记、界面展示 MOCK 徽标）；
 * 2. 支持一键全部删除且不影响任何真实任务；
 * 3. 不论日历同步方向怎么设置（双向/只推送/只读取/关闭），mock 任务只在 App 内存在，
 *    绝不写入手机系统日历，也不上行到 MCP 同步服务器。
 */
object MockTaskLogic {
    const val SOURCE_MOCK = "mock"
    const val ID_PREFIX = "mock_"
    const val NOTE_TAG = "[MOCK 模拟]"

    fun isMock(t: TaskItem): Boolean = t.source == SOURCE_MOCK || t.id.startsWith(ID_PREFIX)

    /** 把一条拆解草稿转成带 MOCK 标识的任务（保留原 id 主体，已带前缀不重复加）。 */
    fun markMock(t: TaskItem, uniqueSuffix: String? = null): TaskItem {
        val newId = if (t.id.startsWith(ID_PREFIX)) t.id else {
            val suf = uniqueSuffix ?: java.util.UUID.randomUUID().toString().replace("-", "").take(10)
            ID_PREFIX + suf
        }
        val cleanNote = t.note.replace(NOTE_TAG, "").trim()
        val taggedNote = if (cleanNote.isEmpty()) NOTE_TAG else "$NOTE_TAG $cleanNote"
        return t.copy(
            id = newId,
            source = SOURCE_MOCK,
            note = taggedNote,
            explicitDate = true,
            updatedAt = System.currentTimeMillis()
        )
    }

    fun markMockAll(items: List<TaskItem>, avoidIds: Set<String> = emptySet()): List<TaskItem> {
        val used = avoidIds.toMutableSet()
        val out = ArrayList<TaskItem>()
        for (it in items) {
            var suffix: String? = null
            var m: TaskItem
            var guard = 0
            do {
                m = markMock(it, suffix)
                if (m.id !in used) break
                suffix = java.util.UUID.randomUUID().toString().replace("-", "").take(10)
                guard++
            } while (guard < 20)
            used.add(m.id)
            out.add(m)
        }
        return out
    }

    fun filterMock(tasks: List<TaskItem>): List<TaskItem> = tasks.filter { isMock(it) }

    fun excludeMock(tasks: List<TaskItem>): List<TaskItem> = tasks.filterNot { isMock(it) }

    /** 日历与同步双闸门共用的「绝不外发/入手机日历」判定。 */
    fun isForbiddenToCalendarOrCloud(t: TaskItem): Boolean = isMock(t)
}
