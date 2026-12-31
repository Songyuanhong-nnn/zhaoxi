package com.zhaoxi.app.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.theme.MotionSpec

/**
 * 全局 Text：与 Material3 Text 参数一致，额外在英文模式下自动把中文界面文案翻成英文。
 * 页面代码把 `import androidx.compose.material3.Text` 换成这个即可，无需逐个改字符串。
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current
) {
    val translated = AppLang.tr(text)
    M3Text(
        text = translated,
        modifier = modifier.textPopOnChange(translated),
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = onTextLayout,
        style = style
    )
}

@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current
) {
    val raw = text.text
    val translated = AppLang.tr(raw)
    val actual = if (translated != raw) AnnotatedString(translated) else text
    M3Text(
        text = actual,
        modifier = modifier.textPopOnChange(actual.text),
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = onTextLayout,
        style = style
    )
}

/**
 * 文字内容变化时的「跳出来」过渡：缩放从 0.84 经阻尼弹簧回弹到 1，同时淡入。
 * 只在文字字符串本身变化时触发，首次组合直接稳定显示；缩放与透明度读取在 graphicsLayer 绘制阶段完成，不触发每帧重组。
 */
@Composable
private fun Modifier.textPopOnChange(currentKey: String): Modifier {
    val pop = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    val prevKey = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(currentKey) {
        val old = prevKey.value
        prevKey.value = currentKey
        if (old != null && old != currentKey) {
            pop.snapTo(0f)
            pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.56f, stiffness = 460f))
        }
    }
    return this.graphicsLayer {
        val p = pop.value
        if (p < 0.999f || p > 1.001f) {
            val s = MotionSpec.textPopScale(p)
            scaleX = s
            scaleY = s
            alpha = MotionSpec.textPopAlpha(p)
        }
    }
}
