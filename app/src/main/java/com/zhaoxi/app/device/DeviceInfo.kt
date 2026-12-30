package com.zhaoxi.app.device

import android.content.Context
import android.os.Build
import java.util.Locale
import java.util.UUID

/** 设备与系统识别 + 屏幕布局档位（支持鸿蒙、MIUI/HyperOS、iPad/iOS、普通 Android 平板与手机）。 */
object DeviceInfo {
    const val MODE_AUTO = "auto"
    const val MODE_COMPACT = "compact"
    const val MODE_WIDE = "wide"
    private const val PREFS = "zhaoxi_device_prefs"

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun deviceId(ctx: Context): String {
        var id = prefs(ctx).getString("device_id", "").orEmpty()
        if (id.isBlank()) {
            id = UUID.randomUUID().toString().replace("-", "").take(24)
            prefs(ctx).edit().putString("device_id", id).apply()
        }
        return id
    }

    fun layoutMode(ctx: Context): String = prefs(ctx).getString("layout_mode", MODE_AUTO) ?: MODE_AUTO
    fun setLayoutMode(ctx: Context, mode: String) {
        val m = when (mode) { MODE_COMPACT, MODE_WIDE -> mode; else -> MODE_AUTO }
        prefs(ctx).edit().putString("layout_mode", m).apply()
    }

    /** 纯逻辑：根据厂商/型号/系统属性判断系统风味（便于 JVM 单测鸿蒙与小米分支）。 */
    fun osFlavor(brand: String, manufacturer: String, model: String, release: String, props: Map<String, String>): String {
        val b = (brand + " " + manufacturer).lowercase(Locale.ROOT)
        val hay = buildString {
            append(model.lowercase(Locale.ROOT)); append(' ')
            props.values.forEach { append(it.lowercase(Locale.ROOT)); append(' ') }
        }
        return when {
            b.contains("apple") || model.startsWith("iPad", true) -> "iPadOS"
            model.startsWith("iPhone", true) -> "iOS"
            hay.contains("harmony") || props["hw_sc.build.platform.version"]?.isNotBlank() == true -> {
                val v = props["hw_sc.build.platform.version"] ?: props.entries.firstOrNull { it.key.contains("harmony") }?.value.orEmpty()
                ("HarmonyOS " + v).trim()
            }
            props["ro.mi.os.version.name"]?.isNotBlank() == true || model.contains("HyperOS", true) -> "HyperOS ${props["ro.mi.os.version.name"]}".trim()
            props["ro.miui.ui.version.name"]?.isNotBlank() == true || b.contains("xiaomi") || b.contains("redmi") || b.contains("poco") -> {
                val v = props["ro.miui.ui.version.name"].orEmpty()
                if (v.isNotBlank()) "小米 MIUI $v" else "小米 Android"
            }
            props["ro.build.version.magic"]?.isNotBlank() == true -> "荣耀 MagicOS ${props["ro.build.version.magic"]}"
            props["ro.build.version.opporom"]?.isNotBlank() == true || props["ro.build.version.oplusrom"]?.isNotBlank() == true -> "ColorOS/Oplus"
            props["ro.vivo.os.version"]?.isNotBlank() == true -> "vivo OriginOS ${props["ro.vivo.os.version"]}"
            props["ro.build.version.emui"]?.isNotBlank() == true || b.contains("huawei") -> "EMUI/HarmonyOS ${props["ro.build.version.emui"].orEmpty()}".trim()
            props["ro.build.version.oneui"]?.isNotBlank() == true -> "Samsung One UI ${props["ro.build.version.oneui"]}"
            else -> "Android $release"
        }
    }

    @Volatile private var cachedProps: Map<String, String>? = null
    private fun systemProps(): Map<String, String> {
        cachedProps?.let { return it }
        val keys = listOf("hw_sc.build.platform.version", "ro.build.version.harmony", "ro.mi.os.version.name", "ro.miui.ui.version.name", "ro.build.version.magic", "ro.build.version.emui", "ro.build.version.oplusrom", "ro.vivo.os.version", "ro.build.version.oneui", "ro.build.display.id")
        val map = HashMap<String, String>()
        runCatching {
            val cls = Class.forName("android.os.SystemProperties")
            val m = cls.getMethod("get", String::class.java, String::class.java)
            for (k in keys) map[k] = (m.invoke(null, k, "") as? String).orEmpty()
        }
        val out: Map<String, String> = map
        cachedProps = out
        return out
    }

    fun osInfo(): String = osFlavor(Build.BRAND.orEmpty(), Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty(), Build.VERSION.RELEASE.orEmpty(), systemProps())

    fun modelName(): String {
        val man = Build.MANUFACTURER.orEmpty().trim()
        val mod = Build.MODEL.orEmpty().trim()
        if (mod.startsWith(man, ignoreCase = true)) return mod
        return listOf(man, mod).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "未知设备" }
    }

    fun platformLabel(): String {
        val os = osInfo()
        return when {
            os.startsWith("HarmonyOS", true) || os.startsWith("EMUI/HarmonyOS", true) -> "HarmonyOS"
            os.startsWith("iPadOS") || os.startsWith("iOS") -> "iOS/iPadOS"
            else -> "Android"
        }
    }

    fun deviceName(ctx: Context): String = prefs(ctx).getString("device_label", "")?.takeIf { it.isNotBlank() } ?: "${platformLabel()} · ${modelName()}"

    fun isTabletSize(ctx: Context): Boolean {
        val cfg = ctx.resources.configuration
        return cfg.smallestScreenWidthDp >= 600
    }

    fun customMinWidthDp(ctx: Context): Int = prefs(ctx).getInt("custom_min_width_dp", 600).coerceIn(400, 1600)
    fun setCustomMinWidthDp(ctx: Context, dp: Int) {
        prefs(ctx).edit().putInt("custom_min_width_dp", dp.coerceIn(400, 1600)).apply()
    }

    /** 自定义工具宫格列数：0 表示按档位自动，1..6 表示用户指定。 */
    fun customToolCols(ctx: Context): Int = prefs(ctx).getInt("custom_tool_cols", 0).coerceIn(0, 6)
    fun setCustomToolCols(ctx: Context, cols: Int) {
        prefs(ctx).edit().putInt("custom_tool_cols", cols.coerceIn(0, 6)).apply()
    }

    fun isWideLayout(ctx: Context): Boolean = when (layoutMode(ctx)) {
        MODE_COMPACT -> false
        MODE_WIDE -> true
        else -> ctx.resources.configuration.screenWidthDp >= customMinWidthDp(ctx)
    }

    /** 「我的」小工具宫格列数：手机紧凑 4 列、平板双栏 2 列大卡、自适应默认 3 列，用户填了列数优先用用户值。 */
    fun toolColumns(ctx: Context): Int {
        val custom = customToolCols(ctx)
        if (custom in 1..6) return custom
        return when (layoutMode(ctx)) {
            MODE_COMPACT -> 4
            MODE_WIDE -> 2
            else -> if (isWideLayout(ctx)) 2 else 3
        }
    }

    fun screenSummary(ctx: Context): String {
        val cfg = ctx.resources.configuration
        return "${cfg.screenWidthDp}×${cfg.screenHeightDp}dp (最小宽 ${cfg.smallestScreenWidthDp}dp)"
    }

    fun summary(ctx: Context): String = "${deviceName(ctx)} | 系统 ${osInfo()} | Android API ${Build.VERSION.SDK_INT} | ${screenSummary(ctx)} | 布局 ${layoutMode(ctx)}"
}
