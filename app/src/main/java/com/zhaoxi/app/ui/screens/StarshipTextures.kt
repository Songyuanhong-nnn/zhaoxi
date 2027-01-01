package com.zhaoxi.app.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.StarshipTextureCatalog
import com.zhaoxi.app.ui.components.Text
import kotlin.math.roundToInt

/**
 * 星舰贴图素材统一加载器与绘制助手。
 * - 所有 PNG 贴图从独立目录 `assets/textures/starship/` 读取并做内存 LRU 缓存，避免每帧重复解码。
 * - 任一贴图文件缺失或损坏时返回 null，调用方回退到原有矢量绘制或类型兜底贴图，保证绝不崩溃。
 */
object StarshipTextureCache {
    private const val MAX_ENTRIES = 140
    private val map = object : LinkedHashMap<String, ImageBitmap?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap?>?): Boolean = size > MAX_ENTRIES
    }

    @Synchronized
    fun get(ctx: Context, path: String): ImageBitmap? {
        if (map.containsKey(path)) return map[path]
        val bmp: ImageBitmap? = try {
            ctx.applicationContext.assets.open(path).use { ins ->
                BitmapFactory.decodeStream(ins)?.asImageBitmap()
            }
        } catch (_: Throwable) {
            null
        }
        map[path] = bmp
        return bmp
    }

    @Synchronized
    fun clear() { map.clear() }
}

@Composable
internal fun rememberStarshipTexture(path: String): ImageBitmap? {
    val ctx = LocalContext.current
    return remember(path) { StarshipTextureCache.get(ctx, path) }
}

/** 在给定矩形区域绘制贴图（保持调用方给定尺寸），返回是否真正绘制了贴图。 */
internal fun DrawScope.drawTextureRect(
    bmp: ImageBitmap?,
    left: Float,
    top: Float,
    w: Float,
    h: Float,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null
): Boolean {
    if (bmp == null || bmp.width <= 0 || bmp.height <= 0 || w <= 0f || h <= 0f) return false
    drawImage(
        image = bmp,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(bmp.width, bmp.height),
        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
        dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
        alpha = alpha.coerceIn(0f, 1f),
        colorFilter = colorFilter,
        filterQuality = FilterQuality.High
    )
    return true
}

internal fun DrawScope.drawTextureCentered(
    bmp: ImageBitmap?,
    cx: Float,
    cy: Float,
    w: Float,
    h: Float,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null
): Boolean = drawTextureRect(bmp, cx - w / 2f, cy - h / 2f, w, h, alpha, colorFilter)

/** 按位图原始宽高比居中绘制（不拉伸变形），返回绘制后的宽高对；失败返回 null。 */
internal fun DrawScope.drawTextureKeepAspect(
    bmp: ImageBitmap?,
    cx: Float,
    cy: Float,
    maxW: Float,
    maxH: Float,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null
): Pair<Float, Float>? {
    if (bmp == null || bmp.width <= 0 || bmp.height <= 0) return null
    val ratio = bmp.width.toFloat() / bmp.height.toFloat()
    var dw = maxW
    var dh = dw / ratio
    if (dh > maxH) { dh = maxH; dw = dh * ratio }
    return if (drawTextureCentered(bmp, cx, cy, dw, dh, alpha, colorFilter)) Pair(dw, dh) else null
}

@Composable
internal fun StarshipTextureImage(
    path: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    alpha: Float = 1f
) {
    val bmp = rememberStarshipTexture(path)
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = contentDescription, contentScale = ContentScale.Fit, alpha = alpha, modifier = modifier)
    }
}

/** 天体/空间站图标：优先专属贴图 -> 类型兜底贴图 -> 文本符号兜底。 */
@Composable
internal fun StarshipBodyIcon(dest: AstroCatalog.Destination, modifier: Modifier = Modifier) {
    val specific = rememberStarshipTexture(StarshipTextureCatalog.body(dest.id))
    val fallback = if (specific == null) rememberStarshipTexture(StarshipTextureCatalog.kindFallback(dest.kind)) else null
    val bmp = specific ?: fallback
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = dest.nameZh, contentScale = ContentScale.Fit, modifier = modifier)
    } else {
        val emoji = when (dest.kind) {
            AstroCatalog.DestKind.SPACE_STATION -> "🛰"
            AstroCatalog.DestKind.MOON -> "🌙"
            AstroCatalog.DestKind.PLANET -> "🪐"
            AstroCatalog.DestKind.STAR_SYSTEM -> "✨"
            AstroCatalog.DestKind.GALACTIC_CORE -> "🌌"
        }
        androidx.compose.foundation.layout.Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text(emoji)
        }
    }
}

@Composable
internal fun StarshipBoosterOptionIcon(boosterId: String, modifier: Modifier = Modifier) {
    StarshipTextureImage(
        path = StarshipTextureCatalog.boosterOptionIcon(boosterId),
        contentDescription = boosterId,
        modifier = modifier
    )
}
