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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val data = state.data
    val today = remember { LocalDate.now() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) } // 0 课表 1 考试
    var editingCourse by remember { mutableStateOf<Course?>(null) }
    var editingExam by remember { mutableStateOf<ExamTicket?>(null) }
    var ocrRunning by remember { mutableStateOf(false) }
    var lowConfCardOpen by remember { mutableStateOf(false) }
    var lowConfScore by remember { mutableStateOf(0f) }
    var lowConfRaw by remember { mutableStateOf("") }
    var lowConfKind by remember { mutableStateOf("exam") }
    var lowConfExams by remember { mutableStateOf<List<com.zhaoxi.app.data.ExamTicket>>(emptyList()) }
    var lowConfCourses by remember { mutableStateOf<List<com.zhaoxi.app.data.Course>>(emptyList()) }
    var lowConfBusy by remember { mutableStateOf(false) }
    var lowConfMsg by remember { mutableStateOf("") }
    var ocrAiQuota by remember { mutableStateOf<com.zhaoxi.app.ai.AiQuotaClient.AiQuota?>(null) }
    var ocrQuotaDialogOpen by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { ocrAiQuota = com.zhaoxi.app.ai.AiQuotaClient.status(context) }
    var ocrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var ocrText by remember { mutableStateOf("") }
    var maskMode by remember { mutableStateOf(false) }
    var maskPurpose by remember { mutableStateOf("exam") }
    var maskBoxes by remember { mutableStateOf(listOf<MaskBox>()) }

    // 离线 OCR 入口：本机识别，不上传图片；文字交给本地规则引擎拆成课程 / 考试
    fun applyLowConfLocalResult() {
        lowConfCardOpen = false
        if (lowConfKind == "exam") {
            val exams = lowConfExams
            if (exams.isEmpty()) { onBanner("这张图上本地没拆出考试字段，建议手动添加或用 AI 复核"); return }
            if (exams.size == 1) {
                editingExam = exams[0].copy(ticketNo = "", rawText = KbOcr.desensitize(exams[0].rawText))
                onBanner("已填入考试编辑页，请核对科目与时间后保存（准考证号已隐藏）")
            } else {
                exams.forEach { state.saveExam(it.copy(ticketNo = "", rawText = KbOcr.desensitize(it.rawText))) }
                onBanner("已保存 ${exams.size} 场本地识别考试到日历，请逐条核对")
            }
        } else {
            val list = lowConfCourses
            list.forEach { c ->
                val dup = state.data.courses.any {
                    it.weekday == c.weekday && it.startPeriod == c.startPeriod && it.endPeriod == c.endPeriod &&
                        it.name == c.name && it.weeks == c.weeks
                }
                if (!dup) state.saveCourse(c)
            }
            onBanner("已把 ${list.size} 门本地识别课程写入课表，请核对")
            maskMode = false; ocrBitmap = null; maskBoxes = emptyList(); ocrText = ""
        }
    }

    fun runOcrAiVerify() {
        if (lowConfBusy || lowConfRaw.isBlank()) return
        lowConfBusy = true
        lowConfMsg = "正在把去敏后的 OCR 文字发给云端 AI 校对（不上传照片）…"
        scope.launch {
            val r = com.zhaoxi.app.ai.AiQuotaClient.verifyOcr(context, lowConfRaw, lowConfScore, lowConfKind)
            r.onSuccess { (verifiedText, q) ->
                ocrAiQuota = q
                lowConfBusy = false
                if (lowConfKind == "exam") {
                    val parsed = parseExamText(verifiedText) ?: KbOcr.parseExamRows(verifiedText).firstOrNull() ?: KbOcr.parseExamFromKeywords(verifiedText)
                    if (parsed != null && parsed.subject.isNotBlank()) {
                        editingExam = parsed.copy(ticketNo = "", rawText = KbOcr.desensitize(verifiedText))
                        lowConfCardOpen = false
                        onBanner("AI 复核完成：已填入编辑页，请核对后保存（本月免费剩 ${q.ocrFreeLeft}/${q.ocrLimit} 次）")
                    } else {
                        lowConfMsg = "AI 也没能确认完整科目/时间，请手动补充（本次已自动退回次数，余额不变）"
                    }
                } else {
                    val list = KbOcr.coursesFrom(verifiedText)
                    if (list.isNotEmpty()) {
                        lowConfCourses = list
                        lowConfExams = emptyList()
                        lowConfScore = 0.92f
                        lowConfMsg = "AI 复核已重新整理 ${list.size} 门课（本月免费剩 ${q.ocrFreeLeft} 次），请点「仍用本地结果/采用当前结果」核对写入"
                    } else {
                        lowConfMsg = "AI 复核仍未识别到明确课程（本次次数已自动退回），建议换张正对的清晰照片"
                    }
                }
            }.onFailure { e ->
                lowConfBusy = false
                val qe = e as? com.zhaoxi.app.ai.AiQuotaException
                if (qe?.quota != null) ocrAiQuota = qe.quota
                lowConfMsg = e.message ?: "AI 复核失败"
            }
        }
    }

    fun recognize(src: Bitmap) {
        if (ocrRunning) return
        ocrRunning = true
        lowConfCardOpen = false
        lowConfMsg = ""
        scope.launch {
            val page = withContext(Dispatchers.IO) { runCatching { OfflineOcr.recognizeBest(src) }.getOrNull() }
            val rawText = page?.text.orEmpty()
            if (maskPurpose == "exam") {
                val pageLines = page?.lines.orEmpty()
                val exams = withContext(Dispatchers.Default) {
                    val table = DocumentLayout.parseExamTable(pageLines)
                    if (table.isNotEmpty()) table
                    else {
                        val blocks = DocumentLayout.splitDocuments(pageLines)
                        val perBlock = blocks.flatMap { KbOcr.parseExams(it.text) }
                        perBlock.ifEmpty { KbOcr.parseExams(rawText) }
                    }
                }
                if (exams.isNotEmpty()) {
                    val conf = exams.maxOf { e -> com.zhaoxi.app.ai.OcrConfidence.examScore(rawText, e.subject, e.date, e.startTime, e.place, e.seatNo) }
                    ocrRunning = false
                    ocrAiQuota = com.zhaoxi.app.ai.AiQuotaClient.status(context)
                    if (conf >= com.zhaoxi.app.ai.OcrConfidence.THRESHOLD) {
                        if (exams.size == 1) {
                            editingExam = exams[0].copy(ticketNo = "", rawText = KbOcr.desensitize(exams[0].rawText))
                            onBanner("本地 OCR 置信度 ${com.zhaoxi.app.ai.OcrConfidence.percent(conf)}%（清晰可信）：${exams[0].subject.ifBlank { "考试信息" }}，请核对保存（未消耗 AI 次数）")
                        } else {
                            exams.forEach { state.saveExam(it.copy(ticketNo = "", rawText = KbOcr.desensitize(it.rawText))) }
                            onBanner("本地 OCR 置信度 ${com.zhaoxi.app.ai.OcrConfidence.percent(conf)}%，已识别 ${exams.size} 场考试（未消耗 AI 次数）")
                        }
                        maskMode = false; ocrBitmap = null; maskBoxes = emptyList(); ocrText = ""
                    } else {
                        lowConfKind = "exam"; lowConfScore = conf; lowConfRaw = rawText
                        lowConfExams = exams; lowConfCourses = emptyList()
                        lowConfCardOpen = true
                        maskMode = false; ocrBitmap = null; maskBoxes = emptyList(); ocrText = rawText
                        onBanner("识别置信度约 ${com.zhaoxi.app.ai.OcrConfidence.percent(conf)}% 偏低，可用每月免费 AI 复核校对")
                    }
                    return@launch
                }
            } else {
                val list = withContext(Dispatchers.Default) {
                    val grid = page?.lines?.let { ls ->
                        TimetableParser.parse(ls.map { TimetableParser.BoxLine(it.text, it.left, it.top, it.right, it.bottom) })
                    }.orEmpty()
                    grid.ifEmpty { KbOcr.coursesFrom(rawText) }
                }
                val conf = com.zhaoxi.app.ai.OcrConfidence.courseScore(rawText, list.size)
                ocrRunning = false
                ocrAiQuota = com.zhaoxi.app.ai.AiQuotaClient.status(context)
                if (list.isNotEmpty() && conf >= com.zhaoxi.app.ai.OcrConfidence.THRESHOLD) {
                    var added = 0; var skipped = 0
                    list.forEach { c ->
                        val dup = state.data.courses.any {
                            it.weekday == c.weekday && it.startPeriod == c.startPeriod && it.endPeriod == c.endPeriod &&
                                it.name == c.name && it.weeks == c.weeks
                        }
                        if (dup) skipped++ else { state.saveCourse(c); added++ }
                    }
                    onBanner("本地 OCR 置信度 ${com.zhaoxi.app.ai.OcrConfidence.percent(conf)}%：新增 $added 门课${if (skipped > 0) "，跳过重复 $skipped" else ""}（未消耗 AI 次数）")
                    maskMode = false; ocrBitmap = null; maskBoxes = emptyList(); ocrText = ""
                    return@launch
                } else {
                    lowConfKind = "course"; lowConfScore = conf; lowConfRaw = rawText
                    lowConfExams = emptyList(); lowConfCourses = list
                    lowConfCardOpen = true
                    maskMode = false; ocrBitmap = null; maskBoxes = emptyList(); ocrText = rawText
                    onBanner("课表识别置信度约 ${com.zhaoxi.app.ai.OcrConfidence.percent(conf)}%，建议先用 AI 复核或核对后再保存")
                    return@launch
                }
            }
            ocrRunning = false
            ocrText = rawText
            ocrAiQuota = com.zhaoxi.app.ai.AiQuotaClient.status(context)
            if (rawText.isNotBlank()) {
                lowConfKind = maskPurpose; lowConfScore = 0.1f; lowConfRaw = rawText
                lowConfExams = emptyList(); lowConfCourses = emptyList()
                lowConfCardOpen = true
                onBanner("离线识别文字太少（置信度低），可点下方 AI 文字复核（本月免费剩 ${ocrAiQuota?.ocrFreeLeft ?: 4} 次）")
            } else if (aiConfig.configured) {
                ocrBitmap = src
                maskMode = true
                onBanner("离线 OCR 没认出文字；可遮住隐私后交给视觉模型再试")
            } else {
                onBanner("离线 OCR 没认出文字：换张更清晰、光线均匀正对拍摄的图片")
            }
        }
    }

    // 可选兜底：用户确认遮罩后，才把遮罩后的位图发给自己的视觉模型
    fun recognizeWithAi(src: Bitmap) {
        if (!aiConfig.configured) {
            onBanner("未配置 AI 视觉模型：离线 OCR 已在本机识别，无需 AI")
            return
        }
        ocrRunning = true
        scope.launch {
            val masked = withContext(Dispatchers.IO) { applyMask(src, maskBoxes) }
            val base64 = withContext(Dispatchers.IO) { encodeBitmap(masked) }
            val prompt = if (maskPurpose == "exam") KbOcr.EXAM_PROMPT else KbOcr.COURSE_PROMPT
            val result = withContext(Dispatchers.IO) {
                AiClient.visionExtract(config = aiConfig, base64Jpeg = base64, prompt = prompt)
            }
            ocrRunning = false
            result.onSuccess { text ->
                ocrText = text
                if (maskPurpose == "exam") {
                    val parsed = parseExamText(text) ?: KbOcr.parseExamRows(text).firstOrNull() ?: KbOcr.parseExamFromKeywords(text)
                    if (parsed != null) {
                        editingExam = parsed.copy(ticketNo = "", rawText = KbOcr.desensitize(text))
                        onBanner("AI 已提取：${parsed.subject.ifBlank { "考试信息" }} · ${parsed.place.ifBlank { "考场待补" }} 座号 ${parsed.seatNo.ifBlank { "待补" }}（学号 / 姓名自动去敏，准考证号不保存）")
                    } else {
                        editingExam = ExamTicket(id = TaskStore.newId("e"), subject = "", date = "", rawText = text)
                        onBanner("AI 没能提取结构化信息，请手动补充")
                    }
                } else {
                    val list = KbOcr.coursesFrom(text)
                    if (list.isEmpty()) onBanner("AI 没识别到课程，换张更清晰的图或手动添加")
                    else {
                        list.forEach { state.saveCourse(it) }
                        onBanner(AppLang.t("AI 已识别 ${list.size} 门课，已同步到日历与今天，可逐条点开修改", "AI recognised ${list.size} classes — synced to Calendar & Today; tap any to edit"))
                        maskMode = false; ocrBitmap = null; maskBoxes = emptyList()
                    }
                }
                maskMode = false
            }.onFailure { onBanner("识别失败：${it.message ?: "请检查网络或模型是否支持图片"}") }
        }
    }

    // 拍照 / 选图：先进入「本机脱敏」步骤，确认遮罩后才上传
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
            if (bmp == null) {
                onBanner("读取图片失败")
                return@launch
            }
            ocrBitmap = bmp
            ocrText = ""
            maskBoxes = emptyList()
            maskPurpose = if (tab == 1) "exam" else "course"
            maskMode = false
            recognize(bmp)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(Paper).blockTouches(),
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
                    Text("课表与考试", fontFamily = Sans, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(
                        "第 ${currentWeek(data.termStart, today)} 教学周 · ${data.courses.size} 门课 · ${data.exams.size} 场考试",
                        fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabPill("课表", tab == 0) { tab = 0 }
                    tabPill("考试", tab == 1) { tab = 1 }
                }
            }
        }

        if (tab == 0) {
            item(key = "courseActions") {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ActionCard(
                        "拍照识别课表", "离线 OCR · 本机识别，无需 AI", Icons.Rounded.CameraAlt, Violet, VioletSoft, Modifier.weight(1f)
                    ) { if (ocrRunning) onBanner("正在识别…") else pickImage.launch("image/*") }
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
                        Text(
                            "今天没有排课，可以安排自习或补作业。",
                            fontFamily = Sans, fontSize = 12.sp, color = InkSoft
                        )
                    } else {
                        todayCourses.forEachIndexed { i, c ->
                            if (i > 0) Spacer(Modifier.height(8.dp))
                            CourseRow(c, data.periodStart(c.startPeriod), data.periodEnd(c.endPeriod)) {
                                editingCourse = c
                            }
                        }
                    }
                }
            }

            item(key = "allCourses") {
                SectionCard(
                    title = "本周课表",
                    subtitle = if (data.courses.isEmpty()) "还没有课程，点右上角添加" else "按星期与节次排序"
                ) {
                    if (data.courses.isEmpty()) {
                        EmptyHint(
                            icon = Icons.Rounded.CalendarMonth,
                            title = "还没有课程",
                            desc = "手动添加，或用图片识别导入课表",
                            actionLabel = "添加课程",
                            onAction = {
                                editingCourse = Course(
                                    id = TaskStore.newId("c"), name = "", weekday = 1,
                                    startPeriod = 1, endPeriod = 2
                                )
                            }
                        )
                    } else {
                        val week = currentWeek(data.termStart, today)
                        (1..7).forEach { wd ->
                            val list = data.courses
                                .filter { it.weekday == wd && inWeek(it.weeks, week) }
                                .sortedBy { it.startPeriod }
                            if (list.isNotEmpty()) {
                                Text(
                                    weekName(wd) + if (wd == today.dayOfWeek.value) " · 今天" else "",
                                    fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                                    color = if (wd == today.dayOfWeek.value) Coral else InkSoft,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 5.dp)
                                )
                                list.forEachIndexed { i, c ->
                                    if (i > 0) Spacer(Modifier.height(6.dp))
                                    CourseRow(c, data.periodStart(c.startPeriod), data.periodEnd(c.endPeriod)) {
                                        editingCourse = c
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "examActions") {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ActionCard(
                        "拍照识别准考证", "离线 OCR · 自动提取科目与时间", Icons.Rounded.CameraAlt, Violet, VioletSoft,
                        Modifier.weight(1f)
                    ) {
                        if (ocrRunning) onBanner("正在识别…") else pickImage.launch("image/*")
                    }
                    ActionCard(
                        "手动添加考试", "自己填更准", Icons.Rounded.Add, Teal, TealSoft,
                        Modifier.weight(1f)
                    ) {
                        editingExam = ExamTicket(id = TaskStore.newId("e"), subject = "", date = "")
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
                        Text("正在用 AI 识别准考证，请稍候…", fontFamily = Sans, fontSize = 12.sp, color = Violet)
                    }
                }
            }

            if (lowConfCardOpen) {
                item(key = "lowConfAiCard") {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(AmberSoft)
                            .border(1.dp, Amber.copy(alpha = 0.5f), RoundedCornerShape(20.dp)).padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            "⚠️ 本地识别置信度约 ${com.zhaoxi.app.ai.OcrConfidence.percent(lowConfScore)}%（低于 85%）",
                            fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink
                        )
                        Text(
                            "为了不把模糊照片识别错的时间写进日历，建议让 AI 复核一下文字（只发遮掉姓名/学号后的文字，不发照片；本月免费剩 ${ocrAiQuota?.ocrFreeLeft ?: 4}/4 次）",
                            fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft
                        )
                        if (lowConfMsg.isNotBlank()) Text(lowConfMsg, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = Teal)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (lowConfBusy) PaperDeep else InkSolid)
                                    .clickable(enabled = !lowConfBusy) {
                                        if (ocrAiQuota?.loggedIn == false) { onOpenCloudLogin(); return@clickable }
                                        runOcrAiVerify()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (lowConfBusy) "AI 校对中…" else if (ocrAiQuota?.loggedIn == false) "登录后用 AI 复核 ›" else "🤖 AI 复核（剩 ${ocrAiQuota?.ocrFreeLeft ?: 4}次免费）",
                                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (lowConfBusy) InkFaint else Lime
                                )
                            }
                            if (lowConfExams.isNotEmpty() || lowConfCourses.isNotEmpty()) {
                                Box(
                                    Modifier.height(42.dp).clip(RoundedCornerShape(12.dp)).background(CardWhite)
                                        .clickable(enabled = !lowConfBusy) { applyLowConfLocalResult() }.padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text(if (lowConfScore >= 0.85f) "采用 AI 结果" else "仍用本地结果", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
                            }
                        }
                        if (ocrAiQuota?.loggedIn == true) {
                            Text(
                                "加油复核余额：${ocrAiQuota?.ocrExtraLeft ?: 0} 次 · 邀请码/加油包 ›",
                                fontFamily = Sans, fontSize = 10.sp, color = InkSoft,
                                modifier = Modifier.clickable { ocrQuotaDialogOpen = true }.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            item(key = "privacy") {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TealSoft.copy(alpha = 0.6f)).padding(13.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, null, tint = Teal, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("隐私说明 · 离线 OCR 在本机识别", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "① 课表 / 准考证默认用内置离线 OCR 在本机识别，照片原图不上传；\n② 本地置信度 ≥85% 直接采用本地结果、不花 AI 次数；低于 85% 时若你选择「AI 复核」，只发送自动遮掉姓名/学号/准考证号后的文字给云端 AI 校对（每月免费 4 次/人），不上传照片、不做训练；\n③ 准考证号、身份证号、考生号一律不入库；\n④ 识别记录仅存本机，可随时删除。",
                        fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.5.sp, color = InkSoft
                    )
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
                            desc = "拍一张准考证，科目、时间、地点会自动填好",
                            actionLabel = "拍照识别",
                            onAction = { pickImage.launch("image/*") }
                        )
                    } else {
                        data.exams.sortedBy { it.date }.forEachIndexed { i, e ->
                            if (i > 0) Spacer(Modifier.height(8.dp))
                            ExamRow(e, today) { editingExam = e }
                        }
                    }
                }
            }
        val bmp = ocrBitmap
        if (bmp != null && maskMode) {
            item(key = "maskPanel") {
                MaskPanel(
                    bitmap = bmp,
                    isExam = maskPurpose == "exam",
                    boxes = maskBoxes,
                    onBoxes = { maskBoxes = it },
                    onCancel = { maskMode = false; ocrBitmap = null; maskBoxes = emptyList() },
                    onConfirm = { recognizeWithAi(bmp) }
                )
            }
        }
        }
    }

    if (ocrQuotaDialogOpen) {
        AiQuotaCenterDialog(onDismiss = { ocrQuotaDialogOpen = false }, onOpenCloudLogin = onOpenCloudLogin)
    }

    // ---------------- 课程编辑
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

    // ---------------- 考试编辑
    editingExam?.let { draft ->
        ExamEditor(
            initial = draft,
            onDismiss = { editingExam = null; ocrBitmap = null },
            onSave = { e ->
                state.saveExam(e)
                editingExam = null
                ocrBitmap = null
                onBanner(AppLang.t("已保存考试：${e.subject} · 已同步到日历与今天", "Exam saved: ${e.subject} · synced to Calendar & Today"))
            },
            onDelete = { e ->
                state.deleteExam(e.id)
                editingExam = null
                onBanner("已删除考试")
            }
        )
    }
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
                listOfNotNull(
                    exam.startTime.takeIf { it.isNotBlank() }?.let { s ->
                        if (exam.endTime.isNotBlank()) "$s–${exam.endTime}" else s
                    },
                    exam.place.takeIf { it.isNotBlank() },
                    exam.seatNo.takeIf { it.isNotBlank() }?.let { "座位 $it" }
                ).joinToString(" · ").ifBlank { "时间地点待补充" },
                fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, maxLines = 1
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
            Column {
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
                    stepper("$end", "+") { if (end < 11) { end++; if (start > end) start = end } }
                }
                Spacer(Modifier.height(9.dp))
                field("地点（如 崇文3-202）", place) { place = it.take(20) }
                Spacer(Modifier.height(9.dp))
                field("周次（如 1-16，留空为每周）", weeks) { weeks = it.take(20) }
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
    var subject by remember { mutableStateOf(initial.subject) }
    var date by remember { mutableStateOf(initial.date) }
    var startTime by remember { mutableStateOf(initial.startTime) }
    var endTime by remember { mutableStateOf(initial.endTime) }
    var place by remember { mutableStateOf(initial.place) }
    var seat by remember { mutableStateOf(initial.seatNo) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        shape = RoundedCornerShape(28.dp),
        title = { Text("考试信息", fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink) },
        text = {
            Column {
                if (initial.rawText.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(VioletSoft).padding(9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Violet, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("以下内容由 OCR 提取，请核对", fontFamily = Sans, fontSize = 10.5.sp, color = Violet)
                    }
                    Spacer(Modifier.height(9.dp))
                }
                field("科目", subject) { subject = it.take(30) }
                Spacer(Modifier.height(9.dp))
                field("日期（YYYY-MM-DD）", date) { date = it.take(10) }
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { field("开始 HH:mm", startTime) { startTime = it.take(5) } }
                    Column(Modifier.weight(1f)) { field("结束 HH:mm", endTime) { endTime = it.take(5) } }
                }
                Spacer(Modifier.height(9.dp))
                field("考场", place) { place = it.take(24) }
                Spacer(Modifier.height(9.dp))
                field("座位号", seat) { seat = it.take(12) }
            }
        },
        confirmButton = {
            Box(
                modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                    if (subject.isBlank()) return@clickable
                    onSave(
                        initial.copy(
                            subject = subject.trim(), date = date.trim(), startTime = startTime.trim(),
                            endTime = endTime.trim(), place = place.trim(), seatNo = seat.trim()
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
private fun field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        label = { Text(label, fontFamily = Sans, fontSize = 11.sp) },
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink),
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
