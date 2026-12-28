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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.ai.AgnesPolisher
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
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import kotlinx.coroutines.launch

/** Agnes AI 免费模型 Key 配置与连通测试弹窗（官方免费层 agnes-3.0-flash / agnes-2.5-flash）。 */
@Composable
fun AgnesKeyDialog(onDismiss: () -> Unit, onSaved: (AgnesPolisher.Config) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val initial = remember { AgnesPolisher.config(ctx) }
    var key by remember { mutableStateOf(initial.key) }
    var model by remember { mutableStateOf(initial.model) }
    var base by remember { mutableStateOf(initial.baseUrl) }
    var auto by remember { mutableStateOf(initial.autoPolish) }
    var showKey by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun persist() {
        AgnesPolisher.saveConfig(ctx, key, model, base, auto)
        val saved = AgnesPolisher.config(ctx)
        onSaved(saved)
        return
    }

    AnimatedAppDialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 660.dp).clip(RoundedCornerShape(28.dp)).background(CardWhite)
                .border(1.dp, Line, RoundedCornerShape(28.dp)).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("✨ Agnes AI 免费标题润色", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("本地拆完后，用免费模型把标题改成简短名词（可关闭）", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                }
                CircleIconButton(Icons.Rounded.Close, "关闭", onDismiss, size = 34.dp)
            }

            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(11.dp)) {
                Text("官方定位免费的核心文本模型：agnes-3.0-flash（512K 上下文）、agnes-2.5-flash。免费层有平台 RPM / 试用额度限制，超限会自动回退本地名词精简，不影响使用。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
            }

            Text("① 去领免费 Key（国内站可直连）", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Teal)
            Box(
                Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp)).background(InkSolid).clickable {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AgnesPolisher.KEY_CONSOLE_CN))) }
                }, contentAlignment = Alignment.Center
            ) { Text("打开 Agnes 平台控制台（登录后点 API Key 新建）↗", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
            Text("复制 sk- 开头的完整 Key 粘贴到下面。Key 只保存在你手机本机私有存储里，不写日志、不进备份文件；按官方安全规则 App 内不预置公共私钥。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)

            OutlinedTextField(
                value = key, onValueChange = { key = it.trim().take(120) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("粘贴 sk-...（留空则只用本地标题精简）", fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = Ink),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Paper, unfocusedContainerColor = Paper, focusedTextColor = Ink, unfocusedTextColor = Ink)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("显示明文", fontFamily = Sans, fontSize = 11.sp, color = InkSoft, modifier = Modifier.clickable { showKey = !showKey }.padding(6.dp))
                Spacer(Modifier.weight(1f))
                Text(if (auto) "拆解后自动润色：开" else "拆解后自动润色：关", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable { auto = !auto }.padding(6.dp))
            }

            Text("② 选免费模型与线路", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(AgnesPolisher.DEFAULT_MODEL, AgnesPolisher.ALT_MODEL).forEach { m ->
                    val on = model == m
                    Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(11.dp)).background(if (on) InkSolid else PaperDeep).clickable { model = m }, contentAlignment = Alignment.Center) {
                        Text(m, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(AgnesPolisher.CN_BASE to "国内网关（推荐）", AgnesPolisher.INTL_BASE to "国际网关").forEach { (b, label) ->
                    val on = base == b
                    Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(11.dp)).background(if (on) TealSoft else PaperDeep).clickable { base = b }, contentAlignment = Alignment.Center) {
                        Text(label, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Teal else InkSoft)
                    }
                }
            }

            if (status.isNotBlank()) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AmberSoft).padding(10.dp)) {
                    Text(status, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable(enabled = !busy) {
                        busy = true; status = "正在用「测试会议」标题做真实请求…"
                        scope.launch {
                            AgnesPolisher.polishTitles(listOf("测试会议"), key, base, model).onSuccess {
                                status = if (it.isNotEmpty()) "连接成功 ✓ 免费模型可用（测试标题已返回润色结果）" else "接口通了但返回解析为空，可保存后实际拆解试试"
                            }.onFailure { e -> status = e.message ?: "连接失败，请检查网络" }
                            busy = false
                        }
                    }, contentAlignment = Alignment.Center
                ) { Text(if (busy) "测试中…" else "测试连通", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink) }
                Box(
                    Modifier.weight(1.2f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable {
                        AgnesPolisher.saveConfig(ctx, key, model, base, auto)
                        onSaved(AgnesPolisher.config(ctx))
                        onDismiss()
                    }, contentAlignment = Alignment.Center
                ) { Text("保存", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime) }
            }
            Text("清除 Key 即可停用在线润色（本地名词精简一直免费离线可用）。", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
        }
    }
}
