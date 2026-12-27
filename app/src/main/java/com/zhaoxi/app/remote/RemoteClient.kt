package com.zhaoxi.app.remote

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Build
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** 本机型号（给对端看的名字）。 */
fun remoteDeviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "朝夕设备" }

/** 本机在局域网 / 热点下的 IPv4 地址（Wi-Fi 或热点网卡）。 */
fun lanIpv4(): List<String> {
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
    return out
}

/**
 * 控制端客户端：UDP 发现 → TCP / 蓝牙连接 → 握手 → 发送指令 + 双向文件互传。
 *
 * v2.7.7：写入移到独立线程（主线程写 socket 会 NetworkOnMainThreadException 被吞，造成「连上却操作不了」）。
 * v2.8.0：
 * - 光标 move 走单槽合并（只保留最新坐标，24ms 节流），点击 / 手势指令严格按序，避免平板高刷 / 120Hz
 *   触控板产生的大量 move 把点击指令压在队尾造成「被控端半天没反应」；
 * - 2.5s 心跳 ping + 9s 无回执判假死，解决「显示已连接但被控端无响应」；
 * - 控制端同时监听文件服务端口（TCP 随机端口 + 蓝牙 ZhaoxiFile），支持被控端反向发文件过来。
 */
class RemoteClient(private val appContext: Context) {
    private var socket: Socket? = null
    private var btSocket: BluetoothSocket? = null
    private var writer: BufferedWriter? = null
    private var readerThread: Thread? = null
    private var writerThread: Thread? = null
    private var watchdogThread: Thread? = null
    private var fileTcpServer: ServerSocket? = null
    private var fileBtServer: BluetoothServerSocket? = null
    /** 控制类指令（点击 / 翻页 / 按住 / 拖动 / 系统键），严格按序。 */
    private val queue = LinkedBlockingQueue<String>()
    /** 光标 move 单槽：新的覆盖旧的，避免积压。 */
    @Volatile private var latestMove: String? = null
    private val lastMoveAt = AtomicLong(0L)
    private val lastReplyAt = AtomicLong(System.currentTimeMillis())
    private val sentCount = AtomicLong(0L)
    private val open = AtomicBoolean(false)
    @Volatile private var fileServiceOpen = false
    /** 连接代号：重连 / 断开时自增，旧连接的读写线程发现代号变了就自行退出，不会误杀新连接。 */
    private val generation = AtomicInteger(0)

    /** 连接断开回调（后台线程）。 */
    @Volatile var onClosed: (() -> Unit)? = null
    /** 每收到一条回执（OK / OK PONG / ERR xxx）回调一次（后台线程）。 */
    @Volatile var onReply: ((String) -> Unit)? = null
    /** 心跳超时（假连接）回调，先于 onClosed 触发，用于显示明确提示。 */
    @Volatile var onHeartbeatTimeout: (() -> Unit)? = null

    val isConnected: Boolean get() = open.get()
    /** 本端文件服务端口（给被控端反向传文件用）。 */
    val filePort: Int get() = fileTcpServer?.localPort ?: 0
    /** 对端握手回报的文件服务端口。 */
    @Volatile var peerFilePort: Int = 0
        private set
    /** 对端握手回报的系统标识（RomGuide 名称）。 */
    @Volatile var peerRom: String = ""
        private set
    /** 对端地址（文件互传用）：局域网 IP 或已配对蓝牙设备。 */
    @Volatile var peerHost: String = ""
    @Volatile var peerBt: BluetoothDevice? = null

    /** 诊断摘要，便于跨机型排查「连上却没反应」。 */
    fun diagnostics(): String =
        "sent=${sentCount.get()} lastReplyAgo=${System.currentTimeMillis() - lastReplyAt.get()}ms filePort=$filePort peerFile=$peerFilePort queue=${queue.size}"

    /** 广播寻找同一 Wi-Fi / 热点下开启了「被控端」的朝夕设备。 */
    fun discover(timeoutMs: Int = 1600): List<RemoteProtocol.Discovered> {
        val found = LinkedHashMap<String, RemoteProtocol.Discovered>()
        val sock = runCatching {
            DatagramSocket().apply { broadcast = true; soTimeout = 220 }
        }.getOrNull() ?: return emptyList()
        try {
            val req = RemoteProtocol.DISCOVERY_REQ.toByteArray(Charsets.UTF_8)
            val targets = linkedSetOf<InetAddress>()
            runCatching { targets.add(InetAddress.getByName("255.255.255.255")) }
            runCatching {
                for (ni in Collections.list(NetworkInterface.getNetworkInterfaces())) {
                    if (!ni.isUp || ni.isLoopback) continue
                    for (ia in ni.interfaceAddresses) {
                        val b = ia.broadcast
                        if (b is Inet4Address) targets.add(b)
                    }
                }
            }
            val deadline = System.currentTimeMillis() + timeoutMs
            var lastSent = 0L
            val buf = ByteArray(512)
            while (System.currentTimeMillis() < deadline) {
                val now = System.currentTimeMillis()
                if (now - lastSent > 360) {
                    lastSent = now
                    for (t in targets) {
                        runCatching { sock.send(DatagramPacket(req, req.size, t, RemoteProtocol.DISCOVERY_PORT)) }
                    }
                }
                try {
                    val pkt = DatagramPacket(buf, buf.size)
                    sock.receive(pkt)
                    val text = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                    val line = text.lineSequence().firstOrNull { it.startsWith(RemoteProtocol.DISCOVERY_PREFIX) } ?: continue
                    val host = pkt.address?.hostAddress ?: continue
                    RemoteProtocol.parseDiscoveryReply(line, host)?.let { d ->
                        found["${d.host}:${d.port}"] = d
                    }
                } catch (e: java.net.SocketTimeoutException) {
                    // 继续下一轮广播
                } catch (e: Exception) {
                    // 单个包损坏忽略
                }
            }
        } finally {
            runCatching { sock.close() }
        }
        return found.values.toList()
    }

    /** 通过 Wi-Fi / 热点连接被控端并握手。会阻塞，请放到 IO 线程。 */
    fun connectLan(host: String, port: Int, pin: String, controllerName: String): RemoteProtocol.Reply {
        close()
        val portForPeer = startFileServers()
        return runCatching {
            val s = Socket()
            s.connect(InetSocketAddress(host.trim(), port), 3800)
            s.soTimeout = 5000
            val w = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
            val r = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            w.write(RemoteProtocol.hello(pin, controllerName, portForPeer) + "\n")
            w.flush()
            val reply = RemoteProtocol.parseHelloReply(r.readLine() ?: "ERR NO_REPLY")
            if (!reply.ok) {
                runCatching { s.close() }
                return reply
            }
            socket = s
            writer = w
            s.soTimeout = 0
            peerFilePort = reply.filePort
            peerRom = reply.rom
            lastReplyAt.set(System.currentTimeMillis())
            open.set(true)
            val g = generation.incrementAndGet()
            startReader(r, g)
            startWriter(w, g)
            startWatchdog(g)
            reply
        }.getOrElse {
            android.util.Log.d("ZhaoxiRemoteCli", "connectLan failed: $it")
            RemoteProtocol.Reply(false, error = "CONNECT_FAILED")
        }
    }

    /** 通过蓝牙（系统里已配对）连接被控端并握手。会阻塞，请放到 IO 线程。 */
    fun connectBt(device: BluetoothDevice, pin: String, controllerName: String): RemoteProtocol.Reply {
        close()
        startFileServers()
        return runCatching {
            val s = device.createRfcommSocketToServiceRecord(UUID.fromString(RemoteProtocol.BT_UUID))
            s.connect()
            val w = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
            val r = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            w.write(RemoteProtocol.hello(pin, controllerName, filePort) + "\n")
            w.flush()
            val reply = RemoteProtocol.parseHelloReply(r.readLine() ?: "ERR NO_REPLY")
            if (!reply.ok) {
                runCatching { s.close() }
                return reply
            }
            btSocket = s
            writer = w
            peerFilePort = reply.filePort
            peerRom = reply.rom
            lastReplyAt.set(System.currentTimeMillis())
            open.set(true)
            val g = generation.incrementAndGet()
            startReader(r, g)
            startWriter(w, g)
            startWatchdog(g)
            reply
        }.getOrElse { RemoteProtocol.Reply(false, error = "CONNECT_FAILED") }
    }

    /** 系统里已配对的蓝牙设备（需要 BLUETOOTH_CONNECT；无权限或未开启时返回空）。 */
    fun bondedBtDevices(): List<Pair<String, BluetoothDevice>> {
        return runCatching {
            val adapter = BluetoothAdapter.getDefaultAdapter() ?: return emptyList()
            if (!adapter.isEnabled) return emptyList()
            adapter.bondedDevices?.map { (it.name ?: it.address) to it } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    /** 启动本端双向文件服务（TCP 随机端口 + 已配对蓝牙 ZhaoxiFile）。 */
    private fun startFileServers(): Int {
        fileServiceOpen = true
        if (fileTcpServer == null) {
            runCatching {
                val ss = ServerSocket(0).apply { reuseAddress = true }
                fileTcpServer = ss
                Thread({
                    while (fileServiceOpen && fileTcpServer === ss) {
                        val s = try { ss.accept() } catch (e: Exception) { break }
                        Thread({
                            runCatching {
                                s.soTimeout = 8000
                                RemoteFileTransfer.handleIncoming(appContext, s.inputStream, s.outputStream) { runCatching { s.close() } }
                            }
                        }, "zhaoxi-file-conn").apply { isDaemon = true; start() }
                    }
                    runCatching { ss.close() }
                }, "zhaoxi-file-svc").apply { isDaemon = true; start() }
            }
        }
        if (fileBtServer == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val adapter = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
                if (adapter?.isEnabled == true) {
                    val bs = adapter.listenUsingRfcommWithServiceRecord(
                        RemoteFileProtocol.BT_FILE_SERVICE_NAME, UUID.fromString(RemoteFileProtocol.BT_FILE_UUID)
                    )
                    fileBtServer = bs
                    Thread({
                        while (fileServiceOpen && fileBtServer === bs) {
                            val s = try { bs.accept() } catch (e: Exception) { break }
                            Thread({
                                runCatching {
                                    RemoteFileTransfer.handleIncoming(appContext, s.inputStream, s.outputStream) { runCatching { s.close() } }
                                }
                            }, "zhaoxi-file-bt-conn").apply { isDaemon = true; start() }
                        }
                        runCatching { bs.close() }
                    }, "zhaoxi-file-bt-svc").apply { isDaemon = true; start() }
                }
            }
        }
        return fileTcpServer?.localPort ?: 0
    }

    private fun startReader(r: BufferedReader, g: Int) {
        readerThread = Thread {
            try {
                while (true) {
                    val line = r.readLine() ?: break
                    lastReplyAt.set(System.currentTimeMillis())
                    runCatching { onReply?.invoke(line) }
                }
            } catch (e: Exception) {
                // 断开
            }
            if (generation.get() == g && open.getAndSet(false)) {
                runCatching { onClosed?.invoke() }
            }
        }.apply {
            isDaemon = true
            name = "zhaoxi-rc-client-reader"
            start()
        }
    }

    /**
     * 写入线程：光标 move 单槽合并（24ms 节流），控制指令严格按序写；连续积压合并一次 flush。
     * 空闲 2.5s 发一条 ping 保活，配合 watchdog 发现「假连接」。
     */
    private fun startWriter(w: BufferedWriter, g: Int) {
        writerThread = Thread {
            var lastPingAt = System.currentTimeMillis()
            try {
                while (open.get() && generation.get() == g) {
                    val first = queue.poll(40, TimeUnit.MILLISECONDS)
                    val now = System.currentTimeMillis()
                    val moveCmd = latestMove
                    val moveDue = moveCmd != null && (now - lastMoveAt.get() >= 24L || first != null)
                    var wrote = false
                    if (first != null || moveDue || now - lastPingAt >= 2500L) {
                        if (moveCmd != null && moveDue) {
                            writeLine(w, moveCmd)
                            lastMoveAt.set(now)
                            wrote = true
                        }
                        if (first != null) {
                            writeLine(w, first)
                            wrote = true
                            while (true) {
                                val next = queue.poll() ?: break
                                writeLine(w, next)
                            }
                        } else if (now - lastPingAt >= 2500L && !wrote) {
                            writeLine(w, RemoteProtocol.CMD_PING)
                            lastPingAt = now
                            wrote = true
                        }
                        if (wrote) {
                            w.flush()
                            sentCount.addAndGet(1)
                        }
                        if (first == RemoteProtocol.CMD_PING) lastPingAt = now
                        else if (first != null) lastPingAt = now
                    }
                }
            } catch (e: Exception) {
                android.util.Log.d("ZhaoxiRemoteCli", "writer stopped: $e")
                if (generation.get() == g && open.getAndSet(false)) {
                    runCatching { onClosed?.invoke() }
                }
            }
        }.apply {
            isDaemon = true
            name = "zhaoxi-rc-client-writer"
            start()
        }
    }

    private fun writeLine(w: BufferedWriter, line: String) {
        w.write(line)
        w.write("\n")
        if (!line.startsWith("move ")) android.util.Log.d("ZhaoxiRemoteCli", "sent [$line]")
    }

    /** 心跳看门狗：9 秒内没有任何回执 → 判定假连接，先通知超时再断开。 */
    private fun startWatchdog(g: Int) {
        watchdogThread = Thread {
            while (open.get() && generation.get() == g) {
                runCatching { Thread.sleep(2000L) }
                if (generation.get() != g || !open.get()) break
                if (System.currentTimeMillis() - lastReplyAt.get() > 9000L) {
                    android.util.Log.w("ZhaoxiRemoteCli", "heartbeat timeout: ${diagnostics()}")
                    runCatching { onHeartbeatTimeout?.invoke() }
                    if (open.getAndSet(false)) runCatching { onClosed?.invoke() }
                    break
                }
            }
        }.apply {
            isDaemon = true
            name = "zhaoxi-rc-watchdog"
            start()
        }
    }

    /**
     * 发送一条指令：不阻塞、不做网络 I/O。move 覆盖单槽；其余入队。
     */
    fun send(cmd: String): Boolean {
        if (!open.get()) return false
        if (cmd.startsWith("move ")) {
            latestMove = cmd
            return true
        }
        val ok = queue.offer(cmd)
        if (!ok) android.util.Log.d("ZhaoxiRemoteCli", "send [$cmd] dropped: queue full")
        return ok
    }

    /** 断开：清队列，关闭底层流与文件服务放到后台线程做。 */
    fun close() {
        generation.incrementAndGet()
        open.set(false)
        fileServiceOpen = false
        queue.clear()
        latestMove = null
        val w = writer
        val s = socket
        val bs = btSocket
        val fs = fileTcpServer
        val fbs = fileBtServer
        writer = null
        readerThread = null
        writerThread = null
        watchdogThread = null
        socket = null
        btSocket = null
        fileTcpServer = null
        fileBtServer = null
        peerFilePort = 0
        peerRom = ""
        peerHost = ""
        peerBt = null
        Thread {
            runCatching { w?.close() }
            runCatching { s?.close() }
            runCatching { bs?.close() }
            runCatching { fs?.close() }
            runCatching { fbs?.close() }
        }.apply {
            isDaemon = true
            name = "zhaoxi-rc-client-close"
            start()
        }
    }
}
