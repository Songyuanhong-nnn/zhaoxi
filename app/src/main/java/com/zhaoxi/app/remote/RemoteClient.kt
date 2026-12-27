package com.zhaoxi.app.remote

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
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
import java.net.Socket
import java.util.Collections
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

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
 * 控制端客户端：UDP 发现 → TCP / 蓝牙连接 → 握手 → 发送指令。
 * 读取线程负责把每条回执交给 [onReply]（保持连接、感知断开），断开时回调 [onClosed]（在后台线程触发）。
 *
 * v2.7.7 关键修复：[send] 只把指令放进队列，由独立写线程真正写 socket。
 * 之前 [send] 在主线程（按钮 / 触控板回调）直接写 socket，被 Android 的 StrictMode 抛
 * NetworkOnMainThreadException 并静默吞掉 —— 界面显示已连接，但所有翻页 / 光标 / 点击指令都没发出去，
 * 也就是「无法操作对方」的根因。
 */
class RemoteClient {
    private var socket: Socket? = null
    private var btSocket: BluetoothSocket? = null
    private var writer: BufferedWriter? = null
    private var readerThread: Thread? = null
    private var writerThread: Thread? = null
    private val queue = LinkedBlockingQueue<String>()
    private val open = AtomicBoolean(false)
    /** 连接代号：重连 / 断开时自增，旧连接的读写线程发现代号变了就自行退出，不会误杀新连接。 */
    private val generation = AtomicInteger(0)

    /** 连接断开回调（后台线程）。 */
    @Volatile
    var onClosed: (() -> Unit)? = null

    /** 每收到一条回执（OK / OK PONG / ERR xxx）回调一次（后台线程）；用于把失败原因展示到控制端。 */
    @Volatile
    var onReply: ((String) -> Unit)? = null

    val isConnected: Boolean get() = open.get()

    /** 广播寻找同一 Wi-Fi / 热点下开启了「被控端」的朝夕设备。 */
    fun discover(timeoutMs: Int = 1600): List<RemoteProtocol.Discovered> {
        val found = LinkedHashMap<String, RemoteProtocol.Discovered>()
        val sock = runCatching {
            DatagramSocket().apply {
                broadcast = true
                soTimeout = 220
            }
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
        return runCatching {
            val s = Socket()
            s.connect(InetSocketAddress(host.trim(), port), 3800)
            s.soTimeout = 5000
            val w = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
            val r = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            w.write(RemoteProtocol.hello(pin, controllerName) + "\n")
            w.flush()
            val reply = RemoteProtocol.parseHelloReply(r.readLine() ?: "ERR NO_REPLY")
            if (!reply.ok) {
                runCatching { s.close() }
                return reply
            }
            socket = s
            writer = w
            s.soTimeout = 0
            open.set(true)
            val g = generation.incrementAndGet()
            startReader(r, g)
            startWriter(w, g)
            reply
        }.getOrElse { RemoteProtocol.Reply(false, error = "CONNECT_FAILED") }
    }

    /** 通过蓝牙（系统里已配对）连接被控端并握手。会阻塞，请放到 IO 线程。 */
    fun connectBt(device: BluetoothDevice, pin: String, controllerName: String): RemoteProtocol.Reply {
        close()
        return runCatching {
            val s = device.createRfcommSocketToServiceRecord(UUID.fromString(RemoteProtocol.BT_UUID))
            s.connect()
            val w = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
            val r = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            w.write(RemoteProtocol.hello(pin, controllerName) + "\n")
            w.flush()
            val reply = RemoteProtocol.parseHelloReply(r.readLine() ?: "ERR NO_REPLY")
            if (!reply.ok) {
                runCatching { s.close() }
                return reply
            }
            btSocket = s
            writer = w
            open.set(true)
            val g = generation.incrementAndGet()
            startReader(r, g)
            startWriter(w, g)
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

    private fun startReader(r: BufferedReader, g: Int) {
        readerThread = Thread {
            try {
                while (true) {
                    val line = r.readLine() ?: break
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
     * 写入线程：从队列取指令写 socket 并 flush；连续积压的指令合并成一次 flush，减少小包。
     * 写失败说明连接断了：切换 open 并把断开回调交给上层（与读取线程互斥，只通知一次）。
     */
    private fun startWriter(w: BufferedWriter, g: Int) {
        writerThread = Thread {
            try {
                while (open.get() && generation.get() == g) {
                    val first = queue.poll(200, TimeUnit.MILLISECONDS) ?: continue
                    w.write(first)
                    w.write("\n")
                    var next = queue.poll()
                    while (next != null) {
                        w.write(next)
                        w.write("\n")
                        next = queue.poll()
                    }
                    w.flush()
                    if (!first.startsWith("move ")) {
                        android.util.Log.d("ZhaoxiRemoteCli", "sent [$first]")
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

    /**
     * 发送一条指令：只入队（任意线程、不阻塞、不做网络 I/O），由写入线程按顺序发出。
     * 未连接返回 false；连接刚断时已入队的指令会被丢弃，断开由 [onClosed] 通知界面。
     */
    fun send(cmd: String): Boolean {
        if (!open.get()) return false
        val ok = queue.offer(cmd)
        if (!ok && !cmd.startsWith("move ")) {
            android.util.Log.d("ZhaoxiRemoteCli", "send [$cmd] dropped: queue full")
        }
        return ok
    }

    /** 断开：清队列，关闭底层流放到后台线程做（close 可能触发 flush，同样不能在主线程）。 */
    fun close() {
        generation.incrementAndGet()
        open.set(false)
        queue.clear()
        val w = writer
        val s = socket
        val bs = btSocket
        writer = null
        readerThread = null
        writerThread = null
        socket = null
        btSocket = null
        Thread {
            runCatching { w?.close() }
            runCatching { s?.close() }
            runCatching { bs?.close() }
        }.apply {
            isDaemon = true
            name = "zhaoxi-rc-client-close"
            start()
        }
    }
}
