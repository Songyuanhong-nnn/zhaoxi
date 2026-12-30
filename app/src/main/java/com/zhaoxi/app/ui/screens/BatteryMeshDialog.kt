package com.zhaoxi.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.battery.BatteryLinkProtocol
import com.zhaoxi.app.battery.BatteryMeshLayout
import com.zhaoxi.app.battery.BatteryShareEngine
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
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
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * 附近设备电量 · 网状拓扑弹窗（入口：「我的」右上角电池 icon）。
 * 兼容 BatteryLink 协议（UDP 9876 BLNK + BLE 0xFFFF 10 字节广播直读）与朝夕网页/热点扩展通道。
 */
@Composable
fun BatteryMeshDialog(onClose: () -> Unit, onBanner: (String) -> Unit) {
    val ctx = LocalContext.current
    var peers by remember { mutableStateOf<List<BatteryShareEngine.PeerNode>>(emptyList()) }
    var selfBat by remember { mutableStateOf(BatteryShareEngine.readSelfBattery(ctx)) }
    var shareOn by remember { mutableStateOf(BatteryShareEngine.isBroadcastEnabled()) }
    var bleOn by remember { mutableStateOf(BatteryShareEngine.isBleEnabled()) }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var lastLayout by remember { mutableStateOf<BatteryMeshLayout.Graph?>(null) }

    // 仅在前台且弹窗打开时运行；App 退后台/弹窗关闭立即停止并清空，不占后台内存与电量
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var foregroundTick by remember { mutableStateOf(0) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> foregroundTick++
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    BatteryShareEngine.stop(ctx)
                    peers = emptyList()
                    foregroundTick--
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(obs)
            BatteryShareEngine.stop(ctx)
            peers = emptyList()
        }
    }

    LaunchedEffect(foregroundTick > 0) {
        if (foregroundTick <= 0) return@LaunchedEffect
        BatteryShareEngine.start(ctx)
        // 首次进入立即查一次，随后每 5 分钟自动更新一次
        while (true) {
            BatteryShareEngine.announceQuery()
            peers = BatteryShareEngine.onlinePeers()
            selfBat = BatteryShareEngine.readSelfBattery(ctx)
            delay(BatteryLinkProtocol.REFRESH_INTERVAL_MS)
        }
    }

    val blePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val granted = grants.values.all { it }
        if (granted) {
            BatteryShareEngine.setBleEnabled(ctx, true)
            bleOn = true
            onBanner("蓝牙电量直读已开启，正在搜索附近 BatteryLink 广播…")
        } else {
            bleOn = false
            onBanner("未授予附近蓝牙权限，蓝牙直读未开启（Wi-Fi / 热点通道不受影响）")
        }
    }

    val textMeasurer = rememberTextMeasurer()

    AnimatedAppDialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.fillMaxWidth().heightIn(max = 790.dp).clip(shape).background(CardWhite)
                .border(1.dp, Line, shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔋 附近电量 · 设备拓扑", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable {
                        if (!BatteryShareEngine.isRunning()) BatteryShareEngine.start(ctx)
                        BatteryShareEngine.announceNow()
                        BatteryShareEngine.announceQuery()
                        peers = BatteryShareEngine.onlinePeers()
                        selfBat = BatteryShareEngine.readSelfBattery(ctx)
                        onBanner("已立即刷新电量并发出搜索请求（平时每 5 分钟自动更新一次）")
                    }.padding(horizontal = 10.dp, vertical = 5.dp)
                ) { Text("刷新", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal) }
                Spacer(Modifier.width(8.dp))
                Text("✕", fontFamily = Sans, fontSize = 14.sp, color = InkFaint, modifier = Modifier.clickable(onClick = onClose).padding(4.dp))
            }

            // 开关行
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Paper).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("广播本机电量", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Switch(checked = shareOn, onCheckedChange = { BatteryShareEngine.setBroadcastEnabled(ctx, it); shareOn = it }, colors = SwitchDefaults.colors(checkedThumbColor = Lime, checkedTrackColor = Teal))
                }
                Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Paper).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("蓝牙直读", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Switch(checked = bleOn, onCheckedChange = { want ->
                        if (want) {
                            val perms = mutableListOf(Manifest.permission.BLUETOOTH_CONNECT)
                            if (Build.VERSION.SDK_INT >= 31) {
                                perms.add(Manifest.permission.BLUETOOTH_SCAN)
                                perms.add(Manifest.permission.BLUETOOTH_ADVERTISE)
                            } else perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
                            blePermLauncher.launch(perms.toTypedArray())
                        } else {
                            BatteryShareEngine.setBleEnabled(ctx, false)
                            bleOn = false
                        }
                    }, colors = SwitchDefaults.colors(checkedThumbColor = Lime, checkedTrackColor = Teal))
                }
            }

            // 网状拓扑画布
            val online = peers
            val directList = online.filter { it.hop == 0 }
            val relayList = online.filter { it.hop == 1 }

            Box(Modifier.fillMaxWidth().height(295.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFFF4F8F6)).border(1.dp, Line, RoundedCornerShape(18.dp))) {
                Canvas(
                    Modifier.fillMaxWidth().height(295.dp).pointerInput(directList, relayList) {
                        detectTapGestures { pos ->
                            val g = lastLayout
                            if (g != null) {
                                val hit = g.hitTest(BatteryMeshLayout.Pt(pos.x, pos.y), 22.dp.toPx())
                                selectedKey = if (hit != null && !hit.isSelf) hit.key else null
                            }
                        }
                    }
                ) {
                    val selfName = "本机"
                    val selfPeer = BatteryShareEngine.PeerNode(
                        key = "self", nodeId = "self", nodeHash = 0, name = selfName, model = android.os.Build.MODEL, os = "",
                        type = if (ctx.resources.configuration.smallestScreenWidthDp >= 600) 2 else 1,
                        bat = selfBat.bat, chg = selfBat.chg, ps = selfBat.ps, temp = selfBat.temp,
                        transports = listOf("本机"), lastSeen = System.currentTimeMillis()
                    )
                    val graph = BatteryMeshLayout.build(size.width, size.height, "self", directList, relayList)
                    lastLayout = graph

                    val dashSmall = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    val dashFine = PathEffect.dashPathEffect(floatArrayOf(4f, 7f), 0f)

                    // 1) 连线：先画网状细线，再画中继虚线，再画本机直连实线
                    graph.edges.filter { it.kind == "mesh" }.forEach { e ->
                        val a = graph.slotByKey(e.fromKey)?.center ?: return@forEach
                        val b = graph.slotByKey(e.toKey)?.center ?: return@forEach
                        drawLine(Color(0xFF94C6BA), Offset(a.x, a.y), Offset(b.x, b.y), strokeWidth = 1.3.dp.toPx(), pathEffect = dashFine)
                    }
                    graph.edges.filter { it.kind == "relay" }.forEach { e ->
                        val a = graph.slotByKey(e.fromKey)?.center ?: return@forEach
                        val b = graph.slotByKey(e.toKey)?.center ?: return@forEach
                        drawLine(Color(0xFF7A6FF0).copy(alpha = 0.6f), Offset(a.x, a.y), Offset(b.x, b.y), strokeWidth = 1.8.dp.toPx(), pathEffect = dashSmall)
                    }
                    graph.edges.filter { it.kind == "self" }.forEach { e ->
                        val a = graph.slotByKey(e.fromKey)?.center ?: return@forEach
                        val b = graph.slotByKey(e.toKey)?.center ?: return@forEach
                        drawLine(Color(0xFF2F8F83).copy(alpha = 0.42f), Offset(a.x, a.y), Offset(b.x, b.y), strokeWidth = 2.2.dp.toPx())
                    }

                    // 2) 绘制节点（先画非选中再画选中置顶）
                    val ordered = graph.slots.sortedBy { it.key == selectedKey }
                    for (slot in ordered) {
                        val isSel = slot.key == selectedKey
                        val fill: Color
                        val ringColor: Color
                        val labelPct: String
                        val subLabel: String
                        val titleText: String
                        val chg: Boolean
                        if (slot.isSelf) {
                            drawCircle(Color(0xFF238576), radius = slot.radius, center = Offset(slot.center.x, slot.center.y))
                            ringColor = if (selfBat.chg) Color(0xFFF4C542) else Color.White
                            labelPct = "${selfBat.bat}%"
                            subLabel = "本机" + (if (selfBat.chg) " · 充电中" else "")
                            titleText = labelPct
                            chg = selfBat.chg
                        } else {
                            val node = online.firstOrNull { it.key == slot.key }
                            val b = node?.bat ?: 0
                            val baseColor = when {
                                b > 50 -> Color(0xFF3B9C8F)
                                b >= 20 -> Color(0xFFE8A03A)
                                else -> Color(0xFFE15B4C)
                            }
                            fill = if (node?.hop == 1) baseColor.copy(alpha = 0.86f) else baseColor
                            drawCircle(fill, radius = slot.radius, center = Offset(slot.center.x, slot.center.y))
                            ringColor = if (node?.chg == true) Color(0xFFF4C542) else if (isSel) Color(0xFF163A35) else Color.White
                            labelPct = "${b}%"
                            subLabel = (node?.name ?: "设备").take(9) + (if (node?.chg == true) "⚡" else "")
                            titleText = labelPct
                            chg = node?.chg == true
                        }
                        drawCircle(ringColor, radius = slot.radius, center = Offset(slot.center.x, slot.center.y), style = Stroke(if (chg || isSel) 3.5.dp.toPx() else 2.dp.toPx()))

                        // 中心电量百分比文字
                        val pctStyle = TextStyle(color = Color.White, fontSize = if (slot.isSelf) 14.sp else (if (slot.hop == 1) 9.sp else 10.5.sp), fontWeight = FontWeight.Bold)
                        val measured = textMeasurer.measure(titleText, pctStyle)
                        drawText(measured, color = Color.White, topLeft = Offset(slot.center.x - measured.size.width / 2f, slot.center.y - measured.size.height / 2f))

                        // 下方名称标签（带半透明白底避免压线难读）
                        val labelStyle = TextStyle(color = Color(0xFF1B2A24), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        val lt = textMeasurer.measure(subLabel.take(8), labelStyle)
                        val lx = (slot.center.x - lt.size.width / 2f).coerceIn(4f, size.width - lt.size.width - 4f)
                        val ly = if (slot.hop == 1) {
                            (slot.center.y - slot.radius - lt.size.height - 4.dp.toPx()).coerceAtLeast(40.dp.toPx())
                        } else {
                            (slot.center.y + slot.radius + 2.dp.toPx()).coerceAtMost(size.height - lt.size.height - 2.dp.toPx())
                        }
                        drawRoundRect(Color(0xF2FFFFFF), topLeft = Offset(lx - 4.dp.toPx(), ly - 1.dp.toPx()), size = Size(lt.size.width + 8.dp.toPx(), lt.size.height + 2.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
                        drawText(lt, color = Color(0xFF1B2A24), topLeft = Offset(lx, ly))
                    }

                    // 图内左上角在线计数角标
                    val badge = textMeasurer.measure("在线 ${online.size} 台 · 本机 ${selfBat.bat}%", TextStyle(color = Color(0xFF1B2A24), fontSize = 10.sp, fontWeight = FontWeight.Bold))
                    drawRoundRect(Color(0xE8FFFFFF), topLeft = Offset(10.dp.toPx(), 10.dp.toPx()), size = Size(badge.size.width + 16.dp.toPx(), badge.size.height + 8.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()))
                    drawText(badge, color = Color(0xFF1B2A24), topLeft = Offset(18.dp.toPx(), 14.dp.toPx()))
                }

                if (online.isEmpty()) {
                    Column(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xEEFFFFFF)).padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("暂未搜到附近设备（同 Wi-Fi / 热点下的设备每 5 分钟自动同步，也可点右上角「刷新」立即查）", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = InkSoft)
                    }
                }
            }

            // 图例
            Text(
                "实线=本机直连 · 细虚线=网状互联 · 紫虚线=中继转发 · 金圈=充电中 · 圆环色=电量高低 · 点圆点看详情",
                fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft
            )

            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                // 本机信息条
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(10.dp)) {
                    Text("本机：${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · ${selfBat.bat}%" + (if (selfBat.chg) "（充电中）" else "") + (if (selfBat.ps) " · 省电模式" else ""), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("ID ${BatteryShareEngine.nodeId(ctx)} · UDP 9876（BatteryLink 兼容）+ UDP 19876" + (if (bleOn) " + BLE 0xFFFF 广播" else "") + " · 类型 " + BatteryLinkProtocol.deviceTypeLabel(if (ctx.resources.configuration.smallestScreenWidthDp >= 600) 2 else 1), fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                }

                // 选中详情卡
                val selNode = online.firstOrNull { it.key == selectedKey }
                if (selNode != null) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AmberSoft).padding(11.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("选中设备：${selNode.name} · ${selNode.bat}%" + (if (selNode.chg) "（充电中）" else ""), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text("型号/系统：${selNode.model.ifBlank { "未知" }} ${selNode.os}".trim() + " · 设备类型：${BatteryLinkProtocol.deviceTypeLabel(selNode.type)}", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                        Text("连接方式：${selNode.transports.joinToString(" + ")}" + (if (selNode.hop == 1) " · 中继自「${selNode.parentName}」" else " · 直连") + " · 来源 ${selNode.sourceApp}", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                        Text("数据新鲜度：${(selNode.lastSeen.let { (System.currentTimeMillis() - it) / 1000 }).coerceAtLeast(0)} 秒前更新" + (if (selNode.temp > -50f) " · 电池温度 ${selNode.temp}℃" else "") + (if (selNode.ps) " · 省电模式开启" else ""), fontFamily = Sans, fontSize = 10.sp, color = Teal)
                    }
                }

                if (online.isNotEmpty()) {
                    Text("设备明细（${online.size}）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                    online.forEach { p ->
                        val bg = when {
                            p.bat > 50 -> TealSoft
                            p.bat >= 20 -> AmberSoft
                            else -> Color(0xFFFFE5E0)
                        }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg)
                                .clickable { selectedKey = if (selectedKey == p.key) null else p.key }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.width(40.dp).clip(RoundedCornerShape(9.dp)).background(CardWhite).padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                                Text(if (p.chg) "⚡${p.bat}%" else "${p.bat}%", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (p.bat < 20) Coral else Teal)
                            }
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.name + (if (p.hop == 1) "（经 ${p.parentName} 接入）" else ""), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                                Text("${p.model.ifBlank { BatteryLinkProtocol.deviceTypeLabel(p.type) }} · ${p.transports.joinToString("+")}", fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1)
                            }
                            Text("⚡", fontSize = 11.sp)
                            Spacer(Modifier.width(4.dp))
                            Text(p.sourceApp, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                        }
                    }
                }

                Text(
                    "兼容说明：已对齐 BatteryLink 开源协议 v2（UDP 9876 `BLNK` 心跳与 query 应答、中继 peers 转发、BLE 厂商 ID 0xFFFF 10 字节广播直读、按 CRC32 合并同一台设备的蓝牙与 Wi-Fi 卡片）。装有 BatteryLink 的安卓设备打开后会互相出现在拓扑图里；电脑/笔记本可在浏览器打开 http://手机IP:8765/tools 自动通过电池接口上报电量。手环等无法安装软件的穿戴设备需由其配对手机中继上报。",
                    fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 14.sp, color = InkSoft
                )
            }
        }
    }
}
