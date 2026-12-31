package com.zhaoxi.app.ui.screens

import android.content.Context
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.Amber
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * v2.14.9：隐私政策与个人信息保护授权。
 * 1. 首启必须先阅读并同意本政策，之后才进入朝夕账号邮箱注册/登录与后续引导。
 * 2. 明确写明邮箱地址用于账号注册、登录、验证码校验与找回密码。
 * 3. 强制读完双保险：滑动到底部 + 最短阅读倒计时 12 秒 + 手动勾选确认，缺一不可。
 */
object PrivacyConsent {
    const val VERSION = "v2.15.0"
    const val MIN_READ_SECONDS = 12
    private const val PREFS = "zhaoxi_privacy"
    private const val KEY_ACCEPTED = "policy_v2150_accepted"
    private const val KEY_TIME = "policy_v2150_accepted_at"

    fun isAccepted(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ACCEPTED, false)

    fun accept(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ACCEPTED, true)
            .putLong(KEY_TIME, System.currentTimeMillis())
            .apply()
    }

    fun acceptedTimeText(ctx: Context): String {
        val ts = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_TIME, 0L)
        if (ts <= 0L) return ""
        return runCatching {
            Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
        }.getOrDefault("")
    }

    /** 纯逻辑判定：滑到底 + 读满时长 + 勾选确认三者同时满足才能继续注册/登录。 */
    fun canConfirmRead(reachedBottom: Boolean, elapsedSec: Int, checked: Boolean, minReadSec: Int = MIN_READ_SECONDS): Boolean =
        reachedBottom && elapsedSec >= minReadSec && checked

    data class Section(val title: String, val body: String)

    val sections: List<Section> = listOf(
        Section(
            "一、邮箱账号注册与登录（请重点阅读）",
            "1. 朝夕支持使用你本人的电子邮箱注册、登录朝夕账号以及找回密码。当你输入邮箱并点击「发验证码」或「登录 / 注册」时，我们会收集并使用你的邮箱地址。\n" +
                "2. 邮箱用途：① 作为你的账号唯一标识用于注册与登录身份核验；② 通过邮件服务向你发送 6 位数字验证码（发件人名称可能显示为 WorkBuddy 或腾讯云，属正常现象）以验证邮箱所有权；③ 密码找回与账号安全校验；④ 已登录状态下向云端请求接口时携带登录凭证（x-zx-user-token）以核验身份与配额。\n" +
                "3. 密码安全：你设置的登录密码在传输过程中加密发送给认证服务端核验；我们不会在你的设备上明文展示密码，登录会话令牌仅保存在本应用私有存储区。请勿使用你在其他重要平台（如网银）的同款密码。\n" +
                "4. 邮箱信息保护：你的邮箱地址不会公开展示在排行榜上（排行榜仅展示你设置的昵称与头像图标），不会被出售或用于第三方广告营销。你可以选择「先离线使用」而不注册或登录账号，离线模式不影响本机日程记录、专注与小镇玩法。"
        ),
        Section(
            "二、云端同步范围、多设备管理与数据隔离",
            "1. 排行榜与基础资料：登录朝夕账号后，用于排行榜与资料展示的昵称、头像图标（emoji）、学段、累计工分与使用时长会同步至云端。\n" +
                "2. 多设备全量同步（v2.15.0 起）：当你登录同一邮箱账号并希望多台手机/平板/电脑数据一致时，「自动云同步」默认开启（可在「账号管理」中随时关闭或手动同步）。开启期间会将昵称、头像（emoji 或经压缩的 128px 头像图）、学段、界面布局偏好，以及任务日程、日程本手记与习惯打卡快照上传至云端本人私有数据表；所有个人数据表均按账号所有者标识（owner_id）隔离并启用行级安全策略，其他用户无法读取。\n" +
                "3. 多设备在线与设备管理：为支持同账号多设备同时登录与远程下线管理，云端会记录每台已登录设备的随机设备标识、设备名称、型号、系统信息（如 HarmonyOS / MIUI / Android / iPadOS / Windows）、应用版本与最后活跃时间；你在任一设备上可将其他设备设为下线。\n" +
                "4. 仍仅存本机的数据：相册/日程本原图照片（压缩头像图除外）、回忆录照片、账单流水、课表原图、英语背诵记录等默认只保存在本机私有目录。\n" +
                "5. 云端 AI 与问题反馈：云端 AI（拆解润色、OCR 复核）仅在你主动点击相关功能时发送当次文本片段；问题反馈仅在你主动填写并点击提交时上传反馈内容与类型，勾选附带崩溃日志时才会上传本机异常堆栈。"
        ),
        Section(
            "三、邮件 / 通知 / 短信「行程线索」识别",
            "1. 本功能完全由你在本机授权开启（通知使用权、短信读取权限）。开启后，应用在本机监听包含「出票、车次、航班、酒店、会议」等关键词的通知或短信。\n" +
                "2. 识别结果不会自动写入日程：命中后会在前台弹出「发现行程线索」确认框，或发送系统通知由你点击打开确认框，经你本人点击「加入行程」后才写入本机日历；相同内容自动去重防重复。\n" +
                "3. 被排除的验证码纯数字短信、账单营销短信不会被写入行程；线索原文不做云端存储。"
        ),
        Section(
            "四、系统权限调用与用途（均可按需拒绝）",
            "· 通知权限：任务提醒、签到提醒、专注提醒与后台行程线索通知。\n" +
                "· 精确闹钟与后台运行（电池优化白名单）：保证任务与日程在熄屏后准点提醒、重启后恢复提醒。\n" +
                "· 读取系统日历（READ_CALENDAR）：同步手机自带日历事件与生日标记到「日历」页；仅本机读取展示，不回写覆盖系统日历。\n" +
                "· 位置信息（定位 / 大致位置）：用于「今天」页天气定位、体感温度与附近餐厅/景点推荐；拒绝定位可手动输入城市名查询天气。\n" +
                "· 相机与相册照片：用于拍摄课表/准考证进行离线 OCR 识别、给日程本/回忆录添加照片留念；照片存于本机。\n" +
                "· 悬浮窗与无障碍服务：用于专注模式白名单防分心、手机远控触控板与配置向导高亮提示；远控需配对码在局域网内由你主动连接。\n" +
                "· 网络与局域网（Wi-Fi 组播/局域网通信）：用于文件互传、同服小镇房间互联，以及账号登录、天气与云端 AI 请求。"
        ),
        Section(
            "五、数据存储位置、导出与删除",
            "1. 本机数据存储在 Android 应用私有沙盒内，其他普通应用无法读取。卸载本应用会清除未导出的本机数据，请重要内容提前通过「我的 → 设置 / 数据导出」或各页面「分享/导出」功能备份。\n" +
                "2. 你可以在日历「日程本」中随时编辑或删除某一天的手记；在「我的 → 设置 → 隐私政策与账号数据说明」查看本政策与授权记录时间。\n" +
                "3. 在「账号管理」或「我的 → 朝夕账号」退出登录后，本机将清除云端登录令牌并停止继续同步；已上传至云端私有表的本人数据仍按隔离策略保存。"
        ),
        Section(
            "六、未成年人使用、政策更新与联系我们",
            "1. 本应用面向学生与职场人士提供日程与专注工具。未成年人请在监护人陪同下阅读本政策并在监护人同意后注册账号。\n" +
                "2. 当隐私政策发生涉及个人信息处理目的、方式或范围的重大变更时，我们会在应用内重新提示你阅读并确认新版本政策；在你确认前不会以新版本规则处理你的敏感信息。\n" +
                "3. 如对本政策或个人信息处理有任何疑问，可通过应用内「我的 → 设置 → 问题反馈与功能建议」提交至云端反馈库，我们会尽快核查处理。"
        )
    )
}

@Composable
fun PrivacyConsentScreen(onAccept: () -> Unit, onDecline: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Paper)) {
        PrivacyConsentPanel(
            forceRead = true,
            onAccept = onAccept,
            onClose = onDecline,
            closeLabel = "不同意并退出应用",
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

@Composable
fun PrivacyConsentDialog(
    forceRead: Boolean,
    onAccept: () -> Unit,
    onClose: () -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = !forceRead,
            dismissOnBackPress = true
        )
    ) {
        Box(Modifier.fillMaxSize().background(Color(0x7A0E1A14)).padding(horizontal = 14.dp, vertical = 24.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxWidth().heightIn(max = 740.dp).clip(RoundedCornerShape(26.dp)).background(Paper)
                    .border(1.dp, Line, RoundedCornerShape(26.dp)).padding(14.dp)
            ) {
                PrivacyConsentPanel(
                    forceRead = forceRead,
                    onAccept = onAccept,
                    onClose = onClose,
                    closeLabel = if (forceRead) "暂不" else "关闭",
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun PrivacyConsentPanel(
    forceRead: Boolean,
    onAccept: () -> Unit,
    onClose: () -> Unit,
    closeLabel: String,
    modifier: Modifier = Modifier
) {
    val scroll = rememberScrollState()
    var reachedBottom by remember { mutableStateOf(false) }
    var secLeft by remember { mutableIntStateOf(if (forceRead) PrivacyConsent.MIN_READ_SECONDS else 0) }
    var checked by remember { mutableStateOf(!forceRead) }
    var layoutReady by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    LaunchedEffect(forceRead) {
        // 等首帧排版完成后再判断是否需要滚动，避免把初始 maxValue=0 误判为已读到底
        delay(350)
        layoutReady = true
        snapshotFlow { Triple(scroll.canScrollForward, scroll.value, scroll.maxValue) }.collect { (fwd, v, m) ->
            if (!fwd || (m > 0 && v >= m - 10)) reachedBottom = true
        }
    }
    LaunchedEffect(forceRead) {
        if (forceRead) {
            while (secLeft > 0) {
                delay(1000)
                secLeft -= 1
            }
        }
    }

    val elapsed = PrivacyConsent.MIN_READ_SECONDS - secLeft
    val canConfirm = !forceRead || PrivacyConsent.canConfirmRead(reachedBottom, elapsed, checked)
    val progress = if (reachedBottom) 1f else (scroll.value.toFloat() / scroll.maxValue.coerceAtLeast(1).toFloat()).coerceIn(0f, 0.99f)
    val reason: String = when {
        canConfirm -> "全部条件已满足，点击继续"
        !reachedBottom -> "请向下滑动读完全文（当前 ${(progress * 100).toInt()}%，到底后自动点亮下一步）"
        secLeft > 0 -> "已滑到底 ✓ · 请再细读条款，还需 ${secLeft} 秒后可确认"
        else -> "已滑到底且读满时长 ✓ · 请勾选下方确认框"
    }

    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("隐私政策与个人信息保护", fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("版本 ${PrivacyConsent.VERSION} · ${if (PrivacyConsent.isAccepted(ctx)) "已于 ${PrivacyConsent.acceptedTimeText(ctx)} 同意" else "尚未同意 · 同意后方可注册或登录邮箱账号"}",
                    fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
            }
            if (!forceRead) {
                Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable(onClick = onClose).padding(6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
            color = if (reachedBottom) Teal else Amber,
            trackColor = PaperDeep
        )
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AmberSoft).border(1.dp, Amber.copy(alpha = 0.4f), RoundedCornerShape(16.dp)).padding(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("重要：关于你的邮箱账号", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("朝夕账号使用你的邮箱地址进行注册、登录、接收 6 位邮箱验证码与找回密码。邮箱不会公开显示在排行榜，也不会用于广告推销。你可以不同意注册而选「先离线使用」，但在进行任何邮箱注册/登录前，必须先读完并同意本政策。",
                        fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = Ink)
                }
            }
            PrivacyConsent.sections.forEach { sec ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(12.dp)) {
                    Text(sec.title, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.height(5.dp))
                    Text(sec.body, fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.5.sp, color = InkSoft)
                }
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TealSoft).padding(10.dp), contentAlignment = Alignment.Center) {
                Text(if (reachedBottom) "✓ 你已滑到本政策末尾" else "—— 请继续向下滑动阅读全部六章条款 ——",
                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
            }
            Spacer(Modifier.height(2.dp))
        }

        Spacer(Modifier.height(8.dp))
        if (forceRead) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (checked) TealSoft else CardWhite)
                    .border(1.dp, if (checked) Teal else Line, RoundedCornerShape(14.dp))
                    .clickable { checked = !checked }.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = checked, onCheckedChange = { checked = it },
                    colors = CheckboxDefaults.colors(checkedColor = Teal, uncheckedColor = InkSoft)
                )
                Text("我已逐条阅读并理解《隐私政策》，知悉并同意邮箱用于注册/登录与验证码发送，同意按上述范围处理个人信息。",
                    fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink, modifier = Modifier.weight(1f).padding(end = 6.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(reason, fontFamily = Sans, fontSize = 10.sp, color = if (canConfirm) Teal else InkSoft)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(
                Modifier.weight(if (forceRead) 0.95f else 1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep)
                    .clickable(onClick = onClose).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(closeLabel, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft, maxLines = 1)
            }
            if (forceRead) {
                Box(
                    Modifier.weight(1.6f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(if (canConfirm) InkSolid else PaperDeep)
                        .clickable(enabled = canConfirm) { PrivacyConsent.accept(ctx); onAccept() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (canConfirm) "我已阅读并同意，继续" else if (secLeft > 0) "请细读（${secLeft}s）" else "未满足阅读条件",
                        fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (canConfirm) Lime else InkFaint
                    )
                }
            }
        }
    }
}
