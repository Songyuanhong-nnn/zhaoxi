package com.zhaoxi.app.ui.screens

import android.content.Context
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.sync.CloudAuth
import com.zhaoxi.app.sync.GitHubStarVerifier
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.CoralSoft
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

/**
 * Star 核验面板：
 * - 「查询用户名是否 Star」只做公开名单查询，不发奖励；
 * - 「本人核验并领 +20」用临时 GitHub Token 向 api.github.com 验证本人 + 已 Star，Token 不保存；
 * - 云端 RPC 对 github_id 和朝夕账号各做一次唯一约束。
 */
@Composable
fun StarSupportCard(state: ZhaoxiState, onBanner: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("zhaoxi_cloud", Context.MODE_PRIVATE) }
    var githubLogin by remember { mutableStateOf(prefs.getString("star_github_login", "").orEmpty()) }
    // Token 只用普通 remember（不进 Bundle / 存档），验证后立刻清空
    var tokenInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("点「去 Star」打开仓库点亮右上角 ★，回来后再核验。未登录也可以先查用户名是否已 Star。") }
    var statusGood by remember { mutableStateOf(false) }
    var claimState by remember { mutableStateOf<GitHubStarVerifier.StarCheck?>(null) }
    var claimedGithubLogin by remember { mutableStateOf(CloudAuth.readSession(ctx)?.let { prefs.getString("star_claimed_login", "").orEmpty() } ?: "") }
    var pendingRecheck by remember { mutableStateOf(false) }

    fun openUrl(u: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } }

    // 当前版本暂时禁用点 Star 支持入口（非 const 运行期开关，下方原实现完整保留在代码与安装包中供后续恢复）
    if (!com.zhaoxi.app.data.ExternalEntrySwitch.enabled(ctx)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⭐ 支持项目", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkSoft, modifier = Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text("敬请期待", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                }
            }
        }
        return
    }

    LaunchedEffect(Unit) {
        val prev = prefs.getString("star_claimed_login", "").orEmpty()
        if (prev.isNotBlank()) { claimedGithubLogin = prev; statusText = "本账号已通过本人核验领取过 @$prev 的 Star 奖励（每个 GitHub 账号与每个朝夕账号各限一次）"; statusGood = true }
        if (CloudAuth.hasSession(ctx)) {
            CloudAuth.myStarClaim(ctx)?.let { c ->
                claimedGithubLogin = c.login
                prefs.edit().putString("star_claimed_login", c.login).apply()
                statusText = "云端记录显示本账号已为 @$c.login 领过 Star 奖励。"
                statusGood = true
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, pendingRecheck) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingRecheck) {
                pendingRecheck = false
                val login = githubLogin.trim()
                if (GitHubStarVerifier.validLogin(login)) {
                    busy = true
                    scope.launch {
                        val r = GitHubStarVerifier.checkByUsername(login)
                        busy = false; statusGood = r.starred
                        statusText = r.message + (if (r.starred) " 接下来请完成本人 Token 核验领取工分。" else "")
                        onBanner(if (r.starred) "查到 @$login 已 Star ✅" else "还没查到 Star")
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("⭐ 支持项目 · Star 核验 +20 工分", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                pendingRecheck = true
                openUrl(GitHubStarVerifier.HTML_URL)
            }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text("去 Star ↗", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }

        Text("① 公开查询（读取该用户名公开的 Star 列表，不证明本人身份、不发奖励）", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = githubLogin, onValueChange = { githubLogin = it.trim().take(39); prefs.edit().putString("star_github_login", githubLogin).apply() },
                modifier = Modifier.weight(1f), singleLine = true,
                placeholder = { Text("GitHub 用户名，如 octocat", fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 12.sp, color = Ink),
                shape = RoundedCornerShape(12.dp), colors = starFieldColors()
            )
            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (busy) PaperDeep else TealSoft).clickable(enabled = !busy) {
                busy = true
                scope.launch { val r = GitHubStarVerifier.checkByUsername(githubLogin); busy = false; statusGood = r.starred; statusText = r.message }
            }.padding(horizontal = 10.dp, vertical = 12.dp)) {
                Text(if (busy) "查中" else "查 Star", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
            }
        }

        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (statusGood) TealSoft else PaperDeep).padding(9.dp)) {
            Text(statusText, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = Ink)
        }

        Text("② 本人核验领工分（验证「这个 GitHub 账号真是你的」且已 Star）", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal)
        Text("点下方按钮会打开 GitHub 官方建 Token 页面，已帮你预勾 public_repo 权限（只用于读公开账号和 Star 状态）。Expiration 选 7 days → 底部 Generate token → 复制 ghp_ 开头的字符串粘贴到这里。\nToken 只在本次验证请求里发给 api.github.com，绝不保存、绝不写日志，核验完输入框立即清空；用完你也可以去 GitHub 点 Revoke 撤销。",
            fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(TealSoft).clickable {
                openUrl("https://github.com/settings/tokens/new?scopes=public_repo&description=Zhaoxi-Star-Verify-Only")
            }.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Text("① 去建临时 Token（已预选权限）", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong, maxLines = 1)
            }
            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(PaperDeep).clickable { openUrl("https://github.com/settings/tokens") }.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Text("撤销 Token", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
            }
        }
        OutlinedTextField(
            value = tokenInput, onValueChange = { tokenInput = it.take(255) },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            visualTransformation = if (showToken) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
            placeholder = { Text("粘贴 ghp_...（核验后立即清空，不保存）", fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 12.sp, color = Ink),
            shape = RoundedCornerShape(12.dp), colors = starFieldColors(),
            trailingIcon = { Text(if (showToken) "藏" else "看", fontFamily = Sans, fontSize = 10.sp, color = Teal, modifier = Modifier.clickable { showToken = !showToken }.padding(6.dp)) }
        )
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(if (busy || claimedGithubLogin.isNotBlank()) PaperDeep else InkSolid).clickable(enabled = !busy) {
                if (claimedGithubLogin.isNotBlank()) { onBanner("已经领过了（@$claimedGithubLogin）"); return@clickable }
                val t = tokenInput
                tokenInput = "" // 先清输入框，避免页面停留或后台切换时留在界面上
                busy = true; statusText = "正在向 GitHub 核对身份和 Star 状态…"; statusGood = false
                scope.launch {
                    val r = GitHubStarVerifier.checkByToken(t)
                    claimState = if (r.starred && r.identityVerified) r else null
                    if (!r.starred || !r.identityVerified) {
                        busy = false; statusGood = false; statusText = r.message; return@launch
                    }
                    if (!CloudAuth.hasSession(ctx)) {
                        busy = false
                        statusGood = true
                        statusText = "已确认 @${r.login} 已 Star！领取工分需要先登录朝夕账号（用来防同一人反复刷奖励）。请先在上方登录，或点此重试。"
                        return@launch
                    }
                    finishClaim(r, ctx, state, prefs) { grantedMsg, ok, login ->
                        busy = false; statusGood = ok; statusText = grantedMsg
                        if (ok) claimedGithubLogin = login
                        onBanner(grantedMsg.take(40))
                    }
                }
            }.padding(vertical = 10.dp), contentAlignment = Alignment.Center
        ) {
            Text(
                when { busy -> "核验 / 领取中…"; claimedGithubLogin.isNotBlank() -> "已领取（@$claimedGithubLogin）"; else -> "② 本人核验并领 +20 工分" },
                fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (busy || claimedGithubLogin.isNotBlank()) InkSoft else Lime
            )
        }
        // 已确认 Star 但当时未登录的场景，登录后可直接重试领取（本次页面会话内保留已核验结果）
        claimState?.takeIf { claimedGithubLogin.isBlank() }?.let { r ->
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(TealSoft).clickable(enabled = !busy) {
                if (!CloudAuth.hasSession(ctx)) { onBanner("请先登录朝夕账号再领"); return@clickable }
                busy = true
                scope.launch {
                    finishClaim(r, ctx, state, prefs) { grantedMsg, ok, login ->
                        busy = false; statusGood = ok; statusText = grantedMsg
                        if (ok) claimedGithubLogin = login
                    }
                }
            }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                Text("已核验 @${r.login} · 点此重试写入工分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
            }
        }
        Text("防刷边界：公开查询任何人都能查，所以领奖励不走公开查询；Token 核验由 GitHub 官方接口确认身份，再由云端对 GitHub 数字 ID 与朝夕账号各去重一次。严格意义上的商业化防伪造（如现金返利）还需自建 GitHub OAuth 后端签名发奖，本 App 工分仅用于小镇道具与打卡。", fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 14.sp, color = InkFaint)
    }
}

private suspend fun finishClaim(
    r: GitHubStarVerifier.StarCheck, ctx: android.content.Context, state: ZhaoxiState,
    prefs: android.content.SharedPreferences, done: (String, Boolean, String) -> Unit
) {
    val res = CloudAuth.claimStarReward(ctx, r.githubId, r.login)
    when (res.reason) {
        "ok" -> {
            state.addTownCoins(20)
            prefs.edit().putString("star_claimed_login", r.login).apply()
            done("本人核验通过！感谢 @${r.login} 的 Star，工分 +20。", true, r.login)
        }
        "already_yours" -> {
            prefs.edit().putString("star_claimed_login", r.login).apply()
            done("这个 GitHub 账号与朝夕账号之前已经领过这份奖励啦。", false, r.login)
        }
        "github_used" -> done("GitHub 账号 @${r.login} 已经在别的朝夕账号领过奖励了（一个 GitHub 账号全服只发一次）。", false, r.login)
        "account_used" -> done("你的这个朝夕账号已经领过 Star 工分（每个朝夕账号限一次）。", false, r.login)
        else -> done("云端防重复登记暂时没连上（${res.reason}），本次未发分，请网络好后点「重试写入工分」。", false, r.login)
    }
}

@Composable
private fun starFieldColors() = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
    focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite, cursorColor = Teal
)
