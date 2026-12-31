package com.zhaoxi.app.world

import android.content.Context
import android.net.wifi.WifiManager
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.net.HttpURLConnection
import java.util.Collections
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 小镇局域网服主发现与连接探测（自研协议）：
 * - 双通道发现：① 服主每 1 秒主动发送自研 UDP 广播信标（端口 47685，不沿用任何第三方服务端口）；
 *   ② TCP 预连接快速并发扫描本机各网卡所在网段的 HTTP 候选端口（8765–8774），连通的再做 HTTP 身份核验。
 * - 旧版问题：只扫 8765 单端口、只扫一个 /24 网段、收到 1 台就提前返回、startHost 端口顺延到 8766+ 就找不到。
 */
object TownDiscovery {
    const val BEACON_PORT = 47685
    const val MAGIC = "zx-town-beacon/1"
    val HTTP_PORT_RANGE = 8765..8775

    data class HostCandidate(
        val ip: String,
        val port: Int,
        val hostName: String = "",
        val playerCount: Int = 0,
        val source: String = "http"
    ) {
        val address: String get() = "$ip:$port"
        val url: String get() = "http://$ip:$port"
    }

    fun beaconPayload(port: Int, hostName: String): String =
        JSONObject().apply {
            put("magic", MAGIC); put("port", port); put("host", hostName.take(16))
        }.toString()

    /** 解析信标，校验自研标识与合法端口范围；返回 (port, hostName) 或 null（纯函数可单测）。 */
    fun parseBeacon(text: String): Pair<Int, String>? = runCatching {
        val o = JSONObject(text.trim())
        if (o.optString("magic") != MAGIC) return null
        val p = o.optInt("port", -1)
        if (p !in 1024..65535) return null
        Pair(p, o.optString("host", "朝夕服主").ifBlank { "朝夕服主" }.take(16))
    }.getOrNull()

    // ------------------------------------------------------------ 服主 UDP 信标发送
    @Volatile private var beaconRunning = false
    private var beaconSocket: DatagramSocket? = null

    @Synchronized
    fun startBeacon(port: Int, hostNameProvider: () -> String) {
        if (beaconRunning) return
        beaconRunning = true
        Thread({
            val targets = mutableListOf<InetAddress>()
            try {
                targets.add(InetAddress.getByName("255.255.255.255"))
                for (ni in safeInterfaces()) {
                    for (ia in ni.interfaceAddresses) {
                        val b = ia.broadcast
                        if (b != null && b !in targets) targets.add(b)
                    }
                }
            } catch (_: Exception) {}
            val payloadBytes = { beaconPayload(port, runCatching { hostNameProvider() }.getOrDefault("朝夕服主")).toByteArray(Charsets.UTF_8) }
            while (beaconRunning) {
                try {
                    val sock = DatagramSocket().apply { broadcast = true }
                    beaconSocket = sock
                    while (beaconRunning) {
                        val bs = payloadBytes()
                        for (t in targets) {
                            runCatching { sock.send(DatagramPacket(bs, bs.size, t, BEACON_PORT)) }
                        }
                        Thread.sleep(1000L)
                    }
                    runCatching { sock.close() }
                } catch (_: Exception) {
                    Thread.sleep(1500L)
                }
            }
        }, "zx-town-beacon-tx").apply { isDaemon = true; start() }
    }

    @Synchronized
    fun stopBeacon() {
        beaconRunning = false
        runCatching { beaconSocket?.close() }
        beaconSocket = null
    }

    private fun safeInterfaces(): List<NetworkInterface> = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
    }.getOrDefault(emptyList())

    /** 本机所有非回环私有/链路本地 IPv4（按 WiFi 常用私有段优先），供多网卡场景展示真实可访问地址。 */
    fun localIpv4List(): List<String> = runCatching {
        val addrs = mutableListOf<String>()
        for (ni in safeInterfaces()) {
            if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
            for (ia in ni.inetAddresses) {
                if (ia is Inet4Address && !ia.isLoopbackAddress && (ia.isSiteLocalAddress || ia.isLinkLocalAddress)) {
                    val h = ia.hostAddress ?: continue
                    if (!addrs.contains(h)) addrs.add(h)
                }
            }
        }
        // 192.168 / 10. / 172. 常见 WiFi 段优先，热点段居中，169.254 最后
        addrs.sortedBy { h ->
            when {
                h.startsWith("192.168.") -> 0
                h.startsWith("10.") && !h.startsWith("10.0.2.") -> 1
                h.startsWith("172.") -> 2
                h.startsWith("192.168.43.") -> 1
                else -> 3
            }
        }
    }.getOrDefault(emptyList())

    /** 网段前缀列表（如 192.168.1.），覆盖本机所有网卡，不只取一张网卡。 */
    fun localSubnetPrefixes(): List<String> {
        val prefixes = LinkedHashSet<String>()
        for (ip in localIpv4List()) {
            val pre = ip.substringBeforeLast('.', "")
            if (pre.isNotBlank()) prefixes.add(pre)
        }
        // 模拟器 NAT 网段补 10.0.2（宿主网关 10.0.2.2 常跑 server.mjs）
        val realPrefixes = prefixes.filter { !it.startsWith("169.254") }.toList()
        return if (realPrefixes.isNotEmpty()) realPrefixes.take(3) else prefixes.take(2)
    }

    /** 生成 HTTP 扫描候选 "ip:port" 列表（纯函数可单测）：覆盖网段 + 全部顺延端口，并剔除本机自身。 */
    fun httpCandidates(prefixes: List<String>, ports: IntRange = HTTP_PORT_RANGE, excludeIps: Set<String> = emptySet()): List<Pair<String, Int>> {
        val out = LinkedHashSet<Pair<String, Int>>()
        for (p in prefixes) {
            if (p.isBlank()) continue
            for (host in 1..254) {
                val ip = "$p.$host"
                if (ip in excludeIps) continue
                for (port in ports) out.add(Pair(ip, port))
            }
        }
        return out.toList()
    }

    // ------------------------------------------------------------ 连接与身份探测

    /** 真实探测一个服主地址是否可达且确为同服服务；失败抛出具体原因供界面展示。 */
    fun probeHost(url: String, timeoutMs: Int = 3000): HostCandidate {
        val raw = url.trim().trimEnd('/')
        val hostPart = raw.removePrefix("http://").removePrefix("https://").substringBefore('/')
        val isHttps = raw.startsWith("https://")
        if (!isHttps && !WorldService.isPrivateHost(hostPart)) {
            throw IllegalArgumentException("只支持局域网私有 IP 地址（如 192.168.x.x:8765）")
        }
        val base = (if (raw.startsWith("http")) raw else "http://$hostPart").trimEnd('/')
        val ping = httpGet("$base/api/ping", timeoutMs)
        val pingBody = ping.second
        val hostFromPing = runCatching {
            val o = JSONObject(pingBody)
            if (!o.optBoolean("ok", false)) throw IllegalStateException("对方未返回同服标识")
            o.optString("name", "")
        }.getOrElse {
            // 兼容非 /api/ping 格式的旧电脑端：再试 /state
            val st = httpGet("$base/state", timeoutMs)
            val o = runCatching { JSONObject(st.second) }.getOrNull()
                ?: throw IllegalStateException("对方 ${hostPart} 在线但不是朝夕小镇服务")
            if (!o.has("participants") && !o.has("world") && !o.has("name")) throw IllegalStateException("对方端口开放但不是小镇服主")
            o.optString("name", "")
        }
        val st = runCatching { JSONObject(httpGet("$base/state", timeoutMs).second) }.getOrNull()
        val count = st?.optJSONArray("participants")?.length() ?: 0
        val parts = hostPart.split(':')
        val ip = parts.getOrElse(0) { hostPart }
        val port = parts.getOrElse(1) { "8765" }.toIntOrNull() ?: 8765
        return HostCandidate(ip, port, hostFromPing.ifBlank { st?.optString("name").orEmpty().ifBlank { "朝夕服主" } }, count, "http")
    }

    private fun httpGet(url: String, timeoutMs: Int): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = false
        }
        try {
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return code to text
        } catch (e: java.net.SocketTimeoutException) {
            throw IllegalStateException("连接超时：请确认与服主在同一 WiFi/热点且服主未关服")
        } catch (e: java.net.ConnectException) {
            throw IllegalStateException("对方拒绝连接：端口未开或服主已停止")
        } catch (e: Exception) {
            val m = e.message ?: ""
            if ("CLEARTEXT" in m || "not permitted" in m) throw IllegalStateException("系统网络安全策略拦截了局域网 HTTP（请升级本版本后重试）")
            throw IllegalStateException("无法连接 ${url.take(48)}：${m.take(36)}")
        } finally {
            conn.disconnect()
        }
    }

    /** 组合发现：UDP 信标实时收集 + 多网段多端口 TCP 预探测并发核验。 */
    fun scanCandidates(ctx: Context?, timeoutMs: Long = 3800L): List<HostCandidate> {
        val lock = runCatching {
            val wm = ctx?.applicationContext?.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wm?.createMulticastLock("zx-town-scan-lock")?.apply {
                setReferenceCounted(true); acquire()
            }
        }.getOrNull()

        val found = Collections.synchronizedMap(LinkedHashMap<String, HostCandidate>())
        val udpHosts = Collections.synchronizedMap(LinkedHashMap<String, HostCandidate>())
        val running = AtomicBoolean(true)
        val startMs = System.currentTimeMillis()
        var listenSock: DatagramSocket? = null
        val httpPool = Executors.newFixedThreadPool(48)

        try {
            // 1) UDP 信标监听
            try {
                val ds = DatagramSocket(null).apply {
                    reuseAddress = true
                    soTimeout = 200
                    bind(InetSocketAddress("0.0.0.0", BEACON_PORT))
                }
                listenSock = ds
                Thread({
                    val buf = ByteArray(2048)
                    while (running.get() && System.currentTimeMillis() - startMs < timeoutMs) {
                        try {
                            val pkt = DatagramPacket(buf, buf.size)
                            ds.receive(pkt)
                            val parsed = parseBeacon(String(pkt.data, pkt.offset, pkt.length, Charsets.UTF_8))
                            if (parsed != null) {
                                val ip = (pkt.address as? Inet4Address)?.hostAddress ?: continue
                                val key = "$ip:${parsed.first}"
                                if (!udpHosts.containsKey(key)) {
                                    udpHosts[key] = HostCandidate(ip, parsed.first, parsed.second, 0, "udp")
                                }
                            }
                        } catch (_: Exception) { }
                    }
                }, "zx-town-beacon-rx").apply { isDaemon = true; start() }
            } catch (_: Exception) {}

            // 2) HTTP TCP 快速预探测：非开放端口毫秒级拒绝，连通的才发 HTTP 核验
            val selfIps = localIpv4List().toSet()
            val prefixes = localSubnetPrefixes()
            val pairs = httpCandidates(prefixes, HTTP_PORT_RANGE, excludeIps = selfIps).toMutableList()
            if (selfIps.any { it.startsWith("10.0.2.") }) {
                for (p in 8765..8770) pairs.add("10.0.2.2" to p)
            }
            for ((ip, port) in pairs) {
                httpPool.execute {
                    if (System.currentTimeMillis() - startMs > timeoutMs - 300) return@execute
                    if (!tcpOpen(ip, port, 260)) return@execute
                    runCatching { probeHost("http://$ip:$port", 1000) }.onSuccess { cand ->
                        found[cand.address] = cand.copy(source = "http")
                    }
                }
            }
            val remain = (timeoutMs - 1100L - (System.currentTimeMillis() - startMs)).coerceAtLeast(500L)
            httpPool.shutdown()
            httpPool.awaitTermination(remain, TimeUnit.MILLISECONDS)

            // 3) UDP 信标发现的服主（含自定义端口）再并发核验一次，合并进最终结果
            val unverified = udpHosts.values.filter { !found.containsKey(it.address) }.toList()
            if (unverified.isNotEmpty()) {
                val vp = Executors.newFixedThreadPool(minOf(12, unverified.size))
                for (c in unverified) {
                    vp.execute {
                        runCatching { probeHost(c.url, 1000) }.onSuccess { v ->
                            found[v.address] = v.copy(hostName = v.hostName.ifBlank { c.hostName }, source = "udp")
                        }
                    }
                }
                vp.shutdown()
                vp.awaitTermination(1200, TimeUnit.MILLISECONDS)
            }
            // UDP 可达但短暂未通过 HTTP 核验的也先保留（仅信标），点连接时再做精确握手并报真实原因
            for ((addr, c) in udpHosts) {
                if (!found.containsKey(addr)) found[addr] = c
            }
        } finally {
            running.set(false)
            runCatching { listenSock?.close() }
            runCatching { httpPool.shutdownNow() }
            runCatching { lock?.release() }
        }
        return found.values.toList().sortedWith(compareBy<HostCandidate>({ if (it.source == "udp") 0 else 1 }, { it.port }, { it.ip }))
    }

    private fun tcpOpen(ip: String, port: Int, timeoutMs: Int): Boolean = try {
        Socket().use { s -> s.connect(InetSocketAddress(ip, port), timeoutMs); true }
    } catch (_: Exception) { false }
}
