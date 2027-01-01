package com.zhaoxi.app.update

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL

/**
 * Release 安装包加速换通道规则（整合 github.akams.cn 与 moretools github-proxy 公开镜像节点池）。
 *
 * 两个用户可理解的通道方法：
 * - 加速换通道（CHANNEL_MIRROR_FIRST）：优先走加速镜像中转，持续过慢或失败自动换下一个加速节点，最后兜底直连；
 * - 直连官方（CHANNEL_DIRECT_ONLY）：只直连官方下载地址，不经中转。
 *
 * 所有下载结果统一校验 ZIP 魔数（PK\x03\x04）、文件大小与 SHA-256，镜像返回 HTML 错误页不会误判为安装包。
 */
object ReleaseMirrorAccelerator {
    const val AKAMS_HOME = "https://github.akams.cn/"
    const val MORETOOLS_HOME = "https://www.moretools.app/zh-CN/github-proxy"

    const val CHANNEL_AUTO = "auto"                 // 旧版兼容保留（直连+加速回退）
    const val CHANNEL_MIRROR_FIRST = "mirror"       // 加速换通道（默认）
    const val CHANNEL_DIRECT_ONLY = "direct"        // 直连官方

    private const val PREFS = "zhaoxi_update_mirror"
    private const val KEY_CHANNEL = "channel_mode"

    /** 慢速自动换通道阈值：连续两个 5 秒窗口平均速度低于约 120 KB/s 且剩余超过 256KB 即主动换下一通道。 */
    const val MIN_AVG_SPEED_BYTES_PER_SEC = 120L * 1024L
    const val SLOW_WINDOW_MS = 5_000L
    const val SLOW_WINDOWS_BEFORE_SWITCH = 2

    @Volatile private var cachedMoreToolsNodes: List<String>? = null
    @Volatile private var moreToolsFetchedAtMs: Long = 0L
    @Volatile private var cachedAkamsNodes: List<String>? = null
    @Volatile private var akamsFetchedAtMs: Long = 0L

    /** 内置优选节点池（cdn.gh-proxy.com 实测不走代理首块约 197 KB/s 最快排首位；含 moretools 优选节点与 akams 节点兜底）。 */
    val DEFAULT_NODE_HOSTS: List<String> = listOf(
        "cdn.gh-proxy.com",
        "github.cnxiaobai.com",
        "gh.dpik.top",
        "github.tbap.top",
        "gh-proxy.com",
        "ghproxy.net"
    )

    fun channelMode(ctx: Context): String {
        val raw = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CHANNEL, CHANNEL_MIRROR_FIRST)
        return if (raw == CHANNEL_DIRECT_ONLY) CHANNEL_DIRECT_ONLY else CHANNEL_MIRROR_FIRST
    }

    fun setChannelMode(ctx: Context, mode: String) {
        val safe = if (mode == CHANNEL_DIRECT_ONLY) CHANNEL_DIRECT_ONLY else CHANNEL_MIRROR_FIRST
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_CHANNEL, safe).apply()
    }

    fun normalizeNodeHost(raw: String): String? {
        val h = raw.trim()
            .removePrefix("https://").removePrefix("http://")
            .substringBefore("/").substringBefore("?").lowercase()
        if (h.isBlank() || h.length > 100) return null
        if (!Regex("^[a-z0-9][a-z0-9.-]*\\.[a-z]{2,}$").matches(h)) return null
        return h
    }

    fun buildMirrorUrl(nodeHost: String, githubDownloadUrl: String): String {
        val host = normalizeNodeHost(nodeHost) ?: return ""
        if (!githubDownloadUrl.startsWith("https://github.com/")) return ""
        return "https://$host/$githubDownloadUrl"
    }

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

    /** 从 moretools github-proxy 页面的 font-mono 节点链接标签解析 https://<节点>/ 前缀地址（规则同为 节点域名/原始URL）。 */
    fun parseMoreToolsNodeHosts(html: String, limit: Int = 12): List<String> {
        val re = Regex("""<span[^>]*font-mono[^>]*>\s*(https://[A-Za-z0-9.-]+/)\s*</span>""")
        val out = LinkedHashSet<String>()
        for (m in re.findAll(html)) {
            val h = normalizeNodeHost(m.groupValues[1]) ?: continue
            out.add(h)
            if (out.size >= limit) break
        }
        return out.toList()
    }

    /** 按模式返回候选 (通道标签, 下载 URL)。通道标签只用直白通用词（不暴露具体镜像站点品牌名）。 */
    fun candidateUrls(mode: String, githubApkUrl: String, mirrorNodes: List<String>): List<Pair<String, String>> {
        val directList: List<Pair<String, String>> = if (githubApkUrl.startsWith("https://")) listOf("直连" to githubApkUrl) else emptyList()
        val seenHosts = LinkedHashSet<String>()
        val mirrors: List<Pair<String, String>> = mirrorNodes.mapNotNull { node ->
            val norm = normalizeNodeHost(node) ?: return@mapNotNull null
            if (!seenHosts.add(norm)) return@mapNotNull null
            val u = buildMirrorUrl(norm, githubApkUrl)
            if (u.isBlank()) null else "加速换通道" to u
        }.take(10)
        return when (mode) {
            CHANNEL_DIRECT_ONLY -> directList
            CHANNEL_MIRROR_FIRST -> (mirrors + directList) // 加速节点优先自动换通道，全部失败再兜底直连
            else -> (directList + mirrors)
        }
    }

    /** 纯判定：当前窗口平均速度是否慢到需要主动切换下一通道。 */
    fun shouldSwitchChannelForSlowness(avgBytesPerSec: Double, windowMs: Long, remainingBytes: Long): Boolean =
        windowMs >= SLOW_WINDOW_MS && remainingBytes > 256L * 1024L &&
            avgBytesPerSec in 0.0..MIN_AVG_SPEED_BYTES_PER_SEC.toDouble()

    fun fetchMoreToolsPreferredNodes(timeoutMs: Int = 4500): List<String> {
        val now = System.currentTimeMillis()
        cachedMoreToolsNodes?.let { if (now - moreToolsFetchedAtMs in 0L until 6 * 3600_000L) return it }
        var conn: HttpURLConnection? = null
        val nodes = runCatching {
            conn = (URL(MORETOOLS_HOME).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Zhaoxi")
            }
            if (conn!!.responseCode != 200) return@runCatching emptyList()
            val html = conn!!.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseMoreToolsNodeHosts(html, limit = 12)
        }.getOrDefault(emptyList())
        conn?.disconnect()
        if (nodes.isNotEmpty()) { cachedMoreToolsNodes = nodes; moreToolsFetchedAtMs = now }
        return nodes
    }

    fun fetchAkamsPreferredNodes(timeoutMs: Int = 4500): List<String> {
        val now = System.currentTimeMillis()
        cachedAkamsNodes?.let { if (now - akamsFetchedAtMs in 0L until 6 * 3600_000L) return it }
        var conn: HttpURLConnection? = null
        val nodes = runCatching {
            conn = (URL(AKAMS_HOME).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Zhaoxi")
            }
            if (conn!!.responseCode != 200) return@runCatching emptyList()
            val html = conn!!.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseContributeNodeHosts(html, limit = 6)
        }.getOrDefault(emptyList())
        conn?.disconnect()
        if (nodes.isNotEmpty()) { cachedAkamsNodes = nodes; akamsFetchedAtMs = now }
        return nodes
    }

    fun isZipApkHeader(head: ByteArray): Boolean =
        head.size >= 4 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte() && head[2] == 0x03.toByte() && head[3] == 0x04.toByte()
}
