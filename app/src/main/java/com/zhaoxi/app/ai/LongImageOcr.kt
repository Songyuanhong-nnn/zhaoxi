package com.zhaoxi.app.ai

import android.graphics.Bitmap

/**
 * 超长图 / 超高分辨率截图识别入口：
 * - 长宽比 ≥2.3 或高度 >3000 的图片走「竖向重叠切片 + 核心带归属」：
 *   直接从原图切源片（不先放大整张 1.9 万像素高的位图，峰值内存只有一小片，杜绝 OOM），
 *   每片放大到目标宽度后识别，只保留中心落在该片「核心区间」内的文字行——既不丢边界字，也不重复；
 * - 普通照片走 OfflineOcr.recognizeBest（含放大、倾斜校正与方向兜底）。
 */
object LongImageOcr {

    fun isLongImage(src: Bitmap): Boolean = src.height.toFloat() / src.width.coerceAtLeast(1) >= 2.3f || src.height > 3000

    suspend fun recognizeAuto(src: Bitmap): OcrPageResult =
        if (isLongImage(src)) recognizeLong(src) else OfflineOcr.recognizeBest(src)

    /**
     * 正方课表「表格」超长截图专用：按星期列竖条切分 + 灰度对比度拉伸 + 放大留白边 + 核心带归属 OCR。
     * - 每列单独成图，ML Kit 绝不会把相邻两列文字并成一行；
     * - 星期几由几何列位置直接确定（即使 OCR 把「星」读成「單/早」，列号依然准确），课程文字组成带「星期X」标题的文本供本地/AI 解析。
     */
    suspend fun recognizeLongByColumns(src: Bitmap): Map<Int, List<com.zhaoxi.app.ai.OcrBoxLine>> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val sw = src.width.coerceAtLeast(1)
        val sh = src.height.coerceAtLeast(1)
        // 1) 用顶部表头条估星期列中心（支持「星」被误读成「單/早」：只抓后缀星期字「一二三四五六日天」）
        val headerSrcH = minOf(sh, (sw * 1.2f).toInt()).coerceAtLeast(160)
        val centersByWd = mutableMapOf<Int, Float>()
        runCatching {
            val hbRaw = Bitmap.createBitmap(src, 0, 0, sw, headerSrcH)
            val hbUp = Bitmap.createScaledBitmap(hbRaw, 1100, (headerSrcH * (1100f / sw)).toInt().coerceAtLeast(200), true)
            val hr = OfflineOcr.recognize(hbUp)
            val scaleH = sw.toFloat() / hbUp.width
            val cn = mapOf('一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '日' to 7, '天' to 7)
            val pts = mutableListOf<Pair<Int, Float>>()
            for (l in hr.lines) {
                if (l.text.length > 20) continue
                val matches = Regex("""[期早星]\s*([一二三四五六日天])""").findAll(l.text).toList()
                for (m in matches) {
                    val wd = cn[m.groupValues[1].first()] ?: continue
                    val ratio = (m.range.first + 1.5f) / l.text.length.coerceAtLeast(1)
                    val cx = ((l.left + l.right) * ratio * scaleH).toFloat()
                    if (wd !in centersByWd || wd == centersByWd.size) centersByWd[wd] = cx
                    pts.add(wd to cx)
                }
            }
            if (pts.isNotEmpty()) {
                val grouped = pts.groupBy({ it.first }, { it.second }).mapValues { it.value.average().toFloat() }
                // 最小二乘拟合 cx(wd) = a + b*wd，排除偏离过大的误检点
                val xs = grouped.keys.map { it.toDouble() }
                val ys = grouped.values.map { it.toDouble() }
                val mx = xs.average(); val my = ys.average()
                val b = xs.indices.fold(0.0) { acc, i -> acc + (xs[i] - mx) * (ys[i] - my) }
                val denom = xs.fold(0.0) { acc, v -> acc + (v - mx) * (v - mx) }
                var slope = if (denom > 0.1) (b / denom).toFloat() else sw * 0.105f
                if (slope !in (sw * 0.075f)..(sw * 0.15f)) slope = sw * 0.105f
                val intercept = (my - slope * mx).toFloat()
                for (wd in 1..7) centersByWd[wd] = (intercept + slope * wd).coerceIn(20f, sw - 20f)
            }
            if (hbUp !== hbRaw) hbUp.recycle()
            hbRaw.recycle()
        }
        if (centersByWd.size < 4) {
            // 教务「表格」标准 7 列位置回退：首列约 0.245W、列距约 0.105W（左起还有时间段与节次两窄列）
            val slope = sw * 0.105f
            val a = sw * 0.14f
            for (wd in 1..7) centersByWd[wd] = (a + slope * wd).coerceIn(30f, sw - 30f)
        }
        val sortedCx = (1..7).map { centersByWd[it] ?: ((sw * (0.14f + 0.105f * it))).toFloat() }
        val pitch = (sortedCx[6] - sortedCx[0]) / 6f
        val colBoundsX = (1..7).map { wd ->
            val cx = sortedCx[wd - 1]
            val lB = if (wd == 1) (cx - pitch * 0.5f).toInt().coerceAtLeast(0) else ((sortedCx[wd - 2] + cx) / 2f).toInt()
            val rB = if (wd == 7) (cx + pitch * 0.5f).toInt().coerceAtMost(sw) else ((cx + sortedCx[wd]) / 2f).toInt()
            Triple(wd, lB, maxOf(lB + 10, rB))
        }

        val result = mutableMapOf<Int, MutableList<OcrBoxLine>>()
        // 表头下方的正文起始 Y：用表头文字最底行约 y=165 估算，或用内容区顶部
        val contentTopSrc = (sortedCx.let { 0 } + ((sw * 0.40f).toInt())).coerceIn(80, (sh * 0.25f).toInt().coerceAtLeast(100))

        for ((wd, lB, rB) in colBoundsX) {
            val cwSrc = (rB - lB).coerceAtLeast(16)
            // 让源图 ~8px 小字放大到约 32px（scale≈4.0）
            val scale = (165f / cwSrc).coerceIn(2.6f, 5.2f)
            val coreSrcH = (1050f / scale).toInt().coerceIn(120, 320)
            val marginSrc = (70f / scale).toInt().coerceIn(14, 40)
            val upW = (cwSrc * scale).toInt().coerceAtLeast(80)
            val padW = (upW * 1.35f).toInt().coerceAtLeast(260)
            val padLeft = (padW - upW) / 2f
            val wdLines = mutableListOf<OcrBoxLine>()

            var coreTop = contentTopSrc
            while (coreTop < sh) {
                val coreBottom = minOf(sh, coreTop + coreSrcH)
                val sliceTop = maxOf(contentTopSrc - marginSrc, maxOf(0, coreTop - marginSrc))
                val sliceBottom = minOf(sh, coreBottom + marginSrc)
                val sliceH = (sliceBottom - sliceTop).coerceAtLeast(16)
                val upH = (sliceH * scale).toInt().coerceAtLeast(80)
                var rawCrop: Bitmap? = null
                var upBmp: Bitmap? = null
                var padded: Bitmap? = null
                try {
                    rawCrop = Bitmap.createBitmap(src, lB.coerceAtMost(sw - 1), sliceTop, minOf(cwSrc, sw - lB.coerceAtMost(sw - 1)).coerceAtLeast(1), sliceH)
                    upBmp = Bitmap.createScaledBitmap(rawCrop, upW, upH, true)
                    val pb = Bitmap.createBitmap(padW, upH, Bitmap.Config.ARGB_8888)
                    padded = pb
                    val canvas = android.graphics.Canvas(pb)
                    canvas.drawColor(android.graphics.Color.WHITE)
                    canvas.drawBitmap(upBmp, padLeft, 0f, null)
                    val r = OfflineOcr.recognize(pb)
                    for (l in r.lines) {
                        if (l.text.isBlank()) continue
                        val srcCy = sliceTop + ((l.top + l.bottom) / 2f) / scale
                        val inCore = srcCy >= coreTop && (srcCy < coreBottom || coreBottom == sh)
                        if (!inCore) continue
                        val top0 = (sliceTop + l.top / scale).toInt()
                        val bot0 = maxOf(top0 + 4, (sliceTop + l.bottom / scale).toInt())
                        val left0 = ((l.left - padLeft) / scale + lB).toInt()
                        val right0 = maxOf(left0 + 4, ((l.right - padLeft) / scale + lB).toInt())
                        wdLines.add(OcrBoxLine(l.text.trim(), left0, top0, right0, bot0))
                    }
                } catch (_: Throwable) {
                } finally {
                    if (upBmp != null && upBmp !== rawCrop && !upBmp.isRecycled) runCatching { upBmp.recycle() }
                    if (padded != null && !padded.isRecycled) runCatching { padded.recycle() }
                    if (rawCrop != null && !rawCrop.isRecycled) runCatching { rawCrop.recycle() }
                }
                coreTop = coreBottom
            }
            result[wd] = wdLines.sortedBy { it.top }.toMutableList()
        }
        result.filterValues { it.isNotEmpty() }
    }

    suspend fun recognizeLong(src: Bitmap): OcrPageResult {
        val sw = src.width.coerceAtLeast(1)
        val sh = src.height.coerceAtLeast(1)
        // 目标放大后宽度：超窄课表截图（如宽 381px 排 9 列）放大到 1200px，让 9px 小字放大到约 28px 供 ML Kit 识别
        val targetW = when {
            sw < 450 -> 1200
            sw < 700 -> 1350
            sw < 1100 -> 1500
            else -> minOf(sw, 1800)
        }.coerceAtMost(1800)
        val scale = targetW.toFloat() / sw
        // 放大后核心切片高度 ~1100px，对应原图高度按比例换算
        val coreSrcH = (1100f / scale).toInt().coerceIn(300, 1400)
        val marginSrcPx = (120f / scale).toInt().coerceIn(30, 160)

        val all = mutableListOf<OcrBoxLine>()
        var coreTopSrc = 0
        while (coreTopSrc < sh) {
            val coreBottomSrc = minOf(sh, coreTopSrc + coreSrcH)
            val sliceTop = maxOf(0, coreTopSrc - marginSrcPx)
            val sliceBottom = minOf(sh, coreBottomSrc + marginSrcPx)
            val srcSliceH = (sliceBottom - sliceTop).coerceAtLeast(1)
            var rawSlice: Bitmap? = null
            var upSlice: Bitmap? = null
            try {
                rawSlice = Bitmap.createBitmap(src, 0, sliceTop, sw, srcSliceH)
                upSlice = if (targetW != sw) Bitmap.createScaledBitmap(rawSlice, targetW, (srcSliceH * scale).toInt().coerceAtLeast(1), true) else rawSlice
                val r = OfflineOcr.recognize(upSlice)
                val coreTopScaled = (coreTopSrc * scale).toInt()
                val coreBottomScaled = (coreBottomSrc * scale).toInt()
                val offsetScaled = (sliceTop * scale).toInt()
                for (l in r.lines) {
                    if (l.text.isBlank()) continue
                    val globalTop = l.top + offsetScaled
                    val globalBottom = l.bottom + offsetScaled
                    val cy = (globalTop + globalBottom) / 2f
                    val inCore = cy >= coreTopScaled && (cy < coreBottomScaled || coreBottomSrc == sh)
                    if (inCore) {
                        // 换算回源图坐标，供列宽切分与网格解析使用（返回的 lines 坐标统一为源图坐标系）
                        // globalTop 本身已经是「放大图全局坐标」：直接除以 scale 即为原图全局 y，无需再加偏移
                        val origTop = (globalTop / scale).toInt()
                        val origBottom = (globalBottom / scale).toInt()
                        all.add(l.copy(top = origTop, bottom = maxOf(origTop + 1, origBottom), left = (l.left / scale).toInt(), right = (l.right / scale).toInt()))
                    }
                }
            } catch (_: Throwable) {
                // 单片识别异常跳过，其它片继续识别
            } finally {
                // rawSlice 是源图子 Bitmap、upSlice 可能指向 rawSlice，均不在这里 recycle 以免误释放共享缓冲；仅释放独立创建的放大 Bitmap
                if (upSlice != null && upSlice !== rawSlice && !upSlice.isRecycled) runCatching { upSlice.recycle() }
            }
            coreTopSrc = coreBottomSrc
        }
        val sorted = all.sortedWith(compareBy({ it.top }, { it.left })).distinctBy { "${it.text}|${it.top / 4}|${it.left / 4}" }
        return OcrPageResult(text = sorted.joinToString("\n") { it.text }, lines = sorted)
    }
}
