package com.zhaoxi.app.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.zhaoxi.app.media.MediaTrimmer
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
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
import java.io.File

/**
 * 无损音视频剪辑面板（内嵌于「音视频工具」弹窗 Tab 1，也在工具集广播中复用同一核心 MediaTrimmer）。
 * 码流直拷、零重编码，保持原编码、帧率、分辨率、采样率与音质。
 */
@Composable
fun MediaTrimPanel(onBanner: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var inputFile by remember { mutableStateOf<File?>(null) }
    var displayName by remember { mutableStateOf("") }
    var durationMs by remember { mutableStateOf(-1L) }
    var startText by remember { mutableStateOf("00:00") }
    var endText by remember { mutableStateOf("00:30") }
    var busy by remember { mutableStateOf(false) }
    var preparing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf("") }
    var infoMsg by remember { mutableStateOf("") }
    var report by remember { mutableStateOf<MediaTrimmer.TrimReport?>(null) }
    var outputFile by remember { mutableStateOf<File?>(null) }
    var savedLocationMsg by remember { mutableStateOf("") }

    fun queryDisplayName(uri: Uri): String {
        return runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "media_${System.currentTimeMillis()}"
    }

    fun handlePicked(uri: Uri?) {
        if (uri == null || busy || preparing) return
        preparing = true
        errorMsg = ""
        infoMsg = ""
        report = null
        outputFile = null
        scope.launch {
            try {
                val name = queryDisplayName(uri)
                val ext = name.substringAfterLast('.', "").lowercase().ifBlank { "mp4" }.let { if (it.length in 1..5) it else "mp4" }
                val dir = File(ctx.cacheDir, "trim_jobs").apply { mkdirs() }
                // 清理 2 小时前的临时文件，防占用空间
                dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 2 * 3600_000L) runCatching { it.delete() } }
                val local = File(dir, "in_${System.currentTimeMillis()}.$ext")
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        ctx.contentResolver.openInputStream(uri)?.use { ins ->
                            local.outputStream().use { outs -> ins.copyTo(outs) }
                        } ?: return@runCatching false
                        local.length() > 0L
                    }.getOrDefault(false)
                }
                if (!ok) {
                    errorMsg = "读取所选文件失败，请换用本机相册或文件管理里的音视频文件"
                    preparing = false
                    return@launch
                }
                val (dur, _, _) = withContext(Dispatchers.IO) { MediaTrimmer.probeInput(ctx, local) }
                inputFile = local
                displayName = name
                durationMs = dur
                startText = "00:00"
                endText = MediaTrimmer.formatDurationMs(if (dur > 0) dur else 30_000L)
                progress = 0f
            } catch (t: Throwable) {
                errorMsg = "文件准备异常：${t.message?.take(40)}"
            } finally {
                preparing = false
            }
        }
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { handlePicked(it) }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { handlePicked(it) }

    fun adjustField(isStart: Boolean, deltaSec: Int) {
        focusManager.clearFocus()
        errorMsg = ""
        val cur = MediaTrimmer.parseDurationInputToMs(if (isStart) startText else endText) ?: 0L
        var next = (cur + deltaSec * 1000L).coerceAtLeast(0L)
        if (durationMs > 0L) next = minOf(next, durationMs)
        if (next == cur) {
            infoMsg = if (deltaSec < 0) "已经是 00:00 起点，不能再往前调了" else (if (durationMs > 0L) "已经是文件末尾（${MediaTrimmer.formatDurationMs(durationMs)}），不能再往后调了" else "已到当前可调上限")
            onBanner(infoMsg)
            return
        }
        infoMsg = ""
        val formatted = MediaTrimmer.formatDurationMs(next)
        if (isStart) startText = formatted else endText = formatted
    }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(
            "码流直接拷贝、不重新编码：不改变原编码、帧率、分辨率、采样率和音质。支持 MP3 / WAV / MP4 / M4A / MOV 等常见格式。",
            fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(VioletSoft)
                    .clickable(enabled = !busy && !preparing) { audioPicker.launch("audio/*") }, contentAlignment = Alignment.Center
            ) { Text("🎵 选音频", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.VioletStrong) }
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(TealSoft)
                    .clickable(enabled = !busy && !preparing) { videoPicker.launch("video/*") }, contentAlignment = Alignment.Center
            ) { Text("🎬 选视频", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
        }

        if (preparing) {
            Text("正在读取所选文件…", fontFamily = Sans, fontSize = 11.sp, color = Teal)
        }

        inputFile?.let { f ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(displayName, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                Text(
                    "原文件大小 ${"%.1f".format(f.length() / 1048576.0)} MB" + (if (durationMs > 0) " · 总时长 ${MediaTrimmer.formatDurationMs(durationMs)}" else " · 时长将在剪辑后给出"),
                    fontFamily = Sans, fontSize = 10.sp, color = InkSoft
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("开始时间", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            OutlinedTextField(
                                value = startText,
                                onValueChange = { startText = it.filter { c -> c.isDigit() || c == ':' || c == '.' }.take(10) },
                                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                modifier = Modifier.weight(1f).onFocusChanged { st -> if (!st.isFocused) MediaTrimmer.parseDurationInputToMs(startText)?.let { startText = MediaTrimmer.formatDurationMs(it) } },
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = Ink),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Ink, unfocusedTextColor = Ink,
                                    focusedBorderColor = Teal, unfocusedBorderColor = Line,
                                    cursorColor = Teal, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite
                                )
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("-5s", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(TealSoft).clickable(enabled = !busy) { adjustField(true, -5) }.padding(horizontal = 12.dp, vertical = 6.dp))
                            Text("+5s", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(TealSoft).clickable(enabled = !busy) { adjustField(true, 5) }.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text("结束时间", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                        OutlinedTextField(
                            value = endText,
                            onValueChange = { endText = it.filter { c -> c.isDigit() || c == ':' || c == '.' }.take(10) },
                            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                            modifier = Modifier.fillMaxWidth().onFocusChanged { st -> if (!st.isFocused) MediaTrimmer.parseDurationInputToMs(endText)?.let { endText = MediaTrimmer.formatDurationMs(it) } },
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = Ink),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Ink, unfocusedTextColor = Ink,
                                    focusedBorderColor = Teal, unfocusedBorderColor = Line,
                                    cursorColor = Teal, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite
                                )
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("-5s", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(TealSoft).clickable(enabled = !busy) { adjustField(false, -5) }.padding(horizontal = 12.dp, vertical = 6.dp))
                            Text("+5s", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(TealSoft).clickable(enabled = !busy) { adjustField(false, 5) }.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
                Text("输入小技巧：可直接打数字不用冒号，如 1020 自动当 10 分 20 秒；45 当 45 秒。", fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                if (infoMsg.isNotBlank()) {
                    Text(infoMsg, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val presets = MediaTrimmer.buildTrimPresets(if (durationMs > 0) durationMs else 30_000L)
                    val sCur = MediaTrimmer.parseDurationInputToMs(startText)
                    val eCur = MediaTrimmer.parseDurationInputToMs(endText)
                    presets.forEach { (label, sMs, eMs) ->
                        val selected = sCur == sMs && eCur == eMs
                        Box(
                            Modifier.heightIn(min = 34.dp).clip(RoundedCornerShape(50)).background(if (selected) InkSolid else PaperDeep)
                                .clickable(enabled = !busy) {
                                    focusManager.clearFocus()
                                    errorMsg = ""
                                    startText = MediaTrimmer.formatDurationMs(sMs)
                                    endText = MediaTrimmer.formatDurationMs(eMs)
                                    infoMsg = "已选「$label」：$startText ~ $endText"
                                }.padding(horizontal = 12.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontFamily = Sans, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = if (selected) Lime else Ink)
                        }
                    }
                }

                if (busy) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(5.dp), color = Teal, trackColor = PaperDeep)
                    Text("正在无损剪辑 ${(progress * 100).toInt()}%…（大文件请稍候）", fontFamily = Sans, fontSize = 10.sp, color = Teal)
                }

                Box(
                    Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (busy) PaperDeep else InkSolid)
                        .clickable(enabled = !busy) {
                            val sMs = MediaTrimmer.parseDurationInputToMs(startText)
                            val eMs = MediaTrimmer.parseDurationInputToMs(endText)
                            if (sMs == null || eMs == null) { errorMsg = "时间格式不对，请按「分:秒」或纯数字填写（如 01:30 或 90）"; return@clickable }
                            try { MediaTrimmer.validateRange(sMs, eMs, durationMs) } catch (ex: MediaTrimmer.TrimException) { errorMsg = ex.userMsg; return@clickable }
                            busy = true; errorMsg = ""; progress = 0.02f
                            startText = MediaTrimmer.formatDurationMs(sMs)
                            endText = MediaTrimmer.formatDurationMs(eMs)
                            scope.launch {
                                val outDir = File(ctx.cacheDir, "exports").apply { mkdirs() }
                                val res = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val (outF, rep) = MediaTrimmer.trim(ctx, f, displayName, outDir, sMs, eMs) { p -> progress = p }
                                        Triple(outF, rep, saveToMediaStore(ctx, outF, rep))
                                    }
                                }
                                res.onSuccess { (outF, rep, savedUri) ->
                                    outputFile = outF
                                    report = rep
                                    savedLocationMsg = if (savedUri != null) "已自动保存到系统相册/音乐库的「Zhaoxi剪辑」目录，也可以在下面直接分享或预览。"
                                        else "成片已生成在应用剪辑导出目录（Android/data/com.zhaoxi.app/files/Zhaoxi剪辑），也可直接点击下方分享保存到微信或文件管理器。"
                                }.onFailure { e ->
                                    errorMsg = e.message ?: "剪辑失败，请换 MP4/M4A/MP3/WAV 文件重试"
                                }
                                busy = false
                            }
                        }, contentAlignment = Alignment.Center
                ) { Text(if (busy) "剪辑中…" else "开始无损剪辑", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (busy) InkSoft else Lime) }
            }
        }

        if (errorMsg.isNotBlank()) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(AmberSoft).padding(9.dp)) {
                Text(errorMsg, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
            }
        }

        report?.let { r ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("✅ 剪辑完成 · ${r.method}", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                Text("成片时长：${MediaTrimmer.formatDurationMs(r.outputDurationMs, true)}（起 ${MediaTrimmer.formatDurationMs(r.actualStartMs)} – 止 ${MediaTrimmer.formatDurationMs(r.actualEndMs)}）", fontFamily = Sans, fontSize = 10.5.sp, color = Ink)
                if (r.hasVideo && r.width > 0) Text("画面与帧率：${r.width}×${r.height} · ${if (r.fpsLabel.isNotBlank()) r.fpsLabel else "原帧率保持"}（未重编码）", fontFamily = Sans, fontSize = 10.sp, color = Ink)
                if (r.sampleRateHz > 0) Text("音频参数：${r.sampleRateHz} Hz · ${r.channels} 声道 · 码率约 ${r.bitrateKbps} kbps", fontFamily = Sans, fontSize = 10.sp, color = Ink)
                Text("大小：${"%.2f".format(r.inputBytes / 1048576.0)} MB → ${"%.2f".format(r.outputBytes / 1048576.0)} MB · ${r.codecLabel}", fontFamily = Sans, fontSize = 10.sp, color = Ink)
                Text(r.note, fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 14.sp, color = InkSoft)
                Text(savedLocationMsg, fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = com.zhaoxi.app.ui.theme.TealStrong)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val of = outputFile
                    Box(
                        Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(InkSolid).clickable(enabled = of != null) {
                            of?.let { shareMediaFile(ctx, it, r.mimeType) }
                        }, contentAlignment = Alignment.Center
                    ) { Text("分享 / 发送给朋友", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Lime) }
                    Box(
                        Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(CardWhite).clickable(enabled = of != null) {
                            of?.let { openMediaPreview(ctx, it, r.mimeType) }
                        }, contentAlignment = Alignment.Center
                    ) { Text("打开预览", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal) }
                }
            }
        }
    }
}

private fun shareMediaFile(ctx: Context, file: File, mime: String) {
    runCatching {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime.ifBlank { "application/octet-stream" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(intent, "发送剪辑后的文件").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
    }
}

private fun openMediaPreview(ctx: Context, file: File, mime: String) {
    runCatching {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }
}

/** 把剪好的文件写入系统相册（视频）或音乐库（音频），免存储权限（Android 10+）；Android 8-9 写入应用专属外部目录。 */
private fun saveToMediaStore(ctx: Context, file: File, rep: MediaTrimmer.TrimReport): Uri? {
    return runCatching {
        val isVideo = rep.hasVideo
        val isWav = file.extension.equals("wav", ignoreCase = true)
        val mime = when {
            isVideo -> "video/mp4"
            isWav -> "audio/wav"
            rep.container == "MP3" -> "audio/mpeg"
            else -> "audio/mp4"
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val collection = if (isVideo) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val relDir = (if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC) + File.separator + "Zhaoxi剪辑"
            val cv = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, rep.outputFileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(collection, cv) ?: return@runCatching null
            ctx.contentResolver.openOutputStream(uri)?.use { outs -> file.inputStream().use { it.copyTo(outs) } } ?: return@runCatching null
            cv.clear()
            cv.put(MediaStore.MediaColumns.IS_PENDING, 0)
            ctx.contentResolver.update(uri, cv, null, null)
            uri
        } else {
            val pub = ctx.getExternalFilesDir(if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC) ?: ctx.filesDir
            val dir = File(pub, "Zhaoxi剪辑").apply { mkdirs() }
            file.copyTo(File(dir, rep.outputFileName), overwrite = true)
            null
        }
    }.getOrNull()
}
