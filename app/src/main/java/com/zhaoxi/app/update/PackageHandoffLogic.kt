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
    /** 官方正式 Release 包的签名证书 SHA-256（自 v2.14.6 起所有正式包均为同一证书，不可变更否则无法覆盖升级）。 */
    const val OFFICIAL_CERT_SHA256 = "bcee788b15bf2ce28789fc663d7861e516fa8cb55472aeaed325181d9db9f8bd"

    fun isOfficialCertHex(cert: String): Boolean =
        isValidSha256Hex(cert) && cert.equals(OFFICIAL_CERT_SHA256, ignoreCase = true)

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
        val lastSeenMs: Long = 0L,
        val via: String = "lan"
    )

    const val BT_CMD_INFO = "ZXPKG_INFO"
    const val BT_CMD_GET = "ZXPKG_GET"

    /** IPv4 有向子网广播地址（如 192.168.43.17/24 → 192.168.43.255）；/32 或非法输入返回 null。 */
    fun ipv4DirectedBroadcast(ip: String, prefixLength: Int): String? {
        val parts = ip.trim().removePrefix("/").split('.')
        if (parts.size != 4 || prefixLength !in 1..32) return null
        val nums = parts.map { it.toIntOrNull() ?: return null }
        if (nums.any { it !in 0..255 }) return null
        val ipInt = (nums[0].toLong() shl 24) or (nums[1].toLong() shl 16) or (nums[2].toLong() shl 8) or nums[3].toLong()
        val mask = if (prefixLength == 32) 0xFFFFFFFFL else ((0xFFFFFFFFL shl (32 - prefixLength)) and 0xFFFFFFFFL)
        val bc = (ipInt and mask) or (mask.inv() and 0xFFFFFFFFL)
        if (bc == ipInt || bc == (ipInt and mask)) return null
        return listOf((bc shr 24) and 255, (bc shr 16) and 255, (bc shr 8) and 255, bc and 255).joinToString(".")
    }

    /** 局域网 TCP /meta 主动扫描目标主机列表（/24 主机位，排除本机自身 IP 与链路本地地址，防重入与上限保护）。 */
    fun lanScanHosts(localIps: List<String>, maxSubnets: Int = 3, maxHostsPerSubnet: Int = 254): List<String> {
        val own = localIps.toSet()
        val prefixes = localIps
            .filter { isPrivateOrLanIp(it) && !it.startsWith("127.") && !it.startsWith("169.254.") }
            .map { it.substringBeforeLast('.') }
            .distinct().take(maxSubnets)
        val out = ArrayList<String>()
        for (p in prefixes) {
            for (i in 1..maxHostsPerSubnet) {
                val h = "$p.$i"
                if (h !in own) out.add(h)
            }
        }
        return out
    }

    /** 蓝牙待拉取候选设备初筛：优先手机/电脑类设备，排除耳机、音箱、手表、键鼠、车载等外设。 */
    fun isLikelyHandoffPhone(majorClass: Int, name: String?, bonded: Boolean = false): Boolean {
        val n = name.orEmpty().lowercase()
        val badWords = listOf(
            "airpods", "buds", "freebuds", "earphone", "earbuds", "headset", "headphone",
            "耳机", "耳麦", "watch", "手表", "手环", "speaker", "音箱", "音响", "soundbar",
            "车载", "car kit", "carplay", "mouse", "keyboard", "键盘", "鼠标", "gamepad", "手柄", "tv box"
        )
        if (badWords.any { n.contains(it) }) return false
        if (majorClass in listOf(256, 512)) return true // COMPUTER / PHONE
        if (majorClass in listOf(1024, 1280, 1792, 2048, 2304)) return false
        if (bonded && majorClass == 0) return true
        return bonded && majorClass == 7936 // UNCATEGORIZED 已配对设备保留兜底
    }

    /** 蓝牙预检元数据行字段（ZXPKG_INFO 与 ZXPKG_GET 共用同一头部结构）。 */
    fun btHeaderFields(m: HandoffMeta): Map<String, String> = mapOf(
        "p" to PROTOCOL,
        "size" to m.sizeBytes.toString(),
        "vc" to m.versionCode.toString(),
        "vn" to m.versionName.removePrefix("v"),
        "sha" to m.sha256,
        "cert" to m.certSha256,
        "name" to m.deviceName,
        "abis" to m.apkAbis.joinToString(",")
    )

    /** 解析蓝牙元数据响应行；非朝夕节点或字段缺失/伪造返回 null。 */
    fun parseBtHeader(line: String, deviceId: String): HandoffMeta? {
        if (line.isBlank() || line.length > 4096) return null
        val f = decodeKv(line)
        val vc = f["vc"]?.toLongOrNull() ?: 0L
        val size = f["size"]?.toLongOrNull() ?: 0L
        val sha = f["sha"].orEmpty().lowercase()
        val cert = f["cert"].orEmpty().lowercase()
        if (f["p"] != PROTOCOL || vc <= 0L || size < 100 * 1024L) return null
        if (!isValidSha256Hex(sha) || !isValidSha256Hex(cert)) return null
        val abis = f["abis"].orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val vn = f["vn"].orEmpty().removePrefix("v").ifBlank { vc.toString() }
        return HandoffMeta(
            deviceId = deviceId,
            deviceName = f["name"].orEmpty().ifBlank { "朝夕设备" },
            versionName = vn,
            versionCode = vc,
            sizeBytes = size,
            sha256 = sha,
            certSha256 = cert,
            apkAbis = abis,
            httpPort = 0,
            via = "bluetooth",
            lastSeenMs = System.currentTimeMillis()
        )
    }

    /** 蓝牙拉包前预检（在传 30MB 之前拦截低版本/同版本/架构不符，避免白传几分钟才报错）。 */
    fun precheckBtPeer(
        peerVersionCode: Long,
        peerVersionName: String,
        myVersionCode: Long,
        myVersionName: String,
        apkAbis: List<String>,
        myAbis: List<String>
    ): String? {
        if (peerVersionCode <= myVersionCode) {
            return "对方 v${peerVersionName.removePrefix("v")}（#$peerVersionCode）不高于本机 v${myVersionName.removePrefix("v")}（#$myVersionCode），无需拉取"
        }
        if (!isAbiCompatible(apkAbis, myAbis)) {
            return "对方安装包架构（${abiLabel(apkAbis)}）与本机不匹配，已取消蓝牙拉取"
        }
        return null
    }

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

    /** 当前设备支持的 ABI 集合。 */
    fun supportedAbis(): List<String> = android.os.Build.SUPPORTED_ABIS.toList()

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
        certCheckError(expectedCert, myCert)?.let { return it }
        if (incomingVersionCode < myVersionCode || (!allowSameVersion && incomingVersionCode == myVersionCode))
            return if (allowSameVersion) "安装包版本低于本机当前版本，安卓不允许降级覆盖安装"
            else "该安装包不是高于本机的新版本"
        return null
    }

    /**
     * 证书校验中文原因：区分「读不到证书」「本机不是官方签名包」「安装包与本机证书不一致」三种情况，
     * 不再把解析失败笼统误报为“非同一官方签名包”。
     * @param requireOfficialLocal 为 true 时要求本机当前运行包必须是官方正式签名（引擎实机校验用；纯单元测试默认 false 可传合成 hex）。
     */
    fun certCheckError(apkCert: String, myCert: String, requireOfficialLocal: Boolean = false): String? {
        if (!isValidSha256Hex(myCert)) return "本机签名证书信息读取失败，请重新安装官方 Release 正式包"
        if (requireOfficialLocal && !isOfficialCertHex(myCert))
            return "本机安装的不是官方正式签名包（本机证书 ${myCert.take(10)}…），请先从官方 Release 下载安装官方包，再互传升级"
        if (!isValidSha256Hex(apkCert)) return "安装包签名证书信息读取失败（无法确认签名），为保护数据已停止安装"
        if (!apkCert.equals(myCert, ignoreCase = true))
            return "签名证书指纹与本机不一致（安装包 ${apkCert.take(10)}…，本机 ${myCert.take(10)}…），非同一签名包，为保护数据已拒绝覆盖安装"
        return null
    }
}
