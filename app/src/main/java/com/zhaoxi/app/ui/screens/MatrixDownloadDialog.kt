package com.zhaoxi.app.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.CircleIconButton
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft
import com.zhaoxi.app.update.UpdateChecker
import com.zhaoxi.app.update.UpdateException
import com.zhaoxi.app.update.UpdateRelease
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** 矩阵化简器下载入口：当前版本点击后直接执行 App 内安装包下载（原旧版弹窗实现保留在 Legacy 函数中供恢复开关使用）。 */
@Composable
fun MatrixDownloadDialog(onClose: () -> Unit) {
    if (com.zhaoxi.app.data.ExternalEntrySwitch.enabled(LocalContext.current)) {
        LegacyMatrixDownloadDialogBody(onClose)
    } else {
        ProjectDirectDownloadDialog(projectKey = "matrix", onClose = onClose)
    }
}

@Composable
private fun LegacyMatrixDownloadDialogBody(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    var downloaded by remember { mutableStateOf<File?>(null) }
    val releasesPage = com.zhaoxi.app.util.LinkResolver.open(com.zhaoxi.app.util.VaultTokens.B3)
    val webHtmlUrl = com.zhaoxi.app.util.LinkResolver.open(com.zhaoxi.app.util.VaultTokens.B2)

    fun openUrl(u: String) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
    }

    suspend fun downloadMatrixApk(rel: UpdateRelease, onProgress: (Int) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, "matrix-reducer-${rel.version}.apk")
            val part = File(dir, "matrix-reducer-${rel.version}.apk.part")
            if (part.exists()) part.delete()
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(rel.apkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000; readTimeout = 20_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Zhaoxi-Android-Matrix")
                }
                val code = conn.responseCode
                if (code !in 200..299) throw UpdateException("下载失败：HTTP $code", "HTTP $code")
                val expected = rel.apkSize.takeIf { it > 0 } ?: conn.contentLengthLong
                val md = java.security.MessageDigest.getInstance("SHA-256")
                var read = 0L; var lastPct = -1
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            md.update(buf, 0, n)
                            read += n
                            if (expected > 0) {
                                val pct = ((read * 100) / expected).toInt().coerceIn(0, 100)
                                if (pct != lastPct) { lastPct = pct; withContext(Dispatchers.Main) { onProgress(pct) } }
                            }
                        }
                    }
                }
                val sha = md.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
                if (rel.apkSha256 != null && sha != rel.apkSha256) throw UpdateException("安装包 SHA-256 校验不一致，已删除防篡改文件", "SHA mismatch")
                if (read < 10_000 || (expected > 0 && read != expected)) throw UpdateException("安装包下载不完整，请重试", "Incomplete")
                if (target.exists()) target.delete()
                part.renameTo(target)
                withContext(Dispatchers.Main) { onProgress(100) }
                target
            } catch (e: Exception) {
                runCatching { if (part.exists()) part.delete() }
                throw if (e is UpdateException) e else UpdateException("下载连接超时或被网络拦截（GitHub 资源服务器）。可点「打开 Releases」用浏览器自带网络下载。", "Network error")
            } finally { conn?.disconnect() }
        }
    }


    fun downloadLatest() {
        if (busy) return
        busy = true; status = "正在从 GitHub Releases 获取最新版本信息…"; progress = 0
        scope.launch {
            try {
                val rel: UpdateRelease? = withContext(Dispatchers.IO) {
                    val conn = (URL(com.zhaoxi.app.BuildConfig.DEBUG.let { isDbg -> if (isDbg) ctx.getSharedPreferences("zhaoxi_update_debug", android.content.Context.MODE_PRIVATE).getString("matrix_endpoint", null)?.takeIf { it.startsWith("http://10.0.2.2") } ?: com.zhaoxi.app.util.LinkResolver.open(com.zhaoxi.app.util.VaultTokens.B1) else com.zhaoxi.app.util.LinkResolver.open(com.zhaoxi.app.util.VaultTokens.B1) }).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 12_000; readTimeout = 15_000
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("User-Agent", "Zhaoxi-Android-Matrix")
                    }
                    try {
                        val code = conn.responseCode
                        if (code != 200) throw UpdateException("获取版本失败（HTTP $code）", "HTTP $code")
                        conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.let { UpdateChecker.parseRelease(it) }
                    } finally { conn.disconnect() }
                }
                if (rel == null) { status = "最新 Release 里没找到 APK 安装包，可点下方「打开 Releases」手动选择。"; busy = false; return@launch }
                status = "正在下载 ${rel.tag}（约 ${rel.apkSize / 1024} KB）…"
                val r = downloadMatrixApk(rel) { p -> progress = p }
                val f = r.getOrNull()
                if (f == null) { status = (r.exceptionOrNull()?.message ?: "下载失败，请重试") + "；也可点「打开 Releases」在浏览器下载。"; busy = false; return@launch }
                downloaded = f
                if (UpdateChecker.installApk(ctx, f)) {
                    status = "已下载完成并打开系统安装器，确认安装即可（朝夕内原有日程不受影响）。"
                } else {
                    status = "已下载完成！安装前需先允许朝夕「安装未知应用」，授权后点下方「继续安装」。"
                }
            } catch (e: Exception) {
                status = (e.message ?: "网络异常") + "；也可点「打开 Releases」在浏览器下载。"
            }
            busy = false
        }
    }


    AnimatedAppDialog(onDismissRequest = { if (!busy) onClose() }) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(CardWhite)
                .border(1.dp, com.zhaoxi.app.ui.theme.Line, RoundedCornerShape(28.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(VioletSoft), contentAlignment = Alignment.Center) {
                    Text("🧮", fontFamily = Sans, fontSize = 21.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("矩阵化简器 · MatrixReducer", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("独立小工具 · 从作者的 GitHub 单独下载", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                }
                CircleIconButton(Icons.Rounded.Close, "关闭", onClose, size = 34.dp)
            }

            Text(
                "离线矩阵计算工具：行最简形（RREF）、一步步初等行变换演示、手写公式识别与线性方程组求解。已改为独立安装包，不再内嵌在朝夕里占体积。",
                fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 19.sp, color = InkSoft
            )

            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).padding(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("· 安卓安装包：MatrixReducer（APK，约 160 KB）", fontFamily = Sans, fontSize = 11.5.sp, color = Ink)
                    Text("· 也可以直接打开网页版 HTML（无需安装）", fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
                }
            }

            if (busy || progress > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                        Box(Modifier.fillMaxWidth((progress / 100f).coerceIn(0.02f, 1f)).height(6.dp).clip(RoundedCornerShape(50)).background(Teal))
                    }
                }
            }
            if (status.isNotBlank()) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(11.dp)) {
                    Text(status, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = Ink)
                }
            }

            Box(
                Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp)).background(if (busy) PaperDeep else InkSolid)
                    .clickable(enabled = !busy) {
                        if (downloaded != null) {
                            val ok = UpdateChecker.installApk(ctx, downloaded!!)
                            status = if (ok) "已重新打开系统安装器" else "仍未获得安装权限，请在刚打开的页面允许「安装未知应用」后再点这里"
                        } else downloadLatest()
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Download, null, tint = if (busy) InkFaint else Lime, modifier = Modifier.size(18.dp))
                    Text(
                        when {
                            busy -> "下载中 $progress%"
                            downloaded != null -> "继续安装 / 重新安装"
                            else -> "下载安装安卓版（Releases）"
                        },
                        fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (busy) InkSoft else Lime
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(VioletSoft)
                        .clickable { openUrl(releasesPage) }, contentAlignment = Alignment.Center
                ) {
                    Text("打开 Releases", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.VioletStrong)
                }
                Box(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(AmberSoft)
                        .clickable { openUrl(webHtmlUrl) }, contentAlignment = Alignment.Center
                ) {
                    Text("下载网页 HTML 版", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
            }
            Text("提示：从 GitHub 下载 APK 会经过浏览器或系统下载器；安装时如提示签名来源，请核对包名与大小。", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
        }
    }
}
