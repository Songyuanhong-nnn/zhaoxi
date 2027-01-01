package com.zhaoxi.app.update

import android.content.Context
import android.os.Build
import com.zhaoxi.app.util.LinkResolver
import com.zhaoxi.app.util.VaultTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 项目 App 内直接下载器：下载全过程只通过 HTTPS 请求 Release 元数据与安装包资产，不启动浏览器、不打开仓库网页。
 * 接口地址在静态代码中以编码串存放（VaultTokens），仅在发起网络请求前由 LinkResolver 在内存中还原。
 */
object DirectProjectDownloader {
    data class AssetInfo(val name: String, val downloadUrl: String, val size: Long, val sha256: String?)
    data class ReleaseInfo(val tag: String, val apk: AssetInfo?, val html: AssetInfo?)

    fun apiTokenFor(projectKey: String): String = when (projectKey) {
        "battery" -> VaultTokens.C1
        else -> VaultTokens.B1
    }

    /** 从 Release JSON 解析可用 APK 与 HTML 资产（纯逻辑便于 JVM 单测，不依赖真实网络）。 */
    fun parseReleaseAssets(json: String, supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList()): ReleaseInfo? {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        if (o.optBoolean("draft", false) || o.optBoolean("prerelease", false)) return null
        val tag = o.optString("tag_name").trim()
        if (tag.isBlank()) return null
        val arr = o.optJSONArray("assets") ?: return ReleaseInfo(tag, null, null)
        val apks = ArrayList<AssetInfo>()
        var htmlAsset: AssetInfo? = null
        for (i in 0 until arr.length()) {
            val a = arr.optJSONObject(i) ?: continue
            val name = a.optString("name")
            val url = a.optString("browser_download_url")
            if (url.isBlank()) continue
            val size = a.optLong("size", 0L)
            val dig = a.optString("digest", "").removePrefix("sha256:").lowercase()
            val sha = dig.takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
            val info = AssetInfo(name, url, size, sha)
            when {
                name.endsWith(".apk", ignoreCase = true) -> apks.add(info)
                name.endsWith(".html", ignoreCase = true) && htmlAsset == null -> htmlAsset = info
            }
        }
        val chosen = apks.maxByOrNull { UpdateChecker.apkAbiMatchScore(it.name, supportedAbis) }?.let { best ->
            if (UpdateChecker.apkAbiMatchScore(best.name, supportedAbis) < 0) apks.firstOrNull() else best
        }
        return ReleaseInfo(tag, chosen, htmlAsset)
    }

    private suspend fun httpGetString(url: String, ua: String): String = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", ua)
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw UpdateException("获取版本信息失败（HTTP $code）", "HTTP $code")
            text
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchLatestRelease(projectKey: String): ReleaseInfo = withContext(Dispatchers.IO) {
        val apiUrl = LinkResolver.open(apiTokenFor(projectKey))
        val json = httpGetString(apiUrl, "Zhaoxi-InApp-Asset-Client")
        parseReleaseAssets(json) ?: throw UpdateException("未找到可下载的安装包版本", "No asset")
    }

    private suspend fun downloadAssetTo(ctx: Context, asset: AssetInfo, destFile: File, ua: String, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            destFile.parentFile?.mkdirs()
            val part = File(destFile.absolutePath + ".part")
            if (part.exists()) part.delete()
            val conn = (URL(asset.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", ua)
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) throw UpdateException("下载失败（HTTP $code）", "HTTP $code")
                val expected = asset.size.takeIf { it > 0 } ?: conn.contentLengthLong
                val md = MessageDigest.getInstance("SHA-256")
                var read = 0L
                var lastPct = -1
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            md.update(buf, 0, n)
                            read += n
                            if (expected > 0) {
                                val pct = ((read * 100) / expected).toInt().coerceIn(0, 99)
                                if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                            }
                        }
                    }
                }
                val sha = md.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
                if (asset.sha256 != null && sha != asset.sha256) throw UpdateException("文件校验不一致，已中止以防损坏", "SHA mismatch")
                if (read < 500 || (expected > 0 && read != expected)) throw UpdateException("下载内容不完整，请重试", "Incomplete")
                if (destFile.exists()) destFile.delete()
                if (!part.renameTo(destFile)) throw UpdateException("保存文件失败", "Rename failed")
                onProgress(100)
                destFile
            } catch (e: Exception) {
                runCatching { if (part.exists()) part.delete() }
                throw e
            } finally {
                conn.disconnect()
            }
        }

    suspend fun downloadApk(ctx: Context, projectKey: String, onProgress: (Int) -> Unit): File {
        val rel = fetchLatestRelease(projectKey)
        val apk = rel.apk ?: throw UpdateException("最新版本暂未提供安卓安装包", "No APK")
        val target = File(ctx.cacheDir, "updates/direct_${projectKey}_${rel.tag}.apk")
        return downloadAssetTo(ctx, apk, target, "Zhaoxi-InApp-Asset-Client", onProgress)
    }

    /** 下载矩阵网页 HTML 版到应用私有目录（App 内直接下载与离线打开，不打开外部网站）。 */
    suspend fun downloadMatrixHtml(ctx: Context, onProgress: (Int) -> Unit): File {
        val rel = runCatching { fetchLatestRelease("matrix") }.getOrNull()
        val htmlAsset = rel?.html ?: AssetInfo("matrix-reducer.html", LinkResolver.open(VaultTokens.B2), 0L, null)
        val target = File(ctx.filesDir, "offline_tools/matrix-reducer.html")
        return downloadAssetTo(ctx, htmlAsset, target, "Zhaoxi-InApp-Html-Client", onProgress)
    }

    fun installOrRequestPermission(ctx: Context, apk: File): Boolean = UpdateChecker.installApk(ctx, apk)
}
