package com.zhaoxi.app.rocket

import android.content.Context
import android.net.wifi.WifiManager
import com.zhaoxi.app.update.PackageHandoffLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 好友组队局域网一次性交换层（纯本地 WiFi/热点，不触任何云端服务器）：
 * - 大厅打开期间才监听 HTTP（48831–48836）与发送组播信标（239.255.74.31:48832）；
 * - 加入动作只有一次 HTTP GET /join：服务端把客人昵称并入成员表并在同一次响应返回完整任务卡；
 * - 客人拿到任务卡后立刻 close 发现 socket 并停止扫描，此后飞行全程不再有任何设备间通信；
 * - 关闭大厅对话框即调用 stopAll() 释放全部 socket、组播锁与线程。
 */
object FormationLan {
    private val lock = Any()
    private val serverRunning = AtomicBoolean(false)
    private val discRunning = AtomicBoolean(false)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var discSocket: MulticastSocket? = null
    private var serverThread: Thread? = null
    private var beaconThread: Thread? = null
    private var discThread: Thread? = null
    private var beaconTx: MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    @Volatile private var template: FormationLogic.Manifest? = null
    @Volatile private var boundPort: Int = 0
    private val members = ArrayList<String>()
    private val nearbyTeams = ConcurrentHashMap<String, FormationLogic.TeamBeacon>()

    private const val PREFS = "zhaoxi_formation_local"
    private const val KEY_CARD = "card_kv"

    fun localIpv4s(): List<String> = runCatching {
        val out = LinkedHashSet<String>()
        for (ni in Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!ni.isUp || ni.isLoopback) continue
            for (a in ni.inetAddresses) {
                if (a is Inet4Address && !a.isLoopbackAddress && PackageHandoffLogic.isPrivateOrLanIp(a.hostAddress ?: "")) {
                    a.hostAddress?.let { out.add(it) }
                }
            }
        }
        out.toList()
    }.getOrDefault(emptyList())

    fun serverPort(): Int = boundPort
    fun isServerRunning(): Boolean = serverRunning.get()

    fun serverManifestSnapshot(): FormationLogic.Manifest? {
        val t = template ?: return null
        return t.copy(port = boundPort, members = synchronized(lock) { members.toList() })
    }

    fun startServer(ctx: Context, teamName: String, destId: String, destName: String, durationMin: Int, hostAlias: String): Int {
        stopServer()
        val app = ctx.applicationContext
        val teamId = UUID.randomUUID().toString().replace("-", "").take(10)
        val hostClean = FormationLogic.cleanAlias(hostAlias)
        val tn = FormationLogic.cleanText(teamName, 20).ifBlank { "好友编队" }
        val t0 = FormationLogic.Manifest(
            teamId = teamId, teamName = tn, destId = destId, destName = destName,
            durationMin = durationMin.coerceIn(1, 600), members = listOf(hostClean), port = 0
        )
        var bound: ServerSocket? = null
        for (port in FormationLogic.HTTP_PORT_BASE..FormationLogic.HTTP_PORT_MAX) {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(port))
                bound = ss; break
            } catch (_: Exception) {}
        }
        val ss = bound ?: throw IllegalStateException("组队大厅端口暂被占用，请稍后重试")
        synchronized(lock) {
            template = t0
            members.clear()
            members.add(hostClean)
            boundPort = ss.localPort
        }
        serverSocket = ss
        serverRunning.set(true)
        acquireMulticastLock(app)

        serverThread = Thread({
            while (serverRunning.get()) {
                try {
                    val client = ss.accept()
                    Thread({ handleLobbyClient(app, client) }, "zxform-http").apply { isDaemon = true; start() }
                } catch (_: Exception) {
                    if (!serverRunning.get()) break
                }
            }
        }, "zxform-http-accept").apply { isDaemon = true; start() }

        beaconTx = runCatching {
            val ms = MulticastSocket(InetSocketAddress((localIpv4s().firstOrNull() ?: "0.0.0.0"), 0))
            ms.broadcast = true
            ms.timeToLive = 4
            ms
        }.getOrNull()

        beaconThread = Thread({
            val group = InetAddress.getByName(FormationLogic.UDP_GROUP)
            val limitedBc = InetAddress.getByName("255.255.255.255")
            while (serverRunning.get()) {
                try {
                    val m = serverManifestSnapshot() ?: break
                    val bytes = FormationLogic.encodeBeacon(m).toByteArray(Charsets.UTF_8)
                    runCatching { beaconTx?.send(DatagramPacket(bytes, bytes.size, group, FormationLogic.UDP_PORT)) }
                    runCatching { beaconTx?.send(DatagramPacket(bytes, bytes.size, limitedBc, FormationLogic.UDP_PORT)) }
                    // 按网卡子网定向广播兜底（热点/多网卡场景）
                    for (ip in localIpv4s()) {
                        val bc = PackageHandoffLogic.ipv4DirectedBroadcast(ip, 24) ?: continue
                        runCatching { beaconTx?.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName(bc), FormationLogic.UDP_PORT)) }
                    }
                    Thread.sleep(2500L)
                } catch (_: InterruptedException) {
                    break
                } catch (_: Exception) {
                    if (!serverRunning.get()) break
                    runCatching { Thread.sleep(1500L) }
                }
            }
        }, "zxform-beacon-tx").apply { isDaemon = true; start() }
        return boundPort
    }

    private fun handleLobbyClient(ctx: Context, client: Socket) {
        try {
            client.soTimeout = 10_000
            val remote = (client.inetAddress as? Inet4Address)?.hostAddress ?: ""
            if (!PackageHandoffLogic.isPrivateOrLanIp(remote)) { runCatching { client.close() }; return }
            val inp = BufferedInputStream(client.inputStream)
            val out: OutputStream = client.outputStream
            // 只读请求行与头部，直到空行（不读 body）
            val lines = ArrayList<String>()
            val lineBuf = StringBuilder()
            var done = false
            while (!done && lines.size < 64) {
                val b = inp.read()
                if (b < 0) break
                when (b.toInt()) {
                    13 -> { // \r
                        val nb = inp.read()
                        if (nb == 10) {
                            lines.add(lineBuf.toString()); lineBuf.setLength(0)
                            if (lines.last().isBlank()) done = true
                        }
                    }
                    10 -> {
                        lines.add(lineBuf.toString()); lineBuf.setLength(0)
                        if (lines.last().isBlank()) done = true
                    }
                    else -> if (lineBuf.length < 4096) lineBuf.append(b.toChar())
                }
            }
            val reqLine = lines.firstOrNull().orEmpty()
            val parts = reqLine.split(" ")
            if (parts.size < 2 || parts[0].uppercase() != "GET") {
                writeHttp(out, 400, "Bad Request", "{\"ok\":false}".toByteArray()); return
            }
            val fullPath = parts[1]
            val path = fullPath.substringBefore('?')
            when (path) {
                FormationLogic.API_JOIN -> {
                    val query = if ('?' in fullPath) fullPath.substringAfter('?') else ""
                    val params = FormationLogic.decodeKv(query)
                    val alias = FormationLogic.cleanAlias(params["alias"] ?: "队友")
                    val snap: FormationLogic.Manifest? = synchronized(lock) {
                        val cur = template
                        if (cur != null) {
                            val merged = FormationLogic.addMember(members, alias)
                            members.clear(); members.addAll(merged)
                            cur.copy(port = boundPort, members = members.toList())
                        } else null
                    }
                    if (snap != null) {
                        writeHttp(out, 200, "OK", FormationLogic.encodeManifest(snap).toByteArray(Charsets.UTF_8))
                    } else {
                        writeHttp(out, 503, "Closed", "{\"ok\":false}".toByteArray())
                    }
                }
                FormationLogic.API_META -> {
                    val snap = serverManifestSnapshot()
                    if (snap != null) writeHttp(out, 200, "OK", FormationLogic.encodeManifest(snap).toByteArray(Charsets.UTF_8))
                    else writeHttp(out, 503, "Closed", "{\"ok\":false}".toByteArray())
                }
                else -> writeHttp(out, 404, "Not Found", "{\"ok\":false}".toByteArray())
            }
        } catch (_: Exception) {
        } finally {
            runCatching { client.close() }
        }
    }

    private fun writeHttp(out: OutputStream, code: Int, reason: String, body: ByteArray) {
        val head = "HTTP/1.1 $code $reason\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        out.write(head.toByteArray(Charsets.UTF_8))
        out.write(body)
        out.flush()
    }

    fun stopServer() {
        serverRunning.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { beaconTx?.close() }
        beaconTx = null
        serverThread?.interrupt(); serverThread = null
        beaconThread?.interrupt(); beaconThread = null
        synchronized(lock) {
            template = null
            members.clear()
            boundPort = 0
        }
        releaseMulticastLock()
    }

    // ---------------- 加入方：仅在大厅页监听信标，收到任务卡后立即停止一切发现与连接 ----------------
    fun startDiscovery(ctx: Context) {
        val app = ctx.applicationContext
        stopDiscovery()
        discRunning.set(true)
        acquireMulticastLock(app)
        val group = runCatching { InetAddress.getByName(FormationLogic.UDP_GROUP) }.getOrNull()
        val rx = runCatching {
            val ms = MulticastSocket(null)
            ms.reuseAddress = true
            ms.bind(InetSocketAddress(FormationLogic.UDP_PORT))
            ms.soTimeout = 1200
            var joinedAny = false
            for (ni in Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp || ni.isLoopback || group == null) continue
                runCatching { ms.joinGroup(InetSocketAddress(group, FormationLogic.UDP_PORT), ni); joinedAny = true }
            }
            if (!joinedAny && group != null) runCatching { ms.joinGroup(group) }
            ms
        }.getOrNull()
        discSocket = rx
        if (rx != null) {
            discThread = Thread({
                val buf = ByteArray(2048)
                while (discRunning.get()) {
                    try {
                        val pkt = DatagramPacket(buf, buf.size)
                        rx.receive(pkt)
                        val fromIp = (pkt.address as? Inet4Address)?.hostAddress ?: continue
                        val txt = String(pkt.data, pkt.offset, pkt.length, Charsets.UTF_8)
                        val b = FormationLogic.parseBeacon(txt, fromIp) ?: continue
                        nearbyTeams["${b.teamId}@${b.hostIp}"] = b
                    } catch (_: java.net.SocketTimeoutException) {
                        val now = System.currentTimeMillis()
                        nearbyTeams.entries.removeIf { now - it.value.lastSeenMs > 10_000L }
                    } catch (_: Exception) {
                        if (!discRunning.get()) break
                    }
                }
            }, "zxform-beacon-rx").apply { isDaemon = true; start() }
        }
        // 进入页面立刻做一次 TCP /meta 扫描兜底（组播被隔离时也能找到大厅，只扫一轮不轮询）
        Thread({ scanTeamsOnce() }, "zxform-scan-once").apply { isDaemon = true }.start()
    }

    fun scanTeamsOnce() {
        val hosts = PackageHandoffLogic.lanScanHosts(localIpv4s(), maxSubnets = 3, maxHostsPerSubnet = 254)
        val ports = listOf(FormationLogic.HTTP_PORT_BASE, boundPort).filter { it > 0 }.distinct()
        val pool = Executors.newFixedThreadPool(40) { r -> Thread(r, "zxform-meta-probe").apply { isDaemon = true } }
        try {
            for (h in hosts) {
                for (pt in ports) {
                    pool.execute {
                        val m = fetchManifestQuiet(h, pt, FormationLogic.API_META, connectMs = 600, readMs = 1000)
                        if (m != null) nearbyTeams["${m.teamId}@$h"] = FormationLogic.beaconOf(m, h)
                    }
                }
            }
            pool.shutdown()
            runCatching { pool.awaitTermination(8, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }
    }

    fun nearbyTeamsSnapshot(): List<FormationLogic.TeamBeacon> =
        nearbyTeams.values.sortedByDescending { it.lastSeenMs }.distinctBy { "${it.teamId}|${it.destId}" }

    fun stopDiscovery() {
        discRunning.set(false)
        runCatching { discSocket?.close() }
        discSocket = null
        discThread?.interrupt(); discThread = null
        nearbyTeams.clear()
    }

    fun stopAll() {
        stopDiscovery()
        stopServer()
        releaseMulticastLock()
    }

    private fun fetchManifestQuiet(host: String, port: Int, path: String, connectMs: Int, readMs: Int, query: String = ""): FormationLogic.Manifest? {
        if (!PackageHandoffLogic.isPrivateOrLanIp(host)) return null
        var conn: HttpURLConnection? = null
        return try {
            val url = "http://$host:$port$path" + if (query.isNotBlank()) "?$query" else ""
            conn = (URL(url).openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                connectTimeout = connectMs; readTimeout = readMs; requestMethod = "GET"; useCaches = false
            }
            if (conn.responseCode != 200) return null
            val txt = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            FormationLogic.parseManifest(txt)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /** 加入编队：一次请求即返回完整任务卡；成功后立即停止本机所有大厅发现与组播监听，之后飞行全程离线独立运行。 */
    suspend fun joinTeam(ctx: Context, rawHostInput: String, alias: String): Result<FormationLogic.Manifest> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = rawHostInput.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
            val parts = clean.split(":")
            val host = parts.firstOrNull().orEmpty().trim()
            if (!PackageHandoffLogic.isPrivateOrLanIp(host)) throw IllegalStateException("请输入局域网私网 IP")
            val explicitPort = parts.getOrNull(1)?.toIntOrNull()
            val ports = if (explicitPort != null) listOf(explicitPort) else FormationLogic.HTTP_PORT_BASE..FormationLogic.HTTP_PORT_MAX
            val q = "alias=" + URLEncoder.encode(FormationLogic.cleanAlias(alias), "UTF-8")
            var manifest: FormationLogic.Manifest? = null
            for (pt in ports) {
                manifest = fetchManifestQuiet(host, pt, FormationLogic.API_JOIN, connectMs = 3500, readMs = 5000, query = q)
                if (manifest != null) break
            }
            val m = manifest ?: throw IllegalStateException("未找到可用的编队大厅（请确认对方大厅仍开启且两台在同一 WiFi / 热点）")
            // 只交换一次：成功后立即停止本机扫描与组播 socket
            stopDiscovery()
            m
        }
    }

    fun saveLocalCard(ctx: Context, card: FormationLogic.FormationCard) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_CARD, FormationLogic.encodeCard(card)).apply()
    }

    fun localCard(ctx: Context): FormationLogic.FormationCard? =
        FormationLogic.parseCard(ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CARD, null))

    fun clearLocalCard(ctx: Context) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_CARD).apply()
    }

    private fun acquireMulticastLock(ctx: Context) {
        if (multicastLock?.isHeld == true) return
        runCatching {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wm?.createMulticastLock("zx-formation-lock")?.apply {
                setReferenceCounted(true); acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching { if (multicastLock?.isHeld == true) multicastLock?.release() }
        multicastLock = null
    }
}
