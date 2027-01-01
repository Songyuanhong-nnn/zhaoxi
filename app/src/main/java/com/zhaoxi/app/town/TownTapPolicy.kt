package com.zhaoxi.app.town

/**
 * 小镇点按互动策略（纯逻辑，JVM 可单测）。
 *
 * 小屏（竖屏未横屏 landscape=false）严格规则：
 * - 点击画布任何位置（地面、建筑、居民、热区、节日物件）都只做「移动到该点」，点哪里走哪里；
 * - 不得触发任何互动事件、热区动画、奖励、互动弹窗，也不会打断或取消已打开的弹窗状态；
 * - 小屏不显示常驻左下角提示文字，也不显示互动按钮；横屏（landscape=true）才可互动。
 */
object TownTapPolicy {
    const val SMALL_SCREEN_CAN_INTERACT = false

    fun canCanvasTapInteract(landscape: Boolean): Boolean = landscape

    fun canSmallScreenInteractButton(): Boolean = SMALL_SCREEN_CAN_INTERACT

    /** 小屏画布点击是否应当执行纯移动：非横屏恒为 true（注意与「能否互动」区分，避免写反取反条件导致小屏不移动）。 */
    fun smallScreenTapShouldWalk(landscape: Boolean): Boolean = !landscape

    /** 小屏点击位置的世界坐标落点钳制（纯移动目标点，永不携带 hotspotId）。 */
    fun smallScreenMoveTarget(wx: Float, wy: Float, isTownScene: Boolean, townW: Float, townH: Float): Pair<Float, Float> {
        return if (isTownScene) {
            Pair(wx.coerceIn(14f, townW - 14f), wy.coerceIn(46f, townH - 8f))
        } else {
            Pair(wx.coerceIn(28f, 332f), wy.coerceIn(76f, 224f))
        }
    }
}
