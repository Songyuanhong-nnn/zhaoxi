package com.zhaoxi.app.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * GitHub Star 真实检测（替换「点一下就领工分」）：
 * 1) 公开查询：输入 GitHub 用户名，分页读取该用户的公开 Star 仓库列表 GET /users/{login}/starred。
 *    （实测 GitHub 当前对匿名 GET /repos/{repo}/stargazers 返回 401 Requires authentication，
 *    而 /users/{login}/starred 匿名返回 200，且刚 Star 的仓库排在最前。）
 *    能证明「该用户名 Star 了仓库」，但不能单独证明填用户名的人就是该 GitHub 账号本人。
 * 2) 本人 Token 核验：用户临时粘贴自己的 GitHub Token，先 GET /user 取得服务端确认的 login/id，
 *    再 GET /user/starred/{owner}/{repo}（204 = 已 Star，404 = 未 Star）。Token 只在内存中使用，绝不落盘或写日志。
 */
object GitHubStarVerifier {
    val OWNER: String get() = com.zhaoxi.app.util.LinkResolver.open(com.zhaoxi.app.util.VaultTokens.E1)
    const val REPO = "zhaoxi"
    val FULL_REPO: String get() = com.zhaoxi.app.util.LinkResolver.open(com.zhaoxi.app.util.VaultTokens.E2)
    val HTML_URL: String get() = com.zhaoxi.app.util.LinkResolver.open(com.zhaoxi.app.util.VaultTokens.A2)
    const val TOKEN_PAGE_URL = "https://github.com/settings/personal-access-tokens/new"

    data class StarCheck(
        val starred: Boolean,
        val login: String = "",
        val githubId: Long = 0L,
        val method: String = "", // public / token
        val message: String,
        val starCount: Int = -1,
        val identityVerified: Boolean = false
    )

    private class HttpResult(val code: Int, val body: String, val remaining: Int?, val lastPage: Int)

    private fun httpGet(url: String, token: String? = null): HttpResult {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Zhaoxi-Android-StarCheck")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val remaining = c.getHeaderField("X-RateLimit-Remaining")?.toIntOrNull()
            val link = c.getHeaderField("Link").orEmpty()
            val lastPage = Regex("""[?&]page=(\d+)>;\s*rel="last"""").find(link)?.groupValues?.get(1)?.toIntOrNull() ?: 1
            return HttpResult(code, text, remaining, lastPage)
        } finally {
            runCatching { c.disconnect() }
        }
    }

    fun validLogin(raw: String): Boolean {
        val s = raw.trim()
        return s.length in 1..39 && Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?$").matches(s) && !s.contains("--")
    }

    /** 纯函数：从 stargazers JSON 数组里按不区分大小写的 login 查找，返回匹配到的 id。 */
    fun findStargazer(jsonArray: String, login: String): Long? {
        val arr = runCatching { JSONArray(jsonArray) }.getOrNull() ?: return null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("login").equals(login.trim(), ignoreCase = true)) {
                return o.optLong("id", 0L).takeIf { it > 0L } ?: -1L
            }
        }
        return null
    }

    private fun apiMessage(body: String): String = runCatching { JSONObject(body).optString("message") }.getOrDefault("").orEmpty()

    /** 纯函数：在 GET /users/{login}/starred 返回的仓库数组中查找目标仓库（按 full_name 或数字 id）。 */
    fun findRepoInStarred(jsonArray: String, repoFullName: String, repoId: Long): Boolean {
        val arr = runCatching { JSONArray(jsonArray) }.getOrNull() ?: return false
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val full = o.optString("full_name", "")
            val id = o.optLong("id", -1L)
            if ((full.isNotBlank() && full.equals(repoFullName, ignoreCase = true)) || (repoId > 0L && id == repoId)) return true
        }
        return false
    }

    suspend fun starCount(): Int = withContext(Dispatchers.IO) {
        runCatching {
            val r = httpGet("https://api.github.com/repos/$FULL_REPO")
            if (r.code in 200..299) JSONObject(r.body).optInt("stargazers_count", -1) else -1
        }.getOrDefault(-1)
    }

    suspend fun checkByUsername(rawLogin: String): StarCheck = withContext(Dispatchers.IO) {
        val login = rawLogin.trim()
        if (!validLogin(login)) return@withContext StarCheck(false, message = "请输入正确的 GitHub 用户名（字母/数字/短横线，1–39 位）")
        try {
            val repo = httpGet("https://api.github.com/repos/$FULL_REPO")
            if (repo.code !in 200..299) {
                val msg = if (repo.code == 403) "GitHub 匿名查询额度已用完（每小时约 60 次），请改用下方 Token 本人核验，或稍后再试"
                    else "暂时连不上 GitHub（HTTP ${repo.code}），请检查网络后重试"
                return@withContext StarCheck(false, message = msg)
            }
            val repoObj = JSONObject(repo.body)
            val count = repoObj.optInt("stargazers_count", 0)
            val repoId = repoObj.optLong("id", 0L)
            var page = 1
            var maxPage = 10 // 最多核对最近 1000 个公开 Star，避免无限翻页耗尽匿名额度
            var truncated = false
            while (page <= maxPage) {
                val encoded = java.net.URLEncoder.encode(login, "UTF-8")
                val r = httpGet("https://api.github.com/users/$encoded/starred?per_page=100&sort=created&direction=desc&page=$page")
                if (r.code == 404 && page == 1) {
                    return@withContext StarCheck(false, message = "GitHub 上没有 @$login 这个用户名，请检查拼写", starCount = count)
                }
                if (r.code == 401) {
                    return@withContext StarCheck(false, message = "GitHub 当前要求登录后才能读取该列表，请直接用下方临时 Token 做本人核验（更准且额度 5000 次/小时）。", starCount = count)
                }
                if (r.code !in 200..299) {
                    val msg = if (r.code == 403 || r.code == 429) "GitHub 匿名查询被限流了，请用下方 Token 本人核验（额度约 5000 次/小时）"
                        else "读取该用户的公开 Star 列表失败（HTTP ${r.code}）"
                    return@withContext StarCheck(false, message = msg, starCount = count)
                }
                if (page == 1) {
                    // httpGet 已从 Link 头解析 lastPage；无 Link 头时为 1，由下方 arrLen < 100 兜底终止
                    if (r.lastPage in 1..10) maxPage = r.lastPage
                    else if (r.lastPage > 10) { maxPage = 10; truncated = true }
                }
                if (findRepoInStarred(r.body, FULL_REPO, repoId)) {
                    return@withContext StarCheck(
                        starred = true, login = login, githubId = 0L,
                        method = "public", starCount = count, identityVerified = false,
                        message = "已在 @$login 的公开 Star 列表中找到本仓库（仓库当前共 $count 个 Star）。注意：公开查询只能核对用户名，不能证明账号本人。"
                    )
                }
                val arrLen = runCatching { JSONArray(r.body).length() }.getOrDefault(0)
                if (arrLen < 100) break // 已是最后一页，全部查完仍未命中
                page++
            }
            val tail = if (truncated) "（该用户 Star 数超过 1000，只核对了最近 1000 个；可用下方 Token 精确核验）" else ""
            StarCheck(false, login = login, message = "@$login 存在，但公开 Star 列表里没有本仓库$tail。点「去 Star」后回来重新查询即可。", starCount = count)
        } catch (e: Exception) {
            StarCheck(false, message = "连接 GitHub 失败：${e.message?.take(60) ?: "网络超时"}")
        }
    }

    /** token 只在本函数局部变量中使用；调用方不要把它写进 prefs 或日志。 */
    suspend fun checkByToken(rawToken: String): StarCheck = withContext(Dispatchers.IO) {
        val token = rawToken.trim()
        if (token.length < 20 || token.any { it.isWhitespace() }) {
            return@withContext StarCheck(false, method = "token", message = "Token 格式看起来不对（不要带空格，通常以 ghp_ 或 github_pat_ 开头）")
        }
        try {
            val me = httpGet("https://api.github.com/user", token)
            if (me.code !in 200..299) {
                val msg = when (me.code) {
                    401 -> "GitHub Token 无效或已过期（401）"
                    403, 429 -> "Token 权限不足或被限流（${me.code}）：请给 User → Starring 只读权限和 Metadata 只读权限"
                    else -> "读取 GitHub 本人信息失败（HTTP ${me.code}）"
                }
                return@withContext StarCheck(false, method = "token", message = msg)
            }
            val u = JSONObject(me.body)
            val login = u.optString("login")
            val id = u.optLong("id", 0L)
            val star = httpGet("https://api.github.com/user/starred/$FULL_REPO", token)
            return@withContext when (star.code) {
                204 -> StarCheck(true, login, id, "token", "本人核验通过：$login（GitHub ID $id）已 Star 本仓库。", identityVerified = true, starCount = starCount())
                404 -> StarCheck(false, login, id, "token", "已确认你是 @$login，但还没 Star 本仓库（或 Token 未勾 Starring 只读权限）。", identityVerified = true, starCount = starCount())
                401, 403 -> StarCheck(false, login, id, "token", "Token 缺少读取 Star 的权限：细粒度 Token 请在 User permissions 勾选 Starring → Read-only。", identityVerified = true)
                else -> StarCheck(false, login, id, "token", "查询 Star 状态失败（HTTP ${star.code}），请稍后重试", identityVerified = true)
            }
        } catch (e: Exception) {
            StarCheck(false, method = "token", message = "连接 GitHub 失败：${e.message?.take(60) ?: "网络超时"}")
        }
    }
}
