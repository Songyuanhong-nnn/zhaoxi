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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.clue.ExpenseClueParser
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.Text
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
import java.time.LocalDate

/**
 * 微信 / 支付宝 消费线索确认弹窗（朝夕自家真实弹窗样式，与行程确认一致的用户确认后才入账本机制）。
 * 只有用户点「确认记入记账」才写入账本；金额、商户、分类均可编辑；「忽略」不写入任何记录。
 */
@Composable
fun ExpenseConfirmDialog(
    draft: ExpenseClueParser.ExpenseDraft,
    sourceLabel: String = draft.sourceLabel,
    isSimulation: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, merchant: String, category: String, dateIso: String, direction: String, monthlyRemind: Boolean, monthlyDay: Int) -> Unit
) {
    val isIncome = draft.direction == "income"
    var amountText by remember(draft) { mutableStateOf(if (draft.amount % 1.0 == 0.0) "%.0f".format(draft.amount) else "%.2f".format(draft.amount)) }
    var merchant by remember(draft) { mutableStateOf(draft.merchant) }
    var cat by remember(draft) { mutableStateOf(if (draft.category in ExpenseClueParser.CATEGORIES) draft.category else "其他") }
    var monthlyRemindOn by remember(draft) { mutableStateOf(draft.isMonthlyPattern) }
    val monthlyDayVal = draft.monthlyDay ?: LocalDate.now().dayOfMonth
    val nextPayDate = remember(monthlyDayVal) { com.zhaoxi.app.clue.BankNoticeParser.nextMonthlyDate(LocalDate.now(), monthlyDayVal).toString() }
    var err by remember { mutableStateOf("") }

    AnimatedAppDialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Paper)
                .border(1.dp, Line, RoundedCornerShape(26.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (isIncome) "🏦 银行打款入账确认" else if (draft.bankName.isNotBlank()) "💳 银行支出扣款确认" else "💰 消费线索确认", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(if (isSimulation) "$sourceLabel · 朝夕自家模拟弹窗（虚构脱敏数据）" else "来自$sourceLabel 通知 · 确认后才记入记账", fontFamily = Sans, fontSize = 11.sp, color = Teal)
                }
                Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable(onClick = onDismiss).padding(8.dp))
            }

            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(9); err = "" },
                        label = { Text(if (isIncome) "打款/收入金额 (¥)" else "消费金额 (¥)", fontSize = 11.sp, color = InkSoft) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite, focusedTextColor = Ink, unfocusedTextColor = Ink)
                    )
                    OutlinedTextField(
                        value = merchant,
                        onValueChange = { merchant = it.take(24); err = "" },
                        label = { Text(if (isIncome) "付款方 / 打款来源" else "商户 / 收款方", fontSize = 11.sp, color = InkSoft) },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite, focusedTextColor = Ink, unfocusedTextColor = Ink)
                    )
                }

                if (isIncome) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TealSoft).padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("计入「收入账本」分类，不会算进你的月支出总额；金额与备注只保存在本机。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = Ink)
                        if (draft.isWeekendPayout) {
                            Text("🗓 已识别为周末/休息日打款：银行周末发薪或到账提醒照常为你抓取，不会因非工作日漏记。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                        }
                    }
                    if (draft.monthlyDay != null) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (monthlyRemindOn) TealSoft else PaperDeep).clickable { monthlyRemindOn = !monthlyRemindOn }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(if (monthlyRemindOn) Teal else CardWhite).border(1.dp, Teal, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                                if (monthlyRemindOn) Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(androidx.compose.ui.graphics.Color.White))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(if (draft.isMonthlyPattern) "按月规律打款：每月 ${monthlyDayVal} 日提醒我核对（下次 $nextPayDate）" else "添加每月 ${monthlyDayVal} 日打款核对提醒（下次 $nextPayDate）", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        }
                    }
                } else {
                Text("记账分类", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    ExpenseClueParser.CATEGORIES.forEach { c ->
                        val on = cat == c
                        Box(
                            Modifier.weight(1f).heightIn(min = 38.dp).clip(RoundedCornerShape(10.dp)).background(if (on) InkSolid else PaperDeep)
                                .clickable { cat = c }.padding(horizontal = 4.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(c, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink) }
                    }
                }
                }

                Text(
                    if (isIncome) "入账日期：${LocalDate.now()} · 将在「日历 → 记账」记为「收入 · ${merchant.take(12)}」，支出合计保持不变。"
                    else "入账日期：${LocalDate.now()} · 将在「日历 → 记账」中显示为「${cat} · ${merchant.take(12)}」。",
                    fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TealSoft).padding(10.dp)
                )
                if (err.isNotBlank()) Text(err, fontFamily = Sans, fontSize = 11.sp, color = Coral)

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep)
                            .clickable(onClick = onDismiss).padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("忽略（不入账）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                    Box(
                        Modifier.weight(1.4f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid)
                            .clickable {
                                val a = amountText.toDoubleOrNull()
                                if (a == null || a <= 0.0 || !a.isFinite()) { err = "请输入正确的消费金额"; return@clickable }
                                onConfirm(Math.round(a * 100) / 100.0, merchant.trim().ifBlank { if (isIncome) "银行打款" else "$sourceLabel 消费" }, if (isIncome) "收入" else cat, LocalDate.now().toString(), if (isIncome) "income" else "expense", isIncome && monthlyRemindOn && draft.monthlyDay != null, monthlyDayVal)
                            }.padding(horizontal = 8.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(if (isIncome) "确认记入收入账本" else "确认记入记账", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
                }
            }
        }
    }
}
