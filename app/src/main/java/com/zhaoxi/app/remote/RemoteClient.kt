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
import java.util.concurrent.atomic.AtomicBoolean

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
 * 读取线程只负责排空应答（保持连接、感知断开），断开时回调 [onClosed]（在后台线程触发）。
 */
class RemoteClient {
    private var socket: Socket? = null
    private var btSocket: BluetoothSocket? = null
    private var writer: BufferedWriter? = null
    private var readerThread: Thread? = null
    private val open = AtomicBoolean(false)

    /** 连接断开回调（后台线程）。 */
    @Volatile
    var onClosed: (() -> Unit)? = null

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
            startReader(r)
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
            startReader(r)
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

    private fun startReader(r: BufferedReader) {
        readerThread = Thread {
            try {
                while (true) {
                    r.readLine() ?: break
                }
            } catch (e: Exception) {
                // 断开
            }
            if (open.getAndSet(false)) {
                runCatching { onClosed?.invoke() }
            }
        }.apply {
            isDaemon = true
            name = "zhaoxi-rc-client-reader"
            start()
        }
    }

    /** 发送一条指令；未连接或写入失败返回 false。 */
    @Synchronized
    fun send(cmd: String): Boolean {
        if (!open.get()) return false
        val w = writer ?: return false
        return runCatching {
            w.write(cmd + "\n")
            w.flush()
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun close() {
        open.set(false)
        runCatching { writer?.close() }
        runCatching { socket?.close() }
        runCatching { btSocket?.close() }
        writer = null
        socket = null
        btSocket = null
    }
}
