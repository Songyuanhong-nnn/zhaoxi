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
    val source: String = "app"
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
    private val pool = Executors.newCachedThreadPool()
    private val room = ConcurrentHashMap<String, WorldPeer>()
    private val seen = ConcurrentHashMap<String, Long>()

    /** 共享世界状态：小镇皮肤 / 小朝资料与成长 / 互动记录，由房主合并所有加入者的快照。 */
    @Volatile private var world: WorldState = WorldState.blank()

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

    fun startHost(context: Context): Int {
        if (running) return server?.localPort ?: 0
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
        running = false
        runCatching { server?.close() }
        server = null
        room.clear()
        seen.clear()
        world = WorldState.blank()
    }

    fun isHosting(): Boolean = running

    /** 房主把自己的世界快照合进房间共享状态（每次房间轮询前调用）。 */
    fun seedLocalWorld(snapshot: WorldState) {
        world = WorldState.merge(world, snapshot)
    }

    // ------------------------------------------------------------ HTTP 服务

    private fun handle(client: Socket, context: Context) {
        runCatching {
            client.use { c ->
                c.soTimeout = 5000
                val reader = BufferedReader(InputStreamReader(c.getInputStream()))
                val requestLine = reader.readLine().orEmpty()
                var contentLength = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.lowercase().startsWith("content-length:")) {
                        contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                    }
                }
                val method = requestLine.substringBefore(' ').uppercase()
                val parts = requestLine.split(" ")
                val path = parts.getOrNull(1).orEmpty()
                val route = path.substringBefore('?')
                val query = parseQuery(path.substringAfter('?', ""))

                val body: String
                val mime: String
                if (route == "/api/world") {
                    if (method == "POST" && contentLength > 0) {
                        val buf = CharArray(contentLength.coerceAtMost(512 * 1024))
                        var read = 0
                        while (read < buf.size) {
                            val n = reader.read(buf, read, buf.size - read)
                            if (n <= 0) break
                            read += n
                        }
                        val incoming = WorldState.fromJson(String(buf, 0, read))
                        if (incoming != null) world = WorldState.merge(world, incoming)
                    }
                    body = JSONObject().apply { put("ok", true); put("world", world.toJson()) }.toString()
                    mime = "application/json; charset=utf-8"
                } else when (route) {
                    "/", "/index.html" -> { body = ROOM_HTML; mime = "text/html; charset=utf-8" }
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
                        body = buildRoomJson(context); mime = "application/json; charset=utf-8"
                    }
                    else -> { body = """{"error":"not found"}"""; mime = "application/json; charset=utf-8" }
                }
                val bytes = body.toByteArray(Charsets.UTF_8)
                val header = "HTTP/1.1 200 OK\r\nContent-Type: $mime\r\nContent-Length: ${bytes.size}\r\n" +
                    "Cache-Control: no-store\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n"
                c.getOutputStream().write(header.toByteArray(Charsets.UTF_8))
                c.getOutputStream().write(bytes)
                c.getOutputStream().flush()
            }
        }
    }

    private fun parseQuery(q: String): Map<String, String> =
        q.split('&').filter { it.contains('=') }.associate { kv ->
            val k = kv.substringBefore('='); val v = kv.substringAfter('=')
            URLDecoder.decode(k, "UTF-8") to URLDecoder.decode(v, "UTF-8")
        }

    private fun buildRoomJson(context: Context): String {
        val data = TaskStore.load(context)
        val now = System.currentTimeMillis()
        seen.entries.removeIf { now - it.value > PEER_TIMEOUT_MS }
        room.keys.retainAll(seen.keys)
        val arr = JSONArray()
        // 房主本人
        arr.put(JSONObject().apply {
            put("name", data.name)
            put("level", data.focus.level)
            put("minutes", data.focus.minutes)
            put("focusing", FocusEngine.running && !FocusEngine.paused)
            put("task", FocusEngine.taskTitle)
            put("source", "app")
        })
        room.values.sortedBy { it.name }.forEach { p ->
            arr.put(JSONObject().apply {
                put("name", p.name); put("level", p.level); put("minutes", p.minutes)
                put("focusing", p.focusing); put("task", p.taskTitle); put("source", p.source)
            })
        }
        return JSONObject().apply {
            put("name", data.name)
            put("level", data.focus.level)
            put("minutes", data.focus.minutes)
            put("ts", now)
            put("focusing", FocusEngine.running && !FocusEngine.paused)
            put("paused", FocusEngine.running && FocusEngine.paused)
            put("remainSec", FocusEngine.remainSec)
            put("totalSec", FocusEngine.totalSec)
            put("enforced", FocusEngine.enforced)
            put("taskTitle", FocusEngine.taskTitle)
            put("world", world.toJson())
            put("participants", arr)
        }.toString()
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
                        source = p.optString("source", "app")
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
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>朝夕 · 局域网自习室</title>
<style>
*{box-sizing:border-box}
body{margin:0;background:#F7F4EC;color:#14231D;font-family:"Times New Roman","Microsoft YaHei",sans-serif;padding:18px}
.wrap{max-width:560px;margin:0 auto}
.k{font-size:11px;letter-spacing:.14em;color:#6C7A74}
h1{font-size:28px;line-height:1.2;margin:6px 0 4px}
h1 mark{background:#DDF26B;padding:0 6px;border-radius:5px}
.card{background:#FFFDF7;border:1px solid #E4DECF;border-radius:22px;padding:16px;margin-top:14px}
.clock{font-size:54px;font-weight:800;line-height:1;color:#14231D}
.row{display:flex;gap:8px;align-items:center;flex-wrap:wrap}
input{flex:1;min-width:120px;border:1px solid #E4DECF;border-radius:14px;padding:10px 12px;font-size:14px;background:#F7F4EC;color:#14231D}
button{border:0;border-radius:999px;padding:10px 16px;font-size:13px;font-weight:700;cursor:pointer;background:#14231D;color:#fff}
button.lime{background:#DDF26B;color:#14231D}
button.ghost{background:#EFEAD9;color:#14231D}
.bar{height:8px;border-radius:99px;background:#EFEAD9;overflow:hidden;margin-top:10px}
.bar i{display:block;height:100%;background:#FF6B4A;width:0}
ul{list-style:none;padding:0;margin:8px 0 0}
li{display:flex;align-items:center;gap:8px;padding:8px 0;border-top:1px dashed #E4DECF;font-size:13px}
li:first-child{border-top:0}
.av{width:28px;height:28px;border-radius:50%;background:#EFEAD9;display:grid;place-items:center;font-weight:700;font-size:12px;flex:none}
.tag{margin-left:auto;font-size:10.5px;font-weight:700;padding:3px 8px;border-radius:99px;background:#EFEAD9;color:#4A5A54}
.tag.on{background:#DDF26B;color:#14231D}
.note{font-size:11.5px;color:#8A948F;line-height:1.65;margin-top:10px}
</style></head><body><div class="wrap">
<div class="k">ZHAOXI · LAN STUDY ROOM</div>
<h1>一起专注，<mark>在同一张桌上</mark></h1>
<div class="card">
  <div class="row"><input id="name" maxlength="8" placeholder="输入你的昵称"><button onclick="join()">加入</button></div>
  <div class="note">同一 WiFi 或热点下打开本页即可加入；只显示昵称、等级与是否在专注，不同步你的任何事项内容。</div>
</div>
<div class="card">
  <div class="k">房主专注倒计时</div>
  <div class="clock" id="clock">--:--</div>
  <div class="bar"><i id="bar"></i></div>
  <div class="note" id="hostline">等待房主开始专注…</div>
</div>
<div class="card">
  <div class="row">
    <strong style="flex:1">自习室伙伴</strong>
    <button id="me" class="lime" onclick="toggleFocus()">我也专注 25 分钟</button>
  </div>
  <ul id="list"></ul>
</div>
<div class="note">本页面由朝夕 App 在本机提供，关闭 App 内的「一起专注」后地址即失效。</div>
</div>
<script>
var me={name:localStorage.getItem('zx_name')||'',focus:false,left:0,timer:null};
function join(){var n=document.getElementById('name').value.trim();if(!n){alert('先填昵称');return}me.name=n;localStorage.setItem('zx_name',n);beat();}
function beat(){if(!me.name)return;fetch('/api/heartbeat?name='+encodeURIComponent(me.name)+'&focus='+(me.focus?1:0)+'&task='+(me.focus?'网页自习':'')).then(r=>r.json()).then(render).catch(function(){});}
function toggleFocus(){if(!me.name){var n=document.getElementById('name').value.trim();if(!n){alert('先填昵称');return}join();}me.focus=!me.focus;me.left=me.focus?1500:0;var b=document.getElementById('me');b.textContent=me.focus?'停止我的专注':'我也专注 25 分钟';b.className=me.focus?'ghost':'lime';if(me.focus){if(me.timer)clearInterval(me.timer);me.timer=setInterval(function(){if(!me.focus)return;me.left--;if(me.left<=0){me.focus=false;me.left=0;clearInterval(me.timer);b.textContent='我也专注 25 分钟';b.className='lime';beat();}},1000);}beat();}
function render(d){
  var c=document.getElementById('clock'),bar=document.getElementById('bar'),hl=document.getElementById('hostline');
  if(d.focusing||d.paused){var s=Math.max(0,d.remainSec);c.textContent=String(Math.floor(s/60)).padStart(2,'0')+':'+String(s%60).padStart(2,'0');bar.style.width=(d.totalSec?Math.round((1-s/d.totalSec)*100):0)+'%';hl.textContent=(d.name||'房主')+' · '+(d.taskTitle||'自由专注')+(d.enforced?' · 强制模式':' · 普通模式');}else{c.textContent='--:--';bar.style.width='0';hl.textContent='房主暂时没在专注，你可以先开始自己的 25 分钟。';}
  var ul=document.getElementById('list');ul.innerHTML='';
  (d.participants||[]).forEach(function(p){var li=document.createElement('li');var av=document.createElement('div');av.className='av';av.textContent=(p.name||'?').slice(0,1);var nm=document.createElement('div');nm.innerHTML='<b>'+escapeHtml(p.name)+'</b><div style="font-size:11px;color:#8A948F">Lv.'+p.level+' · 累计 '+p.minutes+' 分钟</div>';var tg=document.createElement('span');tg.className='tag'+(p.focusing?' on':'');tg.textContent=p.focusing?'专注中':(p.source==='web'?'网页在线':'在线');li.appendChild(av);li.appendChild(nm);li.appendChild(tg);ul.appendChild(li);});
}
function escapeHtml(s){return String(s||'').replace(/[&<>"]/g,function(c){return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]});}
document.getElementById('name').value=me.name;
setInterval(beat,3000);beat();
</script></body></html>
    """.trimIndent()
}
