package com.zhaoxi.app.rocket

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * 好友组队「一起升空」纯 JVM 逻辑（零 Android 依赖、零云端、零第三方协议复用）：
 * - 设计目标「尽量减少多设备之间的信息传输，各自设备独立运行」：
 *   仅在起飞前组队大厅阶段通信；成员只需发送一次加入请求，服务器一次响应带回完整编队任务卡；
 *   客人拿到任务卡后立即停止组播/扫描/socket，后续自检、飞行模式守卫、计时与结算全部在本机独立完成。
 * - 采用紧凑 KV 单行编码（UTF-8 URL 编码），一张任务卡约 200–500 字节，可直接写 JVM 单元测试。
 */
object FormationLogic {
    const val PROTOCOL = "zx-formation/1"
    const val API_JOIN = "/api/zxform/v1/join"
    const val API_META = "/api/zxform/v1/meta"
    const val HTTP_PORT_BASE = 48831
    const val HTTP_PORT_MAX = 48836
    const val UDP_GROUP = "239.255.74.31"
    const val UDP_PORT = 48832
    const val MAX_MEMBERS = 12

    data class TeamBeacon(
        val teamId: String,
        val teamName: String,
        val destId: String,
        val destName: String,
        val durationMin: Int,
        val port: Int,
        val hostAlias: String,
        val hostIp: String = "",
        val lastSeenMs: Long = 0L
    )

    data class Manifest(
        val teamId: String,
        val teamName: String,
        val destId: String,
        val destName: String,
        val durationMin: Int,
        val members: List<String>,
        val port: Int
    )

    data class FormationCard(
        val teamId: String,
        val teamName: String,
        val destId: String,
        val destName: String,
        val durationMin: Int,
        val members: List<String>,
        val joinedAtMs: Long
    )

    fun cleanText(s: String, maxLen: Int): String =
        s.filter { it.code >= 32 && it.code != 127 }.replace("~", " ").trim().take(maxLen)

    fun cleanAlias(s: String): String = cleanText(s, 10).ifBlank { "队友" }

    fun isLanIpv4(ip: String): Boolean {
        val s = ip.trim().removePrefix("/").removePrefix("::ffff:")
        val parts = s.split('.')
        if (parts.size != 4) return false
        val n = parts.map { it.toIntOrNull() ?: return false }
        if (n.any { it !in 0..255 }) return false
        return n[0] == 10 || n[0] == 127 || (n[0] == 192 && n[1] == 168) || (n[0] == 172 && n[1] in 16..31) || (n[0] == 169 && n[1] == 254)
    }

    fun encodeKv(fields: Map<String, String>): String =
        fields.entries.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v.replace("\n", " ").replace("\r", " "), "UTF-8")
        }

    fun decodeKv(line: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        if (line.isBlank() || line.length > 8192) return out
        for (seg in line.trim().split("&")) {
            val i = seg.indexOf('=')
            if (i <= 0) continue
            val k = runCatching { URLDecoder.decode(seg.substring(0, i), "UTF-8") }.getOrNull() ?: continue
            val v = runCatching { URLDecoder.decode(seg.substring(i + 1), "UTF-8") }.getOrNull() ?: continue
            if (k.length <= 24) out[k] = v.take(500)
        }
        return out
    }

    /** 成员名单去重合并，最多 MAX_MEMBERS 人（先来先保留，满员后不再追加）。 */
    fun addMember(current: List<String>, alias: String): List<String> {
        val a = cleanAlias(alias)
        if (current.any { it == a }) return current.distinct().take(MAX_MEMBERS)
        if (current.size >= MAX_MEMBERS) return current.take(MAX_MEMBERS)
        return (current + a).distinct().take(MAX_MEMBERS)
    }

    /** 广播信标：不含成员明细，把组播包压到最小以省电省流量。 */
    fun encodeBeacon(m: Manifest): String = encodeKv(
        mapOf(
            "p" to PROTOCOL, "id" to m.teamId, "tn" to m.teamName, "did" to m.destId, "dn" to m.destName,
            "dur" to m.durationMin.toString(), "port" to m.port.toString(), "ha" to (m.members.firstOrNull() ?: "发起人")
        )
    )

    fun parseBeacon(text: String, fromIp: String, nowMs: Long = System.currentTimeMillis()): TeamBeacon? {
        val f = decodeKv(text)
        if (f["p"] != PROTOCOL || !isLanIpv4(fromIp)) return null
        val id = f["id"].orEmpty().take(24)
        val did = f["did"].orEmpty().take(40)
        val dur = f["dur"]?.toIntOrNull() ?: 0
        val port = f["port"]?.toIntOrNull() ?: 0
        if (id.isBlank() || did.isBlank() || dur !in 1..600 || port !in 1024..65535) return null
        return TeamBeacon(
            teamId = id,
            teamName = cleanText(f["tn"].orEmpty(), 20).ifBlank { "好友编队" },
            destId = did,
            destName = cleanText(f["dn"].orEmpty(), 24).ifBlank { "目的地" },
            durationMin = dur,
            port = port,
            hostAlias = cleanAlias(f["ha"] ?: "发起人"),
            hostIp = fromIp,
            lastSeenMs = nowMs
        )
    }

    fun encodeManifest(m: Manifest): String = encodeKv(
        mapOf(
            "p" to PROTOCOL, "id" to m.teamId, "tn" to m.teamName, "did" to m.destId, "dn" to m.destName,
            "dur" to m.durationMin.toString(), "port" to m.port.toString(),
            "m" to m.members.map(::cleanAlias).distinct().take(MAX_MEMBERS).joinToString("~")
        )
    )

    fun parseManifest(text: String): Manifest? {
        val f = decodeKv(text)
        if (f["p"] != PROTOCOL) return null
        val id = f["id"].orEmpty().take(24)
        val did = f["did"].orEmpty().take(40)
        val dur = f["dur"]?.toIntOrNull() ?: 0
        val port = f["port"]?.toIntOrNull() ?: HTTP_PORT_BASE
        if (id.isBlank() || did.isBlank() || dur !in 1..600 || port !in 1024..65535) return null
        val members = f["m"].orEmpty().split("~").map(::cleanAlias).filter { it.isNotBlank() }.distinct().take(MAX_MEMBERS)
        if (members.isEmpty()) return null
        return Manifest(
            teamId = id,
            teamName = cleanText(f["tn"].orEmpty(), 20).ifBlank { "好友编队" },
            destId = did,
            destName = cleanText(f["dn"].orEmpty(), 24).ifBlank { "目的地" },
            durationMin = dur,
            members = members,
            port = port
        )
    }

    fun beaconOf(m: Manifest, hostIp: String): TeamBeacon = TeamBeacon(
        teamId = m.teamId, teamName = m.teamName, destId = m.destId, destName = m.destName,
        durationMin = m.durationMin, port = m.port, hostAlias = m.members.firstOrNull() ?: "发起人", hostIp = hostIp,
        lastSeenMs = System.currentTimeMillis()
    )

    fun toCard(m: Manifest, nowMs: Long = System.currentTimeMillis()): FormationCard =
        FormationCard(m.teamId, m.teamName, m.destId, m.destName, m.durationMin, m.members.distinct().take(MAX_MEMBERS), nowMs)

    fun encodeCard(c: FormationCard): String = encodeKv(
        mapOf(
            "p" to PROTOCOL, "id" to c.teamId, "tn" to c.teamName, "did" to c.destId, "dn" to c.destName,
            "dur" to c.durationMin.toString(), "at" to c.joinedAtMs.toString(), "m" to c.members.joinToString("~")
        )
    )

    fun parseCard(raw: String?): FormationCard? {
        if (raw.isNullOrBlank()) return null
        val f = decodeKv(raw)
        if (f["p"] != PROTOCOL) return null
        val dur = f["dur"]?.toIntOrNull() ?: return null
        val members = f["m"].orEmpty().split("~").map(::cleanAlias).distinct().take(MAX_MEMBERS)
        val id = f["id"].orEmpty().take(24)
        val did = f["did"].orEmpty().take(40)
        if (id.isBlank() || did.isBlank() || dur !in 1..600 || members.isEmpty()) return null
        return FormationCard(
            teamId = id, teamName = cleanText(f["tn"].orEmpty(), 20).ifBlank { "好友编队" },
            destId = did, destName = cleanText(f["dn"].orEmpty(), 24).ifBlank { "目的地" },
            durationMin = dur, members = members, joinedAtMs = f["at"]?.toLongOrNull() ?: 0L
        )
    }

    fun summaryLine(c: FormationCard?): String {
        if (c == null) return ""
        return "好友编队「${c.teamName}」· ${c.members.size} 人：${c.members.joinToString("、")}（各自本机独立航行）"
    }
}
