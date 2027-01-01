package com.zhaoxi.app.sync

import org.json.JSONArray

/** 纯文本校验与 JSON 匹配工具（不含任何仓库地址、Token 页面 URL 或网络跳转逻辑）。 */
object GitHubStarVerifier {
    data class StarCheck(
        val starred: Boolean,
        val login: String = "",
        val githubId: Long = 0L,
        val method: String = "",
        val message: String,
        val starCount: Int = -1,
        val identityVerified: Boolean = false
    )

    fun validLogin(raw: String): Boolean {
        val s = raw.trim()
        return s.length in 1..39 && Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?$").matches(s) && !s.contains("--")
    }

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

    fun findRepoInStarred(jsonArray: String, fullRepo: String, repoId: Long): Boolean {
        val arr = runCatching { JSONArray(jsonArray) }.getOrNull() ?: return false
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("full_name").equals(fullRepo, ignoreCase = true)) return true
            if (repoId > 0L && o.optLong("id", -1L) == repoId) return true
        }
        return false
    }
}
