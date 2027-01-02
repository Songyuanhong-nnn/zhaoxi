package com.zhaoxi.app.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.zhaoxi.app.ai.AiQuotaClient
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Display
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
import kotlinx.coroutines.launch

/**
 * AI 免费额度与加油包中心：
 *  - 智能拆解 AI 版：每用户每天免费 2 次（北京时间 0 点重置），额外次数可邀请码兑换或购买加油包。
 *  - OCR AI 复核与课表 AI 整理共用：每用户每月免费 4 次（每月 1 号重置），自动复核限低置信，用户主动点 AI 整理可直接用，激活码/加油包余额共用。
 *  - 本地 NLP 拆解和本地离线 OCR 永远免费不限次。
 */
@Composable
fun AiQuotaCenterDialog(
    onDismiss: () -> Unit,
    onOpenCloudLogin: () -> Unit = {},
    onOpenByokKey: () -> Unit = {},
    onQuotaChanged: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var quota by remember { mutableStateOf<AiQuotaClient.AiQuota?>(null) }
    var orders by remember { mutableStateOf<List<AiQuotaClient.AiOrderInfo>>(emptyList()) }
    var codeInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var msgOk by remember { mutableStateOf(true) }

    fun refresh() {
        scope.launch {
            quota = AiQuotaClient.status(ctx)
            if (quota?.loggedIn == true) orders = AiQuotaClient.myOrders(ctx)
        }
    }

    LaunchedEffect(Unit) {
        refresh()
        // 用户在上方浮出的登录页完成登录后，本弹窗保持打开并自动识别新登录态
        while (true) {
            kotlinx.coroutines.delay(1500L)
            val has = com.zhaoxi.app.sync.CloudAuth.hasSession(ctx)
            if (has != (quota?.loggedIn ?: false)) refresh()
        }
    }

    fun copyText(label: String, value: String) {
        runCatching {
            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText(label, value))
        }
        Toast.makeText(ctx, "已复制$label", Toast.LENGTH_SHORT).show()
    }

    AnimatedAppDialog(onDismissRequest = { if (!busy) onDismiss() }) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.fillMaxWidth().heightIn(max = 720.dp).clip(shape).background(CardWhite)
                .border(1.dp, Line, shape).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("AI 免费额度与加油包", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("登录后按云端账号计次，重装 App 也不会重置免费额度", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
                Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal,
                    modifier = Modifier.clickable { onDismiss() }.padding(6.dp))
            }

            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                val q = quota
                // 1. 今日智能拆解额度
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(TealSoft.copy(alpha = 0.5f))
                        .border(1.dp, Teal.copy(alpha = 0.25f), RoundedCornerShape(18.dp)).padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("✨ AI 智能拆解 · 今日", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                        Text(
                            if (q == null) "加载中…" else if (!q.loggedIn) "未登录" else "免费剩 ${q.parseFreeLeft}/${q.parseLimit} 次",
                            fontFamily = Display, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong
                        )
                    }
                    if (q != null && q.loggedIn) {
                        Text("隐私保护：云端仅使用虚拟 ID " + com.zhaoxi.app.sync.VirtualIdStore.vuid(ctx) + "（不展示完整邮箱）", fontFamily = Sans, fontSize = 10.sp, color = com.zhaoxi.app.ui.theme.TealStrong, fontWeight = FontWeight.Bold)
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                            Box(Modifier.fillMaxWidth((q.parseFreeLeft.toFloat() / q.parseLimit.coerceAtLeast(1)).coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(50)).background(Teal))
                        }
                        Text("额外加油余额：${q.parseExtraLeft} 次（邀请码兑换 / 购买获得）", fontFamily = Sans, fontSize = 11.sp, color = Ink, fontWeight = FontWeight.Bold)
                    }
                    Text("说明：本地规则拆解永远免费不限次，不扣这里次数；只有点「AI 拆解」调云端模型才扣。每天 UTC+8 零点重置。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft)
                }

                // 2. 本月 OCR AI 复核额度
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(AmberSoft.copy(alpha = 0.55f))
                        .border(1.dp, Amber.copy(alpha = 0.3f), RoundedCornerShape(18.dp)).padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("📷 低置信 OCR AI 复核 · 本月", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                        Text(
                            if (q == null) "加载中…" else if (!q.loggedIn) "未登录" else "免费剩 ${q.ocrFreeLeft}/${q.ocrLimit} 次",
                            fontFamily = Display, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.AmberStrong
                        )
                    }
                    if (q != null && q.loggedIn) {
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                            Box(Modifier.fillMaxWidth((q.ocrFreeLeft.toFloat() / q.ocrLimit.coerceAtLeast(1)).coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(50)).background(Amber))
                        }
                        Text("额外复核余额：${q.ocrExtraLeft} 次 · 已用 ${q.ocrUsed}/${q.ocrLimit}", fontFamily = Sans, fontSize = 11.sp, color = Ink, fontWeight = FontWeight.Bold)
                    }
                    Text("只有本地拍照 OCR 置信度低于 85% 时才会触发 AI 复核（≥85% 直接用本地结果，不浪费次数）；只发送遮掉姓名/学号后的文字，不上传照片原图。每月 1 号重置。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft)
                }

                if (q != null && !q.loggedIn) {
                    Box(
                        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid)
                            .clickable { onOpenCloudLogin() },
                        contentAlignment = Alignment.Center
                    ) { Text("登录朝夕账号，领每日 2 次 + 每月 4 次免费额度 ›", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Lime) }
                } else {
                    Text(
                        if (q?.providerReady == true) "🟢 云端 AI 已就绪（登录后每日免费 2 次拆解 · 每月免费 4 次 OCR 复核与课表整理共用）" else "🟡 云端 AI 暂时未连接（本地免费拆解与离线 OCR 不受影响），可点下方「刷新额度」重试",
                        fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft
                    )
                }

                // 邀请码 / 卡密兑换
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper)
                        .border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🎁 邀请码 / 卡密兑换次数", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("作者发放的邀请码或购买后给的卡密都填这里；同一码同账号只能领一次。", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it.uppercase().take(40) },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("输入如 ZXAI-XXXXXXXX", fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite)
                        )
                        Box(
                            Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (busy || codeInput.isBlank()) PaperDeep else InkSolid)
                                .clickable(enabled = !busy && codeInput.isNotBlank()) {
                                    if (!com.zhaoxi.app.sync.CloudAuth.hasSession(ctx)) { msg = "请先登录朝夕账号再兑换"; msgOk = false; onOpenCloudLogin(); return@clickable }
                                    busy = true
                                    scope.launch {
                                        val (ok, m) = AiQuotaClient.redeem(ctx, codeInput.trim())
                                        msg = m; msgOk = ok
                                        if (ok) { codeInput = ""; refresh(); onQuotaChanged() }
                                        busy = false
                                    }
                                }.padding(horizontal = 15.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("兑换", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (busy || codeInput.isBlank()) InkFaint else Lime) }
                    }
                }

                // 购买加油包
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper)
                        .border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🛒 商业路径模拟体验（非真实商品）", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("仅用于体验套餐展示与下单流程：模拟单号固定以 DEMO- 开头，不产生真实订单、不扣费、不写入云端订单表，也不会发放或扣减真实次数。每日免费 AI 额度照常使用。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.5.sp, color = InkSoft)
                    AiQuotaClient.DEFAULT_PACKAGES.forEach { pkg ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardWhite)
                                .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(14.dp)).padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(pkg.title, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text(pkg.hint, fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                            }
                            Spacer(Modifier.width(6.dp))
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable(enabled = !busy) {
                                    if (!com.zhaoxi.app.sync.CloudAuth.hasSession(ctx)) { msg = "请先登录朝夕账号体验模拟下单流程（不扣费、非真实订单）"; msgOk = false; onOpenCloudLogin(); return@clickable }
                                    busy = true
                                    scope.launch {
                                        val (ord, m) = AiQuotaClient.createOrder(ctx, pkg.id)
                                        msg = m; msgOk = ord != null
                                        if (ord != null) { orders = listOf(ord) + orders.filter { it.orderNo != ord.orderNo }.take(5) }
                                        busy = false
                                    }
                                }.padding(horizontal = 11.dp, vertical = 7.dp)
                            ) {
                                Text("模拟体验 · 标价 " + pkg.priceYuan, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Lime)
                            }
                        }
                    }

                    if (orders.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text("本次模拟体验记录（非真实订单，刷新后不保留）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                        orders.take(6).forEach { ord ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardWhite)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(ord.title + " · " + ord.priceYuan, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    Text("${ord.orderNo} · ${ord.timeLabel.ifBlank { "本次模拟" }}（模拟单号）", fontFamily = Sans, fontSize = 9.5.sp, color = Teal)
                                }
                                Box(Modifier.clip(RoundedCornerShape(50)).background(if (ord.status == "paid") TealSoft else AmberSoft).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                    Text(ord.statusLabel, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = if (ord.status == "paid") Teal else Ink)
                                }
                            }
                        }
                    }
                }

                if (msg.isNotBlank()) {
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (msgOk) TealSoft else CoralSoft)
                            .padding(horizontal = 11.dp, vertical = 9.dp)
                    ) { Text(msg, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink) }
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("高级：填我自己的 Agnes Key 直连 ›", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft,
                        modifier = Modifier.clickable { onDismiss(); onOpenByokKey() }.padding(vertical = 4.dp))
                    Spacer(Modifier.weight(1f))
                    Text("刷新额度", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal,
                        modifier = Modifier.clickable { refresh() }.padding(6.dp))
                }
            }
        }
    }
}
