package com.zhaoxi.app.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 轻量应用内语言（中文 / English）：
 *  - 只存本机 SharedPreferences，不跟随系统也能手动切换；
 *  - `code` 是 Compose 状态，切换后读取过 t() 的界面会自动重组；
 *  - t(zh, en) 的英文覆盖主要界面骨架、导航、工具名、节奏页与英语背诵、设置与记账；
 *    少量长说明与系统弹窗仍为中文（见交付说明的边界）。
 */
object AppLang {
    var code by mutableStateOf("zh")
        private set
    private const val PREFS = "zhaoxi_settings"
    private const val KEY = "lang"

    fun init(context: Context) {
        code = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "zh") ?: "zh"
    }

    fun set(context: Context, lang: String) {
        code = if (lang == "en") "en" else "zh"
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, code).apply()
    }

    fun t(zh: String, en: String): String = if (code == "en") en else zh

    /**
     * 运行时兜底翻译：英文模式下把所有仍含中文的界面文本按内置词典与模板规则翻成英文。
     * 用户自己输入的内容（标题、备注）不会命中词典，保持原样。
     */
    fun tr(text: String): String {
        if (code != "en" || text.isEmpty()) return text
        if (text.none { it in '\u4e00'..'\u9fff' }) return text
        EN_STATIC[text]?.let { return it }
        // 档案副标题是嵌套模板拼接出来的，单独处理：前缀逐段翻译后再接英文后缀
        if (text.endsWith("· 首页学习工具按档案排序")) {
            val prefix = text.removeSuffix("· 首页学习工具按档案排序").trim(' ', '·')
            val p2 = prefix.split(" · ").joinToString(" · ") { tr(it.trim()) }
            return if (p2.isBlank()) "Home tools sorted for your profile" else "$p2 · Home tools sorted for your profile"
        }
        for (rule in EN_RULES) {
            val m = rule.regex.matchEntire(text) ?: continue
            if (m.groupValues.size <= rule.order.size) continue
            val sb = StringBuilder(rule.parts[0])
            rule.order.forEachIndexed { i, idx ->
                sb.append(m.groupValues[idx + 1])
                if (i + 1 < rule.parts.size) sb.append(rule.parts[i + 1])
            }
            return sb.toString()
        }
        return text
    }
}
