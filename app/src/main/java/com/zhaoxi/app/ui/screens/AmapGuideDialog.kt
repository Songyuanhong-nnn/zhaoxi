package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.ui.components.Text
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
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class AmapTestResult(val ok: Boolean, val message: String, val infocode: String = "")

/** 在线验证高德 Web 服务 Key，并把高德英文/代码错误翻译成小白能照做的修改步骤。 */
suspend fun testAmapKey(rawKey: String): AmapTestResult = withContext(Dispatchers.IO) {
    val key = rawKey.trim()
    if (key.length !in 24..40 || key.any { it.isWhitespace() }) {
        return@withContext AmapTestResult(false, "Key 长度看起来不对（高德 Web Key 通常 32 位，无空格）。请回控制台点 Key 右侧「复制」，不要手抄。")
    }
    try {
        val u = "https://restapi.amap.com/v3/geocode/geo?address=" + URLEncoder.encode("江苏省南京市玄武区", "UTF-8") + "&key=" + URLEncoder.encode(key, "UTF-8")
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        c.disconnect()
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return@withContext AmapTestResult(false, "网络返回异常（HTTP $code）")
        if (o.optString("status") == "1") {
            val loc = o.optJSONArray("geocodes")?.optJSONObject(0)?.optString("location").orEmpty()
            AmapTestResult(true, "验证成功！已经能查到玄武区坐标（$loc）。餐厅搜索和通勤时间会自动使用这把 Key。", "OK")
        } else {
            val info = o.optString("info", "UNKNOWN")
            val ic = o.optString("infocode", "")
            val hint = when (ic) {
                "10001" -> "Key 不正确：最常见是建 Key 时「服务平台」选成了 Android / iOS / JS，而这里只认 Web服务。请回第 3 步重加一个服务平台 = Web服务 的 Key。"
                "10003", "10044" -> "当日免费调用额度用完了。可在控制台「用量管理」看今天用了多少，明天 0 点恢复。"
                "10004", "10012", "10005" -> "Key 没有权限或该服务未开通：确认是「Web服务」类型 Key，并在控制台应用下勾选了地理编码、地点搜索、路径规划权限。"
                "10002" -> "IP 白名单拦截：手机流量 / Wi-Fi 的 IP 天天变，回第 3 步把 IP 白名单清空。"
                "20000", "20001" -> "请求参数有误或 Key 平台类型不匹配。请重新建一把服务平台选 Web服务的 Key。"
                else -> "高德返回：$info（代码 $ic）。优先检查服务平台是不是 Web服务、IP 白名单是否留空。"
            }
            AmapTestResult(false, hint, ic)
        }
    } catch (e: Exception) {
        AmapTestResult(false, "连不上高德服务器（${e.message?.take(40) ?: "网络超时"}）。请确认手机有网后重试。")
    }
}

/**
 * 高德 Key 零基础引导式教程：每一步都有大白话解释、模拟界面提示、直达网页和完成勾选。
 */
@Composable
fun AmapGuideDialog(onClose: () -> Unit, onKeySaved: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("zhaoxi_amap_guide", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var savedKey by remember { mutableStateOf(prefs.getString("amap_key_guide", foodPrefsKey(ctx)).orEmpty()) }
    var stepDone by remember { mutableStateOf(prefs.getStringSet("done_steps", emptySet()).orEmpty().mapNotNull { s -> s.toIntOrNull() }.toSet()) }
    var testing by remember { mutableStateOf(false) }
    var testRes by remember { mutableStateOf<AmapTestResult?>(null) }
    var showPassword by remember { mutableStateOf(false) }

    fun open(url: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    fun toggleDone(n: Int) {
        stepDone = if (n in stepDone) stepDone - n else stepDone + n
        prefs.edit().putStringSet("done_steps", stepDone.map { it.toString() }.toSet()).apply()
    }
    fun persistKey(k: String) {
        val clean = k.trim()
        savedKey = clean
        ctx.getSharedPreferences("zhaoxi_food", Context.MODE_PRIVATE).edit().putString("amap_key", clean).apply()
        prefs.edit().putString("amap_key_guide", clean).apply()
    }

    AnimatedAppDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Paper).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.ArrowBack, "返回", tint = Ink, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("高德 Key 申请 · 零基础一步一步来", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("已完成 ${stepDone.size}/5 步 · 在电脑浏览器上操作更宽敞，手机也能做", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
            }
            Box(Modifier.fillMaxWidth().height(4.dp).background(PaperDeep)) {
                Box(Modifier.fillMaxWidth(stepDone.size / 5f).height(4.dp).background(Teal))
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

                GuideStepCard(1, "先搞懂：API 和 Key 是什么？（30 秒）", 1 in stepDone, { toggleDone(1) }) {
                    Text("· API 就是「高德地图提供给别的 App 查询数据的数据窗口」：朝夕把地址发给高德，高德把餐厅列表或路程分钟数回给我们。\n· Key 就是「这串数据窗口的通行证」：一串字母数字，证明是你这个开发者在使用。\n· 我们只需要在网页后台点鼠标拿一把 Key，不需要装软件、不需要编程、不用买服务器。",
                        fontFamily = Sans, fontSize = 12.sp, lineHeight = 19.sp, color = Ink)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AmberSoft).padding(10.dp)) {
                        Text("⚠ 最重要的一句：朝夕用的是「Web服务」Key，不是「Android 平台」也不是「JS API」。选错平台是 90% 人失败的原因。", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 17.sp, color = Ink)
                    }
                    GuideLinkBtn("打开高德开放平台官网（先看一眼页面长什么样）", "https://lbs.amap.com/", ::open)
                }

                GuideStepCard(2, "注册账号并完成个人实名认证", 2 in stepDone, { toggleDone(2) }) {
                    Text("1. 点下面蓝色按钮打开官网，点右上角「注册 / 登录」，可用手机号注册。\n2. 按页面提示做「个人开发者认证」：填写真实姓名和身份证号、手机验证码（只做开发者身份核验，朝夕 App 看不到也拿不到你的身份证）。",
                        fontFamily = Sans, fontSize = 12.sp, lineHeight = 19.sp, color = Ink)
                    GuideLinkBtn("去登录 / 注册并做实名认证", "https://console.amap.com/dev/id/choose", ::open)
                    Text("已完成实名的话直接打勾第 2 步 →", fontFamily = Sans, fontSize = 10.sp, color = Teal)
                }

                GuideStepCard(3, "创建应用（给 Key 找个文件夹）", 3 in stepDone, { toggleDone(3) }) {
                    Text("打开控制台「应用管理」，在「我的应用」右侧点蓝色按钮「创建新应用」：\n· 应用名称：随便填好认的名字，例如  朝夕生活助手\n· 应用类型：下拉随便选一个接近的，如「工具」或「生活服务」，不影响使用",
                        fontFamily = Sans, fontSize = 12.sp, lineHeight = 19.sp, color = Ink)
                    Spacer(Modifier.height(8.dp))
                    FakeConsoleBox {
                        FakeButton("＋ 创建新应用（点这里）", blue = true)
                        Text("应用名称：[ 朝夕生活助手          ]     应用类型：[ 工具 ▼ ]", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, modifier = Modifier.padding(top = 6.dp))
                    }
                    GuideLinkBtn("直达控制台「应用管理 / Key 管理」", "https://console.amap.com/dev/key/app", ::open)
                }

                GuideStepCard(4, "添加 Key：平台一定选「Web服务」", 4 in stepDone, { toggleDone(4) }) {
                    Text("在刚建好的那一行应用里，点右侧「添加 Key」（有的页面在应用详情里）。弹窗里只填下面 3 项：\n① Key 名称：填  朝夕餐厅与通勤\n② 服务平台：点开下拉框，选「Web服务」（不要选 Android、iOS、Web端(JS API)）\n③ IP 白名单：留空，一个字都不填！（手机 IP 会变，填了反而连不上）\n勾上「我已阅读并同意」，点「提交」。",
                        fontFamily = Sans, fontSize = 12.sp, lineHeight = 19.sp, color = Ink)
                    Spacer(Modifier.height(8.dp))
                    FakeConsoleBox {
                        Text("添加 Key", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text("Key 名称    [ 朝夕餐厅与通勤       ]", fontFamily = Sans, fontSize = 11.sp, color = InkSoft, modifier = Modifier.padding(top = 6.dp))
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("服务平台    [ Web服务  ▼ ]", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Spacer(Modifier.width(6.dp))
                            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Lime).padding(horizontal = 6.dp, vertical = 2.dp)) { Text("← 选这个！", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.OnLime) }
                        }
                        Text("IP 白名单   [ （留空）             ]", fontFamily = Sans, fontSize = 11.sp, color = InkSoft, modifier = Modifier.padding(top = 4.dp))
                        Spacer(Modifier.height(6.dp))
                        FakeButton("提 交", blue = true)
                    }
                    Text("提交后在应用下面会多出一行：Key 值旁边有个「复制」按钮，点一下复制那串字符。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Teal)
                    GuideLinkBtn("再去打开 Key 管理页复制 Key", "https://console.amap.com/dev/key/app", ::open)
                }

                GuideStepCard(5, "粘贴回来 → 在线测试 → 保存", 5 in stepDone, { toggleDone(5) }) {
                    Text("把刚才复制的 Key 粘贴到下面框里（自动去空格），点「测试 Key 能不能用」。测试会真实请求一次高德地理编码，通过后自动存到本机。", fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 18.sp, color = InkSoft)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = savedKey, onValueChange = { savedKey = it.trim().take(64) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = if (showPassword) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        placeholder = { Text("粘贴 32 位 Web服务 Key", fontFamily = Sans, fontSize = 12.sp, color = InkFaint) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink),
                        shape = RoundedCornerShape(14.dp),
                        trailingIcon = { Text(if (showPassword) "隐藏" else "看", fontFamily = Sans, fontSize = 11.sp, color = Teal, modifier = Modifier.clickable { showPassword = !showPassword }.padding(6.dp)) },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1.3f).clip(RoundedCornerShape(50)).background(if (testing) PaperDeep else InkSolid).clickable(enabled = !testing) {
                            testing = true; testRes = null
                            scope.launch {
                                val r = testAmapKey(savedKey)
                                testRes = r
                                if (r.ok) {
                                    persistKey(savedKey)
                                    onKeySaved(savedKey)
                                    stepDone = stepDone + 5; prefs.edit().putStringSet("done_steps", stepDone.map { it.toString() }.toSet()).apply()
                                }
                                testing = false
                            }
                        }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(if (testing) "正在问高德…" else "测试并保存 Key", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (testing) InkFaint else Lime)
                        }
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(PaperDeep).clickable {
                            if (savedKey.isNotBlank()) { persistKey(savedKey); onKeySaved(savedKey.trim()); testRes = AmapTestResult(true, "已先保存到本机（未在线测试）。如果查餐厅或通勤时报错，再回来点「测试并保存」。", "SAVED") }
                        }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text("先直接保存", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                    }
                    testRes?.let { r ->
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (r.ok) TealSoft else CoralSoft).padding(10.dp)) {
                            Text((if (r.ok) "✅ " else "❌ ") + r.message, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 18.sp, color = Ink)
                        }
                    }
                }

                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("常见问题速查（出错代码对照）", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                    listOf(
                        "10001 / INVALID_USER_KEY" to "Key 选错平台或复制漏字符：必须是 Web服务 Key，点复制不要手敲。",
                        "10002" to "填了 IP 白名单：回后台把白名单里的 IP 全删掉，留空保存。",
                        "10003 / 10044" to "当日免费额度用完：个人开发者每日有免费额度，具体剩余看高德控制台「用量管理」，第二天重置。",
                        "10012 / 10004" to "服务没权限：确认是 Web服务 Key，并在应用里开启地点搜索、路径规划、地理编码。"
                    ).forEach { (code, fix) ->
                        Text(code, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Coral)
                        Text(fix, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("隐私与花费：Key 只存在这台手机的本地设置里，不上传朝夕服务器；通勤和餐厅查询直接从你的手机发给高德。高德免费配额政策可能调整，具体以官方「流量/配额」页面为准，可在额度页随时查看。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkFaint)
                    GuideLinkBtn("高德官方配额与流量说明", "https://lbs.amap.com/api/webservice/guide/tools/flowlevel", ::open)
                    GuideLinkBtn("高德定价与免费额度说明", "https://lbs.amap.com/upgrade#price", ::open)
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

private fun foodPrefsKey(ctx: Context): String = ctx.getSharedPreferences("zhaoxi_food", Context.MODE_PRIVATE).getString("amap_key", "").orEmpty()

@Composable
private fun GuideStepCard(num: Int, title: String, done: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.2.dp, if (done) Teal else Line, RoundedCornerShape(24.dp)).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = onToggle)) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(if (done) Teal else PaperDeep), contentAlignment = Alignment.Center) {
                if (done) Icon(Icons.Rounded.Check, "已完成", tint = Color.White, modifier = Modifier.size(16.dp))
                else Text("$num", fontFamily = Display, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            Spacer(Modifier.width(9.dp))
            Text(title, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            Text(if (done) "已完成 ✓" else "点勾完成", fontFamily = Sans, fontSize = 10.sp, color = if (done) Teal else InkFaint)
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun FakeConsoleBox(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(12.dp)).padding(10.dp)) { content() }
}

@Composable
private fun FakeButton(label: String, blue: Boolean) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(if (blue) Color(0xFF2F6BFF) else PaperDeep).padding(horizontal = 10.dp, vertical = 5.dp)) {
        Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (blue) Color.White else Ink)
    }
}

@Composable
private fun GuideLinkBtn(label: String, url: String, open: (String) -> Unit) {
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).border(1.dp, Teal.copy(alpha = 0.35f), RoundedCornerShape(14.dp)).clickable { open(url) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔗", fontFamily = Sans, fontSize = 13.sp)
            Spacer(Modifier.width(6.dp))
            Text(label, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong, modifier = Modifier.weight(1f))
            Text("↗", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
        }
    }
}
