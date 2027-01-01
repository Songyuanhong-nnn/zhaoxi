package com.zhaoxi.app.rocket

import android.content.Context
import com.zhaoxi.app.data.astro.StarMapMath
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 球面地球仪世界周边国家离线矢量数据（Natural Earth / world-atlas 公共领域边界离线精简烘焙，
 * 存放于 assets/world_neighbors_map.json）。
 *
 * 中国大陆、台湾省、香港、澳门不在此文件中重复填充——全部统一由 [ChinaStandardMapData] 的 34 省精细标准疆域高亮绘制，
 * 保证台湾岛、澎湖、钓鱼岛、海南岛与南沙诸岛完整亮绿且不被邻国底色覆盖。
 */
class WorldNeighborsMapData(val countries: List<CountryShape>) {
    data class CountryShape(val label: String, val rings: List<List<Pair<Double, Double>>>)

    fun containsPoint(country: CountryShape, lon: Double, lat: Double): Boolean =
        containsPointRings(country.rings, lon, lat)

    companion object {
        @Volatile private var cached: WorldNeighborsMapData? = null

        fun load(context: Context): WorldNeighborsMapData {
            cached?.let { return it }
            val text = context.applicationContext.assets.open("world_neighbors_map.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parse(text).also { cached = it }
        }

        fun parse(json: String): WorldNeighborsMapData {
            val root = JSONObject(json)
            val arr = root.optJSONArray("countries") ?: JSONArray()
            val out = ArrayList<CountryShape>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val ra = o.optJSONArray("rings") ?: continue
                val rings = ArrayList<List<Pair<Double, Double>>>()
                for (r in 0 until ra.length()) {
                    val ring = ra.optJSONArray(r) ?: continue
                    val pts = ArrayList<Pair<Double, Double>>()
                    for (p in 0 until ring.length()) {
                        val pt = ring.optJSONArray(p) ?: continue
                        if (pt.length() >= 2) pts.add(pt.optDouble(0) to pt.optDouble(1))
                    }
                    if (pts.size >= 3) rings.add(pts)
                }
                if (rings.isNotEmpty()) out.add(CountryShape(o.optString("label", ""), rings))
            }
            return WorldNeighborsMapData(out)
        }

        fun containsPointRings(rings: List<List<Pair<Double, Double>>>, lon: Double, lat: Double): Boolean {
            var crossings = 0
            for (ring in rings) {
                if (pointInRing(ring, lon, lat)) crossings++
            }
            return crossings % 2 == 1
        }

        private fun pointInRing(ring: List<Pair<Double, Double>>, lon: Double, lat: Double): Boolean {
            var inside = false
            val n = ring.size
            if (n < 3) return false
            for (i in 0 until n) {
                val (x1, y1) = ring[i]
                val (x2, y2) = ring[(i + 1) % n]
                if (kotlin.math.abs(x2 - x1) > 180) continue
                if ((y1 > lat) != (y2 > lat)) {
                    val xCross = (x2 - x1) * (lat - y1) / (y2 - y1) + x1
                    if (lon < xCross) inside = !inside
                }
            }
            return inside
        }

        /** 视线朝向单位向量点积 z（>0 为朝向观察者半球；1 为正对球心）。 */
        fun viewCosine(latDeg: Double, lonDeg: Double, clat: Double, clon: Double): Double {
            val lat = Math.toRadians(latDeg); val lon = Math.toRadians(lonDeg)
            val lat0 = Math.toRadians(clat); val lon0 = Math.toRadians(clon)
            return sin(lat0) * sin(lat) + cos(lat0) * cos(lat) * cos(lon - lon0)
        }

        /**
         * 纯计算：把经纬度折线投影到屏幕圆盘，并在地平线遮挡（背面）或超距跳变（跨 ±180° 经线、极区跳线）处断开子路径。
         * 返回若干段「同处于可见半球且相邻点连续」的屏幕坐标折线，杜绝闭合填充或描边横穿地球正面。
         */
        fun visibleScreenRuns(
            ring: List<Pair<Double, Double>>, centerX: Float, centerY: Float, rEarth: Float, clat: Double, clon: Double
        ): List<List<Pair<Float, Float>>> {
            val out = ArrayList<List<Pair<Float, Float>>>()
            var cur = ArrayList<Pair<Float, Float>>()
            var prevLon: Double? = null
            for ((lon, lat) in ring) {
                val (x, y, vis) = StarMapMath.orthographicProject(lat, lon, clat, clon)
                if (!vis) {
                    if (cur.size >= 2) out.add(cur)
                    cur = ArrayList()
                    prevLon = null
                    continue
                }
                val px = centerX + (x * rEarth).toFloat()
                val py = centerY + (y * rEarth).toFloat()
                val pl = prevLon
                val jumpLon = pl != null && kotlin.math.abs(lon - pl) > 45.0
                val jumpScreen = cur.isNotEmpty() && hypot((px - cur.last().first).toDouble(), (py - cur.last().second).toDouble()) > rEarth * 0.95
                if (jumpLon || jumpScreen) {
                    if (cur.size >= 2) out.add(cur)
                    cur = ArrayList()
                }
                cur.add(Pair(px, py))
                prevLon = lon
            }
            if (cur.size >= 2) out.add(cur)
            return out
        }
    }
}
