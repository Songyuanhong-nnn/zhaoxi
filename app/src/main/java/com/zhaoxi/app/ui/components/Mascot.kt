package com.zhaoxi.app.ui.components

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.zhaoxi.app.world.WorldState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Icon
import com.zhaoxi.app.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import java.time.LocalDate
import java.time.LocalTime
import com.zhaoxi.app.ui.theme.InkSolid

private const val PREF = "zhaoxi_mascot"
private const val KEY_TUTORIAL = "tutorial_v1_done"

/**
 * 首页右下角的电子宠物「小朝」：
 *  - 空闲时轻轻上下浮动、眨眼；
 *  - 第一次进入首页自动走 4 步教程（点「下一步」或点小朝继续）；
 *  - 教程结束后点它展开今日建议卡：按待办、连续签到、时段与专注记录给建议，
 *    可直接跳到「拆解」「专注」或换一条。
 */
@Composable
fun MascotBuddy(
    state: ZhaoxiState,
    onOpenCapture: () -> Unit,
    onOpenFocus: () -> Unit,
    onOpenCalendar: () -> Unit,
    onBanner: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREF, Context.MODE_PRIVATE) }
    var tutorialDone by remember { mutableStateOf(prefs.getBoolean(KEY_TUTORIAL, false)) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    var tipIndex by rememberSaveable { mutableIntStateOf(0) }
    var renameOpen by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }

    val today = LocalDate.now()
    val todayIso = today.toString()
    val pending = state.data.tasks.count { it.date == todayIso && !it.done }
    val checkins = state.data.checkins
    val streak = com.zhaoxi.app.data.TaskStore.streak(checkins, today)
    val checked = todayIso in checkins
    val focusToday = state.data.focus.dayMinutes[todayIso] ?: 0
    val hour = LocalTime.now().hour
    val tips = remember(pending, streak, checked, focusToday, hour) {
        buildList {
            add(
                when {
                    pending > 0 -> AppLang.t("今天还有 $pending 件待完成，先挑最小的一件开头？", "$pending things left today — start with the smallest one?")
                    state.data.tasks.any { it.date == todayIso } -> AppLang.t("今天的安排都完成了，去小镇逛一圈奖励自己。", "Today's list is clear — take a stroll in town as a reward.")
                    else -> AppLang.t("今天还没安排，点下方橙色「拆解」把脑子里的句子倒出来。", "Nothing planned yet — tap the orange Capture button and dump a sentence.")
                }
            )
            add(
                if (focusToday > 0) AppLang.t("今天已专注 $focusToday 分钟，再满 ${(25 - focusToday % 25) % 25} 分钟就多一份订单奖励。", "$focusToday min focused today — ${(25 - focusToday % 25) % 25} more min for another order reward.")
                else AppLang.t("先去木工坊：走到门口进去，在刨床前按「互动」就能开工。", "Try the Carpentry: walk in, press Act at the bench to start.")
            )
            add(
                if (!checked) AppLang.t("今天还没签到，花三秒点亮连续天数吧。", "Not checked in yet — three seconds keeps your streak alive.")
                else AppLang.t("已连续签到 $streak 天，保持住。", "Checked in for $streak day(s) — keep it going.")
            )
            add(
                when {
                    hour < 11 -> AppLang.t("上午头脑最清醒，把最难的作业放前面。", "Mornings are clearest — put the hardest homework first.")
                    hour < 18 -> AppLang.t("下午容易困，专注 25 分钟后站起来走两步。", "Afternoons drag — stand up and stretch after 25 minutes.")
                    else -> AppLang.t("晚上别贪多：今晚只盯一件做完，就比昨天强。", "Don't overbook tonight — finishing one thing beats yesterday.")
                }
            )
            add(AppLang.t("在横屏玩法的左下角拖摇杆、右下角按互动，可以进窑炉、织造坊和星象台。", "In landscape mode drag the left joystick and press Act to enter the Kiln, Weaving Mill and Observatory."))
        }
    }

    val tutorialSteps = listOf(
        AppLang.t("嗨，我是小朝，就住在这个右下角。点我随时看今日建议。", "Hi, I'm Xiaochao, right here in the corner. Tap me for daily tips."),
        AppLang.t("底部中间橙色「拆解」：一句话拆成作业、考试、会议，还会自动排进日历。", "The orange Capture button splits one sentence into homework, exams and meetings — and adds them to the calendar."),
        AppLang.t("底部「专注」：进像素小镇，走到木工坊刨床前开工，赚工分换器物。", "Focus opens the pixel town — walk to the Carpentry bench to start and earn coins for crafts."),
        AppLang.t("今日安排、打卡和记账都在「日历」里；记好了，去试试吧！", "Agenda, check-in and ledger live under Calendar. That's it — go explore!")
    )

    val bob by rememberInfiniteTransition(label = "mascot").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
        label = "bob"
    )
    val blink by rememberInfiniteTransition(label = "blink").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200), RepeatMode.Restart),
        label = "blink"
    )

    fun finishTutorial() {
        prefs.edit().putBoolean(KEY_TUTORIAL, true).apply()
        tutorialDone = true
        step = 0
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
        // ---------- 气泡：教程或建议
        AnimatedVisibility(
            visible = !tutorialDone || panelOpen,
            enter = fadeIn(tween(200)) + scaleIn(tween(260), initialScale = 0.88f) ,
            exit = fadeOut(tween(160)) + scaleOut(tween(180), targetScale = 0.92f)
        ) {
            val shape = RoundedCornerShape(22.dp)
            Column(
                modifier = Modifier
                    .widthIn(max = 262.dp)
                    .shadow(14.dp, shape, clip = false, ambientColor = Ink.copy(alpha = 0.18f), spotColor = Ink.copy(alpha = 0.22f))
                    .clip(shape)
                    .background(CardWhite)
                    .border(1.dp, Line, shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                if (!tutorialDone) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(23.dp).clip(RoundedCornerShape(8.dp)).background(Lime), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = OnLime, modifier = Modifier.size(13.dp))
                        }
                        Spacer(Modifier.width(7.dp))
                        Text(
                            AppLang.t("小朝 · 新手引导 ${step + 1}/4", "Xiaochao · guide ${step + 1}/4"),
                            fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f)
                        )
                        Icon(
                            Icons.Rounded.Close, AppLang.t("跳过教程", "Skip guide"), tint = InkFaint,
                            modifier = Modifier.size(16.dp).clickable { finishTutorial() }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(tutorialSteps[step], fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 19.sp, color = Ink)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                            repeat(4) { i ->
                                Box(
                                    Modifier.size(if (i == step) 7.dp else 5.dp).clip(CircleShape)
                                        .background(if (i == step) Coral else if (i < step) Ink.copy(alpha = 0.45f) else PaperDeep)
                                )
                            }
                        }
                        PressBox(
                            onClick = { if (step >= tutorialSteps.lastIndex) finishTutorial() else step += 1 },
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 13.dp, vertical = 7.dp)
                        ) {
                            Text(
                                if (step >= tutorialSteps.lastIndex) AppLang.t("知道啦", "Got it") else AppLang.t("下一步", "Next"),
                                fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Lime
                            )
                        }
                    }
                } else {
                    val pet = state.world().pet
                    val stage = WorldState.stageOf(pet.exp)
                    val stageZh = listOf("蛋壳期", "幼崽", "小少年", "大孩子", "守护者").getOrElse(stage) { "守护者" }
                    val stageEn = listOf("Hatchling", "Baby", "Kid", "Big kid", "Guardian").getOrElse(stage) { "Guardian" }
                    val curMin = WorldState.STAGE_MIN.getOrElse(stage) { 0 }
                    val nextMin = WorldState.STAGE_MIN.getOrNull(stage + 1)
                    val pct = if (nextMin == null) 1f else ((pet.exp - curMin).toFloat() / (nextMin - curMin).toFloat()).coerceIn(0f, 1f)
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(TealSoft), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = Teal, modifier = Modifier.size(12.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${pet.name} · Lv.${stage + 1}",
                                fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(AppLang.t(stageZh, stageEn), fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                        }
                        Spacer(Modifier.height(7.dp))
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                            Box(Modifier.fillMaxWidth(pct).height(6.dp).clip(RoundedCornerShape(50)).background(Teal))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (nextMin == null) AppLang.t("成长值 ${pet.exp} · 已长到最终阶段", "${pet.exp} growth · fully grown")
                            else AppLang.t("成长值 ${pet.exp} · 再 ${nextMin - pet.exp} 升下一阶段", "${pet.exp} growth · ${nextMin - pet.exp} more to grow"),
                            fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint
                        )
                        Spacer(Modifier.height(8.dp))
                        // v2.5：去掉「形象已认定」文字；从未亲自选过形象的老数据可补选一次
                        if (state.canPickPetOnce()) {
                            Text(
                                AppLang.t("第一次见面：点一个喜欢的形象（只选一次）", "First time here: pick a look you like (one-time only)"),
                                fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf("bun", "cat", "chick", "puppy", "fox").forEach { fid ->
                                    val on = pet.form == fid
                                    PressBox(
                                        onClick = {
                                            if (state.pickPetOnce(fid)) onBanner(AppLang.t("小朝的形象定好啦", "Xiaochao's look is set"))
                                        },
                                        modifier = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(14.dp))
                                            .background(if (on) LimeSoft else PaperDeep)
                                            .border(if (on) 1.5.dp else 0.dp, if (on) Teal else Color.Transparent, RoundedCornerShape(14.dp))
                                    ) {
                                        PetCanvas(form = fid, bob = 0.4f, blink = 0f, modifier = Modifier.fillMaxSize().padding(4.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PetActButton(kind = "feed", desc = AppLang.t("喂食", "Feed"), modifier = Modifier.weight(1f)) {
                                when (state.feedPet()) {
                                    "ok" -> onBanner(AppLang.t("小朝吃得津津有味 · 成长 +20", "Xiaochao munches happily · growth +20"))
                                    "coins" -> onBanner(AppLang.t("工分不够，喂食需要 5 工分", "Not enough coins — feeding costs 5"))
                                    else -> onBanner(AppLang.t("小朝今天已经吃了三顿啦，明天再喂吧", "Xiaochao has had three meals today — come back tomorrow"))
                                }
                            }
                            PetActButton(kind = "pet", desc = AppLang.t("摸摸", "Pet"), modifier = Modifier.weight(1f)) {
                                val first = state.petPet()
                                onBanner(
                                    if (first) AppLang.t("小朝蹭了蹭你 · 成长 +8", "Xiaochao leans in and purrs · growth +8")
                                    else AppLang.t("小朝舒服地打了个滚", "Xiaochao rolls over happily")
                                )
                            }
                            PetActButton(kind = "rename", desc = AppLang.t("改名", "Rename"), modifier = Modifier.weight(1f)) {
                                renameText = pet.name; renameOpen = true
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(23.dp).clip(RoundedCornerShape(8.dp)).background(LimeSoft), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Lightbulb, null, tint = Teal, modifier = Modifier.size(13.dp))
                        }
                        Spacer(Modifier.width(7.dp))
                        Text(AppLang.t("小朝 · 今日建议", "Xiaochao · today's tip"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                        Icon(
                            Icons.Rounded.Close, AppLang.t("收起建议", "Close tip"), tint = InkFaint,
                            modifier = Modifier.size(16.dp).clickable { panelOpen = false }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(tips[tipIndex % tips.size], fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 19.sp, color = Ink)
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SmallChip(AppLang.t("去拆解", "Capture")) { panelOpen = false; onOpenCapture() }
                        SmallChip(AppLang.t("去专注", "Focus")) { panelOpen = false; onOpenFocus() }
                        SmallChip(AppLang.t("看日历", "Calendar")) { panelOpen = false; onOpenCalendar() }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        AppLang.t("换一条建议 →", "Another tip →"),
                        fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Coral,
                        modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(50)).clickable { tipIndex = (tipIndex + 1) % tips.size }.padding(horizontal = 4.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        // ---------- 小朝本体
        Box(contentAlignment = Alignment.BottomEnd) {
            PressBox(
                onClick = {
                    if (!tutorialDone) {
                        if (step >= tutorialSteps.lastIndex) finishTutorial() else step += 1
                    } else {
                        panelOpen = !panelOpen
                    }
                },
                modifier = Modifier
                    .size(62.dp)
                    .shadow(10.dp, CircleShape, clip = false, ambientColor = Teal.copy(alpha = 0.3f), spotColor = Teal.copy(alpha = 0.35f))
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFFE9FFF4), Color(0xFFC9EFE0))))
                    .border(2.dp, CardWhite, CircleShape)
            ) {
                PetCanvas(form = state.world().pet.form, bob = bob, blink = blink, modifier = Modifier.fillMaxSize())
            }
            // 未读小点
            if (tutorialDone && !panelOpen) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(13.dp).clip(CircleShape).background(Coral).border(2.dp, CardWhite, CircleShape)
                )
            }
        }
    }

    if (renameOpen) {
        var draft by remember { mutableStateOf(renameText) }
        AlertDialog(
            onDismissRequest = { renameOpen = false },
            title = { Text(AppLang.t("给小朝改名", "Rename Xiaochao"), fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column {
                    Text(
                        AppLang.t("最多 8 个字；改名会同步到所有设备。", "Up to 8 characters; the name syncs to every device."),
                        fontFamily = Sans, fontSize = 11.sp, color = InkSoft
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(8) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 14.sp, color = Ink),
                        colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                            focusedBorderColor = Ink, unfocusedBorderColor = Line,
                            focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Coral
                        )
                    )
                }
            },
            confirmButton = {
                PressBox(
                    onClick = {
                        val v = draft.trim()
                        if (v.isNotBlank()) {
                            state.renamePet(v)
                            onBanner(AppLang.t("小朝现在叫「" + v + "」", "Xiaochao is now " + v))
                        }
                        renameOpen = false
                    },
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 14.dp, vertical = 8.dp)
                ) { Text(AppLang.t("保存", "Save"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
            },
            dismissButton = {
                PressBox(
                    onClick = { renameOpen = false },
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 14.dp, vertical = 8.dp)
                ) { Text(AppLang.t("取消", "Cancel"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
            },
            containerColor = CardWhite
        )
    }
}

/**
 * 小朝本体：5 种形象共用同一套呼吸 / 眨眼 / 悬浮动画，形状由 form 决定。
 */
@Composable
private fun PetCanvas(form: String, bob: Float, blink: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val lift = bob * 2.2f
        val cx = w / 2f
        val cy = h / 2f + 4f - lift
        val closed = blink > 0.94f
        drawOval(Color(0x2214231D), Offset(cx - 15f, h - 13f + lift * 0.4f), Size(30f, 7f))

        fun eyes(y: Float, x1: Float, x2: Float) {
            if (closed) {
                drawLine(Ink, Offset(x1 - 3.2f, y), Offset(x1 + 3.2f, y), strokeWidth = 2.2f)
                drawLine(Ink, Offset(x2 - 3.2f, y), Offset(x2 + 3.2f, y), strokeWidth = 2.2f)
            } else {
                drawCircle(Color.White, 4.2f, Offset(x1, y))
                drawCircle(Color.White, 4.2f, Offset(x2, y))
                drawCircle(Ink, 2.2f, Offset(x1 + 0.6f, y))
                drawCircle(Ink, 2.2f, Offset(x2 + 0.6f, y))
            }
        }

        when (form) {
            "cat" -> {
                drawLine(Color(0xFFE8A24A), Offset(cx + 15f, cy + 14f), Offset(cx + 21f, cy - 2f), strokeWidth = 4.2f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx - 14f, cy - 8f); lineTo(cx - 17f, cy - 23f); lineTo(cx - 4f, cy - 15f); close()
                }, Color(0xFFE8A24A))
                drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx + 14f, cy - 8f); lineTo(cx + 17f, cy - 23f); lineTo(cx + 4f, cy - 15f); close()
                }, Color(0xFFE8A24A))
                drawOval(Color(0xFFF2A65A), Offset(cx - 19f, cy - 13f), Size(38f, 32f))
                drawOval(Color(0xFFFFF1E0), Offset(cx - 12f, cy + 1f), Size(24f, 18f))
                eyes(cy - 3f, cx - 8f, cx + 8f)
                drawLine(Color(0xFF7A4B2A), Offset(cx - 3f, cy + 1f), Offset(cx, cy + 3f), strokeWidth = 1.6f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(Color(0xFF7A4B2A), Offset(cx, cy + 3f), Offset(cx + 3f, cy + 1f), strokeWidth = 1.6f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawOval(Coral.copy(alpha = 0.4f), Offset(cx - 15f, cy + 1f), Size(6f, 3.4f))
                drawOval(Coral.copy(alpha = 0.4f), Offset(cx + 9f, cy + 1f), Size(6f, 3.4f))
            }
            "chick" -> {
                drawLine(Color(0xFFE8A31C), Offset(cx, cy - 14f), Offset(cx + 4f, cy - 21f), strokeWidth = 3f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawOval(Color(0xFFFFD34D), Offset(cx + 1f, cy - 24f), Size(8f, 6f))
                drawOval(Color(0xFFFFD84D), Offset(cx - 18f, cy - 15f), Size(36f, 32f))
                drawOval(Color(0xFFFFF2B8), Offset(cx - 11f, cy + 1f), Size(22f, 16f))
                eyes(cy - 3f, cx - 8f, cx + 8f)
                drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx - 4f, cy + 3f); lineTo(cx, cy + 6.6f); lineTo(cx + 4f, cy + 3f); lineTo(cx, cy + 1.4f); close()
                }, Color(0xFFFF8A3D))
                drawOval(Coral.copy(alpha = 0.4f), Offset(cx - 15f, cy + 2f), Size(6f, 3.4f))
                drawOval(Coral.copy(alpha = 0.4f), Offset(cx + 9f, cy + 2f), Size(6f, 3.4f))
                for (i in 0..3) {
                    drawLine(Color(0xFFFF8A3D), Offset(cx - 10f + i * 6f, cy + 15f), Offset(cx - 10f + i * 6f, cy + 20f), strokeWidth = 2.2f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
            "puppy" -> {
                drawLine(Color(0xFF9A6A42), Offset(cx + 15f, cy + 11f), Offset(cx + 21f, cy + 1f), strokeWidth = 4.4f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawOval(Color(0xFF8A5A34), Offset(cx - 20f, cy - 16f), Size(11f, 20f))
                drawOval(Color(0xFF8A5A34), Offset(cx + 9f, cy - 16f), Size(11f, 20f))
                drawOval(Color(0xFFC98F5A), Offset(cx - 18f, cy - 13f), Size(36f, 32f))
                drawOval(Color(0xFFF6E3C8), Offset(cx - 11f, cy + 1f), Size(22f, 18f))
                eyes(cy - 3f, cx - 8f, cx + 8f)
                drawOval(Color(0xFF3A2A22), Offset(cx - 3.6f, cy + 1f), Size(7.2f, 5.4f))
                drawLine(Color(0xFF3A2A22), Offset(cx, cy + 6f), Offset(cx, cy + 9f), strokeWidth = 1.5f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawOval(Coral.copy(alpha = 0.35f), Offset(cx - 15f, cy + 2f), Size(6f, 3.4f))
                drawOval(Coral.copy(alpha = 0.35f), Offset(cx + 9f, cy + 2f), Size(6f, 3.4f))
            }
            "fox" -> {
                drawLine(Color(0xFFD97B3A), Offset(cx + 15f, cy + 10f), Offset(cx + 22f, cy - 3f), strokeWidth = 5f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawOval(Color(0xFFFFF4E6), Offset(cx + 18f, cy - 6f), Size(8f, 7f))
                drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx - 15f, cy - 7f); lineTo(cx - 18f, cy - 26f); lineTo(cx - 3f, cy - 15f); close()
                }, Color(0xFFE07A3C))
                drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx + 15f, cy - 7f); lineTo(cx + 18f, cy - 26f); lineTo(cx + 3f, cy - 15f); close()
                }, Color(0xFFE07A3C))
                drawOval(Color(0xFFF0873F), Offset(cx - 18f, cy - 13f), Size(36f, 31f))
                drawOval(Color(0xFFFFF4E6), Offset(cx - 10f, cy + 1f), Size(20f, 17f))
                eyes(cy - 4f, cx - 8f, cx + 8f)
                drawOval(Color(0xFF2B2118), Offset(cx - 2.6f, cy + 4f), Size(5.2f, 4f))
                drawOval(Coral.copy(alpha = 0.35f), Offset(cx - 15f, cy + 2f), Size(6f, 3.4f))
                drawOval(Coral.copy(alpha = 0.35f), Offset(cx + 9f, cy + 2f), Size(6f, 3.4f))
            }
            else -> {
                drawLine(Teal, Offset(cx, cy - 15f), Offset(cx, cy - 23f), strokeWidth = 3f)
                drawOval(Color(0xFF3F9E6B), Offset(cx - 10f, cy - 27f), Size(10f, 6f))
                drawOval(Color(0xFF57B87E), Offset(cx + 0.5f, cy - 28f), Size(10f, 6f))
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color(0xFF2F8F83), Color(0xFF1F6F5C))),
                    Offset(cx - 16f, cy - 15f), Size(32f, 29f), CornerRadius(12f, 12f)
                )
                drawRoundRect(Color(0xFFEAF4E4), Offset(cx - 9f, cy - 1f), Size(18f, 12f), CornerRadius(7f, 7f))
                eyes(cy - 5f, cx - 7f, cx + 7f)
                drawOval(Coral.copy(alpha = 0.35f), Offset(cx - 14f, cy - 1f), Size(6f, 3.5f))
                drawOval(Coral.copy(alpha = 0.35f), Offset(cx + 8f, cy - 1f), Size(6f, 3.5f))
                drawArc(Ink, 10f, 70f, false, Offset(cx - 4f, cy - 2f), Size(8f, 6f), style = Stroke(1.6f))
                drawOval(Color(0xFF17443A), Offset(cx - 13f, cy + 11f), Size(9f, 4.5f))
                drawOval(Color(0xFF17443A), Offset(cx + 4f, cy + 11f), Size(9f, 4.5f))
            }
        }
    }
}

/** v2.5：喂食 / 摸摸 / 改名 —— 图像按钮（饭碗 / 手掌 / 铅笔），不再用文字按钮。 */
@Composable
private fun PetActButton(kind: String, desc: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    PressBox(
        onClick = onClick,
        modifier = modifier.height(40.dp).clip(RoundedCornerShape(16.dp))
            .background(if (kind == "feed") LimeSoft else PaperDeep)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(24.dp)) {
            val w = size.width; val h = size.height
            when (kind) {
                "feed" -> {
                    // 饭碗：碗身 + 饭堆 + 筷子
                    drawArc(Color(0xFFB9803F), 0f, 180f, true, Offset(w * 0.12f, h * 0.36f), Size(w * 0.62f, h * 0.5f))
                    drawOval(Color(0xFFF7F1E3), Offset(w * 0.2f, h * 0.28f), Size(w * 0.46f, h * 0.22f))
                    drawLine(Color(0xFF6B4A2E), Offset(w * 0.7f, h * 0.12f), Offset(w * 0.86f, h * 0.5f), strokeWidth = 1.8f, cap = StrokeCap.Round)
                    drawLine(Color(0xFF6B4A2E), Offset(w * 0.78f, h * 0.1f), Offset(w * 0.94f, h * 0.48f), strokeWidth = 1.8f, cap = StrokeCap.Round)
                }
                "pet" -> {
                    // 手掌：掌心 + 四指 + 拇指
                    drawOval(Ink, Offset(w * 0.28f, h * 0.36f), Size(w * 0.46f, h * 0.42f))
                    for (i in 0..3) {
                        drawLine(Ink, Offset(w * (0.32f + i * 0.1f), h * 0.4f), Offset(w * (0.32f + i * 0.1f), h * (0.12f + if (i == 0 || i == 3) 0.08f else 0f)), strokeWidth = 2.2f, cap = StrokeCap.Round)
                    }
                    drawLine(Ink, Offset(w * 0.28f, h * 0.56f), Offset(w * 0.14f, h * 0.36f), strokeWidth = 2.4f, cap = StrokeCap.Round)
                }
                else -> {
                    // 铅笔：笔杆 + 笔尖
                    drawLine(Teal, Offset(w * 0.22f, h * 0.78f), Offset(w * 0.78f, h * 0.2f), strokeWidth = 4.2f, cap = StrokeCap.Round)
                    val p = Path().apply { moveTo(w * 0.2f, h * 0.82f); lineTo(w * 0.26f, h * 0.62f); lineTo(w * 0.4f, h * 0.76f); close() }
                    drawPath(p, Color(0xFFE8A34A))
                    drawLine(Color(0xFFE8A34A), Offset(w * 0.74f, h * 0.14f), Offset(w * 0.86f, h * 0.26f), strokeWidth = 3f, cap = StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun SmallChip(label: String, onClick: () -> Unit) {
    PressBox(
        onClick = onClick,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 9.dp, vertical = 6.dp)
    ) {
        Text(label, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Ink)
    }
}

/** v2.7.2 导览气泡里的小朝头像（复用同一套呼吸 / 眨眼绘制）。 */
@Composable
fun PetAvatarSmall(form: String, modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "petAvatar")
    val bob by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse), label = "avatarBob")
    val blink by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Reverse), label = "avatarBlink")
    PetCanvas(form, bob, blink, modifier)
}
