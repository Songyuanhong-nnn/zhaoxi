package com.zhaoxi.app.rocket

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID

data class CabinMessage(val from: String, val text: String, val isMine: Boolean, val tsMs: Long = System.currentTimeMillis())
data class PairedCabinDevice(
    val address: String,
    val name: String,
    val isPaired: Boolean = true,
    val majorClass: Int = -1
)

/**
 * 舱内蓝牙简报室（自研 RFCOMM 点对点文字通信）：
 * - 只走蓝牙射频，飞行模式 + 关 WiFi/流量下照常使用，不触发网络守卫；
 * - 便捷化：进入星舰页即自动开启后台监听（无需停在航行页）；断线/主动连别人后自动恢复监听；
 * - 一键「准备 + 扫描附近设备」：同时支持已配对设备与附近未配对设备（点击后由系统弹一次配对确认）；
 * - 自动隐藏耳机、手表、音箱、车载、键鼠等非星舰舱友外设，避免误连耳机。
 */
object BluetoothCabinBridge {
    private val SERVICE_UUID: UUID = UUID.fromString("7d3f91c2-58e4-4b6a-9c12-7e5a0b39d481")
    private const val SERVICE_NAME = "ZhaoxiStarshipCabin"

    val messages = mutableStateListOf<CabinMessage>()
    val nearbyFound = mutableStateListOf<PairedCabinDevice>()
    var connectedName by mutableStateOf("")
        private set
    var statusText by mutableStateOf("未连接 · 已自动准备舱内蓝牙监听，可直接连接同伴")
        private set
    var discovering by mutableStateOf(false)
        private set

    private var serverSocket: BluetoothServerSocket? = null
    private var clientSocket: BluetoothSocket? = null
    private var writer: OutputStreamWriter? = null
    private var discoveryReceiver: BroadcastReceiver? = null
    @Volatile private var listening = false

    private fun hasBtPerm(ctx: Context): Boolean =
        android.os.Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun hasScanPerm(ctx: Context): Boolean =
        android.os.Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED

    /** 纯逻辑：按蓝牙主类别与常见名称关键词过滤掉耳机/手表/音箱/车载/键鼠等非星舰舱友外设。 */
    fun isLikelyCabinPeer(name: String?, majorDeviceClass: Int): Boolean {
        // Major classes: COMPUTER=256, PHONE=512, AUDIO_VIDEO=1024, PERIPHERAL=1280, WEARABLE=1792, TOY=2048, HEALTH=2304
        if (majorDeviceClass in listOf(1024, 1280, 1792, 2048, 2304, 512 + 1024)) return false
        val n = name.orEmpty().lowercase()
        if (n.isBlank()) return true // 未知名字但类别不是外设则保留
        val badWords = listOf(
            "airpods", "buds", "freebuds", "galaxy buds", "earphone", "earbuds", "headset", "headphone",
            "耳机", "耳麦", "watch", "手表", "手环", "band", "mi band", "speaker", "音箱", "音响", "soundbar",
            "车载", "car kit", "carplay", "mouse", "keyboard", "键盘", "鼠标", "手柄", "gamepad", "电视", "tv box"
        )
        return badWords.none { n.contains(it) }
    }

    private var discoveryCtx: Context? = null

    fun pairedDevices(ctx: Context): List<PairedCabinDevice> = runCatching {
        if (!hasBtPerm(ctx)) return emptyList()
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return emptyList()
        adapter.bondedDevices.orEmpty().mapNotNull { d: BluetoothDevice ->
            val maj = runCatching { d.bluetoothClass?.majorDeviceClass ?: 0 }.getOrDefault(0)
            val nm = (if (hasBtPerm(ctx)) d.name else null).orEmpty().ifBlank { d.address.takeLast(6) }
            if (!isLikelyCabinPeer(nm, maj)) return@mapNotNull null
            PairedCabinDevice(d.address, nm, isPaired = true, majorClass = maj)
        }.sortedBy { it.name }
    }.getOrDefault(emptyList())

    /** 幂等开启监听；若 serverSocket 已被关闭或被置空但 listening 标志残留，也会真正重新监听。 */
    fun startListening(ctx: Context) {
        val srvAlive = serverSocket != null
        if (listening && srvAlive) return
        listening = true
        Thread({
            try {
                if (!hasBtPerm(ctx)) {
                    statusText = "缺少「附近的设备 / 蓝牙连接」权限，点一键准备授权"
                    listening = false
                    return@Thread
                }
                val adapter = BluetoothAdapter.getDefaultAdapter() ?: run { listening = false; return@Thread }
                if (!adapter.isEnabled) {
                    statusText = "蓝牙未开启，点一键准备自动打开蓝牙并启动监听"
                    listening = false
                    return@Thread
                }
                val srv = adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
                serverSocket = srv
                statusText = if (connectedName.isBlank()) "舱内蓝牙监听已开启 · 等待舱友连接或点选设备" else "已连接舱友：$connectedName"
                while (listening) {
                    try {
                        val socket = srv.accept() ?: continue
                        attachSocket(ctx, socket, (if (hasBtPerm(ctx)) socket.remoteDevice?.name else null).orEmpty().ifBlank { "同伴星舰" })
                    } catch (_: Exception) {
                        if (!listening) break
                    }
                }
            } catch (e: Exception) {
                if (listening) statusText = "蓝牙监听暂未开启：" + (e.message ?: "请确认蓝牙已打开并授予权限").take(32)
                listening = false
            }
        }, "zx-cabin-bt-server").apply { isDaemon = true; start() }
    }

    fun connect(ctx: Context, deviceAddress: String) {
        Thread({
            statusText = "正在通过蓝牙直连同伴（未配对设备会弹系统配对框，确认一次即可）…"
            try {
                if (!hasBtPerm(ctx)) throw IllegalStateException("请先授予「附近的设备 / 蓝牙连接」权限")
                val adapter = BluetoothAdapter.getDefaultAdapter() ?: throw IllegalStateException("本机不支持蓝牙")
                if (!adapter.isEnabled) throw IllegalStateException("请先开启手机蓝牙")
                // 主动连接前停止搜索与暂时让出监听 socket，连接结束后立即恢复监听
                runCatching { adapter.cancelDiscovery() }
                discovering = false
                listening = false
                runCatching { serverSocket?.close() }
                serverSocket = null
                val dev = adapter.getRemoteDevice(deviceAddress)
                val sock = dev.createRfcommSocketToServiceRecord(SERVICE_UUID)
                sock.connect()
                attachSocket(ctx, sock, (if (hasBtPerm(ctx)) dev.name else null).orEmpty().ifBlank { deviceAddress.takeLast(6) })
            } catch (e: Exception) {
                statusText = "蓝牙连接未成功：" + (e?.message ?: "对方未在星舰页或距离过远").take(36) + "（已自动恢复本机监听，可直接重试）"
            } finally {
                // 自动恢复本机服务端监听，不再出现连过一次后永久无法被连的死角
                Thread.sleep(600L)
                startListening(ctx.applicationContext)
            }
        }, "zx-cabin-bt-client").apply { isDaemon = true; start() }
    }

    /** 一键开启附近未配对星舰设备发现（12 秒自动停止扫描省电，同时持续接收对方连接）。 */
    fun startDiscovery(ctx: Context): Boolean {
        val appCtx = ctx.applicationContext
        if (!hasBtPerm(appCtx) || !hasScanPerm(appCtx)) {
            statusText = "需要先授予「附近的设备」权限后才能扫描附近舱友"
            return false
        }
        return runCatching {
            val adapter = BluetoothAdapter.getDefaultAdapter() ?: return false
            if (!adapter.isEnabled) return false
            stopDiscovery(appCtx)
            nearbyFound.clear()
            val recv = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    val action = intent?.action ?: return
                    if (action == BluetoothDevice.ACTION_FOUND) {
                        val dev: BluetoothDevice? = if (android.os.Build.VERSION.SDK_INT >= 33) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }
                        dev?.let { d ->
                            val nm = (if (hasBtPerm(appCtx)) runCatching { d.name }.getOrNull() else null).orEmpty().ifBlank { d.address.takeLast(6) }
                            val maj = runCatching { d.bluetoothClass?.majorDeviceClass ?: 0 }.getOrDefault(0)
                            if (isLikelyCabinPeer(nm, maj) && nearbyFound.none { it.address == d.address }) {
                                val alreadyPaired = runCatching { d.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
                                nearbyFound.add(PairedCabinDevice(d.address, nm, isPaired = alreadyPaired, majorClass = maj))
                                nearbyFound.sortBy { it.name }
                            }
                        }
                    } else if (action == BluetoothAdapter.ACTION_DISCOVERY_FINISHED) {
                        discovering = false
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            runCatching { ContextCompat.registerReceiver(appCtx, recv, filter, ContextCompat.RECEIVER_EXPORTED) }
                .getOrElse { runCatching { appCtx.registerReceiver(recv, filter) } }
            discoveryReceiver = recv
            discoveryCtx = appCtx
            val started = adapter.startDiscovery()
            discovering = started
            if (started) {
                statusText = "正在扫描附近蓝牙设备（约 12 秒）· 对方保持星舰页开着即可被发现"
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    if (discovering) stopDiscovery(appCtx)
                }, 12_500L)
            }
            started
        }.getOrDefault(false)
    }

    fun stopDiscovery(ctx: Context) {
        discovering = false
        runCatching { BluetoothAdapter.getDefaultAdapter()?.cancelDiscovery() }
        discoveryReceiver?.let { r ->
            runCatching { (discoveryCtx ?: ctx.applicationContext).unregisterReceiver(r) }
        }
        discoveryReceiver = null
        discoveryCtx = null
    }

    @Synchronized
    private fun attachSocket(ctx: Context, sock: BluetoothSocket, peerName: String) {
        runCatching { clientSocket?.close() }
        clientSocket = sock
        writer = OutputStreamWriter(sock.outputStream, Charsets.UTF_8)
        connectedName = peerName
        statusText = "已连接舱友：$peerName（蓝牙直连 · 不经 WiFi/流量）"
        messages.add(CabinMessage("系统", "蓝牙信道已接通：$peerName", false))
        Thread({
            val reader = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
            try {
                while (true) {
                    val line = reader.readLine() ?: break
                    val clean = line.trim().take(160)
                    if (clean.isNotEmpty()) {
                        messages.add(CabinMessage(peerName, clean, false))
                        while (messages.size > 60) messages.removeAt(0)
                    }
                }
            } catch (_: Exception) {
                // 连接断开
            } finally {
                if (clientSocket === sock) {
                    connectedName = ""
                    statusText = "蓝牙信道已断开 · 已自动恢复监听，可直接重新连接"
                    runCatching { clientSocket?.close() }
                    clientSocket = null
                    writer = null
                    // 断开后自动重新开启服务端监听，方便再次一键连回
                    startListening(ctx.applicationContext)
                }
            }
        }, "zx-cabin-bt-reader").apply { isDaemon = true; start() }
    }

    fun send(text: String, myName: String): Boolean {
        val clean = text.trim().take(140)
        if (clean.isEmpty()) return false
        val w = writer
        if (w == null) { statusText = "尚未连接蓝牙舱友：先点上方附近或已配对设备连接"; return false }
        return runCatching {
            synchronized(w) {
                w.write(clean + "\n")
                w.flush()
            }
            messages.add(CabinMessage(myName.ifBlank { "我" }, clean, true))
            while (messages.size > 60) messages.removeAt(0)
            true
        }.getOrElse {
            statusText = "发送失败，蓝牙信道已断开（可重新连接）"
            false
        }
    }

    fun closeAll() {
        listening = false
        discoveryCtx?.let { stopDiscovery(it) }
        runCatching { BluetoothAdapter.getDefaultAdapter()?.cancelDiscovery() }
        discovering = false
        runCatching { clientSocket?.close() }
        runCatching { serverSocket?.close() }
        clientSocket = null
        serverSocket = null
        writer = null
        connectedName = ""
        statusText = "未连接 · 进入星舰舱位/航行页会自动开启监听"
    }
}
