package com.zhaoxi.app.sync

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** v2.9.0：朝夕云服务（WorkBuddy Cloud Service）客户端 —— 邮箱账号 + 工分榜 / 使用时长榜。 */
class CloudException(message: String) : Exception(message)

data class CloudSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long,
    val userId: String,
    val email: String,
    val name: String
)

data class OtpStart(val verificationId: String, val isExisting: Boolean)
data class BoardRow(val rank: Int, val name: String, val value: Long, val isMe: Boolean)
data class BoardData(val rows: List<BoardRow>, val total: Int, val myRank: Int, val myValue: Long)
data class FoodStat(val dish: String, val avg: Double, val count: Int)

object CloudAuth {
    // 仅允许 HTTPS，固定官方域名；任何明文或第三方域名都拒绝（防中间人降级）
    private const val ENDPOINT = "https://zhaoxi-rank.app.workbuddy.host"
    init {
        require(ENDPOINT.startsWith("https://") && ENDPOINT.endsWith("workbuddy.host")) { "Cloud endpoint must be HTTPS" }
    }
    private const val KEY = "wbpk_g9yriTgGrA7Jtb3x2ceIq6_ohio1IeMhkQ46C8obOrVqrSxm8BTEoGX"
    private const val AUTH = "$ENDPOINT/.cloud/auth"
    private const val DB = "$ENDPOINT/.cloud/database/rest"
    private const val TABLE = "rank_scores"
    private const val PREFS = "zhaoxi_cloud"
    private const val K_AT = "access_token"
    private const val K_RT = "refresh_token"
    private const val K_EXP = "expires_at"
    private const val K_UID = "user_id"
    private const val K_EMAIL = "email"
    private const val K_NAME = "user_name"
    private const val K_SKIP = "login_skipped"
    private const val K_LAST_REFRESH = "last_refresh_at"
    private val refreshLock = Any()
    private const val K_USAGE = "usage_sec"
    private const val K_BOARD_NAME = "board_name"

    private class Resp(val code: Int, val body: String, val headers: Map<String, String>)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun req(
        method: String, url: String, token: String?, body: JSONObject?,
        extra: Map<String, String> = emptyMap()
    ): Resp {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("x-wb-webapp-access-key", KEY)
            if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            extra.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val headers = HashMap<String, String>()
            conn.headerFields?.forEach { (k, v) -> if (k != null) headers[k.lowercase(Locale.US)] = v.joinToString(",") }
            return Resp(code, text, headers)
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun isoNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    private fun errText(r: Resp): String {
        val body = runCatching { JSONObject(r.body) }.getOrNull()
        val code = body?.optString("error").orEmpty() + " " + body?.optString("code").orEmpty()
        val desc = body?.optString("error_description").orEmpty().ifBlank { body?.optString("message").orEmpty() }.ifBlank { body?.optString("msg").orEmpty() }
        val all = (code + " " + desc).lowercase(Locale.US)
        return when {
            r.code == 401 || "unauthenticated" in all -> "登录已过期，请重新登录"
            "invalid_username_or_password" in all || "invalid_grant" in all || "invalid_credentials" in all -> "邮箱或密码不对"
            "verification" in all && ("invalid" in all || "expired" in all || "incorrect" in all) -> "验证码不对或已过期"
            "rate" in all || "too many" in all || "frequen" in all -> "操作太频繁了，稍后再试"
            "already" in all && "exist" in all -> "这个邮箱已经注册过，直接登录即可"
            desc.isNotBlank() -> desc
            else -> "云服务开小差了（HTTP ${r.code}）"
        }
    }

    private fun parseSession(o: JSONObject, emailFallback: String = ""): CloudSession {
        val at = o.optString("access_token").ifBlank { o.optString("accessToken") }
        if (at.isBlank()) throw CloudException("云服务返回不完整，请重试")
        val rt = o.optString("refresh_token").ifBlank { o.optString("refreshToken") }
        val expIn = if (o.has("expires_in")) o.optLong("expires_in", 3600) else 3600L
        // 部分认证服务把用户资料放在 user 对象内，刷新响应也可能不带 user 字段（由调用方回退旧值）
        val userObj = o.optJSONObject("user")
        val meta = o.optJSONObject("user_metadata") ?: userObj?.optJSONObject("user_metadata")
        val uid = o.optString("sub").ifBlank { o.optString("uid") }.ifBlank { o.optString("id") }.ifBlank { userObj?.optString("id").orEmpty() }
        val email = o.optString("email").ifBlank { meta?.optString("email").orEmpty() }.ifBlank { userObj?.optString("email").orEmpty() }.ifBlank { emailFallback }
        val name = o.optString("name").ifBlank { meta?.optString("name").orEmpty() }.ifBlank { userObj?.optString("name").orEmpty() }
        return CloudSession(at, rt, System.currentTimeMillis() + expIn * 1000, uid, email, name)
    }

    /** 会话落盘使用同步 commit()，避免刚轮换 refresh_token 进程即被系统杀死导致磁盘仍是旧令牌。 */
    private fun save(ctx: Context, s: CloudSession) {
        prefs(ctx).edit()
            .putString(K_AT, s.accessToken).putString(K_RT, s.refreshToken).putLong(K_EXP, s.expiresAt)
            .putString(K_UID, s.userId).putString(K_EMAIL, s.email).putString(K_NAME, s.name)
            .putLong(K_LAST_REFRESH, System.currentTimeMillis())
            .commit()
        runCatching { SessionKeepAlive.schedule(ctx) }
    }

    fun readSession(ctx: Context): CloudSession? {
        val p = prefs(ctx)
        val at = p.getString(K_AT, null) ?: return null
        if (at.isBlank()) return null
        return CloudSession(
            at, p.getString(K_RT, "").orEmpty(), p.getLong(K_EXP, 0L),
            p.getString(K_UID, "").orEmpty(), p.getString(K_EMAIL, "").orEmpty(), p.getString(K_NAME, "").orEmpty()
        )
    }

    fun hasSession(ctx: Context): Boolean = !readSession(ctx)?.accessToken.isNullOrBlank()
    fun email(ctx: Context): String = prefs(ctx).getString(K_EMAIL, "").orEmpty()

    fun skipped(ctx: Context): Boolean = prefs(ctx).getBoolean(K_SKIP, false)
    fun avatarEmoji(ctx: Context): String = prefs(ctx).getString("avatar_emoji", "") ?: ""
    fun setAvatarEmoji(ctx: Context, e: String) { prefs(ctx).edit().putString("avatar_emoji", e.take(4)).apply() }
    fun setSkipped(ctx: Context, v: Boolean) { prefs(ctx).edit().putBoolean(K_SKIP, v).apply() }

    fun clearSession(ctx: Context) {
        prefs(ctx).edit().remove(K_AT).remove(K_RT).remove(K_EXP).remove(K_UID).remove(K_EMAIL).remove(K_NAME).remove(K_LAST_REFRESH).commit()
    }

    fun boardName(ctx: Context): String = prefs(ctx).getString(K_BOARD_NAME, "").orEmpty()
    fun setBoardName(ctx: Context, name: String) { prefs(ctx).edit().putString(K_BOARD_NAME, name.trim().take(16)).apply() }

    fun usageSec(ctx: Context): Long = prefs(ctx).getLong(K_USAGE, 0L)
    fun addUsage(ctx: Context, sec: Long) {
        if (sec <= 0) return
        val p = prefs(ctx)
        p.edit().putLong(K_USAGE, p.getLong(K_USAGE, 0L) + sec).apply()
    }

    private enum class RefreshResult { SUCCESS, INVALID_GRANT, TRANSIENT_FAILURE }

    private fun refreshOnce(ctx: Context, old: CloudSession): RefreshResult {
        val r = runCatching {
            req("POST", "$AUTH/v1/token", null, JSONObject().apply {
                put("grant_type", "refresh_token"); put("refresh_token", old.refreshToken)
            })
        }.getOrNull() ?: return RefreshResult.TRANSIENT_FAILURE
        if (r.code in 200..299) {
            val fresh = runCatching { parseSession(JSONObject(r.body), old.email) }.getOrNull() ?: return RefreshResult.TRANSIENT_FAILURE
            // 关键保护：刷新接口若不返回新 refresh_token（非轮换模式）或 user.id，必须保留旧值，绝不覆盖成空串！
            val merged = fresh.copy(
                refreshToken = fresh.refreshToken.ifBlank { old.refreshToken },
                userId = fresh.userId.ifBlank { old.userId },
                email = fresh.email.ifBlank { old.email },
                name = fresh.name.ifBlank { old.name }
            )
            save(ctx, merged)
            return RefreshResult.SUCCESS
        }
        if (r.code == 401 || r.code == 400) {
            val b = runCatching { JSONObject(r.body) }.getOrNull()
            val err = ((b?.optString("error") ?: "") + " " + (b?.optString("error_description") ?: "") + " " + b?.optString("code").orEmpty()).lowercase(Locale.US)
            if ("invalid_grant" in err || "invalid_token" in err || "refresh_token" in err) return RefreshResult.INVALID_GRANT
        }
        // 5xx / 429 / 超时等一律视为临时失败，绝不清除本地登录
        return RefreshResult.TRANSIENT_FAILURE
    }

    /**
     * 执行一次 refresh token 续期；使用全局互斥锁 + 双检防止多线程并发拿同一 refresh_token 去刷新导致「旧令牌已作废」误判登出。
     * 只有连续两次被服务端明确判 invalid_grant（间隔 1.5s）才清除本地会话；网络异常一律不清除。
     */
    private fun tryRefresh(ctx: Context, expectedAccessToken: String? = null): Boolean {
        synchronized(refreshLock) {
            val s = readSession(ctx) ?: return false
            if (expectedAccessToken != null && s.accessToken != expectedAccessToken) {
                // 另一线程已完成刷新并写入新令牌，直接复用结果
                return true
            }
            if (s.refreshToken.isBlank()) return false
            when (val first = refreshOnce(ctx, s)) {
                RefreshResult.SUCCESS -> return true
                RefreshResult.TRANSIENT_FAILURE -> return false
                RefreshResult.INVALID_GRANT -> {
                    Thread.sleep(1500L)
                    // 再次确认期间没有别的线程把会话清掉或换掉
                    val cur = readSession(ctx) ?: return false
                    return when (refreshOnce(ctx, cur)) {
                        RefreshResult.SUCCESS -> true
                        RefreshResult.TRANSIENT_FAILURE -> false
                        RefreshResult.INVALID_GRANT -> { clearSession(ctx); false }
                    }
                }
            }
        }
    }

    /** 取可用 access token；快过期 / 已过期时用 refresh token 续期（同步、须在 IO 线程）。临时续期失败仍返回本地现有 token 尝试。 */
    private fun validToken(ctx: Context): String? {
        val s = readSession(ctx) ?: return null
        if (s.expiresAt - System.currentTimeMillis() > 90_000L) return s.accessToken
        if (s.refreshToken.isBlank()) return s.accessToken
        tryRefresh(ctx, s.accessToken)
        return readSession(ctx)?.accessToken ?: s.accessToken
    }

    /** 当接口返回 401/login_required 但本地看似已登录时，强制续期一次并重试。 */
    suspend fun forceRefreshSession(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        tryRefresh(ctx, readSession(ctx)?.accessToken)
    }

    /**
     * 后台保活（启动时与每 12h 定时触发）：只要距上次刷新超过 20 小时或令牌 2 小时内将过期就静默续期一次，
     * 让 refresh_token 在滑动有效期内持续续期，轻松覆盖并超过 1～2 个月免密登录。
     */
    suspend fun keepAliveNow(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        val s = readSession(ctx) ?: return@withContext false
        if (s.refreshToken.isBlank()) return@withContext false
        val now = System.currentTimeMillis()
        val last = prefs(ctx).getLong(K_LAST_REFRESH, 0L)
        if (now - last < 20 * 3600 * 1000L && s.expiresAt - now > 2 * 3600 * 1000L) return@withContext true
        tryRefresh(ctx, s.accessToken)
    }

    private fun userMe(ctx: Context, token: String): CloudSession? = runCatching {
        val r = req("GET", "$AUTH/v1/user/me", token, null)
        if (r.code !in 200..299) return@runCatching null
        val o = JSONObject(r.body)
        val cur = readSession(ctx)
        val meta = o.optJSONObject("user_metadata")
        cur?.copy(
            userId = o.optString("sub").ifBlank { o.optString("uid") }.ifBlank { o.optString("id") }.ifBlank { cur.userId },
            email = o.optString("email").ifBlank { meta?.optString("email").orEmpty() }.ifBlank { cur.email },
            name = o.optString("name").ifBlank { meta?.optString("name").orEmpty() }.ifBlank { cur.name }
        )?.also { save(ctx, it) }
    }.getOrNull()

    /* ---------------- 登录 / 注册（邮箱 + 密码 + 邮箱验证码） ---------------- */

    suspend fun signIn(ctx: Context, email: String, password: String): CloudSession = withContext(Dispatchers.IO) {
        val e = email.trim().lowercase(Locale.US)
        if (!Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$").matches(e)) throw CloudException("请填写正确的邮箱地址")
        if (password.length < 8 || password.length > 72) throw CloudException("密码需要 8–72 位")
        val r = runCatching {
            req("POST", "$AUTH/v1/signin", null, JSONObject().apply { put("username", e); put("password", password) })
        }.getOrElse { throw CloudException("连不上云服务，检查网络后再试") }
        if (r.code !in 200..299) throw CloudException(errText(r))
        var s = parseSession(JSONObject(r.body), e)
        save(ctx, s)
        userMe(ctx, s.accessToken)?.let { s = it }
        if (s.email.isBlank()) save(ctx, s.copy(email = e))
        prefs(ctx).edit().putBoolean(K_SKIP, false).apply()
        s
    }

    /** v2.11：输入净化 —— 防止控制字符 / 超长 / 注入式输入进入云端与本地。 */
    private fun cleanEmail(raw: String): String {
        val e = raw.trim().lowercase(Locale.US)
        if (e.length > 80 || !Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$").matches(e)) throw CloudException("请填写正确的邮箱地址")
        return e
    }

    private fun checkPassword(password: String) {
        if (password.length < 8 || password.length > 72) throw CloudException("密码需要 8–72 位")
        if (password.any { it.isISOControl() || it.isWhitespace() }) throw CloudException("密码不能包含空格或控制字符")
        if (!Regex("[A-Za-z]").containsMatchIn(password) || !Regex("\\d").containsMatchIn(password)) throw CloudException("密码要同时包含字母和数字")
    }

    fun sanitizeNickname(raw: String): String = raw.trim().replace(Regex("<[^>]*>"), "").filter { !it.isISOControl() }.replace(Regex("[<>\\u0000-\\u001f]"), "").take(16)

    /** v2.11：邮箱验证码重置密码：验证码 → 设置新密码 → 自动登录新密码。 */
    suspend fun resetPassword(ctx: Context, email: String, code: String, vid: String, newPassword: String): CloudSession = withContext(Dispatchers.IO) {
        val e = cleanEmail(email)
        checkPassword(newPassword)
        if (code.trim().length != 6 || !code.trim().all { it.isDigit() }) throw CloudException("验证码应为 6 位数字")
        val vToken = verifyCode(ctx, vid, code)
        val r = runCatching {
            req("POST", "$AUTH/v1/reset", null, JSONObject().apply {
                put("email", e); put("new_password", newPassword); put("verification_token", vToken)
            })
        }.getOrElse { throw CloudException("连不上云服务，检查网络后再试") }
        if (r.code !in 200..299) throw CloudException(errText(r))
        signIn(ctx, e, newPassword)
    }

    /** 登录后拉取云端保存的最小个人资料（昵称 / 学段），用于同步到本机。 */
    suspend fun pullProfile(ctx: Context): Pair<String, String>? = withContext(Dispatchers.IO) {
        runCatching {
            val token = validToken(ctx) ?: return@runCatching null
            val uid = readSession(ctx)?.userId.orEmpty().ifBlank { return@runCatching null }
            val r = req("GET", "$DB/$TABLE?select=name,stage&owner_id=eq.${URLEncoder.encode(uid, "UTF-8")}&limit=1", token, null)
            if (r.code !in 200..299) return@runCatching null
            val o = JSONArray(r.body).optJSONObject(0) ?: return@runCatching null
            o.optString("name", "") to o.optString("stage", "")
        }.getOrNull()
    }

    /** 发送邮箱验证码；usage = "email"（注册/登录）或 "PASSWORD_RESET"。 */
    suspend fun sendOtp(ctx: Context, email: String, usage: String = "email"): OtpStart = withContext(Dispatchers.IO) {
        val e = cleanEmail(email)
        val body = if (usage == "PASSWORD_RESET") JSONObject().apply {
            put("email", e); put("usage", "PASSWORD_RESET"); put("target", "USER")
        } else JSONObject().apply { put("email", e); put("usage", "email") }
        val r = runCatching { req("POST", "$AUTH/v1/verification", null, body) }
            .getOrElse { throw CloudException("连不上云服务，检查网络后再试") }
        if (r.code !in 200..299) throw CloudException(errText(r))
        val o = JSONObject(r.body)
        val vid = o.optString("verification_id")
        if (vid.isBlank()) throw CloudException("验证码发送失败，请稍后再试")
        OtpStart(vid, o.optBoolean("is_user", false))
    }

    private fun verifyCode(ctx: Context, vid: String, code: String): String {
        val r = runCatching {
            req("POST", "$AUTH/v1/verification/verify", null, JSONObject().apply {
                put("verification_id", vid); put("verification_code", code.trim())
            })
        }.getOrElse { throw CloudException("连不上云服务，检查网络后再试") }
        if (r.code !in 200..299) throw CloudException(errText(r))
        val t = JSONObject(r.body).optString("verification_token")
        if (t.isBlank()) throw CloudException("验证码核验失败，请重试")
        return t
    }

    /** 注册：验证码 → 校验拿 verification_token → signup（返回会话并自动登录）。 */
    suspend fun register(ctx: Context, email: String, code: String, password: String, vid: String): CloudSession = withContext(Dispatchers.IO) {
        val e = cleanEmail(email)
        checkPassword(password)
        if (code.trim().length != 6 || !code.trim().all { it.isDigit() }) throw CloudException("验证码应为 6 位数字")
        val vToken = verifyCode(ctx, vid, code)
        val r = runCatching {
            req("POST", "$AUTH/v1/signup", null, JSONObject().apply {
                put("verification_token", vToken); put("email", e); put("password", password)
            })
        }.getOrElse { throw CloudException("连不上云服务，检查网络后再试") }
        if (r.code !in 200..299) throw CloudException(errText(r))
        var s = parseSession(JSONObject(r.body), e)
        save(ctx, s)
        userMe(ctx, s.accessToken)?.let { s = it }
        prefs(ctx).edit().putBoolean(K_SKIP, false).apply()
        s
    }

    /** 已有账号但想用邮箱验证码登录：signin {username, verification_token}。 */
    suspend fun signInWithOtp(ctx: Context, email: String, code: String, vid: String): CloudSession = withContext(Dispatchers.IO) {
        val e = cleanEmail(email)
        val vToken = verifyCode(ctx, vid, code)
        val r = runCatching {
            req("POST", "$AUTH/v1/signin", null, JSONObject().apply {
                put("username", e); put("verification_token", vToken)
            })
        }.getOrElse { throw CloudException("连不上云服务，检查网络后再试") }
        if (r.code !in 200..299) throw CloudException(errText(r))
        var s = parseSession(JSONObject(r.body), e)
        save(ctx, s)
        userMe(ctx, s.accessToken)?.let { s = it }
        prefs(ctx).edit().putBoolean(K_SKIP, false).apply()
        s
    }

    suspend fun signOut(ctx: Context) = withContext(Dispatchers.IO) {
        val s = readSession(ctx)
        if (s != null && s.accessToken.isNotBlank()) {
            runCatching { req("POST", "$AUTH/v1/user/signout", validToken(ctx), JSONObject()) }
        }
        clearSession(ctx)
    }

    /* ---------------- 排行榜同步 ---------------- */

    /** 把累计工分 / 使用时长 / 专注分钟写进 rank_scores（只增不减；失败静默返回 false）。 */
    suspend fun syncScore(ctx: Context, name: String, points: Long, usageSec: Long, focusMin: Long, stage: String = "", avatar: String = prefs(ctx).getString("avatar_emoji", "").orEmpty()): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            readSession(ctx) ?: return@runCatching false
            val token = validToken(ctx) ?: return@runCatching false
            val uid = readSession(ctx)?.userId.orEmpty()
            if (uid.isBlank()) return@runCatching false
            val encUid = URLEncoder.encode(uid, "UTF-8")
            val got = req("GET", "$DB/$TABLE?select=name,points,usage_sec,focus_min,stage,avatar&owner_id=eq.$encUid&limit=1", token, null)
            if (got.code !in 200..299) return@runCatching false
            val arr = runCatching { JSONArray(got.body) }.getOrNull() ?: JSONArray()
            val row = arr.optJSONObject(0)
            val merged = JSONObject().apply {
                put("name", sanitizeNickname(name).ifBlank { row?.optString("name") ?: "同学" })
                put("stage", stage.trim().take(12).ifBlank { row?.optString("stage") ?: "" })
                put("avatar", avatar.trim().take(8).ifBlank { row?.optString("avatar") ?: "" })
                // points 列自 v2.29.2 起统一存钱包可用工分（与专注页一致），由调用方传入已对账后的目标值
                put("points", points.coerceAtLeast(0L))
                put("usage_sec", maxOf(usageSec, row?.optLong("usage_sec") ?: 0L))
                put("focus_min", maxOf(focusMin, row?.optLong("focus_min") ?: 0L))
                put("updated_at", isoNow())
            }
            if (row == null) {
                var r = req("POST", "$DB/$TABLE?select=*", token, merged, mapOf("Prefer" to "return=representation"))
                if (r.code == 409 || r.body.contains("23505")) {
                    r = req("PATCH", "$DB/$TABLE?owner_id=eq.$encUid&select=*", token, merged, mapOf("Prefer" to "return=representation"))
                }
                if (r.code !in 200..299) return@runCatching false
            } else {
                val r = req("PATCH", "$DB/$TABLE?owner_id=eq.$encUid&select=*", token, merged, mapOf("Prefer" to "return=representation"))
                if (r.code !in 200..299) return@runCatching false
            }
            true
        }.getOrDefault(false)
    }

    /* ---------------- 今晚吃什么：云端共享 · 集体评分 ---------------- */

    /** 读取云端大家抽过 / 吃过的菜与评分（公开只读，匿名也能看）。 */
    suspend fun foodBoard(ctx: Context): List<FoodStat> = withContext(Dispatchers.IO) {
        runCatching {
            val r = req("GET", "$DB/food_picks?select=dish,score&order=created_at.desc&limit=500", null, null)
            if (r.code !in 200..299) return@runCatching emptyList()
            val arr = JSONArray(r.body)
            val agg = HashMap<String, Pair<Int, Int>>() // dish -> (sum, count)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val dish = sanitizeDish(o.optString("dish", "")) ?: continue
                val score = o.optInt("score", 5).coerceIn(1, 5)
                val prev = agg[dish] ?: (0 to 0)
                agg[dish] = (prev.first + score) to (prev.second + 1)
            }
            agg.map { (dish, v) -> FoodStat(dish, v.first.toDouble() / v.second, v.second) }
                .sortedWith(compareByDescending<FoodStat> { it.count >= 3 }.thenByDescending { it.avg }.thenByDescending { it.count })
                .take(60)
        }.getOrDefault(emptyList())
    }

    private fun sanitizeDish(raw: String): String? {
        val d = raw.trim().filter { !it.isISOControl() }.replace(Regex("[<>{}]"), "").take(24)
        return d.takeIf { it.length in 1..24 }
    }

    /** 上报一次「想吃 / 抽到」或「吃过并评分（1–5）」。需要登录；失败静默返回 false。 */
    suspend fun submitFood(ctx: Context, dishRaw: String, score: Int = 5): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dish = sanitizeDish(dishRaw) ?: return@runCatching false
            val token = validToken(ctx) ?: return@runCatching false
            val body = JSONObject().apply { put("dish", dish); put("score", score.coerceIn(1, 5)) }
            val r = req("POST", "$DB/food_picks?select=id", token, body, mapOf("Prefer" to "return=representation"))
            r.code in 200..299
        }.getOrDefault(false)
    }

    data class GroupItem(val id: String, val code: String, val title: String, val author: String, val done: Boolean)
    data class FriendHit(val code: String, val name: String)

    fun myShareCode(ctx: Context): String {
        val p = prefs(ctx)
        var c = p.getString("share_code", null)
        if (c.isNullOrBlank()) {
            val uid = readSession(ctx)?.userId?.take(8)?.uppercase()
            c = (if (!uid.isNullOrBlank() && uid.length >= 6) uid else "ZX${(10000..99999).random()}")
            p.edit().putString("share_code", c).apply()
        }
        return c
    }

    private fun safeCode(raw: String): String = raw.uppercase().filter { it.isLetterOrDigit() }.take(12)

    suspend fun publishFriendCode(ctx: Context, name: String) = withContext(Dispatchers.IO) {
        runCatching {
            val token = validToken(ctx) ?: return@withContext false
            val code = myShareCode(ctx)
            val body = JSONObject().apply { put("code", code); put("name", sanitizeNickname(name).ifBlank { "同学" }); put("updated_at", isoNow()) }
            val r = req("POST", "$DB/friend_codes?on_conflict=code&select=code", token, body, mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
            r.code in 200..299
        }.getOrDefault(false)
    }

    suspend fun lookupFriend(ctx: Context, codeRaw: String): FriendHit? = withContext(Dispatchers.IO) {
        val code = safeCode(codeRaw)
        if (code.length < 4) return@withContext null
        runCatching {
            val r = req("GET", "$DB/friend_codes?select=code,name&code=eq.${URLEncoder.encode(code, "UTF-8")}&limit=1", null, null)
            if (r.code !in 200..299) return@runCatching null
            val o = JSONArray(r.body).optJSONObject(0) ?: return@runCatching null
            FriendHit(o.optString("code"), o.optString("name", "同学"))
        }.getOrNull()
    }

    suspend fun groupList(ctx: Context, roomRaw: String): List<GroupItem> = withContext(Dispatchers.IO) {
        val code = safeCode(roomRaw)
        if (code.length < 4) return@withContext emptyList()
        runCatching {
            val r = req("GET", "$DB/group_tasks?select=id,code,title,author,done&code=eq.${URLEncoder.encode(code, "UTF-8")}&order=done.asc,created_at.asc&limit=100", null, null)
            if (r.code !in 200..299) return@runCatching emptyList()
            val arr = JSONArray(r.body)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                GroupItem(o.optString("id"), o.optString("code"), o.optString("title"), o.optString("author"), o.optBoolean("done"))
            }
        }.getOrDefault(emptyList())
    }

    suspend fun groupAdd(ctx: Context, roomRaw: String, titleRaw: String, author: String): Boolean = withContext(Dispatchers.IO) {
        val code = safeCode(roomRaw); val title = titleRaw.trim().filter { !it.isISOControl() }.take(60)
        if (code.length < 4 || title.isBlank()) return@withContext false
        runCatching {
            val token = validToken(ctx) ?: return@withContext false
            val body = JSONObject().apply { put("code", code); put("title", title); put("author", sanitizeNickname(author).ifBlank { "成员" }); put("done", false) }
            req("POST", "$DB/group_tasks?select=id", token, body, mapOf("Prefer" to "return=minimal")).code in 200..299
        }.getOrDefault(false)
    }

    suspend fun groupToggle(ctx: Context, id: String, done: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val token = validToken(ctx) ?: return@withContext false
            val r = req("PATCH", "$DB/group_tasks?id=eq.${URLEncoder.encode(id, "UTF-8")}", token, JSONObject().apply { put("done", done) })
            r.code in 200..299
        }.getOrDefault(false)
    }

    suspend fun leaderboard(ctx: Context, byPoints: Boolean, myValue: Long): BoardData = withContext(Dispatchers.IO) {
        val col = if (byPoints) "points" else "usage_sec"
        val token = if (hasSession(ctx)) validToken(ctx) else null
        val cols = if (token != null) "owner_id,name,points,usage_sec" else "name,points,usage_sec"
        val r = runCatching {
            req("GET", "$DB/$TABLE?select=$cols&$col=gt.0&order=$col.desc,updated_at.asc&limit=50", token, null,
                mapOf("Prefer" to "count=exact"))
        }.getOrElse { throw CloudException("连不上云服务，检查网络后再试") }
        if (r.code !in 200..299) throw CloudException(errText(r))
        val myId = readSession(ctx)?.userId.orEmpty()
        val arr = JSONArray(r.body)
        val rows = ArrayList<BoardRow>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val nm = o.optString("name").trim().ifBlank { "同学" }
            rows.add(BoardRow(i + 1, nm, if (byPoints) o.optLong("points", 0) else o.optLong("usage_sec", 0), myId.isNotBlank() && o.optString("owner_id") == myId))
        }
        val total = parseCount(r) ?: rows.size
        var myRank = 0
        if (token != null && myValue > 0) {
            val c = runCatching {
                req("GET", "$DB/$TABLE?select=owner_id&$col=gt.$myValue&limit=1", token, null, mapOf("Prefer" to "count=exact"))
            }.getOrNull()
            if (c != null && c.code in 200..299) myRank = (parseCount(c) ?: 0) + 1
        }
        BoardData(rows, total, myRank, myValue)
    }

    private fun parseCount(r: Resp): Int? {
        val cr = r.headers["content-range"] ?: return null
        val after = cr.substringAfter('/', "").trim()
        return after.toIntOrNull()
    }

    /* ---------------- v2.13：共享小镇心跳与 Star 防重复领取（RPC 服务端绑定 auth.uid()） ---------------- */

    data class StarClaimResult(val granted: Boolean, val reason: String, val login: String = "", val githubId: Long = 0L)

    suspend fun currentAccessToken(ctx: Context): String? = withContext(Dispatchers.IO) { validToken(ctx) }
    fun cloudBaseUrl(): String = ENDPOINT
    fun publishableKey(): String = KEY
    suspend fun aiRpc(ctx: Context, name: String, body: JSONObject): Pair<Int, String> = rpc(ctx, name, body)

    private suspend fun rpc(ctx: Context, name: String, body: JSONObject): Pair<Int, String> = withContext(Dispatchers.IO) {
        val token = validToken(ctx)
        val r = req("POST", "$DB/rpc/$name", token, body, mapOf("Prefer" to "return=representation"))
        r.code to r.body
    }

    /** 一次 RPC 同时完成位置心跳与拉取同房在线小人；未登录返回空表，不伪造假在线用户。 */
    suspend fun townBeat(
        ctx: Context, room: String, deviceKey: String, name: String,
        x: Float, y: Float, dir: Int, moving: Boolean, action: String, color: String, focusing: Boolean
    ): List<com.zhaoxi.app.world.WorldPeer> {
        if (!hasSession(ctx)) return emptyList()
        val cleanRoom = room.uppercase().filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(24).ifBlank { "LOBBY" }
        val body = JSONObject().apply {
            put("p_room", cleanRoom); put("p_device", deviceKey); put("p_name", sanitizeNickname(name).ifBlank { "同学" })
            put("p_x", x.toDouble()); put("p_y", y.toDouble()); put("p_dir", if (dir < 0) -1 else 1)
            put("p_moving", moving); put("p_action", action.take(8)); put("p_color", color); put("p_focusing", focusing)
        }
        val (code, text) = runCatching { rpc(ctx, "beat_town_player", body) }.getOrDefault(0 to "")
        if (code !in 200..299) return emptyList()
        return runCatching {
            val arr = JSONArray(text)
            val out = ArrayList<com.zhaoxi.app.world.WorldPeer>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optBoolean("me", false)) continue
                out.add(
                    com.zhaoxi.app.world.WorldPeer(
                        name = o.optString("name", "同学"), level = 1, minutes = 0,
                        focusing = o.optBoolean("focusing", false), taskTitle = "",
                        source = "cloud", id = o.optString("id"), x = o.optDouble("x", 236.0).toFloat(),
                        y = o.optDouble("y", 182.0).toFloat(), dir = o.optInt("dir", 1),
                        moving = o.optBoolean("moving", false), action = o.optString("action", ""),
                        color = o.optString("color", "#5B7F8A")
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    /** 只有通过 GitHub API 核验后才调用；服务端按 github_id 与 owner_id 双唯一约束防重复领。 */
    suspend fun claimStarReward(ctx: Context, githubId: Long, login: String): StarClaimResult {
        if (!hasSession(ctx)) return StarClaimResult(false, "not_logged_in")
        val body = JSONObject().put("p_github_id", githubId).put("p_login", login)
        val (code, text) = runCatching { rpc(ctx, "claim_star_verified", body) }.getOrDefault(0 to "")
        if (code !in 200..299) return StarClaimResult(false, "network_$code")
        return runCatching {
            val o = JSONObject(text)
            StarClaimResult(o.optBoolean("granted"), o.optString("reason"), login, githubId)
        }.getOrDefault(StarClaimResult(false, "parse_error"))
    }

    suspend fun myStarClaim(ctx: Context): StarClaimResult? {
        if (!hasSession(ctx)) return null
        val (code, text) = runCatching { rpc(ctx, "my_star_claim", JSONObject()) }.getOrDefault(0 to "")
        if (code !in 200..299) return null
        return runCatching {
            val o = JSONObject(text)
            val id = o.optLong("github_id", 0L)
            if (id > 0) StarClaimResult(true, "already_yours", o.optString("login"), id) else null
        }.getOrNull()
    }
}
