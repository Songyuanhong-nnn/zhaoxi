package com.zhaoxi.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft

/**
 * v2.7.1 首次使用 · 功能导览。
 *
 * 站在普通学生视角：不知道「AI 智能体 / MCP」是什么也能看懂——
 *  1) 30 秒看懂朝夕能做什么；
 *  2) 功能都藏在哪里；
 *  3) 用大白话解释手机 AI 助手 + MCP（通行证比喻、对话示例、3 步开启）；
 *  4) 直接问「要现在开启吗」：去设置（自动打开 MCP 对话框）/ 以后再说。
 * 只在首次进入时弹一次；设置里「功能导览」可重新打开。
 */
@Composable
fun IntroGuide(onLater: () -> Unit, onGoMcp: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val total = 4
    val tags = listOf(
        AppLang.t("WELCOME · 先认识一下", "WELCOME · HELLO"),
        AppLang.t("WHERE · 东西都在哪", "WHERE · THE MAP"),
        AppLang.t("AI AGENT · 手机 AI 助手是什么", "AI AGENT · WHAT IT IS"),
        AppLang.t("START · 现在开启吗", "START · TURN IT ON?")
    )

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color(0xC70B1412))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { /* 遮罩吃掉点击，避免误触背后的页面 */ }
    ) {
        val cardMax = (maxHeight - 32.dp).coerceAtLeast(360.dp)
        Column(
            Modifier
                .align(Alignment.Center)
                .padding(horizontal = 16.dp)
                .widthIn(max = 430.dp)
                .fillMaxWidth()
                .heightIn(max = cardMax)
                .shadow(22.dp, RoundedCornerShape(28.dp), clip = false)
                .clip(RoundedCornerShape(28.dp))
                .background(CardWhite)
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            // 顶部：标签 + 第几步 + 关闭
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(TealSoft).padding(horizontal = 9.dp, vertical = 4.dp)) {
                    Text(tags[step], fontFamily = Sans, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Teal, letterSpacing = 0.6.sp)
                }
                Spacer(Modifier.weight(1f))
                Text("${step + 1} / $total", fontFamily = Display, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = InkFaint)
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(PaperDeep).clickable { onLater() },
                    contentAlignment = Alignment.Center
                ) { Text("✕", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
            }
            Spacer(Modifier.height(10.dp))

            Box(Modifier.weight(1f, fill = false)) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (slideInVertically(tween(280)) { it / 4 } + fadeIn(tween(220))) togetherWith
                            (slideOutVertically(tween(180)) { -it / 5 } + fadeOut(tween(140)))
                    },
                    label = "introStep"
                ) { s ->
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        when (s) {
                            0 -> IntroWelcome()
                            1 -> IntroWhere()
                            2 -> IntroAi()
                            else -> IntroAsk(onGoMcp = onGoMcp, onLater = onLater)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
                    repeat(total) { i ->
                        val wide by animateDpAsState(
                            if (i == step) 18.dp else 6.dp,
                            spring(dampingRatio = 0.6f, stiffness = 520f),
                            label = "introDot"
                        )
                        Box(Modifier.height(6.dp).width(wide).clip(RoundedCornerShape(50)).background(if (i == step) Teal else PaperDeep))
                    }
                }
                if (step < total - 1) {
                    if (step > 0) {
                        PressBox(
                            onClick = { step -= 1 },
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 14.dp, vertical = 8.dp)
                        ) { Text(AppLang.t("上一步", "Back"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                        Spacer(Modifier.width(8.dp))
                    }
                    PressBox(
                        onClick = { step += 1 },
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Lime).padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            if (step == total - 2) AppLang.t("下一步 · 要不要开启？", "Next — turn it on?") else AppLang.t("下一步", "Next"),
                            fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink
                        )
                    }
                }
            }
        }
    }
}

/* ---------------- 第 1 页：30 秒看懂朝夕 ---------------- */
@Composable
private fun IntroWelcome() {
    IntroTitle(
        AppLang.t("30 秒看懂朝夕", "Zhaoxi in 30 seconds"),
        AppLang.t("朝夕就是一个「帮学生把一天排明白」的小工具，不用学，知道下面三件事就够用了。", "Zhaoxi helps students get their day straight. Three things are all you need to know.")
    )
    IntroRow("🗣️", AppLang.t("说一句，自动排好", "Say it once, scheduled"),
        AppLang.t("「明天上午 8 点英语考试，记得带耳机」→ 自动拆成两条，日期、时间、类型都排好，口水词会被去掉。", "“English exam 8 am tomorrow, remember headphones” becomes two scheduled tasks — filler words stripped."))
    IntroRow("🏘️", AppLang.t("专注还能逛小镇", "Focus, then wander the town"),
        AppLang.t("专心学习赚工分；去小镇食堂吃饭、买菜做饭、钓鱼、帮厨、撸猫，还能和居民聊天。", "Focus to earn coins: eat in the canteen, buy groceries, cook, fish, help in the kitchen, pet the cat."))
    IntroRow("📔", AppLang.t("日历 · 课表 · 日记", "Calendar · Timetable · Diary"),
        AppLang.t("粘贴课表会避开上课时间排任务；每天一页日记，还能预览成「纸上日记」导出打印。", "Paste your timetable to avoid classes; one diary page a day, previewable as paper to print."))
}

/* ---------------- 第 2 页：东西都在哪 ---------------- */
@Composable
private fun IntroWhere() {
    IntroTitle(
        AppLang.t("好东西都藏在哪", "Where everything lives"),
        AppLang.t("第一次用最容易找不到功能，照着这张单子找就行。", "First time? Here is the map.")
    )
    IntroRow("➕", AppLang.t("底部橙色「拆解」", "Capture tab"),
        AppLang.t("把一句话拆成作业、考试、会议、任务；也是「加一件事」的唯一入口。", "Turns one sentence into homework / exams / meetings / tasks — the one way to add things."))
    IntroRow("🎯", AppLang.t("「专注」页", "Focus tab"),
        AppLang.t("每日英语新闻（读一篇 +5 工分）、复习打卡（每次 +2 工分）、专注计时、一起专注、像素小镇。", "Daily English news (+5 coins), review check-ins (+2), focus timer, shared focus, pixel town."))
    IntroRow("👤", AppLang.t("「我的」页", "Me tab"),
        AppLang.t("学习工具、日记本、桌面组件都在这里（学习工具和日记从今天页挪过来了）。", "Study tools, Diary and home-screen widgets live here now."))
    IntroRow("⚙️", AppLang.t("我的 → 设置", "Me → Settings"),
        AppLang.t("音效开关、深浅色、备份导出 / 导入、AI 配置，以及下面要讲的 AI 助手联动。", "Sound, theme, backup / import, AI config — and the AI-assistant link below."))
}

/* ---------------- 第 3 页：手机 AI 助手 / MCP 是什么 ---------------- */
@Composable
private fun IntroAi() {
    IntroTitle(
        AppLang.t("手机里的 AI 助手，其实能帮你记事", "Your phone’s AI assistant can log things for you"),
        AppLang.t("小爱同学、小布、Bixby 这类手机自带的 AI 助手，平时帮你定闹钟、查天气。它们还能替你在朝夕里记事——但中间要先接一根「线」，这根线叫 MCP。", "Built-in assistants like Xiao Ai set alarms and check weather. They can also log things into Zhaoxi — once linked through a small bridge called MCP.")
    )
    // 白话解释
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(VioletSoft).padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(AppLang.t("MCP 是什么？", "What is MCP?"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Violet)
        Spacer(Modifier.height(4.dp))
        Text(
            AppLang.t("不用记这个词。把它想成给手机 AI 助手开的一张「通行证」：接上之后，你对小爱同学说一句话，它就能直接写进朝夕；你在朝夕里加的事项，它那边也能看到。", "No need to remember the term. Think of it as a pass for your phone assistant: once linked, one sentence to Xiao Ai lands in Zhaoxi — and what you add here is visible to it too."),
            fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.sp, color = InkSoft
        )
    }
    Spacer(Modifier.height(10.dp))
    // 对话演示
    IntroBubble(
        who = AppLang.t("你 → 小爱", "You → assistant"),
        text = AppLang.t("「小爱，后天上午 10 点英语考试，记得带耳机」", "“Remind me: English exam at 10 am the day after tomorrow — bring earphones.”"),
        bg = Lime, fg = Ink, alignEnd = true, whoColor = Color(0x9914231D)
    )
    Spacer(Modifier.height(6.dp))
    IntroBubble(
        who = AppLang.t("小爱 → 朝夕", "Assistant → Zhaoxi"),
        text = AppLang.t("好的，已记到朝夕：英语考试 10:00 · 带耳机", "Done — logged to Zhaoxi: English exam 10:00 · earphones"),
        bg = PaperDeep, fg = Ink, alignEnd = false, whoColor = InkFaint, border = Line
    )
    Spacer(Modifier.height(6.dp))
    IntroBubble(
        who = AppLang.t("朝夕", "Zhaoxi"),
        text = AppLang.t("✅ 新增 2 条，日历已排好", "✅ 2 items added and scheduled"),
        bg = TealSoft, fg = Ink, alignEnd = false, whoColor = InkFaint
    )
    Spacer(Modifier.height(10.dp))
    // 3 步开启
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PaperDeep).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(AppLang.t("开启只要 3 步（只填一次）", "Three steps, once"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(5.dp))
        IntroStep("1", AppLang.t("复制下面的服务地址（Token 不用填）", "Copy the server URL below (token is optional)"))
        IntroStep("2", AppLang.t("打开手机 AI 助手的设置，找到「MCP 服务」→ 添加", "Open your AI assistant’s settings → MCP services → Add"))
        IntroStep("3", AppLang.t("名称填「朝夕日程」，地址粘贴到「服务器 URL」，保存", "Name it 朝夕日程, paste the URL into Server URL, save"))
    }
    Spacer(Modifier.height(8.dp))
    Text(
        AppLang.t("只在你自己的手机和这个地址之间同步；数据保存在本机，随时可以在设置里关掉或改地址。选「去设置开启」会自动把地址复制好。", "Synced only between your phone and this endpoint; data stays on device and can be switched off anytime. Choosing “open settings” copies the address for you."),
        fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkFaint
    )
}

/* ---------------- 第 4 页：现在开启吗 ---------------- */
@Composable
private fun IntroAsk(onGoMcp: () -> Unit, onLater: () -> Unit) {
    IntroTitle(
        AppLang.t("要现在开启 AI 助手联动吗？", "Turn on the AI-assistant link now?"),
        AppLang.t("开启只要填一次（复制地址 → 贴进手机 AI 助手的「MCP 服务」）。不开启也完全不影响朝夕的其他功能，以后随时能在「我的 → 设置」里开。", "Setup is one paste (copy the address into your phone assistant’s MCP settings). Everything else works without it, and you can turn it on anytime in Me → Settings.")
    )
    IntroChoice(
        title = AppLang.t("✅ 好，去设置开启", "Sure — open settings"),
        desc = AppLang.t("跳到「我的 → 设置」，直接打开「AI 智能体 · MCP 日程同步」，并把地址复制好", "Jumps to Me → Settings, opens AI agent · MCP sync and copies the URL"),
        primary = true, onClick = onGoMcp
    )
    Spacer(Modifier.height(8.dp))
    IntroChoice(
        title = AppLang.t("以后再说", "Maybe later"),
        desc = AppLang.t("随时可以在「我的 → 设置」里开启，不影响其他功能", "Turn it on anytime in Me → Settings — everything else works as usual"),
        primary = false, onClick = onLater
    )
    Spacer(Modifier.height(8.dp))
    Text(
        AppLang.t("不知道怎么填？设置里的卡片有同样的 3 步说明，照着复制粘贴就行。", "Not sure how? The card in Settings repeats the same 3 steps — just copy and paste."),
        fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkFaint
    )
}

/* ---------------- 小组件 ---------------- */
@Composable
private fun IntroTitle(title: String, lead: String) {
    Text(title, fontFamily = Display, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink, lineHeight = 28.sp)
    Spacer(Modifier.height(6.dp))
    Text(lead, fontFamily = Sans, fontSize = 12.sp, lineHeight = 19.sp, color = InkSoft)
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun IntroRow(icon: String, title: String, desc: String) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(PaperDeep.copy(alpha = 0.55f)).border(1.dp, Line.copy(alpha = 0.7f), RoundedCornerShape(16.dp)).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(11.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
            Text(icon, fontFamily = Sans, fontSize = 15.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(2.dp))
            Text(desc, fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.sp, color = InkSoft)
        }
    }
}

@Composable
private fun IntroBubble(who: String, text: String, bg: Color, fg: Color, alignEnd: Boolean, whoColor: Color, border: Color? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.fillMaxWidth(0.92f).clip(RoundedCornerShape(15.dp)).background(bg)
                .then(if (border != null) Modifier.border(1.dp, border, RoundedCornerShape(15.dp)) else Modifier)
                .padding(horizontal = 11.dp, vertical = 7.dp)
        ) {
            Text(who, fontFamily = Sans, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = whoColor, letterSpacing = 0.4.sp)
            Spacer(Modifier.height(2.dp))
            Text(text, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = fg)
        }
    }
}

@Composable
private fun IntroStep(no: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(16.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape), contentAlignment = Alignment.Center) {
            Text(no, fontFamily = Sans, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Teal)
        }
        Spacer(Modifier.width(7.dp))
        Text(text, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun IntroChoice(title: String, desc: String, primary: Boolean, onClick: () -> Unit) {
    PressBox(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(if (primary) Lime else PaperDeep)
            .then(if (primary) Modifier else Modifier.border(1.5.dp, Line, RoundedCornerShape(18.dp))),
        contentAlignment = Alignment.CenterStart
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(title, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(3.dp))
            Text(desc, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = if (primary) Color(0xB314231D) else InkSoft)
        }
    }
}
