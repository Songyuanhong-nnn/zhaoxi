package com.zhaoxi.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import com.zhaoxi.app.ui.components.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.R
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.update.UpdateChecker
import com.zhaoxi.app.update.UpdateRelease
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/** 更新弹层：展示 GitHub Release 说明，应用内下载 APK 并交给系统安装器。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSheet(
    release: UpdateRelease,
    currentVersion: String,
    onDismiss: () -> Unit,
    onBanner: (String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(-1f) }
    var message by remember { mutableStateOf<String?>(null) }
    var downloaded by remember { mutableStateOf<File?>(null) }
    val downloading = progress in 0f..99.9f
    val sizeText = if (release.apkSize > 0) String.format(Locale.US, "%.1f MB", release.apkSize / 1048576.0) else "APK"
    var isError by remember { mutableStateOf(false) }
    var showPkgHandoff by remember { mutableStateOf(false) }
    var channelMode by remember { mutableStateOf(com.zhaoxi.app.update.ReleaseMirrorAccelerator.channelMode(context)) }
    var activeChannelLabel by remember { mutableStateOf("") }
    fun locError(e: Throwable?): String = when (e) {
        is com.zhaoxi.app.update.UpdateException -> AppLang.t(e.zh, e.en)
        else -> (e?.message ?: AppLang.t("请检查网络后重试", "Check your connection and try again")) +
            AppLang.t(" · 更新失败别着急，推荐换个时间段（清晨 6–8 点或深夜 23 点后）再试一次", " · If it fails, try again in a quieter time slot (6–8 am or after 11 pm)")
    }

    fun startOrInstall(overrideMode: String? = null) {
        val file = downloaded
        if (file != null && file.exists()) {
            if (UpdateChecker.installApk(context, file)) {
                onBanner(AppLang.t("已打开系统安装器，请确认更新", "The system installer has been opened — please confirm the update"))
                onDismiss()
            } else {
                isError = false
                message = AppLang.t("已下载完成。请允许朝夕「安装未知应用」，返回后再点一次「立即安装」。", "Downloaded. Please allow Zhaoxi to install unknown apps, then come back and tap Install now again.")
            }
            return
        }
        if (downloading) return
        message = null
        isError = false
        progress = 0f
        scope.launch {
            val result = UpdateChecker.downloadApk(context, release, channelMode = overrideMode ?: channelMode) { pct -> progress = pct.toFloat() }
            activeChannelLabel = UpdateChecker.lastUsedChannelLabel
            result.onSuccess { f ->
                downloaded = f
                progress = 100f
                if (UpdateChecker.installApk(context, f)) {
                    onBanner(AppLang.t("下载完成，已打开系统安装器", "Download complete — the system installer is open"))
                    onDismiss()
                } else {
                    isError = false
                    message = AppLang.t("下载完成。请允许朝夕「安装未知应用」，返回后再点一次「立即安装」。", "Download complete. Please allow Zhaoxi to install unknown apps, then come back and tap Install now again.")
                }
            }.onFailure { e ->
                progress = -1f
                isError = true
                val detail = locError(e)
                message = AppLang.t("下载失败：$detail。可点下方「⚡ 优先加速快捷下载」经 akams 加速中转重试，或用附近高版本手机互传。", "Download failed: $detail. Try the one-tap accelerated download below, or get it from a nearby newer device.")
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!downloading) onDismiss() },
        sheetState = sheetState,
        containerColor = Paper,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
        ) {
            // 头图
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF17444A), Color(0xFF102E2C), Color(0xFF081E22))))
            ) {
                Canvas(Modifier.matchParentSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFFFA36B).copy(alpha = 0.46f), Color.Transparent),
                            center = Offset(size.width * 0.9f, size.height * 0.1f),
                            radius = size.width * 0.52f
                        ),
                        radius = size.width * 0.52f,
                        center = Offset(size.width * 0.9f, size.height * 0.1f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Lime.copy(alpha = 0.22f), Color.Transparent),
                            center = Offset(size.width * 0.05f, size.height * 0.95f),
                            radius = size.width * 0.4f
                        ),
                        radius = size.width * 0.4f,
                        center = Offset(size.width * 0.05f, size.height * 0.95f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_full),
                        contentDescription = "朝夕",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(58.dp).clip(RoundedCornerShape(17.dp))
                    )
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t("发现新版本", "New version available"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = Lime)
                        Spacer(Modifier.height(3.dp))
                        Text("朝夕 v${release.version}", fontFamily = Display, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Spacer(Modifier.height(2.dp))
                        Text(AppLang.t("当前 v$currentVersion  →  最新 v${release.version} · $sizeText", "Current v$currentVersion → latest v${release.version} · $sizeText") + if (release.apkSha256 != null) " · " + AppLang.t("SHA-256 校验", "SHA-256 verified") else "", fontFamily = Sans, fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.62f))
                    }
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(Lime), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.SystemUpdateAlt, null, tint = OnLime, modifier = Modifier.size(19.dp))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            Text(release.name, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(7.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 210.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(CardWhite)
                    .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(20.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(prettyNotes(release.notes), fontFamily = Sans, fontSize = 11.8.sp, lineHeight = 19.sp, color = InkSoft)
                Spacer(Modifier.height(4.dp))
                Text(AppLang.t("下载来源：GitHub Releases · 应用内下载并校验 · 安装由系统确认", "Download source: GitHub Releases · In-app download and verification · Installation confirmed by the system"), fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
            }
            Spacer(Modifier.height(10.dp))

            message?.let {
                Text(
                    it,
                    fontFamily = Sans,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    color = if (isError) Coral else InkSoft,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperDeep).padding(horizontal = 12.dp, vertical = 9.dp)
                )
                Spacer(Modifier.height(10.dp))
            }
            // akams 加速中转下载通道（自动回退 / 优先加速 / 仅直连），界面不展示任何仓库网址
            Text(AppLang.t("下载通道（网络差可选加速中转）", "Download channel (use acceleration on slow networks)"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    com.zhaoxi.app.update.ReleaseMirrorAccelerator.CHANNEL_AUTO to "自动（直连+加速回退）",
                    com.zhaoxi.app.update.ReleaseMirrorAccelerator.CHANNEL_MIRROR_FIRST to "优先 akams 加速",
                    com.zhaoxi.app.update.ReleaseMirrorAccelerator.CHANNEL_DIRECT_ONLY to "仅直连"
                ).forEach { (mode, label) ->
                    val on = channelMode == mode
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) InkSolid else PaperDeep)
                            .clickable(enabled = !downloading) {
                                channelMode = mode
                                com.zhaoxi.app.update.ReleaseMirrorAccelerator.setChannelMode(context, mode)
                            }.padding(vertical = 8.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(label, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft, maxLines = 1, softWrap = false) }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (activeChannelLabel.isNotBlank() && !downloading) {
                Text(AppLang.t("本次已完成下载通道：$activeChannelLabel", "Last used channel: $activeChannelLabel"), fontFamily = Sans, fontSize = 10.sp, color = Teal)
                Spacer(Modifier.height(6.dp))
            }
            if (channelMode != com.zhaoxi.app.update.ReleaseMirrorAccelerator.CHANNEL_MIRROR_FIRST || isError) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(13.dp))
                        .background(if (downloading) PaperDeep else com.zhaoxi.app.ui.theme.TealBtn)
                        .clickable(enabled = !downloading) {
                            channelMode = com.zhaoxi.app.update.ReleaseMirrorAccelerator.CHANNEL_MIRROR_FIRST
                            com.zhaoxi.app.update.ReleaseMirrorAccelerator.setChannelMode(context, channelMode)
                            startOrInstall(overrideMode = com.zhaoxi.app.update.ReleaseMirrorAccelerator.CHANNEL_MIRROR_FIRST)
                        },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("⚡ 快捷下载最新 Release（优先 akams 加速中转）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (downloading) InkSoft else Color.White)
                }
                Spacer(Modifier.height(8.dp))
            }

            // 下载不了最新版时的备选通道：从附近装了高版本的朝夕手机通过 WiFi/热点/蓝牙互传安装包（不经云端）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isError) com.zhaoxi.app.ui.theme.TealBtn else PaperDeep)
                    .clickable { showPkgHandoff = true }
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    AppLang.t("📦 下载慢或下不了？从附近高版本手机互传安装包 ›", "📦 Slow or failed download? Get APK from a nearby newer device ›"),
                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    color = if (isError) Color.White else  com.zhaoxi.app.ui.theme.TealStrong
                )
            }
            Spacer(Modifier.height(10.dp))
            if (progress >= 0f) {
                LinearProgressIndicator(
                    progress = { (progress.coerceIn(0f, 100f)) / 100f },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                    color = Lime,
                    trackColor = PaperDeep,
                    strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                Spacer(Modifier.height(12.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .height(52.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(CardWhite)
                        .border(1.dp, Line, RoundedCornerShape(18.dp))
                        .clickable(enabled = !downloading, onClick = onDismiss)
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(if (downloaded != null) AppLang.t("稍后", "Later") else AppLang.t("稍后再说", "Not now"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (downloading) Color(0xFF35544A) else Ink)
                        .clickable(enabled = !downloading, onClick = { startOrInstall() })
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        run {
                            val pct = progress.toInt().coerceIn(0, 100)
                            when {
                                downloaded != null -> AppLang.t("立即安装", "Install now")
                                downloading -> AppLang.t("下载中 $pct%", "Downloading $pct%")
                                else -> AppLang.t("立即更新 · $sizeText", "Update now · $sizeText")
                            }
                        },
                        fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (downloading) Color.White.copy(alpha = 0.8f) else Color.White
                    )
                }
            }
        }
    }

    if (showPkgHandoff) {
        PackageHandoffDialog(onClose = { showPkgHandoff = false }, onBanner = onBanner)
    }
}

private fun prettyNotes(raw: String): String {
    val lines = raw.replace("\r\n", "\n").split("\n").map { line ->
        var l = line.trim()
        l = l.replace(Regex("^#{1,6}\\s*"), "")
        l = l.replace("**", "").replace("__", "").replace("`", "")
        l = l.replace(Regex("^[-*]\\s+"), "• ")
        l
    }
    val out = ArrayList<String>()
    for (l in lines) {
        if (l.isBlank()) {
            if (out.isNotEmpty() && out.last().isNotBlank()) out.add("")
        } else out.add(l)
    }
    return out.joinToString("\n").trim()
}
