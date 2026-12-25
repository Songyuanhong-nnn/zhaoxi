package com.zhaoxi.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * v2.7.2：
 * 1) 全屏覆盖层（桌面组件预览 / 习惯 / 课表 / 档案 / 背单词 / 拆解 / 内嵌网页 / 新闻阅读）
 *    都铺在主界面之上，但 Compose 只对「可点击区域」分发手势 —— 之前点在覆盖层的空白处
 *    （例如组件页右上角「4×4」）会穿透到下层设置页的主题/语言按钮。根布局加 blockTouches()
 *    后把整层点击吃掉，子按钮仍正常工作。
 * 2) 圈选式导览：真实控件用 tourAnchor("key") 把位置登记到 TourAnchors，导览层据此画光圈。
 */
@Composable
fun Modifier.blockTouches(): Modifier {
    val source = remember { MutableInteractionSource() }
    return this.clickable(interactionSource = source, indication = null) { /* 只拦截穿透 */ }
}

object TourAnchors {
    val map = mutableStateMapOf<String, Rect>()
    fun clear() = map.clear()
}

fun Modifier.tourAnchor(key: String): Modifier = this.onGloballyPositioned { coords ->
    val r = coords.boundsInRoot()
    if (TourAnchors.map[key] != r) TourAnchors.map[key] = r
}
