package com.zhaoxi.app.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.components.blockTouches
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.ai.AiClient
import com.zhaoxi.app.ai.KbOcr
import com.zhaoxi.app.ai.OfflineOcr
import com.zhaoxi.app.parser.DocumentLayout
import com.zhaoxi.app.parser.TimetableParser
import com.zhaoxi.app.ai.AiConfig
import com.zhaoxi.app.data.Course
import com.zhaoxi.app.data.ExamTicket
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import com.zhaoxi.app.ui.theme.InkSolid
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.input.KeyboardType
import com.zhaoxi.app.ai.LongImageOcr
import com.zhaoxi.app.ai.PdfImport
import com.zhaoxi.app.parser.CourseTextParser
import com.zhaoxi.app.parser.JwcColumnParser
import com.zhaoxi.app.parser.TimeInputFormat
import com.zhaoxi.app.ui.components.sectionTransition

/**
 * 课表与准考证：
 * - 上方为本周课表（按节次排出「第几节 / 时间 / 课程 / 地点」），今天高亮
 * - 下方为考试卡：拍照 OCR 自动提取科目、日期、时间、地点，可复核修改
 * - 未配 AI 时提示配置；配了就走 OpenAI 兼容接口做识别
 */
@Composable
fun CourseScreen(
    state: ZhaoxiState,
    aiConfig: AiConfig,
    onClose: () -> Unit,
    onBanner: (String) -> Unit,
    onOpenAiConfig: () -> Unit,
    onOpenCloudLogin: () -> Unit = {},
    onOpenCapture: () -> Unit = {},
    initialTab: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val data = state.data
    val today = remember { LocalDate.now() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) } // 0 课表 1 考试 2 工作作息
    var editingCourse by remember { mutableStateOf<Course?>(null) }
    var editingExam by remember { mutableStateOf<ExamTicket?>(null) }
    var editingFromPreviewIndex by remember { mutableIntStateOf(-1) }
    var ocrRunning by remember { mutableStateOf(false) }
    var ocrAiQuota by remember { mutableStateOf<com.zhaoxi.app.ai.AiQuotaClient.AiQuota?>(null) }
    var ocrQuotaDialogOpen by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { ocrAiQuota = com.zhaoxi.app.ai.AiQuotaClient.status(context) }

    // 本地低置信兜底卡片（本地完全拆不出结构化字段时使用）
    var lowConfCardOpen by remember { mutableStateOf(false) }
    var lowConfScore by remember { mutableStateOf(0f) }
    var lowConfRaw by remember { mutableStateOf("") }
    var lowConfKind by remember { mutableStateOf("exam") }
    var lowConfBusy by remember { mutableStateOf(false) }
    var lowConfMsg by remember { mutableStateOf("") }

    // 识别结果预览确认（先核对日期/时间/课名，再一次批量入库，杜绝「边存边崩」）
    var examPreviewList by remember { mutableStateOf<List<ExamTicket>>(emptyList()) }
    var examPreviewOpen by remember { mutableStateOf(false) }
    var examPreviewMsg by remember { mutableStateOf("") }
    var coursePreviewList by remember { mutableStateOf<List<Course>>(emptyList()) }
    var coursePreviewOpen by remember { mutableStateOf(false) }
    var coursePreviewMsg by remember { mutableStateOf("") }

    var lastRawText by remember { mutableStateOf("") }
    var aiCourseBusy by remember { mutableStateOf(false) }
    var aiConfirmChunks by remember { mutableStateOf<List<String>?>(null) }
    var textDialogKind by remember { mutableStateOf<String?>(null) } // "exam" / "course"
    var pasteText by remember { mutableStateOf("") }
    var pendingFileKind by remember { mutableStateOf("course") }

    // 视觉模型兜底遮罩（用户自带模型时才使用）
    var ocrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var maskMode by remember { mutableStateOf(false) }
    var maskPurpose by remember { mutableStateOf("exam") }
    var maskBoxes by remember { mutableStateOf(listOf<MaskBox>()) }

    fun sameCourse(a: Course, b: Course) =
        a.weekday == b.weekday && a.startPeriod == b.startPeriod && a.endPeriod == b.endPeriod &&
            a.name.trim() == b.name.trim() && a.weeks.trim() == b.weeks.trim()

    fun showExamResults(list: List<ExamTicket>, msg: String) {
        val clean = list.filter { it.subject.isNotBlank() || it.date.isNotBlank() }.map { it.copy(ticketNo = "") }
        if (clean.isEmpty()) {
            onBanner("没有可预览的有效考试条目")
            return
        }
        examPreviewList = clean
        examPreviewMsg = msg
        lowConfCardOpen = false
        examPreviewOpen = true
        scope.launch { runCatching { ocrAiQuota = com.zhaoxi.app.ai.AiQuotaClient.status(context) } }
    }

    fun showCourseResults(list: List<Course>, msg: String) {
        val dedup = list.filter { it.name.isNotBlank() }.distinctBy { "${it.name.trim()}|${it.weekday}|${it.startPeriod}|${it.endPeriod}|${it.weeks}" }
        if (dedup.isEmpty()) {
            onBanner("没有识别到课程，请换清晰图片或用 AI 整理")
            return
        }
        coursePreviewList = dedup
        coursePreviewMsg = msg
        lowConfCardOpen = false
        coursePreviewOpen = true
        scope.launch { runCatching { ocrAiQuota = com.zhaoxi.app.ai.AiQuotaClient.status(context) } }
    }

    fun parseExamsLocal(text: String, lines: List<com.zhaoxi.app.ai.OcrBoxLine>): List<ExamTicket> {
        if (lines.isNotEmpty()) {
            val visual = runCatching { com.zhaoxi.app.parser.ExamVisualParser.parse(lines) }.getOrDefault(emptyList())
            if (visual.isNotEmpty()) return visual
        }
        val rows = runCatching { KbOcr.parseExamRows(text) }.getOrDefault(emptyList())
        return rows.ifEmpty { KbOcr.parseExams(text) }
    }

    fun courseQuality(list: List<Course>, anchorBonus: Int): Int =
        list.size * 12 + list.count { it.weeks.isNotBlank() } * 2 + list.count { it.place.isNotBlank() } + anchorBonus

    fun parseCoursesLocal(text: String, lines: List<com.zhaoxi.app.ai.OcrBoxLine>, fromLong: Boolean): List<Course> {
        val boxLines = lines.map { TimetableParser.BoxLine(it.text, it.left, it.top, it.right, it.bottom) }
        val grid = if (boxLines.isNotEmpty()) runCatching { TimetableParser.parse(boxLines) }.getOrDefault(emptyList()) else emptyList()
        val jwc = if (boxLines.isNotEmpty()) runCatching { JwcColumnParser.parse(lines) }.getOrDefault(emptyList()) else emptyList()
        val txt = runCatching { CourseTextParser.parse(text) }.getOrDefault(emptyList())
        val candidates = listOf(
            Triple(courseQuality(grid, 8) - (if (fromLong) 10 else 0), 0, grid),
            Triple(courseQuality(jwc, if (fromLong) 14 else 6), 1, jwc),
            Triple(courseQuality(txt, 0), 2, txt)
        )
        return candidates.filter { it.third.isNotEmpty() }.maxByOrNull { it.first }?.third ?: emptyList()
    }

    fun handleRecognizedText(rawInput: String, lines: List<com.zhaoxi.app.ai.OcrBoxLine>, kind: String, fromLong: Boolean) {
        val text = if (lines.isNotEmpty()) runCatching { com.zhaoxi.app.parser.ExamVisualParser.visualRowsText(lines) }.getOrDefault(rawInput).ifBlank { rawInput } else rawInput
        val orderedText = text
        lastRawText = orderedText
        lowConfRaw = orderedText
        lowConfKind = kind
        if (kind == "exam") {
            val exams = parseExamsLocal(text, lines)
            if (exams.isNotEmpty()) {
                val best = exams.maxOf { com.zhaoxi.app.ai.OcrConfidence.examScore(text, it.subject, it.date, it.startTime, it.place, it.seatNo) }
                val missing = exams.any { it.date.isBlank() || it.startTime.isBlank() || it.endTime.isBlank() }
                showExamResults(
                    exams,
                    "本地识别出 ${exams.size} 场考试（参考置信度 ${com.zhaoxi.app.ai.OcrConfidence.percent(best)}%，未消耗 AI 次数）。" +
                        if (missing) "注意：有部分行缺日期或时间（已标红），点该行「修改」可免冒号一键选时段，或点下方 AI 整理自动补全。"
                        else "请核对无误后点下方按钮一次写入日历。"
                )
            } else {
                lowConfScore = 0.1f; lowConfMsg = ""
                lowConfCardOpen = true
                onBanner(if (text.isBlank()) "没有读出文字：可换清晰正拍图、导出 PDF 原文件或用 AI 识别" else "读出文字但未拆出完整考试字段，可点 AI 整理或手动添加")
            }
        } else {
            val courses = parseCoursesLocal(text, lines, fromLong)
            if (courses.isNotEmpty()) {
                val conf = com.zhaoxi.app.ai.OcrConfidence.courseScore(text, courses.size)
                showCourseResults(courses, "本地识别出 ${courses.size} 门课程（参考置信度 ${com.zhaoxi.app.ai.OcrConfidence.percent(conf)}%，未消耗 AI 次数）。请核对节次、周次与教室后导入。")
            } else {
                lowConfScore = 0.1f; lowConfMsg = ""
                lowConfCardOpen = true
                onBanner(if (text.isBlank()) "没有读出文字" else "本地没拆出课程结构（超长图小字可点 AI 整理，共用每月免费 4 次）")
            }
        }
    }

    fun executeCourseChunks(chunks: List<String>) {
        if (chunks.isEmpty() || aiCourseBusy) return
        aiCourseBusy = true
        lowConfBusy = true
        scope.launch {
            val all = mutableListOf<Course>()
            var lastQ = ocrAiQuota
            var err: String? = null
            try {
                for (i in chunks.indices) {
                    val r = com.zhaoxi.app.ai.AiQuotaClient.aiParseCourses(context, chunks[i])
                    val ok = r.getOrNull()
                    if (ok != null) {
                        lastQ = ok.second
                        ocrAiQuota = ok.second
                        ok.first.forEach { c -> if (all.none { sameCourse(it, c) }) all.add(c) }
                    } else {
                        err = (r.exceptionOrNull()?.message ?: "AI 整理失败（次数已退回）")
                        break
                    }
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                err = t.message ?: "网络异常（未扣次数）"
            } finally {
                if (lastQ?.usedOwnApi != true) runCatching { ocrAiQuota = com.zhaoxi.app.ai.AiQuotaClient.status(context) }
                aiCourseBusy = false
                lowConfBusy = false
            }
            if (all.isNotEmpty()) {
                val freeLeft = ocrAiQuota?.ocrFreeLeft ?: lastQ?.ocrFreeLeft ?: 0
                val quotaLine = if (lastQ?.usedOwnApi == true) "本次使用你配置的自有 AI（${lastQ.ownApiModel}）整理，未消耗云端免费次数。" else "AI 整理出课程与准考证复核共用每月免费 4 次，当前免费剩 $freeLeft 次。"
                showCourseResults(all, "AI 整理出 ${all.size} 门课程（$quotaLine）" + (if (err != null) "部分段落未完成：$err" else "请核对后导入。"))
                textDialogKind = null
            } else {
                val m = err ?: "AI 没能整理出明确课程（次数已自动退回）"
                lowConfMsg = m
                onBanner(m)
            }
        }
    }

    fun requestAiCourseStruct(rawText: String) {
        if (!com.zhaoxi.app.sync.CloudAuth.hasSession(context) && !com.zhaoxi.app.ai.AiQuotaClient.hasOwnApi(context)) {
            onOpenCloudLogin()
            onBanner("使用云端课表 AI 整理需先登录朝夕账号（已配自有 AI API 时无需登录、直接用自有额度），本地识别免费不限次")
            return
        }
        val clean = rawText.trim()
        if (clean.length < 2) { onBanner("没有可交给 AI 整理的课表文字，请先识别图片/文件或粘贴文字"); return }
        val chunks = splitTextChunks(clean, 4200)
        if (chunks.size > 1) aiConfirmChunks = chunks else executeCourseChunks(chunks)
    }

    fun runAiExamExplicit(rawText: String) {
        if (lowConfBusy || rawText.isBlank()) return
        if (!com.zhaoxi.app.sync.CloudAuth.hasSession(context) && !com.zhaoxi.app.ai.AiQuotaClient.hasOwnApi(context)) {
            onOpenCloudLogin()
            onBanner("云端 AI 整理需先登录朝夕账号（已配自有 AI API 时无需登录、直接用自有额度）")
            return
        }
        lowConfBusy = true
        scope.launch {
            try {
                val r = com.zhaoxi.app.ai.AiQuotaClient.verifyOcr(context, rawText.take(6500), 0.3f, "exam", force = true)
                r.onSuccess { (verifiedText, q) ->
                    ocrAiQuota = q
                    val list = KbOcr.parseExamJsonArray(verifiedText)
                    if (list.isNotEmpty()) {
                        showExamResults(list, if (q.usedOwnApi) "AI 已整理出 ${list.size} 场考试（已用自有 AI ${q.ownApiModel} · 未扣免费次数），请核对后一键写入日历" else "AI 已整理出 ${list.size} 场考试（本月免费剩 ${q.ocrFreeLeft}/${q.ocrLimit} 次），请核对后一键写入日历")
                    } else {
                        lowConfMsg = "AI 没能确认完整科目与时间（次数已自动退回），请手动核对补充"
                        onBanner(lowConfMsg)
                    }
                }.onFailure { e ->
                    (e as? com.zhaoxi.app.ai.AiQuotaException)?.quota?.let { ocrAiQuota = it }
                    lowConfMsg = e.message ?: "AI 复核失败"
                    onBanner(lowConfMsg)
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                onBanner("AI 请求异常：${t.message ?: "网络错误"}")
            } finally {
                lowConfBusy = false
            }
        }
    }

    // 视觉模型图片兜底（仅用户自带 API 配置时走手动遮罩）
    fun recognizeWithAi(src: Bitmap) {
        if (!aiConfig.configured) {
            onBanner("未配置自带 AI 视觉模型：可使用上方「AI 整理」走平台免费额度")
            return
        }
        ocrRunning = true
        scope.launch {
            try {
                val masked = withContext(Dispatchers.IO) { applyMask(src, maskBoxes) }
                val base64 = withContext(Dispatchers.IO) { encodeBitmap(masked) }
                val prompt = if (maskPurpose == "exam") KbOcr.EXAM_PROMPT else KbOcr.COURSE_PROMPT
                val result = withContext(Dispatchers.IO) { AiClient.visionExtract(config = aiConfig, base64Jpeg = base64, prompt = prompt) }
                result.onSuccess { text ->
                    lastRawText = text
                    if (maskPurpose == "exam") {
                        val list = KbOcr.parseExamJsonArray(text).ifEmpty { parseExamText(text)?.let { listOf(it) }.orEmpty() }
                        if (list.isNotEmpty()) showExamResults(list, "AI 已提取考试信息，请核对保存")
                    } else {
                        val list = CourseTextParser.parse(text).ifEmpty { KbOcr.coursesFrom(text) }
                        if (list.isNotEmpty()) showCourseResults(list, "AI 已识别 ${list.size} 门课，请核对导入")
                    }
                    maskMode = false
                }.onFailure { onBanner("识别失败：${it.message ?: "请检查网络或模型是否支持图片"}") }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                onBanner("识别异常：${t.message ?: "未知错误"}")
            } finally {
                ocrRunning = false
            }
        }
    }

    suspend fun runImageOcrJob(src: Bitmap, kind: String) {
        try {
            if (kind == "course" && LongImageOcr.isLongImage(src)) {
                val byCol = withContext(Dispatchers.IO) { runCatching { LongImageOcr.recognizeLongByColumns(src) }.getOrDefault(emptyMap()) }
                val colText = com.zhaoxi.app.parser.JwcColumnParser.columnsToAiText(byCol)
                val local = byCol.flatMap { (wd, ls) -> runCatching { JwcColumnParser.parseColumn(ls, wd) }.getOrDefault(emptyList()) }
                    .distinctBy { "${it.name}|${it.weekday}|${it.startPeriod}|${it.endPeriod}|${it.weeks}" }
                lastRawText = colText.ifBlank { byCol.values.flatten().joinToString("\n") { it.text } }
                lowConfRaw = lastRawText
                if (local.isNotEmpty()) {
                    showCourseResults(local, "已按星期列切条识别出 ${local.size} 门课（本地免费，未消耗 AI 次数）。窄长图字很小可能有形近字错字，可删掉错行，或点下方「AI 重新整理文字」自动纠错补全（星期已按列标好）。")
                } else {
                    lowConfKind = "course"; lowConfScore = 0.1f; lowConfMsg = ""
                    lowConfCardOpen = true
                    onBanner("窄长图本地只认出少量文字，推荐：① 教务网页点「输出PDF」后用文件导入（最准、免费）；② 点上方「AI 整理」自动识别纠错")
                }
                return
            }
            val page = withContext(Dispatchers.IO) { runCatching { LongImageOcr.recognizeAuto(src) }.getOrNull() }
            handleRecognizedText(page?.text.orEmpty(), page?.lines.orEmpty(), kind, LongImageOcr.isLongImage(src))
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            onBanner("离线 OCR 异常已保护程序不闪退：${t.message?.take(40) ?: "请重试"}")
        } finally {
            ocrRunning = false
            maskMode = false
            ocrBitmap = null
        }
    }

    fun recognize(src: Bitmap) {
        if (ocrRunning) { onBanner("正在识别上一张，请稍候…"); return }
        ocrRunning = true
        lowConfCardOpen = false
        val kind = maskPurpose
        scope.launch { runImageOcrJob(src, kind) }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        maskPurpose = if (tab == 1) "exam" else "course"
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { decodeSampledImage(context, uri) }
            if (bmp == null) { onBanner("读取图片失败，请换一张重试"); return@launch }
            recognize(bmp)
        }
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val kind = pendingFileKind
        if (ocrRunning) { onBanner("正在识别中，请稍候"); return@rememberLauncherForActivityResult }
        ocrRunning = true
        scope.launch {
            try {
                val name = queryDisplayName(context, uri).lowercase()
                val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
                when {
                    name.endsWith(".pdf") || mime == "application/pdf" -> {
                        val pr = withContext(Dispatchers.IO) { PdfImport.ocrPdf(context, uri) }
                        if (pr.passwordProtected) onBanner("这个 PDF 有打开密码保护：请先用阅读器打开导出无密码 PDF，或直接截图导入")
                        else if (pr.error != null && pr.lines.isEmpty()) onBanner(pr.error)
                        else handleRecognizedText(pr.text, pr.lines, kind, fromLong = pr.text.length > 900 && !pr.usedNativeText)
                    }
                    name.endsWith(".xlsx") || name.endsWith(".xls") -> {
                        onBanner("Excel 文件请先在教务系统点「输出PDF」或另存为 CSV 后导入（PDF 与 CSV 可直接导入）")
                    }
                    name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp") || mime.startsWith("image/") -> {
                        val bmp = withContext(Dispatchers.IO) { decodeSampledImage(context, uri) }
                        if (bmp == null) onBanner("图片读取失败") else { lowConfCardOpen = false; runImageOcrJob(bmp, kind) }
                    }
                    else -> {
                        val txt = withContext(Dispatchers.IO) { readTextFileSmart(context, uri) }
                        if (txt.isBlank()) onBanner("文件里没有可读文字：若是扫描版 PDF 请换清晰截图")
                        else handleRecognizedText(txt, emptyList(), kind, fromLong = txt.length > 900)
                    }
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                onBanner("文件导入异常已保护程序：${t.message?.take(40) ?: "请检查文件格式"}")
            } finally {
                ocrRunning = false
                ocrRunning = false
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(Paper).blockTouches().sectionTransition(tab),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(38.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.ArrowBack, "返回", tint = Ink, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (tab == 2) "工作作息时间表" else "课表与考试", fontFamily = Sans, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(
                        "第 ${currentWeek(data.termStart, today)} 教学周 · ${data.courses.size} 门课 · ${data.exams.size} 场考试",
                        fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabPill("课表", tab == 0) { tab = 0 }
                    tabPill("考试", tab == 1) { tab = 1 }
                    tabPill("作息", tab == 2) { tab = 2 }
                }
            }
        }

        if (ocrRunning) {
            item(key = "ocrRunning") {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(VioletSoft).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = Violet, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("正在本机离线识别（超长图自动分片、PDF 逐页渲染），请稍候…", fontFamily = Sans, fontSize = 11.5.sp, color = com.zhaoxi.app.ui.theme.VioletStrong)
                }
            }
        }

        if (tab == 2) {
            item(key = "workScheduleTab") { WorkScheduleTab(state = state, onBanner = onBanner) }
        }
        if (tab == 0) {
            item(key = "courseActions1") {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ActionCard(
                        "图片识别课表", "PDF 最准 · 长图请用原图", Icons.Rounded.CameraAlt, Violet, VioletSoft, Modifier.weight(1f)
                    ) { if (ocrRunning) onBanner("正在识别…") else pickImage.launch("image/*") }
                    ActionCard(
                        "文件导入课表", "支持 PDF / CSV / TXT", Icons.Rounded.Description, Teal, TealSoft, Modifier.weight(1f)
                    ) { if (ocrRunning) onBanner("正在识别…") else { pendingFileKind = "course"; pickFile.launch("*/*") } }
                }
            }
            item(key = "courseActions2") {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ActionCard(
                        "粘贴课表文字", "拗口说法也能整理", Icons.Rounded.Edit, Violet, VioletSoft, Modifier.weight(1f)
                    ) { textDialogKind = "course"; pasteText = "" }
                    ActionCard(
                        "手动添加课程", "逐项填更准", Icons.Rounded.Add, Teal, TealSoft, Modifier.weight(1f)
                    ) { editingCourse = Course(id = TaskStore.newId("c"), name = "", weekday = 1, startPeriod = 1, endPeriod = 2) }
                }
            }
            item(key = "weekCourses") {
                val week = currentWeek(data.termStart, today)
                val todayCourses = data.courses
                    .filter { it.weekday == today.dayOfWeek.value && inWeek(it.weeks, week) }
                    .sortedBy { it.startPeriod }
                SectionCard(
                    title = "今天 · ${today.monthValue}月${today.dayOfMonth}日",
                    subtitle = if (todayCourses.isEmpty()) "今天没有课" else "共 ${todayCourses.size} 节"
                ) {
                    if (todayCourses.isEmpty()) {
                        Text("今天没有排课，可以安排自习或补作业。", fontFamily = Sans, fontSize = 12.sp, color = InkSoft)
                    } else {
                        todayCourses.forEachIndexed { i, c ->
                            if (i > 0) Spacer(Modifier.height(8.dp))
                            CourseRow(c, data.periodStart(c.startPeriod), data.periodEnd(c.endPeriod)) { editingCourse = c }
                        }
                    }
                }
            }
            item(key = "allCourses") {
                SectionCard(
                    title = "本周课表",
                    subtitle = if (data.courses.isEmpty()) "还没有课程，可图片/文件导入" else "按星期与节次排序"
                ) {
                    if (data.courses.isEmpty()) {
                        EmptyHint(
                            icon = Icons.Rounded.CalendarMonth,
                            title = "还没有课程",
                            desc = "拍照、导入 PDF/文件、粘贴文字或手动添加",
                            actionLabel = "添加课程",
                            onAction = {
                                editingCourse = Course(id = TaskStore.newId("c"), name = "", weekday = 1, startPeriod = 1, endPeriod = 2)
                            }
                        )
                    } else {
                        val week = currentWeek(data.termStart, today)
                        (1..7).forEach { wd ->
                            val list = data.courses.filter { it.weekday == wd && inWeek(it.weeks, week) }.sortedBy { it.startPeriod }
                            if (list.isNotEmpty()) {
                                Text(
                                    weekName(wd) + if (wd == today.dayOfWeek.value) " · 今天" else "",
                                    fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                                    color = if (wd == today.dayOfWeek.value) Coral else InkSoft,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 5.dp)
                                )
                                list.forEachIndexed { i, c ->
                                    if (i > 0) Spacer(Modifier.height(6.dp))
                                    CourseRow(c, data.periodStart(c.startPeriod), data.periodEnd(c.endPeriod)) { editingCourse = c }
                                }
                            }
                        }
                    }
                }
            }
        } else if (tab == 1) {
            item(key = "examActions1") {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ActionCard(
                        "拍照/图片识别", "准考证或考试安排表", Icons.Rounded.CameraAlt, Violet, VioletSoft, Modifier.weight(1f)
                    ) { if (ocrRunning) onBanner("正在识别…") else pickImage.launch("image/*") }
                    ActionCard(
                        "导入 PDF/文件", "教务准考证 PDF 直接读", Icons.Rounded.Description, Teal, TealSoft, Modifier.weight(1f)
                    ) { if (ocrRunning) onBanner("正在识别…") else { pendingFileKind = "exam"; pickFile.launch("*/*") } }
                }
            }
            item(key = "examActions2") {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ActionCard(
                        "粘贴考试文字", "通知/口语描述识别", Icons.Rounded.Edit, Violet, VioletSoft, Modifier.weight(1f)
                    ) { textDialogKind = "exam"; pasteText = "" }
                    ActionCard(
                        "手动添加考试", "免冒号时间一键选", Icons.Rounded.Add, Teal, TealSoft, Modifier.weight(1f)
                    ) { editingFromPreviewIndex = -1; editingExam = ExamTicket(id = TaskStore.newId("e"), subject = "", date = "") }
                }
            }
            item(key = "examKindGuide") {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TealSoft.copy(alpha = 0.65f)).padding(13.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("📌 除了准考证，还有任务和进程", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(com.zhaoxi.app.data.ProcessSchedule.KIND_GUIDE_SHORT, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.5.sp, color = Ink)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(12.dp)).background(CardWhite).clickable(onClick = onOpenCapture),
                        contentAlignment = Alignment.Center
                    ) { Text("不是准考证？去智能拆解任务 / 进程 ›", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal) }
                }
            }
            item(key = "examList") {
                SectionCard(
                    title = "我的考试",
                    subtitle = if (data.exams.isEmpty()) "还没有录入考试" else "按日期排序，点击可修改"
                ) {
                    if (data.exams.isEmpty()) {
                        EmptyHint(
                            icon = Icons.Rounded.Event,
                            title = "还没有考试安排",
                            desc = "导入教务准考证 PDF、拍照或手动添加，科目与时间自动填好",
                            actionLabel = "导入准考证 PDF",
                            onAction = { pendingFileKind = "exam"; pickFile.launch("*/*") }
                        )
                    } else {
                        data.exams.sortedBy { it.date }.forEachIndexed { i, e ->
                            if (i > 0) Spacer(Modifier.height(8.dp))
                            ExamRow(e, today) { editingFromPreviewIndex = -1; editingExam = e }
                        }
                    }
                }
            }
        }

        // 本地低置信 / 未拆出字段时的 AI 复核卡片（两个 tab 都可见）
        if (lowConfCardOpen) {
            item(key = "lowConfAiCard") {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(AmberSoft)
                        .border(1.dp, Amber.copy(alpha = 0.5f), RoundedCornerShape(20.dp)).padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text("本地没拆全字段 · 可用 AI 整理（与课表整理共用每月免费 ${ocrAiQuota?.ocrFreeLeft ?: 4}/4 次）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                    if (lowConfRaw.isNotBlank()) {
                        Text(lowConfRaw.take(220), fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = InkSoft, maxLines = 5)
                    }
                    Text(
                        "只发送自动遮掉姓名/学号后的文字，不上传照片；课表整理和准考证复核共用同一个免费 4 次/月额度，失败自动退回次数。",
                        fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft
                    )
                    if (lowConfMsg.isNotBlank()) Text(lowConfMsg, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = Teal)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (lowConfBusy) PaperDeep else InkSolid)
                                .clickable(enabled = !lowConfBusy) {
                                    if (lowConfKind == "course") requestAiCourseStruct(lowConfRaw)
                                    else runAiExamExplicit(lowConfRaw)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (lowConfBusy || aiCourseBusy) "AI 整理中…" else "🤖 AI 整理（剩 ${ocrAiQuota?.ocrFreeLeft ?: 4} 次免费）",
                                fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (lowConfBusy || aiCourseBusy) InkFaint else Lime
                            )
                        }
                        Box(
                            Modifier.height(42.dp).clip(RoundedCornerShape(12.dp)).background(CardWhite)
                                .clickable(enabled = !lowConfBusy) {
                                    if (lowConfKind == "course") {
                                        val list = CourseTextParser.parse(lowConfRaw)
                                        if (list.isNotEmpty()) showCourseResults(list, "已从 OCR 文本拆出 ${list.size} 门课程，请核对后导入")
                                        else { textDialogKind = "course"; pasteText = lowConfRaw }
                                    } else {
                                        val list = KbOcr.parseExamRows(lowConfRaw).ifEmpty { listOfNotNull(KbOcr.parseExamFromKeywords(lowConfRaw)) }
                                        if (list.isNotEmpty()) showExamResults(list, "已按本地规则整理出 ${list.size} 场考试，请核对标红的时间")
                                        else { textDialogKind = "exam"; pasteText = lowConfRaw }
                                    }
                                }.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("本地再试/手动填", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
                    }
                    if (ocrAiQuota?.loggedIn == true) {
                        Text(
                            "加油复核余额：${ocrAiQuota?.ocrExtraLeft ?: 0} 次 · 激活码/加油包 ›",
                            fontFamily = Sans, fontSize = 10.sp, color = InkSoft,
                            modifier = Modifier.clickable { ocrQuotaDialogOpen = true }.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }

        item(key = "privacy") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TealSoft.copy(alpha = 0.6f)).padding(13.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, null, tint = Teal, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("隐私与额度说明", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "① 图片/PDF 默认在本机离线 OCR（超长图自动分片放大识别，PDF 用系统渲染器逐页读），原图不上传；\n" +
                        "② 识别结果先弹预览让你核对日期、时间和科目，再一次批量写入（不会边识别边重复写导致卡死）；\n" +
                        "③ AI 整理课表与准考证 AI 复核共用同一个「每月免费 4 次」额度，用完扣激活码/加油包余额，失败自动退回次数；发送前自动遮掉姓名/学号，准考证号一律不存。",
                    fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.5.sp, color = InkSoft
                )
            }
        }

        val bmp = ocrBitmap
        if (bmp != null && maskMode) {
            item(key = "maskPanel") {
                MaskPanel(
                    bitmap = bmp, isExam = maskPurpose == "exam", boxes = maskBoxes, onBoxes = { maskBoxes = it },
                    onCancel = { maskMode = false; ocrBitmap = null; maskBoxes = emptyList() },
                    onConfirm = { recognizeWithAi(bmp) }
                )
            }
        }
    }

    // ---------------- 考试结果预览确认弹窗
    if (examPreviewOpen) {
        AlertDialog(
            onDismissRequest = { examPreviewOpen = false },
            containerColor = CardWhite, shape = RoundedCornerShape(28.dp),
            title = { Text("核对考试信息（${examPreviewList.size} 场）", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (examPreviewMsg.isNotBlank()) Text(examPreviewMsg, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TealSoft).padding(9.dp)) {
                        Text("准考证考试按「从几点到几点」作为进程写入日历：到点自动结束，不做勾选。旅游/出差/会议/考试等行程类也一样；只有任务、作业、工作类可手动勾选。上班族还可在「作息」标签导入工作时间表。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.5.sp, color = Ink)
                        Spacer(Modifier.height(5.dp))
                        Text("去智能拆解任务 / 进程 ›", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong,
                            modifier = Modifier.clickable { examPreviewOpen = false; onOpenCapture() }.padding(vertical = 2.dp))
                    }
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(count = examPreviewList.size) { idx ->
                            val e = examPreviewList[idx]
                            val missingTime = e.date.isBlank() || e.startTime.isBlank() || e.endTime.isBlank()
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(if (missingTime) CoralSoft.copy(alpha = 0.45f) else Paper)
                                    .clickable { editingFromPreviewIndex = idx; editingExam = e; examPreviewOpen = false }.padding(9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(e.subject.ifBlank { "未识别科目（点我补充）" }, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                                    Text(
                                        "考试时间：" + com.zhaoxi.app.data.ExamTimeText.spoken(e.startTime.trim(), e.endTime.trim()),
                                        fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (missingTime) Coral else Teal
                                    )
                                    Text("${e.date.ifBlank { "日期待补" }}  ${com.zhaoxi.app.data.ExamTimeText.compact(e.startTime, e.endTime)}", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                                    Text((e.place.ifBlank { "考场待补" }) + (if (e.seatNo.isNotBlank()) " · 座位 ${e.seatNo}" else ""), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("修改", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(TealSoft).clickable { editingFromPreviewIndex = idx; editingExam = e; examPreviewOpen = false }.padding(horizontal = 8.dp, vertical = 5.dp))
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Rounded.DeleteOutline, "移除该行", tint = InkFaint, modifier = Modifier.size(17.dp).clickable {
                                    examPreviewList = examPreviewList.filterIndexed { i, _ -> i != idx }
                                    if (examPreviewList.isEmpty()) examPreviewOpen = false
                                })
                            }
                        }
                    }
                    Box(
                        Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp)).background(if (lowConfBusy) PaperDeep else VioletSoft)
                            .clickable(enabled = !lowConfBusy) {
                                val txt = lastRawText.ifBlank { examPreviewList.joinToString("\n") { "${it.subject} ${it.date} ${it.startTime}-${it.endTime} ${it.place} ${it.seatNo}" } }
                                runAiExamExplicit(txt)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (lowConfBusy) "AI 整理中…" else "🤖 让 AI 补全/校对（剩 ${ocrAiQuota?.ocrFreeLeft ?: 4} 次免费）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (lowConfBusy) InkFaint else Violet)
                    }
                }
            },
            confirmButton = {
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                        val n = state.saveExamsBatch(examPreviewList)
                        val totalN = examPreviewList.size
                        examPreviewOpen = false
                        onBanner("已写入 $n 场新考试到日历" + if (totalN - n > 0) "（${totalN - n} 场已有或重复已跳过）" else "")
                    }.padding(horizontal = 16.dp, vertical = 10.dp)
                ) { Text("写入日历（${examPreviewList.size} 场）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            },
            dismissButton = {
                Box(Modifier.clickable { examPreviewOpen = false }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text("取消", fontFamily = Sans, fontSize = 12.sp, color = InkSoft)
                }
            }
        )
    }

    // ---------------- 课程结果预览确认弹窗
    if (coursePreviewOpen) {
        val existing = state.data.courses
        val newCount = coursePreviewList.count { c -> existing.none { sameCourse(it, c) } }
        AlertDialog(
            onDismissRequest = { coursePreviewOpen = false },
            containerColor = CardWhite, shape = RoundedCornerShape(28.dp),
            title = { Text("核对识别课程（${coursePreviewList.size} 门）", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (coursePreviewMsg.isNotBlank()) Text(coursePreviewMsg, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(count = coursePreviewList.size) { idx ->
                            val c = coursePreviewList[idx]
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper)
                                    .padding(9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(c.name, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                                    Text("${weekName(c.weekday)} · 第${c.startPeriod}${if (c.endPeriod > c.startPeriod) "-${c.endPeriod}" else ""}节", fontFamily = Sans, fontSize = 11.sp, color = Teal)
                                    Text("${if (c.weeks.isNotBlank()) "${c.weeks}周" else "周次未标（默认每周）"}${if (c.place.isNotBlank()) " · ${c.place}" else ""}", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                                }
                                Icon(Icons.Rounded.DeleteOutline, "移除该课", tint = InkFaint, modifier = Modifier.size(18.dp).clickable {
                                    coursePreviewList = coursePreviewList.filterIndexed { i, _ -> i != idx }
                                    if (coursePreviewList.isEmpty()) coursePreviewOpen = false
                                })
                            }
                        }
                    }
                    Box(
                        Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp)).background(if (aiCourseBusy) PaperDeep else VioletSoft)
                            .clickable(enabled = !aiCourseBusy) { requestAiCourseStruct(lastRawText) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (aiCourseBusy) "AI 整理中…" else "🤖 AI 重新整理文字（共用免费 ${ocrAiQuota?.ocrFreeLeft ?: 4}/4 次）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (aiCourseBusy) InkFaint else Violet)
                    }
                }
            },
            confirmButton = {
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                        val (added, skipped) = state.saveCoursesBatch(coursePreviewList)
                        coursePreviewOpen = false
                        onBanner("已导入 $added 门新课到课表" + (if (skipped > 0 || newCount != added) "（重复课程已自动跳过）" else ""))
                    }.padding(horizontal = 16.dp, vertical = 10.dp)
                ) { Text("导入课表（新增 $newCount 门）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            },
            dismissButton = {
                Box(Modifier.clickable { coursePreviewOpen = false }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text("取消", fontFamily = Sans, fontSize = 12.sp, color = InkSoft)
                }
            }
        )
    }

    // 多段文字 AI 调用确认框（明确告知将消耗几次免费 OCR 额度）
    aiConfirmChunks?.let { chunks ->
        AlertDialog(
            onDismissRequest = { aiConfirmChunks = null }, containerColor = CardWhite,
            title = { Text("分段调用课表 AI 确认", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Text(
                    "这段课表文字较长，需分 ${chunks.size} 段交给 AI 整理。每段消耗 1 次 OCR AI 额度（与准考证复核共用每月免费 4 次，当前免费剩 ${ocrAiQuota?.ocrFreeLeft ?: 4} 次，用完扣加油余额；某段失败会自动退回该段次数）。",
                    fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = Ink
                )
            },
            confirmButton = {
                Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { val c = chunks; aiConfirmChunks = null; executeCourseChunks(c) }.padding(horizontal = 14.dp, vertical = 9.dp)) {
                    Text("继续（${chunks.size} 段）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                }
            },
            dismissButton = { Box(Modifier.clickable { aiConfirmChunks = null }.padding(10.dp)) { Text("取消", color = InkSoft) } }
        )
    }

    // 粘贴/输入文字识别弹窗
    textDialogKind?.let { kind ->
        val isExam = kind == "exam"
        AlertDialog(
            onDismissRequest = { textDialogKind = null }, containerColor = CardWhite, shape = RoundedCornerShape(26.dp),
            title = { Text(if (isExam) "粘贴考试通知 / 安排文字" else "粘贴课表文字（可口语化）", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isExam) "支持多场安排或单场描述，如「12月21日10:20-12:20 高等数学 教学楼A-305 53号」。"
                        else "支持拗口说法，如「周一第1-2节数据结构，1-16周，教学楼A-308；周三下午3-4节大学物理实验（单周）」。",
                        fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft
                    )
                    OutlinedTextField(
                        value = pasteText, onValueChange = { pasteText = it.take(12000) }, minLines = 5, maxLines = 8,
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedContainerColor = Paper, unfocusedContainerColor = Paper, focusedBorderColor = Ink, unfocusedBorderColor = Line)
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(TealSoft).clickable {
                            if (pasteText.isBlank()) return@clickable
                            textDialogKind = null
                            handleRecognizedText(pasteText, emptyList(), kind, fromLong = false)
                        }.padding(horizontal = 12.dp, vertical = 9.dp)
                    ) { Text("本地解析", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable(enabled = !aiCourseBusy) {
                            val t = pasteText
                            if (t.isBlank()) return@clickable
                            if (isExam) { textDialogKind = null; lastRawText = t; runAiExamExplicit(t) }
                            else { textDialogKind = null; requestAiCourseStruct(t) }
                        }.padding(horizontal = 12.dp, vertical = 9.dp)
                    ) { Text("AI 整理（耗免费次数）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Lime) }
                }
            },
            dismissButton = { Box(Modifier.clickable { textDialogKind = null }.padding(8.dp)) { Text("取消", color = InkSoft) } }
        )
    }

    if (ocrQuotaDialogOpen) {
        AiQuotaCenterDialog(onDismiss = { ocrQuotaDialogOpen = false }, onOpenCloudLogin = onOpenCloudLogin)
    }

    editingCourse?.let { draft ->
        CourseEditor(
            initial = draft,
            onDismiss = { editingCourse = null },
            onSave = { c ->
                state.saveCourse(c)
                editingCourse = null
                onBanner(AppLang.t("已保存课程：${c.name} · 已同步到日历与今天", "Course saved: ${c.name} · synced to Calendar & Today"))
            },
            onDelete = { c ->
                state.deleteCourse(c.id)
                editingCourse = null
                onBanner("已删除课程")
            }
        )
    }

    editingExam?.let { draft ->
        ExamEditor(
            initial = draft,
            onDismiss = {
                editingExam = null
                if (editingFromPreviewIndex >= 0) { editingFromPreviewIndex = -1; examPreviewOpen = true }
            },
            onSave = { e ->
                if (editingFromPreviewIndex in examPreviewList.indices) {
                    val idx = editingFromPreviewIndex
                    examPreviewList = examPreviewList.mapIndexed { i, old -> if (i == idx) e.copy(ticketNo = "") else old }
                    editingFromPreviewIndex = -1
                    editingExam = null
                    examPreviewOpen = true
                    onBanner("已更新该场时间信息，确认无误后点「写入日历」一次保存")
                } else {
                    state.saveExam(e)
                    editingExam = null
                    onBanner(AppLang.t("已保存考试：${e.subject} · 已同步到日历与今天", "Exam saved: ${e.subject} · synced to Calendar & Today"))
                }
            },
            onDelete = { e ->
                if (editingFromPreviewIndex in examPreviewList.indices) {
                    examPreviewList = examPreviewList.filterIndexed { i, _ -> i != editingFromPreviewIndex }
                    editingFromPreviewIndex = -1
                    editingExam = null
                    examPreviewOpen = examPreviewList.isNotEmpty()
                } else {
                    state.deleteExam(e.id)
                    editingExam = null
                    onBanner("已删除考试")
                }
            }
        )
    }
}

// ---------------------------------------------------------------- 工具与识别辅助（纯函数 / 本机文件读取）

internal fun splitTextChunks(text: String, maxChars: Int): List<String> {
    val clean = text.trim()
    if (clean.length <= maxChars) return listOf(clean)
    val chunks = mutableListOf<String>()
    var cur = StringBuilder()
    clean.lines().forEach { line ->
        if (cur.length + line.length + 1 > maxChars && cur.isNotEmpty()) {
            chunks.add(cur.toString()); cur = StringBuilder()
        }
        if (line.length > maxChars) {
            var s = line
            while (s.length > maxChars) { chunks.add(s.take(maxChars)); s = s.drop(maxChars) }
            if (s.isNotEmpty()) cur.appendLine(s)
        } else cur.appendLine(line)
    }
    if (cur.isNotEmpty()) chunks.add(cur.toString().trim())
    return chunks.filter { it.isNotBlank() }
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String = runCatching {
    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0).orEmpty() else ""
    }.orEmpty()
}.getOrDefault("")

private fun decodeSampledImage(context: android.content.Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } }
    val bw = bounds.outWidth.coerceAtLeast(1); val bh = bounds.outHeight.coerceAtLeast(1)
    val ratio = bh.toFloat() / bw
    val sample = if (ratio >= 2.5f) {
        // 长截图保宽（让后续分片放大清楚），同时限制原图最大高度避免巨型解码
        maxOf(1, (bh / 12000f).toInt(), (bw / 1800f).toInt())
    } else {
        maxOf(1, (maxOf(bw, bh) / 3000f).toInt())
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
    return runCatching { context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } }.getOrNull()
}

private fun readTextFileSmart(context: android.content.Context, uri: Uri): String {
    val bytes = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = java.io.ByteArrayOutputStream()
            val tmp = ByteArray(16 * 1024)
            var total = 0
            while (total < 3 * 1024 * 1024) {
                val n = input.read(tmp, 0, minOf(tmp.size, 3 * 1024 * 1024 - total))
                if (n <= 0) break
                buf.write(tmp, 0, n); total += n
            }
            buf.toByteArray()
        }
    }.getOrNull() ?: return ""
    if (bytes.isEmpty()) return ""
    // 先严格 UTF-8，失败回退中文教务导出常见的 GB18030
    val utf8 = runCatching {
        java.nio.charset.Charset.forName("UTF-8").newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
            .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
    }.getOrNull()
    if (utf8 != null) return utf8
    return runCatching { String(bytes, java.nio.charset.Charset.forName("GB18030")) }.getOrDefault(String(bytes, Charsets.UTF_8))
}

// ---------------------------------------------------------------- 子组件

@Composable
private fun tabPill(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) InkSolid else CardWhite)
            .border(1.dp, if (active) InkSolid else Line, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp)
    ) {
        Text(
            label, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
            color = if (active) Lime else InkSoft
        )
    }
}

@Composable
private fun SectionCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CardWhite)
            .border(1.dp, Line.copy(alpha = 0.8f), shape)
            .padding(horizontal = 15.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(title, fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.width(8.dp))
            Text(subtitle, fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint, modifier = Modifier.padding(bottom = 2.dp))
        }
        Spacer(Modifier.height(11.dp))
        content()
    }
}

@Composable
private fun CourseRow(course: Course, start: String?, end: String?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Paper)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(52.dp)) {
            Text(
                "第${course.startPeriod}${if (course.endPeriod > course.startPeriod) "-${course.endPeriod}" else ""}节",
                fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Violet
            )
            Text(
                start ?: "--:--", fontFamily = Display, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink
            )
            if (end != null) {
                Text(end, fontFamily = Display, fontSize = 9.sp, color = InkFaint)
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.width(3.dp).height(38.dp).clip(RoundedCornerShape(2.dp)).background(Violet.copy(alpha = 0.55f)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(course.name.ifBlank { "未命名课程" }, fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (course.place.isNotBlank()) {
                    Icon(Icons.Rounded.LocationOn, null, tint = InkFaint, modifier = Modifier.size(11.dp))
                    Text(course.place, fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, maxLines = 1)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    course.kind + if (course.weeks.isNotBlank()) " · ${course.weeks}周" else "",
                    fontFamily = Sans, fontSize = 10.sp, color = InkFaint, maxLines = 1
                )
            }
        }
        Icon(Icons.Rounded.Edit, null, tint = InkFaint, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun ExamRow(exam: ExamTicket, today: LocalDate, onClick: () -> Unit) {
    val days = runCatching { java.time.temporal.ChronoUnit.DAYS.between(today, LocalDate.parse(exam.date)) }.getOrNull()
    val urgent = days != null && days in 0..3
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (urgent) CoralSoft else Paper)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(50.dp)) {
            Text(
                exam.date.takeLast(5).replace("-", "/"),
                fontFamily = Display, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                color = if (urgent) Coral else Ink
            )
            Text(
                when {
                    days == null -> "待定"
                    days == 0L -> "今天"
                    days == 1L -> "明天"
                    days > 0 -> "$days 天后"
                    else -> "已过"
                },
                fontFamily = Sans, fontSize = 9.sp, color = if (urgent) Coral else InkFaint
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(exam.subject.ifBlank { "未命名考试" }, fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(
                "考试时间：" + com.zhaoxi.app.data.ExamTimeText.of(exam),
                fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                color = if (exam.startTime.isBlank()) Coral else Teal, maxLines = 2
            )
            Text(
                listOfNotNull(exam.place.takeIf { it.isNotBlank() }, exam.seatNo.takeIf { it.isNotBlank() }?.let { "座位 $it" }).joinToString(" · ").ifBlank { "考场与座位待补充" },
                fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1
            )
        }
        Icon(Icons.Rounded.Edit, null, tint = InkFaint, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun ActionCard(
    title: String, sub: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color, soft: Color,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(CardWhite)
            .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 13.dp)
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(soft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(title, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
        Text(sub, fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint, maxLines = 1)
    }
}

@Composable
private fun EmptyHint(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String, desc: String,
    actionLabel: String, onAction: () -> Unit
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(PaperDeep), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = InkSoft, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(9.dp))
        Text(title, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(3.dp))
        Text(desc, fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft, textAlign = TextAlign.Center)
        Spacer(Modifier.height(11.dp))
        Box(
            modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onAction)
                .padding(horizontal = 16.dp, vertical = 9.dp)
        ) {
            Text(actionLabel, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}

@Composable
private fun CourseEditor(
    initial: Course,
    onDismiss: () -> Unit,
    onSave: (Course) -> Unit,
    onDelete: (Course) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var weekday by remember { mutableIntStateOf(initial.weekday) }
    var start by remember { mutableIntStateOf(initial.startPeriod) }
    var end by remember { mutableIntStateOf(initial.endPeriod) }
    var place by remember { mutableStateOf(initial.place) }
    var teacher by remember { mutableStateOf(initial.teacher) }
    var weeks by remember { mutableStateOf(initial.weeks) }
    var kind by remember { mutableStateOf(initial.kind) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        shape = RoundedCornerShape(28.dp),
        title = { Text(if (initial.name.isBlank()) "添加课程" else "编辑课程", fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                field("课程名", name) { name = it.take(20) }
                Spacer(Modifier.height(9.dp))
                Text("星期", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    (1..7).forEach { wd ->
                        // 英文界面用 Mo/Tu/We 两个字母，避免单个汉字被翻译词典译成 "one / The Third Semester"
                        val label = if (AppLang.code == "en") listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")[wd - 1] else weekName(wd).removePrefix("周")
                        chip(label, weekday == wd) { weekday = wd }
                    }
                }
                Spacer(Modifier.height(9.dp))
                Text("节次", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    stepper("$start", "-") { if (start > 1) { start--; if (end < start) end = start } }
                    Text(" 到 ", fontFamily = Sans, fontSize = 12.sp, color = InkSoft)
                    stepper("$end", "+") { if (end < 14) { end++; if (start > end) start = end } }
                }
                Spacer(Modifier.height(9.dp))
                field("地点（如 教学楼A-202）", place) { place = it.take(20) }
                Spacer(Modifier.height(9.dp))
                field("周次（如 1-16，留空为每周）", weeks) { weeks = it.take(20) }
                Spacer(Modifier.height(5.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("1-16", "1-8", "9-16", "1,3,5,7,9,11,13,15", "2,4,6,8,10,12,14,16").forEachIndexed { i, w ->
                        val lb = listOf("1-16周", "前8周", "后8周", "单周", "双周")[i]
                        chip(lb, weeks == w) { weeks = w }
                    }
                }
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("讲课", "实验", "实践").forEach { k ->
                        chip(k, kind == k) { kind = k }
                    }
                }
            }
        },
        confirmButton = {
            Box(
                modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                    if (name.isBlank()) return@clickable
                    onSave(initial.copy(name = name.trim(), weekday = weekday, startPeriod = start, endPeriod = end, place = place.trim(), teacher = teacher.trim(), weeks = weeks.trim(), kind = kind))
                }.padding(horizontal = 18.dp, vertical = 10.dp)
            ) { Text("保存", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (initial.name.isNotBlank()) {
                    Box(modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onDelete(initial) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text("删除", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Coral)
                    }
                }
                Box(modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text("取消", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                }
            }
        }
    )
}

@Composable
private fun ExamEditor(
    initial: ExamTicket,
    onDismiss: () -> Unit,
    onSave: (ExamTicket) -> Unit,
    onDelete: (ExamTicket) -> Unit
) {
    val ctx = LocalContext.current
    var subject by remember { mutableStateOf(initial.subject) }
    var date by remember { mutableStateOf(initial.date) }
    var startTime by remember { mutableStateOf(initial.startTime) }
    var endTime by remember { mutableStateOf(initial.endTime) }
    var place by remember { mutableStateOf(initial.place) }
    var seat by remember { mutableStateOf(initial.seatNo) }

    fun openDatePicker() {
        val base = runCatching { LocalDate.parse(TimeInputFormat.toIsoDateOrBlank(date)) }.getOrElse { LocalDate.now() }
        android.app.DatePickerDialog(ctx, { _, y, m, d ->
            date = "%04d-%02d-%02d".format(y, m + 1, d)
        }, base.year, base.monthValue - 1, base.dayOfMonth).show()
    }

    fun openTimePicker(isStart: Boolean) {
        val cur = TimeInputFormat.toHmOrBlank(if (isStart) startTime else endTime)
        val fallback = if (!isStart) (runCatching { java.time.LocalTime.parse(TimeInputFormat.toHmOrBlank(startTime)) }.getOrNull()?.plusMinutes(120) ?: java.time.LocalTime.of(12, 0)) else java.time.LocalTime.of(10, 0)
        val t = runCatching { java.time.LocalTime.parse(cur) }.getOrElse { fallback }
        android.app.TimePickerDialog(ctx, { _, h, m ->
            val v = "%02d:%02d".format(h, m)
            if (isStart) startTime = v else endTime = v
        }, t.hour, t.minute, true).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        shape = RoundedCornerShape(28.dp),
        title = { Text("考试信息", fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (initial.rawText.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(VioletSoft).padding(9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Violet, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("OCR 提取内容请核对；缺时间可点下方时段一键填", fontFamily = Sans, fontSize = 10.5.sp, color = com.zhaoxi.app.ui.theme.VioletStrong)
                    }
                    Spacer(Modifier.height(9.dp))
                }
                field("科目", subject) { subject = it.take(30) }
                Spacer(Modifier.height(9.dp))
                field(
                    label = "日期（直接输 8 位数字，如 20261221）", value = date,
                    keyboard = KeyboardType.Number, trailingText = "选择日期", onTrailing = { openDatePicker() }
                ) { date = TimeInputFormat.formatDateTyping(it) }
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        field(
                            label = "几点开始（输 1020）", value = startTime,
                            keyboard = KeyboardType.Number, trailingText = "选", onTrailing = { openTimePicker(true) }
                        ) { startTime = TimeInputFormat.formatTimeTyping(it) }
                    }
                    Column(Modifier.weight(1f)) {
                        field(
                            label = "几点结束（输 1220）", value = endTime,
                            keyboard = KeyboardType.Number, trailingText = "选", onTrailing = { openTimePicker(false) }
                        ) { endTime = TimeInputFormat.formatTimeTyping(it) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("常用时段一键填（不用打冒号）", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("08:00-10:00", "10:20-12:20", "14:00-16:00", "14:30-16:30", "16:20-18:20", "19:00-21:00").forEach { slot ->
                        val parts = slot.split('-')
                        chip(slot, startTime == parts[0] && endTime == parts[1]) { startTime = parts[0]; endTime = parts[1] }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(TealSoft).padding(horizontal = 10.dp, vertical = 7.dp)) {
                    Text(
                        "考试时间预览：" + com.zhaoxi.app.data.ExamTimeText.spoken(TimeInputFormat.toHmOrBlank(startTime).ifBlank { startTime.trim() }, TimeInputFormat.toHmOrBlank(endTime).ifBlank { endTime.trim() }),
                        fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong
                    )
                }
                Spacer(Modifier.height(9.dp))
                field("考场", place) { place = it.take(24) }
                Spacer(Modifier.height(9.dp))
                field("座位号", seat, keyboard = KeyboardType.Number) { seat = it.filter { ch -> ch.isLetterOrDigit() }.take(12) }
            }
        },
        confirmButton = {
            Box(
                modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                    if (subject.isBlank()) return@clickable
                    val cleanDate = TimeInputFormat.toIsoDateOrBlank(date).ifBlank { date.trim() }
                    val cleanSt = TimeInputFormat.toHmOrBlank(startTime).ifBlank { startTime.trim() }
                    val cleanEt = TimeInputFormat.toHmOrBlank(endTime).ifBlank { endTime.trim() }
                    onSave(
                        initial.copy(
                            subject = subject.trim(), date = cleanDate, startTime = cleanSt,
                            endTime = cleanEt, place = place.trim(), seatNo = seat.trim(), ticketNo = ""
                        )
                    )
                }.padding(horizontal = 18.dp, vertical = 10.dp)
            ) { Text("保存", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (initial.subject.isNotBlank()) {
                    Box(modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onDelete(initial) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text("删除", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Coral)
                    }
                }
                Box(modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text("取消", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                }
            }
        }
    )
}

@Composable
private fun field(
    label: String, value: String,
    keyboard: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
    trailingText: String? = null, onTrailing: (() -> Unit)? = null,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        label = { Text(label, fontFamily = Sans, fontSize = 11.sp) },
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboard),
        trailingIcon = if (trailingText != null) ({
            Text(
                trailingText, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal,
                modifier = Modifier.clickable { onTrailing?.invoke() }.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }) else null,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Ink, unfocusedBorderColor = Line,
            focusedContainerColor = Paper, unfocusedContainerColor = Paper,
            cursorColor = Coral, focusedTextColor = Ink, unfocusedTextColor = Ink
        )
    )
}

@Composable
private fun chip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) InkSolid else PaperDeep)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            label, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            color = if (active) Lime else InkSoft
        )
    }
}

@Composable
private fun stepper(value: String, hint: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(PaperDeep)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(value, fontFamily = Display, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.width(5.dp))
        Text(hint, fontFamily = Sans, fontSize = 12.sp, color = InkSoft)
    }
}

// ---------------------------------------------------------------- 工具函数

internal fun weekName(wd: Int): String = when (wd) {
    1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"; 5 -> "周五"; 6 -> "周六"; else -> "周日"
}

/** 教学周：从学期开始日（周一）算第几周；未设置则返回 1。 */
internal fun currentWeek(termStart: String, today: LocalDate): Int {
    if (termStart.isBlank()) return 1
    val start = runCatching { LocalDate.parse(termStart) }.getOrNull() ?: return 1
    val monday = start.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    val days = java.time.temporal.ChronoUnit.DAYS.between(monday, today)
    if (days < 0) return 1
    return (days / 7).toInt() + 1
}

/** 判断课程在某一教学周是否上课。支持「1-16」「1,3,5」「1-8,10-16」。 */
internal fun inWeek(spec: String, week: Int): Boolean {
    if (spec.isBlank()) return true
    return spec.split(',', '，', ' ').filter { it.isNotBlank() }.any { part ->
        val p = part.trim()
        when {
            p.contains('-') || p.contains('~') -> {
                val (a, b) = p.split('-', '~').mapNotNull { it.trim().toIntOrNull() }
                    .let { if (it.size == 2) it[0] to it[1] else return@any false }
                week in a..b
            }
            else -> p.toIntOrNull() == week
        }
    }
}

/** 压缩图片为 JPEG base64，供视觉模型使用。 */
internal fun encodeBitmap(bitmap: Bitmap): String {
    val maxSide = 1400
    val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height))
    val scaled = if (scale < 1f) {
        Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
    } else bitmap
    val out = java.io.ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
    return android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
}

/** 准考证 OCR 提示词：要求模型只输出 JSON，便于稳定解析。 */
internal const val EXAM_OCR_PROMPT = """
请从这张准考证图片中提取考试信息，只输出一个 JSON 对象，不要任何解释或 Markdown 代码块：
{"subject":"科目名称","date":"YYYY-MM-DD","startTime":"HH:mm","endTime":"HH:mm","place":"考场","seatNo":"座位号","ticketNo":"准考证号"}
要求：
1. 日期统一转成 YYYY-MM-DD；只有「2026年1月8日」这类中文日期也要转换。
2. 时间统一转成 24 小时制 HH:mm。
3. 无法确定的字段留空字符串，不要编造。
"""

/** 从模型返回的文本里解析出 ExamTicket；容忍 ```json 包裹与前后多余文字。 */
internal fun parseExamText(raw: String): ExamTicket? {
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    val json = raw.substring(start, end + 1)
    return runCatching {
        val o = org.json.JSONObject(json)
        fun normDate(v: String): String {
            if (v.isBlank()) return ""
            val m = Regex("(\\d{4})\\D{0,2}(\\d{1,2})\\D{0,2}(\\d{1,2})").find(v) ?: return v
            return "%04d-%02d-%02d".format(
                m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()
            )
        }
        fun normTime(v: String): String {
            if (v.isBlank()) return ""
            val m = Regex("(\\d{1,2})\\D{0,2}(\\d{2})").find(v) ?: return v
            return "%02d:%02d".format(m.groupValues[1].toInt(), m.groupValues[2].toInt())
        }
        ExamTicket(
            id = TaskStore.newId("e"),
            subject = o.optString("subject", "").trim(),
            date = normDate(o.optString("date", "").trim()),
            startTime = normTime(o.optString("startTime", "").trim()),
            endTime = normTime(o.optString("endTime", "").trim()),
            place = o.optString("place", "").trim(),
            seatNo = o.optString("seatNo", "").trim(),
            ticketNo = o.optString("ticketNo", "").trim(),
            rawText = raw
        )
    }.getOrNull()
}


/** 本机脱敏用的归一化遮罩框（0..1，相对图片宽高）。 */
data class MaskBox(val l: Float, val top: Float, val r: Float, val bottom: Float)

private fun applyMask(src: Bitmap, boxes: List<MaskBox>): Bitmap {
    val out = src.copy(Bitmap.Config.ARGB_8888, true)
    if (boxes.isEmpty()) return out
    val canvas = android.graphics.Canvas(out)
    val paint = android.graphics.Paint().apply {
        color = android.graphics.Color.BLACK
        style = android.graphics.Paint.Style.FILL
    }
    boxes.forEach { b ->
        val l = b.l.coerceIn(0f, 1f) * out.width
        val t = b.top.coerceIn(0f, 1f) * out.height
        val r = b.r.coerceIn(0f, 1f) * out.width
        val bm = b.bottom.coerceIn(0f, 1f) * out.height
        canvas.drawRect(l, t, r, bm, paint)
        // 遮罩边缘再描一圈白边，避免被模型误读成正文
       val p2 = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; style = android.graphics.Paint.Style.STROKE; strokeWidth = 2f }
        canvas.drawRect(l, t, r, bm, p2)
    }
    return out
}

/** 脱敏预览：手指拖动框住要遮住的信息，确认后调用 [onConfirm]。 */
@Composable
private fun MaskPanel(
    bitmap: Bitmap,
    isExam: Boolean,
    boxes: List<MaskBox>,
    onBoxes: (List<MaskBox>) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    var dragStart by remember(bitmap) { mutableStateOf<Offset?>(null) }
    var dragNow by remember(bitmap) { mutableStateOf<Offset?>(null) }
    val ratio = remember(bitmap) { (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)).coerceIn(0.62f, 1.65f) }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite)
            .border(1.dp, Line, RoundedCornerShape(22.dp)).padding(11.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, tint = Violet, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (isExam) "第 1 步 · 在本机遮住姓名、考号、身份证号" else "第 1 步 · 在本机遮住姓名、学号（课表通常不用）",
                fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            "在图上按住并拖出一个黑块，松手即生成遮罩；遮罩只在本机合成，再上传给模型。",
            fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(14.dp)).background(PaperDeep)
                .pointerInput(bitmap) {
                    detectDragGestures(
                        onDragStart = { dragStart = it; dragNow = it },
                        onDrag = { _, drag -> dragNow = (dragNow ?: Offset.Zero) + drag },
                        onDragEnd = {
                            val s = dragStart; val e = dragNow
                            if (s != null && e != null) {
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val l = minOf(s.x, e.x) / w; val r = maxOf(s.x, e.x) / w
                                val t = minOf(s.y, e.y) / h; val b = maxOf(s.y, e.y) / h
                                if (r - l > 0.02f && b - t > 0.008f) onBoxes(boxes + MaskBox(l, t, r, b))
                            }
                            dragStart = null; dragNow = null
                        },
                        onDragCancel = { dragStart = null; dragNow = null }
                    )
                }
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(), contentDescription = "待识别图片",
                contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()
            )
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                boxes.forEach { bx ->
                    drawRect(Color.Black, Offset(bx.l * w, bx.top * h), Size((bx.r - bx.l) * w, (bx.bottom - bx.top) * h))
                    drawRect(Color.White, Offset(bx.l * w, bx.top * h), Size((bx.r - bx.l) * w, (bx.bottom - bx.top) * h), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
                }
                val s = dragStart; val e = dragNow
                if (s != null && e != null) {
                    val l = minOf(s.x, e.x); val t = minOf(s.y, e.y)
                    val rw = kotlin.math.abs(e.x - s.x); val rh = kotlin.math.abs(e.y - s.y)
                    drawRect(Color.Black.copy(alpha = 0.72f), Offset(l, t), Size(rw, rh))
                    drawRect(Lime, Offset(l, t), Size(rw, rh), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(PaperDeep)
                    .clickable(enabled = boxes.isNotEmpty()) { onBoxes(boxes.dropLast(1)) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) { Text("撤销", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (boxes.isEmpty()) InkFaint else Ink) }
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(PaperDeep)
                    .clickable(enabled = boxes.isNotEmpty()) { onBoxes(emptyList()) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) { Text("清空 (${boxes.size})", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (boxes.isEmpty()) InkFaint else Ink) }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable(onClick = onCancel).padding(horizontal = 12.dp, vertical = 8.dp)
            ) { Text("取消", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onConfirm).padding(horizontal = 14.dp, vertical = 8.dp)
            ) { Text(if (isExam) "识别准考证" else "识别课表", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Lime) }
        }
    }
}
