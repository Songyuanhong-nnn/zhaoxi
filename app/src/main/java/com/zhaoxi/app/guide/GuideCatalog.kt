package com.zhaoxi.app.guide

/**
 * 配置向导 · 步骤目录（纯数据，可单测）。
 *
 * 两类步骤：
 * - [GuideGroup.SYSTEM]：需要去系统设置页开启，点一下自动跳到这台机器对应的页面，并（已授权悬浮窗时）
 *   在屏幕上方浮出可拖动的引导卡，逐字告诉你点哪里；开启后自动识别并收卡返回。
 * - [GuideGroup.IN_APP]：应用内配置（AI 接口 = API 配置、MCP 日程同步），点一下直接打开对应页面，
 *   悬浮引导卡同样跟着提示，配置完成自动识别。
 *
 * 顺序：先悬浮引导（后面几步才能浮卡）→ 无障碍（远控）→ 通知 → 后台运行 → 自启动（仅厂商机型）→
 *       精确闹钟 → 使用情况访问 → 安装未知应用 → AI 接口 → MCP 日程同步。
 */
enum class GuideStepId {
    OVERLAY, ACCESSIBILITY, NOTIFICATIONS, BATTERY, AUTOSTART, EXACT_ALARM, USAGE_ACCESS, UNKNOWN_SOURCES,
    AI_CONFIG, MCP_SYNC
}

enum class GuideGroup { SYSTEM, IN_APP }

data class GuideStepSpec(
    val id: GuideStepId,
    val group: GuideGroup,
    val titleZh: String,
    val titleEn: String,
    val descZh: String,
    val descEn: String
)

object GuideCatalog {

    /** 全部步骤（固定顺序）。[visibleSteps] 会按机型过滤。 */
    val steps: List<GuideStepSpec> = listOf(
        GuideStepSpec(
            GuideStepId.OVERLAY, GuideGroup.SYSTEM,
            "悬浮引导", "Floating guide",
            "允许显示在其他应用上层：跳到系统设置时，屏幕上方会浮出操作卡（可拖动），照着点就行。建议最先开。",
            "Allow display over other apps: a draggable guide card floats on top of Settings while you follow the steps. Turn this on first."
        ),
        GuideStepSpec(
            GuideStepId.ACCESSIBILITY, GuideGroup.SYSTEM,
            "无障碍服务 · 手机远控", "Accessibility · Phone remote",
            "打开「朝夕远控」无障碍服务，另一台手机才能远程翻页、移动光标并点击本机。",
            "Enable Zhaoxi Remote accessibility so another phone can flip pages, move the cursor and tap on this one."
        ),
        GuideStepSpec(
            GuideStepId.NOTIFICATIONS, GuideGroup.SYSTEM,
            "通知权限", "Notifications",
            "任务提醒、作业截止、每日签到提醒需要它。",
            "Needed for task reminders, homework deadlines and the daily check-in reminder."
        ),
        GuideStepSpec(
            GuideStepId.BATTERY, GuideGroup.SYSTEM,
            "后台运行（电池优化）", "Background (battery)",
            "关闭电池优化，切到别的 App 或息屏后提醒与远控不被系统中断。",
            "Disable battery optimisation so reminders and remote control survive switching apps or screen-off."
        ),
        GuideStepSpec(
            GuideStepId.AUTOSTART, GuideGroup.SYSTEM,
            "自启动与后台", "Auto-start & background",
            "厂商系统清理后台时保住朝夕；开机后自动恢复提醒。各机型路径不同，已按你的系统写好。",
            "Keep Zhaoxi alive when the OEM cleaner runs and restore reminders after reboot. Paths follow your phone's ROM."
        ),
        GuideStepSpec(
            GuideStepId.EXACT_ALARM, GuideGroup.SYSTEM,
            "精确闹钟", "Exact alarms",
            "准点触发提醒；未开启时系统可能延迟 1–3 分钟。",
            "Fire reminders on time; without it the system may delay them by 1–3 minutes."
        ),
        GuideStepSpec(
            GuideStepId.USAGE_ACCESS, GuideGroup.SYSTEM,
            "使用情况访问", "Usage access",
            "统计屏幕使用时间、做屏幕使用提醒时用。",
            "Used for screen-time statistics and screen-use reminders."
        ),
        GuideStepSpec(
            GuideStepId.UNKNOWN_SOURCES, GuideGroup.SYSTEM,
            "安装未知应用", "Install unknown apps",
            "应用内检查更新后安装新版本 APK 时需要。",
            "Needed when installing a new APK after an in-app update check."
        ),
        GuideStepSpec(
            GuideStepId.AI_CONFIG, GuideGroup.IN_APP,
            "AI 接口（API 配置）", "AI API config",
            "填兼容 OpenAI 的 Base URL、API Key 与模型名；配好后可做详细拆解、作业教学与图片识别。",
            "Fill in an OpenAI-compatible Base URL, API Key and model to unlock detailed breakdown, tutoring and image parsing."
        ),
        GuideStepSpec(
            GuideStepId.MCP_SYNC, GuideGroup.IN_APP,
            "MCP 日程同步", "MCP schedule sync",
            "把 MCP 地址填进手机 AI 助手（小爱 / 小布 / Bixby 等），一句话就能记日程进朝夕。",
            "Paste the MCP URL into your phone assistant (Xiao Ai / Breeno / Bixby …) to add schedules with one sentence."
        )
    )

    private val byId: Map<GuideStepId, GuideStepSpec> = steps.associateBy { it.id }

    fun specOf(id: GuideStepId): GuideStepSpec = byId.getValue(id)

    /** 按机型过滤：没有厂商自启动页面的系统（原生 / 三星）不显示自启动步骤。 */
    fun visibleSteps(rom: Rom): List<GuideStepSpec> =
        steps.filter { it.id != GuideStepId.AUTOSTART || RomGuide.hasAutostart(rom) }

    fun indexIn(rom: Rom, id: GuideStepId): Int = visibleSteps(rom).indexOfFirst { it.id == id }

    /** 悬浮引导卡上的文案：标题 + 这台机器要点哪里。 */
    fun tip(id: GuideStepId, rom: Rom, zh: Boolean): String = RomGuide.tip(id, rom, zh)

    fun title(id: GuideStepId, zh: Boolean): String = specOf(id).let { if (zh) it.titleZh else it.titleEn }

    fun desc(id: GuideStepId, zh: Boolean): String = specOf(id).let { if (zh) it.descZh else it.descEn }

    /** 引导卡的小标题，例如「配置引导 · 2/9 · 小米 HyperOS」。 */
    fun cardCaption(rom: RomIdentity, id: GuideStepId, zh: Boolean): String {
        val list = visibleSteps(rom.rom)
        val idx = list.indexOfFirst { it.id == id }
        val pos = if (idx >= 0) "${idx + 1}/${list.size}" else ""
        return if (zh) "配置引导 · $pos · 已识别 ${rom.displayName}" else "Setup guide · $pos · ${rom.displayName}"
    }
}
