package com.zhaoxi.app.world

import android.content.Context
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.focus.FocusEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** 房间里的一个人：App 用户与浏览器用户同构，靠 source 区分。 */
data class WorldPeer(
    val name: String,
    val level: Int,
    val minutes: Int,
    val focusing: Boolean,
    val taskTitle: String,
    val source: String = "app",
    val id: String = "",
    val x: Float = 236f,
    val y: Float = 182f,
    val dir: Int = 1,
    val moving: Boolean = false,
    val action: String = "",
    val color: String = "#5B7F8A",
    val scene: String = "TOWN"
)

/** 一次房间快照：给 App 端渲染列表用。 */
data class WorldRoom(
    val world: WorldState? = null,
    val hostName: String,
    val hostFocusing: Boolean,
    val hostRemainSec: Int,
    val hostTotalSec: Int,
    val hostEnforced: Boolean,
    val hostTask: String,
    val participants: List<WorldPeer>
)

/**
 * 局域网「一起专注」World：同一 WiFi / 热点下共学。
 *
 * - 房主开服：内置一个极简 HTTP 服务（不引第三方依赖），端口 8765，占用则顺延；
 * - 浏览器用户直接访问 http://IP:端口/ 就能加入：填昵称、看房主倒计时、自己开一段 25 分钟；
 * - App 用户填 IP:端口 加入，或「加入附近」自动扫描；
 * - 只同步昵称、等级、累计分钟、是否专注与任务标题，不同步事项备注与任何个人内容；
 * - 无鉴权，仅限可信局域网；只接受私有网段地址。
 */
object WorldService {
    private const val DEFAULT_PORT = 8765
    private const val PEER_TIMEOUT_MS = 25_000L

    @Volatile private var server: ServerSocket? = null
    @Volatile private var running = false
    @Volatile private var townHostOwned = false
    private val pool = Executors.newCachedThreadPool()
    private val room = ConcurrentHashMap<String, WorldPeer>()
    private val seen = ConcurrentHashMap<String, Long>()

    /** 实时位置表：key = 玩家设备/会话 id，过期 18 秒自动剔除；所有玩家（App、局域网网页、云端网页）都有独立 NPC。 */
    private val avatars = ConcurrentHashMap<String, WorldPeer>()
    private val avatarSeen = ConcurrentHashMap<String, Long>()
    private const val AVATAR_TIMEOUT_MS = 18_000L

    // v2.20 性能缓存：消除网页心跳每次触发系统日历查询、全量 SharedPreferences JSON 解析与重复编译正则
    private val HEX_COLOR_RE = Regex("^#[0-9A-Fa-f]{6}$")
    private val SCENE_CODE_RE = Regex("[^A-Z_]")
    @Volatile private var cachedBirthdaysJson: JSONArray = JSONArray()
    @Volatile private var cachedBirthdaysAtMs: Long = 0L
    @Volatile private var cachedHostBrief: Triple<String, Int, Int>? = null
    @Volatile private var cachedHostBriefAtMs: Long = 0L
    private val assetTextCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun playerKey(ctx: Context): String {
        val p = ctx.applicationContext.getSharedPreferences("zhaoxi_world_player", Context.MODE_PRIVATE)
        var k = p.getString("device_key", "").orEmpty()
        if (k.length < 8) {
            k = java.util.UUID.randomUUID().toString().replace("-", "").take(20)
            p.edit().putString("device_key", k).apply()
        }
        return k
    }

    /** 共享世界状态：小镇皮肤 / 小朝资料与成长 / 互动记录，由房主合并所有加入者的快照。 */
    @Volatile private var world: WorldState = WorldState.blank()

    /** 服主当前场景投射（场景枚举名、皮肤、坐标、专注倒计时、农田状态等），由服主 App 每秒级发布给局域网网页。 */
    @Volatile private var hostSceneJson: JSONObject = JSONObject()

    fun publishHostScene(json: JSONObject) {
        json.put("ts", System.currentTimeMillis())
        hostSceneJson = json
    }

    /** 只允许私有网段，防止把明文 HTTP 用到公网上。 */
    fun isPrivateHost(host: String): Boolean {
        val h = host.substringBefore(':')
        if (h == "localhost" || h == "127.0.0.1") return true
        val parts = h.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size != 4) return false
        return when {
            parts[0] == 10 -> true
            parts[0] == 192 && parts[1] == 168 -> true
            parts[0] == 172 && parts[1] in 16..31 -> true
            parts[0] == 169 && parts[1] == 254 -> true
            else -> false
        }
    }

    /** 本机在局域网里的 IPv4（排除回环与虚拟网卡）。 */
    fun localIp(): String = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }
            ?.hostAddress
    }.getOrNull().orEmpty()

    fun startHost(context: Context, forTown: Boolean = false): Int {
        if (running) {
            if (forTown) townHostOwned = true
            return server?.localPort ?: 0
        }
        townHostOwned = forTown
        var port = DEFAULT_PORT
        var socket: ServerSocket? = null
        while (port < DEFAULT_PORT + 10) {
            socket = runCatching { ServerSocket(port) }.getOrNull()
            if (socket != null) break
            port++
        }
        if (socket == null) return 0
        server = socket
        running = true
        room.clear()
        seen.clear()
        avatars.clear()
        avatarSeen.clear()
        world = WorldState.blank()
        pool.execute {
            while (running) {
                val client = runCatching { socket.accept() }.getOrNull() ?: continue
                pool.execute { handle(client, context) }
            }
        }
        return port
    }

    fun stopHost() {
        townHostOwned = false
        running = false
        runCatching { server?.close() }
        server = null
        room.clear()
        seen.clear()
        avatars.clear()
        avatarSeen.clear()
        world = WorldState.blank()
    }

    fun isHosting(): Boolean = running
    fun currentPort(): Int = if (running) server?.localPort ?: 0 else 0
    fun isHostingTownRoom(): Boolean = running && townHostOwned

    /** 房主把自己的世界快照合进房间共享状态（每次房间轮询前调用）。 */
    fun seedLocalWorld(snapshot: WorldState) {
        world = WorldState.merge(world, snapshot)
    }

    // ------------------------------------------------------------ HTTP 服务

    private fun handle(client: Socket, context: Context) {
        runCatching {
            client.use { c ->
                val ins = java.io.BufferedInputStream(c.getInputStream())
                val requestLine = readAsciiLine(ins).orEmpty()
                var contentLength = 0L
                var headerCount = 0
                while (headerCount++ < 128) {
                    val line = readAsciiLine(ins) ?: break
                    if (line.isEmpty()) break
                    if (line.lowercase().startsWith("content-length:")) {
                        contentLength = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                    }
                }
                val method = requestLine.substringBefore(' ').uppercase()
                val parts = requestLine.split(" ")
                val path = parts.getOrNull(1).orEmpty()
                val route = path.substringBefore('?')
                val query = parseQuery(path.substringAfter('?', ""))
                c.soTimeout = if (route.startsWith("/api/tools/")) 180_000 else 15_000
                if (method == "OPTIONS") {
                    val head = "HTTP/1.1 204 No Content\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: GET, POST, OPTIONS\r\nAccess-Control-Allow-Headers: *\r\nAccess-Control-Allow-Private-Network: true\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    c.getOutputStream().write(head.toByteArray(Charsets.UTF_8))
                    c.getOutputStream().flush()
                    return
                }
                // 工具集广播与电量扩展端点（自行处理二进制上传/下载与完整响应头）
                if (LanToolsAndBatteryEndpoints.handle(route, query, method, ins, contentLength.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(), context, c.getOutputStream())) return

                val body: String
                val mime: String
                if (route == "/town_map.js" || route == "/online_town.js") {
                    val asset = route.removePrefix("/")
                    body = assetTextCache[asset] ?: runCatching { context.assets.open(asset).bufferedReader(Charsets.UTF_8).use { it.readText() } }.getOrDefault("console.error('missing $asset')").also { assetTextCache[asset] = it }
                    mime = "application/javascript; charset=utf-8"
                } else if (route == "/api/avatar") {
                    val now = System.currentTimeMillis()
                    val nm = (query["name"] ?: "同学").trim().take(16).ifBlank { "同学" }
                    val id = (query["id"] ?: "").filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(40).ifBlank { "web_" + Integer.toHexString(nm.hashCode()) }
                    val x = (query["x"]?.toFloatOrNull() ?: 236f).coerceIn(10f, 1270f)
                    val y = (query["y"]?.toFloatOrNull() ?: 182f).coerceIn(40f, 810f)
                    val dir = if ((query["dir"]?.toIntOrNull() ?: 1) < 0) -1 else 1
                    val color = (query["color"] ?: "#2F8F83").takeIf { HEX_COLOR_RE.matches(it) } ?: "#2F8F83"
                    val source = if (query["source"] == "web") "web" else "app"
                    val sc = (query["scene"] ?: "TOWN").uppercase().replace(SCENE_CODE_RE, "").take(24).ifBlank { "TOWN" }
                    avatars[id] = WorldPeer(
                        name = nm, level = (query["level"]?.toIntOrNull() ?: 1).coerceIn(1, 999),
                        minutes = (query["minutes"]?.toIntOrNull() ?: 0).coerceAtLeast(0),
                        focusing = query["focus"] == "1", taskTitle = (query["task"] ?: "").take(16),
                        source = source, id = id, x = x, y = y, dir = dir,
                        moving = query["moving"] == "1", action = (query["action"] ?: "").take(8), color = color, scene = sc
                    )
                    avatarSeen[id] = now
                    // 同步到旧版自习室成员列表，保证只刷新成员列表的客户端也能看到人
                    room[nm] = avatars[id]!!
                    seen[nm] = now
                    body = JSONObject().apply {
                        put("ok", true); put("ts", now)
                        put("players", avatarsJson(now)); put("birthdays", birthdaysJson(context))
                        put("hostScene", hostSceneJson)
                    }.toString()
                    mime = "application/json; charset=utf-8"
                } else if (route == "/api/world") {
                    if (method == "POST" && contentLength > 0) {
                        val want = contentLength.coerceAtMost(512 * 1024L).toInt()
                        val bytesBuf = ByteArray(want)
                        var read = 0
                        while (read < want) {
                            val n = ins.read(bytesBuf, read, want - read)
                            if (n <= 0) break
                            read += n
                        }
                        val incoming = WorldState.fromJson(String(bytesBuf, 0, read, Charsets.UTF_8))
                        if (incoming != null) world = WorldState.merge(world, incoming)
                    }
                    body = JSONObject().apply { put("ok", true); put("world", world.toJson()) }.toString()
                    mime = "application/json; charset=utf-8"
                } else when (route) {
                    "/", "/index.html" -> { body = ROOM_HTML; mime = "text/html; charset=utf-8" }
                    "/api/ping" -> { body = "{\"ok\":true,\"app\":\"zhaoxi-android-host\",\"avatar\":true}"; mime = "application/json; charset=utf-8" }
                    "/state" -> { body = buildRoomJson(context); mime = "application/json; charset=utf-8" }
                    "/api/join" -> {
                        val name = (query["name"] ?: "同学").trim().take(8).ifBlank { "同学" }
                        val old = room[name]
                        room[name] = (old ?: WorldPeer(name, 1, 0, false, "", "web")).copy(focusing = false, source = "web")
                        seen[name] = System.currentTimeMillis()
                        body = buildRoomJson(context); mime = "application/json; charset=utf-8"
                    }
                    "/api/heartbeat" -> {
                        val name = (query["name"] ?: "同学").trim().take(8).ifBlank { "同学" }
                        val focus = query["focus"] == "1"
                        val old = room[name]
                        room[name] = (old ?: WorldPeer(name, 1, 0, false, "", "web")).copy(
                            focusing = focus,
                            taskTitle = (query["task"] ?: "").take(16),
                            source = "web"
                        )
                        seen[name] = System.currentTimeMillis()
                        if (query["gx"] != null && query["gy"] != null) {
                            val id = "legacy_" + name
                            avatars[id] = WorldPeer(name, 1, 0, focus, (query["task"] ?: "").take(16), "web", id,
                                (query["gx"]?.toFloatOrNull() ?: 236f).coerceIn(10f, 1270f), (query["gy"]?.toFloatOrNull() ?: 182f).coerceIn(40f, 810f))
                            avatarSeen[id] = System.currentTimeMillis()
                        }
                        body = buildRoomJson(context); mime = "application/json; charset=utf-8"
                    }
                    else -> { body = """{"error":"not found"}"""; mime = "application/json; charset=utf-8" }
                }
                val bytes = body.toByteArray(Charsets.UTF_8)
                val header = "HTTP/1.1 200 OK\r\nContent-Type: $mime\r\nContent-Length: ${bytes.size}\r\n" +
                    "Cache-Control: no-store\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: *\r\nAccess-Control-Allow-Methods: GET, POST, OPTIONS\r\nAccess-Control-Allow-Private-Network: true\r\nConnection: close\r\n\r\n"
                c.getOutputStream().write(header.toByteArray(Charsets.UTF_8))
                c.getOutputStream().write(bytes)
                c.getOutputStream().flush()
            }
        }
    }

    /** 逐字节读 ASCII 行（不经字符集解码缓冲，确保紧随其后的二进制上传字节原样保留在流里）。 */
    /** 逐字节读 ASCII 行（不经字符集解码缓冲，确保紧随其后的二进制上传字节原样保留在流里）。 */
    private fun readAsciiLine(ins: java.io.InputStream, maxLen: Int = 8192): String? {
        val sb = StringBuilder()
        var readAny = false
        while (sb.length < maxLen) {
            val b = ins.read()
            if (b < 0) return if (readAny) sb.toString().trimEnd('\r') else null
            readAny = true
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
        }
        return sb.toString()
    }

    private fun parseQuery(q: String): Map<String, String> =
        q.split('&').filter { it.contains('=') }.associate { kv ->
            val k = kv.substringBefore('='); val v = kv.substringAfter('=')
            URLDecoder.decode(k, "UTF-8") to URLDecoder.decode(v, "UTF-8")
        }

    private fun hostBrief(context: Context, now: Long): Triple<String, Int, Int> {
        val c = cachedHostBrief
        if (c != null && now - cachedHostBriefAtMs < 5_000L) return c
        val d = TaskStore.load(context)
        val t = Triple(d.name, d.focus.level, d.focus.minutes)
        cachedHostBrief = t
        cachedHostBriefAtMs = now
        return t
    }

    private fun buildRoomJson(context: Context): String {
        val now = System.currentTimeMillis()
        val brief = hostBrief(context, now)
        seen.entries.removeIf { now - it.value > PEER_TIMEOUT_MS }
        room.keys.retainAll(seen.keys)
        val arr = JSONArray()
        // 房主本人
        arr.put(JSONObject().apply {
            put("name", brief.first)
            put("level", brief.second)
            put("minutes", brief.third)
            put("focusing", FocusEngine.running && !FocusEngine.paused)
            put("task", FocusEngine.taskTitle)
            put("source", "app")
        })
        room.values.sortedBy { it.name }.forEach { p ->
            arr.put(JSONObject().apply {
                put("name", p.name); put("level", p.level); put("minutes", p.minutes)
                put("focusing", p.focusing); put("task", p.taskTitle); put("source", p.source)
                put("x", p.x.toDouble()); put("y", p.y.toDouble()); put("scene", p.scene)
            })
        }
        return JSONObject().apply {
            put("name", brief.first)
            put("level", brief.second)
            put("minutes", brief.third)
            put("ts", now)
            put("focusing", FocusEngine.running && !FocusEngine.paused)
            put("paused", FocusEngine.running && FocusEngine.paused)
            put("remainSec", FocusEngine.remainSec)
            put("totalSec", FocusEngine.totalSec)
            put("enforced", FocusEngine.enforced)
            put("taskTitle", FocusEngine.taskTitle)
            put("world", world.toJson())
            put("hostScene", hostSceneJson)
            put("avatars", avatarsJson(now))
            put("birthdays", birthdaysJson(context))
            put("participants", arr)
        }.toString()
    }

    private fun avatarsJson(now: Long): JSONArray {
        avatarSeen.entries.removeIf { now - it.value > AVATAR_TIMEOUT_MS }
        avatars.keys.retainAll(avatarSeen.keys)
        val arr = JSONArray()
        avatars.values.sortedBy { it.id }.take(80).forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id); put("name", p.name); put("level", p.level); put("minutes", p.minutes)
                put("x", p.x.toDouble()); put("y", p.y.toDouble()); put("dir", p.dir)
                put("moving", p.moving); put("action", p.action); put("color", p.color)
                put("focusing", p.focusing); put("focus", if (p.focusing) 1 else 0); put("task", p.taskTitle); put("source", p.source)
                put("scene", p.scene)
            })
        }
        return arr
    }

    private fun birthdaysJson(context: Context): JSONArray {
        val now = System.currentTimeMillis()
        if (now - cachedBirthdaysAtMs < 60_000L) return cachedBirthdaysJson
        val arr = JSONArray()
        runCatching {
            com.zhaoxi.app.data.DeviceCalendar.birthdaysWithin(context.applicationContext, 3).forEach { b ->
                arr.put(JSONObject().put("name", b.name).put("date", b.date))
            }
        }
        cachedBirthdaysJson = arr
        cachedBirthdaysAtMs = now
        return arr
    }

    /** App 作为加入者向服主上报位置并拉回同房其他小人（过滤掉自己 id）。 */
    suspend fun avatarBeat(
        url: String, id: String, name: String, x: Float, y: Float, dir: Int, moving: Boolean,
        action: String, color: String, focusing: Boolean, level: Int = 1, minutes: Int = 0, source: String = "app",
        scene: String = "TOWN"
    ): Result<List<WorldPeer>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
            val q = "id=${enc(id)}&name=${enc(name)}&x=${x.toInt()}&y=${y.toInt()}&dir=$dir&moving=${if (moving) 1 else 0}" +
                "&action=${enc(action)}&color=${enc(color)}&focus=${if (focusing) 1 else 0}&level=$level&minutes=$minutes&source=$source&scene=${enc(scene)}"
            val text = get("$base/api/avatar?$q")
            parseAvatarArray(JSONObject(text).optJSONArray("players"), id)
        }
    }

    private fun parseAvatarArray(arr: JSONArray?, selfId: String): List<WorldPeer> {
        val out = ArrayList<WorldPeer>()
        if (arr == null) return out
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val pid = o.optString("id", "")
            if (selfId.isNotBlank() && pid == selfId) continue
            val x = o.optDouble("x", 236.0).toFloat()
            val y = o.optDouble("y", 182.0).toFloat()
            out.add(WorldPeer(
                name = o.optString("name", "同学").take(16), level = o.optInt("level", 1), minutes = o.optInt("minutes", 0),
                focusing = o.optBoolean("focusing", o.optInt("focus", 0) == 1), taskTitle = o.optString("task", ""),
                source = o.optString("source", "web"), id = pid, x = x, y = y, dir = o.optInt("dir", 1),
                moving = o.optBoolean("moving", false), action = o.optString("action", ""), color = o.optString("color", "#5B7F8A"),
                scene = o.optString("scene", "TOWN").ifBlank { "TOWN" }
            ))
        }
        return out
    }

    /** 本机开服时：把自己的位置写进内存服并直接读同房玩家（零网络开销）。 */
    fun localAvatarBeat(ctx: Context, id: String, name: String, x: Float, y: Float, dir: Int, moving: Boolean, action: String, color: String, focusing: Boolean, level: Int = 1, minutes: Int = 0, scene: String = "TOWN"): List<WorldPeer> {
        val now = System.currentTimeMillis()
        avatars[id] = WorldPeer(name, level, minutes, focusing, "", "app", id, x, y, dir, moving, action, color, scene)
        avatarSeen[id] = now
        // v2.20：直接在内存表过滤本机之外的玩家，去掉无意义的 对象→JSON→解析 往返
        val staleBefore = now - AVATAR_TIMEOUT_MS
        val out = ArrayList<WorldPeer>(maxOf(0, avatars.size - 1))
        for ((k, peer) in avatars) {
            if (k == id) continue
            val seenAt = avatarSeen[k] ?: 0L
            if (seenAt < staleBefore) continue
            out.add(peer)
        }
        return out
    }

    // ------------------------------------------------------------ App 客户端

    private fun baseUrl(url: String): String {
        val raw = if (url.startsWith("http")) url else "http://$url"
        require(isPrivateHost(raw.removePrefix("http://").substringBefore('/'))) { "只支持局域网地址" }
        return raw.trimEnd('/')
    }

    private fun get(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 4000; readTimeout = 4000
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("HTTP $code")
            text
        } finally {
            conn.disconnect()
        }
    }

    /** App 端加入房间：登记昵称并拉回快照。 */
    suspend fun join(url: String, name: String, focusing: Boolean, task: String): Result<WorldRoom> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = baseUrl(url)
                val enc = java.net.URLEncoder.encode(name, "UTF-8")
                val t = java.net.URLEncoder.encode(task, "UTF-8")
                get("$base/api/heartbeat?name=$enc&focus=${if (focusing) 1 else 0}&task=$t")
                parseRoom(get("$base/api/heartbeat?name=$enc&focus=${if (focusing) 1 else 0}&task=$t"))
            }
        }

    /** 本地开服时直接读内存房间快照。 */
    fun localRoom(context: Context): WorldRoom = parseRoom(buildRoomJson(context))

    /** 把自己的世界快照推给房主，并拿回合并后的结果。 */
    suspend fun pushWorld(url: String, snapshot: WorldState): Result<WorldState> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val payload = snapshot.toJson().toString().toByteArray(Charsets.UTF_8)
            val conn = (URL("$base/api/world").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 4000; readTimeout = 4000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Content-Length", payload.size.toString())
            }
            try {
                conn.outputStream.use { it.write(payload) }
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                WorldState.fromJson(JSONObject(text).optJSONObject("world")?.toString()) ?: snapshot
            } finally { conn.disconnect() }
        }
    }

    /** 加入者轮询房主 /state。 */
    suspend fun fetchRoom(url: String): Result<WorldRoom> = withContext(Dispatchers.IO) {
        runCatching { parseRoom(get(baseUrl(url) + "/state")) }
    }

    private fun parseRoom(text: String): WorldRoom {
        val o = JSONObject(text)
        val list = mutableListOf<WorldPeer>()
        o.optJSONArray("participants")?.let { arr ->
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                list.add(
                    WorldPeer(
                        name = p.optString("name", "朋友"),
                        level = p.optInt("level", 1),
                        minutes = p.optInt("minutes", 0),
                        focusing = p.optBoolean("focusing", false),
                        taskTitle = p.optString("task", ""),
                        source = p.optString("source", "app"),
                        x = p.optDouble("x", 236.0).toFloat(),
                        y = p.optDouble("y", 182.0).toFloat(),
                        scene = p.optString("scene", "TOWN").ifBlank { "TOWN" }
                    )
                )
            }
        }
        return WorldRoom(
            world = o.optJSONObject("world")?.let { WorldState.fromJson(it.toString()) },
            hostName = o.optString("name", "朋友"),
            hostFocusing = o.optBoolean("focusing", false),
            hostRemainSec = o.optInt("remainSec", 0),
            hostTotalSec = o.optInt("totalSec", 0),
            hostEnforced = o.optBoolean("enforced", false),
            hostTask = o.optString("taskTitle", ""),
            participants = list
        )
    }

    /** 从局域网里扫描同一端口上的 World（限时 1.6 秒）。 */
    suspend fun scan(port: Int = DEFAULT_PORT): List<String> = withContext(Dispatchers.IO) {
        val myIp = localIp()
        val prefix = myIp.substringBeforeLast('.', "")
        if (prefix.isBlank()) return@withContext emptyList()
        val hits = mutableListOf<String>()
        (1..254).map { host ->
            Thread {
                val ip = "$prefix.$host"
                if (ip == myIp) return@Thread
                runCatching {
                    val conn = (URL("http://$ip:$port/state").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 220; readTimeout = 220; requestMethod = "GET"
                    }
                    if (conn.responseCode == 200) synchronized(hits) { hits.add("$ip:$port") }
                    conn.disconnect()
                }
            }.apply { isDaemon = true; start() }
        }
        val deadline = System.currentTimeMillis() + 1600
        while (System.currentTimeMillis() < deadline && hits.isEmpty()) Thread.sleep(80)
        hits.toList()
    }

    // ------------------------------------------------------------ 浏览器端页面

    private val ROOM_HTML = """
<!doctype html>
<html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<title>朝夕小镇 · 服主世界</title>
<style>
*{box-sizing:border-box}html,body{margin:0;padding:0;width:100%;height:100%;background:#14231D;color:#14231D;font-family:"Times New Roman","Microsoft YaHei",sans-serif;overflow:hidden}
#zxTownRoot{width:100vw;height:100vh;height:100dvh}
</style></head><body><div id="zxTownRoot"></div>
<script>window.ZX_ONLINE_CONFIG={mode:"lan_page"};</script>
<script src="/town_map.js"></script>
<script src="/online_town.js"></script>
</body></html>
    """.trimIndent()
}
