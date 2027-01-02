package com.zhaoxi.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.zhaoxi.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest

data class UpdateRelease(
    val tag: String,
    val version: String,
    val name: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    val htmlUrl: String,
    val publishedAt: String,
    val apkSha256: String? = null
)

sealed class UpdateCheckResult {
    data class Available(val release: UpdateRelease) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data class Failure(val message: String, val messageEn: String = message) : UpdateCheckResult()
}

/** 下载 / 校验阶段的错误，同时携带中英文文案。 */
class UpdateException(val zh: String, val en: String) : Exception(zh)

/** GitHub Releases 应用内更新：检查最新正式版、校验下载、交给系统安装器。 */
object UpdateChecker {
    val RELEASES_LATEST_URL: String get() = com.zhaoxi.app.util.LinkResolver.open(com.zhaoxi.app.util.VaultTokens.A1)
    /** 回前台时的自动检查间隔；手动检查不受此限制。 */
    const val AUTO_CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
    private const val UA = "Zhaoxi-Android-Updater"

    fun currentVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty().ifBlank { BuildConfig.VERSION_NAME }

    /** 仅比较点分数字：v1.10.0 > v1.9.9；忽略前缀 v 与后缀 -beta。 */
    fun compareVersions(a: String, b: String): Int {
        fun parts(v: String): List<Int> =
            v.trim().removePrefix("v").removePrefix("V").split("-", "+", " ").first()
                .split(".").map { seg -> seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        val pa = parts(a); val pb = parts(b)
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    fun isNewer(latestTag: String, currentVersion: String): Boolean = compareVersions(latestTag, currentVersion) > 0

    /** 上次检查为空、时钟回拨或已超过间隔时允许自动检查。 */
    fun isCheckDue(lastCheckedMs: Long, nowMs: Long, intervalMs: Long = AUTO_CHECK_INTERVAL_MS): Boolean =
        lastCheckedMs <= 0L || nowMs < lastCheckedMs || nowMs - lastCheckedMs >= intervalMs

    /**
     * 文件名架构标签与设备 ABI 列表的匹配分：越大越优先；异构专用包返回 -1（排除）。
     * 无架构标签视为通用包（1000 分），低于本机精确匹配、高于任何异构专用包。
     */
    fun apkAbiMatchScore(fileName: String, supportedAbis: List<String>): Int {
        val n = fileName.lowercase()
        val tag = when {
            n.contains("arm64") || n.contains("aarch64") -> "arm64-v8a"
            n.contains("x86_64") || n.contains("x86-64") || n.contains("amd64") -> "x86_64"
            n.contains("armeabi") -> "armeabi-v7a"
            n.contains("x86") -> "x86"
            else -> null
        }
        if (tag == null) return 1_000
        val idx = supportedAbis.indexOf(tag)
        return if (idx >= 0) 10_000 - idx else -1
    }

    fun parseRelease(json: String, supportedAbis: List<String> = emptyList()): UpdateRelease? {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        if (o.optBoolean("draft", false) || o.optBoolean("prerelease", false)) return null
        val tag = o.optString("tag_name").trim()
        if (tag.isBlank()) return null
        val assets = o.optJSONArray("assets")
        val candidates = ArrayList<org.json.JSONObject>()
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name")
                val url = a.optString("browser_download_url")
                if (name.endsWith(".apk", ignoreCase = true) && (url.startsWith("https://") || (BuildConfig.DEBUG && url.startsWith("http://10.0.2.2")))) {
                    candidates.add(a)
                }
            }
        }
        if (candidates.isEmpty()) return null
        // 未传 supportedAbis 时保持原「取第一个」行为（供 Matrix 等其他仓库下载器复用）；
        // 传入本机 ABI 时优先选精确匹配架构，其次通用包；全部不兼容才回退第一个候选。
        var chosen = candidates.first()
        if (supportedAbis.isNotEmpty()) {
            var bestScore = Int.MIN_VALUE
            for (c in candidates) {
                val s = apkAbiMatchScore(c.optString("name"), supportedAbis)
                if (s >= 0 && s > bestScore) {
                    bestScore = s
                    chosen = c
                }
            }
        }
        val apkUrl: String = chosen.optString("browser_download_url")
        val apkSize: Long = chosen.optLong("size", 0L)
        val digest = chosen.optString("digest").lowercase()
        val apkSha256: String? = digest.removePrefix("sha256:").takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
        return UpdateRelease(
            tag = tag,
            version = tag.removePrefix("v").removePrefix("V"),
            name = o.optString("name").ifBlank { "Zhaoxi $tag" },
            notes = o.optString("body").ifBlank { "发现新版本，建议更新。" },
            apkUrl = apkUrl,
            apkSize = apkSize,
            htmlUrl = o.optString("html_url", ""),
            publishedAt = o.optString("published_at"),
            apkSha256 = apkSha256
        )
    }

    fun check(currentVersion: String, endpoint: String = RELEASES_LATEST_URL): UpdateCheckResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", UA)
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                instanceFollowRedirects = true
            }
            val code = conn.responseCode
            if (code != 200) {
                val msg = when (code) {
                    403, 429 -> "GitHub 请求过于频繁，请稍后再试"
                    404 -> "还没有已发布的版本"
                    else -> "GitHub 返回 HTTP " + code
                }
                val msgEn = when (code) {
                    403, 429 -> "GitHub is rate-limiting requests — try again later"
                    404 -> "No releases published yet"
                    else -> "GitHub returned HTTP " + code
                }
                return UpdateCheckResult.Failure(msg, msgEn)
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val rel = parseRelease(text, Build.SUPPORTED_ABIS.toList()) ?: return UpdateCheckResult.Failure("最新 Release 未附带可用的 APK 资产", "The latest release has no usable APK asset")
            if (isNewer(rel.tag, currentVersion)) UpdateCheckResult.Available(rel) else UpdateCheckResult.UpToDate
        } catch (e: SocketTimeoutException) {
            UpdateCheckResult.Failure("连接 GitHub 超时，请检查网络", "Timed out reaching GitHub — check your connection")
        } catch (e: UnknownHostException) {
            UpdateCheckResult.Failure("连接不上 GitHub，请检查网络", "Cannot reach GitHub — check your connection")
        } catch (e: Exception) {
            UpdateCheckResult.Failure("检查更新失败，请稍后再试", "Update check failed — please try again later")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun checkAsync(currentVersion: String, context: Context? = null): UpdateCheckResult = withContext(Dispatchers.IO) {
        // 仅 Debug 构建允许通过本机 SharedPreferences 临时指向本地 mock 端点，用于更新流程验证。
        val endpoint = if (BuildConfig.DEBUG && context != null) {
            context.getSharedPreferences("zhaoxi_update_debug", Context.MODE_PRIVATE)
                .getString("endpoint", null)?.takeIf { it.startsWith("http") } ?: RELEASES_LATEST_URL
        } else RELEASES_LATEST_URL
        check(currentVersion, endpoint)
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { b -> "%02x".format(b.toInt() and 0xff) }
    }

    private fun matchesRelease(file: File, release: UpdateRelease): Boolean {
        if (!file.exists() || file.length() < 100 * 1024) return false
        if (release.apkSize > 0 && file.length() != release.apkSize) return false
        val expected = release.apkSha256 ?: return true
        return runCatching { sha256(file) == expected }.getOrDefault(false)
    }

    /** 最近一次 APK 下载实际使用的通道标签（只含「直连」或「akams 加速」，不含网址与 owner）。 */
    @Volatile var lastUsedChannelLabel: String = ""
        private set

    /** 校验已下载临时文件：大小、PK zip 魔数（防代理返回 HTML 页）与 SHA-256。 */
    private fun verifyPartApk(part: File, release: UpdateRelease, ctx: Context): String? {
        if (!part.exists() || part.length() < 100 * 1024) return "安装包体积异常（过小）"
        if (release.apkSize > 0 && part.length() != release.apkSize) return "安装包大小校验不符"
        val head = ByteArray(4)
        val n = runCatching { part.inputStream().use { it.read(head) } }.getOrDefault(0)
        if (!ReleaseMirrorAccelerator.isZipApkHeader(head.copyOf(maxOf(0, n)))) return "下载内容不是有效安装包"
        if (release.apkSha256 != null) {
            val actual = sha256(part)
            if (actual != release.apkSha256) return "安装包 SHA-256 完整性校验不符"
        }
        // 安装前实机证书门禁：以 .apk 文件解析签名并与本机及官方正式证书双重比对，杜绝签名不符包拉起安装器后才失败
        val (apkPkg, _, cert) = runCatching { PackageHandoffEngine.inspectApkFile(ctx, part) }.getOrDefault(Triple("", 0L, ""))
        PackageHandoffLogic.certCheckError(cert, PackageHandoffEngine.myCertSha256(ctx), requireOfficialLocal = true)?.let { return it }
        if (apkPkg != "com.zhaoxi.app") return "安装包包名不符（$apkPkg）"
        return null
    }

    private suspend fun downloadOneUrl(
        ctx: Context, url: String, part: File, release: UpdateRelease,
        connectMs: Int, readMs: Int, onProgress: (Int) -> Unit
    ) {
        if (part.exists()) part.delete()
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectMs
                readTimeout = readMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "application/octet-stream")
            }
            val code = conn.responseCode
            if (code !in 200..299) throw UpdateException("HTTP $code", "HTTP $code")
            val expectedBytes = release.apkSize.takeIf { it > 0 } ?: conn.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            var read = 0L
            var lastPct = -1
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var winStartMs = System.currentTimeMillis()
                    var winBytes = 0L
                    var slowWindows = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        read += n
                        winBytes += n
                        val nowMs = System.currentTimeMillis()
                        val elapsed = nowMs - winStartMs
                        if (elapsed >= ReleaseMirrorAccelerator.SLOW_WINDOW_MS) {
                            val avgSpeed = winBytes * 1000.0 / elapsed
                            val remaining = if (expectedBytes > 0) (expectedBytes - read) else Long.MAX_VALUE
                            if (ReleaseMirrorAccelerator.shouldSwitchChannelForSlowness(avgSpeed, elapsed, remaining)) {
                                slowWindows++
                                if (slowWindows >= ReleaseMirrorAccelerator.SLOW_WINDOWS_BEFORE_SWITCH) {
                                    throw UpdateException("当前通道过慢（约 ${(avgSpeed / 1024).toInt()} KB/s），自动换下一通道", "Slow mirror, switching channel")
                                }
                            } else slowWindows = 0
                            winStartMs = nowMs
                            winBytes = 0L
                        }
                        if (expectedBytes > 0) {
                            val pct = ((read * 100) / expectedBytes).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                withContext(Dispatchers.Main) { onProgress(pct) }
                            }
                        }
                    }
                }
            }
        } finally {
            conn?.disconnect()
        }
        val err = verifyPartApk(part, release, ctx)
        if (err != null) throw UpdateException(err, err)
        if (part.exists() && part.length() >= 100 * 1024) {
            // 校验通过即交给调用方重命名
        }
    }

    /**
     * 下载最新 Release APK 到应用缓存目录：支持直连与 github.akams.cn 加速节点池自动回退；
     * 全部包统一经 ZIP 魔数、字节大小与 SHA-256 校验，保证镜像下载同样安全可装。
     */
    suspend fun downloadApk(
        context: Context,
        release: UpdateRelease,
        channelMode: String = ReleaseMirrorAccelerator.channelMode(context),
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeVersion = release.version.replace(Regex("[^0-9A-Za-z._-]"), "_")
            val target = File(dir, "zhaoxi-" + safeVersion + ".apk")
            val part = File(dir, "zhaoxi-" + safeVersion + ".tmp.apk")
            if (matchesRelease(target, release)) {
                onProgress(100)
                return@runCatching target
            }
            if (target.exists()) target.delete()

            // 组装加速换通道节点池：内置实测最快节点排最前，叠加 moretools github-proxy 与 akams 节点池（结果内存缓存 6 小时）
            val needMirror = channelMode != ReleaseMirrorAccelerator.CHANNEL_DIRECT_ONLY
            val topBuiltins = ReleaseMirrorAccelerator.DEFAULT_NODE_HOSTS.take(2)
            val mtNodes = if (needMirror) runCatching { ReleaseMirrorAccelerator.fetchMoreToolsPreferredNodes() }.getOrDefault(emptyList()) else emptyList()
            val akamsNodes = if (needMirror) runCatching { ReleaseMirrorAccelerator.fetchAkamsPreferredNodes() }.getOrDefault(emptyList()) else emptyList()
            val mergedNodes = (topBuiltins + mtNodes + akamsNodes + ReleaseMirrorAccelerator.DEFAULT_NODE_HOSTS).distinct()
            val candidates = ReleaseMirrorAccelerator.candidateUrls(channelMode, release.apkUrl, mergedNodes)

            var lastError: String? = null
            for ((label, url) in candidates) {
                try {
                    val isDirect = label == "直连"
                    downloadOneUrl(
                        context, url, part, release,
                        connectMs = if (isDirect) 8_000 else 6_000,
                        readMs = if (isDirect) 16_000 else 12_000,
                        onProgress = onProgress
                    )
                    if (!part.renameTo(target)) {
                        part.copyTo(target, overwrite = true)
                        part.delete()
                    }
                    lastUsedChannelLabel = label
                    withContext(Dispatchers.Main) { onProgress(100) }
                    return@runCatching target
                } catch (e: Exception) {
                    lastError = e.message ?: e.javaClass.simpleName
                    if (part.exists()) part.delete()
                }
            }
            throw UpdateException(
                "本次通道下载未完成（$lastError），可换另一种下载方式重试",
                "Channel download failed ($lastError), please try the other download method"
            )
        }.onFailure {
            File(context.cacheDir, "updates").listFiles()?.filter { f -> f.name.endsWith(".part") }?.forEach { f -> f.delete() }
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    /** 拉起系统安装器；若尚未授权“安装未知应用”，先跳转授权页并返回 false。 */
    fun installApk(context: Context, apk: File): Boolean {
        if (!apk.exists()) return false
        if (!canInstallPackages(context)) {
            openInstallPermission(context)
            return false
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
