package com.zhaoxi.app.update

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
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
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 安装包跨设备互传执行引擎（WiFi / 热点 HTTP + 蓝牙 RFCOMM 双通道）。
 * 云资源保护铁律：本引擎【绝不访问任何云端数据库或云存储】，安装包只在两台本地设备之间点对点直传，
 * 发现心跳为局域网 UDP 小报文（每 2.5 秒几十/一百字节），离开页面立即释放全部 socket、线程与组播锁。
 */
object PackageHandoffEngine {
    private val running = AtomicBoolean(false)
    private val lock = Any()

    private var httpServer: ServerSocket? = null
    private var udpGroupSocket: MulticastSocket? = null
    private var udpBcSender: DatagramSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var workerThread: Thread? = null

    private var btServerSocket: BluetoothServerSocket? = null
    private var btAcceptThread: Thread? = null

    @Volatile private var appCtx: Context? = null
    private val peersMap = ConcurrentHashMap<String, HandoffMeta>()
    private var cachedMeta: HandoffMeta? = null
    private var cachedMetaKey: String = ""

    /** UI 回调（全部在主线程外触发，UI 层自行 post 或读状态快照）。 */
    @Volatile var onIncomingVerifiedApk: ((File, HandoffMeta) -> Unit)? = null
    @Volatile var onShareProgress: ((Float) -> Unit)? = null
    @Volatile var onBtStateText: ((String) -> Unit)? = null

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

    /** 本机已安装包签名证书 SHA-256（API 26–27 走 GET_SIGNATURES，28+ 走 signingInfo）。 */
    fun myCertSha256(ctx: Context): String = runCatching {
        val pm = ctx.packageManager
        val sigs: Array<Signature>? = if (Build.VERSION.SDK_INT >= 28) {
            val pi = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val si = pi.signingInfo
            when {
                si == null -> null
                si.hasMultipleSigners() -> si.apkContentsSigners
                else -> si.signingCertificateHistory ?: si.apkContentsSigners
            }
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        sigs?.firstOrNull()?.let { sha256OfBytes(it.toByteArray()) } ?: ""
    }.getOrDefault("")

    /** 读取任意 APK 文件的包名、versionCode 与签名证书 SHA-256。 */
    fun inspectApkFile(ctx: Context, apk: File): Triple<String, Long, String> {
        val pm = ctx.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val pi: PackageInfo = pm.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: throw IllegalStateException("文件不是可识别的安卓安装包（APK 解析失败）")
        val pkg = pi.packageName ?: ""
        val vc = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
        val sigs: Array<Signature>? = if (Build.VERSION.SDK_INT >= 28) {
            val si = pi.signingInfo
            if (si == null) null else if (si.hasMultipleSigners()) si.apkContentsSigners else (si.signingCertificateHistory ?: si.apkContentsSigners)
        } else {
            @Suppress("DEPRECATION") pi.signatures
        }
        val cert = sigs?.firstOrNull()?.let { sha256OfBytes(it.toByteArray()) } ?: ""
        return Triple(pkg, vc, cert)
    }

    private fun cachedLocalMeta(ctx: Context): HandoffMeta {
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

    private fun prefsDeviceId(ctx: Context): String {
        val sp = ctx.getSharedPreferences("zhaoxi_pkg_handoff", Context.MODE_PRIVATE)
        val cur = sp.getString("device_id", null)
        if (!cur.isNullOrBlank()) return cur
        val fresh = java.util.UUID.randomUUID().toString().take(12)
        sp.edit().putString("device_id", fresh).apply()
        return fresh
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

    // ------------------------------------------------------------------ 生命周期：仅前台页面开启，离开即停
    fun start(ctx: Context): Int {
        synchronized(lock) {
            appCtx = ctx.applicationContext
            if (running.get() && (httpServer?.isClosed == false)) return httpServer!!.localPort
            peersMap.clear()
            cachedMeta = null
            running.set(true)

            // 1) HTTP 服务（端口顺延，只服务私网请求）
            var bound: ServerSocket? = null
            for (port in PackageHandoffLogic.HTTP_PORT_BASE..PackageHandoffLogic.HTTP_PORT_MAX) {
                try {
                    val ss = ServerSocket(port)
                    ss.reuseAddress = true
                    bound = ss; break
                } catch (_: Exception) {}
            }
            if (bound == null) {
                running.set(false)
                throw IllegalStateException("版本互传端口 ${PackageHandoffLogic.HTTP_PORT_BASE}–${PackageHandoffLogic.HTTP_PORT_MAX} 均被占用")
            }
            httpServer = bound
            cachedMeta = null

            // 2) 组播锁（接收组播需要）
            runCatching {
                val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                multicastLock = wm?.createMulticastLock("zx-pkg-handoff-lock")?.apply {
                    setReferenceCounted(true); acquire()
                }
            }

            // 3) UDP 接收 socket（组播 + 广播同端口）
            val udpRx = MulticastSocket(null)
            udpRx.reuseAddress = true
            udpRx.bind(InetSocketAddress(PackageHandoffLogic.UDP_PORT))
            udpRx.soTimeout = 1200
            runCatching { udpRx.joinGroup(InetAddress.getByName(PackageHandoffLogic.UDP_GROUP)) }
            udpGroupSocket = udpRx
            udpBcSender = DatagramSocket().apply { broadcast = true }

            workerThread = Thread({
                val rxThread = Thread({ udpReceiveLoop(udpRx) }, "zx-pkg-udp-rx").apply { isDaemon = true; start() }
                val httpThread = Thread({ httpAcceptLoop(bound) }, "zx-pkg-http").apply { isDaemon = true; start() }
                val txThread = Thread({ udpAnnounceLoop() }, "zx-pkg-udp-tx").apply { isDaemon = true; start() }
                try {
                    // 主工作线程兼作看门狗：定期清理离线设备（>14 秒未心跳）
                    while (running.get()) {
                        Thread.sleep(3000L)
                        val now = System.currentTimeMillis()
                        peersMap.entries.removeIf { now - it.value.lastSeenMs > 14_000L }
                    }
                } catch (_: InterruptedException) {
                } finally {
                    runCatching { rxThread.interrupt() }
                    runCatching { txThread.interrupt() }
                    runCatching { httpThread.interrupt() }
                }
            }, "zx-pkg-core").apply { isDaemon = true; start() }
            return bound.localPort
        }
    }

    fun stop() {
        synchronized(lock) {
            running.set(false)
            runCatching { httpServer?.close() }
            httpServer = null
            runCatching { udpGroupSocket?.leaveGroup(InetAddress.getByName(PackageHandoffLogic.UDP_GROUP)) }
            runCatching { udpGroupSocket?.close() }
            udpGroupSocket = null
            runCatching { udpBcSender?.close() }
            udpBcSender = null
            runCatching { multicastLock?.release() }
            multicastLock = null
            workerThread?.interrupt(); workerThread = null
            peersMap.clear()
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

    // ------------------------------------------------------------------ UDP 发现收发循环
    private fun udpAnnounceLoop() {
        val groupAddr = InetAddress.getByName(PackageHandoffLogic.UDP_GROUP)
        val broadcastAddr = InetAddress.getByName("255.255.255.255")
        while (running.get()) {
            try {
                val ctx = appCtx ?: break
                val m = cachedLocalMeta(ctx)
                val payload = metaToJson(m).toString().toByteArray(Charsets.UTF_8)
                val sender = udpBcSender
                if (sender != null && !sender.isClosed) {
                    runCatching { sender.send(DatagramPacket(payload, payload.size, groupAddr, PackageHandoffLogic.UDP_PORT)) }
                    runCatching { sender.send(DatagramPacket(payload, payload.size, broadcastAddr, PackageHandoffLogic.UDP_PORT)) }
                }
                // 排除自己回环收到的报文靠 deviceId 判断
                Thread.sleep(2500L)
            } catch (_: InterruptedException) {
                break
            } catch (_: Exception) {
                runCatching { Thread.sleep(2000L) }
            }
        }
    }

    private fun udpReceiveLoop(rx: MulticastSocket) {
        val buf = ByteArray(4096)
        while (running.get()) {
            try {
                val pkt = DatagramPacket(buf, buf.size)
                rx.receive(pkt)
                val fromIp = (pkt.address as? Inet4Address)?.hostAddress ?: continue
                if (!PackageHandoffLogic.isPrivateOrLanIp(fromIp)) continue
                val text = String(pkt.data, pkt.offset, pkt.length, Charsets.UTF_8)
                val o = JSONObject(text)
                val meta = jsonToMeta(o, fromIp) ?: continue
                val myId = cachedLocalMeta(appCtx!!).deviceId
                if (meta.deviceId == myId) continue
                peersMap[meta.deviceId] = meta
            } catch (_: java.net.SocketTimeoutException) {
                // 正常超时检查 running 标志
            } catch (_: InterruptedException) {
                break
            } catch (_: Exception) {
                if (!running.get()) break
            }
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
                                onShareProgress?.invoke((sent.toFloat() / apk.length()).coerceIn(0f, 1f))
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
                        try {
                            val fromName = head.query["fromName"] ?: "附近高版本设备"
                            val expectedVc = head.headers["x-version-code"]?.toLongOrNull() ?: 0L
                            val expectedSha = head.headers["x-sha256"]?.lowercase() ?: ""
                            val expectedSize = cl
                            val destDir = File(ctx.cacheDir, "updates").apply { mkdirs() }
                            val part = File(destDir, "push_${System.currentTimeMillis()}.apk.part")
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
                                onIncomingVerifiedApk?.invoke(target, meta)
                            }
                        } catch (e: Exception) {
                            writeHttpResponse(output, 500, "Error", "application/json", "{\"ok\":false}".toByteArray())
                        }
                    }
                }
                else -> writeHttpResponse(output, 404, "Not Found", "application/json", "{\"ok\":false}".toByteArray())
            }
        } catch (_: Exception) {
        } finally {
            runCatching { client.close() }
        }
    }

    // ------------------------------------------------------------------ HTTP 客户端：拉取元数据、拉取包、主动推送包
    suspend fun fetchPeerMeta(host: String, port: Int): Result<HandoffMeta> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "http://$host:$port${PackageHandoffLogic.API_PREFIX}/meta"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000; readTimeout = 8000; requestMethod = "GET"
            }
            try {
                val code = conn.responseCode
                if (code != 200) throw IllegalStateException("对方未开启版本互传服务（HTTP $code）")
                val txt = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val meta = jsonToMeta(JSONObject(txt), host) ?: throw IllegalStateException("对方不是朝夕版本互传节点")
                peersMap[meta.deviceId] = meta
                meta
            } finally {
                conn.disconnect()
            }
        }
    }

    /** 从局域网高版本设备拉取 APK（WiFi / 热点首选，带宽高速度快）。 */
    suspend fun pullFromPeerHttp(ctx: Context, peer: HandoffMeta, onProgress: (Int) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val abisParam = URLEncoder.encode(Build.SUPPORTED_ABIS.joinToString(","), "UTF-8")
            val url = "http://${peer.hostIp}:${peer.httpPort}${PackageHandoffLogic.API_PREFIX}/package.apk?reqAbis=$abisParam"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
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
                val part = receiveStreamToApk(ctx, conn.inputStream, conn.contentLengthLong, peer.sha256, peer.certSha256, peer.versionCode, onProgress)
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
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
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
        val part = File(dir, "pull_${System.currentTimeMillis()}.apk.part")
        val target = File(dir, "zhaoxi-v$expectedVc-handoff.apk")
        val md = MessageDigest.getInstance("SHA-256")
        var read = 0L
        var lastPct = -1
        part.outputStream().use { out ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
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
        try {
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

    // ------------------------------------------------------------------ 蓝牙 RFCOMM 通道
    fun bluetoothAdapterOrNull(): BluetoothAdapter? = runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull()

    fun canUseBluetoothConnect(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun isBluetoothEnabled(ctx: Context): Boolean = runCatching {
        canUseBluetoothConnect(ctx) && (bluetoothAdapterOrNull()?.isEnabled == true)
    }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    fun pairedBluetoothDevices(ctx: Context): List<BluetoothDevice> {
        if (!canUseBluetoothConnect(ctx)) return emptyList()
        val ad = bluetoothAdapterOrNull() ?: return emptyList()
        if (!ad.isEnabled) return emptyList()
        return runCatching { ad.bondedDevices?.toList().orEmpty().sortedBy { it.name ?: it.address } }.getOrDefault(emptyList())
    }

    /** 高版本设备开启蓝牙监听，等待低版本设备主动连接拉取安装包。 */
    @SuppressLint("MissingPermission")
    fun startBluetoothServer(ctx: Context): Boolean {
        if (!canUseBluetoothConnect(ctx) || !isBluetoothEnabled(ctx)) {
            onBtStateText?.invoke("请先开启蓝牙并授予「附近的设备 / 蓝牙」权限")
            return false
        }
        stopBluetoothServer()
        val ad = bluetoothAdapterOrNull() ?: return false
        return try {
            val ss = ad.listenUsingRfcommWithServiceRecord(BT_SERVICE_NAME, BT_UUID)
            btServerSocket = ss
            onBtStateText?.invoke("蓝牙安装包共享已就绪，正在等待对方连接…（请保持本页面前台）")
            btAcceptThread = Thread({
                while (btServerSocket != null) {
                    try {
                        val sock = ss.accept() ?: continue
                        Thread({ serveBtClient(ctx, sock) }, "zx-bt-pkg-conn").apply { isDaemon = true; start() }
                    } catch (_: Exception) {
                        break
                    }
                }
            }, "zx-bt-pkg-accept").apply { isDaemon = true; start() }
            true
        } catch (e: Exception) {
            onBtStateText?.invoke("蓝牙监听启动失败：${e.message ?: "请检查蓝牙权限"}")
            false
        }
    }

    fun stopBluetoothServer() {
        runCatching { btServerSocket?.close() }
        btServerSocket = null
        btAcceptThread?.interrupt()
        btAcceptThread = null
    }

    @SuppressLint("MissingPermission")
    private fun serveBtClient(ctx: Context, socket: BluetoothSocket) {
        try {
            socket.soTimeoutSafe(30_000)
            val input = socket.inputStream
            val output = socket.outputStream
            val firstLine = readLineLimited(input, 64) ?: run { socket.close(); return }
            if (firstLine.trim() != "ZXPKG_GET") { socket.close(); return }
            val m = cachedLocalMeta(ctx)
            val headerMap = mapOf(
                "size" to m.sizeBytes.toString(), "vc" to m.versionCode.toString(), "vn" to m.versionName,
                "sha" to m.sha256, "cert" to m.certSha256, "name" to m.deviceName
            )
            output.write((PackageHandoffLogic.encodeKv(headerMap) + "\n").toByteArray(Charsets.UTF_8))
            output.flush()
            val apk = File(ctx.applicationInfo.sourceDir)
            var sent = 0L
            val bout = java.io.BufferedOutputStream(output, 32 * 1024)
            apk.inputStream().use { fin ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = fin.read(buf)
                    if (n < 0) break
                    bout.write(buf, 0, n)
                    sent += n
                    if (sent % (128 * 1024L) < 32 * 1024L) {
                        bout.flush()
                        val pct = (sent.toFloat() / apk.length() * 100).toInt().coerceIn(0, 100)
                        onShareProgress?.invoke(pct / 100f)
                    }
                }
                bout.flush()
            }
            onBtStateText?.invoke("蓝牙安装包已发送完成（100%）")
        } catch (e: Exception) {
            onBtStateText?.invoke("蓝牙发送中断：${e.message ?: "连接已断开"}")
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun Socket.soTimeoutSafe(ms: Int) { runCatching { soTimeout = ms } }
    private fun BluetoothSocket.soTimeoutSafe(ms: Int) {
        // BluetoothSocket 非 java.net.Socket，无 soTimeout；保持空实现由上层超时控制
    }

    private fun readLineLimited(input: InputStream, maxLen: Int): String? {
        val buf = java.io.ByteArrayOutputStream(128)
        while (buf.size() < maxLen) {
            val b = input.read()
            if (b < 0) return null
            if (b == '\n'.code) return buf.toString(Charsets.UTF_8.name()).trimEnd('\r')
            buf.write(b)
        }
        return null
    }

    /** 低版本设备通过蓝牙 RFCOMM 从高版本设备拉取安装包（带 12s 连接超时与协程超时保护）。 */
    @SuppressLint("MissingPermission")
    suspend fun pullFromPeerBluetooth(ctx: Context, device: BluetoothDevice, onProgress: (Int) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
          try {
          Result.success(kotlinx.coroutines.withTimeout(480_000L) {
            if (!canUseBluetoothConnect(ctx)) throw IllegalStateException("未授予蓝牙权限，请先允许「附近的设备」权限")
            val ad = bluetoothAdapterOrNull() ?: throw IllegalStateException("本机不支持蓝牙")
            if (!ad.isEnabled) throw IllegalStateException("蓝牙尚未开启，请先开启蓝牙")
            runCatching { ad.cancelDiscovery() }
            val pool = Executors.newSingleThreadExecutor()
            var sock: BluetoothSocket? = null
            try {
                val raw = device.createRfcommSocketToServiceRecord(BT_UUID)
                sock = raw
                coroutineContext[kotlinx.coroutines.Job]?.invokeOnCompletion { runCatching { raw.close() } }
                val future = pool.submit<Void> {
                    raw.connect()
                    null
                }
                try {
                    future.get(14, TimeUnit.SECONDS)
                } catch (te: Exception) {
                    runCatching { raw.close() }
                    throw IllegalStateException("蓝牙连接超时或失败：请确认对方已点「开启蓝牙共享监听」且两台手机已配对")
                }
                val input = raw.inputStream
                val output = raw.outputStream
                output.write("ZXPKG_GET\n".toByteArray(Charsets.UTF_8))
                output.flush()
                val headerLine = readLineLimited(input, 2048) ?: throw IllegalStateException("对方未返回安装包信息，连接已断开")
                val fields = PackageHandoffLogic.decodeKv(headerLine)
                val size = fields["size"]?.toLongOrNull() ?: 0L
                val vc = fields["vc"]?.toLongOrNull() ?: 0L
                val sha = fields["sha"] ?: ""
                val cert = fields["cert"] ?: ""
                val name = fields["name"] ?: (device.name ?: "蓝牙设备")
                if (size < 100 * 1024) throw IllegalStateException("对方返回的安装包大小异常")
                // 蓝牙流式读取按 size 精确读取指定字节（对方发完 size 字节即停止）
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
                val file = receiveStreamToApk(ctx, bounded, size, sha, cert, vc, onProgress)
                onBtStateText?.invoke("已从 $name 通过蓝牙接收安装包完成")
                file
            } finally {
                pool.shutdownNow()
                runCatching { sock?.close() }
            }
          })
          } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
              Result.failure(IllegalStateException("蓝牙接收超时（已自动中断），请保持对方页面打开并重试"))
          } catch (e: Exception) {
              Result.failure(e)
          }
        }
}
