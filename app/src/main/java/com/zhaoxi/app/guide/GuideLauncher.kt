package com.zhaoxi.app.guide

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.zhaoxi.app.ui.components.openAppNotificationSettings
import com.zhaoxi.app.ui.components.openBatterySettings
import com.zhaoxi.app.ui.components.openExactAlarmSettings

/**
 * 配置向导 · 系统设置跳转。
 * 按机型优先直跳厂商页面（如小米自启动、华为应用启动管理），组件不存在就依次换下一个，
 * 最后退回标准 Settings 页面 / 应用详情，保证「点了就一定能到某个能改的地方」。
 */
object GuideLauncher {

    private fun start(ctx: Context, intent: Intent): Boolean =
        runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)

    private fun startSpecs(ctx: Context, specs: List<IntentSpec>): Boolean {
        for (s in specs) {
            if (s.pkg.isBlank() || s.cls.isBlank()) continue
            if (start(ctx, Intent().setComponent(ComponentName(s.pkg, s.cls)))) return true
        }
        return false
    }

    /**
     * 悬浮引导卡：只有「允许显示在其他应用上层」已授权、且不是「悬浮引导」这一步本身时才浮出。
     * 返回是否已浮出。
     */
    fun startOverlayIfPossible(ctx: Context, id: GuideStepId): Boolean {
        if (id == GuideStepId.OVERLAY) return false
        // 有悬浮窗权限 → 普通悬浮卡；没权限但无障碍服务已开 → 借无障碍浮层（系统设置页上也显示）
        val canOverlay = GuideChecks.isSatisfied(ctx, GuideStepId.OVERLAY) || com.zhaoxi.app.remote.RemoteAccessibilityService.connected()
        if (!canOverlay) return false
        return runCatching { GuideOverlayService.start(ctx, id); true }.getOrDefault(false)
    }

    /** 打开这一步对应的系统页面；返回是否至少命中一个页面。 */
    fun openSystemSetting(ctx: Context, id: GuideStepId, rom: Rom = GuideChecks.deviceRom(ctx).rom): Boolean =
        when (id) {
            GuideStepId.OVERLAY ->
                start(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                    || start(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                    || openAppDetailsSettings(ctx)
            GuideStepId.ACCESSIBILITY ->
                start(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) || openAppDetailsSettings(ctx)
            GuideStepId.NOTIFICATIONS -> {
                runCatching { openAppNotificationSettings(ctx) }.isSuccess
            }
            GuideStepId.BATTERY -> {
                runCatching { openBatterySettings(ctx) }.isSuccess
            }
            GuideStepId.AUTOSTART ->
                startSpecs(ctx, RomGuide.autostartSpecs(rom)) || openAppDetailsSettings(ctx)
            GuideStepId.EXACT_ALARM -> runCatching { openExactAlarmSettings(ctx) }.isSuccess
            GuideStepId.USAGE_ACCESS ->
                start(ctx, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) || openAppDetailsSettings(ctx)
            GuideStepId.UNKNOWN_SOURCES ->
                start(ctx, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
                    || openAppDetailsSettings(ctx)
            GuideStepId.AI_CONFIG, GuideStepId.MCP_SYNC -> false
        }

    /** openAppDetailsSettings 不返回结果，这里补一个可判定的版本。 */
    private fun openAppDetailsSettings(ctx: Context): Boolean =
        start(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
}
