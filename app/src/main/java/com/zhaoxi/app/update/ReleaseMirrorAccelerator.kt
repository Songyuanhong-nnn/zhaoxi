package com.zhaoxi.app.update

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL

/**
 * github.akams.cn 加速站中转 Release 下载规则（规则经线上页面与节点实测验证）。
 *
 * akams 前端本身负责选择加速节点，最终下载地址格式为：
 *   https://<节点域名>/<原始 GitHub Release 完整下载地址>
 * 节点列表写在其首页 HTML 的 label:"contribute",value:"..." 配置中；下载后必须校验 APK 文件头
 * （PK zip 魔数）与大小 / SHA-256，防止代理站返回 HTML 错误页被误当 APK 保存。
 */
object ReleaseMirrorAccelerator {
    const val AKAMS_HOME = "https://github.akams.cn/"

    const val CHANNEL_AUTO = "auto"                 // 直连优先，失败自动走 akams 加速节点池（默认）
    const val CHANNEL_MIRROR_FIRST = "mirror"       // 优先 akams 加速节点池，失败再试直连
    const val CHANNEL_DIRECT_ONLY = "direct"        // 仅直连

    private const val PREFS = "zhaoxi_update_mirror"
    private const val KEY_CHANNEL = "channel_mode"

    /** akams 首页当前推荐的 contribute 节点中实测可稳定下载 Release APK 的内置兜底节点（保持优选顺序）。 */
    val DEFAULT_NODE_HOSTS: List<String> = listOf(
        "gh.dpik.top",
        "github.tbap.top",
        "ghproxy.net",
        "cdn.gh-proxy.com"
    )

    fun channelMode(ctx: Context): String =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CHANNEL, CHANNEL_AUTO) ?: CHANNEL_AUTO

    fun setChannelMode(ctx: Context, mode: String) {
        val safe = if (mode in setOf(CHANNEL_AUTO, CHANNEL_MIRROR_FIRST, CHANNEL_DIRECT_ONLY)) mode else CHANNEL_AUTO
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_CHANNEL, safe).apply()
    }

    /** 清洗节点输入为纯 host（支持用户填 https://xxx/ 或 xxx），非法返回 null。 */
    fun normalizeNodeHost(raw: String): String? {
        val h = raw.trim()
            .removePrefix("https://").removePrefix("http://")
            .substringBefore("/").substringBefore("?").lowercase()
        if (h.isBlank() || h.length > 100) return null
        if (!Regex("^[a-z0-9][a-z0-9.-]*\\.[a-z]{2,}$").matches(h)) return null
        return h
    }

    /** 将原始 GitHub Release 下载地址拼接为节点中转地址；非 github.com 地址拒绝中转。 */
    fun buildMirrorUrl(nodeHost: String, githubDownloadUrl: String): String {
        val host = normalizeNodeHost(nodeHost) ?: return ""
        if (!githubDownloadUrl.startsWith("https://github.com/")) return ""
        return "https://$host/$githubDownloadUrl"
    }

    /** 从 github.akams.cn 首页 HTML 中解析当前 contribute 推荐节点（按网站给出顺序）。 */
    fun parseContributeNodeHosts(html: String, limit: Int = 6): List<String> {
        val re = Regex(""""?label"?\s*:\s*"contribute"\s*,\s*"?value"?\s*:\s*"([^"]+)"""")
        val out = LinkedHashSet<String>()
        for (m in re.findAll(html)) {
            val h = normalizeNodeHost(m.groupValues[1]) ?: continue
            out.add(h)
            if (out.size >= limit) break
        }
        return out.toList()
    }

    /** 按通道模式排列候选下载 URL（直连 + akams 节点中转），供下载器逐个尝试。 */
    fun candidateUrls(mode: String, githubApkUrl: String, mirrorNodes: List<String>): List<Pair<String, String>> {
        val directList: List<Pair<String, String>> = if (githubApkUrl.startsWith("https://")) listOf("直连" to githubApkUrl) else emptyList()
        val mirrors: List<Pair<String, String>> = mirrorNodes.mapNotNull { node ->
            val u = buildMirrorUrl(node, githubApkUrl)
            if (u.isBlank()) null else "akams 加速" to u
        }
        return when (mode) {
            CHANNEL_DIRECT_ONLY -> directList
            CHANNEL_MIRROR_FIRST -> (mirrors + directList)
            else -> (directList + mirrors)
        }
    }

    /** 拉取 github.akams.cn 首页推荐节点（失败静默返回空列表，调用方回退 DEFAULT_NODE_HOSTS）。 */
    fun fetchAkamsPreferredNodes(timeoutMs: Int = 6000): List<String> {
        var conn: HttpURLConnection? = null
        return runCatching {
            conn = (URL(AKAMS_HOME).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Zhaoxi")
            }
            if (conn!!.responseCode != 200) return@runCatching emptyList()
            val html = conn!!.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseContributeNodeHosts(html, limit = 6)
        }.getOrDefault(emptyList()).also {
            conn?.disconnect()
        }
    }

    /** 读取文件头 4 字节是否为 ZIP/APK 魔数 PK\x03\x04（防把代理 404 HTML 页当成 APK）。 */
    fun isZipApkHeader(head: ByteArray): Boolean =
        head.size >= 4 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte() && head[2] == 0x03.toByte() && head[3] == 0x04.toByte()
}
