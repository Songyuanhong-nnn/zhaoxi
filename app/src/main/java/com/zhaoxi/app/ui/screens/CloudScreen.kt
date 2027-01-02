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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.sync.BoardData
import com.zhaoxi.app.sync.CloudAuth
import com.zhaoxi.app.sync.CloudSyncExtras
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** v2.9.0：朝夕账号（邮箱登录 / 注册）+ 云排行榜（工分榜 / 使用时长榜）。 */
@Composable
fun CloudScreen(
    state: ZhaoxiState,
    firstRun: Boolean,
    onDone: () -> Unit,
    onSkip: () -> Unit,
    onClose: () -> Unit,
    onBanner: (String) -> Unit,
    onOpenAccountManager: () -> Unit = {},
    onOpenFeedback: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var loggedIn by remember { mutableStateOf(CloudAuth.hasSession(ctx)) }
    var email by remember { mutableStateOf(CloudAuth.email(ctx)) }

    // 登录 / 注册表单
    var tab by remember { mutableIntStateOf(0) } // 0 登录 1 注册 2 找回密码
    var emailIn by remember { mutableStateOf("") }
    var passIn by remember { mutableStateOf("") }
    var pass2In by remember { mutableStateOf("") }
    var codeIn by remember { mutableStateOf("") }
    var verifyId by remember { mutableStateOf("") }
    var cooldown by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("") }
    var privacyOk by remember { mutableStateOf(PrivacyConsent.isAccepted(ctx)) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var privacyForceRead by remember { mutableStateOf(true) }
    var pendingAuthAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun requirePrivacyThen(action: () -> Unit) {
        if (PrivacyConsent.isAccepted(ctx)) {
            privacyOk = true
            action()
        } else {
            pendingAuthAction = action
            privacyForceRead = true
            showPrivacyDialog = true
        }
    }

    // 已登录：账号 + 榜单
    var boardTab by remember { mutableIntStateOf(0) } // 0 工分榜 1 时长榜
    var board by remember { mutableStateOf<BoardData?>(null) }
    var boardLoading by remember { mutableStateOf(false) }
    var boardError by remember { mutableStateOf("") }
    var boardName by remember { mutableStateOf("") }

    LaunchedEffect(cooldown) {
        if (cooldown > 0) { delay(1000); cooldown -= 1 }
    }

    fun myPoints(): Long = maxOf(state.data.focus.coins.toLong(), 0L)
    fun myFocusMin(): Long = maxOf(state.data.focus.minutes.toLong(), 0L)
    fun myUsage(): Long = CloudAuth.usageSec(ctx)
    fun boardDisplayName(): String = CloudAuth.boardName(ctx).ifBlank { state.data.name }.ifBlank { "同学" }

    // 返回 Pair(是否真正发起了云端写入, 用户可读提示)；所有云端上传统一受 3 小时 1 次限制
    suspend fun syncNow(): Pair<Boolean, String> {
        if (!CloudSyncExtras.canRunCloudSyncNow(ctx)) {
            return false to ("云端同步每 3 小时最多 1 次，未重复上传；${CloudSyncExtras.remainingCloudSyncCooldownText(ctx)}")
        }
        val coins = CloudSyncExtras.syncWalletCoinsAndRank(ctx, state)
        return if (coins != null) {
            CloudSyncExtras.markCloudSyncDone(ctx)
            true to "工分已与专注页及云端排行榜同步为 $coins"
        } else {
            false to "同步未成功，请检查网络后重试"
        }
    }

    fun loadBoard() {
        if (boardLoading) return
        boardLoading = true
        boardError = ""
        scope.launch {
            try {
                board = CloudAuth.leaderboard(ctx, boardTab == 0, if (boardTab == 0) myPoints() else myUsage())
            } catch (e: Exception) {
                boardError = e.message ?: "排行榜加载失败"
            }
            boardLoading = false
        }
    }

    LaunchedEffect(loggedIn, boardTab) {
        if (loggedIn) {
            if (boardName.isBlank()) boardName = boardDisplayName()
            scope.launch {
                syncNow()
                // v2.11：把云端保存的最小资料（昵称 / 学段）回填到本机；本机已有数据不覆盖
                val remote = CloudAuth.pullProfile(ctx)
                if (remote != null) {
                    val (rn, rs) = remote
                    if (rn.isNotBlank() && (state.data.name.isBlank() || boardName.isBlank())) {
                        state.setName(CloudAuth.sanitizeNickname(rn)); boardName = state.data.name
                    }
                    if (rs.isNotBlank() && state.data.profile.stage.isBlank()) {
                        state.saveProfile(state.data.profile.copy(stage = rs.take(12)))
                    }
                }
            }
            loadBoard()
        }
    }

    Column(
        modifier = modifier.fillMaxSize().background(Paper).statusBarsPadding().navigationBarsPadding()
    ) {
        // 顶栏
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!firstRun) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable { onClose() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Rounded.ArrowBack, "返回", tint = Ink, modifier = Modifier.size(18.dp)) }
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (loggedIn) AppLang.t("朝夕账号", "Zhaoxi account") else AppLang.t("体验账号 · 登录解锁云端", "Experience account · Sign in for cloud"),
                    fontFamily = Sans, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink
                )
                Text(
                    AppLang.t("云端只存昵称、学段、累计工分与使用时长（最小化同步）；日程 / 日记 / 回忆录只保存在本机", "Cloud keeps only nickname, stage, coins and usage time (minimal sync); schedules, diary and memories stay on-device"),
                    fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft
                )
            }
        }

        Column(
            // 底部预留 BottomDock 高度，确保 Star 核验按钮等末尾内容能完整滚到悬浮底栏上方
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!loggedIn) {
                // 体验账号身份卡与云端功能受限清单（未登录时默认以体验账号在本机运行）
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(TealSoft.copy(alpha = 0.5f)).border(1.dp, Teal.copy(alpha = 0.3f), RoundedCornerShape(22.dp)).padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).clip(CircleShape).background(CardWhite), contentAlignment = Alignment.Center) { Text("🍃", fontSize = 20.sp) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(AppLang.t("当前为体验账号（本地模式）", "Experience account (local mode)"), fontFamily = Sans, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text("体验编号 ${com.zhaoxi.app.sync.GuestAccount.guestCode(ctx)} · 不写入云端身份", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("以下云端功能对体验账号受限，登录朝夕账号后解锁：", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    com.zhaoxi.app.sync.GuestPolicy.restrictedFeatures.forEach { (title, desc) ->
                        Text("· $title：$desc", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = Ink, modifier = Modifier.padding(top = 4.dp))
                    }
                    Spacer(Modifier.height(7.dp))
                    Text("体验账号照常可用：" + com.zhaoxi.app.sync.GuestPolicy.allowedFeatures.joinToString("；"), fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = com.zhaoxi.app.ui.theme.TealStrong)
                }
                // 登录 / 注册切换
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(PaperDeep).padding(3.dp)) {
                    listOf(AppLang.t("登录", "Sign in"), AppLang.t("注册", "Register"), AppLang.t("找回密码", "Reset")).forEachIndexed { i, label ->
                        val on = tab == i
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).background(if (on) InkSolid else Color.Transparent)
                                .clickable { tab = i; error = ""; hint = "" }.padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft)
                        }
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    CloudField(value = emailIn, onChange = { emailIn = it.filter { c -> !c.isWhitespace() && !c.isISOControl() }.take(80) }, label = AppLang.t("邮箱", "Email"), hint = "name@example.com", keyboard = KeyboardType.Email)
                    if (tab == 0) {
                        CloudField(value = passIn, onChange = { passIn = it.take(72) }, label = AppLang.t("密码（8–72 位，含字母和数字）", "Password (8–72, letters + digits)"), hint = "••••••••", password = true)
                    }
                    if (tab == 1 || tab == 2) {
                        CloudField(
                            value = passIn, onChange = { passIn = it.take(72) },
                            label = if (tab == 1) AppLang.t("设置密码（8–72 位，含字母和数字）", "Password (8–72, letters + digits)") else AppLang.t("新密码（8–72 位，含字母和数字）", "New password (8–72, letters + digits)"),
                            hint = "••••••••", password = true
                        )
                        CloudField(
                            value = pass2In, onChange = { pass2In = it.take(72) },
                            label = AppLang.t("再次输入密码", "Confirm password"), hint = "••••••••", password = true
                        )
                    }
                    if (tab == 1 || tab == 2) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CloudField(
                                value = codeIn, onChange = { codeIn = it.filter { c -> c.isDigit() }.take(6) },
                                label = AppLang.t("邮箱验证码", "Email code"), hint = "6 位数字", keyboard = KeyboardType.Number, modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(50))
                                    .background(if (busy || cooldown > 0) PaperDeep else InkSolid)
                                    .clickable(enabled = !busy && cooldown == 0) {
                                        requirePrivacyThen {
                                        error = ""; hint = ""
                                        busy = true
                                        scope.launch {
                                            try {
                                                val r = CloudAuth.sendOtp(ctx, emailIn, if (tab == 2) "PASSWORD_RESET" else "email")
                                                verifyId = r.verificationId
                                                cooldown = 60
                                                hint = when {
                                                    tab == 2 -> AppLang.t("如果该邮箱已注册，验证码已发送；没收到请看垃圾箱或稍后重试", "If registered, the code is on its way; check spam or retry later")
                                                    r.isExisting -> AppLang.t("这个邮箱已注册：填验证码和密码后可直接登录", "This email is registered — enter the code and password to sign in")
                                                    else -> AppLang.t("验证码已发送到邮箱（发件人可能显示 WorkBuddy / 腾讯云，属正常；没收到请看垃圾箱）", "Code sent — sender may show as WorkBuddy / Tencent Cloud; check spam if missing")
                                                }
                                            } catch (e: Exception) { error = e.message ?: "发送失败" }
                                            busy = false
                                        }
                                        }
                                    }.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    if (cooldown > 0) AppLang.t("${cooldown}s", "${cooldown}s") else AppLang.t("发验证码", "Send code"),
                                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                    color = if (busy || cooldown > 0) InkFaint else Lime
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (privacyOk) TealSoft else PaperDeep)
                            .clickable { privacyForceRead = !PrivacyConsent.isAccepted(ctx); pendingAuthAction = null; showPrivacyDialog = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = privacyOk,
                            onCheckedChange = { want ->
                                if (want && !privacyOk) { privacyForceRead = true; pendingAuthAction = null; showPrivacyDialog = true }
                            },
                            colors = CheckboxDefaults.colors(checkedColor = Teal)
                        )
                        Column(Modifier.weight(1f).padding(end = 4.dp)) {
                            Text(
                                if (privacyOk) "已阅读并同意《隐私政策》" else "请先阅读并同意《隐私政策》后才能注册 / 登录",
                                fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (privacyOk) Teal else Ink
                            )
                            Text("明确告知：你的邮箱将用于账号注册、登录、发送验证码与找回密码。点击查看全文。", fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                        }
                    }
                    if (error.isNotBlank()) Text(error, fontFamily = Sans, fontSize = 11.5.sp, color = Coral)
                    if (hint.isNotBlank()) Text(hint, fontFamily = Sans, fontSize = 11.sp, color = Teal)
                    Box(
                        modifier = Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (busy) PaperDeep else InkSolid)
                            .clickable(enabled = !busy) {
                                requirePrivacyThen {
                                error = ""; hint = ""
                                if (emailIn.isBlank() || passIn.isBlank()) { error = AppLang.t("请填写邮箱和密码", "Enter email and password"); return@requirePrivacyThen }
                                if (tab != 0 && passIn != pass2In) { error = AppLang.t("两次输入的密码不一致，请重新确认", "Passwords do not match"); return@requirePrivacyThen }
                                if (passIn.length < 8 || !Regex("[A-Za-z]").containsMatchIn(passIn) || !Regex("\\d").containsMatchIn(passIn)) {
                                    error = AppLang.t("密码需 8–72 位且同时包含字母和数字", "Password must be 8–72 chars with letters and digits"); return@requirePrivacyThen
                                }
                                if (tab != 0 && (verifyId.isBlank() || codeIn.length != 6)) { error = AppLang.t("请先获取并填写 6 位邮箱验证码", "Send and enter the 6-digit email code first"); return@requirePrivacyThen }
                                busy = true
                                scope.launch {
                                    try {
                                        when (tab) {
                                            0 -> CloudAuth.signIn(ctx, emailIn, passIn)
                                            1 -> CloudAuth.register(ctx, emailIn, codeIn, passIn, verifyId)
                                            else -> CloudAuth.resetPassword(ctx, emailIn, codeIn, verifyId, passIn)
                                        }
                                        email = CloudAuth.email(ctx)
                                        loggedIn = true
                                        passIn = ""; pass2In = ""; codeIn = ""
                                        onBanner(if (tab == 2) AppLang.t("密码已重置并登录：${email}", "Password reset & signed in: $email") else AppLang.t("已登录：${email}", "Signed in: $email"))
                                    } catch (e: Exception) { error = e.message ?: "操作失败" }
                                    busy = false
                                }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            when {
                                busy -> AppLang.t("请稍候…", "Please wait…")
                                tab == 0 -> AppLang.t("登录", "Sign in")
                                tab == 1 -> AppLang.t("注册并登录", "Register & sign in")
                                else -> AppLang.t("重置密码并登录", "Reset password & sign in")
                            },
                            fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (busy) InkFaint else Lime
                        )
                    }
                }
                if (firstRun) {
                    Box(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).clickable { onSkip() }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            AppLang.t("以体验账号继续（云端功能受限，本地功能免费）", "Continue as guest (cloud features restricted)"),
                            fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = InkSoft
                        )
                    }
                }
                // 未登录也能先查公开 Star 名单与做本人 Token 核验；真正发工分仍需登录后防重。
                StarSupportCard(state = state, onBanner = onBanner)
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(12.dp)
                ) {
                    Text("🔒 工分榜 / 使用时长榜（体验账号未参与）", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.height(4.dp))
                    Text("体验账号不上传成绩、也不展示个人云端排名；登录朝夕账号后即可查看实时榜单并自动上榜。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                }
            } else {
                // 账号卡
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(TealSoft), contentAlignment = Alignment.Center) {
                            Text("☁", fontFamily = Display, fontSize = 20.sp, color = com.zhaoxi.app.ui.theme.TealStrong)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(email.ifBlank { AppLang.t("已登录", "Signed in") }, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(AppLang.t("已同步到朝夕云端排行榜", "Synced to the Zhaoxi cloud board"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                        }
                    }
                    Text(
                        "查看《隐私政策与个人信息保护》 · 邮箱用途与数据边界",
                        fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Teal,
                        modifier = Modifier.clickable { privacyForceRead = false; showPrivacyDialog = true }.padding(top = 8.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(Modifier.weight(1.4f).clip(RoundedCornerShape(12.dp)).background(TealSoft).clickable { onOpenAccountManager() }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text("多设备与全量同步", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                        }
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(PaperDeep).clickable { onOpenFeedback() }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text("问题反馈", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        var avatarSel by remember { mutableStateOf(CloudAuth.avatarEmoji(ctx)) }
                        listOf("🐰", "🦊", "🐼", "🐨", "🦁", "🐸", "🐱", "🐥").forEach { e ->
                            Box(Modifier.size(28.dp).clip(CircleShape).background(if (avatarSel == e) LimeSoft else PaperDeep).clickable {
                                avatarSel = e; CloudAuth.setAvatarEmoji(ctx, e); scope.launch { syncNow() }
                            }, contentAlignment = Alignment.Center) { Text(e, fontFamily = Sans, fontSize = 15.sp) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    StarSupportCard(state = state, onBanner = onBanner)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CloudStat("当前工分", myPoints().toString(), Modifier.weight(1f))
                        CloudStat("专注分钟", myFocusMin().toString(), Modifier.weight(1f))
                        CloudStat("使用时长", fmtUsage(myUsage()), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = boardName, onValueChange = { boardName = it.take(16) }, singleLine = true,
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(AppLang.t("榜单昵称（最多 16 字）", "Board nickname (16 chars)"), fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
                            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 12.5.sp, color = Ink),
                            shape = RoundedCornerShape(14.dp),
                            colors = cloudFieldColors()
                        )
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (busy) PaperDeep else InkSolid).clickable(enabled = !busy) {
                                CloudAuth.setBoardName(ctx, boardName)
                                busy = true
                                scope.launch {
                                    val (_, tip) = syncNow()
                                    onBanner(tip)
                                    loadBoard()
                                    busy = false
                                }
                            }.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(AppLang.t("保存昵称", "Save"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (busy) InkFaint else Lime)
                        }
                    }
                }

                // 榜单切换
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(PaperDeep).padding(3.dp)) {
                    listOf(AppLang.t("工分榜", "Coins"), AppLang.t("使用时长榜", "Usage time")).forEachIndexed { i, label ->
                        val on = boardTab == i
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).background(if (on) InkSolid else Color.Transparent)
                                .clickable { boardTab = i; board = null; loadBoard() }.padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft)
                        }
                    }
                }

                // 榜单卡片
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            AppLang.t(if (boardTab == 0) "工分榜" else "使用时长榜", if (boardTab == 0) "Coins leaderboard" else "Usage leaderboard"),
                            fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f)
                        )
                        Box(Modifier.clip(CircleShape).background(PaperDeep).clickable { loadBoard() }.padding(7.dp)) {
                            Icon(Icons.Rounded.Refresh, AppLang.t("刷新榜单", "Refresh"), tint = InkSoft, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (boardLoading && board == null) {
                        Spacer(Modifier.height(14.dp))
                        Text(AppLang.t("正在加载榜单…", "Loading…"), fontFamily = Sans, fontSize = 12.sp, color = InkSoft)
                    }
                    if (boardError.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(boardError, fontFamily = Sans, fontSize = 11.5.sp, color = Coral)
                    }
                    val b = board
                    if (b != null) {
                        Spacer(Modifier.height(6.dp))
                        if (b.rows.isEmpty()) {
                            Text(
                                AppLang.t("还没有人上榜——完成一次专注或登入后就会出现在这里。", "No one on the board yet — earn some coins and you'll be the first."),
                                fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft, modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                        b.rows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (row.isMe) LimeSoft else Color.Transparent)
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(26.dp).clip(CircleShape)
                                        .background(when (row.rank) { 1 -> AmberSoft; 2 -> PaperDeep; 3 -> VioletSoft; else -> Paper }),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        row.rank.toString(), fontFamily = Display, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                                        color = when (row.rank) { 1 -> Amber; 2 -> InkSoft; 3 -> Violet; else -> InkFaint }
                                    )
                                }
                                Spacer(Modifier.width(9.dp))
                                Text(
                                    row.name + if (row.isMe) AppLang.t("（我）", " (me)") else "",
                                    fontFamily = Sans, fontSize = 12.5.sp, fontWeight = if (row.isMe) FontWeight.Bold else FontWeight.Medium, color = Ink,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                )
                                Text(
                                    if (boardTab == 0) AppLang.t("${row.value} 工分", "${row.value} coins") else fmtUsage(row.value),
                                    fontFamily = Display, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (row.isMe) Teal else InkSoft
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            AppLang.t(
                                "共 ${b.total} 人 · 我的名次：${if (b.myRank > 0) "#${b.myRank}" else "未上榜（先专注赚工分）"}",
                                "${b.total} people · My rank: ${if (b.myRank > 0) "#${b.myRank}" else "not ranked yet"}"
                            ),
                            fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft
                        )
                    }
                }

                // 操作按钮
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(16.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(16.dp))
                            .clickable {
                                busy = true
                                scope.launch {
                                    val (_, tip) = syncNow()
                                    loadBoard()
                                    onBanner(tip)
                                    busy = false
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) { Text(AppLang.t("刷新并同步", "Refresh & sync"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
                    Box(
                        Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(16.dp)).background(PaperDeep)
                            .clickable(enabled = !busy) {
                                scope.launch {
                                    CloudAuth.signOut(ctx)
                                    loggedIn = false; board = null; error = ""; hint = ""; passIn = ""; codeIn = ""
                                    onBanner(AppLang.t("已退出登录（本地数据不受影响）", "Signed out — local data untouched"))
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) { Text(AppLang.t("退出登录", "Sign out"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Coral) }
                }
                if (firstRun) {
                    Box(
                        Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(18.dp)).background(InkSolid).clickable { onDone() },
                        contentAlignment = Alignment.Center
                    ) { Text(AppLang.t("进入朝夕", "Enter Zhaoxi"), fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Lime) }
                }
            }
        }
    }
    if (showPrivacyDialog) {
        PrivacyConsentDialog(
            forceRead = privacyForceRead,
            onAccept = {
                privacyOk = true
                showPrivacyDialog = false
                val act = pendingAuthAction
                pendingAuthAction = null
                act?.invoke()
            },
            onClose = {
                showPrivacyDialog = false
                pendingAuthAction = null
            }
        )
    }
}

private fun fmtUsage(sec: Long): String {
    val s = maxOf(0L, sec)
    val h = s / 3600
    val m = (s % 3600) / 60
    return when {
        h > 0 -> "${h}h${m}m"
        m > 0 -> "${m}m"
        else -> "${s}s"
    }
}

@Composable
private fun cloudFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Ink, unfocusedTextColor = Ink,
    focusedContainerColor = Paper, unfocusedContainerColor = Paper,
    focusedBorderColor = Ink, unfocusedBorderColor = Line,
    cursorColor = Coral, focusedLabelColor = Ink, unfocusedLabelColor = InkSoft
)

@Composable
private fun CloudField(
    value: String, onChange: (String) -> Unit, label: String, hint: String,
    keyboard: KeyboardType = KeyboardType.Text, password: Boolean = false, modifier: Modifier = Modifier
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, modifier = modifier.fillMaxWidth(),
        label = { Text(label, fontFamily = Sans, fontSize = 11.sp) },
        placeholder = { Text(hint, fontFamily = Sans, fontSize = 11.5.sp, color = InkFaint) },
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink),
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (password && !visible) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        trailingIcon = if (password) {
            {
                Box(
                    Modifier.clip(RoundedCornerShape(50)).clickable { visible = !visible }.padding(horizontal = 9.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) { Text(if (visible) AppLang.t("隐藏", "Hide") else AppLang.t("显示", "Show"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal) }
            }
        } else null,
        colors = cloudFieldColors()
    )
}

@Composable
private fun CloudStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(Paper).padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontFamily = Display, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
        Text(label, fontFamily = Sans, fontSize = 9.sp, color = InkFaint, maxLines = 1)
    }
}
