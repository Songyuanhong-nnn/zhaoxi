package com.zhaoxi.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.util.IdentityHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * PDF 文件本地导入：
 * 1. 优先走 PDFBox 读取「PDF 原生文本层 + 精确字形坐标」（原生电子 PDF 零 OCR 形近字错字、秒级完成）；
 *    配合 PdfGlyphParser 忽略 PDF 内部字符间多余空格，按油墨间距还原单元格框，直接得到精确科目/日期/时间/教室/座号；
 * 2. 若 PDF 是扫描件（没有文本层或提取文字极少），自动回退到系统 PdfRenderer 渲染高清图 + ML Kit 离线 OCR；
 * 3. 有打开密码保护的 PDF 明确返回 passwordProtected=true；临时缓存文件用完即删，原文件只读不改。
 */
object PdfImport {

    data class PdfOcrResult(
        val text: String,
        val lines: List<OcrBoxLine>,
        val pageCount: Int,
        val passwordProtected: Boolean = false,
        val error: String? = null,
        val usedNativeText: Boolean = false
    )

    private val initialized = AtomicBoolean(false)

    suspend fun ocrPdf(context: Context, uri: Uri, maxPages: Int = 10): PdfOcrResult {
        val appCtx = context.applicationContext
        if (initialized.compareAndSet(false, true)) {
            runCatching { PDFBoxResourceLoader.init(appCtx) }
        }
        val tmp = File(appCtx.cacheDir, "import_${System.currentTimeMillis()}.pdf")
        try {
            val copied = runCatching {
                appCtx.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                    true
                } ?: false
            }.getOrDefault(false)
            if (!copied || !tmp.exists() || tmp.length() == 0L) {
                return PdfOcrResult("", emptyList(), 0, error = "无法读取所选 PDF 文件")
            }
            return parseLocalPdfFile(tmp, maxPages, appCtx)
        } catch (t: Throwable) {
            return PdfOcrResult("", emptyList(), 0, error = "PDF 处理异常：${t.message?.take(40)}")
        } finally {
            runCatching { if (tmp.exists()) tmp.delete() }
        }
    }

    suspend fun parseLocalPdfFile(file: File, maxPages: Int, context: Context? = null): PdfOcrResult {
        var doc: PDDocument? = null
        try {
            if (context != null && initialized.compareAndSet(false, true)) {
                runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
            }
            doc = PDDocument.load(file)
            if (doc.isEncrypted) {
                runCatching { doc.close() }
                return PdfOcrResult("", emptyList(), 0, passwordProtected = true, error = "PDF 有打开密码保护")
            }
            val totalPages = doc.numberOfPages
            if (totalPages <= 0) return PdfOcrResult("", emptyList(), 0, error = "PDF 没有页面")
            val pageIdxMap = IdentityHashMap<com.tom_roush.pdfbox.pdmodel.PDPage, Int>()
            for (i in 0 until totalPages) pageIdxMap[doc.getPage(i)] = i

            val glyphs = mutableListOf<PdfGlyphParser.Glyph>()
            var currentPageIdx = 0
            val stripper = object : PDFTextStripper() {
                override fun processPage(page: com.tom_roush.pdfbox.pdmodel.PDPage?) {
                    if (page != null) currentPageIdx = pageIdxMap[page] ?: currentPageIdx
                    super.processPage(page)
                }

                override fun processTextPosition(text: TextPosition?) {
                    if (text == null) return
                    val u = text.unicode ?: return
                    if (u.isBlank()) return
                    val x0 = text.xDirAdj
                    val w = text.widthDirAdj.coerceAtLeast(0.5f)
                    val y0 = text.yDirAdj - text.heightDir.coerceAtLeast(4f)
                    val y1 = text.yDirAdj
                    glyphs.add(PdfGlyphParser.Glyph(u, x0, y0, x0 + w, y1, currentPageIdx))
                }
            }
            stripper.sortByPosition = true
            stripper.startPage = 1
            stripper.endPage = minOf(totalPages, maxPages)
            stripper.getText(doc)

            val boxes = PdfGlyphParser.toBoxLines(glyphs)
            val nonSpaceChars = boxes.sumOf { it.text.length }
            if (nonSpaceChars >= 12 && boxes.isNotEmpty()) {
                return PdfOcrResult(
                    text = boxes.sortedWith(compareBy({ it.top }, { it.left })).joinToString("\n") { it.text },
                    lines = boxes,
                    pageCount = totalPages,
                    usedNativeText = true
                )
            }
            runCatching { doc.close() }
            doc = null
            return renderAndOcr(file, totalPages, maxPages, context)
        } catch (se: SecurityException) {
            return PdfOcrResult("", emptyList(), 0, passwordProtected = true, error = "PDF 有打开密码保护")
        } catch (t: Throwable) {
            android.util.Log.w("ZxPdfImport", "native pdf text layer failed: " + t.javaClass.simpleName + " " + t.message)
            val msg = t.message.orEmpty()
            if (t is NoClassDefFoundError || msg.contains("password", ignoreCase = true)) {
                return PdfOcrResult("", emptyList(), 0, passwordProtected = msg.contains("password", true), error = "PDF 解析失败（可能已加密）：${msg.take(40)}")
            }
            runCatching { doc?.close() }
            doc = null
            return renderAndOcr(file, 1, maxPages, context)
        } finally {
            runCatching { doc?.close() }
        }
    }

    private suspend fun renderAndOcr(file: File, hintPages: Int, maxPages: Int, context: Context?): PdfOcrResult {
        if (context == null) return PdfOcrResult("", emptyList(), hintPages, error = "扫描版 PDF 需要界面环境渲染")
        val renderer = runCatching {
            android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
        }.getOrNull()?.let { pfd ->
            try { PdfRenderer(pfd) } catch (e: Exception) { runCatching { pfd.close() }; return PdfOcrResult("", emptyList(), 0, error = "PDF 渲染失败：${e.message?.take(30)}") }
        } ?: return PdfOcrResult("", emptyList(), 0, error = "无法打开 PDF 渲染器")

        try {
            val totalPages = renderer.pageCount
            val pagesToRead = minOf(totalPages, maxPages)
            val allLines = mutableListOf<OcrBoxLine>()
            var offsetY = 0
            for (i in 0 until pagesToRead) {
                var bmp: Bitmap? = null
                var page: PdfRenderer.Page? = null
                try {
                    page = renderer.openPage(i)
                    val pw = page.width.coerceAtLeast(1)
                    val ph = page.height.coerceAtLeast(1)
                    val scale = minOf(2100f / pw, 3400f / ph)
                    val w = (pw * scale).toInt().coerceAtLeast(400)
                    val h = (ph * scale).toInt().coerceAtLeast(400)
                    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp = b
                    Canvas(b).drawColor(Color.WHITE)
                    page.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    page.close(); page = null
                    val r = OfflineOcr.recognize(b)
                    r.lines.forEach { l -> allLines.add(l.copy(top = l.top + offsetY, bottom = l.bottom + offsetY)) }
                    offsetY += h + 80
                } catch (_: Throwable) {
                } finally {
                    runCatching { page?.close() }
                    if (bmp != null) runCatching { bmp.recycle() }
                }
            }
            val sorted = allLines.sortedWith(compareBy({ it.top }, { it.left }))
            return PdfOcrResult(
                text = sorted.joinToString("\n") { it.text }, lines = sorted,
                pageCount = totalPages, usedNativeText = false
            )
        } finally {
            runCatching { renderer.close() }
        }
    }
}
