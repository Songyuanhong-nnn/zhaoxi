package com.zhaoxi.app.update

import java.io.File
import java.io.InputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * 跨设备安装包互传纯逻辑（零云数据库、纯 JVM 可单测）：
 * - 高版本优先排序与可升级判定；
 * - 本机 APK 实际包含的 ABI 检测（读 zip lib/<abi>/ 目录，兼容按 ABI 拆分的安装包）；
 * - 蓝牙单行 header 编解码（避免依赖 Android org.json，JVM 单测可直接验证往返）；
 * - SHA-256 流式校验工具与 IP 私网安全判断。
 */
object PackageHandoffLogic {
    const val PROTOCOL = "zx-pkg-handoff/1"
    const val HTTP_PORT_BASE = 48741
    const val HTTP_PORT_MAX = 48750
    const val UDP_GROUP = "239.255.74.23"
    const val UDP_PORT = 48742
    const val API_PREFIX = "/api/zxpkg/v1"

    data class HandoffMeta(
        val deviceId: String,
        val deviceName: String,
        val versionName: String,
        val versionCode: Long,
        val sizeBytes: Long,
        val sha256: String,
        val certSha256: String,
        val apkAbis: List<String>,
        val httpPort: Int,
        val hostIp: String = "",
        val lastSeenMs: Long = 0L
    )

    /** 仅比本机版本更高的安装包才作为可升级包优先推荐。 */
    fun isHigherVersion(peerVersionCode: Long, myVersionCode: Long): Boolean = peerVersionCode > myVersionCode

    /** 排序：高版本（按 versionCode 降序）→ 同版本 → 低版本；每组内按最近在线排序。 */
    fun sortPeers(peers: List<HandoffMeta>, myVersionCode: Long): List<HandoffMeta> =
        peers.distinctBy { it.deviceId }.sortedWith(
            compareByDescending<HandoffMeta> { rankFor(it.versionCode, myVersionCode) }
                .thenByDescending { it.versionCode }
                .thenByDescending { it.lastSeenMs }
        )

    private fun rankFor(peerVer: Long, myVer: Long): Int = when {
        peerVer > myVer -> 3
        peerVer == myVer -> 2
        else -> 1
    }

    /** 读取 APK 内 lib/<abi>/ 目录集合；空集表示无原生库（视为通用包）。 */
    fun detectApkAbis(apk: File): List<String> = runCatching {
        if (!apk.exists() || !apk.isFile) return emptyList()
        val set = LinkedHashSet<String>()
        ZipFile(apk).use { zip ->
            val e = zip.entries()
            while (e.hasMoreElements()) {
                val name = e.nextElement().name
                if (name.startsWith("lib/")) {
                    val rest = name.substring(4)
                    val slash = rest.indexOf('/')
                    if (slash > 0) {
                        val abi = rest.substring(0, slash)
                        if (abi in KNOWN_ABIS) set.add(abi)
                    }
                }
            }
        }
        set.toList()
    }.getOrDefault(emptyList())

    val KNOWN_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

    /** 本机 APK 的 ABI 列表能否安装到请求方设备（请求方 supportedAbis 有任一落在本机包内即兼容）。 */
    fun isAbiCompatible(apkAbis: List<String>, requesterAbis: List<String>): Boolean {
        if (apkAbis.isEmpty()) return true
        if (requesterAbis.isEmpty()) return true
        return requesterAbis.any { it in apkAbis }
    }

    /** 供 UI 展示的友好架构摘要。 */
    fun abiLabel(apkAbis: List<String>): String = if (apkAbis.isEmpty()) "通用" else apkAbis.joinToString("/")

    /** 私网/回环/热点网段安全校验：只允许局域网内连接访问安装包接口。 */
    fun isPrivateOrLanIp(ip: String): Boolean {
        val s = ip.trim().removePrefix("/")
        if (s == "localhost" || s == "::1" || s.startsWith("::ffff:127.")) return true
        val clean = s.removePrefix("::ffff:")
        val parts = clean.split('.')
        if (parts.size != 4) return false
        val nums = parts.map { it.toIntOrNull() ?: return false }
        if (nums.any { it !in 0..255 }) return false
        return when {
            nums[0] == 10 -> true
            nums[0] == 127 -> true
            nums[0] == 172 && nums[1] in 16..31 -> true
            nums[0] == 192 && nums[1] == 168 -> true
            nums[0] == 169 && nums[1] == 254 -> true
            else -> false
        }
    }

    /** 编解码键值对（UTF-8 URL 编码，纯单行无换行注入风险）。 */
    fun encodeKv(fields: Map<String, String>): String =
        fields.entries.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v.replace("\n", " ").replace("\r", " "), "UTF-8")
        }

    fun decodeKv(line: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        if (line.isBlank()) return out
        for (seg in line.trim().split("&")) {
            val idx = seg.indexOf('=')
            if (idx <= 0) continue
            val k = runCatching { URLDecoder.decode(seg.substring(0, idx), "UTF-8") }.getOrNull() ?: continue
            val v = runCatching { URLDecoder.decode(seg.substring(idx + 1), "UTF-8") }.getOrNull() ?: continue
            if (k.length <= 32) out[k] = v.take(300)
        }
        return out
    }

    fun sha256BytesHex(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { b -> "%02x".format(b.toInt() and 0xff) }

    fun sha256StreamHex(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
        return md.digest().joinToString("") { b -> "%02x".format(b.toInt() and 0xff) }
    }

    fun sha256FileHex(file: File): String = file.inputStream().use { sha256StreamHex(it) }

    fun isValidSha256Hex(s: String): Boolean = s.length == 64 && s.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }

    /**
     * 安装前总门禁（任一不满足返回错误原因中文文案，全通过返回 null）：
     * 大小与 SHA-256 完整、证书指纹与本机一致、包名为本应用、版本不低于本机当前安装版本。
     */
    fun verifyEligibility(
        actualSize: Long,
        expectedSize: Long,
        actualSha: String,
        expectedSha: String,
        pkgName: String,
        expectedCert: String,
        myCert: String,
        incomingVersionCode: Long,
        myVersionCode: Long,
        allowSameVersion: Boolean = false
    ): String? {
        if (pkgName != "com.zhaoxi.app") return "安装包不属于朝夕（包名不符），已拒绝安装"
        if (expectedSize <= 0L || actualSize != expectedSize) return "安装包大小与来源声明不一致，可能传输不完整"
        if (!isValidSha256Hex(actualSha) || !actualSha.equals(expectedSha, ignoreCase = true))
            return "安装包 SHA-256 完整性校验未通过，已丢弃"
        if (!isValidSha256Hex(expectedCert) || !expectedCert.equals(myCert, ignoreCase = true))
            return "签名证书指纹与本机不一致（非同一官方签名包），为保护本机数据已拒绝覆盖安装"
        if (incomingVersionCode < myVersionCode || (!allowSameVersion && incomingVersionCode == myVersionCode))
            return if (allowSameVersion) "安装包版本低于本机当前版本，安卓不允许降级覆盖安装"
            else "该安装包不是高于本机的新版本"
        return null
    }
}
