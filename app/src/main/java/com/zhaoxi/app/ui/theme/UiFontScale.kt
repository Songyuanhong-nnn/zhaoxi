package com.zhaoxi.app.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue

/** 全局字号缩放（适老大字模式）：只影响 sp 字号不影响 dp 卡片尺寸，存本机 SharedPreferences。 */
object UiFontScale {
    /** v2.29.2 全局基础字号上调一档（约大 1 号，+12%），与用户在设置里选的档位叠乘生效。 */
    const val BASE_BOOST = 1.12f

    var factor by mutableFloatStateOf(1f)
        private set

    fun load(ctx: Context) {
        val p = ctx.applicationContext.getSharedPreferences("zhaoxi_ui_font", Context.MODE_PRIVATE)
        factor = p.getFloat("factor", 1f).coerceIn(0.9f, 1.5f)
    }

    val effectiveFactor: Float get() = (factor * BASE_BOOST).coerceIn(0.95f, 1.65f)

    fun set(ctx: Context, f: Float) {
        val clean = f.coerceIn(0.9f, 1.5f)
        factor = clean
        ctx.applicationContext.getSharedPreferences("zhaoxi_ui_font", Context.MODE_PRIVATE)
            .edit().putFloat("factor", clean).apply()
    }
}
