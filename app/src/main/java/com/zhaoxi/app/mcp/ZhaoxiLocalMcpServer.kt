package com.zhaoxi.app.mcp

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.UUID
import kotlin.concurrent.thread

/**
 * 运行在朝夕 App 进程内的本机 MCP Server（Streamable HTTP，POST /mcp）。
 *
 * 安全与资源约束：
 * - 默认只绑定 127.0.0.1（本机回环）：同一台手机上的 Agent App 填 `http://127.0.0.1:端口/mcp` 即可直连，
 *   不对局域网暴露、无网络流量、免 token；局域网接口即使开启，本机回环连接也免 token。
 * - 开启「允许局域网连接」后绑定 0.0.0.0，非本机回环请求必须携带随机 token（query ?token= 或 Authorization / X-Auth-Token）。
 * - 所有 socket 均设置读超时（15s），连接处理线程为 daemon，App 进程退出即随系统全部回收，无后台守护残留。
 * - 写入优先经 UI 的 ZhaoxiState 在主线程执行（界面立即刷新 + 落盘 + 闹钟重排）；界面未挂载时直接落盘 TaskStore，
 *   App 回前台时已有 reload 逻辑自动读到新数据。
 */
object ZhaoxiLocalMcpServer {
    private const val PREFS = "zhaoxi_local_mcp"
    const val DEFAULT_PORT = 18765
    private const val MAX_PORT_TRY = 8
    private const val MAX_BODY_BYTES = 256 * 1024
    private const val MAX_HEADERS = 120

    private val lock = Any()
    private val storeLock = Any()
    private val runningFlag = AtomicBoolean(false)

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var boundPort: Int = -1
    @Volatile private var boundLan: Boolean = false
    @Volatile private var appContext: Context? = null

    @Volatile private var uiBridge: ZhaoxiLocalMcp.Bridge? = null

    fun isEnabled(ctx: Context): Boolean =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enabled", true)

    fun setEnabled(ctx: Context, enabled: Boolean) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("enabled", enabled).apply()
        if (enabled) start(ctx) else stop()
    }

    fun isLanEnabled(ctx: Context): Boolean =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("lan_enabled", false)

    fun setLanEnabled(ctx: Context, lanEnabled: Boolean) {
        val app = ctx.applicationContext
        val token = ensureLanToken(app)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("lan_enabled", lanEnabled).putString("lan_token", token).apply()
        if (isEnabled(app)) restart(app)
    }

    fun token(ctx: Context): String = ensureLanToken(ctx.applicationContext)

    private fun ensureLanToken(ctx: Context): String {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var t = p.getString("lan_token", "").orEmpty()
        if (t.length < 12) {
            t = UUID.randomUUID().toString().replace("-", "").take(16)
            p.edit().putString("lan_token", t).apply()
        }
        return t
    }

    fun attachUiBridge(bridge: ZhaoxiLocalMcp.Bridge) { uiBridge = bridge }
    fun detachUiBridge(bridge: ZhaoxiLocalMcp.Bridge) { if (uiBridge === bridge) uiBridge = null }

    fun isRunning(): Boolean = runningFlag.get() && serverSocket?.isClosed == false
    fun currentPort(): Int = boundPort

    fun localUrl(): String {
        val p = if (boundPort > 0) boundPort else DEFAULT_PORT
        return "http://127.0.0.1:$p/mcp"
    }

    fun lanUrl(ctx: Context): String? {
        val ip = lanIpv4() ?: return null
        val p = if (boundPort > 0) boundPort else DEFAULT_PORT
        return "http://$ip:$p/mcp?token=${token(ctx)}"
    }

    private fun lanIpv4(): String? = runCatching {
        val ifs = NetworkInterface.getNetworkInterfaces() ?: return@runCatching null
        for (ni in ifs) {
            if (!ni.isUp || ni.isLoopback) continue
            val addrs = ni.inetAddresses
            while (addrs.hasMoreElements()) {
                val a = addrs.nextElement()
                if (a is Inet4Address && !a.isLoopbackAddress) return@runCatching a.hostAddress
            }
        }
        null
    }.getOrNull()

    fun start(ctx: Context) {
        val app = ctx.applicationContext
        appContext = app
        if (!isEnabled(app)) return
        synchronized(lock) {
            if (runningFlag.get() && serverSocket?.isClosed == false) return
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val preferred = prefs.getInt("last_port", DEFAULT_PORT).takeIf { it in 1024..65535 } ?: DEFAULT_PORT
            val lan = isLanEnabled(app)
            val host = if (lan) "0.0.0.0" else "127.0.0.1"
            var bound: ServerSocket? = null
            var portUsed = preferred
            val candidates = ((preferred..(preferred + MAX_PORT_TRY)) + (DEFAULT_PORT..(DEFAULT_PORT + MAX_PORT_TRY))).distinct()
            for (cand in candidates.distinct()) {
                if (cand !in 1024..65535) continue
                val s = runCatching {
                    ServerSocket().apply {
                        reuseAddress = true
                        soTimeout = 0
                        bind(InetSocketAddress(host, cand), 16)
                    }
                }.getOrNull()
                if (s != null) { bound = s; portUsed = cand; break }
            }
            val ss = bound ?: return
            serverSocket = ss
            boundPort = portUsed
            boundLan = lan
            runningFlag.set(true)
            prefs.edit().putInt("last_port", portUsed).apply()
            thread(isDaemon = true, name = "zhaoxi-mcp-accept") { acceptLoop(ss) }
        }
    }


    fun stop() {
        synchronized(lock) {
            runningFlag.set(false)
            runCatching { serverSocket?.close() }
            serverSocket = null
            boundPort = -1
        }
    }

    fun restart(ctx: Context) {
        stop()
        start(ctx)
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (runningFlag.get() && !ss.isClosed) {
            val client = try { ss.accept() } catch (_: Exception) {
                if (!runningFlag.get() || ss.isClosed) break else continue
            }
            thread(isDaemon = true, name = "zhaoxi-mcp-conn") { handleConnection(client) }
        }
    }

    private class HttpReq(val method: String, val path: String, val headers: Map<String, String>, val body: String)

    private fun readAsciiLine(inp: BufferedInputStream, maxLen: Int = 16384): String? {
        val buf = ByteArrayOutputStreamLimited(maxLen)
        while (true) {
            val b = inp.read()
            if (b == -1) return if (buf.size() == 0) null else buf.asUtf8()
            if (b == '\n'.code) {
                val s = buf.asUtf8()
                return if (s.endsWith("\r")) s.dropLast(1) else s
            }
            buf.write(b)
        }
    }

    private class ByteArrayOutputStreamLimited(private val max: Int) {
        private val list = ArrayList<Byte>()
        fun size(): Int = list.size
        fun write(b: Int) { if (list.size < max) list.add(b.toByte()) }
        fun asUtf8(): String = list.toByteArray().toString(Charsets.UTF_8)
    }

    private fun handleConnection(client: Socket) {
        try {
            client.soTimeout = 15_000
            val inp = BufferedInputStream(client.getInputStream(), 8192)
            val firstLine = readAsciiLine(inp) ?: return
            val parts = firstLine.trim().split(Regex("\\s+"))
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val rawPath = parts[1]
            val headers = HashMap<String, String>()
            var count = 0
            while (count++ < MAX_HEADERS) {
                val line = readAsciiLine(inp) ?: break
                if (line.isEmpty()) break
                val idx = line.indexOf(':')
                if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
            val len = (headers["content-length"] ?: "0").toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
            val bodyBytes = ByteArray(len)
            var readSoFar = 0
            while (readSoFar < len) {
                val n = inp.read(bodyBytes, readSoFar, len - readSoFar)
                if (n < 0) break
                readSoFar += n
            }
            val body = if (readSoFar > 0) String(bodyBytes, 0, readSoFar, Charsets.UTF_8) else ""
            val req = HttpReq(method, rawPath, headers, body)
            val out = client.getOutputStream()
            dispatchHttp(client, req, out)
        } catch (_: Exception) {
            // 单连接异常不影响主监听循环
        } finally {
            runCatching { client.close() }
        }
    }

    private fun dispatchHttp(client: Socket, req: HttpReq, out: OutputStream) {
        val qIdx = req.path.indexOf('?')
        val pathOnly = if (qIdx >= 0) req.path.substring(0, qIdx) else req.path
        val query = if (qIdx >= 0) req.path.substring(qIdx + 1) else ""

        if (req.method == "OPTIONS") {
            writeHttp(out, 204, "text/plain", "")
            return
        }
        if (req.method == "GET" && (pathOnly == "/health" || pathOnly == "/ping")) {
            writeHttp(out, 200, "application/json; charset=utf-8", "{\"ok\":true,\"service\":\"schedule-mcp\",\"version\":\"2.20.0\"}")
            return
        }
        if (req.method == "POST" && (pathOnly == "/mcp" || pathOnly == "/" || pathOnly == "/messages")) {
            if (!authOk(client, headers = req.headers, query = query)) {
                writeHttp(out, 401, "application/json; charset=utf-8", "{\"error\":\"unauthorized: token required for non-local access\"}")
                return
            }
            val ctx = appContext
            val bridge = buildBridge(ctx)
            val (status, respBody) = ZhaoxiLocalMcp.handleBody(req.body, bridge)
            writeHttp(out, status, "application/json; charset=utf-8", respBody)
            return
        }
        if (req.method == "GET" && (pathOnly == "/mcp" || pathOnly == "/")) {
            // MCP 2025-03-26 规范允许不支持服务端主动 SSE 流的服务端对 GET 返回 405
            writeHttp(out, 405, "application/json; charset=utf-8", "{\"jsonrpc\":\"2.0\",\"error\":{\"code\":-32000,\"message\":\"SSE stream not supported; send JSON-RPC via HTTP POST to /mcp\"},\"id\":null}")
            return
        }
        writeHttp(out, 404, "application/json; charset=utf-8", "{\"error\":\"not found\"}")
    }

    private fun authOk(client: Socket, headers: Map<String, String>, query: String): Boolean {
        // 本机回环连接永远免 token
        if (client.inetAddress.isLoopbackAddress) return true
        val ctx = appContext ?: return false
        val expected = token(ctx)
        val auth = headers["authorization"].orEmpty().removePrefix("Bearer ").trim()
        val xAuth = headers["x-auth-token"].orEmpty().trim()
        val qToken = query.split('&').firstOrNull { it.startsWith("token=") }?.substringAfter("token=")?.trim().orEmpty()
        return expected in listOf(auth, xAuth, qToken) && auth + xAuth + qToken != ""
    }

    private fun writeHttp(out: OutputStream, status: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val reason = when (status) {
            200 -> "OK"; 202 -> "Accepted"; 204 -> "No Content"; 401 -> "Unauthorized"; 404 -> "Not Found"; 405 -> "Method Not Allowed"; else -> "OK"
        }
        val head = buildString {
            append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type, Authorization, X-Auth-Token, Mcp-Session-Id, MCP-Protocol-Version\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        out.write(head)
        if (bytes.isNotEmpty()) out.write(bytes)
        out.flush()
    }

    // ---------------------------------------------------------------- Bridge 适配（主线程状态优先，文件落盘兜底）

    private fun buildBridge(ctx: Context?): ZhaoxiLocalMcp.Bridge {
        return object : ZhaoxiLocalMcp.Bridge {
            private fun <T> runOnUi(block: (ZhaoxiLocalMcp.Bridge) -> T): Pair<Boolean, T?> {
                val b = uiBridge ?: return false to null
                if (Looper.myLooper() == Looper.getMainLooper()) return true to block(b)
                var result: T? = null
                val latch = CountDownLatch(1)
                Handler(Looper.getMainLooper()).post {
                    try { result = block(b) } finally { latch.countDown() }
                }
                return try {
                    if (latch.await(6, TimeUnit.SECONDS)) true to result else (false to null)
                } catch (_: Exception) { false to null }
            }

            override fun snapshot(): List<TaskItem> {
                val (ok, res) = runOnUi { it.snapshot() }
                if (ok && res != null) return res
                val c = ctx ?: return emptyList()
                return synchronized(storeLock) { TaskStore.load(c).tasks }
            }

            override fun addDedup(items: List<TaskItem>): Pair<List<TaskItem>, List<TaskItem>> {
                val (ok, res) = runOnUi { it.addDedup(items) }
                if (ok && res != null) return res
                val c = ctx ?: return (emptyList<TaskItem>() to items)
                return synchronized(storeLock) { fallbackAddDedup(c, items) }
            }

            override fun updateAll(updated: List<TaskItem>) {
                val (ok, res) = runOnUi { it.updateAll(updated); true }
                if (ok && res == true) return
                val c = ctx ?: return
                synchronized(storeLock) {
                    val now = System.currentTimeMillis()
                    val map = updated.associateBy { it.id }
                    val data = TaskStore.load(c)
                    TaskStore.save(c, data.copy(tasks = data.tasks.map { t -> map[t.id]?.copy(updatedAt = now) ?: t }))
                }
            }
        }
    }

    private fun fallbackAddDedup(ctx: Context, items: List<TaskItem>): Pair<List<TaskItem>, List<TaskItem>> {
        val data = TaskStore.load(ctx)
        val (added, skipped) = computeDedup(data.tasks, items)
        val now = System.currentTimeMillis()
        if (added.isNotEmpty()) {
            val stamped = added.map { it.copy(updatedAt = now) }
            val saved = data.copy(tasks = data.tasks + stamped)
            TaskStore.save(ctx, saved)
            runCatching { com.zhaoxi.app.widget.TaskListWidgetProvider.refreshAll(ctx) }
            runCatching { com.zhaoxi.app.widget.TodayWidgetProvider.refreshAll(ctx) }
            runCatching { com.zhaoxi.app.widget.FocusHeatmapWidgetProvider.refreshAll(ctx) }
            return stamped to skipped
        }
        return added to skipped
    }

    /** 供 ZhaoxiState 在主线程复用的纯函数式原子去重（与云端合并、日历导入共用 ScheduleDedup 内容槽位判重）。 */
    fun computeDedup(existing: List<TaskItem>, incoming: List<TaskItem>): Pair<List<TaskItem>, List<TaskItem>> {
        // 未完成任务 + 已完成的自动源任务均作判重锚点（已完成的手动任务不阻止用户新安排同名事）；
        // 用跨源判重（含 MCP 与手机日历来源 ≤20 分钟解析容差），防止 Agent 既写手机日历又调 MCP 造成两条。
        val pool = existing.filter { !it.done || com.zhaoxi.app.data.ScheduleDedup.isAutoSyncSource(it) }.toMutableList()
        val added = ArrayList<TaskItem>()
        val skipped = ArrayList<TaskItem>()
        for (it in incoming) {
            if (pool.any { ex -> ex.id != it.id && (com.zhaoxi.app.data.ScheduleDedup.crossSourceDuplicate(ex, it) || (!ex.done && !it.done && com.zhaoxi.app.data.ScheduleDedup.sameSlot(ex, it))) }) {
                skipped.add(it)
            } else {
                pool.add(it); added.add(it)
            }
        }
        return added to skipped
    }
}
