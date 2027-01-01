package com.zhaoxi.app.town

/**
 * 小镇点按互动策略（纯逻辑，JVM 可单测）。
 *
 * 小屏（竖屏未横屏 landscape=false）严格规则：
 * - 点击画布任何位置（地面、建筑、居民、热区、节日物件）都只做「移动到该点」；
 * - 不得触发任何互动事件、热区动画、奖励、互动弹窗，也不会打断或取消已打开的弹窗状态；
 * - 小屏界面不显示互动按钮，只提示切到「横屏」后可互动。
 * 横屏（landscape=true）：摇杆移动 + 右下「互动」按钮触发互动（显式点击按钮走 explicit 通道避免防抖误吞）。
 */
object TownTapPolicy {
    const val SMALL_SCREEN_CAN_INTERACT = false

    fun canCanvasTapInteract(landscape: Boolean): Boolean = landscape

    fun canSmallScreenInteractButton(): Boolean = SMALL_SCREEN_CAN_INTERACT

    /** 小屏点击位置的世界坐标落点钳制（纯移动目标点，永不携带 hotspotId）。 */
    fun smallScreenMoveTarget(wx: Float, wy: Float, isTownScene: Boolean, townW: Float, townH: Float): Pair<Float, Float> {
        return if (isTownScene) {
            Pair(wx.coerceIn(14f, townW - 14f), wy.coerceIn(46f, townH - 8f))
        } else {
            Pair(wx.coerceIn(20f, 340f), wy.coerceIn(110f, 224f))
        }
    }
}
