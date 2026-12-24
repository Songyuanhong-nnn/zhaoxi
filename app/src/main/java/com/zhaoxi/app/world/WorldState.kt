package com.zhaoxi.app.world

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/** 一条互动记录：k 类型（gift / fish / flower / affinity）、p 对象 id、at 时间戳、by 设备标识。 */
data class WorldEvent(val k: String, val p: String, val at: Long, val by: String)

/** 小镇段：皮肤与场景。 */
data class TownPart(val skin: String = "meadow", val scene: String = "town", val visits: Int = 0)

/** 小朝段：形象、名字、成长值与喂养状态。 */
data class PetPart(
    val form: String = "bun",
    val name: String = "小朝",
    val exp: Int = 0,
    val meals: Int = 0,
    val fedTotal: Int = 0,
    val lastFeed: String = "",
    val lastPetDate: String = ""
)

/** 互动段：好感、送礼、采花、钓鱼与最近 40 条流水。 */
data class RecordPart(
    val affinity: Map<String, Int> = emptyMap(),
    val gifts: Map<String, Int> = emptyMap(),
    val flowers: Map<String, Int> = emptyMap(),
    val fish: Map<String, Int> = emptyMap(),
    val visits: Int = 0,
    val interactions: List<WorldEvent> = emptyList()
)

/**
 * 跨端「世界状态」：网页 / PWA / PC / Android 共用一套合并规则，可重复、可乱序合并且结果一致。
 *
 * - town：整段后写覆盖（先比 rev，再比 ts，最后比 by 字典序，保证两端收敛）；
 * - pet：数值取 max（喂养与成长不会被另一端回退），文本字段取后写者；
 * - record：各类计数逐键取 max，互动流水去重后按时间倒序保留 40 条。
 */
data class WorldState(
    val revTown: Int = 0, val tsTown: Long = 0L, val byTown: String = "",
    val revPet: Int = 0, val tsPet: Long = 0L, val byPet: String = "",
    val revRecord: Int = 0, val tsRecord: Long = 0L, val byRecord: String = "",
    val town: TownPart = TownPart(),
    val pet: PetPart = PetPart(),
    val record: RecordPart = RecordPart()
) {
    val stage: Int get() = stageOf(pet.exp)

    fun withTown(t: TownPart, device: String, now: Long): WorldState =
        copy(town = t, revTown = revTown + 1, tsTown = now, byTown = device)

    fun withPet(p: PetPart, device: String, now: Long): WorldState =
        copy(pet = p.copy(exp = max(0, p.exp), meals = max(0, p.meals), fedTotal = max(0, p.fedTotal)),
            revPet = revPet + 1, tsPet = now, byPet = device)

    fun withRecord(r: RecordPart, device: String, now: Long): WorldState =
        copy(record = r, revRecord = revRecord + 1, tsRecord = now, byRecord = device)

    /** 记录一次互动：写入流水并按类型累加计数。 */
    fun note(kind: String, target: String, device: String, now: Long): WorldState {
        val r = record
        val gifts = r.gifts.toMutableMap()
        val flowers = r.flowers.toMutableMap()
        val fish = r.fish.toMutableMap()
        var visits = r.visits
        when (kind) {
            "gift" -> if (target.isNotBlank()) gifts[target] = (gifts[target] ?: 0) + 1
            "flower" -> flowers["today"] = (flowers["today"] ?: 0) + 1
            "fish" -> if (target.isNotBlank()) fish[target] = (fish[target] ?: 0) + 1
            "visit" -> visits += 1
        }
        val merged = mergeEvents(r.interactions + WorldEvent(kind, target, now, device), emptyList())
        return withRecord(r.copy(gifts = gifts, flowers = flowers, fish = fish,
            visits = visits, interactions = merged), device, now)
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("v", VERSION)
        put("rev", JSONObject().apply {
            put("town", revTown); put("pet", revPet); put("record", revRecord)
        })
        put("ts", JSONObject().apply {
            put("town", tsTown); put("pet", tsPet); put("record", tsRecord)
        })
        put("by", JSONObject().apply {
            put("town", byTown); put("pet", byPet); put("record", byRecord)
        })
        put("town", JSONObject().apply {
            put("skin", town.skin); put("scene", town.scene); put("visits", town.visits)
        })
        put("pet", JSONObject().apply {
            put("form", pet.form); put("name", pet.name); put("exp", pet.exp)
            put("meals", pet.meals); put("fedTotal", pet.fedTotal)
            put("lastFeed", pet.lastFeed); put("lastPetDate", pet.lastPetDate)
            put("stage", stage)
        })
        put("record", JSONObject().apply {
            put("affinity", mapJson(record.affinity))
            put("gifts", mapJson(record.gifts))
            put("flowers", mapJson(record.flowers))
            put("fish", mapJson(record.fish))
            put("visits", record.visits)
            put("interactions", JSONArray().apply {
                record.interactions.take(40).forEach { e ->
                    put(JSONObject().apply { put("k", e.k); put("p", e.p); put("at", e.at); put("by", e.by) })
                }
            })
        })
    }

    companion object {
        const val VERSION = 1
        /** 与网页 world.js 一致的成长阶段门槛。 */
        val STAGE_MIN = intArrayOf(0, 60, 180, 420, 900)
        val SKINS = listOf("meadow", "sakura", "dusk", "snow")
        val FORMS = listOf("bun", "cat", "chick", "puppy", "fox")

        fun stageOf(exp: Int): Int {
            var k = 0
            STAGE_MIN.forEachIndexed { i, m -> if (exp >= m) k = i }
            return k
        }

        fun blank(): WorldState = WorldState()

        private fun mapJson(m: Map<String, Int>): JSONObject = JSONObject().apply {
            m.forEach { (k, v) -> if (v > 0) put(k, v) }
        }

        private fun readMap(o: JSONObject?): Map<String, Int> {
            if (o == null) return emptyMap()
            val out = mutableMapOf<String, Int>()
            o.keys().forEach { k -> val v = o.optInt(k, 0); if (v > 0) out[k] = v }
            return out
        }

        private fun mergeMap(a: Map<String, Int>, b: Map<String, Int>): Map<String, Int> {
            val out = mutableMapOf<String, Int>()
            (a.keys + b.keys).forEach { k ->
                val v = max(a[k] ?: 0, b[k] ?: 0)
                if (v > 0) out[k] = v
            }
            return out
        }

        private fun mergeEvents(a: List<WorldEvent>, b: List<WorldEvent>): List<WorldEvent> {
            val seen = mutableSetOf<String>()
            val out = mutableListOf<WorldEvent>()
            (a + b).forEach { e ->
                if (e.k.isBlank()) return@forEach
                val id = e.k + "|" + e.p + "|" + e.at
                if (!seen.add(id)) return@forEach
                out.add(e)
            }
            return out.sortedByDescending { it.at }.take(40)
        }

        private fun score(rev: Int, ts: Long): Long = rev.toLong() * 1_000_000_000_000L + ts

        /** 后写者判定：rev 大者胜；同 rev 比 ts；再同比 by 字典序，保证两端合并结果一致。 */
        private fun newer(a: WorldState, b: WorldState, section: String): WorldState {
            val (ra, ta, ba) = when (section) {
                "town" -> Triple(a.revTown, a.tsTown, a.byTown)
                "pet" -> Triple(a.revPet, a.tsPet, a.byPet)
                else -> Triple(a.revRecord, a.tsRecord, a.byRecord)
            }
            val (rb, tb, bb) = when (section) {
                "town" -> Triple(b.revTown, b.tsTown, b.byTown)
                "pet" -> Triple(b.revPet, b.tsPet, b.byPet)
                else -> Triple(b.revRecord, b.tsRecord, b.byRecord)
            }
            val sa = score(ra, ta)
            val sb = score(rb, tb)
            if (sa != sb) return if (sa > sb) a else b
            return if (ba >= bb) a else b
        }

        fun merge(a: WorldState, b: WorldState): WorldState {
            val tw = newer(a, b, "town")
            val pw = newer(a, b, "pet")
            val rw = newer(a, b, "record")
            return WorldState(
                revTown = max(a.revTown, b.revTown), tsTown = max(a.tsTown, b.tsTown), byTown = tw.byTown,
                revPet = max(a.revPet, b.revPet), tsPet = max(a.tsPet, b.tsPet), byPet = pw.byPet,
                revRecord = max(a.revRecord, b.revRecord), tsRecord = max(a.tsRecord, b.tsRecord), byRecord = rw.byRecord,
                town = tw.town.copy(visits = max(a.town.visits, b.town.visits)),
                pet = pw.pet.copy(
                    exp = max(a.pet.exp, b.pet.exp),
                    meals = max(a.pet.meals, b.pet.meals),
                    fedTotal = max(a.pet.fedTotal, b.pet.fedTotal)
                ),
                record = RecordPart(
                    affinity = mergeMap(a.record.affinity, b.record.affinity),
                    gifts = mergeMap(a.record.gifts, b.record.gifts),
                    flowers = mergeMap(a.record.flowers, b.record.flowers),
                    fish = mergeMap(a.record.fish, b.record.fish),
                    visits = max(a.record.visits, b.record.visits),
                    interactions = mergeEvents(a.record.interactions, b.record.interactions)
                )
            )
        }

        fun fromJson(raw: String?): WorldState? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val o = JSONObject(raw)
                val rev = o.optJSONObject("rev")
                val ts = o.optJSONObject("ts")
                val by = o.optJSONObject("by")
                val t = o.optJSONObject("town")
                val p = o.optJSONObject("pet")
                val r = o.optJSONObject("record")
                val events = mutableListOf<WorldEvent>()
                r?.optJSONArray("interactions")?.let { arr ->
                    for (i in 0 until min(arr.length(), 60)) {
                        val e = arr.optJSONObject(i) ?: continue
                        events.add(WorldEvent(e.optString("k", ""), e.optString("p", ""), e.optLong("at", 0L), e.optString("by", "")))
                    }
                }
                WorldState(
                    revTown = rev?.optInt("town", 0) ?: 0,
                    tsTown = ts?.optLong("town", 0L) ?: 0L,
                    byTown = by?.optString("town", "") ?: "",
                    revPet = rev?.optInt("pet", 0) ?: 0,
                    tsPet = ts?.optLong("pet", 0L) ?: 0L,
                    byPet = by?.optString("pet", "") ?: "",
                    revRecord = rev?.optInt("record", 0) ?: 0,
                    tsRecord = ts?.optLong("record", 0L) ?: 0L,
                    byRecord = by?.optString("record", "") ?: "",
                    town = TownPart(
                        skin = t?.optString("skin", "meadow") ?: "meadow",
                        scene = t?.optString("scene", "town") ?: "town",
                        visits = t?.optInt("visits", 0) ?: 0
                    ),
                    pet = PetPart(
                        form = p?.optString("form", "bun") ?: "bun",
                        name = p?.optString("name", "小朝") ?: "小朝",
                        exp = max(0, p?.optInt("exp", 0) ?: 0),
                        meals = max(0, p?.optInt("meals", 0) ?: 0),
                        fedTotal = max(0, p?.optInt("fedTotal", 0) ?: 0),
                        lastFeed = p?.optString("lastFeed", "") ?: "",
                        lastPetDate = p?.optString("lastPetDate", "") ?: ""
                    ),
                    record = RecordPart(
                        affinity = readMap(r?.optJSONObject("affinity")),
                        gifts = readMap(r?.optJSONObject("gifts")),
                        flowers = readMap(r?.optJSONObject("flowers")),
                        fish = readMap(r?.optJSONObject("fish")),
                        visits = r?.optInt("visits", 0) ?: 0,
                        interactions = mergeEvents(events, emptyList())
                    )
                )
            }.getOrNull()
        }
    }
}
