package com.zhaoxi.app.ui.screens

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text as M3Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.WebView
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.CircleIconButton
import com.zhaoxi.app.ui.components.Text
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
import com.zhaoxi.app.ui.theme.TealStrong
import com.zhaoxi.app.ui.theme.VioletSoft
import com.zhaoxi.app.update.DirectProjectDownloader
import kotlinx.coroutines.launch
import java.io.File

/**
 * 项目 App 内直接下载弹窗：先展示确认页，用户点「确认下载并开始」后才下载安装包，完成后调系统安装器。
 * 页面内没有任何跳转到外部网站或 GitHub 仓库页面的按钮。
 */
@Composable
fun ProjectDirectDownloadDialog(projectKey: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("尚未开始下载：请先阅读下方说明，点击「确认下载」后才会开始下载安装包（不会点一下就自动下载）。") }
    var apkFile by remember { mutableStateOf<File?>(null) }
    var htmlFile by remember { mutableStateOf<File?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }
    var htmlBusy by remember { mutableStateOf(false) }

    val title = if (projectKey == "battery") "Battery Link 电量共享" else "矩阵化简器 · MatrixReducer"

    LaunchedEffect(retryTick) {
        if (retryTick == 0) return@LaunchedEffect // 首次打开仅展示确认界面，用户点击确认后才下载
        busy = true
        progress = 0
        apkFile = null
        status = "正在获取最新安装包版本并直接下载…"
        try {
            val f = DirectProjectDownloader.downloadApk(ctx, projectKey) { p -> progress = p }
            apkFile = f
            if (DirectProjectDownloader.installOrRequestPermission(ctx, f)) {
                status = "安装包已下载完成，并已调起系统安装器，确认安装即可。"
            } else {
                status = "安装包已下载到本机！如系统提示需允许「安装未知应用」，授权后点下方「继续安装」。"
            }
        } catch (e: Exception) {
            status = "直接下载未完成：" + (e.message ?: "网络异常") + "。可点击下方「重新下载」再试（不会打开外部网页）。"
        }
        busy = false
    }

    AnimatedAppDialog(onDismissRequest = { onClose() }) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CardWhite)
                .border(1.dp, Line, RoundedCornerShape(26.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(VioletSoft), contentAlignment = Alignment.Center) {
                    Text(if (projectKey == "battery") "🔋" else "🧮", fontSize = 20.sp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("App 内直接下载安装 · 不跳转外部网页", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
                CircleIconButton(Icons.Rounded.Close, "关闭", onClose, size = 34.dp)
            }

            if (htmlFile != null) {
                Text("已在本机离线打开矩阵网页版（文件已下载到应用私有目录）：", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                Box(Modifier.fillMaxWidth().height(360.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, Line, RoundedCornerShape(14.dp))) {
                    AndroidView(factory = { c -> WebView(c).apply { loadUrl("file://" + htmlFile!!.absolutePath) } }, modifier = Modifier.fillMaxWidth())
                }
                Box(
                    Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).background(PaperDeep).clickable { htmlFile = null },
                    contentAlignment = Alignment.Center
                ) { Text("返回安装包下载视图", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
            } else {
                Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                    Box(Modifier.fillMaxWidth((progress / 100f).coerceIn(0f, 1f)).height(7.dp).clip(RoundedCornerShape(50)).background(Teal))
                }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (apkFile != null) TealSoft else Paper).padding(11.dp)) {
                    Text(status, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = Ink)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(if (busy) PaperDeep else InkSolid)
                            .clickable(enabled = !busy) {
                                val f = apkFile
                                if (f != null) {
                                    val ok = DirectProjectDownloader.installOrRequestPermission(ctx, f)
                                    status = if (ok) "已重新调起系统安装器" else "仍需先允许「安装未知应用」后再点继续安装"
                                } else retryTick++
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            when {
                                busy -> "下载中 $progress%"
                                apkFile != null -> "继续安装"
                                retryTick == 0 -> "确认下载并开始"
                                else -> "重新下载"
                            },
                            fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (busy) InkSoft else Lime
                        )
                    }
                    if (projectKey == "matrix") {
                        Box(
                            Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(if (htmlBusy) PaperDeep else VioletSoft)
                                .clickable(enabled = !htmlBusy) {
                                    htmlBusy = true
                                    scope.launch {
                                        try {
                                            status = "正在把网页 HTML 版直接下载到本机…"
                                            val f = DirectProjectDownloader.downloadMatrixHtml(ctx) { p -> if (p % 20 == 0) progress = p }
                                            htmlFile = f
                                            status = "网页版已下载到本机"
                                        } catch (e: Exception) {
                                            status = "网页版下载失败：" + (e.message ?: "网络异常")
                                        }
                                        htmlBusy = false
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) { Text(if (htmlBusy) "下载网页版中…" else "下载网页 HTML 版", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
                    }
                }
            }
            Text("下载过程仅在应用内部请求安装包文件；安装器为 Android 系统组件。", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
        }
    }
}

@Composable
private fun UnusedProgressHint() {
    // 保留 Material 进度组件引用占位（防止误删 import 时编译器提示），不在界面中渲染
    if (false) CircularProgressIndicator(color = Teal)
}
