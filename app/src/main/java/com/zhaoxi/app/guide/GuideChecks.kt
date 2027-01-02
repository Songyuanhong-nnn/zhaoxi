package com.zhaoxi.app.guide

import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.zhaoxi.app.ai.AiConfigStore
import com.zhaoxi.app.remote.RemoteAccessibilityService
import com.zhaoxi.app.sync.McpSync
import com.zhaoxi.app.ui.components.batteryUnrestricted
import com.zhaoxi.app.ui.components.exactAlarmAllowed
import com.zhaoxi.app.ui.components.notificationsAllowed

/** 配置向导 · 每步是否已就绪（Android 侧检测；自启动无法可靠检测，由用户手动标记）。 */
object GuideChecks {

    private const val PREFS = "zhaoxi_guide_flags"
    private const val KEY_AUTOSTART_OK = "autostart_ok"

    private val PROP_KEYS = listOf(
        "ro.mi.os.version.name", "ro.mi.os.version.code", "ro.miui.ui.version.name",
        "ro.build.version.emui", "hw_sc.build.platform.version", "ro.build.version.harmony",
        "ro.build.version.magic",
        "ro.build.version.oplusrom", "ro.build.version.opporom",
        "ro.vivo.os.version", "ro.vivo.os.name",
        "ro.build.version.oneui", "ro.build.version.release"
    )

    private fun sysProp(key: String): String = runCatching {
        val c = Class.forName("android.os.SystemProperties")
        val m = c.getMethod("get", String::class.java)
        (m.invoke(null, key) as? String).orEmpty()
    }.getOrDefault("")

    /** 识别当前手机的系统皮肤（HyperOS / HarmonyOS / ColorOS …），读不到属性时退回品牌名判断。 */
    fun deviceRom(ctx: Context): RomIdentity {
        val props = LinkedHashMap<String, String>()
        for (k in PROP_KEYS) {
            val v = sysProp(k)
            if (v.isNotBlank()) props[k] = v
        }
        return RomDetector.detect(Build.MANUFACTURER ?: "", Build.BRAND ?: "", props)
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun markAutostartDone(ctx: Context) {
        prefs(ctx).edit().putBoolean(KEY_AUTOSTART_OK, true).apply()
    }

    fun accessibilityEnabled(ctx: Context): Boolean {
        if (RemoteAccessibilityService.connected()) return true
        val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        // 可能是 "pkg/pkg.remote.RemoteAccessibilityService" 或 "pkg/.remote.RemoteAccessibilityService"
        return enabled.split(':').any { s ->
            s.startsWith(ctx.packageName + "/") && s.contains("RemoteAccessibilityService")
        }
    }

    fun usageAccessAllowed(ctx: Context): Boolean = runCatching {
        val appOps = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun unknownSourcesAllowed(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    fun isSatisfied(ctx: Context, id: GuideStepId): Boolean = when (id) {
        GuideStepId.OVERLAY -> Settings.canDrawOverlays(ctx)
        GuideStepId.ACCESSIBILITY -> accessibilityEnabled(ctx)
        GuideStepId.NOTIFICATIONS -> notificationsAllowed(ctx)
        GuideStepId.BATTERY -> batteryUnrestricted(ctx)
        GuideStepId.AUTOSTART -> prefs(ctx).getBoolean(KEY_AUTOSTART_OK, false)
        GuideStepId.EXACT_ALARM -> exactAlarmAllowed(ctx)
        GuideStepId.USAGE_ACCESS -> usageAccessAllowed(ctx)
        GuideStepId.UNKNOWN_SOURCES -> unknownSourcesAllowed(ctx)
        GuideStepId.AI_CONFIG -> AiConfigStore.load(ctx).configured
        GuideStepId.MCP_SYNC -> com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.isRunning() || com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.isEnabled(ctx)
    }

    /** 系统步骤里能自动检测完成（用于悬浮引导卡自动收卡）；自启动只能手动点「我已开启」。 */
    fun autoDetectable(id: GuideStepId): Boolean = id != GuideStepId.AUTOSTART
}
