package com.zhaoxi.app.rocket

import android.content.Context
import org.json.JSONObject

/**
 * 标准中国地图离线矢量数据（来源：标准行政区划边界 GeoJSON 离线烘焙至 assets/china_standard_map.json）。
 *
 * 完整包含：全国外轮廓（国境线加粗用）、34 个省级行政区（含台湾省、香港、澳门及全部附属岛屿多边形）、
 * 海南省全部岛屿多边形（含西沙、中沙、南沙群岛至曾母暗沙纬度）、以及标准 10 段南海断续线。
 * 绘制在 App 内自研 Canvas 矢量渲染，不接入任何境外地图瓦片服务。
 */
class ChinaStandardMapData(
    val nationalRings: List<List<Pair<Double, Double>>>,
    val provinces: List<ProvinceShape>,
    val dashedLinePolys: List<List<Pair<Double, Double>>>
) {
    data class ProvinceShape(val name: String, val adcode: String, val rings: List<List<Pair<Double, Double>>>)

    fun provinceByName(name: String): ProvinceShape? = provinces.firstOrNull { it.name == name }

    companion object {
        @Volatile private var cached: ChinaStandardMapData? = null

        fun load(context: Context): ChinaStandardMapData {
            cached?.let { return it }
            val text = context.applicationContext.assets.open("china_standard_map.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parse(text).also { cached = it }
        }

        fun parse(json: String): ChinaStandardMapData {
            val root = JSONObject(json)
            fun parseRings(arr: org.json.JSONArray): List<List<Pair<Double, Double>>> {
                val out = ArrayList<List<Pair<Double, Double>>>()
                for (i in 0 until arr.length()) {
                    val ring = arr.optJSONArray(i) ?: continue
                    val pts = ArrayList<Pair<Double, Double>>()
                    for (j in 0 until ring.length()) {
                        val pt = ring.optJSONArray(j) ?: continue
                        if (pt.length() >= 2) pts.add(pt.optDouble(0) to pt.optDouble(1))
                    }
                    if (pts.size >= 3) out.add(pts)
                }
                return out
            }
            val national = parseRings(root.optJSONArray("nationalOutline") ?: org.json.JSONArray())
            val provs = ArrayList<ProvinceShape>()
            val parr = root.optJSONArray("provinces") ?: org.json.JSONArray()
            for (i in 0 until parr.length()) {
                val o = parr.optJSONObject(i) ?: continue
                provs.add(ProvinceShape(o.optString("name"), o.optString("adcode"), parseRings(o.optJSONArray("rings") ?: org.json.JSONArray())))
            }
            val dash = parseRings(root.optJSONArray("southSeaDashedLine") ?: org.json.JSONArray())
            return ChinaStandardMapData(national, provs, dash)
        }

        /** 南沙群岛主要群岛公开地理位置（lon, lat），用于在附图群岛分布区绘制清晰可辨的岛礁点群。 */
        val nanshaReefs: List<Pair<Double, Double>> = listOf(
            114.37 to 10.38, // 太平岛（郑和群礁）
            112.89 to 9.54,  // 永暑礁
            114.06 to 10.91, // 渚碧礁
            115.53 to 9.91,  // 美济礁
            114.29 to 11.05, // 中业岛
            111.92 to 8.65,  // 南威岛
            114.35 to 11.43, // 南子岛（双子群礁）
            113.72 to 8.65,  // 毕生礁
            116.43 to 9.74,  // 仙宾礁
            115.87 to 9.73,  // 仁爱礁
            115.22 to 10.19  // 五方礁
        )
    }
}
