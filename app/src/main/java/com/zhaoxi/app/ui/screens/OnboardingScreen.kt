package com.zhaoxi.app.ui.screens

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
import androidx.compose.material3.Icon
import com.zhaoxi.app.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.R
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.PermissionState
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft

/**
 * v2.9.0：首次进入精简版 —— 只讲普通学生 / 上班族最常用的三件事 + 三项关键权限，
 * 不再铺开长示例与四道门说明；MCP / AI 等进阶配置放到「设置」里按需开启。
 */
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
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp).padding(bottom = 16.dp)
            ) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.Image(
                        painter = painterResource(R.drawable.ic_launcher_full),
                        contentDescription = "朝夕图标",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).shadow(10.dp, RoundedCornerShape(18.dp), clip = false)
                            .clip(RoundedCornerShape(18.dp))
                    )
                    Spacer(Modifier.width(11.dp))
                    Column {
                        Text("朝夕", fontFamily = Display, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text("ZHAOXI · DAILY RITUAL", fontFamily = Sans, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, color = InkFaint)
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    buildAnnotatedStringSafe(AppLang.t("把今天，\n", "Make today,\n"), AppLang.t("安顿好", "settled"), AppLang.t("。", ".")),
                    fontFamily = Sans, fontSize = 32.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, color = Ink
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    AppLang.t(
                        "给学生的作业、考试、课表；给上班族的会议、截止与日程——一句话记下，专注和习惯打卡换工分。",
                        "Homework, exams and timetables for students; meetings, deadlines and schedules for work — capture in one sentence, earn coins by focusing and check-ins."
                    ),
                    fontFamily = Sans, fontSize = 13.sp, lineHeight = 21.sp, color = InkSoft
                )
                Spacer(Modifier.height(18.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite)
                        .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    OnboardBullet("📝", AppLang.t("一句话记日程", "One sentence → schedule"), AppLang.t("作业 / 考试 / 会议 / 截止，自动拆出时间与类型", "Homework / exams / meetings / deadlines parsed with time and type"))
                    OnboardBullet("📚", AppLang.t("课表与考试", "Timetable & exams"), AppLang.t("拍照识别课表与准考证；入口在日历右上角", "OCR timetable & exam tickets from photos; entry at the top of Calendar"))
                    OnboardBullet("⏱", AppLang.t("专注与习惯", "Focus & habits"), AppLang.t("心流调律凝晶片，杂念舱可转今日待办，另有小镇漫游，4×4 桌面组件打卡；常用工具都在「我的 → 小工具」", "Flow tuning shards with a thought parking lot, plus Town Roam, widgets & tools in Me -> Tools"))
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t("三个权限，开不开都能先用", "Three permissions — all optional at first"), fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(AppLang.t("只影响提醒是否准点，不影响记录与拆解", "They only affect how on-time reminders are"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                    }
                    Row(
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (permissionState.allReady) Lime else PaperDeep).padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text("${permissionState.readyCount} / 3", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (permissionState.allReady) OnLime else Ink)
                    }
                }
                Spacer(Modifier.height(9.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite)
                        .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp)).padding(horizontal = 14.dp, vertical = 2.dp)
                ) {
                    PermissionRow(Icons.Rounded.NotificationsActive, Coral, CoralSoft, AppLang.t("通知权限", "Notifications"), AppLang.t("任务与签到提醒", "Task & check-in reminders"), permissionState.notifications, AppLang.t("已开启", "On"), onAction = onRequestNotifications)
                    Box(Modifier.fillMaxWidth().padding(start = 46.dp).height(1.dp).background(Line.copy(alpha = 0.7f)))
                    PermissionRow(Icons.Rounded.Alarm, Violet, VioletSoft, AppLang.t("精确闹钟", "Exact alarms"), AppLang.t("准点触发提醒", "On-time reminders"), permissionState.exactAlarm, AppLang.t("已开启", "On"), onAction = onOpenExactAlarm)
                    Box(Modifier.fillMaxWidth().padding(start = 46.dp).height(1.dp).background(Line.copy(alpha = 0.7f)))
                    PermissionRow(Icons.Rounded.BatteryChargingFull, Teal, TealSoft, AppLang.t("后台运行", "Background"), AppLang.t("重启后也能恢复提醒", "Restores reminders after reboot"), permissionState.batteryUnrestricted, AppLang.t("不受限制", "Unrestricted"), onAction = onOpenBattery)
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    AppLang.t("以后可在「我的 → 设置 → 配置向导」重新开启，AI 接口与 MCP 也在设置里按需配置。", "You can enable them later in Me → Settings → Setup guide; AI and MCP also live in Settings."),
                    fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkFaint
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().background(Paper).navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.height(52.dp).clip(RoundedCornerShape(18.dp)).background(CardWhite)
                        .border(1.dp, Line, RoundedCornerShape(18.dp)).clickable(onClick = onRefresh).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = InkSoft, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(AppLang.t("重新检测", "Re-check"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                }
                Row(
                    modifier = Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(18.dp)).background(InkSolid)
                        .clickable(onClick = onFinish).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(AppLang.t("进入朝夕", "Enter Zhaoxi"), fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(23.dp).clip(CircleShape).background(Lime), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, null, tint = OnLime, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardBullet(emoji: String, title: String, desc: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(PaperDeep), contentAlignment = Alignment.Center) {
            Text(emoji, fontFamily = Sans, fontSize = 17.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(desc, fontFamily = Sans, fontSize = 10.8.sp, lineHeight = 16.sp, color = InkSoft)
        }
    }
}

@Composable
private fun buildAnnotatedStringSafe(prefix: String, highlight: String, suffix: String) = androidx.compose.ui.text.buildAnnotatedString {
    append(prefix)
    val start = length
    append(highlight)
    addStyle(androidx.compose.ui.text.SpanStyle(background = Lime, color = OnLime), start, length)
    append(suffix)
}

@Composable
private fun PermissionRow(
    icon: ImageVector, tint: Color, soft: Color, title: String, desc: String,
    granted: Boolean, grantedLabel: String, onAction: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(soft), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(desc, fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
        }
        if (granted) {
            Row(Modifier.clip(RoundedCornerShape(50)).background(TealSoft).padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Check, null, tint = Teal, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(3.dp))
                Text(grantedLabel, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
        } else {
            Box(Modifier.clip(RoundedCornerShape(50)).background(com.zhaoxi.app.ui.theme.CoralBtn).clickable(onClick = onAction).padding(horizontal = 12.dp, vertical = 7.dp)) {
                Text(AppLang.t("去开启", "Open"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}
