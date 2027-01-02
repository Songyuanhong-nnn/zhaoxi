package com.zhaoxi.app.data

/**
 * 本次运行期内经过系统日历真实核对的有效镜像任务 ID 集（纯内存单例）：
 * - 每次手机日历同步成功并清理孤儿后刷新；
 * - 未同步前回退认 `dc_` 前缀确定性导入 ID；
 * - 已同步后凡不在有效集合里的条目一律不显示「📅 手机日历」徽标/图标，防止假来源。
 */
object DeviceCalendarPresenceRegistry {
    @Volatile private var verifiedIds: Set<String>? = null

    fun onSyncCompleted(taskIds: Set<String>) {
        verifiedIds = taskIds.toSet()
    }

    fun resetForTest() {
        verifiedIds = null
    }

    fun isVerifiedMirror(taskId: String): Boolean {
        val cur = verifiedIds
        return if (cur != null) taskId in cur else taskId.startsWith("dc_")
    }
}
