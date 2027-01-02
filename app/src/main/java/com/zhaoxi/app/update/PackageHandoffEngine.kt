package com.zhaoxi.app.update

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.zhaoxi.app.update.PackageHandoffLogic.HandoffMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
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
import java.security.MessageDigest
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * 安装包跨设备互传执行引擎（WiFi / 热点 HTTP + 蓝牙 RFCOMM 双通道）。
 * 云资源保护铁律：本引擎【绝不访问任何云端数据库或云存储】，安装包只在两台本地设备之间点对点直传，
 * 发现心跳为局域网 UDP 小报文（每 2.5 秒几十/一百字节），离开页面立即释放全部 socket、线程与组播锁。
 */
object PackageHandoffEngine {
    private val running = AtomicBoolean(false)
    private val refCount = AtomicInteger(0)
    private val scanInProgress = AtomicBoolean(false)
    private val lock = Any()

    @Volatile private var httpServer: ServerSocket? = null
    @Volatile private var udpGroupSocket: MulticastSocket? = null
    @Volatile private var udpBcSender: DatagramSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var workerThread: Thread? = null
    private val ifaceTxSockets = ArrayList<Pair<NetworkInterface, MulticastSocket>>()
    private val joinedMulticastIfaces = ArrayList<NetworkInterface>()

    @Volatile private var btServerSocket: BluetoothServerSocket? = null
    @Volatile private var btServerRunning: Boolean = false
    private var btAcceptThread: Thread? = null
    private var btDiscoveryReceiver: BroadcastReceiver? = null
    private val btIoExecutor = Executors.newCachedThreadPool { r -> Thread(r, "zx-bt-io").apply { isDaemon = true } }
    private val btProbeQueue = Executors.newSingleThreadExecutor { r -> Thread(r, "zx-bt-meta-queue").apply { isDaemon = true } }
    private val queuedBtProbeAddr: MutableSet<String> = Collections.synchronizedSet(HashSet<String>())

    @Volatile private var appCtx: Context? = null
    private val peersMap = ConcurrentHashMap<String, HandoffMeta>()
    private val btMetaMap = ConcurrentHashMap<String, HandoffMeta>()
    private val btNearbyMap = ConcurrentHashMap<String, BluetoothDevice>()
    private val btProbeStateMap = ConcurrentHashMap<String, String>()
    private val lastUnicastReplyMs = ConcurrentHashMap<String, Long>()
    private val incomingQueue = java.util.concurrent.ConcurrentLinkedQueue<Pair<File, HandoffMeta>>()
    @Volatile private var cachedMeta: HandoffMeta? = null
    private var cachedMetaKey: String = ""

    /** 状态与事件：同时提供轮询快照（跨页面/弹窗切换不丢事件）与兼容回调。 */
    @Volatile var shareProgressValue: Float = 0f
        private set
    @Volatile var btStatusMessage: String = "未开启蓝牙共享监听"
        private set
    @Volatile var onIncomingVerifiedApk: ((File, HandoffMeta) -> Unit)? = null
    @Volatile var onShareProgress: ((Float) -> Unit)? = null
    @Volatile var onBtStateText: ((String) -> Unit)? = null

    private fun reportBt(msg: String) {
        btStatusMessage = msg
        onBtStateText?.invoke(msg)
    }

    fun pollIncomingVerifiedApk(): Pair<File, HandoffMeta>? = incomingQueue.poll()

    const val BT_UUID_STR = "b8f3a7c1-5e42-4d19-9c6a-2f8d7e1b3a40"
    private val BT_UUID: UUID = UUID.fromString(BT_UUID_STR)
    private const val BT_SERVICE_NAME = "ZhaoxiPkgHandoff"

    data class IncomingCandidate(val file: File, val meta: HandoffMeta, val fromPush: Boolean, val fromMethod: String)

    // ------------------------------------------------------------------ 本机元数据与证书
    fun myVersionCode(ctx: Context): Long {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
    }

    fun myVersionName(ctx: Context): String = UpdateChecker.currentVersion(ctx)

    private fun sha256OfBytes(b: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { x -> "%02x".format(x.toInt() and 0xff) }

    private fun extractCertFromPackageInfo(pi: PackageInfo): String {
        val sigs: Array<Signature>? = if (Build.VERSION.SDK_INT >= 28) {
            val si = pi.signingInfo
            when {
                si == null -> null
                si.hasMultipleSigners() -> si.apkContentsSigners
                else -> (si.apkContentsSigners?.takeIf { it.isNotEmpty() }) ?: si.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            pi.signatures
        }
        return sigs?.firstOrNull()?.let { runCatching { sha256OfBytes(it.toByteArray()) }.getOrDefault("") }.orEmpty()
    }

    /** 本机已安装包签名证书 SHA-256（当前签名者优先，多方案/老 ROM 兜底 GET_SIGNATURES）。 */
    fun myCertSha256(ctx: Context): String = runCatching {
        val pm = ctx.packageManager
        val pi = if (Build.VERSION.SDK_INT >= 28) pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                 else @Suppress("DEPRECATION") pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES)
        val primary = extractCertFromPackageInfo(pi)
        if (primary.isNotBlank()) return primary
        @Suppress("DEPRECATION")
        val legacy = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES)
        extractCertFromPackageInfo(legacy)
    }.getOrDefault("")

    /**
     * 读取任意 APK 文件的包名、versionCode 与签名证书 SHA-256。
     * 注意：传入文件必须以 .apk 结尾，部分国产 ROM 对非 .apk 后缀文件不返回 signingInfo。
     */
    fun inspectApkFile(ctx: Context, apk: File): Triple<String, Long, String> {
        val pm = ctx.packageManager
        val path = apk.absolutePath
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val pi: PackageInfo = pm.getPackageArchiveInfo(path, flags)
            ?: throw IllegalStateException("文件不是可识别的安卓安装包（APK 解析失败）")
        val pkg = pi.packageName ?: ""
        val vc = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
        var cert = extractCertFromPackageInfo(pi)
        if (cert.isBlank()) {
            val pi2 = pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES)
            if (pi2 != null) cert = extractCertFromPackageInfo(pi2)
        }
        return Triple(pkg, vc, cert)
    }

    private fun cachedLocalMeta(ctx: Context): HandoffMeta = synchronized(lock) { cachedLocalMetaLocked(ctx) }

    private fun cachedLocalMetaLocked(ctx: Context): HandoffMeta {
        val source = File(ctx.applicationInfo.sourceDir)
        val mtime = source.lastModified()
        val key = "${source.absolutePath}|${source.length()}|$mtime"
        val prev = cachedMeta
        if (prev != null && cachedMetaKey == key) return prev
        val size = source.length()
        val sha = PackageHandoffLogic.sha256FileHex(source)
        val cert = myCertSha256(ctx)
        val abis = PackageHandoffLogic.detectApkAbis(source)
        val p = prefsDeviceId(ctx)
        val name = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(24).ifBlank { "朝夕设备" }
        val port = httpServer?.localPort ?: PackageHandoffLogic.HTTP_PORT_BASE
        val meta = HandoffMeta(
            deviceId = p, deviceName = name, versionName = myVersionName(ctx), versionCode = myVersionCode(ctx),
            sizeBytes = size, sha256 = sha, certSha256 = cert, apkAbis = abis, httpPort = port
        )
        cachedMeta = meta; cachedMetaKey = key
        return meta
    }

    private fun prefsDeviceId(ctx: Context): String = synchronized(lock) {
        val sp = ctx.getSharedPreferences("zhaoxi_pkg_handoff", Context.MODE_PRIVATE)
        val cur = sp.getString("device_id", null)
        if (!cur.isNullOrBlank()) return@synchronized cur
        val fresh = java.util.UUID.randomUUID().toString().take(12)
        sp.edit().putString("device_id", fresh).commit()
        fresh
    }

    fun localAbiSummary(ctx: Context): String =
        PackageHandoffLogic.abiLabel(PackageHandoffLogic.detectApkAbis(File(ctx.applicationInfo.sourceDir)))

    // ------------------------------------------------------------------ 本机 IP 列表（供手动直连显示）
    fun localIpv4s(): List<String> {
        val out = ArrayList<String>()
        runCatching {
            val ifs = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            while (ifs.hasMoreElements()) {
                val ni = ifs.nextElement()
                if (!ni.isUp || ni.isLoopback) continue
                val addrs = ni.inetAddresses
                while (addrs.hasMoreElements()) {
                    val a = addrs.nextElement()
                    if (a is Inet4Address && PackageHandoffLogic.isPrivateOrLanIp(a.hostAddress ?: "")) {
                        out.add(a.hostAddress ?: continue)
                    }
                }
            }
        }
        return out.distinct()
    }

    // ------------------------------------------------------------------ 生命周期：引用计数共享，前台互传界面在则服务在
    /** 多个互传界面（独立弹窗 / 附近互传第 3 标签）同时组合时共享同一引擎，退出一个不再误杀另一个。 */
    fun retain(ctx: Context): Int {
        synchronized(lock) {
            refCount.incrementAndGet()
            return doStartLocked(ctx)
        }
    }

    fun release() {
        val doStop = synchronized(lock) {
            if (refCount.get() > 0) refCount.decrementAndGet()
            refCount.get() == 0
        }
        if (doStop) stop()
    }

    /** 兼容原直接调用：启动共享服务（不额外叠加引用计数）。 */
    fun start(ctx: Context): Int = synchronized(lock) { doStartLocked(ctx) }

    private fun activeLanInterfaces(): List<NetworkInterface> = runCatching {
        Collections.list(NetworkInterface.getNetworkInterfaces()).filter { ni ->
            runCatching {
                ni.isUp && !ni.isLoopback && ni.inetAddresses.toList().any { it is Inet4Address && !it.isLinkLocalAddress }
            }.getOrDefault(false)
        }
    }.getOrDefault(emptyList())

    private fun doStartLocked(ctx: Context): Int {
        appCtx = ctx.applicationContext
        if (running.get() && (httpServer?.isClosed == false)) return httpServer!!.localPort
        peersMap.clear()
        cachedMeta = null
        running.set(true)

        // 1) HTTP 服务（先设 reuseAddress 再 bind，端口顺延；监听 0.0.0.0 覆盖 WiFi/热点/多网卡）
        var bound: ServerSocket? = null
        for (port in PackageHandoffLogic.HTTP_PORT_BASE..PackageHandoffLogic.HTTP_PORT_MAX) {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(port))
                bound = ss; break
            } catch (_: Exception) {}
        }
        if (bound == null) {
            running.set(false)
            throw IllegalStateException("版本互传端口 ${PackageHandoffLogic.HTTP_PORT_BASE}–${PackageHandoffLogic.HTTP_PORT_MAX} 均被占用")
        }
        httpServer = bound
        cachedMeta = null

        // 2) 组播锁
        runCatching {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wm?.createMulticastLock("zx-pkg-handoff-lock")?.apply {
                setReferenceCounted(true); acquire()
            }
        }

        // 3) UDP 接收 socket：加入所有局域网网卡组播组（失败也不影响 TCP 扫描与 HTTP 互传）
        val groupAddr = InetAddress.getByName(PackageHandoffLogic.UDP_GROUP)
        joinedMulticastIfaces.clear()
        ifaceTxSockets.clear()
        val udpRx = runCatching {
            val ms = MulticastSocket(null)
            ms.reuseAddress = true
            ms.bind(InetSocketAddress(PackageHandoffLogic.UDP_PORT))
            ms.soTimeout = 1200
            for (ni in activeLanInterfaces()) {
                runCatching {
                    ms.joinGroup(InetSocketAddress(groupAddr, PackageHandoffLogic.UDP_PORT), ni)
                    joinedMulticastIfaces.add(ni)
                }
            }
            if (joinedMulticastIfaces.isEmpty()) runCatching { ms.joinGroup(groupAddr) }
            ms
        }.getOrNull()
        udpGroupSocket = udpRx

        // 4) 每张网卡独立发送 socket（绑定网卡 IP，避免默认移动数据路由把广播发去错误网卡）
        for (ni in activeLanInterfaces()) {
            runCatching {
                val localIp = ni.inetAddresses.toList().filterIsInstance<Inet4Address>().firstOrNull { !it.isLinkLocalAddress }
                    ?: return@runCatching
                val tx = MulticastSocket(InetSocketAddress(localIp, 0))
                tx.broadcast = true
                tx.timeToLive = 4
                runCatching { tx.networkInterface = ni }
                ifaceTxSockets.add(ni to tx)
            }
        }
        udpBcSender = DatagramSocket().apply { broadcast = true }

        workerThread = Thread({
            val rxThread = udpRx?.let { rx -> Thread({ udpReceiveLoop(rx) }, "zx-pkg-udp-rx").apply { isDaemon = true; start() } }
            val httpThread = Thread({ httpAcceptLoop(bound) }, "zx-pkg-http").apply { isDaemon = true; start() }
            val txThread = Thread({ udpAnnounceLoop() }, "zx-pkg-udp-tx").apply { isDaemon = true; start() }
            scanLanNow() // 启动即做一次 TCP 子网扫描兜底（组播被拦/隔离时也能发现新版设备）
            var ticks = 0
            try {
                while (running.get()) {
                    Thread.sleep(3000L)
                    val now = System.currentTimeMillis()
                    // 纯 TCP 兜底扫描发现的节点没有 UDP 心跳：清理窗口放宽到 35s 且每 9s 扫描一轮，避免两轮扫描间隙把在线伙伴误删闪没
                    peersMap.entries.removeIf { now - it.value.lastSeenMs > 35_000L }
                    ticks++
                    if (ticks % 3 == 0) scanLanNow() // 每 9 秒兜底扫一次局域网存活节点
                }
            } catch (_: InterruptedException) {
            } finally {
                runCatching { rxThread?.interrupt() }
                runCatching { txThread.interrupt() }
                runCatching { httpThread.interrupt() }
            }
        }, "zx-pkg-core").apply { isDaemon = true; start() }
        return bound.localPort
    }

    fun stop() {
        synchronized(lock) {
            refCount.set(0)
            running.set(false)
            runCatching { httpServer?.close() }
            httpServer = null
            val groupAddr = runCatching { InetAddress.getByName(PackageHandoffLogic.UDP_GROUP) }.getOrNull()
            for (ni in joinedMulticastIfaces) {
                if (groupAddr != null) runCatching { udpGroupSocket?.leaveGroup(java.net.InetSocketAddress(groupAddr, PackageHandoffLogic.UDP_PORT), ni) }
            }
            joinedMulticastIfaces.clear()
            for ((_, tx) in ifaceTxSockets) runCatching { tx.close() }
            ifaceTxSockets.clear()
            runCatching { udpGroupSocket?.close() }
            udpGroupSocket = null
            runCatching { udpBcSender?.close() }
            udpBcSender = null
            runCatching { multicastLock?.release() }
            multicastLock = null
            workerThread?.interrupt(); workerThread = null
            peersMap.clear()
            btMetaMap.clear()
            btNearbyMap.clear()
            btProbeStateMap.clear()
            incomingQueue.clear()
            stopBluetoothDiscovery()
            stopBluetoothServer()
        }
    }

    fun snapshotPeers(): List<HandoffMeta> = peersMap.values.toList()

    private fun metaToJson(m: HandoffMeta): JSONObject = JSONObject().apply {
        put("p", PackageHandoffLogic.PROTOCOL)
        put("id", m.deviceId)
        put("name", m.deviceName)
        put("vn", m.versionName)
        put("vc", m.versionCode)
        put("size", m.sizeBytes)
        put("sha", m.sha256)
        put("cert", m.certSha256)
        put("abis", m.apkAbis.joinToString(","))
        put("port", m.httpPort)
    }

    private fun jsonToMeta(o: JSONObject, ip: String): HandoffMeta? {
        if (o.optString("p") != PackageHandoffLogic.PROTOCOL) return null
        val id = o.optString("id")
        if (id.isBlank()) return null
        return HandoffMeta(
            deviceId = id, deviceName = o.optString("name").ifBlank { "朝夕设备" },
            versionName = o.optString("vn"), versionCode = o.optLong("vc", 0L),
            sizeBytes = o.optLong("size", 0L), sha256 = o.optString("sha").lowercase(),
            certSha256 = o.optString("cert").lowercase(),
            apkAbis = o.optString("abis").split(",").map { it.trim() }.filter { it.isNotEmpty() },
            httpPort = o.optInt("port", PackageHandoffLogic.HTTP_PORT_BASE).coerceIn(1024, 65535),
            hostIp = ip, lastSeenMs = System.currentTimeMillis()
        )
    }

    // ------------------------------------------------------------------ UDP 发现 + TCP 子网扫描兜底
    private fun sendAnnounceOnce() {
        val ctx = appCtx ?: return
        if (!running.get()) return
        val m = cachedLocalMeta(ctx)
        val payload = metaToJson(m.copy(httpPort = httpServer?.localPort ?: m.httpPort)).toString().toByteArray(Charsets.UTF_8)
        val groupAddr = InetAddress.getByName(PackageHandoffLogic.UDP_GROUP)
        val limitedBc = InetAddress.getByName("255.255.255.255")
        val txSnapshot = synchronized(lock) { ifaceTxSockets.toList() }
        for ((ni, tx) in txSnapshot) {
            if (tx.isClosed) continue
            runCatching { tx.send(DatagramPacket(payload, payload.size, groupAddr, PackageHandoffLogic.UDP_PORT)) }
            val directed = ni.interfaceAddresses.mapNotNull { ia ->
                val a = ia.address
                if (a is Inet4Address) PackageHandoffLogic.ipv4DirectedBroadcast(a.hostAddress ?: "", ia.networkPrefixLength.toInt()) else null
            }.distinct()
            for (b in directed) {
                runCatching { tx.send(DatagramPacket(payload, payload.size, InetAddress.getByName(b), PackageHandoffLogic.UDP_PORT)) }
            }
            runCatching { tx.send(DatagramPacket(payload, payload.size, limitedBc, PackageHandoffLogic.UDP_PORT)) }
        }
        // 未绑定网卡兜底 socket（网卡列表为空或绑定失败时保底）
        val sender = udpBcSender
        if (sender != null && !sender.isClosed) {
            runCatching { sender.send(DatagramPacket(payload, payload.size, groupAddr, PackageHandoffLogic.UDP_PORT)) }
            runCatching { sender.send(DatagramPacket(payload, payload.size, limitedBc, PackageHandoffLogic.UDP_PORT)) }
        }
    }

    private fun udpAnnounceLoop() {
        while (running.get()) {
            try {
                sendAnnounceOnce()
                Thread.sleep(2000L)
            } catch (_: InterruptedException) {
                break
            } catch (_: Exception) {
                runCatching { Thread.sleep(1500L) }
            }
        }
    }

    private fun udpReceiveLoop(rx: MulticastSocket) {
        val buf = ByteArray(8192)
        while (running.get()) {
            try {
                val pkt = DatagramPacket(buf, buf.size)
                rx.receive(pkt)
                val fromIp = (pkt.address as? Inet4Address)?.hostAddress ?: continue
                if (!PackageHandoffLogic.isPrivateOrLanIp(fromIp)) continue
                val text = String(pkt.data, pkt.offset, pkt.length, Charsets.UTF_8)
                val o = JSONObject(text)
                val meta = jsonToMeta(o, fromIp) ?: continue
                val ctx = appCtx ?: continue
                val myId = cachedLocalMeta(ctx).deviceId
                if (meta.deviceId == myId || fromIp in localIpv4s()) continue
                val now = System.currentTimeMillis()
                val prev = peersMap.put(meta.deviceId, meta)
                // 首次见到对方或对方离线后重现：立即单播回包到对方监听端口，绕开非对称组播丢包
                if (prev == null || now - prev.lastSeenMs > 8000L) {
                    val lastReply = lastUnicastReplyMs[fromIp] ?: 0L
                    if (now - lastReply > 6000L) {
                        lastUnicastReplyMs[fromIp] = now
                        val sender = udpBcSender
                        if (sender != null && !sender.isClosed) {
                            val replyPayload = metaToJson(cachedLocalMeta(ctx)).toString().toByteArray(Charsets.UTF_8)
                            runCatching { sender.send(DatagramPacket(replyPayload, replyPayload.size, InetAddress.getByName(fromIp), PackageHandoffLogic.UDP_PORT)) }
                        }
                    }
                }
            } catch (_: java.net.SocketTimeoutException) {
                // 正常超时检查 running 标志
            } catch (_: InterruptedException) {
                break
            } catch (_: Exception) {
                if (!running.get()) break
            }
        }
    }

    /** 立即重发公告并触发后台局域网 TCP 扫描（界面「重新搜索设备」按钮调用，不卡 UI 线程）。 */
    fun refreshDiscoveryNow() {
        Thread {
            runCatching { sendAnnounceOnce() }
            runCatching { scanLanNowInternal() }
        }.apply { isDaemon = true; name = "zx-pkg-manual-refresh" }.start()
    }

    fun scanLanNow() {
        if (!running.get() || !scanInProgress.compareAndSet(false, true)) return
        Thread({
            try { scanLanNowInternal() } finally { scanInProgress.set(false) }
        }, "zx-pkg-lan-scan").apply { isDaemon = true }.start()
    }

    private fun scanLanNowInternal() {
        if (!running.get() || !scanInProgress.compareAndSet(false, true)) return
        val ownBound = httpServer?.localPort ?: 0
        try {
            val hosts = PackageHandoffLogic.lanScanHosts(localIpv4s())
            val ports = listOf(PackageHandoffLogic.HTTP_PORT_BASE, ownBound).filter { it > 0 }.distinct()
            if (hosts.isEmpty() || ports.isEmpty()) return
            val pool = Executors.newFixedThreadPool(48) { r -> Thread(r, "zx-pkg-tcp-probe").apply { isDaemon = true } }
            try {
                for (h in hosts) {
                    for (pt in ports) {
                        pool.execute { fetchMetaWithTimeout(h, pt, 650, 1000) }
                    }
                }
                pool.shutdown()
                runCatching { pool.awaitTermination(9, TimeUnit.SECONDS) }
            } finally {
                pool.shutdownNow()
            }
        } finally {
            scanInProgress.set(false)
        }
    }

    private fun fetchMetaWithTimeout(host: String, port: Int, connectMs: Int, readMs: Int): HandoffMeta? {
        if (!PackageHandoffLogic.isPrivateOrLanIp(host)) return null
        if (host in localIpv4s()) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("http://$host:$port${PackageHandoffLogic.API_PREFIX}/meta").openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                connectTimeout = connectMs; readTimeout = readMs; requestMethod = "GET"; useCaches = false
            }
            if (conn.responseCode != 200) return null
            val txt = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val meta = jsonToMeta(JSONObject(txt), host) ?: return null
            val ctx = appCtx
            if (ctx != null && meta.deviceId == cachedLocalMeta(ctx).deviceId) return null
            peersMap[meta.deviceId] = meta
            meta
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    // ------------------------------------------------------------------ HTTP 服务（裸字节解析 header，绝不预读 body）
    private class HttpHead(val method: String, val path: String, val query: Map<String, String>, val headers: Map<String, String>)

    private fun readHttpHead(input: InputStream): HttpHead? {
        val raw = java.io.ByteArrayOutputStream(1024)
        var state = 0
        while (raw.size() < 16 * 1024) {
            val b = input.read()
            if (b < 0) return null
            raw.write(b)
            state = when (state) {
                0 -> if (b == '\r'.code) 1 else 0
                1 -> if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                2 -> if (b == '\r'.code) 3 else 0
                3 -> if (b == '\n'.code) 4 else 0
                else -> 0
            }
            if (state == 4) break
        }
        val text = String(raw.toByteArray(), Charsets.UTF_8)
        val lines = text.split("\r\n")
        if (lines.isEmpty()) return null
        val req = lines[0].split(" ")
        if (req.size < 2) return null
        val fullPath = req[1]
        val pathOnly = fullPath.substringBefore('?')
        val query = LinkedHashMap<String, String>()
        if ('?' in fullPath) {
            for (seg in fullPath.substringAfter('?').split("&")) {
                val eq = seg.indexOf('=')
                if (eq > 0) {
                    val k = runCatching { java.net.URLDecoder.decode(seg.substring(0, eq), "UTF-8") }.getOrDefault(seg.substring(0, eq))
                    val v = runCatching { java.net.URLDecoder.decode(seg.substring(eq + 1), "UTF-8") }.getOrDefault(seg.substring(eq + 1))
                    query[k] = v
                }
            }
        }
        val headers = LinkedHashMap<String, String>()
        for (i in 1 until lines.size) {
            val l = lines[i]
            if (l.isBlank()) break
            val c = l.indexOf(':')
            if (c > 0) headers[l.substring(0, c).trim().lowercase()] = l.substring(c + 1).trim()
        }
        return HttpHead(req[0].uppercase(), pathOnly, query, headers)
    }

    private fun writeHttpResponse(out: OutputStream, code: Int, reason: String, contentType: String, body: ByteArray, extraHeaders: Map<String, String> = emptyMap()) {
        val head = StringBuilder()
            .append("HTTP/1.1 $code $reason\r\n")
            .append("Content-Type: $contentType\r\n")
            .append("Content-Length: ${body.size}\r\n")
            .append("Connection: close\r\n")
            .append("Access-Control-Allow-Origin: *\r\n")
        for ((k, v) in extraHeaders) head.append("$k: $v\r\n")
        head.append("\r\n")
        out.write(head.toString().toByteArray(Charsets.UTF_8))
        out.write(body)
        out.flush()
    }

    private fun httpAcceptLoop(server: ServerSocket) {
        while (running.get()) {
            try {
                val client = server.accept()
                // 每个连接用独立 daemon 线程处理，慢传输不阻塞新心跳/元数据请求
                Thread({ handleHttpClient(client) }, "zx-pkg-http-conn").apply { isDaemon = true; start() }
            } catch (_: Exception) {
                if (!running.get()) break
            }
        }
    }

    private fun handleHttpClient(client: Socket) {
        try {
            client.soTimeout = 30_000
            val remoteIp = (client.inetAddress as? Inet4Address)?.hostAddress ?: ""
            if (!PackageHandoffLogic.isPrivateOrLanIp(remoteIp)) {
                client.close(); return
            }
            val input = client.getInputStream()
            val output = client.getOutputStream()
            val head = readHttpHead(input) ?: run { client.close(); return }
            val ctx = appCtx ?: run { client.close(); return }
            when {
                head.method == "GET" && head.path == "${PackageHandoffLogic.API_PREFIX}/meta" -> {
                    val m = cachedLocalMeta(ctx)
                    val body = metaToJson(m.copy(httpPort = httpServer?.localPort ?: m.httpPort)).toString().toByteArray(Charsets.UTF_8)
                    writeHttpResponse(output, 200, "OK", "application/json; charset=utf-8", body)
                }
                head.method == "GET" && head.path == "${PackageHandoffLogic.API_PREFIX}/package.apk" -> {
                    val reqAbis = head.query["reqAbis"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
                    val m = cachedLocalMeta(ctx)
                    if (!PackageHandoffLogic.isAbiCompatible(m.apkAbis, reqAbis)) {
                        val err = JSONObject().put("ok", false).put("error", "abi_mismatch").put("apkAbis", m.apkAbis.joinToString(","))
                            .toString().toByteArray(Charsets.UTF_8)
                        writeHttpResponse(output, 409, "Conflict", "application/json; charset=utf-8", err)
                    } else {
                        val apk = File(ctx.applicationInfo.sourceDir)
                        val outHead = StringBuilder()
                            .append("HTTP/1.1 200 OK\r\n")
                            .append("Content-Type: application/vnd.android.package-archive\r\n")
                            .append("Content-Length: ${apk.length()}\r\n")
                            .append("X-Apk-Sha256: ${m.sha256}\r\n")
                            .append("X-Apk-VersionCode: ${m.versionCode}\r\n")
                            .append("Connection: close\r\n\r\n")
                        output.write(outHead.toString().toByteArray(Charsets.UTF_8))
                        var sent = 0L
                        apk.inputStream().use { fin ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = fin.read(buf)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                sent += n
                                val p = (sent.toFloat() / apk.length()).coerceIn(0f, 1f)
                                shareProgressValue = p
                                onShareProgress?.invoke(p)
                            }
                        }
                        output.flush()
                    }
                }
                head.method == "POST" && head.path == "${PackageHandoffLogic.API_PREFIX}/receive" -> {
                    val cl = head.headers["content-length"]?.toLongOrNull() ?: -1L
                    if (cl !in 1_048_576L..200L * 1024 * 1024) {
                        writeHttpResponse(output, 400, "Bad Request", "application/json", "{\"ok\":false,\"error\":\"bad_size\"}".toByteArray())
                    } else {
                        var partFileRef: File? = null
                        try {
                            val fromName = head.query["fromName"] ?: "附近高版本设备"
                            val expectedVc = head.headers["x-version-code"]?.toLongOrNull() ?: 0L
                            val expectedSha = head.headers["x-sha256"]?.lowercase() ?: ""
                            val expectedSize = cl
                            val destDir = File(ctx.cacheDir, "updates").apply { mkdirs() }
                            val part = File(destDir, "push_${System.currentTimeMillis()}.tmp.apk")
                            partFileRef = part
                            val target = File(destDir, "zhaoxi-v$expectedVc-handoff.apk")
                            val md = MessageDigest.getInstance("SHA-256")
                            var read = 0L
                            part.outputStream().use { fout ->
                                val buf = ByteArray(64 * 1024)
                                while (read < cl) {
                                    val n = input.read(buf, 0, minOf(buf.size.toLong(), cl - read).toInt())
                                    if (n < 0) break
                                    fout.write(buf, 0, n)
                                    md.update(buf, 0, n)
                                    read += n
                                }
                            }
                            val actualSha = md.digest().joinToString("") { b -> "%02x".format(b.toInt() and 0xff) }
                            val (pkg, vcFromApk, cert) = runCatching { inspectApkFile(ctx, part) }
                                .getOrElse { Triple("", 0L, "") }
                            val realVc = if (vcFromApk > 0L) vcFromApk else expectedVc
                            val err = PackageHandoffLogic.verifyEligibility(
                                actualSize = read, expectedSize = expectedSize,
                                actualSha = actualSha, expectedSha = expectedSha,
                                pkgName = pkg, expectedCert = cert, myCert = myCertSha256(ctx),
                                incomingVersionCode = realVc, myVersionCode = myVersionCode(ctx),
                                allowSameVersion = false
                            )
                            if (err != null) {
                                part.delete()
                                val body = JSONObject().put("ok", false).put("error", err).toString().toByteArray(Charsets.UTF_8)
                                writeHttpResponse(output, 422, "Unprocessable Entity", "application/json; charset=utf-8", body)
                            } else {
                                part.renameTo(target) || (part.copyTo(target, overwrite = true).let { part.delete(); true })
                                val meta = HandoffMeta("push_${System.currentTimeMillis()}", fromName, "v$realVc", realVc, target.length(), actualSha, cert, cachedLocalMeta(ctx).apkAbis, 0)
                                writeHttpResponse(output, 200, "OK", "application/json", "{\"ok\":true}".toByteArray())
                                incomingQueue.offer(target to meta)
                                onIncomingVerifiedApk?.invoke(target, meta)
                            }
                        } catch (e: Exception) {
                            runCatching { partFileRef?.delete() }
                            writeHttpResponse(output, 500, "Error", "application/json", "{\"ok\":false}".toByteArray())
                        }
                    }
                }
                else -> writeHttpResponse(output, 404, "Not Found", "application/json", "{\"ok\":false}".toByteArray())
            }
        } catch (_: Exception) {
        } finally {
            // 先 shutdownOutput 发送 TCP FIN 告知对端数据已全部写完，再关闭 socket，避免大文件发完即 close 触发 RST 导致客户端「unexpected end of stream」
            runCatching { client.shutdownOutput() }
            runCatching { client.close() }
        }
    }

    // ------------------------------------------------------------------ HTTP 客户端：拉取元数据、拉取包、主动推送包
    suspend fun fetchPeerMeta(host: String, port: Int): Result<HandoffMeta> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanHost = host.trim().removePrefix("http://").removePrefix("https://").trimEnd('/').substringBefore(':').trim()
            if (!PackageHandoffLogic.isPrivateOrLanIp(cleanHost)) throw IllegalStateException("仅支持连接局域网私网 IP 地址")
            val url = "http://$cleanHost:$port${PackageHandoffLogic.API_PREFIX}/meta"
            val conn = (URL(url).openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                connectTimeout = 6000; readTimeout = 8000; requestMethod = "GET"; useCaches = false
            }
            try {
                val code = conn.responseCode
                if (code != 200) throw IllegalStateException("对方未开启版本互传服务（HTTP $code）")
                val txt = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val meta = jsonToMeta(JSONObject(txt), cleanHost) ?: throw IllegalStateException("对方不是朝夕版本互传节点")
                val selfCtx = appCtx
                if (cleanHost in localIpv4s() || (selfCtx != null && meta.deviceId == cachedLocalMeta(selfCtx).deviceId)) {
                    throw IllegalStateException("这是本机自己的直连地址（已自动排除本机自连）")
                }
                peersMap[meta.deviceId] = meta
                meta
            } finally {
                conn.disconnect()
            }
        }
    }

    /** 手动输入 IP（可省略端口）：省略端口时自动依次尝试 48741–48750（对方端口被占顺延也能连上）。 */
    suspend fun fetchPeerMetaAuto(rawInput: String): Result<HandoffMeta> = withContext(Dispatchers.IO) {
        val clean = rawInput.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
        val parts = clean.split(":")
        val host = parts.firstOrNull().orEmpty()
        val explicitPort = parts.getOrNull(1)?.toIntOrNull()
        val ports = if (explicitPort != null) listOf(explicitPort) else PackageHandoffLogic.HTTP_PORT_BASE..PackageHandoffLogic.HTTP_PORT_MAX
        var lastErr: Throwable? = null
        for (pt in ports) {
            if (pt !in 1..65535) continue
            val r = fetchPeerMeta(host, pt)
            if (r.isSuccess) return@withContext r
            lastErr = r.exceptionOrNull()
        }
        Result.failure(IllegalStateException("对方未响应版本互传服务（已尝试端口 ${ports.first()}–${ports.last()}）：${lastErr?.message ?: "请确认对方已打开版本互传页面"}"))
    }

    /** 从局域网高版本设备拉取 APK（WiFi / 热点首选，带宽高速度快）。 */
    suspend fun pullFromPeerHttp(ctx: Context, peer: HandoffMeta, onProgress: (Int) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val abisParam = URLEncoder.encode(Build.SUPPORTED_ABIS.joinToString(","), "UTF-8")
            val url = "http://${peer.hostIp}:${peer.httpPort}${PackageHandoffLogic.API_PREFIX}/package.apk?reqAbis=$abisParam"
            val conn = (URL(url).openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 60_000; requestMethod = "GET"
            }
            try {
                val code = conn.responseCode
                if (code != 200) {
                    val msg = runCatching {
                        val e = conn.errorStream?.bufferedReader()?.use { it.readText() }
                        JSONObject(e ?: "{}").optString("error")
                    }.getOrNull()
                    if (msg == "abi_mismatch") throw IllegalStateException("对方安装包 CPU 架构（${PackageHandoffLogic.abiLabel(peer.apkAbis)}）与本机不兼容，请换同架构设备或走官方下载")
                    throw IllegalStateException("对方拒绝传输（HTTP $code）")
                }
                val localCertForPull = myCertSha256(ctx)
                if (!PackageHandoffLogic.isOfficialCertHex(localCertForPull)) throw IllegalStateException("本机安装的不是官方正式签名包，不能覆盖安装互传包")
                val part = receiveStreamToApk(ctx, conn.inputStream, conn.contentLengthLong, peer.sha256, localCertForPull, peer.versionCode, onProgress)
                part
            } finally {
                conn.disconnect()
            }
        }
    }

    /** 主动把本机高版本安装包推送给低版本设备（对方需保持版本互传页打开并点确认安装）。 */
    suspend fun pushToPeerHttp(ctx: Context, peer: HandoffMeta, onProgress: (Int) -> Unit): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (myVersionCode(ctx) <= peer.versionCode) {
                throw IllegalStateException("你的版本（${myVersionName(ctx)}）不高于对方（v${peer.versionName}），无需向对方推送")
            }
            val source = File(ctx.applicationInfo.sourceDir)
            val myMeta = cachedLocalMeta(ctx)
            val url = "http://${peer.hostIp}:${peer.httpPort}${PackageHandoffLogic.API_PREFIX}/receive?fromName=${URLEncoder.encode(myMeta.deviceName, "UTF-8")}"
            val conn = (URL(url).openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 120_000; requestMethod = "POST"; doOutput = true
                setFixedLengthStreamingMode(source.length())
                setRequestProperty("Content-Type", "application/vnd.android.package-archive")
                setRequestProperty("X-Version-Code", myMeta.versionCode.toString())
                setRequestProperty("X-Sha256", myMeta.sha256)
            }
            try {
                var written = 0L
                source.inputStream().use { fin ->
                    conn.outputStream.use { fout ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = fin.read(buf)
                            if (n < 0) break
                            fout.write(buf, 0, n)
                            written += n
                            val pct = (written * 100 / source.length()).toInt()
                            withContext(Dispatchers.Main) { onProgress(pct) }
                        }
                        fout.flush()
                    }
                }
                val code = conn.responseCode
                val txt = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                val ok = code == 200 && runCatching { JSONObject(txt).optBoolean("ok", false) }.getOrDefault(false)
                if (!ok) {
                    val err = runCatching { JSONObject(txt).optString("error") }.getOrNull().orEmpty()
                    throw IllegalStateException(if (err.isNotBlank()) "对方拒绝了安装包：$err" else "推送未成功（HTTP $code）")
                }
                "已推送给对方（${peer.deviceName}），等待对方在屏幕上确认安装"
            } finally {
                conn.disconnect()
            }
        }
    }

    /** 通用流式落盘 + SHA-256 + 包名/证书/版本四重校验（HTTP 拉取与蓝牙拉取共用同一安全门禁）。 */
    private fun receiveStreamToApk(
        ctx: Context, input: InputStream, totalBytes: Long, expectedSha: String,
        expectedCert: String, expectedVc: Long, onProgress: (Int) -> Unit
    ): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val part = File(dir, "pull_${System.currentTimeMillis()}.tmp.apk")
        val target = File(dir, "zhaoxi-v$expectedVc-handoff.apk")
        val md = MessageDigest.getInstance("SHA-256")
        var read = 0L
        var lastPct = -1
        // 整个流式落盘与校验全部放在同一 try 内：任何中途断流/超时/异常都必定清理 .part 半成品，绝不残留几十 MB 垃圾文件
        try {
            part.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                // 按 Content-Length 精确读满目标字节即结束，避免多发一次 read 去撞对端关流
                while (totalBytes <= 0L || read < totalBytes) {
                    val want = if (totalBytes > 0L) minOf(buf.size.toLong(), totalBytes - read).toInt() else buf.size
                    val n = try {
                        input.read(buf, 0, want)
                    } catch (ex: java.net.ProtocolException) {
                        throw IllegalStateException("安装包传输提前结束（已收到 $read/$totalBytes 字节），临时文件已自动清理，请确认对方互传页未关闭后重试")
                    }
                    if (n < 0) break
                    out.write(buf, 0, n)
                    md.update(buf, 0, n)
                    read += n
                    if (totalBytes > 0) {
                        val pct = (read * 100 / totalBytes).toInt().coerceIn(0, 100)
                        if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                    }
                }
                out.flush()
            }
            if (totalBytes > 0L && read != totalBytes) {
                throw IllegalStateException("安装包未传完整（收到 $read/$totalBytes 字节），临时文件已清理，请重试")
            }
            val actualSha = md.digest().joinToString("") { b -> "%02x".format(b.toInt() and 0xff) }
            if (read < 100 * 1024) throw IllegalStateException("接收到的文件不完整，已丢弃")
            val (pkg, vcFromApk, certFromApk) = runCatching { inspectApkFile(ctx, part) }
                .getOrElse { throw IllegalStateException("收到的文件不是合法 APK 安装包，已丢弃") }
            val realVc = if (vcFromApk > 0L) vcFromApk else expectedVc
            val err = PackageHandoffLogic.verifyEligibility(
                actualSize = read, expectedSize = totalBytes,
                actualSha = actualSha, expectedSha = expectedSha,
                pkgName = pkg, expectedCert = certFromApk, myCert = expectedCert,
                incomingVersionCode = realVc, myVersionCode = myVersionCode(ctx), allowSameVersion = false
            )
            if (err != null) throw IllegalStateException(err)
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) { part.copyTo(target, overwrite = true); part.delete() }
            onProgress(100)
            return target
        } catch (e: Exception) {
            if (part.exists()) part.delete()
            throw e
        }
    }

    // ------------------------------------------------------------------ 蓝牙 RFCOMM 通道（监听 + 预查版本 + 附近发现）
    fun bluetoothAdapterOrNull(): BluetoothAdapter? = runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull()

    fun canUseBluetoothConnect(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun hasBtScanPermission(ctx: Context): Boolean = when {
        Build.VERSION.SDK_INT >= 31 -> ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        Build.VERSION.SDK_INT >= 23 -> ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        else -> true
    }

    fun requiredBluetoothPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 31 -> arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE
        )
        Build.VERSION.SDK_INT >= 23 -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        else -> emptyArray()
    }

    fun isBluetoothEnabled(ctx: Context): Boolean = runCatching {
        canUseBluetoothConnect(ctx) && (bluetoothAdapterOrNull()?.isEnabled == true)
    }.getOrDefault(false)

    fun bluetoothAvailabilityHint(ctx: Context): String {
        val ad = bluetoothAdapterOrNull() ?: return "本机硬件不支持蓝牙"
        if (!canUseBluetoothConnect(ctx)) return "未授予「附近的设备」蓝牙权限"
        if (Build.VERSION.SDK_INT <= 30 && !hasBtScanPermission(ctx)) return "未授予定位权限（Android 11 及以下扫描附近蓝牙需要）"
        return if (runCatching { ad.isEnabled }.getOrDefault(false)) "蓝牙已开启" else "蓝牙当前关闭"
    }

    @SuppressLint("MissingPermission")
    fun pairedBluetoothDevices(ctx: Context): List<BluetoothDevice> {
        if (!canUseBluetoothConnect(ctx)) return emptyList()
        val ad = bluetoothAdapterOrNull() ?: return emptyList()
        if (!runCatching { ad.isEnabled }.getOrDefault(false)) return emptyList()
        return runCatching {
            ad.bondedDevices?.toList().orEmpty().sortedBy { runCatching { it.name }.getOrNull() ?: it.address }
        }.getOrDefault(emptyList())
    }

    private fun deviceMajorClass(d: BluetoothDevice): Int =
        runCatching { d.bluetoothClass?.majorDeviceClass ?: 0 }.getOrDefault(0)

    private fun deviceDisplayName(ctx: Context, d: BluetoothDevice): String =
        (if (canUseBluetoothConnect(ctx)) runCatching { d.name }.getOrNull() else null).orEmpty().ifBlank { d.address.takeLast(6) }

    /** 蓝牙拉取候选：已配对的手机/电脑类设备 + 附近扫描到的手机/电脑类设备 + 已确认响应朝夕协议的设备。 */
    @SuppressLint("MissingPermission")
    fun bluetoothCandidateDevices(ctx: Context): List<BluetoothDevice> {
        val out = LinkedHashMap<String, BluetoothDevice>()
        for (d in pairedBluetoothDevices(ctx)) {
            val maj = deviceMajorClass(d)
            val nm = deviceDisplayName(ctx, d)
            if (PackageHandoffLogic.isLikelyHandoffPhone(maj, nm, bonded = true)) out[d.address] = d
        }
        for (d in btNearbyMap.values) {
            val maj = deviceMajorClass(d)
            val nm = deviceDisplayName(ctx, d)
            val bonded = runCatching { d.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
            if (PackageHandoffLogic.isLikelyHandoffPhone(maj, nm, bonded = bonded) || btMetaMap.containsKey(d.address)) out[d.address] = d
        }
        // 已验证会讲朝夕协议的设备即使类别未知也展示
        for ((addr, _) in btMetaMap) {
            if (!out.containsKey(addr)) {
                runCatching { bluetoothAdapterOrNull()?.getRemoteDevice(addr) }.getOrNull()?.let { out[addr] = it }
            }
        }
        return out.values.sortedWith(compareByDescending<BluetoothDevice> { btMetaMap.containsKey(it.address) }.thenBy { deviceDisplayName(ctx, it) })
    }

    fun isBluetoothServerRunning(): Boolean = btServerRunning

    /** 高版本设备开启蓝牙监听，等待低版本设备主动连接拉取安装包（瞬时握手失败不再永久退出监听）。 */
    @SuppressLint("MissingPermission")
    fun startBluetoothServer(ctx: Context): Boolean {
        appCtx = ctx.applicationContext
        if (!canUseBluetoothConnect(ctx)) {
            reportBt("请先授予「附近的设备 / 蓝牙连接」权限")
            return false
        }
        val ad = bluetoothAdapterOrNull()
        if (ad == null) {
            reportBt("本机不支持蓝牙，无法开启蓝牙监听")
            return false
        }
        if (!runCatching { ad.isEnabled }.getOrDefault(false)) {
            reportBt("手机蓝牙尚未开启，请先开启蓝牙")
            return false
        }
        stopBluetoothServer()
        return try {
            val server = ad.listenUsingRfcommWithServiceRecord(BT_SERVICE_NAME, BT_UUID)
            synchronized(lock) { btServerSocket = server; btServerRunning = true }
            reportBt("蓝牙共享监听运行中：已可被附近朝夕设备查询版本与拉取安装包")
            btAcceptThread = Thread({
                while (btServerSocket === server && btServerRunning) {
                    try {
                        val sock = server.accept()
                        if (sock != null) {
                            Thread({ serveBtClient(ctx.applicationContext, sock) }, "zx-bt-pkg-conn").apply { isDaemon = true; start() }
                        }
                    } catch (_: Exception) {
                        if (btServerSocket !== server || !btServerRunning) break
                        // 单次握手失败/权限瞬断不退出整个监听循环，稍后继续 accept
                        runCatching { Thread.sleep(200L) }
                    }
                }
            }, "zx-bt-pkg-accept").apply { isDaemon = true; start() }
            true
        } catch (e: Exception) {
            synchronized(lock) { btServerSocket = null; btServerRunning = false }
            reportBt("蓝牙监听启动失败：${e.message ?: "请检查蓝牙权限与开关"}")
            false
        }
    }

    fun stopBluetoothServer() {
        val old = synchronized(lock) {
            val s = btServerSocket
            btServerSocket = null
            btServerRunning = false
            s
        }
        runCatching { old?.close() }
        btAcceptThread?.interrupt()
        btAcceptThread = null
        if (btStatusMessage.startsWith("蓝牙共享监听运行中") || btStatusMessage.startsWith("蓝牙安装包共享已就绪")) {
            reportBt("蓝牙共享监听已关闭")
        }
    }

    private fun serveBtClient(ctx: Context, socket: BluetoothSocket) {
        try {
            val input = java.io.BufferedInputStream(socket.inputStream)
            val output = java.io.BufferedOutputStream(socket.outputStream, 32 * 1024)
            val firstLine = readLineLimited(input, 128) ?: run { runCatching { socket.close() }; return }
            val cmd = firstLine.trim()
            if (cmd != PackageHandoffLogic.BT_CMD_INFO && cmd != PackageHandoffLogic.BT_CMD_GET) {
                runCatching { socket.close() }
                return
            }
            val m = cachedLocalMeta(ctx)
            output.write((PackageHandoffLogic.encodeKv(PackageHandoffLogic.btHeaderFields(m)) + "\n").toByteArray(Charsets.UTF_8))
            output.flush()
            if (cmd == PackageHandoffLogic.BT_CMD_INFO) {
                output.close()
                runCatching { socket.close() }
                return
            }
            val apk = File(ctx.applicationInfo.sourceDir)
            var sent = 0L
            apk.inputStream().use { fin ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = fin.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    sent += n
                    if (sent % (256 * 1024L) < 32 * 1024L) {
                        output.flush()
                        val p = (sent.toFloat() / apk.length()).coerceIn(0f, 1f)
                        shareProgressValue = p
                        onShareProgress?.invoke(p)
                    }
                }
                output.flush()
            }
            shareProgressValue = 1f
            reportBt("蓝牙安装包已发送完成（100%），监听继续保持")
        } catch (e: Exception) {
            if (btServerSocket != null) reportBt("蓝牙发送中断：${(e.message ?: "连接已断开").take(30)}，监听继续保持")
        } finally {
            runCatching { socket.close() }
        }
    }

    // ---------------- 附近蓝牙发现与版本预查（先查信息再决定要不要传 30MB） ----------------
    @Volatile private var btDiscovering = false

    fun isBluetoothDiscovering(): Boolean = btDiscovering

    @SuppressLint("MissingPermission")
    fun startBluetoothDiscovery(ctx: Context): Boolean {
        val app = ctx.applicationContext
        appCtx = app
        if (!canUseBluetoothConnect(app) || !hasBtScanPermission(app)) {
            reportBt("缺少蓝牙扫描权限（附近设备权限），无法搜索附近蓝牙手机")
            return false
        }
        val ad = bluetoothAdapterOrNull() ?: run { reportBt("本机不支持蓝牙"); return false }
        if (!isBluetoothEnabled(app)) { reportBt("蓝牙未开启，开启后才能扫描附近设备"); return false }
        stopBluetoothDiscovery()
        return runCatching {
            val recv = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    when (intent?.action) {
                        BluetoothDevice.ACTION_FOUND -> {
                            val dev: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33) {
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                            } else {
                                @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                            }
                            dev?.let { d ->
                                val nm = deviceDisplayName(app, d)
                                val bonded = runCatching { d.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
                                if (PackageHandoffLogic.isLikelyHandoffPhone(deviceMajorClass(d), nm, bonded)) {
                                    btNearbyMap[d.address] = d
                                    requestBtMetaProbe(app, d)
                                }
                            }
                        }
                        BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                            btDiscovering = false
                            if (btServerSocket != null) reportBt("附近设备扫描结束，蓝牙共享监听仍在运行")
                        }
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            runCatching { ContextCompat.registerReceiver(app, recv, filter, ContextCompat.RECEIVER_EXPORTED) }
                .getOrElse { app.registerReceiver(recv, filter) }
            btDiscoveryReceiver = recv
            val started = ad.startDiscovery()
            btDiscovering = started
            if (started) {
                if (btServerSocket == null) reportBt("正在搜索附近蓝牙设备（约 10 秒），搜到朝夕手机会自动查询版本…")
                Thread({
                    Thread.sleep(10_500L)
                    if (btDiscoveryReceiver === recv) stopBluetoothDiscovery()
                }, "zx-bt-disc-stop").apply { isDaemon = true }.start()
            }
            started
        }.getOrElse {
            btDiscovering = false
            reportBt("无法启动附近蓝牙扫描：${it.message ?: "请确认已允许附近设备权限"}")
            false
        }
    }

    fun stopBluetoothDiscovery() {
        btDiscovering = false
        runCatching { bluetoothAdapterOrNull()?.cancelDiscovery() }
        val r = btDiscoveryReceiver
        btDiscoveryReceiver = null
        val ctx = appCtx
        if (r != null && ctx != null) runCatching { ctx.unregisterReceiver(r) }
    }

    fun btMetaSnapshot(): Map<String, HandoffMeta> = btMetaMap.toMap()

    fun btProbeStateSnapshot(): Map<String, String> = btProbeStateMap.toMap()

    /** 把候选手机批量排入串行版本预查队列（同时只连一个，避免并发 RFCOMM 互相抢信道）。 */
    @SuppressLint("MissingPermission")
    fun probeCandidateBluetoothMetas(ctx: Context) {
        for (d in bluetoothCandidateDevices(ctx)) requestBtMetaProbe(ctx.applicationContext, d)
    }

    @SuppressLint("MissingPermission")
    fun requestBtMetaProbe(ctx: Context, device: BluetoothDevice) {
        val app = ctx.applicationContext
        appCtx = app
        if (!canUseBluetoothConnect(app) || !isBluetoothEnabled(app)) return
        val addr = device.address ?: return
        if (!queuedBtProbeAddr.add(addr)) return
        btProbeStateMap[addr] = "正在查询版本信息…"
        try {
            btProbeQueue.execute {
                try {
                    val meta = runCatching { queryBluetoothMetaSync(app, device, 7000L) }.getOrNull()
                    if (meta != null) {
                        btMetaMap[addr] = meta
                        btProbeStateMap[addr] = "ok"
                    } else {
                        btProbeStateMap[addr] = "未响应版本预查（对方未开监听或正忙）"
                    }
                } finally {
                    queuedBtProbeAddr.remove(addr)
                }
            }
        } catch (_: Exception) {
            queuedBtProbeAddr.remove(addr)
        }
    }

    private fun <T> runBtIoWithTimeout(timeoutMs: Long, timeoutMsg: String, block: (ref: AtomicReference<BluetoothSocket>) -> T): T {
        val ref = AtomicReference<BluetoothSocket>()
        val fut = btIoExecutor.submit(java.util.concurrent.Callable<T> { block(ref) })
        try {
            return fut.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            runCatching { ref.get()?.close() }
            runCatching { fut.cancel(true) }
            val cause = (e as? java.util.concurrent.ExecutionException)?.cause
            if (cause is Exception && cause !is java.util.concurrent.TimeoutException) throw cause
            throw IllegalStateException(timeoutMsg)
        }
    }

    private fun connectRfcomm(device: BluetoothDevice): BluetoothSocket {
        val s = device.createRfcommSocketToServiceRecord(BT_UUID)
        s.connect()
        return s
    }

    /** 连一次 socket 发 ZXPKG_INFO 只取元数据后立刻断开；对方是旧版不认识该命令会直接断开并返回 null。 */
    @SuppressLint("MissingPermission")
    private fun queryBluetoothMetaSync(ctx: Context, device: BluetoothDevice, timeoutMs: Long): HandoffMeta? {
        if (!canUseBluetoothConnect(ctx)) throw IllegalStateException("未授予蓝牙连接权限")
        val ad = bluetoothAdapterOrNull() ?: throw IllegalStateException("本机不支持蓝牙")
        if (!ad.isEnabled) throw IllegalStateException("本机蓝牙未开启")
        runCatching { ad.cancelDiscovery() }
        btDiscovering = false
        return runBtIoWithTimeout(timeoutMs, "查询对方版本信息超时（对方未开启蓝牙共享监听）") { ref ->
            val sock = connectRfcomm(device)
            ref.set(sock)
            try {
                val input = java.io.BufferedInputStream(sock.inputStream)
                val output = java.io.BufferedOutputStream(sock.outputStream)
                output.write((PackageHandoffLogic.BT_CMD_INFO + "\n").toByteArray(Charsets.UTF_8))
                output.flush()
                val headerLine = readLineLimited(input, 4096)
                if (headerLine.isNullOrBlank()) null else PackageHandoffLogic.parseBtHeader(headerLine, "bt_${device.address}")
            } finally {
                runCatching { sock.close() }
            }
        }
    }

    private fun readLineLimited(input: InputStream, maxLen: Int): String? {
        val buf = java.io.ByteArrayOutputStream(128)
        while (buf.size() < maxLen) {
            val b = input.read()
            if (b < 0) return if (buf.size() == 0) null else buf.toString(Charsets.UTF_8.name()).trimEnd('\r')
            if (b == '\n'.code) return buf.toString(Charsets.UTF_8.name()).trimEnd('\r')
            buf.write(b)
        }
        return null
    }

    /**
     * 蓝牙拉取安装包：
     * 1) 先开一次连接发 ZXPKG_INFO 预查版本、签名指纹、ABI 与 SHA（旧版服务端不认识会直接断开，自动走兼容路径）；
     * 2) 预查成功则在传输 30MB 前校验「版本确实更高、签名与本机一致、ABI 兼容」，不合格立即失败不白传；
     * 3) 新开一次连接发 ZXPKG_GET 拉流（兼容 v2.24–v2.29.0 全部旧版服务端），落盘后再做四重安全校验。
     */
    @SuppressLint("MissingPermission")
    suspend fun pullFromPeerBluetooth(ctx: Context, device: BluetoothDevice, onProgress: (Int) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            var activeSock: BluetoothSocket? = null
            try {
                Result.success(kotlinx.coroutines.withTimeout(480_000L) {
                    val app = ctx.applicationContext
                    if (!canUseBluetoothConnect(app)) throw IllegalStateException("未授予蓝牙权限，请先允许「附近的设备」权限")
                    val ad = bluetoothAdapterOrNull() ?: throw IllegalStateException("本机不支持蓝牙")
                    if (!ad.isEnabled) throw IllegalStateException("蓝牙尚未开启，请先开启蓝牙")
                    runCatching { ad.cancelDiscovery() }
                    btDiscovering = false

                    onProgress(0)
                    reportBt("正在读取对方安装包版本与安全信息…")
                    val preMeta: HandoffMeta? = try {
                        queryBluetoothMetaSync(app, device, 8000L)
                    } catch (e: Exception) {
                        // 抛异常代表 socket 连接/读取失败（非旧版服务端的正常 EOF 关闭），直接给出可操作的明确原因，不再盲目二次连接
                        throw IllegalStateException("无法连接对方蓝牙安装包服务：请确认对方已打开「版本互传」页并点「开启蓝牙共享监听」，两台已靠近（${(e.message ?: "连接失败").take(40)}）")
                    }
                    if (preMeta != null) {
                        btMetaMap[device.address] = preMeta
                        val preErr = PackageHandoffLogic.precheckBtPeer(
                            preMeta.versionCode, preMeta.versionName,
                            myVersionCode(app), myVersionName(app),
                            preMeta.apkAbis, Build.SUPPORTED_ABIS.toList()
                        )
                        if (preErr != null) throw IllegalStateException(preErr)
                        val localCertNow = myCertSha256(app)
                        PackageHandoffLogic.certCheckError(preMeta.certSha256, localCertNow, requireOfficialLocal = true)?.let { throw IllegalStateException(it) }
                        onBtStateText?.invoke("已确认对方 v${preMeta.versionName} 为高版本且签名匹配，开始蓝牙拉取…")
                    }

                    val sock = runBtIoWithTimeout(14_000L, "蓝牙连接超时：请确认对方蓝牙共享监听已开启且两台已靠近") { ref ->
                        val s = connectRfcomm(device)
                        ref.set(s)
                        s.outputStream.write((PackageHandoffLogic.BT_CMD_GET + "\n").toByteArray(Charsets.UTF_8))
                        s.outputStream.flush()
                        s
                    }
                    activeSock = sock
                    coroutineContext[kotlinx.coroutines.Job]?.invokeOnCompletion { runCatching { sock.close() } }

                    val input = java.io.BufferedInputStream(sock.inputStream, 32 * 1024)
                    val headerLine = runBtIoWithTimeout(15_000L, "对方未返回安装包信息，连接已断开") { _ ->
                        readLineLimited(input, 4096)
                    } ?: throw IllegalStateException("对方未返回安装包信息，连接已断开")
                    val fields = PackageHandoffLogic.decodeKv(headerLine)
                    val size = fields["size"]?.toLongOrNull() ?: 0L
                    val vc = fields["vc"]?.toLongOrNull() ?: 0L
                    val sha = fields["sha"].orEmpty().lowercase()
                    val cert = fields["cert"].orEmpty().lowercase()
                    val vn = fields["vn"].orEmpty().removePrefix("v").ifBlank { preMeta?.versionName.orEmpty() }
                    val name = fields["name"].orEmpty().ifBlank { deviceDisplayName(app, device) }
                    if (size < 100 * 1024 || vc <= 0L) throw IllegalStateException("对方返回的安装包信息异常，已终止接收")
                    if (preMeta != null && (preMeta.versionCode != vc || !preMeta.sha256.equals(sha, ignoreCase = true))) {
                        throw IllegalStateException("对方在传输过程中变更了安装包，已终止接收")
                    }
                    val bounded = object : InputStream() {
                        var remaining = size
                        override fun read(): Int {
                            if (remaining <= 0L) return -1
                            val r = input.read()
                            if (r >= 0) remaining--
                            return r
                        }
                        override fun read(b: ByteArray, off: Int, len: Int): Int {
                            if (remaining <= 0L) return -1
                            val want = minOf(len.toLong(), remaining).toInt()
                            val n = input.read(b, off, want)
                            if (n > 0) remaining -= n
                            return n
                        }
                    }
                    val localCertBt = myCertSha256(app)
                    if (!PackageHandoffLogic.isOfficialCertHex(localCertBt)) throw IllegalStateException("本机不是官方正式签名包，已取消蓝牙拉取")
                    val certPreErr = PackageHandoffLogic.certCheckError(cert, localCertBt, requireOfficialLocal = false)
                    if (certPreErr != null) throw IllegalStateException(certPreErr)
                    val file = receiveStreamToApk(app, bounded, size, sha, localCertBt, vc, onProgress)
                    reportBt("已从 $name（v$vn）蓝牙接收安装包完成并通过校验")
                    file
                })
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                Result.failure(IllegalStateException("蓝牙接收超时（已自动中断），请保持对方页面与蓝牙监听开启并重试"))
            } catch (e: Exception) {
                reportBt("蓝牙拉取未完成：${(e.message ?: "连接中断").take(48)}")
                Result.failure(e)
            } finally {
                runCatching { activeSock?.close() }
            }
        }
}
