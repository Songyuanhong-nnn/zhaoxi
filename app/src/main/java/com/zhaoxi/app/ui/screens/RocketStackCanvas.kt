package com.zhaoxi.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.RocketModelViewLogic
import kotlin.math.roundToInt
import kotlin.math.sin

private val SRC_BOX_CACHE = java.util.Collections.synchronizedMap(java.util.WeakHashMap<ImageBitmap, RocketModelViewLogic.SrcBox>())

internal fun srcBoxOf(bmp: ImageBitmap?, fallbackW: Int, fallbackH: Int): RocketModelViewLogic.SrcBox {
    if (bmp == null) return RocketModelViewLogic.SrcBox(0, 0, fallbackW, fallbackH)
    SRC_BOX_CACHE[bmp]?.let { return it }
    val box = runCatching {
        val ab = bmp.asAndroidBitmap()
        val w = ab.width; val h = ab.height
        val pixels = IntArray(w * h)
        ab.getPixels(pixels, 0, w, 0, 0, w, h)
        RocketModelViewLogic.computeAlphaBounds(w, h) { x, y -> pixels[y * w + x] ushr 24 }
    }.getOrElse { RocketModelViewLogic.SrcBox(0, 0, bmp.width.coerceAtLeast(1), bmp.height.coerceAtLeast(1)) }
    SRC_BOX_CACHE[bmp] = box
    return box
}

internal fun DrawScope.drawCroppedSprite(bmp: ImageBitmap, box: RocketModelViewLogic.SrcBox, cx: Float, cy: Float, w: Float, h: Float, alpha: Float = 1f) {
    if (alpha <= 0.01f || w <= 0.5f || h <= 0.5f) return
    drawImage(
        image = bmp,
        srcOffset = IntOffset(box.left.coerceAtLeast(0), box.top.coerceAtLeast(0)),
        srcSize = IntSize(box.width.coerceAtLeast(1), box.height.coerceAtLeast(1)),
        dstOffset = IntOffset((cx - w / 2f).roundToInt(), (cy - h / 2f).roundToInt()),
        dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
        alpha = alpha
    )
}

/**
 * 统一大模型箭体堆叠绘制：先画两侧助推器（裁剪后无重叠）、再画尾焰、最后画芯级本体（在上层自然遮盖接缝）。
 * 任何贴图为 null 时自动回退高细节矢量火箭模型，保证任何模式/任何机型都绝不会「没有火箭模型」。
 */
internal fun DrawScope.drawFullRocketStack(
    model: AstroCatalog.RocketModel,
    boosterCount: Int,
    hullTex: ImageBitmap?,
    boosterTex: ImageBitmap?,
    plumeTex: ImageBitmap?,
    cx: Float,
    bottomY: Float,
    maxStackW: Float,
    maxCoreH: Float,
    plumeH: Float,
    tSec: Float,
    alpha: Float = 1f,
    boosterAlpha: Float = alpha,
    boosterSpreadX: Float = 0f,
    boosterDropY: Float = 0f
) {
    val hullBox = srcBoxOf(hullTex, 140, 610)
    val bBox = srcBoxOf(boosterTex, 64, 444)
    val hullAspect = if (hullTex != null) hullBox.width.toFloat() / hullBox.height.toFloat() else 0.24f
    val bAspect = if (boosterTex != null) bBox.width.toFloat() / bBox.height.toFloat() else 0.14f
    val plan = RocketModelViewLogic.planStack(maxStackW, maxCoreH, hullAspect, bAspect, boosterCount)
    val coreCy = bottomY - plan.coreH / 2f

    // 1) 侧助推器尾焰（独立叠加）与助推器本体
    if (boosterAlpha > 0.01f && plan.boosters.isNotEmpty()) {
        for ((i, s) in plan.boosters.withIndex()) {
            val bx = cx + s.centerOffsetX + s.sideSign * boosterSpreadX
            val by = coreCy + s.centerOffsetY + boosterDropY
            if (plumeH > 4f && boosterDropY < plan.coreH) {
                drawVectorPlume(bx, by + s.h * 0.46f, s.w * 0.34f, plumeH * 0.55f, tSec + i, boosterAlpha * 0.8f)
            }
            if (boosterTex != null) {
                drawCroppedSprite(boosterTex, bBox, bx, by, s.w, s.h, boosterAlpha)
            } else {
                val bcol = Color(model.accentColorArgb)
                drawRoundRect(bcol.copy(alpha = boosterAlpha), topLeft = Offset(bx - s.w * 0.45f, by - s.h * 0.42f), size = Size(s.w * 0.9f, s.h * 0.88f), cornerRadius = CornerRadius(s.w * 0.3f))
            }
        }
    }

    // 2) 主尾焰（先画在箭体背后，喷口根部被箭体自然盖住）
    if (plumeH > 1f && plumeTex != null) {
        drawCroppedSprite(plumeTex, srcBoxOf(plumeTex, 120, 260), cx, bottomY - plan.coreH * 0.03f + plumeH * 0.42f, plan.coreW * 2.2f, plumeH * 1.2f, alpha = alpha * 0.92f)
    }
    drawVectorPlume(cx, bottomY - plan.coreH * 0.02f, plan.coreW * 0.42f, plumeH, tSec, alpha)

    // 3) 芯级本体（裁剪贴图 / 矢量高细节兜底）
    if (hullTex != null) {
        drawCroppedSprite(hullTex, hullBox, cx, coreCy, plan.coreW, plan.coreH, alpha)
    } else {
        val bodyCol = Color(model.bodyColorArgb).copy(alpha = alpha)
        val accent = Color(model.accentColorArgb).copy(alpha = alpha)
        val left = cx - plan.coreW / 2f
        drawRoundRect(
            Brush.horizontalGradient(listOf(bodyCol.copy(alpha = alpha * 0.85f), Color.White.copy(alpha = alpha), bodyCol.copy(alpha = alpha * 0.82f))),
            topLeft = Offset(left, bottomY - plan.coreH * 0.78f), size = Size(plan.coreW, plan.coreH * 0.78f), cornerRadius = CornerRadius(plan.coreW * 0.18f)
        )
        drawPath(
            androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, bottomY - plan.coreH)
                lineTo(left + plan.coreW * 0.1f, bottomY - plan.coreH * 0.72f)
                lineTo(left + plan.coreW * 0.9f, bottomY - plan.coreH * 0.72f)
                close()
            },
            bodyCol
        )
        drawRect(accent, topLeft = Offset(left, bottomY - plan.coreH * 0.56f), size = Size(plan.coreW, plan.coreH * 0.03f))
        drawRoundRect(Color(0xFF1E293B).copy(alpha = alpha), topLeft = Offset(cx - plan.coreW * 0.24f, bottomY - plan.coreH * 0.34f), size = Size(plan.coreW * 0.48f, plan.coreH * 0.12f), cornerRadius = CornerRadius(3f))
    }
}

private fun DrawScope.drawVectorPlume(x: Float, topY: Float, halfW: Float, length: Float, tSec: Float, alpha: Float) {
    if (alpha <= 0.02f || length <= 1f) return
    val flick = 1f + 0.08f * sin(tSec * 47f)
    val len = length * flick
    drawPath(
        androidx.compose.ui.graphics.Path().apply {
            moveTo(x - halfW * 0.9f, topY)
            quadraticBezierTo(x - halfW * 1.2f, topY + len * 0.35f, x, topY + len)
            quadraticBezierTo(x + halfW * 1.2f, topY + len * 0.35f, x + halfW * 0.9f, topY)
            close()
        },
        Brush.verticalGradient(listOf(Color(0xFFFFF8E1).copy(alpha = 0.96f * alpha), Color(0xFFFFB74D).copy(alpha = 0.85f * alpha), Color(0xFFFF5722).copy(alpha = 0f)), topY, topY + len)
    )
    drawPath(
        androidx.compose.ui.graphics.Path().apply {
            moveTo(x - halfW * 0.42f, topY)
            lineTo(x, topY + len * 0.62f)
            lineTo(x + halfW * 0.42f, topY)
            close()
        },
        Color(0xFFFFFFFF).copy(alpha = 0.85f * alpha)
    )
}
