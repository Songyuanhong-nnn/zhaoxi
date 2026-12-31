package com.zhaoxi.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.battery.BatteryShareEngine
import com.zhaoxi.app.ui.components.AnimatedAppDialog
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
import com.zhaoxi.app.world.WorldService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * 「音视频工具」双页合并入口（遵循最少按钮原则，一个入口内切换）：
 * Tab 0：本机音视频无损剪辑（MediaTrimPanel）；
 * Tab 1：工具集广播 Beta（把本机的剪辑工具投给同 Wi-Fi/热点/蓝牙网络的电脑、MacBook、iPhone，浏览器打开即可用，处理在本机完成后传回对方）。
 */
@Composable
fun ToolsHubDialog(initialTab: Int = 0, onClose: () -> Unit, onBanner: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(initialTab) }
    var serverOn by remember { mutableStateOf(WorldService.isHosting()) }
    var port by remember { mutableStateOf(if (WorldService.isHosting()) WorldService.currentPort() else 8765) }
    var ownedByThisDialog by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var urls by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    fun refreshUrls() {
        port = if (WorldService.isHosting()) WorldService.currentPort() else port
        if (port <= 0) port = 8765
        urls = collectLanUrls(port)
    }

    LaunchedEffect(serverOn) {
        refreshUrls()
        while (true) {
            serverOn = WorldService.isHosting()
            refreshUrls()
            delay(3000)
        }
    }

    fun copyText(label: String, text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        onBanner("已复制：$text")
    }

    fun shareUrl(url: String) {
        runCatching {
            val it = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "朝夕工具集（局域网）")
                putExtra(Intent.EXTRA_TEXT, "连上我的 Wi-Fi 或热点后，在浏览器打开这个地址就能用我手机上的工具：$url")
            }
            ctx.startActivity(Intent.createChooser(it, "分享工具集链接给同伴").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        }
    }

    AnimatedAppDialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.fillMaxWidth().heightIn(max = 740.dp).clip(shape).background(CardWhite)
                .border(1.dp, Line, shape).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🛠 音视频工具与广播", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable(onClick = onClose).padding(4.dp))
            }

            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperDeep).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("✂️ 无损剪辑" to 0, "📡 工具广播 Beta" to 1).forEach { (label, idx) ->
                    Box(
                        Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(11.dp))
                            .background(if (tab == idx) InkSolid else PaperDeep)
                            .clickable { tab = idx }, contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (tab == idx) Lime else InkSoft)
                    }
                }
            }

            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (tab == 0) {
                    MediaTrimPanel(onBanner = onBanner)
                } else {
                    Text(
                        "把你的手机当成「工具服务器」：同伴不用装 App，只要连上你的 Wi-Fi 或手机热点（或蓝牙网络共享），在电脑、MacBook、iPhone 的浏览器里输入下面的网址，就能直接把音视频传给你的手机做无损剪辑，再下载回他们自己的设备。",
                        fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.sp, color = InkSoft
                    )

                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(if (serverOn) "🟢 工具广播服务运行中" else "⚪ 工具广播未开启", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (serverOn) Teal else Ink)
                            Text("附近电量只在「我的-右上角电池」弹窗打开时工作，退出即停不耗电", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                        }
                        Switch(
                            checked = serverOn, enabled = !busy,
                            onCheckedChange = { on ->
                                if (busy) return@Switch
                                if (on) {
                                    busy = true
                                    scope.launch {
                                        val p = withContext(Dispatchers.IO) {
                                            // 工具广播本身不再常驻拉起电量引擎（避免后台耗电）
                                            if (WorldService.isHosting()) WorldService.currentPort() else WorldService.startHost(ctx)
                                        }
                                        ownedByThisDialog = true
                                        port = if (p > 0) p else 8765
                                        serverOn = p > 0
                                        if (p > 0) onBanner("工具集广播已开启，把链接发给同一网络下的同伴即可") else onBanner("端口启动失败，请检查局域网权限")
                                        busy = false
                                    }
                                } else {
                                    // 只在非小镇开服占用时才关闭 HTTP 服务，避免影响正在一起专注的房间
                                    ownedByThisDialog = false
                                    BatteryShareEngine.stop(ctx)
                                    BatteryShareEngine.setBroadcastEnabled(ctx, false)
                                    if (!WorldService.isHostingTownRoom()) {
                                        WorldService.stopHost()
                                        serverOn = false
                                        onBanner("工具广播已关闭")
                                    } else {
                                        onBanner("小镇开服仍在运行，8765 端口服务保持共享（已关闭电量广播）")
                                    }
                                }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Lime, checkedTrackColor = Teal)
                        )
                    }

                    if (serverOn) {
                        Text("🔗 对方浏览器打开以下任一地址即可（首选第一个）：", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                        urls.forEach { (url, tag) ->
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(tag, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                                Text(url, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(9.dp)).background(CardWhite).clickable { copyText("工具广播地址", url) }, contentAlignment = Alignment.Center) {
                                        Text("复制链接", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                                    }
                                    Box(Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(9.dp)).background(CardWhite).clickable { shareUrl(url) }, contentAlignment = Alignment.Center) {
                                        Text("发给同伴", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    }
                                    Box(Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(9.dp)).background(CardWhite).clickable {
                                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                    }, contentAlignment = Alignment.Center) {
                                        Text("本机预览", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                                    }
                                }
                            }
                        }
                    }

                    // 跨端上线与下载指南
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(VioletSoft).padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("📱💻 PC / MacBook / iPhone 怎么同步用？", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.VioletStrong)
                        Text(
                            "• Windows 电脑：直接用 Chrome/Edge 打开上面的网址即可，无需安装；也可在 Releases 下载朝夕桌面版（已内置「跨端工具与电量」页一键唤起）。\n" +
                                "• MacBook：Safari/Chrome 直接打开本页即可用剪辑；点 Safari「分享 → 添加到程序坞」或 Chrome「安装页面为应用」就能把工具站变成 Mac 上的独立 App。原生 macOS 桌面版可在 Releases 下载（通用 JAR + 双击启动脚本或 macOS DMG 云端构建）。\n" +
                                "• iPhone / iPad：用 Safari 打开上面的网址 → 点底部「分享」→「添加到主屏幕」，它就会像原生 App 一样全屏放在桌面上。原生 iOS 版已加入「跨端工具」原生页，可在 Releases 下载 iOS 工程或未签名 IPA（用 AltStore / Sideloadly 自签安装）。\n" +
                                "• 蓝牙怎么连：两台设备先用系统蓝牙配对 → 手机系统设置开启「蓝牙网络共享 / Bluetooth tethering」→ 电脑在蓝牙设备里「连接到网络（PAN）」→ 使用上方列表里标注「蓝牙/虚拟网卡」的 IP 地址访问本页。",
                            fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = Ink
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(10.dp)).background(InkSolid).clickable {
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest"))) }
                            }, contentAlignment = Alignment.Center
                        ) { Text("去 Releases 下载各端安装包", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Lime) }
                    }

                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Beta 工具位说明与安全边界", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text("本 Beta 版先开放「无损音视频剪辑」，并在网页上预留后续工具接入位（文档智能拆解、批量图像处理）。安全上：只监听局域网端口（本机不做公网映射），上传文件名去路径防注入，临时上传文件处理完即删、超过 20 分钟自动清理。若搜不到设备，请检查路由器是否开了「AP 隔离 / 客户端隔离」。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft)
                    }
                }
            }
        }
    }
}

private fun collectLanUrls(port: Int): List<Pair<String, String>> {
    val out = LinkedHashMap<String, String>()
    runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { runCatching { it.isUp && !it.isLoopback && !it.isVirtual }.getOrDefault(false) }
            .forEach { ni ->
                val ifName = ni.name.orEmpty().lowercase()
                ni.inetAddresses.toList().filterIsInstance<Inet4Address>()
                    .mapNotNull { it.hostAddress }
                    .filter { it.startsWith("192.168.") || it.startsWith("10.") || (it.startsWith("172.") && !it.startsWith("169.")) }
                    .forEach { ip ->
                        val tag = when {
                            "bt" in ifName || "pan" in ifName || "rndis" in ifName -> "蓝牙网络共享网段（蓝牙已配对并连接网络时使用）"
                            "ap" in ifName || "swlan" in ifName || "tether" in ifName -> "手机热点网段（对方连你手机热点时用）"
                            "wlan" in ifName || "wifi" in ifName -> "Wi-Fi 局域网地址（同一 Wi-Fi 推荐）"
                            else -> "局域网网段（网卡 $ifName）"
                        }
                        val url = "http://$ip:$port/tools"
                        if (url !in out) out[url] = tag
                    }
            }
    }
    return out.entries.map { it.key to it.value }
}
