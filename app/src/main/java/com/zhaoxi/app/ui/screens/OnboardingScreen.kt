package com.zhaoxi.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import com.zhaoxi.app.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.R
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.PermissionState
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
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
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft
import com.zhaoxi.app.ui.theme.InkSolid

@Composable
fun OnboardingScreen(
    permissionState: PermissionState,
    onRequestNotifications: () -> Unit,
    onOpenExactAlarm: () -> Unit,
    onOpenBattery: () -> Unit,
    onRefresh: () -> Unit,
    onFinish: () -> Unit
) {
    Box(Modifier.fillMaxSize().background(Paper)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFFFC48A).copy(alpha = 0.40f), Color.Transparent),
                    center = Offset(w * 0.94f, size.height * 0.04f),
                    radius = w * 0.85f
                ),
                radius = w * 0.85f,
                center = Offset(w * 0.94f, size.height * 0.04f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Lime.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(w * 0.02f, size.height * 0.46f),
                    radius = w * 0.6f
                ),
                radius = w * 0.6f,
                center = Offset(w * 0.02f, size.height * 0.46f)
            )
            for (i in 0..2) {
                drawCircle(
                    color = Ink.copy(alpha = 0.05f),
                    radius = w * (0.24f + i * 0.09f),
                    center = Offset(w * 1.02f, -size.height * 0.01f),
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }
        }

        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 18.dp)
            ) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_full),
                        contentDescription = "朝夕图标",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(66.dp)
                            .shadow(12.dp, RoundedCornerShape(20.dp), clip = false, ambientColor = Ink.copy(alpha = 0.25f), spotColor = Ink.copy(alpha = 0.25f))
                            .clip(RoundedCornerShape(20.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("朝夕", fontFamily = Display, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(
                            "ZHAOXI · DAILY RITUAL",
                            fontFamily = Sans,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.7.sp,
                            color = InkFaint
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Row(
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(CardWhite.copy(alpha = 0.7f)).border(1.dp, Line, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(Coral))
                        Spacer(Modifier.width(5.dp))
                        Text("初次见面", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                    }
                }
                Spacer(Modifier.height(22.dp))
                Text("WELCOME · 先认识一下", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, color = Coral)
                Spacer(Modifier.height(8.dp))
                Text(
                    buildAnnotatedStringSafe(
                        AppLang.t("把今天，\n", "Make today,\n"),
                        AppLang.t("安顿好", "settled"),
                        AppLang.t("。", ".")
                    ),
                    fontFamily = Sans,
                    fontSize = 34.sp,
                    lineHeight = 45.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "给重要的事一个位置，给坚持的事一个日历。先用 30 秒完成权限体检，让提醒、闹钟与桌面组件都能顺利工作。",
                    fontFamily = Sans,
                    fontSize = 13.5.sp,
                    lineHeight = 22.sp,
                    color = InkSoft
                )
                Spacer(Modifier.height(18.dp))

                // 一句话示例（只给一个示例，不预置任何任务）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(10.dp, RoundedCornerShape(26.dp), clip = false, ambientColor = Ink.copy(alpha = 0.06f), spotColor = Ink.copy(alpha = 0.08f))
                        .clip(RoundedCornerShape(26.dp))
                        .background(CardWhite)
                        .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(26.dp))
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("一句话的样子", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                        Spacer(Modifier.width(7.dp))
                        Box(Modifier.clip(RoundedCornerShape(50)).background(Lime).padding(horizontal = 8.dp, vertical = 3.dp)) {
                            Text("示例", fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = OnLime)
                        }
                        Spacer(Modifier.weight(1f))
                        Text("输入后由四道逻辑门拆解", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(
                        "“我需要在明天之前完成高数作业；这周六要开一个会议；周天要把这个任务告知某某人。”",
                        fontFamily = Sans,
                        fontSize = 13.5.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink
                    )
                    Spacer(Modifier.height(11.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OnboardStep("时间", "明天 / 周六 / 周天", LimeSoft, Ink)
                        OnboardStep("类型", "作业 / 会议 / 任务", VioletSoft, Violet)
                        OnboardStep("对象", "某某人", TealSoft, Teal)
                    }
                }
                Spacer(Modifier.height(22.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("权限体检", fontFamily = Sans, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text("未开启的项目会直接影响提醒与桌面组件", fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (permissionState.allReady) Lime else PaperDeep)
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${permissionState.readyCount} / 3 已就绪", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
                Spacer(Modifier.height(11.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(CardWhite)
                        .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(28.dp))
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    PermissionRow(
                        icon = Icons.Rounded.NotificationsActive,
                        tint = Coral, soft = CoralSoft,
                        title = "通知权限",
                        desc = "任务提醒、作业截止与每日签到提醒",
                        granted = permissionState.notifications,
                        grantedLabel = "已开启",
                        onAction = onRequestNotifications
                    )
                    Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(1.dp).background(Line.copy(alpha = 0.7f)))
                    PermissionRow(
                        icon = Icons.Rounded.Alarm,
                        tint = Violet, soft = VioletSoft,
                        title = "精确闹钟",
                        desc = "准点触发提醒；未开启时系统可能延迟 1–3 分钟",
                        granted = permissionState.exactAlarm,
                        grantedLabel = "已开启",
                        onAction = onOpenExactAlarm
                    )
                    Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(1.dp).background(Line.copy(alpha = 0.7f)))
                    PermissionRow(
                        icon = Icons.Rounded.BatteryChargingFull,
                        tint = Teal, soft = TealSoft,
                        title = "后台运行",
                        desc = "关闭电池优化，重启后也能恢复已排期的提醒",
                        granted = permissionState.batteryUnrestricted,
                        grantedLabel = "不受限制",
                        onAction = onOpenBattery
                    )
                    Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(1.dp).background(Line.copy(alpha = 0.7f)))
                    PermissionRow(
                        icon = Icons.Rounded.Widgets,
                        tint = Amber, soft = AmberSoft,
                        title = "桌面组件",
                        desc = "4×4 习惯日历：左上角切项目，日历上每天打卡",
                        granted = true,
                        grantedLabel = "无需授权",
                        optional = true,
                        onAction = {}
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "说明：以上权限都可以稍后在「我的 → 权限体检」重新检测和开启；即使暂不开启，任务拆解、日历与习惯打卡仍可正常使用。",
                    fontFamily = Sans,
                    fontSize = 10.8.sp,
                    lineHeight = 17.sp,
                    color = InkFaint
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Paper.copy(alpha = 0f), Paper, Paper)))
                    .navigationBarsPadding()
                    .padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .height(54.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(CardWhite)
                        .border(1.dp, Line, RoundedCornerShape(20.dp))
                        .clickable(onClick = onRefresh)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = InkSoft, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("重新检测", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .shadow(10.dp, RoundedCornerShape(20.dp), clip = false, ambientColor = Ink.copy(alpha = 0.18f), spotColor = Ink.copy(alpha = 0.2f))
                        .clip(RoundedCornerShape(20.dp))
                        .background(InkSolid)
                        .clickable(onClick = onFinish)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text("进入朝夕", fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(24.dp).clip(CircleShape).background(Lime), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, null, tint = OnLime, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun buildAnnotatedStringSafe(prefix: String, highlight: String, suffix: String) = androidx.compose.ui.text.buildAnnotatedString {
    append(prefix)
    val start = length
    append(highlight)
    addStyle(androidx.compose.ui.text.SpanStyle(background = Lime, color = Ink), start, length)
    append(suffix)
}

@Composable
private fun OnboardStep(label: String, value: String, bg: Color, fg: Color) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg.copy(alpha = 0.7f))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(label, fontFamily = Sans, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = fg.copy(alpha = 0.65f))
        Text(value, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    tint: Color,
    soft: Color,
    title: String,
    desc: String,
    granted: Boolean,
    grantedLabel: String,
    optional: Boolean = false,
    onAction: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(soft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Spacer(Modifier.height(2.dp))
            Text(desc, fontFamily = Sans, fontSize = 10.8.sp, lineHeight = 15.5.sp, color = InkSoft)
        }
        Spacer(Modifier.width(8.dp))
        when {
            optional -> Box(
                modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(grantedLabel, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
            }
            granted -> Row(
                modifier = Modifier.clip(RoundedCornerShape(50)).background(LimeSoft).padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Check, null, tint = Teal, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(3.dp))
                Text(grantedLabel, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            else -> Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Coral)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text("去开启", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}
