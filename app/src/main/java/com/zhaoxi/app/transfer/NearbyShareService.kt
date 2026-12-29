package com.zhaoxi.app.transfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.zhaoxi.app.R
import com.zhaoxi.app.remote.RemoteFileStore
import com.zhaoxi.app.remote.SavedFile
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicLong

/**
 * Android 平台桥接：管理单例 NearbyCore、MulticastLock、MediaStore 落盘、前台服务与通知栏快捷「接收 / 拒绝」。
 * UI 读取 [uiTick]（Compose 快照状态）即可在发现设备、收到确认请求、传输进度变化时自动刷新。
 */
object NearbyShareManager {
    private val lock = Any()
    private var appContext: Context? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var discoveryThread: Thread? = null

    @Volatile var core: NearbyCore? = null
        private set
    @Volatile var serviceRunning = false
    val uiTick = androidx.compose.runtime.mutableIntStateOf(0)

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lastItemsEmit = AtomicLong(0L)

    const val PREFS = "zhaoxi_nearby_share"
    const val CHANNEL_SERVICE = "zhaoxi_nearby_service"
    const val CHANNEL_INCOMING = "zhaoxi_nearby_incoming"
    const val NOTIF_SERVICE_ID = 47820
    const val NOTIF_PROMPT_ID = 47821

    const val ACTION_START = "com.zhaoxi.app.transfer.START"
    const val ACTION_STOP = "com.zhaoxi.app.transfer.STOP"
    const val ACTION_PROMPT_ACCEPT = "com.zhaoxi.app.transfer.PROMPT_ACCEPT"
    const val ACTION_PROMPT_REJECT = "com.zhaoxi.app.transfer.PROMPT_REJECT"
    const val EXTRA_SESSION_ID = "sessionId"

    fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun getOrCreateFingerprint(ctx: Context): String {
        val p = prefs(ctx)
        val saved = p.getString("fingerprint", "").orEmpty()
        if (saved.isNotBlank()) return saved
        val fresh = java.util.UUID.randomUUID().toString().replace("-", "")
        p.edit().putString("fingerprint", fresh).apply()
        return fresh
    }

    fun alias(ctx: Context): String {
        val saved = prefs(ctx).getString("alias", "").orEmpty()
        if (saved.isNotBlank()) return saved
        return "${android.os.Build.MODEL.take(14)}·朝夕"
    }

    fun receiveEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("receiveEnabled", true)
    fun quickSave(ctx: Context): Boolean = prefs(ctx).getBoolean("quickSave", false)
    fun pin(ctx: Context): String = prefs(ctx).getString("pin", "").orEmpty()
    fun trusted(ctx: Context): Set<String> = prefs(ctx).getStringSet("trustedFps", emptySet()).orEmpty()

    fun setAlias(ctx: Context, name: String) {
        val clean = name.trim().take(40).ifBlank { alias(ctx) }
        prefs(ctx).edit().putString("alias", clean).apply()
        core?.alias = clean
        core?.announce(true)
        bumpUi()
        updateServiceNotification(ctx)
    }

    fun setQuickSave(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean("quickSave", enabled).apply()
        applyReceiverSettings(ctx)
    }

    fun setPin(ctx: Context, pinValue: String) {
        val clean = pinValue.filter { it.isDigit() }.take(8)
        prefs(ctx).edit().putString("pin", clean).apply()
        applyReceiverSettings(ctx)
    }

    private fun applyReceiverSettings(ctx: Context) {
        core?.setReceiverOptions(quickSave(ctx), pin(ctx), trusted(ctx))
        bumpUi()
    }

    fun trustDevice(ctx: Context, fingerprint: String) {
        val next = trusted(ctx).toMutableSet().apply { add(fingerprint) }
        prefs(ctx).edit().putStringSet("trustedFps", next).apply()
        applyReceiverSettings(ctx)
    }

    fun untrustDevice(ctx: Context, fingerprint: String) {
        val next = trusted(ctx).toMutableSet().apply { remove(fingerprint) }
        prefs(ctx).edit().putStringSet("trustedFps", next).apply()
        applyReceiverSettings(ctx)
    }

    private fun bumpUi() {
        mainHandler.post { uiTick.intValue = uiTick.intValue + 1 }
    }

    fun ensureCore(ctx: Context): NearbyCore = synchronized(lock) {
        appContext = ctx.applicationContext
        ensureChannels(ctx)
        val existing = core
        if (existing != null && existing.httpPort > 0) {
            applyReceiverSettings(ctx)
            return@synchronized existing
        }
        acquireMulticastLock(ctx)
        val c = NearbyCore(
            fingerprint = getOrCreateFingerprint(ctx),
            alias = alias(ctx),
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android" },
            deviceType = "mobile"
        )
        c.storage = AndroidSinkFactory(ctx.applicationContext)
        c.setReceiverOptions(quickSave(ctx), pin(ctx), trusted(ctx))
        c.onItemsChanged = {
            val now = System.currentTimeMillis()
            if (now - lastItemsEmit.getAndSet(now) >= 200L) bumpUi() else mainHandler.postDelayed({ bumpUi() }, 220L)
        }
        c.onPeersChanged = { bumpUi() }
        c.onPromptsChanged = {
            bumpUi()
            mainHandler.post { if (c.pendingPrompts().isEmpty()) cancelPromptNotification(ctx) }
        }
        c.onNewPrompt = { prompt -> postIncomingPromptNotification(ctx, prompt) }
        c.start(preferredPort = NearbyProtocol.DEFAULT_PORT, multicast = true)
        core = c

        discoveryThread?.interrupt()
        discoveryThread = Thread({
            try { Thread.sleep(600L) } catch (_: InterruptedException) { return@Thread }
            runCatching { c.scanSubnetHttp() }
            var tick = 0
            while (core === c) {
                try { Thread.sleep(4000L) } catch (_: InterruptedException) { break }
                runCatching { c.announce(true) }
                tick++
                if (tick % 4 == 0 && c.peersList().size < 2) {
                    // scanSubnetHttp 内部已有防重入锁，直接在单线程后台执行，不再每次新开临时线程叠加
                    runCatching { c.scanSubnetHttp() }
                }
            }
        }, "nearby-android-discovery").apply { isDaemon = true; start() }
        bumpUi()
        c
    }

    private fun acquireMulticastLock(ctx: Context) {
        runCatching {
            val lm = multicastLock
            if (lm != null && lm.isHeld) return@runCatching
            val wifi = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val ml = wifi?.createMulticastLock("zhaoxi_nearby_ls")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = ml
        }
    }

    fun setReceiveEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean("receiveEnabled", enabled).apply()
        if (enabled) startService(ctx) else stopService(ctx)
        bumpUi()
    }

    fun startService(ctx: Context) {
        val app = ctx.applicationContext
        ensureCore(app)
        val intent = Intent(app, NearbyShareService::class.java).setAction(ACTION_START)
        runCatching { ContextCompat.startForegroundService(app, intent) }
            .onFailure { runCatching { app.startService(intent) } }
    }

    fun stopService(ctx: Context) {
        val app = ctx.applicationContext
        runCatching { app.stopService(Intent(app, NearbyShareService::class.java)) }
        shutdownCore(app)
    }

    fun shutdownCore(ctx: Context) = synchronized(lock) {
        serviceRunning = false
        runCatching { core?.stop() }
        core = null
        discoveryThread?.interrupt()
        discoveryThread = null
        runCatching { if (multicastLock?.isHeld == true) multicastLock?.release() }
        multicastLock = null
        cancelPromptNotification(ctx)
        bumpUi()
    }

    fun answerPrompt(ctx: Context, sessionId: String, acceptedIds: Set<String>, trustSender: Boolean = false) {
        val c = core ?: return
        if (trustSender) {
            val prompt = c.pendingPrompts().firstOrNull { it.sessionId == sessionId }
            if (prompt != null) trustDevice(ctx, prompt.from.fingerprint)
        }
        c.answerPrompt(sessionId, acceptedIds)
        cancelPromptNotification(ctx)
        bumpUi()
    }

    private fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_SERVICE, "文件互传运行状态", NotificationManager.IMPORTANCE_LOW).apply {
                description = "附近设备互传前台服务状态"
                setShowBadge(false)
            })
            nm.createNotificationChannel(NotificationChannel(CHANNEL_INCOMING, "文件接收确认", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "附近有设备想给你发送文件时弹出确认"
            })
        }
    }

    private fun openFilesIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 3101,
        Intent(ctx, com.zhaoxi.app.MainActivity::class.java).apply {
            putExtra("open", "remote_files")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun buildServiceNotification(ctx: Context, text: String): Notification {
        ensureChannels(ctx)
        return NotificationCompat.Builder(ctx, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF0E9B82.toInt())
            .setContentTitle("朝夕文件互传")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openFilesIntent(ctx))
            .build()
    }

    fun updateServiceNotification(ctx: Context, extra: String = "") {
        val app = ctx.applicationContext
        val c = core ?: return
        val active = c.itemsList().count { it.status == NearbyCore.Status.TRANSFERRING || it.status == NearbyCore.Status.WAITING }
        val text = when {
            extra.isNotBlank() -> extra
            active > 0 -> "正在传输 $active 个文件 · ${alias(app)}"
            else -> "别名 ${alias(app)} · ${c.httpPort} 端口 · 同一 Wi-Fi/热点可被发现"
        }
        runCatching { NotificationManagerCompat.from(app).notify(NOTIF_SERVICE_ID, buildServiceNotification(app, text)) }
    }

    private fun postIncomingPromptNotification(ctx: Context, prompt: NearbyCore.Prompt) {
        val app = ctx.applicationContext
        val totalSize = prompt.files.sumOf { it.size }
        val bodyText = "${prompt.files.size} 个文件 · ${NearbyProtocol.formatBytes(totalSize)}，点击查看或快捷接收"
        val acceptPi = PendingIntent.getBroadcast(
            app, 3102, Intent(app, NearbyPromptReceiver::class.java).apply {
                action = ACTION_PROMPT_ACCEPT
                putExtra(EXTRA_SESSION_ID, prompt.sessionId)
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val rejectPi = PendingIntent.getBroadcast(
            app, 3103, Intent(app, NearbyPromptReceiver::class.java).apply {
                action = ACTION_PROMPT_REJECT
                putExtra(EXTRA_SESSION_ID, prompt.sessionId)
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(app, CHANNEL_INCOMING)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF0E9B82.toInt())
            .setContentTitle("📥 ${prompt.from.alias} 想给你发文件")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(openFilesIntent(app))
            .addAction(0, "拒绝", rejectPi)
            .addAction(0, "接收全部", acceptPi)
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(NOTIF_PROMPT_ID, n) }
        // 更新前台服务常驻通知文案
        runCatching { NotificationManagerCompat.from(app).notify(NOTIF_SERVICE_ID, buildServiceNotification(app, "收到 ${prompt.from.alias} 的文件请求，点这里处理")) }
    }

    private fun cancelPromptNotification(ctx: Context) {
        runCatching { NotificationManagerCompat.from(ctx).cancel(NOTIF_PROMPT_ID) }
    }
}

class NearbyShareService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == NearbyShareManager.ACTION_STOP) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        runCatching {
            val core = NearbyShareManager.ensureCore(applicationContext)
            NearbyShareManager.serviceRunning = true
            val n = NotificationCompat.Builder(this, NearbyShareManager.CHANNEL_SERVICE)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(0xFF0E9B82.toInt())
                .setContentTitle("朝夕文件互传")
                .setContentText("别名 ${core.alias} · 正在接收附近设备的连接")
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NearbyShareManager.NOTIF_SERVICE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NearbyShareManager.NOTIF_SERVICE_ID, n)
            }
        }.onFailure {
            // 个别 ROM 拒绝 FGS 时也不崩溃，核心 HTTP 服务仍在进程内运行
            runCatching { stopSelf() }
        }
        return START_STICKY
    }

    private fun stopForegroundCompat() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
    }

    override fun onDestroy() {
        NearbyShareManager.shutdownCore(applicationContext)
        super.onDestroy()
    }
}

class NearbyPromptReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sid = intent.getStringExtra(NearbyShareManager.EXTRA_SESSION_ID).orEmpty()
        if (sid.isEmpty()) return
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                val c = NearbyShareManager.core
                val prompt = c?.pendingPrompts()?.firstOrNull { it.sessionId == sid }
                if (prompt != null) {
                    when (intent.action) {
                        NearbyShareManager.ACTION_PROMPT_ACCEPT -> NearbyShareManager.answerPrompt(app, sid, prompt.files.map { it.id }.toSet())
                        NearbyShareManager.ACTION_PROMPT_REJECT -> NearbyShareManager.answerPrompt(app, sid, emptySet())
                    }
                }
            } finally {
                pending.finish()
            }
        }.apply { isDaemon = true }.start()
    }
}

private class AndroidSinkFactory(private val app: Context) : NearbyCore.OpenSink {
    override fun open(name: String, mime: String): NearbyCore.SinkHandle? {
        val opened = RemoteFileStore.openTarget(app, name, mime) ?: return null
        val out: OutputStream = opened.first
        val saved: SavedFile = opened.second
        return object : NearbyCore.SinkHandle {
            override val output: OutputStream get() = out
            override fun commit(): Any? {
                return try {
                    RemoteFileStore.finish(app, saved, true)
                    saved
                } catch (_: Exception) {
                    RemoteFileStore.finish(app, saved, false)
                    null
                }
            }
            override fun abort() {
                runCatching { out.close() }
                RemoteFileStore.finish(app, saved, false)
            }
        }
    }
}
