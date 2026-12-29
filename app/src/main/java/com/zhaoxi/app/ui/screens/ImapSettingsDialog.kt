package com.zhaoxi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.clue.MailImapReader
import com.zhaoxi.app.ui.components.AnimatedAppDialog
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 邮件 IMAP 正文读取配置弹窗（本机直连邮箱拉取原件正文；授权码只存本机私有目录，绝不上云）。
 */
@Composable
fun ImapSettingsDialog(onClose: () -> Unit, onSaved: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val init = remember { MailImapReader.loadConfig(ctx) }

    var host by remember { mutableStateOf(init?.host ?: "imap.qq.com") }
    var port by remember { mutableStateOf((init?.port ?: 993).toString()) }
    var user by remember { mutableStateOf(init?.user ?: "") }
    var code by remember { mutableStateOf(init?.authCode ?: "") }
    var enabled by remember { mutableStateOf(init?.enabled ?: true) }
    var showCode by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var okFlag by remember { mutableStateOf(false) }

    fun cfgOrNull(): MailImapReader.ImapConfig? {
        val p = port.toIntOrNull() ?: 993
        if (host.isBlank() || user.isBlank() || code.isBlank()) {
            msg = "请填完整：IMAP 服务器地址、邮箱地址和 IMAP 授权码（不是邮箱登录密码）"
            okFlag = false
            return null
        }
        return MailImapReader.ImapConfig(host.trim(), p, user.trim(), code, enabled)
    }

    AnimatedAppDialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            Modifier.fillMaxWidth().heightIn(max = 700.dp).clip(shape).background(CardWhite)
                .border(1.dp, Line, shape).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("📩 读取邮件原件正文（IMAP）", fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Text("关闭", fontFamily = Sans, fontSize = 12.sp, color = Teal, modifier = Modifier.clickable(onClick = onClose).padding(4.dp))
            }
            Text(
                "为什么需要它：很多邮箱 App 推送的通知只显示一行摘要，像「出来玩」这种标题或折叠正文里看不到具体时间和地点。开启后，朝夕会在本机直连你的邮箱，只读拉取最近 3 天内匹配的那封信正文来拆解行程。",
                fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkSoft
            )
            Text("🔒 隐私：邮箱授权码只保存在本机应用私有目录，绝不上传云端；不会改动你的已读标记。不配置也不影响通知摘要和粘贴文本拆解。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = Teal)

            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MailImapReader.PRESET_HOSTS.forEach { (label, h, p) ->
                        val shortName = label.substringBefore('（')
                        val on = host == h
                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (on) InkSolid else PaperDeep)
                            .clickable { host = h; port = p.toString() }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(shortName, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) Lime else Ink)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host, onValueChange = { host = it.take(60).trim() },
                        label = { Text("IMAP 服务器", fontSize = 11.sp) }, singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = port, onValueChange = { port = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("端口", fontSize = 11.sp) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = user, onValueChange = { user = it.take(80) },
                    label = { Text("完整邮箱地址（如 xxx@qq.com）", fontSize = 11.sp) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = code, onValueChange = { code = it.trim().take(64) },
                    label = { Text("IMAP 授权码 / 应用专用密码", fontSize = 11.sp) }, singleLine = true,
                    visualTransformation = if (showCode) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Text(if (showCode) "隐藏" else "显示", fontSize = 11.sp, color = Teal, modifier = Modifier.clickable { showCode = !showCode }.padding(8.dp))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("收到新邮件线索时自动读取正文补全", fontFamily = Sans, fontSize = 12.sp, color = Ink, modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it }, colors = SwitchDefaults.colors(checkedThumbColor = Lime, checkedTrackColor = Teal))
                }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TealSoft).padding(10.dp)) {
                    Text(
                        "如何获取授权码（不是 QQ/邮箱密码）：\n• QQ邮箱：电脑网页 mail.qq.com → 设置 → 账号 → 找到「POP3/IMAP/SMTP服务」→ 开启 IMAP/SMTP → 按提示发短信获取 16 位授权码；\n• 163邮箱：网页设置 → POP3/SMTP/IMAP → 开启 IMAP → 新增授权密码；\n• Gmail：需开启两步验证后创建「应用专用密码」。",
                        fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = Ink
                    )
                }
                if (msg.isNotBlank()) {
                    Text(msg, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = if (okFlag) Teal else InkSoft)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(12.dp)).background(PaperDeep).clickable(enabled = !busy) {
                        val c = cfgOrNull() ?: return@clickable
                        MailImapReader.saveConfig(ctx, c)
                        onSaved?.invoke()
                        onClose()
                    }, contentAlignment = Alignment.Center
                ) { Text("保存", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink) }

                Box(
                    Modifier.weight(1.4f).height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (busy) PaperDeep else InkSolid).clickable(enabled = !busy) {
                        val c = cfgOrNull() ?: return@clickable
                        busy = true; msg = "正在本机直连邮箱测试登录…"; okFlag = false
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { MailImapReader.testConnection(c) }
                            r.onSuccess { titles ->
                                MailImapReader.saveConfig(ctx, c)
                                okFlag = true
                                msg = "✅ 连接成功！已读取到最近邮件标题（示例：${titles.firstOrNull()?.take(18) ?: "无"}）。配置已保存到本机。"
                                onSaved?.invoke()
                            }.onFailure {
                                okFlag = false
                                val m = it.message.orEmpty()
                                msg = "连接失败：" + (if (m.contains("AUTH", true) || m.contains("Login", true) || m.contains("535", true)) "授权码错误或该邮箱未开启 IMAP 服务（请确认填的是授权码而不是登录密码）" else m.take(70))
                            }
                            busy = false
                        }
                    }, contentAlignment = Alignment.Center
                ) { Text(if (busy) "测试中…" else "测试连接并保存", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (busy) InkSoft else Lime) }
            }
        }
    }
}
