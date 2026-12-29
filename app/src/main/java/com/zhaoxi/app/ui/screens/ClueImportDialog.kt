package com.zhaoxi.app.ui.screens

import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.provider.Telephony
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.zhaoxi.app.clue.ScheduleClue
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 短信 / 通知行程线索导入窗口：
 *  - 必须用户主动授权（短信权限 / 系统通知使用权），全程在本机匹配解析，不上传任何短信或通知内容；
 *  - 只把「像行程」的条目列出来让用户勾选，点「载入所选」才写进日程（默认不自动写入、不与现有未完成任务重复）。
 */
@Composable
fun ClueImportDialog(state: ZhaoxiState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cluePrefs = remember { ctx.getSharedPreferences("zhaoxi_clue_prefs", android.content.Context.MODE_PRIVATE) }

    var candidates by remember { mutableStateOf<List<ScheduleClue.ClueCandidate>>(emptyList()) }
    var checkedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var scanned by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }

    var notifEnabled by remember { mutableStateOf(cluePrefs.getBoolean("notif_clue_enabled", false)) }

    fun isNotifListenerGranted(): Boolean = runCatching {
        val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty()
        flat.contains(ctx.packageName)
    }.getOrDefault(false)

    var notifGranted by remember { mutableStateOf(isNotifListenerGranted()) }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) notifGranted = isNotifListenerGranted()
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    fun runSmsScan() {
        busy = true
        scope.launch {
            val items = withContext(Dispatchers.IO) {
                val list = ArrayList<Pair<String, String>>()
                runCatching {
                    val cutoff = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
                    ctx.contentResolver.query(
                        Telephony.Sms.Inbox.CONTENT_URI,
                        arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                        "${Telephony.Sms.DATE} >= ?",
                        arrayOf(cutoff.toString()),
                        "${Telephony.Sms.DATE} DESC"
                    )?.use { c ->
                        val iBody = c.getColumnIndex(Telephony.Sms.BODY)
                        var n = 0
                        while (c.moveToNext() && n < 300) {
                            if (iBody >= 0) {
                                val body = c.getString(iBody).orEmpty()
                                if (body.isNotBlank()) { list.add("短信" to body); n++ }
                            }
                        }
                    }
                }
                list
            }
            val found = withContext(Dispatchers.Default) {
                ScheduleClue.extractCandidates(items, state.data.tasks)
            }
            candidates = found
            checkedIds = found.map { it.task.id }.toSet()
            scanned = true
            busy = false
            msg = if (found.isEmpty()) "最近 7 天短信里没有发现像行程的安排（验证码/广告/账单已自动过滤）" else "找到 ${found.size} 条像行程的短信，勾选确认后再载入"
        }
    }

    val smsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) runSmsScan() else msg = "未授予短信读取权限，无法扫描短信（不影响其它功能）"
    }

    AnimatedAppDialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.fillMaxWidth().heightIn(max = 720.dp).clip(shape).background(CardWhite)
                .border(1.dp, Line, shape).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("短信 / 通知行程线索", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable(onClick = onClose).padding(6.dp))
            }
            Text("所有识别与筛选都在你手机本机完成，不上传短信或通知内容；只有你点「载入」后才会写进日程。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)

            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 短信扫描
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper)
                        .border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("💬 扫描本机短信（近 7 天）", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("过滤验证码、广告和扣款账单，挑出含时间的会议、车票、航班、预约等消息让你确认。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft)
                    Box(
                        Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (busy) PaperDeep else InkSolid)
                            .clickable(enabled = !busy) {
                                val granted = androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_SMS) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                if (granted) runSmsScan() else smsPermLauncher.launch(Manifest.permission.READ_SMS)
                            },
                        contentAlignment = Alignment.Center
                    ) { Text(if (busy) "正在本机扫描…" else "授权并扫描短信", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (busy) InkFaint else Lime) }

                    candidates.forEach { cand ->
                        val on = cand.task.id in checkedIds
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) TealSoft else CardWhite)
                                .clickable { checkedIds = if (on) checkedIds - cand.task.id else checkedIds + cand.task.id }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (on) "☑" else "☐", fontSize = 16.sp, color = Teal)
                            Spacer(Modifier.padding(4.dp))
                            Column(Modifier.weight(1f)) {
                                Text(cand.task.title, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text("${cand.task.date} ${cand.task.time ?: "全天"} · ${cand.rawSummary.take(30)}", fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1)
                            }
                        }
                    }
                    if (candidates.isNotEmpty()) {
                        Box(
                            Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp)).background(Teal)
                                .clickable {
                                    val toAdd = candidates.filter { it.task.id in checkedIds }.map { it.task }
                                    if (toAdd.isNotEmpty()) {
                                        state.addTasks(toAdd)
                                        candidates = emptyList()
                                        msg = "已把 ${toAdd.size} 条载入日程，今日与日历已同步"
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) { Text("载入所选 ${checkedIds.size} 条到日程", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CardWhite) }
                    }
                }

                // 通知弹窗监听
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper)
                        .border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🔔 通知栏消息线索", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(if (notifEnabled && notifGranted) InkSolid else PaperDeep)
                                .clickable {
                                    if (!isNotifListenerGranted()) {
                                        notifEnabled = true
                                        cluePrefs.edit().putBoolean("notif_clue_enabled", true).apply()
                                        runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                                        msg = "请在系统「通知使用权」页面里找到「朝夕」并打开开关，回来后即可生效"
                                    } else {
                                        notifEnabled = !notifEnabled
                                        cluePrefs.edit().putBoolean("notif_clue_enabled", notifEnabled).apply()
                                        msg = if (notifEnabled) "通知线索监听已开启（本机处理）" else "通知线索监听已关闭"
                                    }
                                }.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                if (!notifGranted) "去授权" else if (notifEnabled) "已开启" else "已关闭",
                                fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                color = if (notifEnabled && notifGranted) Lime else InkSoft
                            )
                        }
                    }
                    Text("支持 QQ邮箱、网易邮箱大师、Gmail、Outlook 等邮件 App，以及 12306、航司、酒店、微信/QQ 通知：只要通知栏弹出且含「日期/时间 + 行程/出票/入住/会议关键词」，App 在前台会立即弹窗向你确认，后台则发通知提醒，确认后才加入日程。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(10.dp)).background(TealSoft).clickable {
                                val demo = "【测试行程】您预订的高铁 G123 已出票成功，2026-12-30 14:30 从淮安东出发，请提前 40 分钟到站检票。"
                                val it = android.content.Intent(com.zhaoxi.app.clue.ZhaoxiNotificationListener.ACTION_CLUE_LIVE).apply {
                                    setPackage(ctx.packageName)
                                    putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_CLUE_TEXT, demo)
                                    putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_CLUE_SOURCE_LABEL, "邮件 · 测试来源")
                                }
                                ctx.sendBroadcast(it)
                                msg = "已发出一条测试线索广播：请关闭本窗口或直接在上方查看「发现行程」确认弹窗"
                            }.padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("发一条测试线索看弹窗", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal) }
                    }
                    Text(
                        if (notifGranted) "通知使用权：已授权" else "通知使用权：未授权（点右上角「去授权」跳系统开关）",
                        fontFamily = Sans, fontSize = 10.sp, color = if (notifGranted) Teal else InkFaint,
                        modifier = Modifier.clickable { notifGranted = isNotifListenerGranted() }.padding(vertical = 2.dp)
                    )
                }

                if (msg.isNotBlank()) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AmberSoft).padding(10.dp)) {
                        Text(msg, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
