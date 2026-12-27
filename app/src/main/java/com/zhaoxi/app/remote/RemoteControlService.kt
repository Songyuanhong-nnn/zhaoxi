package com.zhaoxi.app.remote

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** 被控端运行状态（Compose 可观察，进程内单例）。 */
object RemoteServerState {
    var running by mutableStateOf(false)
    var pin by mutableStateOf("")
    var connectedName by mutableStateOf<String?>(null)
    var port by mutableStateOf(RemoteProtocol.TCP_PORT)
    var filePort by mutableStateOf(0)
    /** 已连接控制端的地址与文件服务端口（被控端反向发文件用）。 */
    var controllerHost by mutableStateOf("")
    var controllerFilePort by mutableStateOf(0)
    var controllerBt by mutableStateOf<android.bluetooth.BluetoothDevice?>(null)
    /** 控制端发来的文件到达通知（name / size）。 */
    var incomingNotice by mutableStateOf<String?>(null)
}

/**
 * 远控 · 被控端前台服务：
 * - UDP 47811 应答发现广播（同一 Wi-Fi / 热点）；
 * - TCP 47610（被占用时退回随机端口）接受控制端连接，校验 4 位配对码；
 * - 已配对的蓝牙设备也可以通过 RFCOMM 接入（同一套握手与指令）；
 * - 指令交给 [RemoteAccessibilityService]：翻页滑动、移动光标浮层、点击、返回 / 桌面。
 *
 * 前台服务的作用：切到 WPS / 抖音 / 文档之后连接不被系统回收。
 */
class RemoteControlService : Service() {

    companion object {
        const val ACTION_START = "com.zhaoxi.app.remote.START"
        const val ACTION_STOP = "com.zhaoxi.app.remote.STOP"
        private const val CHANNEL_ID = "zhaoxi_remote"
        private const val NOTIF_ID = 4781

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context, Intent(context, RemoteControlService::class.java).setAction(ACTION_START)
                )
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.startService(Intent(context, RemoteControlService::class.java).setAction(ACTION_STOP))
            }
            runCatching { context.stopService(Intent(context, RemoteControlService::class.java)) }
        }

        @Volatile private var serviceInstance: RemoteControlService? = null

        /** 被控端开始向控制端发文件前，通过主通道先通知对方（对方弹提示）。 */
        fun notifyController(name: String, mime: String, size: Long): Boolean = runCatching {
            val w = serviceInstance?.activeOut ?: return false
            synchronized(w) {
                w.write(RemoteProtocol.fnotifyCmd(name, mime, size) + "\n")
                w.flush()
            }
            true
        }.getOrDefault(false)
    }

    private val running = AtomicBoolean(false)
    private var tcpServer: ServerSocket? = null
    private var udp: DatagramSocket? = null
    private var btServer: android.bluetooth.BluetoothServerSocket? = null
    private var fileTcpServer: java.net.ServerSocket? = null
    private var fileBtServer: android.bluetooth.BluetoothServerSocket? = null
    private var activeCloser: (() -> Unit)? = null
    @Volatile private var activeOut: BufferedWriter? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    override fun onCreate() {
        super.onCreate()
        serviceInstance = this
        RemoteFileTransfer.pinProvider = { RemoteServerState.pin }
        RemoteFileTransfer.selfName = { deviceName() }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running.get()) startSession() else updateNotification()
        return START_NOT_STICKY
    }

    private fun startSession() {
        running.set(true)
        RemoteServerState.pin = RemoteProtocol.randomPin()
        RemoteServerState.port = RemoteProtocol.TCP_PORT
        RemoteServerState.connectedName = null
        RemoteServerState.running = true
        ensureChannel()
        startForegroundCompat(buildNotification())
        startUdpResponder()
        startTcpServer()
        startBtServer()
        startFileServers()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(CHANNEL_ID, "手机远控 · 被控端", NotificationManager.IMPORTANCE_LOW).apply {
            description = "另一台手机通过同一 Wi-Fi / 热点 / 蓝牙控制本机翻页、移动光标并点击"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, com.zhaoxi.app.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, RemoteControlService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val connected = RemoteServerState.connectedName
        val text = if (connected != null) {
            "已连接：$connected · 可切到 PPT / 抖音 / 文档"
        } else {
            "等待连接 · 配对码 ${RemoteServerState.pin} · 端口 ${RemoteServerState.port}"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.zhaoxi.app.R.drawable.ic_notification)
            .setColor(0xFF0E9B82.toInt())
            .setContentTitle("朝夕远控 · 被控端运行中")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(open)
            .addAction(0, "停止", stop)
            .build()
    }

    private fun startForegroundCompat(n: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NOTIF_ID, n)
            }
        }
    }

    private fun updateNotification() {
        if (!running.get()) return
        runCatching { NotificationManagerCompat.from(this).notify(NOTIF_ID, buildNotification()) }
    }

    private fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "朝夕设备" }

    // ------------------------------------------------------------------ 发现（UDP 广播应答）

    private fun startUdpResponder() {
        runCatching {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("zhaoxi_rc")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
        thread(name = "zhaoxi-rc-udp", isDaemon = true) {
            val socket = runCatching {
                DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(RemoteProtocol.DISCOVERY_PORT))
                }
            }.getOrNull() ?: return@thread
            udp = socket
            val buf = ByteArray(256)
            while (running.get()) {
                try {
                    val pkt = DatagramPacket(buf, buf.size)
                    socket.receive(pkt)
                    val msg = String(pkt.data, 0, pkt.length, Charsets.UTF_8).trim()
                    if (msg == RemoteProtocol.DISCOVERY_REQ) {
                        val reply = (RemoteProtocol.discoveryReply(deviceName(), RemoteServerState.port) + "\n").toByteArray(Charsets.UTF_8)
                        runCatching { socket.send(DatagramPacket(reply, reply.size, pkt.address, pkt.port)) }
                    }
                } catch (e: Exception) {
                    if (!running.get()) break
                }
            }
            runCatching { socket.close() }
        }
    }

    // ------------------------------------------------------------------ TCP 接入

    private fun startTcpServer() {
        thread(name = "zhaoxi-rc-tcp", isDaemon = true) {
            var ss: ServerSocket? = null
            for (port in intArrayOf(RemoteProtocol.TCP_PORT, 0)) {
                ss = runCatching {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(port))
                    }
                }.getOrNull()
                if (ss != null) {
                    RemoteServerState.port = ss.localPort
                    break
                }
            }
            val server = ss ?: return@thread
            tcpServer = server
            updateNotification()
            while (running.get()) {
                val client = try {
                    server.accept()
                } catch (e: Exception) {
                    break
                }
                thread(name = "zhaoxi-rc-conn", isDaemon = true) {
                    val closer: () -> Unit = { runCatching { client.close() } }
                    try {
                        handleStreams(
                            client.getInputStream(), client.getOutputStream(), closer,
                            host = runCatching { (client.remoteSocketAddress as? java.net.InetSocketAddress)?.address?.hostAddress }.getOrDefault("").orEmpty()
                        )
                    } catch (e: Exception) {
                        closer()
                    }
                }
            }
            runCatching { server.close() }
        }
    }

    // ------------------------------------------------------------------ 蓝牙（已配对设备）

    private fun startBtServer() {
        val adapter = runCatching {
            (getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
        }.getOrNull() ?: return
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) return
        thread(name = "zhaoxi-rc-bt", isDaemon = true) {
            val server = runCatching {
                adapter.listenUsingRfcommWithServiceRecord(RemoteProtocol.BT_SERVICE_NAME, UUID.fromString(RemoteProtocol.BT_UUID))
            }.getOrNull() ?: return@thread
            btServer = server
            while (running.get()) {
                val sock = try {
                    server.accept()
                } catch (e: Exception) {
                    break
                }
                thread(name = "zhaoxi-rc-bt-conn", isDaemon = true) {
                    val closer: () -> Unit = { runCatching { sock.close() } }
                    try {
                        handleStreams(sock.inputStream, sock.outputStream, closer, isBt = true, btDevice = sock.remoteDevice)
                    } catch (e: Exception) {
                        closer()
                    }
                }
            }
            runCatching { server.close() }
        }
    }

    // ------------------------------------------------------------------ 双向文件服务（TCP + 蓝牙）

    private fun startFileServers() {
        thread(name = "zhaoxi-rc-file-tcp", isDaemon = true) {
            val ss = runCatching {
                java.net.ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(RemoteFileProtocol.FILE_PORT))
                }
            }.getOrNull() ?: runCatching {
                java.net.ServerSocket(0).apply { reuseAddress = true }
            }.getOrNull() ?: return@thread
            fileTcpServer = ss
            RemoteServerState.filePort = ss.localPort
            updateNotification()
            while (running.get()) {
                val s = try { ss.accept() } catch (e: Exception) { break }
                thread(name = "zhaoxi-rc-file-conn", isDaemon = true) {
                    runCatching {
                        s.soTimeout = 8000
                        RemoteFileTransfer.handleIncoming(applicationContext, s.inputStream, s.outputStream) { runCatching { s.close() } }
                    }
                }
            }
            runCatching { ss.close() }
        }
        val adapter = runCatching {
            (getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
        }.getOrNull() ?: return
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) return
        thread(name = "zhaoxi-rc-file-bt", isDaemon = true) {
            val bs = runCatching {
                adapter.listenUsingRfcommWithServiceRecord(
                    RemoteFileProtocol.BT_FILE_SERVICE_NAME, UUID.fromString(RemoteFileProtocol.BT_FILE_UUID)
                )
            }.getOrNull() ?: return@thread
            fileBtServer = bs
            while (running.get()) {
                val s = try { bs.accept() } catch (e: Exception) { break }
                thread(name = "zhaoxi-rc-file-bt-conn", isDaemon = true) {
                    runCatching {
                        RemoteFileTransfer.handleIncoming(applicationContext, s.inputStream, s.outputStream) { runCatching { s.close() } }
                    }
                }
            }
            runCatching { bs.close() }
        }
    }

    // ------------------------------------------------------------------ 会话：握手 + 指令循环

    private fun handleStreams(
        input: InputStream, output: OutputStream, closer: () -> Unit,
        host: String = "", isBt: Boolean = false, btDevice: android.bluetooth.BluetoothDevice? = null
    ) {
        var registered = false
        var out: BufferedWriter? = null
        try {
            val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))
            out = BufferedWriter(OutputStreamWriter(output, Charsets.UTF_8))
            val hello = reader.readLine() ?: return
            val parts = hello.trim().split(Regex("\\s+"))
            if (parts.size < 2 || !parts[0].equals("HELLO", true) || parts[1] != RemoteServerState.pin) {
                runCatching { out.write("ERR PIN\n"); out.flush() }
                runCatching { closer() }
                return
            }
            val peer = parts.getOrNull(2)?.replace('_', ' ')?.take(24)?.ifBlank { null } ?: "另一台手机"
            val acc = RemoteAccessibilityService.connected()
            val rom = runCatching { com.zhaoxi.app.guide.GuideChecks.deviceRom(applicationContext).displayName }
                .getOrDefault("").replace('|', ' ').take(48)
            runCatching {
                out.write("OK|${deviceName().replace('|', ' ')}|${if (acc) "1" else "0"}|${RemoteServerState.filePort}|$rom\n")
                out.flush()
            }
            val prev = activeCloser
            activeCloser = closer
            activeOut = out
            registered = true
            runCatching { prev?.invoke() }
            RemoteServerState.connectedName = peer
            RemoteServerState.controllerFilePort = parts.getOrNull(3)?.toIntOrNull()?.takeIf { it in 1..65535 } ?: 0
            RemoteServerState.controllerBt = if (isBt) btDevice else null
            RemoteServerState.controllerHost = if (isBt) "" else host
            updateNotification()
            // 连上即：显示光标 + 保持亮屏（避免被控端放着不动自动息屏 / 锁屏后手势失效）
            RemoteAccessibilityService.instance?.beginSession()
            while (running.get()) {
                val line = try {
                    reader.readLine()
                } catch (e: Exception) {
                    null
                } ?: break
                val ack = exec(line) ?: continue
                if (!line.startsWith("move ")) android.util.Log.d("ZhaoxiRemoteSvc", "exec [$line] -> $ack")
                runCatching {
                    out.write(ack + "\n")
                    out.flush()
                }
            }
        } catch (e: Exception) {
            // 连接中断：走 finally 清理
        } finally {
            runCatching { closer() }
            if (registered && activeCloser === closer) {
                activeCloser = null
                if (activeOut === out) activeOut = null
                RemoteServerState.connectedName = null
                RemoteServerState.controllerHost = ""
                RemoteServerState.controllerFilePort = 0
                RemoteServerState.controllerBt = null
                RemoteServerState.incomingNotice = null
                runCatching { RemoteAccessibilityService.instance?.endSession() }
                updateNotification()
            }
        }
    }

    private fun ok(b: Boolean): String = if (b) "OK" else "ERR " + RemoteProtocol.ERR_GESTURE

    private fun exec(line: String): String? {
        val parsed = RemoteProtocol.parseCommand(line) ?: return "ERR CMD"
        val (op, args) = parsed
        if (op == RemoteProtocol.CMD_PING) return "OK PONG"
        if (op == RemoteProtocol.CMD_FNOTIFY) {
            val info = RemoteProtocol.parseFnotify(args) ?: return "ERR CMD"
            RemoteServerState.incomingNotice = "${info.first} · ${RemoteFileProtocol.formatSize(info.third)}"
            return "OK"
        }
        val svc = RemoteAccessibilityService.instance ?: return "ERR " + RemoteProtocol.ERR_NO_ACCESSIBILITY
        if (op == "move") {
            svc.cursorMove(args[0].toFloat(), args[1].toFloat())
            return "OK"
        }
        if (op == RemoteProtocol.CMD_DRAG) {
            // 按住拖动的中间帧：光标跟着走，按住的手指同步拖过去（不做锁屏检查，避免每帧都查）
            svc.cursorMove(args[0].toFloat(), args[1].toFloat())
            return svc.pressDrag()
        }
        // 除光标移动外的指令都要真正注入：先确认被控端亮屏且已解锁，否则回 ERR LOCKED
        svc.prepareInteractive()?.let { return it }
        return when (op) {
            RemoteProtocol.CMD_PRESS -> svc.pressStart()
            RemoteProtocol.CMD_DROP -> svc.pressEnd()
            RemoteProtocol.CMD_NEXT -> svc.pageNext()
            RemoteProtocol.CMD_PREV -> svc.pagePrev()
            RemoteProtocol.CMD_CLICK -> svc.clickAtCursor()
            RemoteProtocol.CMD_DOUBLE -> svc.doubleClickAtCursor()
            RemoteProtocol.CMD_LONG, RemoteProtocol.CMD_RIGHT -> svc.longPressAtCursor()
            RemoteProtocol.CMD_SCROLL -> svc.scroll(args[0].toFloat(), args[1].toFloat())
            RemoteProtocol.CMD_ZOOM -> svc.zoom(args[0].equals("in", true))
            RemoteProtocol.CMD_BACK -> ok(svc.globalBack())
            RemoteProtocol.CMD_HOME -> ok(svc.globalHome())
            RemoteProtocol.CMD_RECENTS -> ok(svc.globalRecents())
            RemoteProtocol.CMD_NOTIF -> ok(svc.globalNotif())
            else -> "ERR CMD"
        }
    }

    override fun onDestroy() {
        running.set(false)
        RemoteServerState.running = false
        RemoteServerState.connectedName = null
        runCatching { activeCloser?.invoke() }
        activeCloser = null
        runCatching { udp?.close() }
        runCatching { tcpServer?.close() }
        runCatching { btServer?.close() }
        runCatching { fileTcpServer?.close() }
        runCatching { fileBtServer?.close() }
        RemoteServerState.filePort = 0
        RemoteServerState.controllerHost = ""
        RemoteServerState.controllerFilePort = 0
        RemoteServerState.controllerBt = null
        runCatching { RemoteAccessibilityService.instance?.endSession() }
        runCatching { multicastLock?.release() }
        serviceInstance = null
        super.onDestroy()
    }
}
