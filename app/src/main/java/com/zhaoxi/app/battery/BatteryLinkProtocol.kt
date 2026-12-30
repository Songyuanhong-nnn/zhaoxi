package com.zhaoxi.app.battery

import org.json.JSONArray
import org.json.JSONObject
import java.util.zip.CRC32

/**
 * BatteryLink 通信协议 v2 纯 Kotlin 实现（与开源项目 BatteryLink 的 core/BleProtocol.kt、net/LanTransport.kt 对齐）。
 * - BLE 广播帧（Manufacturer ID 0xFFFF，10 字节）：
 *   'B' | ver=2 | deviceType | battery | charging | powerSave | nodeHash(4, big-endian)
 *   nodeHash = CRC32(nodeId)
 * - LAN UDP 9876（JSON，magic="BLNK"）：
 *   包络 {v, magic, t, id, ts}；t ∈ announce / query；announce 携带 h,name,model,os,type,bat,chg,ps,peers[]。
 * - 朝夕自身扩展通道（用于携带电池温度、网页来源等扩展字段，UDP 19876，magic="ZXBAT"）与上述协议并行发送，互不干扰。
 */
object BatteryLinkProtocol {
    const val ADV_COMPANY_ID = 0xFFFF
    const val ADV_MAGIC: Byte = 0x42 // 'B'
    const val ADV_VERSION: Byte = 2
    const val ADV_LEN = 10

    const val LAN_DISCOVERY_PORT = 9876
    const val LAN_MAGIC = "BLNK"
    const val LAN_PROTOCOL_VERSION = 2

    const val ZX_DISCOVERY_PORT = 19876
    const val ZX_MAGIC = "ZXBAT"

    /** 在线判定窗口（与 BatteryLink 60s 直连 / 90s 中继一致并略留缓冲）。 */
    /** 统一 5 分钟更新周期：心跳、自动查询与 UI 自动刷新均按此周期执行。 */
    const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L
    // 在线窗口必须大于 5 分钟刷新周期（允许连续 2 个周期丢包仍保留显示），否则 5 分钟一刷时设备会中途消失
    const val DIRECT_ONLINE_WINDOW_MS = 12 * 60 * 1000L
    const val RELAY_ONLINE_WINDOW_MS = 16 * 60 * 1000L

    const val TYPE_PHONE = 1
    const val TYPE_TABLET = 2
    const val TYPE_LAPTOP = 3
    const val TYPE_BAND = 4
    const val TYPE_WATCH = 5
    const val TYPE_DESKTOP = 6

    fun deviceTypeLabel(type: Int): String = when (type) {
        TYPE_PHONE -> "手机"
        TYPE_TABLET -> "平板"
        TYPE_LAPTOP -> "笔记本"
        TYPE_BAND -> "手环"
        TYPE_WATCH -> "手表"
        TYPE_DESKTOP -> "台式机"
        else -> "智能设备"
    }

    fun nodeHash(nodeId: String): Int {
        val crc = CRC32()
        crc.update(nodeId.toByteArray(Charsets.UTF_8))
        return crc.value.toInt()
    }

    fun encodeAdv(type: Int, battery: Int, charging: Boolean, powerSave: Boolean, nodeHash: Int): ByteArray = byteArrayOf(
        ADV_MAGIC,
        ADV_VERSION,
        type.coerceIn(1, 6).toByte(),
        battery.coerceIn(0, 100).toByte(),
        if (charging) 1 else 0,
        if (powerSave) 1 else 0,
        (nodeHash ushr 24).toByte(),
        (nodeHash ushr 16).toByte(),
        (nodeHash ushr 8).toByte(),
        nodeHash.toByte()
    )

    data class AdvPayload(
        val version: Int,
        val deviceType: Int,
        val batteryLevel: Int,
        val isCharging: Boolean,
        val powerSave: Boolean,
        val nodeHash: Int
    )

    fun decodeAdv(data: ByteArray?): AdvPayload? {
        if (data == null || data.size < ADV_LEN) return null
        if (data[0] != ADV_MAGIC) return null
        val hash = ((data[6].toInt() and 0xFF) shl 24) or
            ((data[7].toInt() and 0xFF) shl 16) or
            ((data[8].toInt() and 0xFF) shl 8) or
            (data[9].toInt() and 0xFF)
        return AdvPayload(
            version = data[1].toInt() and 0xFF,
            deviceType = (data[2].toInt() and 0xFF).coerceIn(0, 6),
            batteryLevel = (data[3].toInt() and 0xFF).coerceIn(0, 100),
            isCharging = data[4].toInt() == 1,
            powerSave = data[5].toInt() == 1,
            nodeHash = hash
        )
    }

    data class RelayPeer(
        val id: String,
        val name: String,
        val model: String,
        val type: Int,
        val bat: Int,
        val chg: Boolean
    )

    data class LanAnnounce(
        val id: String,
        val nodeHash: Int,
        val name: String,
        val model: String,
        val os: String,
        val type: Int,
        val bat: Int,
        val chg: Boolean,
        val ps: Boolean,
        val temp: Float,
        val ts: Long,
        val peers: List<RelayPeer>,
        val magic: String = LAN_MAGIC
    )

    private fun jsonBool(o: JSONObject, key: String, def: Boolean = false): Boolean {
        if (!o.has(key) || o.isNull(key)) return def
        val v = o.opt(key)
        return when (v) {
            is Boolean -> v
            is Number -> v.toInt() != 0
            else -> {
                val s = v.toString().trim().lowercase()
                s == "true" || s == "1"
            }
        }
    }

    fun buildAnnounce(
        nodeId: String, hash: Int, name: String, model: String, os: String, type: Int,
        bat: Int, chg: Boolean, ps: Boolean, temp: Float, peers: List<RelayPeer>, magic: String = LAN_MAGIC
    ): JSONObject = JSONObject().apply {
        put("v", if (magic == LAN_MAGIC) LAN_PROTOCOL_VERSION else 1)
        put("magic", magic)
        put("t", "announce")
        put("h", hash)
        put("id", nodeId)
        put("name", name.take(24))
        put("model", model.take(40))
        put("os", os.take(40))
        put("type", type)
        put("bat", bat.coerceIn(0, 100))
        put("chg", chg)
        put("ps", ps)
        put("temp", temp.toDouble())
        put("ts", System.currentTimeMillis())
        put("peers", JSONArray().apply {
            peers.take(8).forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id); put("name", p.name); put("model", p.model)
                    put("type", p.type); put("bat", p.bat); put("chg", p.chg)
                })
            }
        })
    }

    fun buildQuery(nodeId: String, hash: Int, magic: String = LAN_MAGIC): JSONObject = JSONObject().apply {
        put("v", if (magic == LAN_MAGIC) LAN_PROTOCOL_VERSION else 1)
        put("magic", magic)
        put("t", "query")
        put("id", nodeId)
        put("h", hash)
        put("ts", System.currentTimeMillis())
    }

    /** 解析 announce JSON（支持 BLNK 与 ZXBAT；非 announce 或 magic 不符返回 null）。 */
    fun parseAnnounce(text: String): LanAnnounce? {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val magic = o.optString("magic", "")
        if (magic != LAN_MAGIC && magic != ZX_MAGIC) return null
        if (o.optString("t", "") != "announce") return null
        val id = o.optString("id", "").take(64)
        if (id.isBlank()) return null
        val h = if (o.has("h")) o.optInt("h", nodeHash(id)) else nodeHash(id)
        val type = o.optInt("type", TYPE_PHONE).let { if (it in 1..6) it else TYPE_PHONE }
        val bat = o.optInt("bat", -1).let { if (it in 0..100) it else -1 }
        if (bat < 0) return null
        val rawTs = o.optLong("ts", 0L)
        val ts = when {
            rawTs <= 0L -> System.currentTimeMillis()
            rawTs < 100_000_000_000L -> rawTs * 1000L // 兼容秒级时间戳
            else -> rawTs
        }
        val relay = mutableListOf<RelayPeer>()
        o.optJSONArray("peers")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 8)) {
                val p = arr.optJSONObject(i) ?: continue
                val pid = p.optString("id", "").take(64)
                if (pid.isBlank() || pid == id) continue
                val pbat = p.optInt("bat", -1)
                if (pbat !in 0..100) continue
                relay.add(RelayPeer(pid, p.optString("name", "设备").take(24), p.optString("model", "").take(40), p.optInt("type", 5), pbat, jsonBool(p, "chg", false)))
            }
        }
        return LanAnnounce(
            id = id, nodeHash = h,
            name = o.optString("name", "设备").ifBlank { "设备" }.take(24),
            model = o.optString("model", "").take(40),
            os = o.optString("os", "").take(40),
            type = type, bat = bat, chg = jsonBool(o, "chg", false), ps = jsonBool(o, "ps", false),
            temp = o.optDouble("temp", -1.0).toFloat(), ts = ts, peers = relay, magic = magic
        )
    }
}
