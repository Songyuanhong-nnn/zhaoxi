package com.zhaoxi.app.guide

/**
 * 配置向导 · 机型 / 系统识别 + 各系统对应的设置入口与图文提示（纯逻辑，可 JVM 单测）。
 *
 * 目标：不同手机（小米 HyperOS/MIUI、华为 HarmonyOS/EMUI、荣耀 MagicOS、OPPO/一加/realme ColorOS、
 * vivo/iQOO OriginOS、三星 One UI、原生 Android）设置项的路径、组件名都不一样——先识别系统，
 * 再用对应的组件名直接跳到那一页，并在悬浮卡片上写清楚这台机器上该怎么点。
 */
enum class Rom { HYPEROS, EMUI, HARMONY, MAGICOS, COLOROS, ORIGINOS, ONEUI, STOCK, OTHER }

data class RomIdentity(val rom: Rom, val displayName: String)

/** 用 ComponentName(pkg, cls) 直跳某个系统页面（不存在时 startActivity 抛异常，由调用方换下一个）。 */
data class IntentSpec(val pkg: String, val cls: String)

object RomDetector {

    /** 清掉厂商版本号里的前缀 / 杂字符（如 "V15.0.3" → "15.0.3"）。 */
    private fun cleanVersion(raw: String): String {
        val t = raw.trim().removePrefix("V").removePrefix("v")
        val cut = t.takeWhile { it.isDigit() || it == '.' }
        return cut.trim('.')
    }

    /**
     * 用 Build.MANUFACTURER / BRAND 与系统属性（ro.miui.ui.version.name、ro.mi.os.version.name、
     * ro.build.version.emui、hw_sc.build.platform.version、ro.build.version.magic、ro.build.version.oplusrom、
     * ro.build.version.opporom、ro.vivo.os.version、ro.vivo.os.name、ro.build.version.oneui、ro.build.version.release）识别。
     */
    fun detect(manufacturer: String, brand: String, props: Map<String, String>): RomIdentity {
        val m = manufacturer.lowercase()
        val b = brand.lowercase()
        fun p(k: String): String = props[k]?.trim().orEmpty()

        // 小米 / Redmi / POCO：HyperOS 或 MIUI
        if (m.contains("xiaomi") || b.contains("xiaomi") || b.contains("redmi") || b.contains("poco")) {
            val hyper = p("ro.mi.os.version.name").ifBlank { p("ro.mi.os.version.code") }
            val miui = p("ro.miui.ui.version.name")
            return when {
                hyper.isNotBlank() -> RomIdentity(Rom.HYPEROS, "小米 HyperOS ${cleanVersion(hyper)}".trim())
                miui.isNotBlank() -> RomIdentity(Rom.HYPEROS, "小米 MIUI ${cleanVersion(miui)}".trim())
                else -> RomIdentity(Rom.HYPEROS, "小米 MIUI / HyperOS")
            }
        }
        // 华为 HarmonyOS / EMUI 与 荣耀 MagicOS
        // （老荣耀机型品牌是 HONOR 但跑 EMUI，没有 MagicOS 属性；新荣耀才有 ro.build.version.magic）
        val harmony = p("hw_sc.build.platform.version").ifBlank { p("ro.build.version.harmony") }
        val emui = p("ro.build.version.emui")
        val magic = p("ro.build.version.magic")
        val honorBrand = m.contains("honor") || b.contains("honor")
        if (magic.isNotBlank() || (honorBrand && emui.isBlank() && harmony.isBlank())) {
            val v = cleanVersion(magic)
            return RomIdentity(Rom.MAGICOS, if (v.isNotBlank()) "荣耀 MagicOS $v" else "荣耀 MagicOS")
        }
        if (m.contains("huawei") || b.contains("huawei") || honorBrand || harmony.isNotBlank() || emui.isNotBlank()) {
            if (harmony.isNotBlank()) return RomIdentity(Rom.HARMONY, "华为 HarmonyOS ${cleanVersion(harmony)}".trim())
            val v = cleanVersion(emui.removePrefix("EmotionUI_"))
            return RomIdentity(Rom.EMUI, if (v.isNotBlank()) "华为 EMUI $v" else "华为 EMUI")
        }
        // OPPO / 一加 / realme（ColorOS 系）
        val color = p("ro.build.version.oplusrom").ifBlank { p("ro.build.version.opporom") }
        val oneplus = m.contains("oneplus") || b.contains("oneplus")
        val realme = m.contains("realme") || b.contains("realme")
        val oppo = m.contains("oppo") || b.contains("oppo") || b.contains("oplus")
        if (oneplus || realme || oppo || color.isNotBlank()) {
            val who = when {
                oneplus -> "一加 "
                realme -> "realme "
                else -> "OPPO "
            }
            val v = cleanVersion(color)
            return RomIdentity(Rom.COLOROS, who + (if (v.isNotBlank()) "ColorOS $v" else "ColorOS"))
        }
        // vivo / iQOO（OriginOS / Funtouch）
        val origin = p("ro.vivo.os.version")
        val osName = p("ro.vivo.os.name")
        if (m.contains("vivo") || m.contains("iqoo") || b.contains("vivo") || b.contains("iqoo") || origin.isNotBlank()) {
            val who = if (m.contains("iqoo") || b.contains("iqoo")) "iQOO " else "vivo "
            val n = osName.ifBlank { "OriginOS" }
            val v = cleanVersion(origin)
            return RomIdentity(Rom.ORIGINOS, who + n + if (v.isNotBlank()) " $v" else "")
        }
        // 三星 One UI
        if (m.contains("samsung") || b.contains("samsung") || p("ro.build.version.oneui").isNotBlank()) {
            return RomIdentity(Rom.ONEUI, "三星 One UI")
        }
        // 原生（Pixel / Google）
        if (m.contains("google") || b.contains("google")) return RomIdentity(Rom.STOCK, "原生 Android（Pixel）")
        val rel = p("ro.build.version.release")
        return RomIdentity(Rom.OTHER, if (rel.isNotBlank()) "Android $rel（其他机型）" else "其他 Android 机型")
    }
}

object RomGuide {

    /** 这台机器有没有「自启动」这类可跳转的厂商页面；没有（原生 / 三星等）就不显示这一项。 */
    fun hasAutostart(rom: Rom): Boolean = autostartSpecs(rom).isNotEmpty()

    /** 各厂商「自启动 / 应用启动管理」页面的组件名，按优先级排列。 */
    fun autostartSpecs(rom: Rom): List<IntentSpec> = when (rom) {
        Rom.HYPEROS -> listOf(
            IntentSpec("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            IntentSpec("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartListActivity")
        )
        Rom.EMUI, Rom.HARMONY -> listOf(
            IntentSpec("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            IntentSpec("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"),
            IntentSpec("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")
        )
        Rom.MAGICOS -> listOf(
            IntentSpec("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            IntentSpec("com.hihonor.systemmanager", "com.hihonor.systemmanager.appcontrol.activity.StartupAppControlActivity")
        )
        Rom.COLOROS -> listOf(
            IntentSpec("com.oplus.safecenter", "com.oplus.safecenter.startupapp.StartupAppListActivity"),
            IntentSpec("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            IntentSpec("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity")
        )
        Rom.ORIGINOS -> listOf(
            IntentSpec("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
            IntentSpec("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgUpgradeSettings"),
            IntentSpec("com.iqoo.secure", "com.iqoo.secure.safeguard.PurviewTabActivity")
        )
        else -> emptyList()
    }

    /** 这台机器上，这一步具体要点哪里（中文）；英文模式用 [tip] 的 zh=false 分支。 */
    fun tip(id: GuideStepId, rom: Rom, zh: Boolean): String = when (id) {
        GuideStepId.OVERLAY -> if (zh) {
            "在列表里找到「朝夕」，打开「允许显示在其他应用的上层」；以后在别的页面会浮出引导卡。"
        } else {
            "Find Zhaoxi in the list and allow \"Display over other apps\" — a guide card will then float over other pages."
        }
        GuideStepId.ACCESSIBILITY -> when (rom) {
            Rom.HYPEROS -> if (zh) "设置 → 更多设置 → 无障碍 → 已下载的应用 → 找到「朝夕远控」打开开关"
            else "Settings → Additional settings → Accessibility → Downloaded apps → turn on Zhaoxi Remote"
            Rom.EMUI, Rom.HARMONY -> if (zh) "设置 → 辅助功能 → 无障碍 → 已安装的服务 → 找到「朝夕远控」打开开关"
            else "Settings → Accessibility features → Accessibility → Installed services → turn on Zhaoxi Remote"
            Rom.MAGICOS -> if (zh) "设置 → 辅助功能 → 无障碍 → 已安装的服务 → 找到「朝夕远控」打开开关"
            else "Settings → Accessibility features → Accessibility → Installed services → turn on Zhaoxi Remote"
            Rom.COLOROS -> if (zh) "设置 → 其他设置（或系统设置）→ 无障碍 → 已下载的应用 → 找到「朝夕远控」打开开关"
            else "Settings → Additional settings → Accessibility → Downloaded apps → turn on Zhaoxi Remote"
            Rom.ORIGINOS -> if (zh) "设置 → 快捷与辅助 → 无障碍 → 已下载的应用 → 找到「朝夕远控」打开开关"
            else "Settings → Shortcuts & accessibility → Accessibility → Downloaded apps → turn on Zhaoxi Remote"
            Rom.ONEUI -> if (zh) "设置 → 辅助功能 → 已安装的应用 → 找到「朝夕远控」打开开关"
            else "Settings → Accessibility → Installed apps → turn on Zhaoxi Remote"
            else -> if (zh) "在无障碍列表里找到「朝夕远控」并打开开关"
            else "Find Zhaoxi Remote in Accessibility and turn it on"
        }
        GuideStepId.NOTIFICATIONS -> if (zh) "打开「允许通知」；顺手把「任务提醒」「每日签到」等分类也保持开启"
        else "Turn on \"Allow notifications\" and keep the task / check-in categories on"
        GuideStepId.BATTERY -> when (rom) {
            Rom.HYPEROS -> if (zh) "在「省电策略」里选「无限制」；若弹出系统对话框，点「允许」"
            else "Under Battery saver policy pick \"No restrictions\"; tap Allow on the system dialog"
            Rom.EMUI, Rom.HARMONY -> if (zh) "在「耗电管理」里打开「允许后台活动」；弹窗时点「允许」"
            else "Under Power usage management enable \"Allow background activity\"; tap Allow on the dialog"
            Rom.MAGICOS -> if (zh) "在「耗电管理」里打开「允许后台活动」"
            else "Under Power usage management enable \"Allow background activity\""
            Rom.COLOROS -> if (zh) "在「耗电管理」里打开「允许后台运行 / 允许完全后台行为」；弹窗时点「允许」"
            else "Under Battery usage enable \"Allow background running / full background behaviour\"; tap Allow"
            Rom.ORIGINOS -> if (zh) "在「电池 → 后台耗电管理」里选「允许后台高耗电」"
            else "Under Battery → Background power consumption allow high background usage"
            Rom.ONEUI -> if (zh) "在「电池」里选「不受限制」"
            else "Under Battery pick \"Unrestricted\""
            else -> if (zh) "选择「不受限制 / 允许后台运行」，系统弹窗时点「允许」"
            else "Pick \"Unrestricted / allow background\", then Allow on the system dialog"
        }
        GuideStepId.AUTOSTART -> when (rom) {
            Rom.HYPEROS -> if (zh) "在「自启动管理」里找到「朝夕」并打开自启动开关"
            else "In Autostart find Zhaoxi and turn its switch on"
            Rom.EMUI, Rom.HARMONY -> if (zh) "在「应用启动管理」里找到「朝夕」，关闭「自动管理」，把自启动 / 关联启动 / 后台活动都打开"
            else "In App launch find Zhaoxi, turn off Auto manage, then enable auto-start, secondary launch and background activity"
            Rom.MAGICOS -> if (zh) "在「应用启动管理」里找到「朝夕」，关闭「自动管理」，打开允许自启动 / 后台活动"
            else "In App launch find Zhaoxi, turn off Auto manage and allow auto-start / background activity"
            Rom.COLOROS -> if (zh) "在「自启动管理」里找到「朝夕」并允许自启动"
            else "In Auto-start manager find Zhaoxi and allow it"
            Rom.ORIGINOS -> if (zh) "在「自启动」里允许「朝夕」，并在「后台高耗电」里允许"
            else "Allow Zhaoxi in Auto-start and in Background high power usage"
            else -> if (zh) "在系统设置里允许「朝夕」自启动 / 后台运行"
            else "Allow Zhaoxi to auto-start / run in background in system settings"
        }
        GuideStepId.EXACT_ALARM -> if (zh) "打开「允许设置闹钟和提醒」开关（部分机型叫「闹钟和提醒」）"
        else "Turn on \"Alarms & reminders\" (some phones name it differently)"
        GuideStepId.USAGE_ACCESS -> if (zh) "在「使用情况访问」列表里找到「朝夕」并允许"
        else "Find Zhaoxi in Usage access and allow it"
        GuideStepId.UNKNOWN_SOURCES -> if (zh) "打开「允许来自此来源的应用」，之后应用内更新才能安装"
        else "Turn on \"Allow from this source\" so in-app updates can install"
        GuideStepId.AI_CONFIG -> if (zh) "① 点一个服务商自动填地址和模型 → ② 粘贴 API Key → ③ 点「测试连接」通过后保存"
        else "1) Tap a provider to fill URL and model · 2) paste API Key · 3) Test connection, then Save"
        GuideStepId.MCP_SYNC -> if (zh) "① 复制 MCP 地址 → ② 填进手机 AI 助手（小爱 / 小布 / Bixby 等）的 MCP 配置 → ③ 回来点「测试」并打开自动同步"
        else "1) Copy the MCP URL · 2) paste it into your phone assistant's MCP settings · 3) come back, Test and enable auto sync"
    }
}
