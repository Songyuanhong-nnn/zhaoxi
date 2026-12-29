package com.zhaoxi.app.transfer

import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Collections
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 附近互传核心引擎（纯 JVM：不依赖 Android 框架类，可完整跑单元测试与端到端 Socket 测试）。
 * 机制学习自 LocalSend Protocol v2 官方规范，代码全部自研：
 * - 组播发现 + HTTP /register 双向握手 + 子网/手动 IP 兜底；
 * - prepare-upload 元数据确认（PIN / 快捷保存 / 信任设备 / 弹窗手动接收）→ 每文件 token → upload 流式二进制；
 * - 接收与发送实时进度、速率、取消联动通知对端清理半成品；
 * - 反向 Download API 与浏览器 HTML 下载页（无 App 的设备扫码/输网址即可收文件）。
 */
class NearbyCore(
    val fingerprint: String,
    @Volatile var alias: String,
    val deviceModel: String = "Android",
    val deviceType: String = "mobile"
) {

    // ------------------------------------------------------------------ 外部可插拔存储与回调

    interface SinkHandle {
        val output: OutputStream
        /** 全部字节与哈希校验通过后调用：完成落盘并返回平台文件句柄（如 Android SavedFile）。 */
        fun commit(): Any?
        /** 失败/取消/哈希不符时调用：清理半成品。 */
        fun abort()
    }

    interface OpenSink {
        fun open(name: String, mime: String): SinkHandle?
    }

    data class SharedSource(
        val id: String,
        val name: String,
        val size: Long,
        val mime: String,
        val sha256: String = "",
        val openStream: () -> InputStream
    )

    data class OutgoingEntry(
        val id: String = UUID.randomUUID().toString().replace("-", "").take(16),
        val name: String,
        val mime: String,
        val size: Long,
        val file: File
    )

    enum class Status { PREPARING, WAITING, TRANSFERRING, DONE, ERROR, CANCELLED }
    enum class Dir { SEND, RECEIVE, BROWSER_DOWNLOAD }

    data class Item(
        val id: String,
        val sessionId: String,
        val fileId: String,
        val name: String,
        val mime: String,
        val size: Long,
        val transferred: Long,
        val speedBps: Long,
        val dir: Dir,
        val peerName: String,
        val status: Status,
        val message: String = "",
        val savedRef: Any? = null,
        val startedAt: Long
    )

    data class DiscoveredPeer(
        val info: NearbyProtocol.PeerInfo,
        val host: String,
        val lastSeenMs: Long,
        val manual: Boolean
    )

    data class Prompt(
        val sessionId: String,
        val from: NearbyProtocol.PeerInfo,
        val fromHost: String,
        val files: List<NearbyProtocol.FileOffer>,
        val createdAt: Long = System.currentTimeMillis()
    )

    @Volatile var httpPort: Int = 0
        private set
    @Volatile private var discoveryRxCount: Long = 0L
    @Volatile var lastScanDurationMs: Long = 0L
        private set
    private val scanInProgress = AtomicBoolean(false)
    fun isScanning(): Boolean = scanInProgress.get()
    fun discoveryPacketsSeen(): Long = discoveryRxCount
    @Volatile private var httpServer: ServerSocket? = null
    @Volatile private var multicastSocket: MulticastSocket? = null
    @Volatile private var running = false
    @Volatile private var quickSave: Boolean = false
    @Volatile private var pin: String = ""
    @Volatile var storage: OpenSink? = null
    @Volatile var onItemsChanged: (() -> Unit)? = null
    @Volatile var onPromptsChanged: (() -> Unit)? = null
    @Volatile var onPeersChanged: (() -> Unit)? = null
    /** 新接收弹窗出现时回调（Android 侧发系统通知 / 震动提示）。 */
    @Volatile var onNewPrompt: ((Prompt) -> Unit)? = null

    private val trustedFingerprints = ConcurrentHashMap.newKeySet<String>()
    val peers = ConcurrentHashMap<String, DiscoveredPeer>()
    val items = ConcurrentHashMap<String, Item>()
    private val prompts = ConcurrentHashMap<String, Pair<Prompt, CompletableFuture<Set<String>>>>()
    private val receiveSessions = ConcurrentHashMap<String, ReceiveSession>()
    private val shareLinks = ConcurrentHashMap<String, Pair<SharedLink, Long>>()
    private val shareOrder = Collections.synchronizedList(mutableListOf<String>())
    private val itemSockets = ConcurrentHashMap<String, MutableSet<Socket>>()
    private val itemCancel = ConcurrentHashMap<String, AtomicBoolean>()
    private val sendGroups = ConcurrentHashMap<String, SendGroup>()
    private val ioPool = Executors.newCachedThreadPool { r ->
        Thread(r).apply { isDaemon = true; name = "nearby-io-${Thread.currentThread().id}" }
    }

    private data class ReceiveSession(
        val sessionId: String,
        val fromHost: String,
        val fromInfo: NearbyProtocol.PeerInfo,
        val offers: Map<String, NearbyProtocol.FileOffer>,
        val tokens: Map<String, String>,
        val itemIds: Map<String, String>,
        val createdAt: Long = System.currentTimeMillis(),
        val cancelled: AtomicBoolean = AtomicBoolean(false),
        val sockets: MutableSet<Socket> = Collections.synchronizedSet(mutableSetOf())
    ) {
        fun activeCount(): Int = itemIds.size
    }

    private data class SendGroup(
        val groupId: String,
        val host: String,
        val port: Int,
        val cancelled: AtomicBoolean = AtomicBoolean(false),
        val sockets: MutableSet<Socket> = Collections.synchronizedSet(mutableSetOf()),
        val remoteSessionId: java.util.concurrent.atomic.AtomicReference<String?> = java.util.concurrent.atomic.AtomicReference(null),
        val itemIds: List<String>
    )

    data class SharedLink(
        val sessionId: String,
        val files: List<SharedSource>,
        val pin: String = "",
        val createdAt: Long = System.currentTimeMillis()
    )

    // ------------------------------------------------------------------ 生命周期

    fun start(preferredPort: Int = NearbyProtocol.DEFAULT_PORT, multicast: Boolean = true) {
        if (running) return
        running = true
        val ss = try {
            ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress("0.0.0.0", preferredPort)) }
        } catch (e: IOException) {
            ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress("0.0.0.0", 0)) }
        }
        httpServer = ss
        httpPort = ss.localPort
        Thread({ acceptLoop(ss) }, "nearby-http-accept").apply { isDaemon = true; start() }

        if (multicast) {
            startMulticast()
            // 启动立即广播两次，缩短首屏发现延迟
            Thread {
                Thread.sleep(150)
                announce(true)
                Thread.sleep(700)
                announce(true)
            }.apply { isDaemon = true; name = "nearby-announce-boot" }.start()
        }
    }

    fun stop() {
        running = false
        runCatching { httpServer?.close() }
        runCatching { multicastSocket?.close() }
        prompts.values.forEach { it.second.complete(emptySet()) }
        prompts.clear()
        onPromptsChanged?.invoke()
        httpPort = 0
    }

    fun setReceiverOptions(quickSave: Boolean, pin: String, trusted: Set<String> = emptySet()) {
        this.quickSave = quickSave
        this.pin = pin.trim()
        trustedFingerprints.clear()
        trustedFingerprints.addAll(trusted)
    }

    private fun peerInfo(): NearbyProtocol.PeerInfo = NearbyProtocol.PeerInfo(
        alias = alias.ifBlank { "朝夕设备" }, deviceModel = deviceModel, deviceType = deviceType,
        fingerprint = fingerprint, port = httpPort, protocol = "http", download = true
    )

    // ------------------------------------------------------------------ 组播与手动/子网发现

    private fun startMulticast() {
        Thread({
            var ms: MulticastSocket? = null
            try {
                val group = InetAddress.getByName(NearbyProtocol.MULTICAST_GROUP)
                ms = MulticastSocket(null)
                ms.reuseAddress = true
                ms.soTimeout = 4000
                ms.bind(InetSocketAddress(NearbyProtocol.MULTICAST_PORT))
                // 尽量在所有活跃 IPv4 网卡加入组播组
                val ifaces = Collections.list(NetworkInterface.getNetworkInterfaces()).filter { it.isUp && !it.isLoopback }
                var joined = false
                for (ni in ifaces) {
                    runCatching { ms.joinGroup(InetSocketAddress(group, NearbyProtocol.MULTICAST_PORT), ni); joined = true }
                }
                if (!joined) runCatching { ms.joinGroup(group) }
                multicastSocket = ms
                val buf = ByteArray(8192)
                while (running) {
                    try {
                        val pkt = DatagramPacket(buf, buf.size)
                        ms.receive(pkt)
                        val text = String(pkt.data, pkt.offset, pkt.length, StandardCharsets.UTF_8).trim()
                        handleMulticastMessage(text, pkt.address.hostAddress ?: "", pkt.port)
                    } catch (_: java.net.SocketTimeoutException) {
                        // 定时继续循环检查 running
                    } catch (e: SocketException) {
                        if (!running) break
                    } catch (_: Exception) {
                        if (!running) break
                    }
                }
            } catch (_: Exception) {
                // 组播不可用时 HTTP 手动/子网发现仍可用
            } finally {
                runCatching { ms?.close() }
            }
        }, "nearby-multicast-recv").apply { isDaemon = true; start() }
    }

    fun handleMulticastMessage(text: String, fromIp: String, fromPort: Int) {
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return
        if (json.optBoolean("announce", true) == false && json.optString("version").isBlank()) return
        val p = NearbyProtocol.PeerInfo.fromJson(json) ?: return
        if (p.fingerprint == fingerprint) return
        recordPeer(p, fromIp, manual = false)
        discoveryRxCount++
        if (json.optBoolean("announce", false)) {
            // 首选 HTTP /register 回包；UDP 兜底单播发往对方监听的组播端口 53317（原 fromPort 是临时源端口无人监听）
            ioPool.execute { runCatching { postRegister(fromIp, p.port) } }
            Thread {
                Thread.sleep(120)
                runCatching { sendMulticastPacket(peerInfo().toJson(announce = false), unicastTo = fromIp to NearbyProtocol.MULTICAST_PORT) }
            }.apply { isDaemon = true }.start()
        }
    }

    fun announce(announceFlag: Boolean = true) {
        runCatching { sendMulticastPacket(peerInfo().toJson(announce = announceFlag), null) }
    }

    companion object {
    /** 计算子网定向广播地址（如 192.168.31.45/24 -> 192.168.31.255），供不转发组播的路由器兜底。 */
    fun subnetBroadcastAddress(ip: String, prefixLen: Int): String? {
        val parts = ip.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size != 4 || parts.any { it !in 0..255 }) return null
        val prefix = prefixLen.coerceIn(1, 30)
        val ipInt = (parts[0] shl 24) or (parts[1] shl 16) or (parts[2] shl 8) or parts[3]
        val mask = -1 shl (32 - prefix)
        val bcast = ipInt or mask.inv()
        return "${(bcast ushr 24) and 255}.${(bcast ushr 16) and 255}.${(bcast ushr 8) and 255}.${bcast and 255}"
    }
    }

    /**
     * 多通道发送发现包（组播 + 每个网卡子网定向广播 + 全局广播）：
     * 解决多网卡手机组播从移动数据/VPN 口发出、以及路由器屏蔽组播导致同 Wi-Fi 互不可见的问题。
     */
    private fun sendMulticastPacket(json: JSONObject, unicastTo: Pair<String, Int>?) {
        val bytes = json.toString().toByteArray(StandardCharsets.UTF_8)
        if (unicastTo != null) {
            val sock = java.net.DatagramSocket()
            try {
                sock.broadcast = true
                sock.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName(unicastTo.first), unicastTo.second))
            } finally { runCatching { sock.close() } }
            return
        }
        // 1) 组播：绑定到各个活跃非回环 IPv4 网卡发送，避免走错默认出口网卡
        val groupAddr = InetAddress.getByName(NearbyProtocol.MULTICAST_GROUP)
        val ifaces = runCatching {
            Collections.list(NetworkInterface.getNetworkInterfaces()).filter { it.isUp && !it.isLoopback }
        }.getOrDefault(emptyList())
        var sentMcast = false
        for (ni in ifaces) {
            val has4 = ni.interfaceAddresses.any { it.address is Inet4Address && !it.address.isLoopbackAddress }
            if (!has4) continue
            runCatching {
                val ms = MulticastSocket(null)
                try {
                    ms.broadcast = true
                    runCatching { ms.networkInterface = ni }
                    ms.send(DatagramPacket(bytes, bytes.size, groupAddr, NearbyProtocol.MULTICAST_PORT))
                    sentMcast = true
                } finally { runCatching { ms.close() } }
            }
        }
        if (!sentMcast) {
            runCatching {
                val ms = MulticastSocket()
                ms.send(DatagramPacket(bytes, bytes.size, groupAddr, NearbyProtocol.MULTICAST_PORT))
                ms.close()
            }
        }
        // 2) 子网定向广播 + 255.255.255.255 全局广播（走 UDP 53317，对方 MulticastSocket 同样能收到）
        val bcasts = LinkedHashSet<String>()
        bcasts.add("255.255.255.255")
        for (ni in ifaces) {
            for (ia in ni.interfaceAddresses) {
                val a = ia.address as? Inet4Address ?: continue
                if (a.isLoopbackAddress || a.isLinkLocalAddress) continue
                val host = a.hostAddress ?: continue
                subnetBroadcastAddress(host, ia.networkPrefixLength.toInt())?.let { bcasts.add(it) }
            }
        }
        val ds = java.net.DatagramSocket()
        try {
            ds.broadcast = true
            for (b in bcasts) {
                runCatching { ds.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName(b), NearbyProtocol.MULTICAST_PORT)) }
            }
        } finally { runCatching { ds.close() } }
    }

    private fun recordPeer(p: NearbyProtocol.PeerInfo, host: String, manual: Boolean) {
        if (p.fingerprint == fingerprint || host.isBlank()) return
        val cleanHost = normalizeIp(host)
        val isLanProtocol = p.protocol.equals("http", ignoreCase = true)
        if (!isLanProtocol) return // 官方 HTTPS 加密实例不在本 HTTP 直连端内冒充可连
        val key = "${cleanHost}:${p.port}" // 以 host:port 为键：即使指纹相同的多实例/端口复用也不会互相覆盖
        val next = DiscoveredPeer(p, cleanHost, System.currentTimeMillis(), manual)
        peers[key] = next
        onPeersChanged?.invoke()
    }

    fun peersList(): List<DiscoveredPeer> {
        val now = System.currentTimeMillis()
        val self = "${ownPrimaryIp()}:$httpPort"
        for ((k, v) in peers.entries) {
            val ttl = if (v.manual) 10 * 60_000L else 45_000L
            if (now - v.lastSeenMs > ttl || k == self) peers.remove(k, v)
        }
        return peers.values.sortedByDescending { it.lastSeenMs }
    }

    private fun postRegister(host: String, port: Int, connectTimeoutMs: Int = 2500, readTimeoutMs: Int = 4000): NearbyProtocol.PeerInfo? {
        val body = peerInfo().toJson().toString().toByteArray(StandardCharsets.UTF_8)
        val res = httpPost(host, port, "${NearbyProtocol.API}/register", body, connectTimeoutMs = connectTimeoutMs, readTimeoutMs = readTimeoutMs)
        if (res.code != 200) return null
        val info = NearbyProtocol.PeerInfo.fromJson(JSONObject(String(res.body, StandardCharsets.UTF_8))) ?: return null
        recordPeer(info, host, manual = false)
        return info
    }

    /** 手动输入 IP 或 IP:端口 添加附近设备；返回是否找到设备与友好提示。 */
    fun addPeerByAddress(rawInput: String): Pair<Boolean, String> {
        var s = rawInput.trim()
        if (s.isEmpty()) return false to "请输入对方显示的 IP 地址"
        s = s.removePrefix("http://").removePrefix("https://").substringBefore('/')
        val host: String
        val port: Int
        if (s.startsWith("[")) {
            val end = s.indexOf(']')
            host = s.substring(1, end)
            port = s.substring(end + 1).removePrefix(":").toIntOrNull() ?: NearbyProtocol.DEFAULT_PORT
        } else if (s.count { it == ':' } == 1) {
            host = s.substringBefore(':')
            port = s.substringAfter(':').toIntOrNull() ?: NearbyProtocol.DEFAULT_PORT
        } else {
            host = s
            port = NearbyProtocol.DEFAULT_PORT
        }
        if (port !in 1..65535) return false to "端口号不正确"
        val info = runCatching { postRegister(host, port) }.getOrNull()
            ?: return false to "连不上 $host:$port（确认对方已打开附近互传且在同一 Wi-Fi）"
        peers["${normalizeIp(host)}:$port"] = DiscoveredPeer(info, normalizeIp(host), System.currentTimeMillis(), manual = true)
        onPeersChanged?.invoke()
        announce(true)
        return true to "已找到设备：${info.alias}"
    }

    /** 组播被路由器 AP 隔离拦截时的子网扫描兜底（并发有上限、超时短，不影响 UI）。 */
    fun scanSubnetHttp() {
        if (!scanInProgress.compareAndSet(false, true)) return // 防重入：绝不叠加多个扫描线程池
        val t0 = System.currentTimeMillis()
        val ips = localIpv4s().filter { !it.startsWith("127.") }
        val selfIp = ownPrimaryIp()
        val prefixes = ips.map { it.substringBeforeLast('.') }.distinct().take(2)
        // 必须扫对方默认监听端口 53317（原误扫本机 httpPort：一旦本机回退到临时端口就去扫别人没监听的端口）
        val ports = (listOf(NearbyProtocol.DEFAULT_PORT) + if (httpPort != NearbyProtocol.DEFAULT_PORT && httpPort > 0) listOf(httpPort) else emptyList()).distinct()
        val pool = Executors.newFixedThreadPool(40) { r -> Thread(r).apply { isDaemon = true; name = "nearby-subnet-scan" } }
        try {
            if (prefixes.isNotEmpty()) {
                for (prefix in prefixes) {
                    for (i in 1..254) {
                        val ip = "$prefix.$i"
                        if (ip == selfIp) continue
                        for (pt in ports) {
                            pool.execute { runCatching { postRegister(ip, pt, connectTimeoutMs = 650, readTimeoutMs = 1000) } }
                        }
                    }
                }
            }
            pool.shutdown()
            runCatching { pool.awaitTermination(10, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
            lastScanDurationMs = System.currentTimeMillis() - t0
            scanInProgress.set(false)
        }
        announce(true)
    }

    fun ownPrimaryIp(): String = localIpv4s().firstOrNull() ?: "127.0.0.1"

    fun localIpv4s(): List<String> {
        val out = mutableListOf<String>()
        runCatching {
            for (ni in Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp || ni.isLoopback) continue
                for (ia in ni.interfaceAddresses) {
                    val a = ia.address
                    if (a is Inet4Address && !a.isLoopbackAddress && !a.isLinkLocalAddress) {
                        val s = a.hostAddress ?: continue
                        if (s !in out) out.add(s)
                    }
                }
            }
        }
        if (out.isEmpty()) out.add("127.0.0.1")
        return out
    }

    private fun normalizeIp(ip: String): String = ip.removePrefix("::ffff:").trim('/').ifBlank { ip }

    // ------------------------------------------------------------------ HTTP 服务

    private fun acceptLoop(ss: ServerSocket) {
        while (running) {
            val client = try {
                ss.accept()
            } catch (e: Exception) {
                if (!running) break else continue
            }
            client.tcpNoDelay = true
            client.soTimeout = 90_000
            ioPool.execute { handleClient(client) }
        }
    }

    private fun handleClient(client: Socket) {
        val remoteHost = normalizeIp(client.inetAddress?.hostAddress ?: "")
        try {
            client.use { sock ->
                val inp = BufferedInputStream(sock.getInputStream())
                val out = sock.getOutputStream()
                val req = NearbyProtocol.readRequestHead(inp) ?: return
                val path = req.path
                when {
                    req.method == "GET" && path == "${NearbyProtocol.API}/info" -> {
                        NearbyProtocol.writeResponse(out, 200, peerInfo().toJson().toString().toByteArray(StandardCharsets.UTF_8))
                    }
                    req.method == "POST" && path == "${NearbyProtocol.API}/register" -> {
                        val raw = NearbyProtocol.readJsonBody(inp, req)
                        val info = runCatching { NearbyProtocol.PeerInfo.fromJson(JSONObject(String(raw, StandardCharsets.UTF_8))) }.getOrNull()
                        if (info == null) {
                            NearbyProtocol.writeResponse(out, 400, "{\"error\":\"invalid info\"}".toByteArray())
                        } else {
                            recordPeer(info, remoteHost, manual = false)
                            NearbyProtocol.writeResponse(out, 200, peerInfo().toJson().toString().toByteArray(StandardCharsets.UTF_8))
                        }
                    }
                    req.method == "POST" && path == "${NearbyProtocol.API}/prepare-upload" -> {
                        handlePrepareUpload(inp, out, req, remoteHost)
                    }
                    req.method == "POST" && path == "${NearbyProtocol.API}/upload" -> {
                        handleUpload(inp, out, req, remoteHost, sock)
                    }
                    req.method == "POST" && path == "${NearbyProtocol.API}/cancel" -> {
                        val sid = req.query["sessionId"].orEmpty()
                        cancelRemoteSession(sid)
                        NearbyProtocol.writeResponse(out, 200)
                    }
                    req.method == "POST" && path == "${NearbyProtocol.API}/prepare-download" -> {
                        handlePrepareDownload(out, req)
                    }
                    req.method == "GET" && path == "${NearbyProtocol.API}/download" -> {
                        handleDownload(out, req, client)
                    }
                    req.method == "GET" && (path == "/" || path == "/index.html") -> {
                        val sid = req.query["s"]
                        val entry = if (sid != null) shareLinks[sid] else latestShareLink()
                        val pinOk = entry == null || entry.first.pin.isEmpty() || req.query["pin"] == entry.first.pin
                        if (!pinOk) {
                            NearbyProtocol.writeResponse(out, 401, "<h3>需要正确的 PIN 参数</h3>".toByteArray(), "text/html; charset=utf-8")
                        } else if (entry != null) {
                            val html = NearbyProtocol.renderShareHtml(alias, entry.first.sessionId, entry.first.files.map {
                                NearbyProtocol.FileOffer(it.id, it.name, it.size, it.mime, it.sha256)
                            }, entry.first.pin)
                            NearbyProtocol.writeResponse(out, 200, html.toByteArray(StandardCharsets.UTF_8), "text/html; charset=utf-8")
                        } else {
                            val html = "<meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><body style='font-family:sans-serif;padding:32px;background:#f5f7f6'><div style='max-width:480px;margin:auto;background:#fff;padding:24px;border-radius:16px'><h3>朝夕 · ${NearbyProtocol.htmlEscape(alias)}</h3><p>当前没有正在链接分享的文件。请在对方手机的「我的 → 远控互传 → 传文件 → 链接分享」中开启链接分享后重试。</p></div></body>"
                            NearbyProtocol.writeResponse(out, 200, html.toByteArray(StandardCharsets.UTF_8), "text/html; charset=utf-8")
                        }
                    }
                    else -> NearbyProtocol.writeResponse(out, 404, "{\"error\":\"not found\"}".toByteArray())
                }
                gracefulCloseUnconsumedBody(sock, inp, req)
            }
        } catch (e: NearbyProtocol.HttpParseException) {
            runCatching { NearbyProtocol.writeResponse(client.getOutputStream(), e.status, "{\"error\":\"bad request\"}".toByteArray()) }
            runCatching { client.shutdownOutput() }
            runCatching { client.close() }
        } catch (_: Exception) {
            runCatching { client.close() }
        }
    }

    /**
     * 提前拒绝请求（如错误 token 403、会话取消 409）时，请求体可能尚未从 socket 读完。
     * Windows / Linux 在接收缓冲区残留未读数据时直接 close() 会发送 TCP RST，
     * 导致对端在读到已写出的 HTTP 响应前先收到连接中止（WSAECONNABORTED）。
     * 先 shutdownOutput() 让已写响应后紧跟正常 FIN，再用短超时小上限排空剩余请求体，最后交由 use{} 关闭。
     */
    private fun gracefulCloseUnconsumedBody(sock: Socket, inp: InputStream, req: NearbyProtocol.HttpRequest?) {
        runCatching { sock.shutdownOutput() }
        val hasBody = req != null && (req.bodyLength != null && req.bodyLength > 0 || req.chunked || req.method == "POST")
        if (!hasBody) return
        runCatching {
            sock.soTimeout = 300
            val buf = ByteArray(64 * 1024)
            var drained = 0L
            val limit = 4L * 1024 * 1024
            while (drained < limit) {
                val n = try { inp.read(buf) } catch (_: Exception) { break }
                if (n <= 0) break
                drained += n
            }
        }
    }

    private fun handlePrepareUpload(inp: InputStream, out: OutputStream, req: NearbyProtocol.HttpRequest, remoteHost: String) {
        if (pin.isNotEmpty() && req.query["pin"] != pin) {
            NearbyProtocol.writeResponse(out, 401)
            return
        }
        val raw = try {
            NearbyProtocol.readJsonBody(inp, req)
        } catch (e: NearbyProtocol.HttpParseException) {
            NearbyProtocol.writeResponse(out, e.status)
            return
        }
        val root = runCatching { JSONObject(String(raw, StandardCharsets.UTF_8)) }.getOrNull()
        val infoObj = root?.optJSONObject("info")
        val filesObj = root?.optJSONObject("files")
        val fromInfo = infoObj?.let { NearbyProtocol.PeerInfo.fromJson(it) }
        val offers = filesObj?.let { NearbyProtocol.parseOffers(it) }
        if (fromInfo == null || offers == null) {
            NearbyProtocol.writeResponse(out, 400)
            return
        }
        // 清理已结束超过 10 分钟的会话与过期链接分享
        val now = System.currentTimeMillis()
        receiveSessions.entries.removeIf { (_, s) -> (now - s.createdAt > 10 * 60_000L && s.sockets.isEmpty()) || s.cancelled.get() && s.sockets.isEmpty() && now - s.createdAt > 60_000L }
        pruneShareLinks(now)

        val activeSessions = receiveSessions.values.count { !isSessionTerminal(it) }
        if (activeSessions >= 3) {
            NearbyProtocol.writeResponse(out, 409)
            return
        }

        val isTrusted = fromInfo.fingerprint in trustedFingerprints
        val acceptedIds: Set<String> = if (quickSave || isTrusted) {
            offers.keys.toSet()
        } else {
            val sid = UUID.randomUUID().toString().replace("-", "")
            val future = CompletableFuture<Set<String>>()
            val prompt = Prompt(sid, fromInfo, remoteHost, offers.values.toList())
            prompts[sid] = prompt to future
            onPromptsChanged?.invoke()
            onNewPrompt?.invoke(prompt)
            val chosen = try {
                future.get(65, TimeUnit.SECONDS)
            } catch (_: TimeoutException) {
                emptySet()
            } catch (_: Exception) {
                emptySet()
            } finally {
                prompts.remove(sid)
                onPromptsChanged?.invoke()
            }
            chosen.filter { it in offers }.toSet()
        }

        if (acceptedIds.isEmpty()) {
            NearbyProtocol.writeResponse(out, 403)
            return
        }

        val sessionId = UUID.randomUUID().toString().replace("-", "")
        val tokens = acceptedIds.associateWith { UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().take(8) }
        val acceptedOffers = acceptedIds.mapNotNull { offers[it] }
        val itemIds = HashMap<String, String>()
        for (offer in acceptedOffers) {
            val iid = "r_${UUID.randomUUID().toString().take(10)}"
            itemIds[offer.id] = iid
            items[iid] = Item(
                id = iid, sessionId = sessionId, fileId = offer.id, name = offer.fileName, mime = offer.fileType,
                size = offer.size, transferred = 0L, speedBps = 0L, dir = Dir.RECEIVE,
                peerName = fromInfo.alias, status = Status.WAITING, message = "已确认接收，等待数据…",
                startedAt = System.currentTimeMillis()
            )
        }
        receiveSessions[sessionId] = ReceiveSession(sessionId, remoteHost, fromInfo, acceptedOffers.associateBy { it.id }, tokens, itemIds)
        onItemsChanged?.invoke()
        val filesJson = JSONObject()
        for ((fid, tok) in tokens) filesJson.put(fid, tok)
        val resp = JSONObject().put("sessionId", sessionId).put("files", filesJson).toString().toByteArray(StandardCharsets.UTF_8)
        NearbyProtocol.writeResponse(out, 200, resp)
    }

    fun pendingPrompts(): List<Prompt> = prompts.values.map { it.first }.sortedBy { it.createdAt }

    fun answerPrompt(sessionId: String, acceptedFileIds: Set<String>) {
        val pair = prompts[sessionId] ?: return
        pair.second.complete(acceptedFileIds)
        onPromptsChanged?.invoke()
    }

    private fun isSessionTerminal(s: ReceiveSession): Boolean {
        return s.itemIds.values.all { id -> items[id]?.let { it.status == Status.DONE || it.status == Status.ERROR || it.status == Status.CANCELLED } == true }
    }

    private fun handleUpload(inp: InputStream, out: OutputStream, req: NearbyProtocol.HttpRequest, remoteHost: String, client: Socket) {
        val sid = req.query["sessionId"].orEmpty()
        val fid = req.query["fileId"].orEmpty()
        val token = req.query["token"].orEmpty()
        if (sid.isEmpty() || fid.isEmpty() || token.isEmpty()) {
            NearbyProtocol.writeResponse(out, 400)
            return
        }
        val session = receiveSessions[sid]
        if (session == null) {
            NearbyProtocol.writeResponse(out, 400)
            return
        }
        if (session.cancelled.get()) {
            NearbyProtocol.writeResponse(out, 409)
            return
        }
        val itemId = session.itemIds[fid]
        val offer = session.offers[fid]
        val curItem = itemId?.let { items[it] }
        if (offer == null || itemId == null || curItem == null || session.tokens[fid] != token || normalizeIp(session.fromHost) != normalizeIp(remoteHost)) {
            NearbyProtocol.writeResponse(out, 403)
            return
        }

        val factory = storage
        if (factory == null) {
            updateItem(itemId) { it.copy(status = Status.ERROR, message = "存储服务未就绪", speedBps = 0L) }
            NearbyProtocol.writeResponse(out, 500)
            return
        }
        val sink = runCatching { factory.open(offer.fileName, offer.fileType) }.getOrNull()
        if (sink == null) {
            updateItem(itemId) { it.copy(status = Status.ERROR, message = "无法创建保存位置", speedBps = 0L) }
            NearbyProtocol.writeResponse(out, 500)
            return
        }

        session.sockets.add(client)
        updateItem(itemId) { it.copy(status = Status.TRANSFERRING, message = "正在接收") }
        val startTime = System.currentTimeMillis()
        val md = MessageDigest.getInstance("SHA-256")
        val bodyStream = requestBodyStream(inp, req)
        var total = 0L
        var cancelled = false
        var ioError = false
        try {
            val buf = ByteArray(128 * 1024)
            var lastUiEmit = 0L
            var lastSpeedAt = startTime
            var lastSpeedBytes = 0L
            var speedBps = 0L
            while (total < offer.size) {
                if (session.cancelled.get()) { cancelled = true; break }
                val want = minOf(buf.size.toLong(), offer.size - total).toInt()
                val n = bodyStream.read(buf, 0, want)
                if (n < 0) break
                sink.output.write(buf, 0, n)
                md.update(buf, 0, n)
                total += n
                val t = System.currentTimeMillis()
                if (t - lastSpeedAt >= 500L) {
                    speedBps = ((total - lastSpeedBytes) * 1000L / (t - lastSpeedAt).coerceAtLeast(1L))
                    lastSpeedBytes = total
                    lastSpeedAt = t
                }
                if (total - lastUiEmit >= 256L * 1024L || total == offer.size) {
                    lastUiEmit = total
                    val sp = speedBps
                    updateItem(itemId) { it.copy(transferred = total, speedBps = sp) }
                }
            }
            sink.output.flush()
            runCatching { sink.output.close() }
            if (!cancelled && session.cancelled.get()) cancelled = true
            val sha = md.digest().joinToString("") { "%02x".format(it) }
            when {
                cancelled -> {
                    runCatching { sink.abort() }
                    updateItem(itemId) { it.copy(status = Status.CANCELLED, message = "已取消，已清理半成品", speedBps = 0L) }
                    NearbyProtocol.writeResponse(out, 409)
                }
                total != offer.size -> {
                    ioError = true
                    runCatching { sink.abort() }
                    updateItem(itemId) { it.copy(status = Status.ERROR, message = "数据未传完（收到 ${NearbyProtocol.formatBytes(total)} / ${NearbyProtocol.formatBytes(offer.size)}）", speedBps = 0L) }
                    NearbyProtocol.writeResponse(out, 500)
                }
                offer.sha256.isNotEmpty() && sha != offer.sha256 -> {
                    runCatching { sink.abort() }
                    updateItem(itemId) { it.copy(status = Status.ERROR, message = "SHA-256 校验不一致，已删除文件", speedBps = 0L) }
                    NearbyProtocol.writeResponse(out, 422)
                }
                else -> {
                    val saved = runCatching { sink.commit() }.getOrNull()
                    if (saved == null) {
                        runCatching { sink.abort() }
                        updateItem(itemId) { it.copy(status = Status.ERROR, message = "保存文件失败", speedBps = 0L) }
                        NearbyProtocol.writeResponse(out, 500)
                    } else {
                        updateItem(itemId) { it.copy(status = Status.DONE, transferred = total, speedBps = 0L, message = "接收完成", savedRef = saved) }
                        NearbyProtocol.writeResponse(out, 200)
                    }
                }
            }
        } catch (_: Exception) {
            runCatching { sink.output.close() }
            runCatching { sink.abort() }
            val wasCancel = cancelled || session.cancelled.get()
            updateItem(itemId) {
                it.copy(
                    status = if (wasCancel) Status.CANCELLED else Status.ERROR,
                    message = if (wasCancel) "已取消" else "传输中断，已清理不完整文件",
                    speedBps = 0L
                )
            }
            runCatching {
                NearbyProtocol.writeResponse(out, if (wasCancel) 409 else 500)
            }
        } finally {
            session.sockets.remove(client)
        }
    }

    /** 把 HTTP 请求体（Content-Length 或 chunked）统一包装成只含有效载荷的流。 */
    private fun requestBodyStream(inp: InputStream, req: NearbyProtocol.HttpRequest): InputStream {
        if (!req.chunked) {
            val limit = (req.bodyLength ?: 0L).coerceAtLeast(0L)
            return object : FilterInputStream(inp) {
                var remaining = limit
                override fun read(): Int {
                    if (remaining <= 0L) return -1
                    val b = super.read()
                    if (b >= 0) remaining--
                    return b
                }
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (remaining <= 0L) return -1
                    val want = minOf(len.toLong(), remaining).toInt()
                    val n = `in`.read(b, off, want)
                    if (n > 0) remaining -= n
                    return n
                }
                override fun close() { /* 底层 socket 由 handleClient 关闭 */ }
            }
        }
        return object : InputStream() {
            var chunkRem = 0L
            var finished = false
            override fun read(): Int {
                val one = ByteArray(1)
                return if (read(one, 0, 1) == 1) one[0].toInt() and 0xFF else -1
            }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (finished) return -1
                if (chunkRem == 0L) {
                    val line = readAsciiLine(inp) ?: run { finished = true; return -1 }
                    val sz = line.substringBefore(';').trim().toLongOrNull(16) ?: run { finished = true; return -1 }
                    if (sz == 0L) { readAsciiLine(inp); finished = true; return -1 }
                    chunkRem = sz
                }
                val want = minOf(len.toLong(), chunkRem).toInt()
                val n = inp.read(b, off, want)
                if (n < 0) { finished = true; return -1 }
                chunkRem -= n
                if (chunkRem == 0L) readAsciiLine(inp)
                return n
            }
            private fun readAsciiLine(stream: InputStream): String? {
                val sb = StringBuilder()
                while (true) {
                    val c = stream.read()
                    if (c < 0) return null
                    if (c == '\n'.code) break
                    if (c != '\r'.code) sb.append(c.toChar())
                    if (sb.length > 256) return null
                }
                return sb.toString()
            }
        }
    }

    private fun cancelRemoteSession(sid: String) {
        if (sid.isBlank()) return
        val rs = receiveSessions[sid]
        if (rs != null) {
            rs.cancelled.set(true)
            synchronized(rs.sockets) { rs.sockets.forEach { runCatching { it.close() } } }
            for (iid in rs.itemIds.values) {
                updateItem(iid) { cur ->
                    if (cur.status == Status.WAITING || cur.status == Status.TRANSFERRING) cur.copy(status = Status.CANCELLED, message = "对方取消了传输，半成品已清理", speedBps = 0L) else cur
                }
            }
        }
        val sendGroup = sendGroups[sid]
        if (sendGroup != null) {
            sendGroup.cancelled.set(true)
            synchronized(sendGroup.sockets) { sendGroup.sockets.forEach { runCatching { it.close() } } }
        }
    }

    private fun updateItem(id: String, transform: (Item) -> Item) {
        items.computeIfPresent(id) { _, cur -> transform(cur) }
        onItemsChanged?.invoke()
    }

    fun itemsList(): List<Item> = items.values.sortedByDescending { it.startedAt }

    fun clearFinishedItems() {
        val removable = items.values.filter { it.status == Status.DONE || it.status == Status.ERROR || it.status == Status.CANCELLED }
        for (it in removable) items.remove(it.id, it)
        onItemsChanged?.invoke()
    }

    fun cancelItem(itemId: String) {
        val it = items[itemId] ?: return
        itemCancel[itemId]?.set(true)
        if (it.dir == Dir.SEND) {
            val sg = sendGroups.values.firstOrNull { g -> itemId in g.itemIds } ?: return
            sg.cancelled.set(true)
            synchronized(sg.sockets) { sg.sockets.forEach { runCatching { it.close() } } }
            for (iid in sg.itemIds) {
                updateItem(iid) { cur ->
                    if (cur.status == Status.PREPARING || cur.status == Status.WAITING || cur.status == Status.TRANSFERRING) {
                        cur.copy(status = Status.CANCELLED, message = "已取消", speedBps = 0L)
                    } else cur
                }
            }
            val rsid = sg.remoteSessionId.get()
            if (rsid != null) {
                Thread {
                    runCatching { httpPost(sg.host, sg.port, "${NearbyProtocol.API}/cancel" + NearbyProtocol.buildQuery(mapOf("sessionId" to rsid)), ByteArray(0), 1500, 2000) }
                }.apply { isDaemon = true; name = "nearby-cancel-notify" }.start()
            }
        } else if (it.dir == Dir.RECEIVE) {
            val rs = receiveSessions[it.sessionId]
            if (rs != null) cancelRemoteSession(it.sessionId) else {
                itemCancel[itemId]?.set(true)
                updateItem(itemId) { cur -> if (cur.status == Status.TRANSFERRING || cur.status == Status.WAITING) cur.copy(status = Status.CANCELLED, message = "已取消", speedBps = 0L) else cur }
            }
        }
    }

    // ------------------------------------------------------------------ 反向链接分享（浏览器直接下载）

    fun startShareLink(files: List<SharedSource>, pin: String = ""): String {
        if (files.isEmpty()) return ""
        pruneShareLinks(System.currentTimeMillis())
        val sid = UUID.randomUUID().toString().replace("-", "").take(10)
        shareLinks[sid] = SharedLink(sid, files, pin) to System.currentTimeMillis()
        shareOrder.add(sid)
        return sid
    }

    fun stopShareLink(sessionId: String) {
        shareLinks.remove(sessionId)
        shareOrder.remove(sessionId)
    }

    fun activeShareUrl(): String {
        val latest = latestShareLink() ?: return ""
        val sid = latest.first.sessionId
        val pinPart = if (latest.first.pin.isNotEmpty()) "&pin=${NearbyProtocol.urlEncode(latest.first.pin)}" else ""
        return "http://${ownPrimaryIp()}:$httpPort/?s=${NearbyProtocol.urlEncode(sid)}$pinPart"
    }

    fun hasActiveShare(): Boolean {
        pruneShareLinks(System.currentTimeMillis())
        return shareLinks.isNotEmpty()
    }

    private fun latestShareLink(): Pair<SharedLink, Long>? {
        val list = shareOrder.toList()
        for (i in list.size - 1 downTo 0) {
            val entry = shareLinks[list[i]] ?: continue
            return entry
        }
        return null
    }

    private fun pruneShareLinks(now: Long) {
        val expired = shareLinks.filterValues { now - it.second > 60 * 60_000L }.keys
        for (k in expired) { shareLinks.remove(k); shareOrder.remove(k) }
    }

    private fun findShareFor(req: NearbyProtocol.HttpRequest): SharedLink? {
        val sid = req.query["sessionId"] ?: req.query["s"]
        if (sid != null) return shareLinks[sid]?.first
        return latestShareLink()?.first
    }

    private fun handlePrepareDownload(out: OutputStream, req: NearbyProtocol.HttpRequest) {
        val link = findShareFor(req)
        if (link == null) { NearbyProtocol.writeResponse(out, 403); return }
        if (link.pin.isNotEmpty() && req.query["pin"] != link.pin) {
            NearbyProtocol.writeResponse(out, 401)
            return
        }
        val filesJson = JSONObject()
        for (f in link.files) filesJson.put(f.id, NearbyProtocol.FileOffer(f.id, f.name, f.size, f.mime, f.sha256).toJson())
        val json = JSONObject().put("info", peerInfo().toJson()).put("sessionId", link.sessionId).put("files", filesJson)
        NearbyProtocol.writeResponse(out, 200, json.toString().toByteArray(StandardCharsets.UTF_8))
    }

    private fun handleDownload(out: OutputStream, req: NearbyProtocol.HttpRequest, client: Socket) {
        val link = findShareFor(req)
        val sid = req.query["sessionId"] ?: link?.sessionId.orEmpty()
        val fid = req.query["fileId"].orEmpty()
        if (link == null || fid.isEmpty()) { NearbyProtocol.writeResponse(out, 400); return }
        if (link.pin.isNotEmpty() && req.query["pin"] != link.pin) { NearbyProtocol.writeResponse(out, 401); return }
        val src = link.files.firstOrNull { it.id == fid } ?: run { NearbyProtocol.writeResponse(out, 404); return }
        val iid = "d_${UUID.randomUUID().toString().take(8)}"
        val encodedName = NearbyProtocol.urlEncode(src.name)
        items[iid] = Item(
            id = iid, sessionId = sid, fileId = fid, name = src.name, mime = src.mime, size = src.size, transferred = 0L,
            speedBps = 0L, dir = Dir.BROWSER_DOWNLOAD, peerName = "浏览器接收方", status = Status.TRANSFERRING,
            message = "浏览器正在下载", startedAt = System.currentTimeMillis()
        )
        onItemsChanged?.invoke()
        try {
            NearbyProtocol.writeResponseHeader(
                out, 200, src.size, src.mime.ifBlank { "application/octet-stream" },
                mapOf("Content-Disposition" to "attachment; filename=\"file\"; filename*=UTF-8''$encodedName")
            )
            src.openStream().use { fin ->
                val buf = ByteArray(64 * 1024)
                var total = 0L
                var lastEmit = System.currentTimeMillis()
                var lastBytes = 0L
                var speed = 0L
                while (true) {
                    val n = fin.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    total += n
                    val now = System.currentTimeMillis()
                    if (now - lastEmit >= 500L) {
                        speed = ((total - lastBytes) * 1000L / (now - lastEmit).coerceAtLeast(1L))
                        lastBytes = total; lastEmit = now
                        updateItem(iid) { it.copy(transferred = total, speedBps = speed) }
                    }
                }
                out.flush()
                updateItem(iid) { it.copy(status = Status.DONE, transferred = total, speedBps = 0L, message = "浏览器下载完成") }
            }
        } catch (_: Exception) {
            updateItem(iid) { it.copy(status = Status.CANCELLED, speedBps = 0L, message = "下载连接已断开") }
            runCatching { client.close() }
        }
    }

    // ------------------------------------------------------------------ 发送端（HTTP 客户端，流式二进制）

    /** 同步执行一批文件发送（在后台线程调用）；每个文件对应一条 Item 并通过 onItemsChanged 推送进度。 */
    fun sendBatchBlocking(
        host: String,
        port: Int,
        entries: List<OutgoingEntry>,
        pin: String = "",
        labelPeer: String = ""
    ): Boolean {
        if (entries.isEmpty()) return false
        val groupId = UUID.randomUUID().toString().replace("-", "")
        val preparedItemIds = entries.map { e ->
            val iid = "s_${UUID.randomUUID().toString().take(10)}"
            items[iid] = Item(
                id = iid, sessionId = groupId, fileId = e.id, name = e.name, mime = e.mime, size = e.size, transferred = 0L,
                speedBps = 0L, dir = Dir.SEND, peerName = labelPeer.ifBlank { "$host:$port" }, status = Status.PREPARING,
                message = "准备文件中…", startedAt = System.currentTimeMillis()
            )
            iid
        }
        onItemsChanged?.invoke()

        val group = SendGroup(groupId, host, port, itemIds = preparedItemIds)
        sendGroups[groupId] = group
        for (iid in preparedItemIds) itemCancel[iid] = AtomicBoolean(false)

        fun failAll(msg: String, cancelled: Boolean = false) {
            for (iid in preparedItemIds) {
                updateItem(iid) { cur ->
                    if (cur.status == Status.DONE || cur.status == Status.CANCELLED || cur.status == Status.ERROR) cur
                    else cur.copy(status = if (cancelled || group.cancelled.get()) Status.CANCELLED else Status.ERROR, message = msg, speedBps = 0L)
                }
            }
        }

        try {
            // 1. 计算 SHA-256（流式读盘，不占内存）
            val offers = ArrayList<NearbyProtocol.FileOffer>()
            for ((idx, e) in entries.withIndex()) {
                if (group.cancelled.get()) { failAll("已取消", true); return false }
                val sha = sha256OfFile(e.file) { p -> /* 计算进度轻量忽略 */ }
                if (group.cancelled.get()) { failAll("已取消", true); return false }
                offers.add(NearbyProtocol.FileOffer(e.id, NearbyProtocol.safeFileName(e.name), e.file.length().coerceAtLeast(0L), e.mime, sha))
                preparedItemIds[idx].let { iid -> updateItem(iid) { it.copy(size = e.file.length().coerceAtLeast(0L), message = "等待对方确认接收…", status = Status.WAITING) } }
            }

            val filesJson = JSONObject()
            for (o in offers) filesJson.put(o.id, o.toJson())
            val reqJson = JSONObject().put("info", peerInfo().toJson()).put("files", filesJson)
                .toString().toByteArray(StandardCharsets.UTF_8)

            val preparePath = "${NearbyProtocol.API}/prepare-upload" + if (pin.isNotBlank()) NearbyProtocol.buildQuery(mapOf("pin" to pin.trim())) else ""
            var prepRes: NearbyProtocol.HttpClientResponse? = null
            runCatching {
                prepRes = httpPostStreaming(
                    host, port, preparePath, "application/json; charset=utf-8", reqJson.size.toLong(),
                    { out -> out.write(reqJson) },
                    group, connectTimeoutMs = 6000, readTimeoutMs = 75_000, collectResponseBody = true
                )
            }.onFailure { ex ->
                if (group.cancelled.get()) failAll("已取消", true)
                else failAll("无法连接对方：请确认双方在同一 Wi-Fi/热点、对方已开启互传（${ex.javaClass.simpleName}）")
            }
            if (group.cancelled.get()) { failAll("已取消", true); return false }
            val pr = prepRes ?: return false
            when (pr.code) {
                200 -> Unit
                401 -> { failAll("对方要求 PIN 或 PIN 不正确（可在接收页填写对方 PIN）"); return false }
                403 -> { failAll("对方拒绝了这次接收", cancelled = true); return false }
                409 -> { failAll("对方正在接收其他文件（HTTP 409），请稍后再试"); return false }
                204 -> { failAll("对方没有需要接收的文件", cancelled = true); return false }
                else -> { failAll("对方拒绝准备请求（HTTP ${pr.code}）"); return false }
            }
            val root = runCatching { JSONObject(String(pr.body, StandardCharsets.UTF_8)) }.getOrNull()
            val remoteSid = root?.optString("sessionId").orEmpty()
            val tokensObj = root?.optJSONObject("files")
            if (remoteSid.isBlank() || tokensObj == null) { failAll("对方返回的会话数据无效"); return false }
            group.remoteSessionId.set(remoteSid)
            for (iid in preparedItemIds) updateItem(iid) { it.copy(sessionId = remoteSid) }

            // 2. 逐个文件流式上传（仅上传对方接受的 fileId）
            var uploadedAny = false
            for (o in offers) {
                val token = tokensObj.optString(o.id, "").let { if (tokensObj.has(o.id)) it else "" }
                val myIid = preparedItemIds[offers.indexOfFirst { it.id == o.id }]
                if (token.isBlank()) {
                    updateItem(myIid) { it.copy(status = Status.CANCELLED, message = "对方未选择接收这个文件", speedBps = 0L) }
                    continue
                }
                if (group.cancelled.get()) {
                    updateItem(myIid) { it.copy(status = Status.CANCELLED, message = "已取消", speedBps = 0L) }
                    continue
                }
                val entryForUpload = entries.firstOrNull { it.id == o.id } ?: continue
                val qp = NearbyProtocol.buildQuery(mapOf("sessionId" to remoteSid, "fileId" to o.id, "token" to token))
                var uploadCode = -1
                var uploadBody: ByteArray = ByteArray(0)
                var uploadErr: Exception? = null
                try {
                    val r = httpPostStreaming(
                        host, port, "${NearbyProtocol.API}/upload$qp", "application/octet-stream", o.size,
                        { out -> streamFileBody(entryForUpload, myIid, group, out) },
                        group, connectTimeoutMs = 6000, readTimeoutMs = 60_000, collectResponseBody = true
                    )
                    uploadCode = r.code
                    uploadBody = r.body
                } catch (ex: Exception) {
                    uploadErr = ex
                }
                if (group.cancelled.get()) {
                    updateItem(myIid) { if (it.status != Status.DONE) it.copy(status = Status.CANCELLED, message = "已取消", speedBps = 0L) else it }
                    notifyCancelRemote(host, port, remoteSid)
                    return false
                }
                when {
                    uploadCode == 200 -> {
                        uploadedAny = true
                        updateItem(myIid) { it.copy(status = Status.DONE, transferred = it.size, speedBps = 0L, message = "对方已接收") }
                    }
                    uploadCode == 422 -> {
                        updateItem(myIid) { it.copy(status = Status.ERROR, message = "SHA-256 校验不一致（HTTP 422）", speedBps = 0L) }
                    }
                    else -> {
                        val detail = String(uploadBody, StandardCharsets.UTF_8).take(80)
                        updateItem(myIid) {
                            it.copy(
                                status = Status.ERROR, speedBps = 0L,
                                message = if (uploadErr != null) "传输中断：连接被对方关闭或网络不稳定" else "对方接收失败（HTTP $uploadCode）${if (detail.isNotBlank()) " $detail" else ""}"
                            )
                        }
                    }
                }
            }
            return uploadedAny
        } catch (_: Exception) {
            if (group.cancelled.get()) failAll("已取消", true) else failAll("发送失败，请检查网络后重试")
            return false
        } finally {
            sendGroups.remove(groupId)
            for (iid in preparedItemIds) itemCancel.remove(iid)
        }
    }

    private fun notifyCancelRemote(host: String, port: Int, sessionId: String) {
        runCatching {
            httpPost(host, port, "${NearbyProtocol.API}/cancel" + NearbyProtocol.buildQuery(mapOf("sessionId" to sessionId)), ByteArray(0), 1500, 2000)
        }
    }

    private fun streamFileBody(o: OutgoingEntry, itemId: String, group: SendGroup, out: OutputStream) {
        FileInputStream(o.file).use { fin ->
            val buf = ByteArray(128 * 1024)
            var total = 0L
            var lastEmit = 0L
            var lastSpeedAt = System.currentTimeMillis()
            var lastBytes = 0L
            var speed = 0L
            updateItem(itemId) { it.copy(status = Status.TRANSFERRING, message = "正在发送", speedBps = 0L) }
            while (total < o.size) {
                if (group.cancelled.get()) throw IOException("CANCELLED")
                val want = minOf(buf.size.toLong(), o.size - total).toInt()
                val n = fin.read(buf, 0, want)
                if (n < 0) throw IOException("Unexpected EOF")
                out.write(buf, 0, n)
                total += n
                val now = System.currentTimeMillis()
                if (now - lastSpeedAt >= 500L) {
                    speed = (total - lastBytes) * 1000L / (now - lastSpeedAt).coerceAtLeast(1L)
                    lastBytes = total; lastSpeedAt = now
                }
                if (total - lastEmit >= 256L * 1024L || total == o.size) {
                    lastEmit = total
                    val sp = speed
                    updateItem(itemId) { it.copy(transferred = total, speedBps = sp) }
                }
            }
        }
        out.flush()
    }

    private fun sha256OfFile(file: File, progress: (Long) -> Unit): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { inp ->
            val buf = ByteArray(128 * 1024)
            while (true) {
                val n = inp.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun httpPost(host: String, port: Int, path: String, body: ByteArray, connectTimeoutMs: Int, readTimeoutMs: Int): NearbyProtocol.HttpClientResponse {
        val s = Socket()
        try {
            s.connect(InetSocketAddress(host, port), connectTimeoutMs)
            s.soTimeout = readTimeoutMs
            s.tcpNoDelay = true
            NearbyProtocol.writePostRequest(s.getOutputStream(), path, body)
            return NearbyProtocol.readClientResponse(BufferedInputStream(s.getInputStream()))
        } finally {
            runCatching { s.close() }
        }
    }

    private fun httpPostStreaming(
        host: String, port: Int, path: String, contentType: String, contentLength: Long,
        writeBody: (OutputStream) -> Unit, group: SendGroup,
        connectTimeoutMs: Int, readTimeoutMs: Int, collectResponseBody: Boolean
    ): NearbyProtocol.HttpClientResponse {
        val s = Socket()
        group.sockets.add(s)
        try {
            s.connect(InetSocketAddress(host, port), connectTimeoutMs)
            s.soTimeout = readTimeoutMs
            s.tcpNoDelay = true
            val out = s.getOutputStream()
            val head = buildString {
                append("POST ").append(path).append(" HTTP/1.1\r\n")
                append("Content-Type: ").append(contentType).append("\r\n")
                append("Content-Length: ").append(contentLength).append("\r\n")
                append("Connection: close\r\n\r\n")
            }.toByteArray(StandardCharsets.US_ASCII)
            out.write(head)
            writeBody(out)
            out.flush()
            val res = NearbyProtocol.readClientResponse(BufferedInputStream(s.getInputStream()))
            return NearbyProtocol.HttpClientResponse(res.code, res.headers, if (collectResponseBody) res.body else ByteArray(0))
        } finally {
            group.sockets.remove(s)
            runCatching { s.close() }
        }
    }
}
