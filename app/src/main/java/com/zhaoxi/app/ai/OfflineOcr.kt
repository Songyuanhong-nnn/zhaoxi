package com.zhaoxi.app.ai

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 一行离线 OCR 结果（像素坐标，原图尺度）。 */
data class OcrBoxLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)

data class OcrPageResult(val text: String, val lines: List<OcrBoxLine>)

/**
 * 内置离线 OCR（ML Kit bundled 中文 + 拉丁/数字/标点模型）。
 * 全部在本机执行，不联网、不需要配置 AI 模型；识别出的文字再交给本地规则引擎解析成课表 / 考试。
 * 只有离线识别不出、且用户主动选择「遮罩后交给 AI」时，才调用用户的视觉模型兜底。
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
