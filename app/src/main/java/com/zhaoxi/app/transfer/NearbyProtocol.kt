package com.zhaoxi.app.transfer

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * 附近互传协议（学习 LocalSend Protocol v2 官方公开规范的自研实现，未复制任何 LocalSend 源码）。
 *
 * 核心思想（与 LocalSend 一致）：
 * 1. 无中心服务器：每台设备同时是接收端（内置 HTTP 服务）与发送端（HTTP 客户端）；
 * 2. 自动发现：UDP 组播 224.0.0.167:53317 公告 + POST /api/localsend/v2/register 双向握手，支持手动 IP 兜底；
 * 3. 先元数据握手、用户确认后再传二进制：prepare-upload → 接收端弹窗同意（可部分接收）→ 返回 sessionId 与每文件 token → upload；
 * 4. 取消 / PIN / SHA-256 校验 / 浏览器直接链接下载（反向 Download API）。
 */
object NearbyProtocol {
    const val DEFAULT_PORT = 53317
    const val MULTICAST_GROUP = "224.0.0.167"
    const val MULTICAST_PORT = 53317
    const val API = "/api/localsend/v2"
    const val PROTOCOL_VERSION = "2.0"
    const val MAX_FILE_SIZE = 4L * 1024 * 1024 * 1024 // 4 GiB（LocalSend 默认同类大文件场景，不做 2GB 硬砍）
    const val MAX_FILES_PER_SESSION = 200
    const val MAX_HEADER_BYTES = 64 * 1024

    data class PeerInfo(
        val alias: String,
        val deviceModel: String,
        val deviceType: String,
        val fingerprint: String,
        val port: Int,
        val protocol: String = "http",
        val download: Boolean = true,
        val version: String = PROTOCOL_VERSION
    ) {
        fun toJson(announce: Boolean? = null): JSONObject = JSONObject().apply {
            put("alias", alias)
            put("version", version)
            put("deviceModel", deviceModel)
            put("deviceType", deviceType)
            put("fingerprint", fingerprint)
            put("port", port)
            put("protocol", protocol)
            put("download", download)
            if (announce != null) put("announce", announce)
        }

        companion object {
            fun fromJson(o: JSONObject): PeerInfo? {
                val alias = o.optString("alias", "").trim()
                val fp = o.optString("fingerprint", "").trim()
                val port = o.optInt("port", DEFAULT_PORT)
                if (alias.isEmpty() || fp.isEmpty() || port !in 1..65535) return null
                return PeerInfo(
                    alias = alias.take(80),
                    deviceModel = o.optString("deviceModel", "Android").take(60).ifBlank { "Android" },
                    deviceType = o.optString("deviceType", "mobile").ifBlank { "mobile" },
                    fingerprint = fp.take(128),
                    port = port,
                    protocol = o.optString("protocol", "http").ifBlank { "http" },
                    download = o.optBoolean("download", false)
                )
            }
        }
    }

    data class FileOffer(
        val id: String,
        val fileName: String,
        val size: Long,
        val fileType: String,
        val sha256: String
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("id", id)
            put("fileName", fileName)
            put("size", size)
            put("fileType", fileType)
            if (sha256.isNotBlank()) put("sha256", sha256)
        }

        companion object {
            fun fromJson(idKey: String, o: JSONObject): FileOffer? {
                val size = o.optLong("size", -1L)
                if (size < 0L || size > MAX_FILE_SIZE) return null
                val name = safeFileName(o.optString("fileName", "file"))
                val sha = o.optString("sha256", "").trim().lowercase()
                if (sha.isNotEmpty() && !sha.matches(Regex("[0-9a-f]{64}"))) return null
                val id = idKey.ifBlank { o.optString("id", name) }.take(120)
                return FileOffer(id, name, size, o.optString("fileType", "application/octet-stream").take(120), sha)
            }
        }
    }

    fun safeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
            .filter { it.code >= 32 && it.code != 127 }
            .trim().trimStart('.')
            .take(180)
        return base.ifBlank { "file" }
    }

    fun parseOffers(filesObj: JSONObject): LinkedHashMap<String, FileOffer>? {
        if (filesObj.length() == 0 || filesObj.length() > MAX_FILES_PER_SESSION) return null
        val out = LinkedHashMap<String, FileOffer>()
        val keys = filesObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val f = filesObj.optJSONObject(k) ?: return null
            val offer = FileOffer.fromJson(k, f) ?: return null
            out[offer.id] = offer
        }
        return if (out.isEmpty()) null else out
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun urlEncode(s: String): String = URLEncoder.encode(s, StandardCharsets.UTF_8.name())
    fun urlDecode(s: String): String = URLDecoder.decode(s, StandardCharsets.UTF_8.name())

    fun parseQuery(pathAndQuery: String): Pair<String, Map<String, String>> {
        val idx = pathAndQuery.indexOf('?')
        if (idx < 0) return pathAndQuery to emptyMap()
        val path = pathAndQuery.substring(0, idx)
        val q = pathAndQuery.substring(idx + 1)
        val map = HashMap<String, String>()
        for (part in q.split('&')) {
            if (part.isEmpty()) continue
            val eq = part.indexOf('=')
            if (eq < 0) map[urlDecode(part)] = "" else map[urlDecode(part.substring(0, eq))] = urlDecode(part.substring(eq + 1))
        }
        return path to map
    }

    fun buildQuery(params: Map<String, String>): String {
        if (params.isEmpty()) return ""
        return params.entries.joinToString("&", prefix = "?") { "${urlEncode(it.key)}=${urlEncode(it.value)}" }
    }

    // ------------------------------------------------------------------ HTTP/1.1 字节级编解码（基于同一 BufferedInputStream，不丢预读字节）

    class HttpParseException(val status: Int = 400, message: String) : Exception(message)

    data class HttpRequest(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val bodyLength: Long?,
        val chunked: Boolean
    )

    private fun readLineRaw(inp: InputStream, limit: Int = 16 * 1024): String? {
        val buf = ByteArrayOutputStream()
        while (true) {
            val b = inp.read()
            if (b < 0) {
                if (buf.size() == 0) return null
                break
            }
            if (b.toInt() == '\n'.code) break
            if (b.toInt() != '\r'.code) buf.write(b)
            if (buf.size() > limit) throw HttpParseException(431, "Header line too long")
        }
        return buf.toString(StandardCharsets.UTF_8.name()).trim()
    }

    /** 从输入流读取请求行与请求头；必须在同一个 BufferedInputStream 上继续读请求体。 */
    fun readRequestHead(inp: InputStream): HttpRequest? {
        val reqLine = readLineRaw(inp) ?: return null
        if (reqLine.isBlank()) return null
        val parts = reqLine.split(' ')
        if (parts.size != 3) throw HttpParseException(400, "Bad request line")
        val headers = HashMap<String, String>()
        var total = 0
        while (true) {
            val line = readLineRaw(inp) ?: throw HttpParseException(400, "Unexpected EOF in headers")
            total += line.length + 2
            if (total > MAX_HEADER_BYTES) throw HttpParseException(431, "Headers too large")
            if (line.isEmpty()) break
            val c = line.indexOf(':')
            if (c <= 0) throw HttpParseException(400, "Bad header")
            headers[line.substring(0, c).trim().lowercase()] = line.substring(c + 1).trim()
        }
        val (path, query) = parseQuery(parts[1])
        val len = headers["content-length"]?.toLongOrNull()
        if (headers["content-length"] != null && (len == null || len < 0 || len > MAX_FILE_SIZE)) {
            throw HttpParseException(400, "Bad content-length")
        }
        val chunked = headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true
        return HttpRequest(parts[0].uppercase(), path, query, headers, len, chunked)
    }

    fun readJsonBody(inp: InputStream, req: HttpRequest, maxBytes: Int = 2 * 1024 * 1024): ByteArray {
        val raw: ByteArray
        if (req.chunked) {
            val out = ByteArrayOutputStream()
            while (true) {
                val line = readLineRaw(inp) ?: throw HttpParseException(400, "EOF in chunk size")
                val hex = line.substringBefore(';').trim()
                val n = hex.toIntOrNull(16) ?: throw HttpParseException(400, "Bad chunk size")
                if (n == 0) { readLineRaw(inp); break }
                if (out.size() + n > maxBytes) throw HttpParseException(413, "Body too large")
                val chunk = ByteArray(n)
                var off = 0
                while (off < n) {
                    val r = inp.read(chunk, off, n - off)
                    if (r < 0) throw HttpParseException(400, "EOF in chunk")
                    off += r
                }
                out.write(chunk)
                readLineRaw(inp) // trailing CRLF
            }
            raw = out.toByteArray()
        } else {
            val len = (req.bodyLength ?: 0L).toInt()
            if (len > maxBytes) throw HttpParseException(413, "JSON body too large")
            raw = readExact(inp, len) ?: throw HttpParseException(400, "Short body")
        }
        return raw
    }

    fun readExact(inp: InputStream, n: Int): ByteArray? {
        val out = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = inp.read(out, off, n - off)
            if (r < 0) return null
            off += r
        }
        return out
    }

    fun reasonPhrase(code: Int): String = when (code) {
        200 -> "OK"; 204 -> "No Content"; 400 -> "Bad Request"; 401 -> "Unauthorized"
        403 -> "Forbidden"; 404 -> "Not Found"; 409 -> "Conflict"; 413 -> "Payload Too Large"
        422 -> "Unprocessable Entity"; 429 -> "Too Many Requests"; 500 -> "Internal Server Error"
        else -> "Status $code"
    }

    fun writeResponse(
        out: OutputStream,
        code: Int,
        body: ByteArray = ByteArray(0),
        contentType: String = "application/json; charset=utf-8",
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(code).append(' ').append(reasonPhrase(code)).append("\r\n")
        sb.append("Content-Type: ").append(contentType).append("\r\n")
        sb.append("Content-Length: ").append(body.size).append("\r\n")
        sb.append("Connection: close\r\n")
        for ((k, v) in extraHeaders) sb.append(k).append(": ").append(v).append("\r\n")
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
        if (code != 204 && body.isNotEmpty()) out.write(body)
        out.flush()
    }

    fun writeResponseHeader(
        out: OutputStream,
        code: Int,
        contentLength: Long?,
        contentType: String = "application/octet-stream",
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(code).append(' ').append(reasonPhrase(code)).append("\r\n")
        sb.append("Content-Type: ").append(contentType).append("\r\n")
        if (contentLength != null) sb.append("Content-Length: ").append(contentLength).append("\r\n")
        sb.append("Connection: close\r\n")
        for ((k, v) in extraHeaders) sb.append(k).append(": ").append(v).append("\r\n")
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
        out.flush()
    }

    fun writePostRequest(
        out: OutputStream,
        pathAndQuery: String,
        body: ByteArray,
        contentType: String = "application/json; charset=utf-8"
    ) {
        val sb = StringBuilder()
        sb.append("POST ").append(pathAndQuery).append(" HTTP/1.1\r\n")
        sb.append("Content-Type: ").append(contentType).append("\r\n")
        sb.append("Content-Length: ").append(body.size).append("\r\n")
        sb.append("Connection: close\r\n\r\n")
        out.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    data class HttpClientResponse(val code: Int, val headers: Map<String, String>, val body: ByteArray)

    /** 读取元数据类响应（JSON / 短文本，长度受 maxBytes 限制）。 */
    fun readClientResponse(inp: InputStream, maxBytes: Int = 8 * 1024 * 1024): HttpClientResponse {
        val statusLine = readLineRaw(inp) ?: throw HttpParseException(502, "Empty response from peer")
        val parts = statusLine.split(' ')
        if (parts.size < 2 || !parts[0].startsWith("HTTP/")) throw HttpParseException(502, "Bad HTTP status line")
        val code = parts[1].toIntOrNull() ?: throw HttpParseException(502, "Bad status code")
        val headers = HashMap<String, String>()
        while (true) {
            val line = readLineRaw(inp) ?: throw HttpParseException(502, "EOF in response headers")
            if (line.isEmpty()) break
            val c = line.indexOf(':')
            if (c > 0) headers[line.substring(0, c).trim().lowercase()] = line.substring(c + 1).trim()
        }
        if (code == 204 || code == 304) return HttpClientResponse(code, headers, ByteArray(0))
        if (headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true) {
            val out = ByteArrayOutputStream()
            while (true) {
                val szLine = readLineRaw(inp) ?: throw HttpParseException(502, "EOF chunk")
                val n = szLine.substringBefore(';').trim().toIntOrNull(16) ?: throw HttpParseException(502, "Bad chunk size")
                if (n == 0) { readLineRaw(inp); break }
                if (out.size() + n > maxBytes) throw HttpParseException(502, "Response too large")
                val chunk = readExact(inp, n) ?: throw HttpParseException(502, "Short chunk")
                out.write(chunk)
                readLineRaw(inp)
            }
            return HttpClientResponse(code, headers, out.toByteArray())
        }
        val len = headers["content-length"]?.toLongOrNull()
        if (len != null) {
            if (len > maxBytes) throw HttpParseException(502, "Response too large")
            val b = readExact(inp, len.toInt()) ?: throw HttpParseException(502, "Short response body")
            return HttpClientResponse(code, headers, b)
        }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < maxBytes) {
            val r = inp.read(buf, 0, minOf(buf.size, maxBytes - out.size()))
            if (r < 0) break
            out.write(buf, 0, r)
        }
        return HttpClientResponse(code, headers, out.toByteArray())
    }

    // ------------------------------------------------------------------ 浏览器链接下载页面（Section 5 机制）

    fun htmlEscape(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun renderShareHtml(alias: String, sessionId: String, files: List<FileOffer>, pin: String): String {
        val rows = files.joinToString("\n") { f ->
            val href = "$API/download?sessionId=${urlEncode(sessionId)}&fileId=${urlEncode(f.id)}" +
                (if (pin.isNotEmpty()) "&pin=${urlEncode(pin)}" else "")
            """<li><div class="info"><div class="fn">${htmlEscape(f.fileName)}</div><div class="fs">${formatBytes(f.size)}</div></div><a class="btn" href="$href">下载</a></li>"""
        }
        return """<!doctype html>
<html lang="zh-CN"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>朝夕文件互传 - ${htmlEscape(alias)}</title>
<style>
body{font-family:-apple-system,"Microsoft YaHei",sans-serif;background:#f5f7f6;color:#182320;margin:0;padding:28px 16px}
.box{max-width:560px;margin:0 auto;background:#fff;border-radius:18px;padding:22px;box-shadow:0 4px 20px rgba(0,0,0,.06)}
h1{font-size:20px;margin:0 0 6px}.sub{color:#667;font-size:13px;margin-bottom:18px}
ul{list-style:none;padding:0;margin:0}li{display:flex;align-items:center;justify-content:space-between;gap:12px;padding:12px 0;border-bottom:1px solid #eee}
.fn{font-weight:600;font-size:14px;word-break:break-all}.fs{color:#778;font-size:12px;margin-top:3px}
.btn{background:#0e9b82;color:#fff;text-decoration:none;padding:8px 18px;border-radius:99px;font-size:13px;font-weight:600;white-space:nowrap}
</style></head><body><div class="box">
<h1>📥 来自「${htmlEscape(alias)}」的文件</h1>
<div class="sub">同一局域网内直连下载，共 ${files.size} 个文件，不经任何云端服务器。</div>
<ul>$rows</ul>
</div></body></html>"""
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format("%.1f MB", mb)
        return String.format("%.2f GB", mb / 1024.0)
    }

    fun formatSpeed(bps: Long): String {
        if (bps <= 0) return ""
        return formatBytes(bps) + "/s"
    }
}
