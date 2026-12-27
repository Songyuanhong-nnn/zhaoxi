package com.zhaoxi.app.remote

import java.security.MessageDigest
import java.util.Base64
import java.util.Locale

/**
 * 朝夕双端文件互传 · 协议与纯逻辑（v2.8.0）。
 *
 * 与远控共用配对码、Wi-Fi / 热点 / 蓝牙通道，但文件字节流走**独立的文件服务端口**
 * （TCP 47812 或控制端随机端口；蓝牙 ZhaoxiFile RFCOMM UUID），因此传 200 MB 视频
 * 不会阻塞翻页 / 点击指令，也不会把二进制里的换行混进文本指令流。
 *
 * 文件通道握手（UTF-8 单行）：
 *   ZHAOXI_FILE_V1|<4 位配对码>|PUT|<size>|<name_b64>|<mime_b64>|<sha256Hex>
 * 服务端回 OK 后，客户端写恰好 size 字节裸二进制并 shutdownOutput()；
 * 服务端校验长度与 SHA-256，落盘后回 OK DONE|<sha256Hex> 或 ERR <原因>。
 *
 * 方向对称：谁发文件谁连对方的文件服务端口；控制端与被控端都监听自己的文件服务，
 * 因此支持「控制端 → 被控端」和「被控端 → 控制端」双向发送。
 */
object RemoteFileProtocol {
    const val FILE_PORT = 47812
    const val BT_FILE_UUID = "b8e3a42c-5d17-4f0a-93c2-1a7f6e5d4b90"
    const val BT_FILE_SERVICE_NAME = "ZhaoxiFile"
    const val MAGIC = "ZHAOXI_FILE_V1"
    const val OP_PUT = "PUT"
    const val CHUNK_SIZE = 64 * 1024
    const val MAX_FILE_SIZE = 2L * 1024 * 1024 * 1024 // 2 GiB

    const val ERR_PIN = "PIN"
    const val ERR_FORMAT = "FORMAT"
    const val ERR_TOO_LARGE = "TOO_LARGE"
    const val ERR_EMPTY = "EMPTY"
    const val ERR_HASH = "HASH"
    const val ERR_IO = "IO"
    const val ERR_CANCELLED = "CANCELLED"
    const val ERR_STORAGE = "STORAGE"

    enum class Kind { IMAGE, VIDEO, DOC, OTHER }

    data class Handshake(
        val pin: String,
        val op: String,
        val size: Long,
        val name: String,
        val mime: String,
        val sha256: String
    )

    fun encodeB64(raw: String): String = Base64.getEncoder().encodeToString(raw.toByteArray(Charsets.UTF_8))

    fun decodeB64(b64: String): String =
        String(Base64.getDecoder().decode(b64), Charsets.UTF_8)

    /** 去掉路径分隔符与控制字符，防路径穿越，名字最长 120 字符。 */
    fun safeName(raw: String): String {
        val cleaned = raw.substringAfterLast('/').substringAfterLast('\\')
            .filter { it.code >= 0x20 && it != '|' && it != '\u007F' }
            .trim()
            .take(120)
        return cleaned.ifBlank { "file" }
    }

    fun handshake(pin: String, size: Long, name: String, mime: String, sha256: String): String =
        listOf(MAGIC, RemoteProtocol.pin4(pin), OP_PUT, size.toString(), encodeB64(safeName(name)), encodeB64(mime), sha256)
            .joinToString("|")

    /** 解析文件通道握手行；非法返回 null。name / mime 均按 Base64 解码并做安全化。 */
    fun parseHandshake(line: String): Handshake? {
        val p = line.trim().split("|")
        if (p.size < 7 || p[0] != MAGIC || p[2] != OP_PUT || p[1].trim().length != 4) return null
        val size = p[3].toLongOrNull() ?: return null
        if (size <= 0L || size > MAX_FILE_SIZE) return null
        val name = runCatching { safeName(decodeB64(p[4])) }.getOrNull() ?: return null
        val mime = runCatching { decodeB64(p[5]).take(120) }.getOrDefault("application/octet-stream")
        val sha = p[6].trim().lowercase(Locale.ROOT)
        if (sha.isNotEmpty() && sha.length != 64) return null
        return Handshake(RemoteProtocol.pin4(p[1]), OP_PUT, size, name, mime, sha)
    }

    /** 校验 PIN 与大小，返回错误码（通过返回 null）。 */
    fun validate(h: Handshake, expectedPin: String): String? = when {
        h.pin.length != 4 || h.pin != RemoteProtocol.pin4(expectedPin) -> ERR_PIN
        h.size <= 0L -> ERR_EMPTY
        h.size > MAX_FILE_SIZE -> ERR_TOO_LARGE
        else -> null
    }

    fun kindOf(mime: String, name: String = ""): Kind {
        val m = mime.lowercase(Locale.ROOT)
        val n = name.lowercase(Locale.ROOT)
        if (m.startsWith("image/")) return Kind.IMAGE
        if (m.startsWith("video/")) return Kind.VIDEO
        val ext = n.substringAfterLast('.', "")
        if (ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")) return Kind.IMAGE
        if (ext in setOf("mp4", "mov", "mkv", "avi", "webm", "3gp", "m4v")) return Kind.VIDEO
        if (m.startsWith("text/") || m.contains("pdf") || m.contains("word") || m.contains("excel") ||
            m.contains("powerpoint") || m.contains("sheet") || m.contains("document") || m.contains("zip") ||
            m.contains("compressed") || m.contains("json") || m.contains("xml") ||
            ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "zip", "rar", "7z", "apk")
        ) return Kind.DOC
        return Kind.OTHER
    }

    fun saveSubdir(kind: Kind): String = when (kind) {
        Kind.IMAGE -> "Pictures/Zhaoxi"
        Kind.VIDEO -> "Movies/Zhaoxi"
        Kind.DOC -> "Download/Zhaoxi"
        Kind.OTHER -> "Download/Zhaoxi"
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "%.1f KB".format(kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return "%.1f MB".format(mb)
        return "%.2f GB".format(mb / 1024.0)
    }

    /** 流式计算 SHA-256（十六进制小写），不把整文件读入内存。 */
    fun sha256Of(input: java.io.InputStream, onRead: (Long) -> Unit = {}): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(CHUNK_SIZE)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            md.update(buf, 0, n)
            total += n
            onRead(total)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256Of(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
