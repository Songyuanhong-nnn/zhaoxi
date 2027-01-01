package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import com.zhaoxi.app.data.MemoryItem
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

/** 回忆录标签：电影 / 旅行 / 聚餐 / 运动 / 学习 / 纪念日 / 日常 / 其他。 */
data class MemoryTag(val key: String, val emoji: String, val zh: String, val en: String, val tint: Color, val soft: Color)

val MEMORY_TAGS = listOf(
    MemoryTag("电影", "🎬", "电影", "Movie", Coral, CoralSoft),
    MemoryTag("旅行", "✈️", "旅行", "Trip", Teal, TealSoft),
    MemoryTag("聚餐", "🍜", "聚餐", "Meal", Amber, AmberSoft),
    MemoryTag("运动", "🏃", "运动", "Sport", Violet, VioletSoft),
    MemoryTag("学习", "📚", "学习", "Study", Teal, TealSoft),
    MemoryTag("纪念日", "🎁", "纪念日", "Milestone", Coral, CoralSoft),
    MemoryTag("日常", "☕", "日常", "Daily", Amber, AmberSoft),
    MemoryTag("其他", "⭐", "其他", "Other", InkSoft, PaperDeep)
)

fun memoryTagOf(key: String): MemoryTag = MEMORY_TAGS.firstOrNull { it.key == key } ?: MEMORY_TAGS.last()

/** 回忆录主页面：列表 / 标签筛选 / 新增 / 详情 / 导出。 */
@Composable
fun MemoryHallScreen(state: ZhaoxiState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("全部") }
    var editing by remember { mutableStateOf<MemoryItem?>(null) }
    var creating by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<MemoryItem?>(null) }
    val all = state.data.memories
    val list = remember(all, filter) {
        if (filter == "全部") all else all.filter { it.tag == filter }
    }

    AnimatedAppDialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(Modifier.fillMaxSize().background(Paper)) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                // 顶部栏
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape)
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.ArrowBack, AppLang.t("返回", "Back"), tint = Ink, modifier = Modifier.size(20.dp)) }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t("回忆录", "Memories"), fontFamily = Display, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(
                            AppLang.t("把看过的电影、走过的城市、聚过的餐，连同照片一起收好", "Keep movies, trips and meals together with their photos"),
                            fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(50))
                            .clickable {
                                val text = buildString {
                                    append(AppLang.t("朝夕回忆录 · 共 ${all.size} 段\n\n", "Zhaoxi Memories · ${all.size} moments\n\n"))
                                    all.forEach { m ->
                                        append("${m.date} · [${m.tag}] ${m.title}\n")
                                        if (m.text.isNotBlank()) append(m.text).append('\n')
                                        append('\n')
                                    }
                                }
                                runCatching {
                                    val i = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, text)
                                    }
                                    ctx.startActivity(android.content.Intent.createChooser(i, AppLang.t("导出回忆录", "Export memories")))
                                }
                            }.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Share, null, tint = InkSoft, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(AppLang.t("导出", "Export"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }

                // 标签筛选
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    item {
                        FilterChipMini(AppLang.t("全部", "All"), all.size, filter == "全部", InkSolid, Ink, Lime) { filter = "全部" }
                    }
                    items(MEMORY_TAGS) { tag ->
                        val n = all.count { it.tag == tag.key }
                        FilterChipMini("${tag.emoji} ${AppLang.t(tag.zh, tag.en)}", n, filter == tag.key, CardWhite, tag.tint, tag.tint) { filter = tag.key }
                    }
                }
                Spacer(Modifier.height(8.dp))

                if (all.isEmpty()) {
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(Modifier.size(86.dp).clip(RoundedCornerShape(28.dp)).background(CoralSoft), contentAlignment = Alignment.Center) {
                            Text("📸", fontFamily = Sans, fontSize = 38.sp)
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(AppLang.t("还没有回忆，先记第一段", "No memories yet — start with one"), fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            AppLang.t("看了一场电影、出了一趟门、和朋友吃了顿饭，都可以拍张照、贴个标签留在这里。", "A movie, a trip, a meal with friends — snap a photo, add a tag and keep it here."),
                            fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 19.sp, color = InkSoft
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(
                            Modifier.clip(RoundedCornerShape(18.dp)).background(InkSolid).clickable { creating = true }.padding(horizontal = 18.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = Lime, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(AppLang.t("记下第一段回忆", "Add first memory"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        items(list, key = { it.id }) { m ->
                            MemoryCard(m, onClick = { viewing = m })
                        }
                        if (list.isEmpty()) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(top = 30.dp), contentAlignment = Alignment.Center) {
                                    Text(AppLang.t("这个标签下还没有回忆", "Nothing under this tag yet"), fontFamily = Sans, fontSize = 12.5.sp, color = InkFaint)
                                }
                            }
                        }
                    }
                }
            }

            // 悬浮新增按钮
            if (all.isNotEmpty()) {
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 26.dp).navigationBarsPadding()
                        .clip(RoundedCornerShape(50)).background(InkSolid).clickable { creating = true }
                        .padding(horizontal = 17.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, null, tint = Lime, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(AppLang.t("记一段回忆", "New memory"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            if (creating) {
                MemoryEditorDialog(
                    initial = null,
                    onDismiss = { creating = false },
                    onSave = { item -> state.saveMemory(item); creating = false }
                )
            }
            editing?.let { cur ->
                MemoryEditorDialog(
                    initial = cur,
                    onDismiss = { editing = null },
                    onSave = { item -> state.saveMemory(item); editing = null; viewing = item }
                )
            }
            viewing?.let { cur ->
                val latest = state.data.memories.firstOrNull { it.id == cur.id } ?: cur
                MemoryDetailDialog(
                    item = latest,
                    onDismiss = { viewing = null },
                    onEdit = { viewing = null; editing = latest },
                    onDelete = {
                        latest.photos.forEach { PhotoStore.delete(ctx, it) }
                        state.deleteMemory(latest.id); viewing = null
                    }
                )
            }
        }
    }
}

@Composable
private fun FilterChipMini(
    label: String, count: Int, active: Boolean, bg: Color, fg: Color, accent: Color, onClick: () -> Unit
) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (active) accent else bg)
            .border(1.dp, if (active) accent else Line.copy(alpha = 0.8f), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (active && accent == InkSolid) Lime else if (active) OnLime else fg)
        if (count > 0) {
            Spacer(Modifier.width(4.dp))
            Text("$count", fontFamily = Sans, fontSize = 9.5.sp, color = if (active) OnLime.copy(alpha = 0.75f) else InkFaint)
        }
    }
}

@Composable
private fun MemoryCard(m: MemoryItem, onClick: () -> Unit) {
    val tag = memoryTagOf(m.tag)
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shape)
            .clickable(onClick = onClick).padding(11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val cover = m.photos.firstOrNull()
        if (cover != null) {
            LocalPhoto(cover, Modifier.size(74.dp).clip(RoundedCornerShape(17.dp)), maxEdge = 480)
        } else {
            Box(
                Modifier.size(74.dp).clip(RoundedCornerShape(17.dp)).background(tag.soft),
                contentAlignment = Alignment.Center
            ) { Text(tag.emoji, fontFamily = Sans, fontSize = 30.sp) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(tag.soft).padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tag.emoji, fontFamily = Sans, fontSize = 10.sp)
                    Spacer(Modifier.width(3.dp))
                    Text(AppLang.t(tag.zh, tag.en), fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tag.tint)
                }
                Spacer(Modifier.width(6.dp))
                Text(m.date, fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                if (m.photos.size > 1) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Image, null, tint = InkFaint, modifier = Modifier.size(11.dp))
                    Text(" ${m.photos.size}", fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(m.title.ifBlank { AppLang.t("未命名回忆", "Untitled") }, fontFamily = Sans, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (m.text.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(m.text.replace("\n", " "), fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MemoryDetailDialog(
    item: MemoryItem, onDismiss: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit
) {
    val ctx = LocalContext.current
    val tag = memoryTagOf(item.tag)
    AnimatedAppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(RoundedCornerShape(28.dp)).background(Paper).border(1.dp, Line, RoundedCornerShape(28.dp))) {
            Column(Modifier.fillMaxWidth().padding(16.dp).verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(tag.soft).padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tag.emoji, fontFamily = Sans, fontSize = 12.sp)
                        Spacer(Modifier.width(4.dp))
                        Text(AppLang.t(tag.zh, tag.en), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = tag.tint)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(item.date, fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.size(32.dp).clip(CircleShape).background(PaperDeep).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, null, tint = InkSoft, modifier = Modifier.size(17.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(item.title.ifBlank { AppLang.t("未命名回忆", "Untitled") }, fontFamily = Display, fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, color = Ink)
                if (item.photos.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        items(item.photos) { p ->
                            LocalPhoto(p, Modifier.width(250.dp).height(250.dp).clip(RoundedCornerShape(20.dp)), maxEdge = 1000)
                        }
                    }
                }
                if (item.text.isNotBlank()) {
                    Spacer(Modifier.height(13.dp))
                    Text(item.text, fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 22.sp, color = Ink)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(15.dp)).background(InkSolid).clickable {
                            runCatching {
                                val uris = PhotoStore.urisFor(ctx, item.photos)
                                val body = buildString {
                                    append("朝夕回忆录 · ${item.date} · ${item.tag}\n${item.title}\n")
                                    if (item.text.isNotBlank()) append("\n${item.text}")
                                }
                                val send = if (uris.size > 1) {
                                    android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).apply {
                                        type = "image/*"; putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, uris)
                                        putExtra(android.content.Intent.EXTRA_TEXT, body)
                                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                } else if (uris.size == 1) {
                                    android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "image/*"; putExtra(android.content.Intent.EXTRA_STREAM, uris[0])
                                        putExtra(android.content.Intent.EXTRA_TEXT, body)
                                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                } else {
                                    android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, body)
                                    }
                                }
                                ctx.startActivity(android.content.Intent.createChooser(send, AppLang.t("导出 / 分享回忆", "Export / share memory")))
                            }
                        },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Share, null, tint = Lime, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(AppLang.t("导出 / 分享", "Export / share"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(15.dp)).clickable(onClick = onEdit), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Edit, AppLang.t("编辑", "Edit"), tint = Ink, modifier = Modifier.size(18.dp))
                    }
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(CoralSoft).clickable(onClick = onDelete), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.DeleteOutline, AppLang.t("删除", "Delete"), tint = Coral, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryEditorDialog(
    initial: MemoryItem?,
    onDismiss: () -> Unit,
    onSave: (MemoryItem) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var tag by remember { mutableStateOf(initial?.tag ?: "日常") }
    var date by remember { mutableStateOf(initial?.date ?: LocalDate.now().toString()) }
    var text by remember { mutableStateOf(initial?.text ?: "") }
    var photos by remember { mutableStateOf(initial?.photos ?: emptyList()) }
    var pendingCamera by remember { mutableStateOf<File?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = pendingCamera
        pendingCamera = null
        if (ok && f != null) {
            scope.launch {
                val name = withContext(Dispatchers.IO) {
                    PhotoStore.importUri(ctx, runCatching { FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f) }.getOrElse { Uri.fromFile(f) })
                }
                runCatching { f.delete() }
                if (name != null) photos = photos + name
            }
        } else runCatching { f?.delete() }
    }
    fun launchCamera() {
        val dir = File(ctx.cacheDir, "camera").also { it.mkdirs() }
        val tmp = File(dir, "cap_${System.currentTimeMillis()}.jpg")
        pendingCamera = tmp
        runCatching { takePicture.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", tmp)) }
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else runCatching { pendingCamera?.delete() }
    }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val added = withContext(Dispatchers.IO) { uris.mapNotNull { PhotoStore.importUri(ctx, it) } }
                photos = (photos + added).take(9)
            }
        }
    }

    AnimatedAppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Paper.copy(alpha = 0.98f))) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, null, tint = Ink, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(if (initial == null) AppLang.t("记一段回忆", "New memory") else AppLang.t("编辑回忆", "Edit memory"), fontFamily = Display, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(if (title.isNotBlank()) InkSolid else InkSolid.copy(alpha = 0.4f))
                            .clickable(enabled = title.isNotBlank()) {
                                onSave(
                                    MemoryItem(
                                        id = initial?.id ?: "", title = title.trim(), tag = tag, date = date,
                                        text = text.trim(), mood = initial?.mood ?: "", photos = photos,
                                        createdAt = initial?.createdAt ?: System.currentTimeMillis()
                                    )
                                )
                            }.padding(horizontal = 16.dp, vertical = 8.dp)
                    ) { Text(AppLang.t("保存", "Save"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Text(AppLang.t("这是一段什么样的回忆", "What kind of moment"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                    Spacer(Modifier.height(7.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(MEMORY_TAGS) { t ->
                            val on = tag == t.key
                            Row(
                                Modifier.clip(RoundedCornerShape(50)).background(if (on) t.soft else CardWhite)
                                    .border(1.5.dp, if (on) t.tint else Line, RoundedCornerShape(50))
                                    .clickable { tag = t.key }.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${t.emoji} ${AppLang.t(t.zh, t.en)}", fontFamily = Sans, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) t.tint else Ink);
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = title, onValueChange = { if (it.length <= 40) title = it }, singleLine = true,
                        placeholder = { Text(AppLang.t("标题，如「第一次看海」「和小林吃火锅」", "Title, e.g. First time seeing the sea"), fontFamily = Sans, fontSize = 13.sp, color = InkFaint) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink),
                        shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite, cursorColor = Teal)
                    )
                    Spacer(Modifier.height(9.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(RoundedCornerShape(50)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(50)).clickable {
                            date = LocalDate.parse(date).minusDays(1).toString()
                        }.padding(horizontal = 11.dp, vertical = 6.dp)) { Text("‹", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink) }
                        Text("  ${date.replace("-", " / ")}  ", fontFamily = Display, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Box(Modifier.clip(RoundedCornerShape(50)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(50)).clickable {
                            date = LocalDate.parse(date).plusDays(1).toString()
                        }.padding(horizontal = 11.dp, vertical = 6.dp)) { Text("›", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink) }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(AppLang.t("照片（最多 9 张）", "Photos (up to 9)"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                    Spacer(Modifier.height(7.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(photos) { p ->
                            Box {
                                LocalPhoto(p, Modifier.size(92.dp).clip(RoundedCornerShape(16.dp)), maxEdge = 400)
                                Box(
                                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(CircleShape).background(Color(0xCC14231D)).clickable {
                                        photos = photos - p; PhotoStore.delete(ctx, p)
                                    },
                                    contentAlignment = Alignment.Center
                                ) { Icon(Icons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(12.dp)) }
                            }
                        }
                        if (photos.size < 9) {
                            item {
                                Column(
                                    Modifier.size(92.dp).clip(RoundedCornerShape(16.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(16.dp))
                                        .clickable { launchCamera() },
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, null, tint = Coral, modifier = Modifier.size(22.dp))
                                    Text(AppLang.t("拍照", "Camera"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                            item {
                                Column(
                                    Modifier.size(92.dp).clip(RoundedCornerShape(16.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(16.dp))
                                        .clickable { pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Rounded.Image, null, tint = Teal, modifier = Modifier.size(22.dp))
                                    Text(AppLang.t("从相册选", "Gallery"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = text, onValueChange = { if (it.length <= 800) text = it },
                        placeholder = { Text(AppLang.t("当时发生了什么？记住几个细节就好…", "What happened? A few details are enough…"), fontFamily = Sans, fontSize = 13.sp, color = InkFaint) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 23.sp, color = Ink),
                        shape = RoundedCornerShape(18.dp), minLines = 5, maxLines = 10, modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite, cursorColor = Teal)
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}
