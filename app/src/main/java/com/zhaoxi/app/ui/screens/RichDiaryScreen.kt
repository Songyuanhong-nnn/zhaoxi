package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.zhaoxi.app.data.LocalPhoto
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.PhotoStore
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.OnLime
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
import java.io.File
import java.time.LocalDate

private val DIARY_MOODS = listOf(
    "😊" to "开心", "🙂" to "平静", "😌" to "松弛", "🤩" to "兴奋",
    "😐" to "一般", "😔" to "低落", "😤" to "焦虑", "😴" to "疲惫"
)
private val DIARY_TAGS = listOf("学习", "工作", "运动", "美食", "朋友", "家人", "独处", "出行", "小确幸")
private val DIARY_WEATHER = listOf("☀️" to "晴", "⛅" to "多云", "🌧" to "雨", "🌫" to "雾", "❄️" to "雪", "🌙" to "夜")
private val DIARY_PROMPTS = listOf(
    "今天最想记住的一刻是什么？", "今天做成的一件小事是什么？", "今天有谁让你觉得温暖？",
    "如果给今天起个标题，会是什么？", "明天想对自己说的一句话？"
)

/** v2.14.9：日程本（原日记本迁入日历板块）—— 当日日程一览 + 心情、天气、照片、小确幸与纸上预览，历史数据完全兼容。 */
@Composable
fun RichDiaryScreen(
    state: ZhaoxiState,
    onClose: () -> Unit,
    initialDate: String = LocalDate.now().toString(),
    embedded: Boolean = false,
    onOpenTask: (com.zhaoxi.app.data.TaskItem) -> Unit = {}
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now().toString() }
    var date by remember { mutableStateOf(if (embedded) initialDate else today) }
    LaunchedEffect(initialDate, embedded) { if (embedded && initialDate.isNotBlank()) date = initialDate }
    val existing = state.data.diary.firstOrNull { it.date == date }
    var text by remember(date) { mutableStateOf(existing?.text ?: "") }
    var mood by remember(date) { mutableStateOf(existing?.mood ?: "") }
    var tags by remember(date) { mutableStateOf(existing?.tags ?: emptyList()) }
    var photos by remember(date) { mutableStateOf(existing?.photos ?: emptyList()) }
    var gratitude by remember(date) { mutableStateOf(existing?.gratitude ?: "") }
    var weather by remember(date) { mutableStateOf(existing?.weather ?: "") }
    var preview by remember { mutableStateOf(false) }
    var savedTick by remember { mutableStateOf(0) }

    var pendingCamera by remember { mutableStateOf<File?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = pendingCamera; pendingCamera = null
        if (ok && f != null) {
            scope.launch {
                val name = withContext(Dispatchers.IO) {
                    PhotoStore.importUri(ctx, runCatching { FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f) }.getOrElse { Uri.fromFile(f) })
                }
                runCatching { f.delete() }
                if (name != null) photos = (photos + name).take(4)
            }
        } else runCatching { f?.delete() }
    }
    fun launchCamera() {
        val dir = File(ctx.cacheDir, "camera").also { it.mkdirs() }
        val tmp = File(dir, "diary_${System.currentTimeMillis()}.jpg")
        pendingCamera = tmp
        runCatching { takePicture.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", tmp)) }
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else runCatching { pendingCamera?.delete() }
    }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val added = withContext(Dispatchers.IO) { uris.mapNotNull { PhotoStore.importUri(ctx, it) } }
                photos = (photos + added).take(4)
            }
        }
    }

    val dayTasks = state.data.tasks.filter { it.date == date }
    val doneN = dayTasks.count { it.done }
    val mins = state.data.focus.dayMinutes[date] ?: 0
    val checked = date in state.data.checkins
    val stats = "完成 $doneN/${dayTasks.size} 项 · 专注 $mins 分钟 · ${if (checked) "已签到" else "未签到"}"
    val moodLabel = DIARY_MOODS.firstOrNull { it.first == mood }?.second ?: ""
    val prompt = remember(date) { DIARY_PROMPTS[Math.floorMod(date.hashCode(), DIARY_PROMPTS.size)] }
    val paper = Color(0xFFFBF6E6)
    val paperLine = Color(0xFFD9CDB2)
    val paperInk = Color(0xFF2B2A24)
    val paperSub = Color(0xFF6F6653)

    fun save() {
        if (text.trim().isNotEmpty() || mood.isNotEmpty() || tags.isNotEmpty() || photos.isNotEmpty() || gratitude.isNotBlank()) {
            state.saveDiary(date, text, mood, tags, photos, gratitude, weather)
            com.zhaoxi.app.audio.Sfx.play(ctx, "ok")
            savedTick++
        }
    }

    val pageContent: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(Paper)) {
            Column(Modifier.fillMaxSize().then(if (embedded) Modifier else Modifier.statusBarsPadding())) {
                // 顶部栏
                Row(Modifier.fillMaxWidth().padding(horizontal = if (embedded) 12.dp else 16.dp, vertical = if (embedded) 4.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!embedded) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.ArrowBack, AppLang.t("返回", "Back"), tint = Ink, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(11.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t("朝夕日程本", "Zhaoxi Daybook"), fontFamily = Display, fontSize = if (embedded) 18.sp else 21.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(AppLang.t("一日一页 · 当日日程、心情手记与小确幸", "One page a day — agenda, mood notes and small joys"), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                    }
                    if (embedded) {
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(TealSoft).clickable(onClick = onClose)
                                .padding(horizontal = 10.dp, vertical = 7.dp).padding(end = 4.dp)
                        ) { Text("回月历", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                        Spacer(Modifier.width(6.dp))
                    }
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(if (preview) InkSolid else CardWhite)
                            .border(1.dp, if (preview) InkSolid else Line, RoundedCornerShape(50)).clickable { preview = !preview }
                            .padding(horizontal = 13.dp, vertical = 7.dp)
                    ) {
                        Text(if (preview) AppLang.t("继续书写", "Write") else AppLang.t("纸上预览", "Preview"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (preview) Lime else Ink)
                    }
                }

                if (preview) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(paper).border(1.dp, paperLine, RoundedCornerShape(20.dp)).padding(20.dp)) {
                            Box(Modifier.align(Alignment.TopEnd).padding(top = 0.dp).width(10.dp).height(34.dp).background(Coral, RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp)))
                            Column {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                                    Text(date.replace("-", " / "), fontFamily = Display, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = paperInk)
                                    Spacer(Modifier.weight(1f))
                                    Text("${mood.ifBlank { "🙂" }} ${moodLabel.ifBlank { AppLang.t("未选心情", "No mood") }}${if (weather.isNotBlank()) " · $weather" else ""}", fontFamily = Sans, fontSize = 11.sp, color = paperSub)
                                }
                                Spacer(Modifier.height(6.dp))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(paperLine))
                                if (tags.isNotEmpty()) {
                                    Spacer(Modifier.height(9.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        tags.take(4).forEach { tg ->
                                            Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0x22C98B2E)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                                Text("# $tg", fontFamily = Sans, fontSize = 9.5.sp, color = Color(0xFF7A5A2A))
                                            }
                                        }
                                    }
                                }
                                if (photos.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(photos) { p ->
                                            LocalPhoto(p, Modifier.size(118.dp).clip(RoundedCornerShape(10.dp)).border(2.dp, Color.White, RoundedCornerShape(10.dp)), maxEdge = 500)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(text.ifBlank { AppLang.t("（这一天没有写正文）", "(No text this day)") }, fontFamily = Sans, fontSize = 14.5.sp, lineHeight = 27.sp, color = paperInk)
                                if (gratitude.isNotBlank()) {
                                    Spacer(Modifier.height(12.dp))
                                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x18D9A441)).padding(10.dp)) {
                                        Text("✨ ${AppLang.t("今天的小确幸", "Small joy")}：$gratitude", fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 18.sp, color = Color(0xFF6B4E1E))
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(paperLine))
                                Spacer(Modifier.height(8.dp))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(stats, fontFamily = Sans, fontSize = 9.5.sp, color = paperSub, modifier = Modifier.weight(1f))
                                    Box(Modifier.size(40.dp).border(2.dp, Coral.copy(alpha = 0.55f), CircleShape), contentAlignment = Alignment.Center) {
                                        Text(AppLang.t("朝夕", "ZX"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Coral.copy(alpha = 0.85f))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(15.dp)).background(InkSolid).clickable {
                                    val body = buildString {
                                        append("朝夕日程本 · $date")
                                        if (moodLabel.isNotBlank()) append(" · $moodLabel")
                                        if (weather.isNotBlank()) append(" · $weather")
                                        if (tags.isNotEmpty()) append(" · #" + tags.joinToString(" #"))
                                        if (dayTasks.isNotEmpty()) append("\n当日日程：" + dayTasks.joinToString("；") { "${it.time ?: "全天"} ${it.title}${if (it.done) "(已完成)" else ""}" })
                                        append("\n$stats\n\n${text.ifBlank { "（无正文）" }}")
                                        if (gratitude.isNotBlank()) append("\n\n✨ 小确幸：$gratitude")
                                    }
                                    runCatching {
                                        val uris = PhotoStore.urisFor(ctx, photos)
                                        val send = if (uris.isNotEmpty()) {
                                            android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).apply {
                                                type = "image/*"; putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, uris)
                                                putExtra(android.content.Intent.EXTRA_TEXT, body); addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                        } else android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, body) }
                                        ctx.startActivity(android.content.Intent.createChooser(send, AppLang.t("分享日程本", "Share daybook")))
                                    }
                                },
                                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Share, null, tint = Lime, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(AppLang.t("分享 / 导出这一页", "Share / export"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                } else {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                        // 日期切换
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable { date = LocalDate.parse(date).minusDays(1).toString() }, contentAlignment = Alignment.Center) {
                                Text("‹", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                            }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(date + when (date) { today -> AppLang.t(" · 今天", " · Today"); LocalDate.now().plusDays(1).toString() -> " · 明天"; else -> "" }, fontFamily = Display, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text(stats, fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Box(Modifier.size(34.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable { date = LocalDate.parse(date).plusDays(1).toString() }, contentAlignment = Alignment.Center) {
                                Text("›", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                            }
                        }
                        Spacer(Modifier.height(12.dp))

                        // 当日日程卡：日程本先看日程再写手记
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("📋 当日日程（${dayTasks.size} 项）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Spacer(Modifier.weight(1f))
                                Text("已完成 $doneN", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal)
                            }
                            Spacer(Modifier.height(7.dp))
                            if (dayTasks.isEmpty()) {
                                Text("这一天还没有安排事项，可回日历拆解或添加行程。", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                            } else {
                                dayTasks.sortedWith(compareBy<TaskItem> { it.done }.thenBy { it.time ?: "99:99" }).take(8).forEach { tk ->
                                    Row(
                                        Modifier.fillMaxWidth().clickable { onOpenTask(tk) }.padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(if (tk.done) "☑" else "☐", fontFamily = Sans, fontSize = 13.sp, color = if (tk.done) Teal else InkSoft)
                                        Spacer(Modifier.width(6.dp))
                                        Text(tk.time ?: "全天", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, modifier = Modifier.width(42.dp))
                                        Text(tk.title, fontFamily = Sans, fontSize = 12.sp, fontWeight = if (tk.done) FontWeight.Normal else FontWeight.Medium, color = if (tk.done) InkFaint else Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    }
                                }
                                if (dayTasks.size > 8) Text("…另有 ${dayTasks.size - 8} 项，点日历页查看全部", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                            }
                        }
                        Spacer(Modifier.height(12.dp))

                        // 心情 + 天气
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text(AppLang.t("今天的心情", "Mood"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                                Spacer(Modifier.height(6.dp))
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DIARY_MOODS.forEach { (emo, label) ->
                                        val on = mood == emo
                                        Column(
                                            Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) AmberSoft else CardWhite)
                                                .border(if (on) 1.5.dp else 1.dp, if (on) Amber else Line, RoundedCornerShape(14.dp))
                                                .clickable { mood = if (on) "" else emo }.padding(horizontal = 8.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(emo, fontFamily = Sans, fontSize = 17.sp)
                                            Text(AppLang.t(label, label), fontFamily = Sans, fontSize = 8.5.sp, color = if (on) Ink else InkSoft)
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(AppLang.t("天气", "Weather"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                            Spacer(Modifier.width(8.dp))
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DIARY_WEATHER.forEach { (emo, label) ->
                                    val on = weather == "${emo}${label}"
                                    Row(
                                        Modifier.clip(RoundedCornerShape(50)).background(if (on) TealSoft else CardWhite).border(1.dp, if (on) Teal else Line, RoundedCornerShape(50))
                                            .clickable { weather = if (on) "" else "$emo$label" }.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) { Text("$emo ${AppLang.t(label, label)}", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = Ink) }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DIARY_TAGS.forEach { tg ->
                                val on = tg in tags
                                Box(
                                    Modifier.clip(RoundedCornerShape(50)).background(if (on) VioletSoft else CardWhite).border(1.dp, if (on) Violet else Line, RoundedCornerShape(50))
                                        .clickable { tags = if (on) tags - tg else tags + tg }.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) { Text("# $tg", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) Violet else InkSoft) }
                            }
                        }
                        Spacer(Modifier.height(12.dp))

                        // 照片
                        Text(AppLang.t("今天拍了什么（最多 4 张）", "Photos today (up to 4)"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(photos) { p ->
                                Box {
                                    LocalPhoto(p, Modifier.size(86.dp).clip(RoundedCornerShape(15.dp)), maxEdge = 400)
                                    Box(
                                        Modifier.align(Alignment.TopEnd).padding(4.dp).size(21.dp).clip(CircleShape).background(Color(0xCC14231D)).clickable { photos = photos - p; PhotoStore.delete(ctx, p) },
                                        contentAlignment = Alignment.Center
                                    ) { Icon(Icons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(11.dp)) }
                                }
                            }
                            if (photos.size < 4) {
                                item {
                                    Column(
                                        Modifier.size(86.dp).clip(RoundedCornerShape(15.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(15.dp))
                                            .clickable { launchCamera() },
                                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                                    ) { Icon(Icons.Rounded.CameraAlt, null, tint = Coral, modifier = Modifier.size(20.dp)); Text(AppLang.t("拍照", "Camera"), fontFamily = Sans, fontSize = 9.5.sp, color = Ink) }
                                }
                                item {
                                    Column(
                                        Modifier.size(86.dp).clip(RoundedCornerShape(15.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(15.dp))
                                            .clickable { pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                                    ) { Icon(Icons.Rounded.Image, null, tint = Teal, modifier = Modifier.size(20.dp)); Text(AppLang.t("相册", "Gallery"), fontFamily = Sans, fontSize = 9.5.sp, color = Ink) }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))

                        // 正文
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(20.dp)).padding(13.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("✍️", fontFamily = Sans, fontSize = 13.sp)
                                Spacer(Modifier.width(6.dp))
                                Text(prompt, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                                Spacer(Modifier.weight(1f))
                                Text("${text.length}/800", fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                            }
                            OutlinedTextField(
                                value = text, onValueChange = { if (it.length <= 800) text = it },
                                placeholder = { Text(AppLang.t("今天发生了什么？记一句也算。", "What happened today? One line is enough."), fontFamily = Sans, fontSize = 13.sp, color = InkFaint) },
                                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 24.sp, color = Ink),
                                shape = RoundedCornerShape(12.dp), minLines = 6, maxLines = 14, modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                    cursorColor = Coral
                                )
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(AmberSoft).border(1.dp, Amber.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("✨", fontFamily = Sans, fontSize = 14.sp)
                            Spacer(Modifier.width(7.dp))
                            OutlinedTextField(
                                value = gratitude, onValueChange = { if (it.length <= 80) gratitude = it }, singleLine = true,
                                placeholder = { Text(AppLang.t("今天的小确幸：一杯好喝的咖啡、一句夸奖…", "One small joy today…"), fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft) },
                                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 12.5.sp, color = Ink),
                                shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, cursorColor = Amber
                                )
                            )
                        }
                        Spacer(Modifier.height(12.dp))

                        // 最近日记
                        val recent = state.data.diary.sortedByDescending { it.date }.take(8)
                        if (recent.isNotEmpty()) {
                            Text(AppLang.t("最近写过的日程页", "Recent pages"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                items(recent) { e ->
                                    val on = e.date == date
                                    Row(
                                        Modifier.clip(RoundedCornerShape(50)).background(if (on) InkSolid else CardWhite).border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(50))
                                            .clickable { date = e.date }.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(e.date.substring(5), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink)
                                        if (e.mood.isNotBlank()) { Spacer(Modifier.width(3.dp)); Text(e.mood, fontFamily = Sans, fontSize = 10.5.sp) }
                                        if (e.photos.isNotEmpty()) { Spacer(Modifier.width(3.dp)); Text("📷", fontFamily = Sans, fontSize = 9.sp) }
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                }

                // 底部操作条
                Row(
                    Modifier.fillMaxWidth().background(Paper).navigationBarsPadding().padding(bottom = if (embedded) 104.dp else 0.dp).padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    if (existing != null) {
                        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(CoralSoft).clickable {
                            existing.photos.forEach { PhotoStore.delete(ctx, it) }
                            state.deleteDiary(date)
                            text = ""; mood = ""; tags = emptyList(); photos = emptyList(); gratitude = ""; weather = ""
                        }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.DeleteOutline, AppLang.t("删除", "Delete"), tint = Coral, modifier = Modifier.size(19.dp)) }
                    }
                    if (!preview) {
                        Row(
                            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(16.dp))
                                .clickable { save() }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                        ) { Text(AppLang.t("保存", "Save"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
                        Row(
                            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(InkSolid)
                                .clickable { save(); preview = true }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                        ) { Text(AppLang.t("保存并预览", "Save & preview"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                    } else {
                        Row(
                            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(InkSolid)
                                .clickable { save(); preview = false }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                        ) { Text(AppLang.t("继续修改", "Keep editing"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                    }
                }
            }
        }
    }
    if (embedded) {
        pageContent()
    } else {
        AnimatedAppDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            pageContent()
        }
    }
}
