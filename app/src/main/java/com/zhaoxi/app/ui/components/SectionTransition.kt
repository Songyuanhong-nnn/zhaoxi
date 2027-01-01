package com.zhaoxi.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.zhaoxi.app.ui.theme.MotionSpec

/**
 * 单页面树过渡修饰符：当 [trigger] 变化时，对现有容器播放「淡入 + 横向轻推 + 微缩放」进场动画。
 * 与 AnimatedContent 不同，它任何时刻只组合一棵子页面树，不会同时挂载两棵重型页面（如小镇 Canvas + 列表），
 * 动画读取只发生在 graphicsLayer 绘制阶段，不触发每帧重组。
 * 首次进入页面时直接以完成态呈现，不出现闪一下的加载跳变。
 */
@Composable
fun Modifier.sectionTransition(
    trigger: Any?,
    durationMs: Int = MotionSpec.SECTION_ENTER_MS,
    slideDp: Float = 14f,
    direction: Float = Float.NaN
): Modifier {
    val anim = remember { Animatable(1f) }
    val initialDone = remember { mutableStateOf(false) }
    val prevTrigger = remember { mutableStateOf<Any?>(null) }
    val dirState = remember { mutableStateOf(0f) }
    val density = LocalDensity.current
    val slidePx = with(density) { slideDp.dp.toPx() }
    LaunchedEffect(trigger) {
        if (!initialDone.value) {
            initialDone.value = true
            prevTrigger.value = trigger
        } else {
            val resolvedDir = if (!direction.isNaN()) direction else {
                val fromIdx = MotionSpec.orderIndexOf(prevTrigger.value)
                val toIdx = MotionSpec.orderIndexOf(trigger)
                if (fromIdx != null && toIdx != null) MotionSpec.directionForIndexChange(fromIdx, toIdx) else 0f
            }
            dirState.value = resolvedDir
            prevTrigger.value = trigger
            anim.snapTo(0f)
            anim.animateTo(1f, tween(durationMillis = durationMs, easing = FastOutSlowInEasing))
        }
    }
    return this.graphicsLayer {
        val p = anim.value
        alpha = MotionSpec.screenAlpha(p)
        translationX = MotionSpec.screenSlideFactor(p) * slidePx * dirState.value
        val s = MotionSpec.screenScale(p)
        scaleX = s
        scaleY = s
    }
}
