package com.zhaoxi.app.ui.components

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.zhaoxi.app.data.LocalPhoto
import com.zhaoxi.app.data.MemoryItem
import com.zhaoxi.app.data.PhotoStore
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import java.io.File
import java.time.LocalDate

/** 纯函数：根据任务标题把留念照片归到回忆录的小标签（电影 / 旅行 / 聚餐 / 日常）。 */
fun memoryTagForTask(t: TaskItem): String = when {
    listOf("电影", "观影", "影院").any { t.title.contains(it) } -> "电影"
    listOf("旅行", "旅游", "车票", "机票", "出发", "出差", "爬山").any { t.title.contains(it) } -> "旅行"
    listOf("聚餐", "吃饭", "午饭", "晚饭", "火锅", "烧烤", "饭局", "吃什么").any { t.title.contains(it) } -> "聚餐"
    else -> "日常"
}

/**
 * v2.14：任务详情里的「拍照留念」卡片。
 * 点一下拍照或从相册选照片，写一句话，自动保存进「我的 → 回忆录」并回记到任务上。
 */
@Composable
fun TaskMemoryCard(
    task: TaskItem,
    state: ZhaoxiState,
    onUpdateTask: (TaskItem) -> Unit,
    onBanner: (String) -> Unit
) {
    val ctx = LocalContext.current
    var note by remember(task.id) { mutableStateOf("") }
    var pendingPhoto by remember(task.id) { mutableStateOf<String?>(null) }
    var savedPhoto by remember(task.memoryPhoto) { mutableStateOf(task.memoryPhoto) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var status by remember(task.id) { mutableStateOf("") }

    fun commitMemory(photoName: String) {
        val tag = memoryTagForTask(task)
        val text = buildString {
            if (note.isNotBlank()) append(note.trim()).append('\n')
            append("关联任务：${task.title}（原定 ${task.date}${task.time?.let { " $it" } ?: ""}）")
        }
        state.saveMemory(
            MemoryItem(
                id = "",
                title = "纪念 · ${task.title.take(20)}",
                tag = tag,
                date = LocalDate.now().iso(),
                text = text,
                mood = "值得纪念",
                photos = listOf(photoName)
            )
        )
        onUpdateTask(task.copy(memoryPhoto = photoName, updatedAt = System.currentTimeMillis()))
        savedPhoto = photoName
        pendingPhoto = null
        status = "已记入回忆录「$tag」标签 ✓"
        onBanner("留念已存进回忆录（$tag）")
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val saved = PhotoStore.importUri(ctx, uri)
            if (saved != null) pendingPhoto = saved else status = "读取图片失败，换一张试试"
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = cameraUri
        if (ok && u != null) {
            val saved = PhotoStore.importUri(ctx, u)
            if (saved != null) pendingPhoto = saved else status = "拍照读取失败，请重试"
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite)
            .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("📷 拍照留念 · 记入回忆录", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(50)).background(AmberSoft).padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text(memoryTagForTask(task), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
        }
        Text("旅行、看演出、聚餐、毕业答辩……点任务拍一张现场照，会自动存进「回忆录」对应小标签。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)

        val showName = pendingPhoto ?: savedPhoto
        if (showName.isNotBlank() && PhotoStore.exists(ctx, showName)) {
            LocalPhoto(name = showName, modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
        }

        if (pendingPhoto != null) {
            OutlinedTextField(
                value = note, onValueChange = { note = it.take(60) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("写一句当时的心情（可空）", fontFamily = Sans, fontSize = 12.sp, color = InkFaint) },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Ink, unfocusedTextColor = Ink, focusedContainerColor = Paper, unfocusedContainerColor = Paper)
            )
            Box(
                Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(13.dp)).background(Teal).clickable { commitMemory(pendingPhoto!!) },
                contentAlignment = Alignment.Center
            ) { Text("保存纪念到回忆录", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color.White) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(CoralSoft).clickable {
                    val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
                    val f = File(dir, "mem_${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                    cameraUri = uri
                    runCatching { cameraLauncher.launch(uri) }.onFailure { status = "没有可用的相机应用，可改用相册选择" }
                }, contentAlignment = Alignment.Center
            ) { Text("📸 拍一张", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink) }
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(LimeSoft).clickable { galleryLauncher.launch("image/*") },
                contentAlignment = Alignment.Center
            ) { Text(if (savedPhoto.isNotBlank()) "换一张纪念照" else "从相册选一张", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink) }
        }
        if (status.isNotBlank()) Text(status, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Teal)
    }
}
