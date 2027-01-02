package com.zhaoxi.app.data

/**
 * 多设备全量同步的无损合并规则（纯 Kotlin，JVM 可单测）：
 * - 任务按 id 合并，冲突取 updatedAt 较新者（时间相同保留 done=true 一边）；不同设备重复添加的同名同时间任务再去重一次；
 * - 日记/日程本按日期合并，取 updatedAt 较新的一篇；
 * - 打卡日期集合取并集，绝不丢任一端打卡记录。
 */
object SyncMerge {
    fun mergeTasks(local: List<TaskItem>, remote: List<TaskItem>): List<TaskItem> =
        mergeTasks(local, remote, emptyMap())

    /**
     * 带删除墓碑的合并：id 命中墓碑且 updatedAt <= 删除时间（或 updatedAt==0 的未更新旧数据）一律不复活。
     * local 端同样过滤已同步删除墓碑的项，让其它设备删除的条目在本机也真正消失。
     */
    fun mergeTasks(local: List<TaskItem>, remote: List<TaskItem>, deletedIds: Map<String, Long>): List<TaskItem> {
        val byId = LinkedHashMap<String, TaskItem>()
        for (t in (remote + local)) {
            if (!isAliveAgainstTombstone(t, deletedIds)) continue
            val prev = byId[t.id]
            if (prev == null) byId[t.id] = t
            else {
                val keep = when {
                    t.updatedAt != prev.updatedAt -> if (t.updatedAt > prev.updatedAt) t else prev
                    t.done != prev.done -> if (t.done) t else prev
                    else -> prev
                }
                byId[t.id] = keep.copy(done = prev.done || t.done || keep.done)
            }
        }
        // 跨设备同标题同日期同时间的重复项再合并一次
        val byKey = LinkedHashMap<String, TaskItem>()
        for (t in byId.values.sortedByDescending { it.updatedAt }) {
            val key = "${t.title.trim()}|${t.date}|${t.time ?: ""}"
            val prev = byKey[key]
            byKey[key] = if (prev == null) t else prev.copy(done = prev.done || t.done)
        }
        return byKey.values.sortedWith(compareBy<TaskItem> { it.date }.thenBy { it.time ?: "99:99" }.thenBy { it.createdAt })
    }

    fun mergeDiary(local: List<DiaryEntry>, remote: List<DiaryEntry>): List<DiaryEntry> {
        val map = LinkedHashMap<String, DiaryEntry>()
        for (d in remote + local) {
            val prev = map[d.date]
            val keep = when {
                prev == null -> d
                d.updatedAt != prev.updatedAt -> if (d.updatedAt > prev.updatedAt) d else prev
                else -> if (d.text.length >= prev.text.length) d else prev
            }
            map[d.date] = keep
        }
        return map.values.sortedByDescending { it.date }
    }

    fun mergeCheckins(local: Set<String>, remote: Set<String>): Set<String> = (local + remote).toSortedSet()

    fun mergeAppData(local: AppData, remoteTasks: List<TaskItem>, remoteDiary: List<DiaryEntry>, remoteCheckins: Set<String>): AppData =
        mergeAppData(local, remoteTasks, remoteDiary, remoteCheckins, emptyMap())

    fun mergeAppData(local: AppData, remoteTasks: List<TaskItem>, remoteDiary: List<DiaryEntry>, remoteCheckins: Set<String>, deletedIds: Map<String, Long>): AppData =
        local.copy(
            tasks = mergeTasks(local.tasks, remoteTasks, deletedIds),
            diary = mergeDiary(local.diary, remoteDiary),
            checkins = mergeCheckins(local.checkins, remoteCheckins)
        )

    fun isAliveAgainstTombstone(t: TaskItem, deletedIds: Map<String, Long>): Boolean {
        val ts = deletedIds[t.id] ?: return true
        return ts > 0L && t.updatedAt > ts
    }

    /** 墓碑有界清理：超过 90 天且较旧的记录淘汰，最多保留 maxEntries 条（按删除时间最新优先）。 */
    fun pruneTombstones(map: Map<String, Long>, nowMs: Long, maxAgeMs: Long = 90L * 24 * 3600 * 1000, maxEntries: Int = 1500): Map<String, Long> {
        val alive = map.filterValues { ts -> ts > 0L && nowMs - ts <= maxAgeMs }
        return alive.entries.sortedByDescending { it.value }.take(maxEntries).associate { it.key to it.value }
    }

    /** 解析云端快照根上的 deleted JSON 对象为 id→时间戳 映射（纯数据逻辑，使用 JSONObject 由调用方传入映射后结果）。 */
    fun mergeTombstoneMaps(a: Map<String, Long>, b: Map<String, Long>): Map<String, Long> {
        val out = HashMap<String, Long>(a.size + b.size)
        for ((k, v) in a + b) {
            val prev = out[k]
            if (prev == null || v > prev) out[k] = v
        }
        return out
    }
}
