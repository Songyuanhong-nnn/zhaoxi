package com.zhaoxi.app.sync

import android.content.Context
import java.security.SecureRandom

/** 虚拟 ID 本机持久化与云端文本脱敏入口。 */
object VirtualIdStore {
    private const val PREFS = "zhaoxi_virtual_id_prefs"
    private const val KEY_VUID = "vuid"
    private val random = SecureRandom()

    @Volatile private var cachedVuid: String? = null

    @Synchronized
    fun vuid(ctx: Context): String {
        cachedVuid?.let { if (VuidLogic.isValidVuid(it)) return it }
        val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = p.getString(KEY_VUID, "") ?: ""
        if (VuidLogic.isValidVuid(existing)) {
            cachedVuid = existing
            return existing
        }
        val bytes = ByteArray(32).also { random.nextBytes(it) }
        val created = VuidLogic.fromRandomBytes(bytes)
        p.edit().putString(KEY_VUID, created).commit()
        cachedVuid = created
        return created
    }

    fun setFromCloudIfPresent(ctx: Context, remoteVuid: String) {
        val r = remoteVuid.trim()
        if (!VuidLogic.isValidVuid(r)) return
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_VUID, r).apply()
        cachedVuid = r
    }

    fun redactForCloud(ctx: Context, text: String): String {
        val name = runCatching { com.zhaoxi.app.data.TaskStore.load(ctx.applicationContext).name }.getOrDefault("")
        return VuidLogic.redactForCloud(text, name)
    }
}
