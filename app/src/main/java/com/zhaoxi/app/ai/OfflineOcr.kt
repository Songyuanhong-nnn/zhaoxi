package com.zhaoxi.app.ai

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 一行离线 OCR 结果（像素坐标，已校正/旋转后的图像尺度）。 */
data class OcrBoxLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)

data class OcrPageResult(val text: String, val lines: List<OcrBoxLine>, val rotationDeg: Float = 0f, val deskewDeg: Float = 0f)

/**
 * 内置离线 OCR（ML Kit bundled 中文 + 拉丁/数字/标点模型）。
 * 全流程：拍照预处理（放大/倾斜校正）→ 文字识别 → 方向兜底（主方向字数/关键词太少时试 90/180/270°）
 * → 交给 DocumentLayout 分区 / TimetableParser 网格重建 / KbOcr 准考证字段解析。
 * 不联网、不需要配置 AI 模型；只有离线识别不出且用户主动选择「遮罩后交给 AI」时才调用视觉模型兜底。
 */
object OfflineOcr {
    private val recognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    suspend fun recognize(bitmap: Bitmap): OcrPageResult {
        val image = InputImage.fromBitmap(bitmap, 0)
        val text = recognizer.process(image).awaitResult()
        val lines = mutableListOf<OcrBoxLine>()
        for (block in text.textBlocks) {
            for (line in block.lines) {
                val raw = line.text?.trim().orEmpty()
                if (raw.isEmpty()) continue
                val bb = line.boundingBox
                lines.add(
                    OcrBoxLine(
                        text = raw,
                        left = bb?.left ?: 0,
                        top = bb?.top ?: 0,
                        right = bb?.right ?: 0,
                        bottom = bb?.bottom ?: 0
                    )
                )
            }
        }
        return OcrPageResult(text = text.text.orEmpty(), lines = lines)
    }

    /** 完整流程入口：预处理 + 识别 + 方向兜底。返回的坐标对应预处理后的（正向）图像。 */
    suspend fun recognizeBest(src: Bitmap): OcrPageResult {
        val prep = OcrPreprocessor.prepare(src)
        val first = recognize(prep.bitmap).copy(deskewDeg = prep.deskewDeg)
        var best = first
        var bestScore = quality(first)
        // 主方向识别结果太少、又没有命中表单关键词时，可能是整页横拍/倒拍：试 90/180/270°
        if (needsRotateRetry(first)) {
            for (deg in floatArrayOf(90f, 180f, 270f)) {
                val rb = OcrPreprocessor.rotate(prep.bitmap, deg)
                val r = runCatching { recognize(rb) }.getOrNull()
                if (rb !== prep.bitmap) rb.recycle()
                if (r == null) continue
                val sc = quality(r) - if (deg == 180f) 1f else 0f
                if (sc > bestScore) { bestScore = sc; best = r.copy(deskewDeg = prep.deskewDeg, rotationDeg = deg) }
            }
        }
        return best
    }

    private val KEYWORDS = listOf(
        "考试", "科目", "准考证", "姓名", "考生", "考场", "座位", "时间", "地点", "日期",
        "课表", "课程", "星期", "周一", "周二", "周三", "周四", "周五", "上课", "教室", "教师", "节",
        "上午", "下午", "晚上", "实验", "大学", "学院", "专业", "班级", "学号"
    )

    private fun quality(r: OcrPageResult): Float {
        val t = r.text.replace(Regex("\\s+"), "")
        var s = t.length.toFloat()
        for (k in KEYWORDS) { var at = t.indexOf(k); while (at >= 0) { s += 18f; at = t.indexOf(k, at + k.length) } }
        // 大量又高又窄的框通常是把横排字认成了竖列 → 扣分，让方向兜底有机会翻正
        val tall = r.lines.count { (it.bottom - it.top) > (it.right - it.left) * 2.2f }
        if (r.lines.isNotEmpty() && tall > r.lines.size * 0.6) s -= 40f
        return s
    }

    private fun needsRotateRetry(r: OcrPageResult): Boolean {
        val t = r.text.replace(Regex("\\s+"), "")
        if (t.length < 60) return true
        return KEYWORDS.none { t.contains(it) } && t.length < 160
    }

    /** 关闭识别器（退出页面时调用，释放模型内存）。 */
    fun close() {
        runCatching { recognizer.close() }
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { v -> if (cont.isActive) cont.resume(v) }
        addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
        addOnCanceledListener { if (cont.isActive) cont.cancel() }
    }
}
