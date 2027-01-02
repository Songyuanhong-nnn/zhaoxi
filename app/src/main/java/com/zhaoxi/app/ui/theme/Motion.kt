package com.zhaoxi.app.ui.theme

/**
 * 全局过渡动画参数与纯函数插值（不依赖 Android 框架，便于 JVM 单测直接验证曲线边界）。
 * 页面切换、内部子页切换、文字弹出与窗口弹窗共用同一组节奏，视觉统一且不生硬直跳。
 */
object MotionSpec {
    const val TAB_ENTER_MS: Int = 170
    const val SECTION_ENTER_MS: Int = 170

    /** Section 切换纯淡入曲线：0.55 -> 1.0，无位移无缩放，视觉干净不晃眼。 */
    fun sectionFadeAlpha(progress: Float): Float = 0.55f + 0.45f * clamp01(progress)
    const val DIALOG_ENTER_MS: Int = 320
    const val DIALOG_EXIT_MS: Int = 190
    const val TEXT_POP_MS: Int = 260

    fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

    /** 页面进场透明度：从 0.3 平滑升到 1，避免切页全黑/全白闪屏。 */
    fun screenAlpha(progress: Float): Float {
        val p = clamp01(progress)
        return 0.3f + 0.7f * p
    }

    /** 页面进场轻微推近：0.975 -> 1.0。 */
    fun screenScale(progress: Float): Float {
        val p = clamp01(progress)
        return 0.975f + 0.025f * p
    }

    /** 页面进场横向偏移比例（乘以滑移像素）：1 -> 0。 */
    fun screenSlideFactor(progress: Float): Float = 1f - clamp01(progress)

    /** 文字内容变化时「跳出来」的缩放曲线（配合阻尼弹簧从 0 -> 1 回弹，数值始终收敛到 1）。 */
    fun textPopScale(rawProgress: Float): Float {
        val p = rawProgress.coerceIn(0f, 1.25f)
        return 0.84f + 0.16f * p
    }

    fun textPopAlpha(rawProgress: Float): Float {
        val p = clamp01(rawProgress)
        return 0.4f + 0.6f * p
    }

    /** 按序号差判定切换方向：新序号更大（向后推进）返回 +1（新页从右侧滑入），更小（往回退）返回 -1（新页从左侧滑入），相等返回 0（仅淡入）。 */
    fun directionForIndexChange(fromIndex: Int, toIndex: Int): Float = when {
        toIndex > fromIndex -> 1f
        toIndex < fromIndex -> -1f
        else -> 0f
    }

    /** 已知有序切换容器的序号解析；未识别的无序 key 返回 null（不强行横移）。 */
    fun orderIndexOf(trigger: Any?): Int? = when (trigger) {
        is Int -> trigger
        is String -> when {
            trigger in listOf("today", "calendar", "rhythm", "me") -> listOf("today", "calendar", "rhythm", "me").indexOf(trigger)
            trigger in listOf("town", "classic", "rocket") -> listOf("town", "classic", "rocket").indexOf(trigger)
            else -> null
        }
        else -> null
    }

    /** 方向性页面切换位移因子：前进向左滑入，后退向右滑入。 */
    fun directionalOffsetPx(widthPx: Int, forward: Boolean, progress: Float): Float {
        val p = clamp01(progress)
        val dir = if (forward) 1f else -1f
        return (1f - p) * widthPx * 0.08f * dir
    }
}
