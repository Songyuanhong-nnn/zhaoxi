package com.zhaoxi.app.clue

import java.util.LinkedHashMap

/**
 * 通知级行程线索去重与生命周期跟踪（纯 Kotlin，可 JVM 单测）。
 *
 * 规则（与用户要求一一对应）：
 * 1. 以系统通知唯一身份 `sbn.key` 记录已提示状态：只要这条原通知还挂在通知栏里（哪怕内容每秒刷新倒计时/进度），
 *    再次回调 `onNotificationPosted` 都只更新状态而**绝不重复弹窗/重发提醒**。
 * 2. 原通知被划掉、点开或消失（`onNotificationRemoved`）时，删除该通知对应的全部后台记录
 *    （key 记录 + 它占用的内容指纹占位），这样下次再弹出来一条相似的新通知时会被当作全新通知正常处理，不会看错旧状态。
 * 3. 服务重连时保留当前通知栏仍存在的 key 为基线，避免进程重启把整条通知栏旧消息重新轰炸一遍。
 */
class ClueNotificationTracker {
    private val activeHashByKey = LinkedHashMap<String, String>()
    private val contentOwnerKey = HashMap<String, String>()

    companion object {
        const val SEED_MARKER = "__seed_existing__"
        fun hashOf(text: String): String = text.hashCode().toString(16)
    }

    /** 首次见到该通知且没有其他仍存活通知占用相同内容指纹时返回 true；已在跟踪或重复内容在显示中返回 false。 */
    @Synchronized
    fun onPosted(sbnKey: String, contentHash: String): Boolean {
        if (sbnKey.isBlank()) return false
        if (activeHashByKey.containsKey(sbnKey)) return false
        val owner = contentOwnerKey[contentHash]
        if (owner != null && activeHashByKey.containsKey(owner)) {
            // 另一条仍存活的通知正展示相同内容：本 key 也登记占位，后续不再反复判断，移除时各自清理
            activeHashByKey[sbnKey] = contentHash
            return false
        }
        activeHashByKey[sbnKey] = contentHash
        contentOwnerKey[contentHash] = sbnKey
        pruneIfNeeded()
        return true
    }

    /** 原通知从状态栏消失：删除它的 key 记录与其内容指纹记录，返回是否清理了有效记录。 */
    @Synchronized
    fun onRemoved(sbnKey: String): Boolean {
        val removedHash = activeHashByKey.remove(sbnKey) ?: return false
        if (removedHash != SEED_MARKER && contentOwnerKey[removedHash] == sbnKey) {
            // 若仍存活的另一条通知持有相同内容指纹，把占用归属移交给它；全部消失后才彻底删除指纹记录
            val replacement = activeHashByKey.entries.firstOrNull { it.value == removedHash }?.key
            if (replacement != null) contentOwnerKey[removedHash] = replacement else contentOwnerKey.remove(removedHash)
        }
        return true
    }

    /** 服务启动/重连：把当前通知栏已存在的通知标记为基线，不再为旧通知补弹窗；同时清理已不存在的 key。 */
    @Synchronized
    fun reconcileBaseline(currentKeys: Collection<String>) {
        val keep = currentKeys.toHashSet()
        val stale = activeHashByKey.keys.filter { it !in keep }.toList()
        for (k in stale) onRemoved(k)
        for (k in currentKeys) {
            if (k !in activeHashByKey) activeHashByKey[k] = SEED_MARKER
        }
        // 重建内容指纹归属，剔除已无 key 映射的残留项
        contentOwnerKey.keys.retainAll(activeHashByKey.values.filter { it != SEED_MARKER }.toSet())
    }

    @Synchronized
    fun isTracked(sbnKey: String): Boolean = activeHashByKey.containsKey(sbnKey)

    @Synchronized
    fun activeCount(): Int = activeHashByKey.size

    private fun pruneIfNeeded() {
        while (activeHashByKey.size > 300) {
            val eldest = activeHashByKey.entries.iterator().next()
            onRemoved(eldest.key)
            if (activeHashByKey.isEmpty()) break
        }
    }
}
