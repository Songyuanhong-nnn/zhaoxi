package com.zhaoxi.app.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 拍照 / 相册图片进入 OCR 前的预处理（全部本机完成）：
 *  1) 尺寸门：太小先放大（文字像素不足会掉字），太大缩小到上限；
 *  2) 倾斜校正：把彩色图转灰度、二值化，用小角度投影方差搜索（-10°~10°，步长 1°）找文字行最「平」的角度；
 *     倾斜角 ≥ 0.6° 才旋转，旋转后白底补边，避免黑角被当成笔画；
 *  3) 方向兜底在 OfflineOcr.recognizeBest 里：主方向识别字数太少时再试 90°/180°/270° 并取关键词最多的结果。
 *
 * 纯函数 estimateSkew 不依赖 Android，可直接 JVM 单测；Bitmap 操作只在 prepare/rotate 里。
 */
object OcrPreprocessor {

    data class Prepared(val bitmap: Bitmap, val scale: Float, val deskewDeg: Float)

    private const val MAX_W = 1800
    private const val MAX_H = 2600
    private const val MIN_SHORT = 900

    fun prepare(src: Bitmap): Prepared {
        val w = src.width; val h = src.height
        if (w <= 0 || h <= 0) return Prepared(src, 1f, 0f)
        var scaled = src
        var scale = 1f
        val shortSide = min(w, h)
        val longSide = max(w, h)
        when {
            shortSide < MIN_SHORT -> { scale = min(2f, MIN_SHORT / shortSide.toFloat()); scaled = scaleBitmap(src, scale) }
            longSide > MAX_H -> { scale = MAX_H / longSide.toFloat(); scaled = scaleBitmap(src, scale) }
        }
        // 灰度缩略图估角（宽 ≤ 420，够稳且快）
        val sw = min(420, scaled.width); val sh = max(1, (scaled.height * (sw / scaled.width.toFloat())).roundToInt())
        val small = scaleBitmap(scaled, sw / scaled.width.toFloat())
        val lum = IntArray(sw * sh)
        val px = IntArray(sw * sh)
        small.getPixels(px, 0, sw, 0, 0, sw, sh)
        for (i in px.indices) { val c = px[i]; lum[i] = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000 }
        val angle = estimateSkew(lum, sw, sh)
        val out = if (abs(angle) >= 0.6f) rotate(scaled, -angle) else scaled
        return Prepared(out, scale, angle)
    }

    /** 估算文字行倾斜角（度，顺时针为正）。lum 为 0..255 灰度；返回 -maxAngle..maxAngle。 */
    fun estimateSkew(lum: IntArray, w: Int, h: Int, maxAngle: Float = 10f, step: Float = 1f): Float {
        if (w < 20 || h < 20) return 0f
        // Otsu 阈值找「深色笔画」
        val hist = IntArray(256)
        for (v in lum) hist[v.coerceIn(0, 255)]++
        var sum = 0L; for (i in 0..255) sum += i.toLong() * hist[i]
        var sumB = 0L; var wB = 0; var bestVar = -1.0; var thr = 128
        val total = lum.size
        for (t in 0..255) {
            wB += hist[t]; if (wB == 0) continue
            val wF = total - wB; if (wF == 0) break
            sumB += t.toLong() * hist[t]
            val mB = sumB.toDouble() / wB; val mF = (sum - sumB).toDouble() / wF
            val v = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (v > bestVar) { bestVar = v; thr = t }
        }
        val dark = BooleanArray(w * h) { lum[it] <= thr }
        val darkCount = dark.count { it }
        if (darkCount < 20 || darkCount > w * h * 0.6) return 0f

        val stepPx = if (w > 300) 2 else 1
        val offset = (w * sin(Math.toRadians(maxAngle.toDouble()))).toInt() + 2
        val projSize = h + 2 * offset + 2
        val proj = IntArray(projSize)
        var bestAngle = 0f; var bestScore = -1.0
        var a = -maxAngle
        while (a <= maxAngle + 0.001f) {
            java.util.Arrays.fill(proj, 0)
            val rad = Math.toRadians(a.toDouble())
            val cs = cos(rad).toFloat(); val sn = sin(rad).toFloat()
            var y = 0
            while (y < h) {
                val row = y * w
                var x = 0
                while (x < w) {
                    if (dark[row + x]) {
                        val yy = (y * cs - (x - w / 2f) * sn).roundToInt() + offset
                        if (yy in 0 until projSize) proj[yy]++
                    }
                    x += stepPx
                }
                y += stepPx
            }
            // 行投影平方和：文字行越水平，峰值越尖
            var score = 0.0
            for (v in proj) score += v.toDouble() * v
            // 轻微先验：没有明显峰值时偏向 0°
            score *= 1.0 - 0.002 * abs(a)
            if (score > bestScore) { bestScore = score; bestAngle = a }
            a += step
        }
        return bestAngle
    }

    fun rotate(src: Bitmap, deg: Float): Bitmap {
        if (abs(deg) < 0.01f) return src
        val m = Matrix(); m.postRotate(deg)
        val w = src.width; val h = src.height
        val pts = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
        m.mapPoints(pts)
        val minX = min(min(pts[0], pts[2]), min(pts[4], pts[6]))
        val maxX = max(max(pts[0], pts[2]), max(pts[4], pts[6]))
        val minY = min(min(pts[1], pts[3]), min(pts[5], pts[7]))
        val maxY = max(max(pts[1], pts[3]), max(pts[5], pts[7]))
        val nw = (maxX - minX).roundToInt().coerceAtLeast(1)
        val nh = (maxY - minY).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(nw, nh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        m.postTranslate(-minX, -minY)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(src, m, paint)
        return out
    }

    private fun scaleBitmap(src: Bitmap, factor: Float): Bitmap {
        if (abs(factor - 1f) < 0.01f) return src
        val nw = (src.width * factor).roundToInt().coerceAtLeast(1)
        val nh = (src.height * factor).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }
}
