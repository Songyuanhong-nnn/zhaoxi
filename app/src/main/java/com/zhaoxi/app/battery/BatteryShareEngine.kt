package com.zhaoxi.app.battery

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 附近电量共享引擎（仿 BatteryLink 机制，双协议兼容 + 网页跨端接入）：
 * 1. 局域网/热点：UDP 9876 广播 `BLNK` announce（与 BatteryLink App 直接互通）+ 响应 query 立即回包；
 *    同时本机也开 UDP 19876 `ZXBAT` 通道保证多台安装朝夕的手机互不抢广播端口也能收到心跳；
 * 2. 蓝牙：获得权限后发送/扫描 BatteryLink 10 字节 BLE 广播（Company ID 0xFFFF），无需配对连接即可直读电量；
 *    通过 CRC32 nodeHash 自动把同一台设备的「蓝牙直读」与「Wi-Fi 上报」合并为一个节点；
 * 3. 中继拓扑：解析 announce 内的 peers[] 数组，把二级设备标为中继节点（hop=1，挂在父设备下）；
 * 4. 网页/电脑跨端：8765 HTTP 服务的 /api/battery（读取全网节点）与 /api/battery/report（电脑/笔记本浏览器上报电量）；
 * 5. 电量或充电状态变化立即上报，不等心跳（沿用 BatteryLink 低功耗原则）。
 */
object BatteryShareEngine {
    private val running = AtomicBoolean(false)
    @Volatile private var appContext: Context? = null
    @Volatile private var broadcastEnabled: Boolean = true
    @Volatile private var bleEnabled: Boolean = false

    data class PeerNode(
        val key: String,
        val nodeId: String,
        val nodeHash: Int,
        val name: String,
        val model: String,
        val os: String,
        val type: Int,
        val bat: Int,
        val chg: Boolean,
        val ps: Boolean,
        val temp: Float,
        val transports: List<String>,
        val lastSeen: Long,
        val hop: Int = 0,
        val parentKey: String = "",
        val parentName: String = "",
        val sourceApp: String = "朝夕"
    )

    private val peers = ConcurrentHashMap<String, PeerNode>()
    private val lock = Any()
    @Volatile private var sockets: List<DatagramSocket> = emptyList()
    @Volatile private var listenThread: Thread? = null
    @Volatile private var heartbeatThread: Thread? = null
    private var batteryReceiver: BroadcastReceiver? = null
    private var lastBat = -1
    private var lastChg = false
    @Volatile private var lastAnnounceAt = 0L
    @Volatile private var bleDutyThread: Thread? = null
    @Volatile private var bleScanKick = false

    private var bleAdvertiser: android.bluetooth.le.BluetoothLeAdvertiser? = null
    private var bleScanner: android.bluetooth.le.BluetoothLeScanner? = null
    private var advCallback: AdvertiseCallback? = null
    private var scanCallback: ScanCallback? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    fun nodeId(ctx: Context): String {
        val p = ctx.applicationContext.getSharedPreferences("zhaoxi_battery", Context.MODE_PRIVATE)
        var id = p.getString("node_id", "").orEmpty()
        if (id.length < 6) {
            val hex = java.util.UUID.randomUUID().toString().replace("-", "").take(10).uppercase()
            id = "ZX-$hex"
            p.edit().putString("node_id", id).apply()
        }
        return id
    }

    fun isRunning(): Boolean = running.get()
    fun isBroadcastEnabled(): Boolean = broadcastEnabled
    fun isBleEnabled(): Boolean = bleEnabled

    fun selfType(ctx: Context): Int = if (ctx.resources.configuration.smallestScreenWidthDp >= 600) BatteryLinkProtocol.TYPE_TABLET else BatteryLinkProtocol.TYPE_PHONE

    data class SelfState(val bat: Int, val chg: Boolean, val ps: Boolean, val temp: Float)

    fun readSelfBattery(ctx: Context): SelfState {
        val intent = runCatching { ctx.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        var bat = -1
        var chg = false
        var temp = -1f
        if (intent != null) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            if (level >= 0) bat = (level * 100f / scale).toInt().coerceIn(0, 100)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            chg = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL ||
                intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1000) / 10f
        }
        val ps = runCatching {
            (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode
        }.getOrDefault(false)
        return SelfState(bat.coerceIn(0, 100).let { if (bat < 0) 100 else it }, chg, ps, temp)
    }

    private fun deviceAlias(ctx: Context): String = runCatching {
        android.provider.Settings.Global.getString(ctx.contentResolver, "device_name")
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    private fun buildSelfAnnounce(ctx: Context, magic: String): JSONObject {
        val s = readSelfBattery(ctx)
        val id = nodeId(ctx)
        return BatteryLinkProtocol.buildAnnounce(
            nodeId = id, hash = BatteryLinkProtocol.nodeHash(id),
            name = deviceAlias(ctx), model = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            os = "Android ${Build.VERSION.RELEASE}", type = selfType(ctx),
            bat = s.bat, chg = s.chg, ps = s.ps, temp = s.temp,
            peers = emptyList(), magic = magic
        )
    }

    fun start(ctx: Context) {
        val app = ctx.applicationContext
        appContext = app
        if (!running.compareAndSet(false, true)) {
            refreshBle(app)
            return
        }
        val p = app.getSharedPreferences("zhaoxi_battery", Context.MODE_PRIVATE)
        broadcastEnabled = p.getBoolean("broadcast_enabled", true)
        bleEnabled = p.getBoolean("ble_enabled", false)
        acquireMulticastLock(app)

        // 电量/充电变化更新本地缓存，但不每次变化都发包：距上次广播满 5 分钟才允许自动播报
        val br = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
                val s = readSelfBattery(app)
                if (s.bat != lastBat || s.chg != lastChg) {
                    lastBat = s.bat; lastChg = s.chg
                    if (broadcastEnabled && System.currentTimeMillis() - lastAnnounceAt >= BatteryLinkProtocol.REFRESH_INTERVAL_MS) announceNow()
                }
            }
        }
        runCatching { app.registerReceiver(br, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
        batteryReceiver = br

        // 监听线程：分别监听 UDP 9876（BatteryLink 兼容）与 UDP 19876（朝夕独立端口，避免多 App 同机/单播分发差异）
        val portList = listOf(BatteryLinkProtocol.LAN_DISCOVERY_PORT, BatteryLinkProtocol.ZX_DISCOVERY_PORT)
        val sockList = mutableListOf<DatagramSocket>()
        for (port in portList) {
            val s = runCatching {
                DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    soTimeout = 2500
                    bind(InetSocketAddress(port))
                }
            }.getOrNull()
            if (s != null) sockList.add(s)
        }
        sockets = sockList
        listenThread = Thread({
            val buf = ByteArray(4096)
            while (running.get()) {
                var receivedAny = false
                for (s in sockList.toList()) {
                    if (s.isClosed) continue
                    try {
                        val pkt = DatagramPacket(buf, buf.size)
                        s.receive(pkt)
                        receivedAny = true
                        handlePacket(String(pkt.data, 0, pkt.length, Charsets.UTF_8), pkt.address, s)
                    } catch (_: java.net.SocketTimeoutException) {
                    } catch (_: Exception) {
                        if (!running.get()) break
                    }
                }
                if (!receivedAny && sockList.isEmpty()) { try { Thread.sleep(1000) } catch (_: InterruptedException) { break } }
            }
        }, "zx-battery-lan-listen").apply { isDaemon = true; start() }

        heartbeatThread = Thread({
            // Android 中任何线程未捕获异常都会杀整个进程：interrupt 唤醒 sleep 时必须捕获并干净退出
            try {
                Thread.sleep(400)
                while (running.get()) {
                    if (broadcastEnabled) {
                        lastAnnounceAt = System.currentTimeMillis()
                        sendToAllBroadcasts(buildSelfAnnounce(app, BatteryLinkProtocol.LAN_MAGIC).toString(), BatteryLinkProtocol.LAN_DISCOVERY_PORT)
                        sendToAllBroadcasts(buildSelfAnnounce(app, BatteryLinkProtocol.ZX_MAGIC).toString(), BatteryLinkProtocol.ZX_DISCOVERY_PORT)
                    }
                    Thread.sleep(BatteryLinkProtocol.REFRESH_INTERVAL_MS)
                }
            } catch (_: InterruptedException) {
                // 正常 stop() 唤醒退出，不视为错误
            } catch (_: Exception) {
                // 防御网络/系统异常不在后台线程裸抛导致进程崩溃
            }
        }, "zx-battery-announce").apply { isDaemon = true; start() }

        Thread { if (broadcastEnabled) { announceQuery(); announceNow() } }.apply { isDaemon = true; start() }
        refreshBle(app)
    }

    fun stop(ctx: Context) {
        if (!running.compareAndSet(true, false)) return
        runCatching { batteryReceiver?.let { ctx.applicationContext.unregisterReceiver(it) } }
        batteryReceiver = null
        sockets.forEach { runCatching { it.close() } }
        sockets = emptyList()
        runCatching { multicastLock?.release() }
        multicastLock = null
        stopBle()
        listenThread?.interrupt(); heartbeatThread?.interrupt()
        listenThread = null; heartbeatThread = null
        peers.clear() // 退出即释放内存中的设备节点，不再在后台保留或展示
    }

    fun setBroadcastEnabled(ctx: Context, enabled: Boolean) {
        broadcastEnabled = enabled
        ctx.applicationContext.getSharedPreferences("zhaoxi_battery", Context.MODE_PRIVATE).edit().putBoolean("broadcast_enabled", enabled).apply()
        if (enabled) { start(ctx); announceNow() }
    }

    fun setBleEnabled(ctx: Context, enabled: Boolean) {
        bleEnabled = enabled
        ctx.applicationContext.getSharedPreferences("zhaoxi_battery", Context.MODE_PRIVATE).edit().putBoolean("ble_enabled", enabled).apply()
        if (enabled) start(ctx)
        refreshBle(ctx.applicationContext)
    }

    fun announceNow() {
        val app = appContext ?: return
        if (!running.get()) return
        Thread {
            if (!running.get() || !broadcastEnabled) return@Thread
            lastAnnounceAt = System.currentTimeMillis()
            sendToAllBroadcasts(buildSelfAnnounce(app, BatteryLinkProtocol.LAN_MAGIC).toString(), BatteryLinkProtocol.LAN_DISCOVERY_PORT)
            sendToAllBroadcasts(buildSelfAnnounce(app, BatteryLinkProtocol.ZX_MAGIC).toString(), BatteryLinkProtocol.ZX_DISCOVERY_PORT)
        }.apply { isDaemon = true; start() }
    }

    fun announceQuery() {
        if (!running.get()) return
        val app = appContext ?: return
        val id = nodeId(app)
        val h = BatteryLinkProtocol.nodeHash(id)
        Thread {
            sendToAllBroadcasts(BatteryLinkProtocol.buildQuery(id, h, BatteryLinkProtocol.LAN_MAGIC).toString(), BatteryLinkProtocol.LAN_DISCOVERY_PORT)
            sendToAllBroadcasts(BatteryLinkProtocol.buildQuery(id, h, BatteryLinkProtocol.ZX_MAGIC).toString(), BatteryLinkProtocol.ZX_DISCOVERY_PORT)
        }.apply { isDaemon = true; start() }
    }

    private fun acquireMulticastLock(ctx: Context) {
        runCatching {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            multicastLock = wm.createMulticastLock("zhaoxi_battery_mc").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun broadcastTargets(): List<InetAddress> {
        val out = LinkedHashSet<InetAddress>()
        runCatching { out.add(InetAddress.getByName("255.255.255.255")) }
        runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().forEach { ni ->
                if (!ni.isUp || ni.isLoopback) return@forEach
                ni.interfaceAddresses.forEach { ia ->
                    val b = ia.broadcast
                    if (b != null && b is Inet4Address) out.add(b)
                }
            }
        }
        return out.toList()
    }

    private fun sendToAllBroadcasts(payload: String, port: Int) {
        runCatching {
            val bytes = payload.toByteArray(Charsets.UTF_8)
            DatagramSocket().use { ds ->
                ds.broadcast = true
                for (addr in broadcastTargets()) {
                    runCatching { ds.send(DatagramPacket(bytes, bytes.size, addr, port)) }
                }
            }
        }
    }

    private fun handlePacket(text: String, from: InetAddress, sock: DatagramSocket) {
        val app = appContext ?: return
        val selfId = nodeId(app)
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return
        val magic = json.optString("magic", "")
        val t = json.optString("t", "")
        if (t == "query" && magic != BatteryLinkProtocol.LAN_MAGIC && magic != BatteryLinkProtocol.ZX_MAGIC) return
        if (t == "query") {
            val qid = json.optString("id", "")
            if (qid == selfId) return
            if (broadcastEnabled) {
                val reply = buildSelfAnnounce(app, if (magic == BatteryLinkProtocol.ZX_MAGIC) BatteryLinkProtocol.ZX_MAGIC else BatteryLinkProtocol.LAN_MAGIC).toString()
                val bytes = reply.toByteArray(Charsets.UTF_8)
                val targetPort = if (magic == BatteryLinkProtocol.ZX_MAGIC) BatteryLinkProtocol.ZX_DISCOVERY_PORT else BatteryLinkProtocol.LAN_DISCOVERY_PORT
                runCatching {
                    DatagramSocket().use { ds ->
                        ds.broadcast = true
                        // 广播回包保证 SO_REUSEADDR 多监听者都能收到，单播回包保证必达
                        ds.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName("255.255.255.255"), targetPort))
                        for (b in broadcastTargets()) runCatching { ds.send(DatagramPacket(bytes, bytes.size, b, targetPort)) }
                        runCatching { sock.send(DatagramPacket(bytes, bytes.size, from, targetPort)) }
                    }
                }
            }
            return
        }
        val a = BatteryLinkProtocol.parseAnnounce(text) ?: return
        if (a.id == selfId) return
        val now = System.currentTimeMillis()
        val transport = if (a.magic == BatteryLinkProtocol.ZX_MAGIC) "朝夕心跳" else (if (a.os.contains("Android", true) || a.os.contains("HarmonyOS", true)) "Wi-Fi/热点" else "局域网")

        upsertNode(
            key = "h:" + a.nodeHash, nodeId = a.id, nodeHash = a.nodeHash,
            name = a.name, model = a.model, os = a.os, type = a.type,
            bat = a.bat, chg = a.chg, ps = a.ps, temp = a.temp,
            addTransport = transport, lastSeen = now, hop = 0, parentKey = "", parentName = "",
            sourceApp = if (a.magic == BatteryLinkProtocol.ZX_MAGIC) "朝夕" else "BatteryLink"
        )
        for (rp in a.peers.take(8)) {
            if (rp.id == selfId) continue
            upsertNode(
                key = "h:" + BatteryLinkProtocol.nodeHash(rp.id), nodeId = rp.id,
                nodeHash = BatteryLinkProtocol.nodeHash(rp.id), name = rp.name, model = rp.model, os = "",
                type = rp.type, bat = rp.bat, chg = rp.chg, ps = false, temp = -1f,
                addTransport = "中继上报", lastSeen = now, hop = 1, parentKey = "h:" + a.nodeHash, parentName = a.name,
                sourceApp = if (a.magic == BatteryLinkProtocol.ZX_MAGIC) "朝夕" else "BatteryLink"
            )
        }
    }

    private fun upsertNode(
        key: String, nodeId: String, nodeHash: Int, name: String, model: String, os: String, type: Int,
        bat: Int, chg: Boolean, ps: Boolean, temp: Float, addTransport: String, lastSeen: Long,
        hop: Int, parentKey: String, parentName: String, sourceApp: String
    ) {
        peers.compute(key) { _, old ->
            val mergedTransports = ((old?.transports.orEmpty()) + addTransport).distinct().sorted()
            // 不覆盖已有的有效名称/型号为占位字符串
            val useName = if (name.isNotBlank() && name != "蓝牙设备") name else (old?.name ?: name).ifBlank { "附近设备" }
            val useModel = model.ifBlank { old?.model.orEmpty() }
            val useOs = os.ifBlank { old?.os.orEmpty() }
            val useTemp = if (temp > -50f) temp else (old?.temp ?: -1f)
            val useHop = if (old != null && old.hop == 0) 0 else hop
            val useParent = if (useHop == 1) parentKey else ""
            val useParentName = if (useHop == 1) parentName else ""
            PeerNode(
                key = key, nodeId = nodeId.ifBlank { old?.nodeId.orEmpty() }, nodeHash = nodeHash,
                name = useName, model = useModel, os = useOs, type = type, bat = bat, chg = chg, ps = ps, temp = useTemp,
                transports = mergedTransports, lastSeen = lastSeen, hop = useHop, parentKey = useParent,
                parentName = useParentName, sourceApp = sourceApp
            )
        }
    }

    /** 网页/PC 浏览器上报电量（由 8765 HTTP 接口调用）。 */
    fun reportWebPeer(id: String, name: String, model: String, os: String, type: Int, bat: Int, chg: Boolean, sourceApp: String = "网页端") {
        if (bat !in 0..100 || id.isBlank()) return
        val app = appContext
        if (app != null && id == nodeId(app)) return
        val cleanId = id.filter { it.isLetterOrDigit() || it == '_' || it == '-' || it == ':' }.take(48)
        val key = "web:" + cleanId
        upsertNode(
            key = key, nodeId = cleanId, nodeHash = BatteryLinkProtocol.nodeHash(cleanId),
            name = name.ifBlank { "电脑" }.take(24), model = model.take(40), os = os.take(40),
            type = if (type in 1..6) type else BatteryLinkProtocol.TYPE_LAPTOP,
            bat = bat, chg = chg, ps = false, temp = -1f,
            addTransport = "网页上报", lastSeen = System.currentTimeMillis(), hop = 0, parentKey = "", parentName = "",
            sourceApp = sourceApp
        )
    }

    /** 当前直连 + 中继节点快照（已剔除离线超时节点）。 */
    fun onlinePeers(): List<PeerNode> {
        val now = System.currentTimeMillis()
        val directKeys = peers.values.filter { it.hop == 0 && now - it.lastSeen <= BatteryLinkProtocol.DIRECT_ONLINE_WINDOW_MS }.map { it.key }.toSet()
        val list = peers.values.filter { p ->
            val win = if (p.hop == 1) BatteryLinkProtocol.RELAY_ONLINE_WINDOW_MS else BatteryLinkProtocol.DIRECT_ONLINE_WINDOW_MS
            (now - p.lastSeen <= win) && (p.hop == 0 || p.parentKey in directKeys || directKeys.isEmpty() && p.parentKey.isBlank())
        }
        // 若中继的父节点已离线，但中继自己仍在窗口内且刚收到过转发包，则保留显示（parentKey 存在于 peers 中）
        return list.sortedWith(compareBy({ it.hop }, { -it.bat }, { it.name }))
    }

    fun snapshotJson(ctx: Context): JSONObject {
        // 不隐式 start(ctx)：网页/接口查询不得在后台偷偷拉起电量引擎，只有前台弹窗显式开启时才运行
        val app = ctx.applicationContext
        val s = readSelfBattery(app)
        val now = System.currentTimeMillis()
        return JSONObject().apply {
            put("ok", true)
            put("beta", true)
            put("engineRunning", running.get())
            put("serverTime", now)
            put("self", JSONObject().apply {
                val id = nodeId(app)
                put("id", id); put("name", deviceAlias(app)); put("model", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                put("os", "Android ${Build.VERSION.RELEASE}"); put("type", selfType(ctx))
                put("bat", s.bat); put("chg", s.chg); put("ps", s.ps); put("temp", s.temp.toDouble())
            })
            put("peers", JSONArray().apply {
                (if (running.get()) onlinePeers() else emptyList()).forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.nodeId); put("key", p.key); put("hash", p.nodeHash)
                        put("name", p.name); put("model", p.model); put("os", p.os); put("type", p.type)
                        put("bat", p.bat); put("chg", p.chg); put("ps", p.ps)
                        if (p.temp > -50f) put("temp", p.temp.toDouble())
                        put("transports", JSONArray().apply { p.transports.forEach { put(it) } })
                        put("hop", p.hop); put("parentKey", p.parentKey); put("parentName", p.parentName)
                        put("sourceApp", p.sourceApp); put("lastSeen", p.lastSeen); put("ageSec", ((now - p.lastSeen) / 1000).coerceAtLeast(0))
                    })
                }
            })
        }
    }

    // ---------------- BLE 通道（BatteryLink 10 字节广播帧） ----------------

    private fun hasBlePerm(ctx: Context, perm: String): Boolean =
        ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun refreshBle(ctx: Context) {
        val app = ctx.applicationContext
        val adapter = (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        if (!bleEnabled || adapter == null || !adapter.isEnabled) {
            stopBle(); return
        }
        // 广播端
        run {
            val canAdv = if (Build.VERSION.SDK_INT >= 31) hasBlePerm(app, Manifest.permission.BLUETOOTH_ADVERTISE) else true
            if (canAdv && advCallback == null) {
                val adv = adapter.bluetoothLeAdvertiser
                if (adv != null) {
                    val s = readSelfBattery(app)
                    val payload = BatteryLinkProtocol.encodeAdv(selfType(app), s.bat, s.chg, s.ps, BatteryLinkProtocol.nodeHash(nodeId(app)))
                    val data = AdvertiseData.Builder().setIncludeDeviceName(false).setIncludeTxPowerLevel(false)
                        .addManufacturerData(BatteryLinkProtocol.ADV_COMPANY_ID, payload).build()
                    val settings = AdvertiseSettings.Builder()
                        .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
                        .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_LOW)
                        .setConnectable(false).setTimeout(0).build()
                    val cb = object : AdvertiseCallback() {}
                    advCallback = cb
                    bleAdvertiser = adv
                    runCatching { adv.startAdvertising(settings, data, cb) }.onFailure { advCallback = null }
                }
            }
        }
        // 扫描端：5 分钟周期中的占空比窗口扫描（每 5 分钟只扫 10 秒，其余时间停扫休眠省电），不再连续不断扫描
        run {
            val canScan = if (Build.VERSION.SDK_INT >= 31) hasBlePerm(app, Manifest.permission.BLUETOOTH_SCAN)
            else hasBlePerm(app, Manifest.permission.ACCESS_FINE_LOCATION)
            if (canScan && bleDutyThread == null) {
                bleScanKick = true
                bleDutyThread = Thread({
                    try {
                    while (running.get() && bleEnabled) {
                        // 等满一个 5 分钟周期（或收到手动刷新唤醒）再开下一轮窗口；第一轮立即执行
                        var remain = if (bleScanKick) { bleScanKick = false; 0L } else BatteryLinkProtocol.REFRESH_INTERVAL_MS - 10_000L
                        while (remain > 0L && running.get() && bleEnabled) {
                            if (bleScanKick) { bleScanKick = false; remain = 0L; break }
                            val step = minOf(500L, remain)
                            try { Thread.sleep(step) } catch (_: InterruptedException) { remain = 0L; break }
                            remain -= step
                        }
                        if (!running.get() || !bleEnabled) break
                        runBleScanWindow(app, adapter)
                        var winLeft = 10_000L
                        while (winLeft > 0L && running.get() && bleEnabled) {
                            val step = minOf(500L, winLeft)
                            try { Thread.sleep(step) } catch (_: InterruptedException) { break }
                            winLeft -= step
                        }
                        stopBleScannerOnly()
                    }
                    stopBleScannerOnly()
                    } catch (_: Exception) {
                        stopBleScannerOnly()
                    }
                }, "zx-battery-ble-duty").apply { isDaemon = true; start() }
            } else if (canScan && bleDutyThread != null) {
                bleScanKick = true
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun runBleScanWindow(app: Context, adapter: android.bluetooth.BluetoothAdapter) {
        run {
            if (scanCallback == null) {
                val scanner = adapter.bluetoothLeScanner
                if (scanner != null) {
                    val filter = ScanFilter.Builder()
                        .setManufacturerData(BatteryLinkProtocol.ADV_COMPANY_ID, byteArrayOf(BatteryLinkProtocol.ADV_MAGIC), byteArrayOf(0xFF.toByte()))
                        .build()
                    val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build()
                    val cb = object : ScanCallback() {
                        override fun onScanResult(callbackType: Int, result: ScanResult?) {
                            val r = result ?: return
                            val bytes = r.scanRecord?.getManufacturerSpecificData(BatteryLinkProtocol.ADV_COMPANY_ID) ?: return
                            val adv = BatteryLinkProtocol.decodeAdv(bytes) ?: return
                            val selfHash = BatteryLinkProtocol.nodeHash(nodeId(app))
                            if (adv.nodeHash == selfHash) return
                            val now = System.currentTimeMillis()
                            // 找同 nodeHash 的已有节点合并；若无则新建 BLE 直读卡片
                            val existingKey = peers.keys.firstOrNull { k ->
                                peers[k]?.let { it.nodeHash == adv.nodeHash && it.hop == 0 } == true
                            } ?: ("h:" + adv.nodeHash)
                            val old = peers[existingKey]
                            upsertNode(
                                key = existingKey, nodeId = old?.nodeId ?: ("ble:" + Integer.toHexString(adv.nodeHash).replace("-", "")),
                                nodeHash = adv.nodeHash,
                                name = old?.name ?: "蓝牙设备", model = old?.model.orEmpty(), os = old?.os.orEmpty(),
                                type = if (adv.deviceType in 1..6) adv.deviceType else BatteryLinkProtocol.TYPE_PHONE,
                                bat = adv.batteryLevel, chg = adv.isCharging, ps = adv.powerSave, temp = -1f,
                                addTransport = "蓝牙直读", lastSeen = now, hop = 0, parentKey = "", parentName = "",
                                sourceApp = old?.sourceApp ?: "BatteryLink"
                            )
                        }

                        override fun onScanFailed(errorCode: Int) {}
                    }
                    scanCallback = cb
                    bleScanner = scanner
                    runCatching { scanner.startScan(listOf(filter), settings, cb) }.onFailure { scanCallback = null }
                }
            }
        }
    }

    private fun stopBleScannerOnly() {
        runCatching {
            val cb = scanCallback
            if (bleScanner != null && cb != null) bleScanner?.stopScan(cb)
        }
        scanCallback = null; bleScanner = null
    }

    @SuppressLint("MissingPermission")
    fun stopBle() {
        bleDutyThread?.interrupt()
        bleDutyThread = null
        runCatching {
            if (bleAdvertiser != null && advCallback != null) bleAdvertiser?.stopAdvertising(advCallback)
        }
        advCallback = null; bleAdvertiser = null
        stopBleScannerOnly()
    }
}
