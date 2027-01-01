package com.zhaoxi.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 星舰面板专用固定高对比色板（不随 App 浅色/深色模式翻转）。
 *
 * 星舰外层固定为深空蓝紫宇宙背景，内部信息卡片统一固定为浅底深字：
 * 避免深色模式下 CardWhite 变近黑、TealSoft 变深绿，而部分说明文字或底衬与背景对比度下降导致「同深同浅看不清」。
 */
object StarUi {
    val Card: Color = Color(0xFFFFFFFF)
    val Surface: Color = Color(0xFFF4F7FB)
    val Subtle: Color = Color(0xFFE8EEF6)
    val Ink: Color = Color(0xFF0F172A)
    val InkSoft: Color = Color(0xFF334155)
    val InkFaint: Color = Color(0xFF475569)
    val Line: Color = Color(0xFFD6E0EC)
    val TealSoft: Color = Color(0xFFDFF5EE)
    val TealStrong: Color = Color(0xFF0A6E5C)
    val Teal: Color = Color(0xFF0B7D6A)
    val CoralSoft: Color = Color(0xFFFFE8E0)
    val CoralStrong: Color = Color(0xFFB82E16)
    val LimeSoft: Color = Color(0xFFF0F8C9)
    val AmberSoft: Color = Color(0xFFFFF1D6)
    val AmberStrong: Color = Color(0xFF8A5300)
    val VioletSoft: Color = Color(0xFFECE9FF)
    val VioletStrong: Color = Color(0xFF4A3FD6)
}
