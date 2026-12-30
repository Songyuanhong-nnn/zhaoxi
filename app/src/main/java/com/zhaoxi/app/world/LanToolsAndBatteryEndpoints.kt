package com.zhaoxi.app.world

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.StatFs
import com.zhaoxi.app.battery.BatteryShareEngine
import com.zhaoxi.app.media.MediaTrimmer
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore

/**
 * 局域网扩展 HTTP 端点（挂载在 WorldService 的 8765 端口服务上，与小镇房间共用同一端口，用户只需记一个端口）：
 * - GET  /tools                       工具集广播网页（PC / MacBook / iPhone / 另一台手机浏览器直接访问）
 * - GET  /tools/manifest.webmanifest  PWA 清单（支持桌面「安装应用」/ iPhone「添加到主屏幕」）
 * - GET  /tools/icon-192.png / 512.png PWA 与苹果触控图标
 * - GET  /api/tools/info              工具门户元信息
 * - POST /api/tools/trim?startMs=&endMs=&name=  上传音视频二进制，由本机无损处理后生成任务 ID
 * - GET  /api/tools/trim/status?id=    查询处理进度与前后参数对比报告
 * - GET  /api/tools/trim/download?id=[&inline=1]  下载处理结果（inline=1 供网页内播放器预览）
 * - GET  /api/battery                 读取本机与附近设备电量/拓扑节点 JSON
 * - GET  /api/battery/report?...      电脑/浏览器上报自身电量（支持 Web Battery API 或手动值）
 */
object LanToolsAndBatteryEndpoints {
    private const val MAX_UPLOAD_BYTES = 1_500_000_000 // 1.5 GB 上限保护手机存储
    private val executor = Executors.newCachedThreadPool()
    private val semaphore = Semaphore(2, true) // 同时最多并行处理 2 个媒体剪辑任务，保护手机性能

    private class TrimJob(val id: String, val dir: File, val displayName: String) {
        @Volatile var status: String = "processing" // processing / done / error
        @Volatile var progress: Float = 0.05f
        @Volatile var report: JSONObject? = null
        @Volatile var error: String? = null
        @Volatile var outFile: File? = null
        val createdAt: Long = System.currentTimeMillis()
    }

    private val jobs = ConcurrentHashMap<String, TrimJob>()

    @Volatile private var icon192: ByteArray? = null
    @Volatile private var icon512: ByteArray? = null

    fun handle(route: String, query: Map<String, String>, method: String, ins: InputStream, contentLength: Int, context: Context, out: OutputStream): Boolean {
        val appCtx = context.applicationContext
        return when {
            route == "/tools" || route == "/tools/" -> {
                val bytes = runCatching { appCtx.assets.open("tools_portal.html").use { it.readBytes() } }.getOrNull()
                if (bytes != null) writeBytes(out, 200, "OK", "text/html; charset=utf-8", bytes)
                else writeJson(out, JSONObject().put("ok", false).put("message", "缺少 tools_portal.html 资源"), 500)
                true
            }
            route == "/tools/manifest.webmanifest" || route == "/tools/manifest.json" -> {
                val m = JSONObject().apply {
                    put("name", "朝夕工具集（局域网 Beta）")
                    put("short_name", "朝夕工具")
                    put("description", "在电脑、iPhone、MacBook 浏览器里使用同一网络下手机提供的无损音视频剪辑工具")
                    put("start_url", "/tools")
                    put("scope", "/")
                    put("display", "standalone")
                    put("background_color", "#F7F4EC")
                    put("theme_color", "#1F4E48")
                    put("icons", org.json.JSONArray().apply {
                        put(JSONObject().apply { put("src", "/tools/icon-192.png"); put("sizes", "192x192"); put("type", "image/png"); put("purpose", "any maskable") })
                        put(JSONObject().apply { put("src", "/tools/icon-512.png"); put("sizes", "512x512"); put("type", "image/png"); put("purpose", "any maskable") })
                    })
                }
                writeBytes(out, 200, "OK", "application/manifest+json; charset=utf-8", m.toString().toByteArray(Charsets.UTF_8))
                true
            }
            route == "/tools/icon-192.png" || route == "/tools/icon-512.png" -> {
                val targetSize = if (route.contains("512")) 512 else 192
                val cached = if (targetSize == 512) icon512 else icon192
                val png = cached ?: makeIconPng(appCtx, targetSize)
                if (targetSize == 512) icon512 = png else icon192 = png
                if (png != null) writeBytes(out, 200, "OK", "image/png", png)
                else writeBytes(out, 404, "Not Found", "text/plain", ByteArray(0))
                true
            }
            route == "/api/tools/info" -> {
                writeJson(out, JSONObject().apply {
                    put("ok", true); put("beta", true)
                    put("app", "zhaoxi-android-tools"); put("version", "2.19.0")
                    put("port", WorldService.currentPort())
                    put("device", android.os.Build.MODEL)
                    put("tools", org.json.JSONArray().apply {
                        put(JSONObject().apply { put("id", "av_trim"); put("name", "无损音视频剪辑"); put("status", "ready"); put("badge", "Beta 可用") })
                        put(JSONObject().apply { put("id", "reserved_doc"); put("name", "文档智能整理"); put("status", "reserved"); put("badge", "预留工具位") })
                        put(JSONObject().apply { put("id", "reserved_img"); put("name", "批量图片处理"); put("status", "reserved"); put("badge", "预留工具位") })
                    })
                })
                true
            }
            route == "/api/tools/trim" && method == "POST" -> {
                pruneOldJobs()
                val startMs = query["startMs"]?.toLongOrNull() ?: 0L
                val endMs = query["endMs"]?.toLongOrNull() ?: 0L
                val displayName = (query["name"] ?: "media.mp4").substringAfterLast('/').substringAfterLast('\\').take(80).ifBlank { "media.mp4" }
                try {
                    MediaTrimmer.validateRange(startMs, endMs)
                } catch (e: MediaTrimmer.TrimException) {
                    writeJson(out, JSONObject().put("ok", false).put("message", e.userMsg), 400)
                    return true
                }
                if (contentLength <= 0) {
                    writeJson(out, JSONObject().put("ok", false).put("message", "上传内容为空（需带 Content-Length）"), 400)
                    return true
                }
                if (contentLength.toLong() > MAX_UPLOAD_BYTES) {
                    writeJson(out, JSONObject().put("ok", false).put("message", "文件超过 1.5 GB 局域网传输保护上限，请先分段或用本机 App 剪辑"), 413)
                    return true
                }
                // 磁盘可用空间预检（源文件 + 输出文件约 2 倍所需空间 + 100MB 余量）
                runCatching {
                    val st = StatFs(appCtx.cacheDir.absolutePath)
                    val free = st.availableBytes
                    if (free < contentLength.toLong() * 2L + 100L * 1048576L) {
                        writeJson(out, JSONObject().put("ok", false).put("message", "手机可用存储空间不足（需约 ${"%.0f".format(contentLength * 2.0 / 1048576)} MB 空闲空间）"), 507)
                        return true
                    }
                }

                val jobId = UUID.randomUUID().toString().replace("-", "").take(16)
                val jobDir = File(appCtx.cacheDir, "lan_trim_jobs/$jobId").apply { mkdirs() }
                val rawExt = displayName.substringAfterLast('.', "mp4").lowercase().let { if (it.matches(Regex("[a-z0-9]{1,5}"))) it else "mp4" }
                val inFile = File(jobDir, "upload.$rawExt")
                try {
                    writeExactStreamToFile(ins, contentLength, inFile)
                } catch (t: Throwable) {
                    runCatching { jobDir.deleteRecursively() }
                    writeJson(out, JSONObject().put("ok", false).put("message", "上传中断或网络超时（${t.message?.take(30)}），请重新上传"), 400)
                    return true
                }

                val job = TrimJob(jobId, jobDir, displayName)
                jobs[jobId] = job
                executor.execute {
                    try {
                        semaphore.acquire()
                        job.progress = 0.06f
                        val (outF, rep) = MediaTrimmer.trim(appCtx, inFile, displayName, jobDir, startMs, endMs) { p ->
                            job.progress = (0.06f + p * 0.92f).coerceIn(0.06f, 0.98f)
                        }
                        job.outFile = outF
                        job.report = reportToJson(rep)
                        job.progress = 1f
                        job.status = "done"
                        // 处理完立即删除上传的原始临时文件，只保留导出结果
                        runCatching { inFile.delete() }
                    } catch (e: Throwable) {
                        job.status = "error"
                        job.error = e.message?.take(120) ?: "处理失败"
                        runCatching { inFile.delete() }
                    } finally {
                        runCatching { semaphore.release() }
                    }
                }

                writeJson(out, JSONObject().put("ok", true).put("jobId", jobId).put("bytes", contentLength).put("message", "已接收文件，正在本机无损处理"))
                true
            }
            route == "/api/tools/trim/status" -> {
                val id = query["id"].orEmpty()
                val job = jobs[id]
                if (job == null) {
                    writeJson(out, JSONObject().put("ok", false).put("status", "not_found").put("message", "任务不存在或已过期清理"), 404)
                } else {
                    writeJson(out, JSONObject().apply {
                        put("ok", true); put("jobId", id); put("status", job.status)
                        put("progress", job.progress.toDouble().coerceIn(0.0, 1.0))
                        job.report?.let { put("report", it) }
                        job.error?.let { put("error", it) }
                    })
                }
                true
            }
            route == "/api/tools/trim/download" -> {
                val id = query["id"].orEmpty()
                val job = jobs[id]
                val f = job?.outFile
                if (job == null || f == null || !f.exists()) {
                    writeJson(out, JSONObject().put("ok", false).put("message", "文件尚未就绪或已过期"), 404)
                    return true
                }
                val mime = runCatching { job.report?.optString("mimeType") }.getOrNull().orEmpty().ifBlank { "application/octet-stream" }
                val inline = query["inline"] == "1"
                val encName = URLEncoder.encode(f.name, "UTF-8").replace("+", "%20")
                val disposition = (if (inline) "inline" else "attachment") + "; filename=\"trimmed.${f.extension}\"; filename*=UTF-8''$encName"
                val header = "HTTP/1.1 200 OK\r\nContent-Type: $mime\r\nContent-Length: ${f.length()}\r\n" +
                    "Content-Disposition: $disposition\r\n" +
                    "Cache-Control: no-store\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Expose-Headers: Content-Disposition\r\n" +
                    "Accept-Ranges: none\r\nConnection: close\r\n\r\n"
                try {
                    out.write(header.toByteArray(Charsets.US_ASCII))
                    f.inputStream().use { insF ->
                        val buf = ByteArray(128 * 1024)
                        while (true) {
                            val n = insF.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                        }
                    }
                    out.flush()
                } catch (_: Exception) { /* 客户端中途取消下载 */ }
                true
            }
            route == "/api/battery" -> {
                writeJson(out, BatteryShareEngine.snapshotJson(appCtx))
                true
            }
            route == "/api/battery/report" -> {
                val id = query["id"].orEmpty().take(48)
                val bat = query["bat"]?.toIntOrNull() ?: -1
                if (id.isBlank() || bat !in 0..100) {
                    writeJson(out, JSONObject().put("ok", false).put("message", "缺少合法的 id 或 bat(0-100) 参数"), 400)
                    return true
                }
                BatteryShareEngine.reportWebPeer(
                    id = id, name = (query["name"] ?: "电脑浏览器").take(24), model = (query["model"] ?: "").take(40),
                    os = (query["os"] ?: "Web").take(40), type = (query["type"]?.toIntOrNull() ?: 3).coerceIn(1, 6),
                    bat = bat, chg = query["chg"] == "1" || query["chg"] == "true", sourceApp = "网页上报"
                )
                writeJson(out, JSONObject().put("ok", true).put("message", "已更新本设备电量到附近拓扑"))
                true
            }
            else -> false
        }
    }

    private fun reportToJson(r: MediaTrimmer.TrimReport): JSONObject = JSONObject().apply {
        put("method", r.method); put("inputFileName", r.inputFileName); put("outputFileName", r.outputFileName)
        put("mimeType", r.mimeType); put("container", r.container)
        put("inputDurationMs", r.inputDurationMs); put("outputDurationMs", r.outputDurationMs)
        put("requestedStartMs", r.requestedStartMs); put("requestedEndMs", r.requestedEndMs)
        put("actualStartMs", r.actualStartMs); put("actualEndMs", r.actualEndMs)
        put("width", r.width); put("height", r.height); put("hasVideo", r.hasVideo); put("hasAudio", r.hasAudio)
        put("fpsLabel", r.fpsLabel); put("codecLabel", r.codecLabel)
        put("sampleRateHz", r.sampleRateHz); put("channels", r.channels); put("bitrateKbps", r.bitrateKbps)
        put("inputBytes", r.inputBytes); put("outputBytes", r.outputBytes); put("note", r.note)
    }

    private fun makeIconPng(context: Context, size: Int): ByteArray? = runCatching {
        val raw = BitmapFactory.decodeResource(context.resources, com.zhaoxi.app.R.mipmap.ic_launcher) ?: return null
        val scaled = if (raw.width == size && raw.height == size) raw else Bitmap.createScaledBitmap(raw, size, size, true)
        val out = java.io.ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
    }.getOrNull()

    private fun writeExactStreamToFile(ins: InputStream, total: Int, dest: File) {
        dest.outputStream().use { outs ->
            val buf = ByteArray(128 * 1024)
            var remaining = total
            while (remaining > 0) {
                val n = ins.read(buf, 0, minOf(buf.size, remaining))
                if (n <= 0) throw java.io.IOException("客户端提前断开了上传连接（还差 ${remaining} 字节）")
                outs.write(buf, 0, n)
                remaining -= n
            }
            outs.flush()
        }
    }

    private fun pruneOldJobs() {
        val now = System.currentTimeMillis()
        for ((k, j) in jobs) {
            if (now - j.createdAt > 30 * 60_000L) {
                jobs.remove(k)
                runCatching { j.dir.deleteRecursively() }
            }
        }
    }

    private fun writeJson(out: OutputStream, obj: JSONObject, code: Int = 200) {
        writeBytes(out, code, if (code == 200) "OK" else "Error", "application/json; charset=utf-8", obj.toString().toByteArray(Charsets.UTF_8))
    }

    private fun writeBytes(out: OutputStream, code: Int, reason: String, mime: String, bytes: ByteArray) {
        val header = "HTTP/1.1 $code $reason\r\nContent-Type: $mime\r\nContent-Length: ${bytes.size}\r\n" +
            "Cache-Control: no-store\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: *\r\n" +
            "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\nAccess-Control-Allow-Private-Network: true\r\n" +
            "Access-Control-Expose-Headers: Content-Disposition\r\nConnection: close\r\n\r\n"
        try {
            out.write(header.toByteArray(Charsets.US_ASCII))
            if (bytes.isNotEmpty()) out.write(bytes)
            out.flush()
        } catch (_: Exception) { }
    }
}
