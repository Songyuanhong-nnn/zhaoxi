package com.zhaoxi.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.ScheduleOrdering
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

const val AI_ASSISTANT_EXPORT_PROMPT =
    "请根据你记忆里我的课程、待办、会议、截止时间和重要纪念日，逐行整理成下面的格式输出，不要寒暄和解释，方便我直接导入日程：\n日期（如明天或12月30日） 时间（如15:00或全天） 事项名称（如有地点写在末尾）\n示例：明天 15:00 实验室组会 知行楼302；后天 全天 交课程论文截止"

/**
 * v2.14：手机 AI 助手记忆桥接。
 * 如实说明安卓边界：第三方 App 无法直接读取小爱/小艺等系统助手的私有记忆数据库；
 * 提供「专用提示词 + 系统分享 / 选中文字处理 / 剪贴板一键导入 / MCP」四条真实可用通道。
 */
@Composable
fun AiAssistantBridgeDialog(onClose: () -> Unit, onImportText: (String) -> Unit) {
    val ctx = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    var clipHint by remember { mutableStateOf("") }

    fun readClip(): String {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val item = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        return item?.coerceToText(ctx)?.toString()?.trim().orEmpty()
    }

    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 640.dp).clip(RoundedCornerShape(28.dp)).background(CardWhite)
                .border(1.dp, Line, RoundedCornerShape(28.dp)).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🤖 连接手机 AI 助手记忆", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                CircleIconButton(Icons.Rounded.Close, "关闭", onClose, size = 34.dp)
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(11.dp)) {
                Text(
                    "实话实说：安卓系统不允许普通 App 直接打开小爱同学 / 小艺的「私有记忆库」读取数据（防止隐私泄露）。所以我们用下面 3 座桥把它记的事搬进朝夕，都是系统原生支持的方式。",
                    fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = InkSoft
                )
            }

            Text("① 一键复制「记忆导出提示词」→ 发给 AI 助手", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Teal)
            Text("小爱同学、小艺、豆包、DeepSeek 都能用。复制后打开 AI 助手对话框粘贴发送，它会把你让它记过的安排按朝夕能听懂的格式列出来。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("AI 导出提示词", AI_ASSISTANT_EXPORT_PROMPT))
                    copied = true
                }.padding(vertical = 11.dp), contentAlignment = Alignment.Center
            ) {
                Text(if (copied) "✓ 已复制，去 AI 助手粘贴发送吧" else "复制提示词", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (copied) Lime else com.zhaoxi.app.ui.theme.Lime)
            }

            Text("② 把 AI 的回答传回朝夕（三种任选）", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Teal)
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(11.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• 分享：AI 回答下方点「分享」→ 选「朝夕」，自动进拆解台。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
                    Text("• 长按选中：在 AI 回答上长按选中文字 → 点系统菜单「用朝夕处理」。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
                    Text("• 剪贴板：在 AI 回答点「复制」，然后回到这里点下方按钮。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
                }
            }
            val currentClip = remember(clipHint, copied) { readClip() }
            val looksGood = ScheduleOrdering.looksLikeScheduleText(currentClip)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).background(if (looksGood) Teal else PaperDeep)
                    .clickable {
                        val t = readClip()
                        when {
                            t.isBlank() -> clipHint = "剪贴板现在是空的，先去 AI 助手复制一段安排文本。"
                            !ScheduleOrdering.looksLikeScheduleText(t) -> clipHint = "剪贴板里的文字不太像日程安排（前 40 字：${t.take(40)}），也可以强行导入让拆解台试试。"
                            else -> { clipHint = ""; onImportText(t); onClose() }
                        }
                    }.padding(horizontal = 12.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (looksGood) "📋 剪贴板里发现日程文本 · 点这里直接导入拆解" else "从剪贴板导入 AI 安排文本",
                    fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (looksGood) androidx.compose.ui.graphics.Color.White else Ink
                )
            }
            if (clipHint.isNotBlank()) {
                Text(clipHint, fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                if (currentClip.isNotBlank() && !looksGood) {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(AmberSoft).clickable { onImportText(currentClip); onClose() }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                        Text("仍要试着拆解这段文字 →", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
            }

            Text("③ 支持 MCP 的 AI 助手（自动双向同步）", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Teal)
            Text("如果手机 AI 助手支持配置 MCP 服务（如小爱开放平台 / 自定义 Agent），在「我的 → 设置 → MCP 日程同步」填入地址与令牌并开启自动同步，AI 就能直接帮你增删日程。默认公共地址不会自动同步，避免别人的旧任务串到你的日程里。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
            Spacer(Modifier.width(1.dp))
        }
    }
}
