package com.zhaoxi.app.sync

import android.content.Context
import java.util.Locale
import java.util.UUID

/** 体验账号规则说明（纯逻辑数据，JVM 单测可直接断言受限边界）。 */
object GuestPolicy {
    /** 体验账号不参与 / 受限的云端能力（功能名 to 说明）。 */
    val restrictedFeatures: List<Pair<String, String>> = listOf(
        "云端排行榜" to "工分榜、使用时长榜不上榜也不拉取个人云端排名，登录后可看实时榜单",
        "多设备云同步与设备管理" to "昵称、学段、头像与日程备份不跨设备合并，也不能管理云端登录设备",
        "云端免费 AI 额度与兑换" to "每日免费云端 AI 拆解、OCR 复核额度与工分兑换额度不开放",
        "云端跨网络同服与云端共享" to "云端房间联机、好友码云端发布、共享菜品评分上传不开放"
    )

    /** 体验账号依然完整可用的本地 / 局域网 / 自有额度能力。 */
    val allowedFeatures: List<String> = listOf(
        "本地日程、进程、记账与系统日历导入",
        "专注计时、小镇玩法与账本",
        "本地规则拆解（免费不限次）",
        "自有 AI API Key 直连（消耗你自己的额度）",
        "局域网同服与局域网手机远控"
    )

    fun isGuest(hasCloudSession: Boolean): Boolean = !hasCloudSession

    fun guestCodeFromUuid(random: UUID): String =
        "ZX-" + random.toString().replace("-", "").take(8).uppercase(Locale.US)
}

/** 未登录时的默认体验账号：本机持久化一个非云端身份编号，绝不把 guestCode 当作云端令牌或用户 ID 上传。 */
object GuestAccount {
    private const val PREFS = "zhaoxi_guest_local"
    private const val KEY_CODE = "guest_code"

    fun isGuest(ctx: Context): Boolean = !CloudAuth.hasSession(ctx.applicationContext)

    fun guestCode(ctx: Context): String {
        val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = p.getString(KEY_CODE, "").orEmpty()
        if (existing.startsWith("ZX-") && existing.length >= 11) return existing
        val fresh = GuestPolicy.guestCodeFromUuid(UUID.randomUUID())
        p.edit().putString(KEY_CODE, fresh).commit()
        return fresh
    }

    fun displayTitle(ctx: Context): String = if (isGuest(ctx)) "体验账号 · 本地模式" else "朝夕账号 · 已登录"
}
