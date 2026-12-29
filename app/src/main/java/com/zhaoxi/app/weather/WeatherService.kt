package com.zhaoxi.app.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 天气与穿搭建议（Open-Meteo，无需 API Key）。
 *
 * 输出三件事：
 *  1. 今天穿什么：按当前温度与体感给出衣物组合
 *  2. 要不要带伞：按当天降水概率与时段给出结论
 *  3. 穿搭建议：温差、风力、紫外线三条要点
 */
data class WeatherNow(
    val temp: Int,
    val feels: Int,
    val humidity: Int,
    val wind: Int,
    val code: Int,
    val text: String,
    val icon: String
)

data class WeatherDay(
    val date: LocalDate,
    val max: Int,
    val min: Int,
    val code: Int,
    val text: String,
    val rainProb: Int,
    val uv: Int
)

/** 逐小时物理量（用于坐垫露点/结霜/残雪模型；time 为当地时间 yyyy-MM-ddTHH:mm）。 */
data class HourlyPoint(
    val time: String,
    val temp: Double,
    val hum: Int,
    val dew: Double,       // 露点 ℃；999.0 表示缺失由温度湿度重算
    val precip: Double,    // mm
    val snow: Double,      // cm
    val cloud: Int,        // 云量 %
    val windKmh: Double,
    val code: Int
)

data class WeatherBundle(
    val city: String,
    val now: WeatherNow,
    val today: WeatherDay,
    val tomorrow: WeatherDay?,
    val hours: List<Pair<String, Int>>,   // 逐小时 (HH:mm, 温度)
    val rainWindow: String?,              // 如 "14–18 点"
    /** 今天逐小时最大相对湿度（%），用来判断坐垫是否返潮 */
    val todayMaxHumidity: Int = 0,
    /** 今天累计降水量（mm） */
    val todayPrecipMm: Double = 0.0,
    /** 当前露点（℃），由温度与湿度按 Magnus 公式算出 */
    val dewPoint: Int = 0,
    /** 连续逐小时数据（未来约 36 小时），供露水/结霜/残雪物理模型使用 */
    val hourly: List<HourlyPoint> = emptyList(),
    /** 高德官方实况天气文字（如 晴/雾/小雪）与今晚天气文字（如 小雪转阴） */
    val amapLiveText: String = "",
    val amapNightText: String = "",
    /** 行政区划编码（国内区县 6 位，天气精确到区县） */
    val adcode: String = ""
)

data class OutfitAdvice(
    val headline: String,      // 今天穿什么
    val layers: List<String>,  // 上装 / 下装 / 配件
    val umbrella: String,      // 是否带伞
    val umbrellaNeeded: Boolean,
    val tips: List<String>     // 穿搭建议要点
)

/** 城市信息：支持国内外；label 用于界面显示（国外带国家）。 */
data class CityInfo(
    val name: String,
    val country: String = "",
    val admin1: String = "",
    val timezone: String = "",
    val lat: Double,
    val lon: Double,
    val district: String = "",
    val adcode: String = "",
    val subName: String = ""
) {
    private fun shortAdmin(s: String): String = s.replace(Regex("(?:省|市|自治区|壮族自治区|回族自治区|维吾尔自治区)$"), "").trim()
    val label: String
        get() {
            val prov = admin1.trim()
            val sameProv = prov.isBlank() || prov == name || name.startsWith(prov) || prov.startsWith(name)
            val dt = district.trim()
            if (country.isBlank() || country == "中国") {
                if (dt.isNotBlank() && dt != name) return name + " · " + dt
                return name + (if (sameProv || prov.isBlank()) "" else " · " + prov)
            }
            return when {
                country != name && !sameProv -> name + " · " + prov + " · " + country
                country != name -> name + " · " + country
                !sameProv -> name + " · " + prov
                else -> name
            }
        }

    /** 搜索结果列表展示用的完整路径（含省市区与具体 POI/街道），方便区分同名地点。 */
    val fullLabel: String
        get() {
            val parts = mutableListOf<String>()
            if (admin1.isNotBlank() && admin1 != name) parts.add(admin1)
            if (name.isNotBlank()) parts.add(name)
            if (district.isNotBlank() && district != name && district != admin1) parts.add(district)
            if (subName.isNotBlank() && subName != district && subName != name) parts.add(subName)
            return parts.joinToString(" · ").ifBlank { label }
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name); put("country", country); put("admin1", admin1); put("district", district)
        put("timezone", timezone); put("lat", lat); put("lon", lon)
        put("adcode", adcode); put("subName", subName)
    }

    companion object {
        fun fromJson(o: JSONObject?): CityInfo? {
            if (o == null) return null
            val n = o.optString("name", "")
            if (n.isBlank()) return null
            return CityInfo(
                name = n,
                country = o.optString("country", ""),
                admin1 = o.optString("admin1", ""),
                timezone = o.optString("timezone", ""),
                lat = o.optDouble("lat", 33.59),
                lon = o.optDouble("lon", 119.02),
                district = o.optString("district", ""),
                adcode = o.optString("adcode", ""),
                subName = o.optString("subName", "")
            )
        }
    }
}

/** 高德行政区划节点（用于省→市→区县逐级选择）。 */
data class DistItem(val name: String, val adcode: String, val level: String, val lat: Double, val lon: Double)

enum class CushionLevel { DRY, SLIGHT, DAMP }

data class CushionAdvice(
    val level: CushionLevel,
    val score: Int,        // 0–100 返潮指数
    val title: String,     // 坐垫会返潮 / 清晨露水 / 结霜 / 残雪 / 干爽
    val detail: String,    // 判据与建议
    val advice: String,    // 一句话做法
    val kind: String = "rain",      // dry / dew / frost / snow / snowmelt / rain / humid
    val gear: String = "",          // 给用户的明确装备结论：不用带 / 带纸巾 / 带小抹布 / 掸雪+抹布
    val windowLabel: String = ""    // 风险时段（如 清晨 / 今夜至明早）
)

object WeatherService {
    private const val CACHE_PREFS = "zhaoxi_weather"
    private const val CACHE_KEY = "bundle_json"
    private const val CACHE_TS = "bundle_ts"
    private const val CITY_KEY = "city"
    private const val LAT_KEY = "lat"
    private const val LON_KEY = "lon"
    private const val CACHE_TTL_MIN = 45

    // 常见城市坐标（够用即可；找不到时回退到 IP 定位）
    private val CITIES = mapOf(
        "南京" to (32.06 to 118.80), "苏州" to (31.30 to 120.58),
        "无锡" to (31.57 to 120.30), "常州" to (31.81 to 119.97), "扬州" to (32.39 to 119.41),
        "徐州" to (34.26 to 117.18), "南通" to (31.98 to 120.89), "盐城" to (33.35 to 120.16),
        "连云港" to (34.60 to 119.22), "宿迁" to (33.96 to 118.28), "泰州" to (32.46 to 119.92),
        "镇江" to (32.19 to 119.42), "北京" to (39.90 to 116.41), "上海" to (31.23 to 121.47),
        "广州" to (23.13 to 113.26), "深圳" to (22.54 to 114.06), "杭州" to (30.27 to 120.16),
        "成都" to (30.57 to 104.07), "武汉" to (30.59 to 114.31), "西安" to (34.34 to 108.94),
        "天津" to (39.13 to 117.20), "重庆" to (29.56 to 106.55), "长沙" to (28.23 to 112.94),
        "郑州" to (34.75 to 113.63), "济南" to (36.65 to 117.12), "青岛" to (36.07 to 120.38),
        "合肥" to (31.82 to 117.23), "福州" to (26.07 to 119.30), "厦门" to (24.48 to 118.09),
        "南昌" to (28.68 to 115.86), "昆明" to (25.04 to 102.72), "贵阳" to (26.65 to 106.63),
        "南宁" to (22.82 to 108.32), "海口" to (20.04 to 110.20), "沈阳" to (41.81 to 123.43),
        "长春" to (43.82 to 125.32), "哈尔滨" to (45.80 to 126.53), "石家庄" to (38.04 to 114.51),
        "太原" to (37.87 to 112.55), "兰州" to (36.06 to 103.83), "银川" to (38.49 to 106.23),
        "西宁" to (36.62 to 101.78), "乌鲁木齐" to (43.83 to 87.62), "拉萨" to (29.65 to 91.14),
        "呼和浩特" to (40.84 to 111.75), "大连" to (38.91 to 121.61), "宁波" to (29.87 to 121.55)
    )

    private const val CITY_JSON = "city_json"

    fun savedCityInfo(context: android.content.Context): CityInfo {
        val prefs = context.getSharedPreferences(CACHE_PREFS, android.content.Context.MODE_PRIVATE)
        val raw = prefs.getString(CITY_JSON, null)
        val parsed = runCatching { CityInfo.fromJson(JSONObject(raw ?: "")) }.getOrNull()
        if (parsed != null) return parsed
        val hasSaved = prefs.contains(CITY_JSON) || prefs.contains(CITY_KEY)
        val name = prefs.getString(CITY_KEY, if (hasSaved) "淮安" else "").orEmpty()
        val lat = prefs.getString(LAT_KEY, null)?.toDoubleOrNull() ?: CITIES[name]?.first ?: 33.59
        val lon = prefs.getString(LON_KEY, null)?.toDoubleOrNull() ?: CITIES[name]?.second ?: 119.02
        // 修复旧版兜底把 admin1 写死成「北京」的 bug：未知省份留空由逆地理编码补全，绝不硬写北京
        return CityInfo(name = name, admin1 = "", country = "中国", timezone = "Asia/Shanghai", lat = lat, lon = lon)
    }

    fun savedCity(context: android.content.Context): String = savedCityInfo(context).name

    fun saveCityInfo(context: android.content.Context, info: CityInfo, manual: Boolean? = null, source: String? = null) {
        val e = context.getSharedPreferences(CACHE_PREFS, android.content.Context.MODE_PRIVATE).edit()
            .putString(CITY_JSON, info.toJson().toString())
            .putString(CITY_KEY, info.name)
            .putString(LAT_KEY, info.lat.toString())
            .putString(LON_KEY, info.lon.toString())
        if (manual != null) e.putBoolean("manual_city", manual)
        if (source != null) e.putString("city_source", source)
        else if (manual == true) e.putString("city_source", "manual")
        e.apply()
    }

    fun markManualCity(context: android.content.Context, manual: Boolean = true) {
        context.getSharedPreferences(CACHE_PREFS, android.content.Context.MODE_PRIVATE).edit().putBoolean("manual_city", manual).apply()
    }

    fun isManualCity(context: android.content.Context): Boolean =
        context.getSharedPreferences(CACHE_PREFS, android.content.Context.MODE_PRIVATE).getBoolean("manual_city", false)

    private const val CLOUD_SHARECODE = "2D3TVCPQPK"

    /** 通过朝夕云端调用高德（Key 只在云端 .env，客户端只带公开 sharecode 与 publishableKey）。 */
    private fun cloudGet(path: String, timeoutMs: Int = 6500): String? = runCatching {
        val u = com.zhaoxi.app.sync.CloudAuth.cloudBaseUrl().trimEnd('/') + path + (if ("?" in path) "&" else "?") + "sharecode=" + CLOUD_SHARECODE
        val conn = (URL(u).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = minOf(timeoutMs, 4000); readTimeout = timeoutMs
            setRequestProperty("Accept", "application/json")
            setRequestProperty("x-wb-webapp-access-key", com.zhaoxi.app.sync.CloudAuth.publishableKey())
        }
        try {
            val code = conn.responseCode
            val s = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: return null
            if (code !in 200..299) return null else s
        } finally { conn.disconnect() }
    }.getOrNull()

    private fun httpGet(u: String, timeout: Int = 8000): String? = runCatching {
        val conn = (URL(u).openConnection() as HttpURLConnection).apply {
            connectTimeout = minOf(timeout, 3500); readTimeout = 4200
            setRequestProperty("User-Agent", "ZhaoxiWeather/2.14 (Android)")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { conn.disconnect() }
    }.getOrNull()

    private fun jsonStrOrNull(o: JSONObject?, key: String): String {
        if (o == null || !o.has(key) || o.isNull(key)) return ""
        val v = o.opt(key)
        return when (v) {
            is String -> v.trim()
            is org.json.JSONArray -> if (v.length() > 0) v.optString(0, "").trim() else ""
            else -> v?.toString()?.trim().orEmpty()
        }
    }

    /** 经纬度逆地理编码：高德 regeo（有 Key 时精确到区）→ Nominatim → Android Geocoder，返回真实省市区。 */
    suspend fun reverseGeocode(context: android.content.Context, lat: Double, lon: Double): CityInfo? = withContext(Dispatchers.IO) {
        cloudGet("/api/weather/regeo?location=$lon,$lat")?.let { raw ->
            val o = runCatching { JSONObject(raw) }.getOrNull()
            if (o?.optBoolean("ok", false) == true) {
                cityFromCloudJson(o.optJSONObject("city"), fallbackLat = lat, fallbackLon = lon)?.let { return@withContext it }
            }
        }
        // Nominatim 逆编码
        httpGet("https://nominatim.openstreetmap.org/reverse?lat=$lat&lon=$lon&format=json&zoom=14&accept-language=zh-CN&namedetails=1")?.let { t ->
            val o = runCatching { JSONObject(t) }.getOrNull()
            val ad = o?.optJSONObject("address")
            if (ad != null) {
                val nd = o.optJSONObject("namedetails")
                fun pickZh(vararg keys: String): String {
                    for (k in keys) {
                        val v = ad.optString(k, "").trim()
                        if (v.isNotBlank() && v.any { it in '\u4e00'..'\u9fa5' }) return v
                        if (nd != null) {
                            val zh = nd.optString("name:zh", "").trim()
                            if (zh.isNotBlank() && zh != v) return zh
                        }
                    }
                    for (k in keys) { val v = ad.optString(k, "").trim(); if (v.isNotBlank()) return v }
                    return ""
                }
                val prov = pickZh("state", "province", "region")
                val city = pickZh("city", "town", "county", "municipality", "prefecture")
                val dist = pickZh("suburb", "city_district", "district", "borough")
                if (prov.isNotBlank() || city.isNotBlank()) {
                    val nm = normalizeChineseCity(city.ifBlank { prov })
                    val pp = normalizeChineseProvince(prov)
                    val dd = normalizeChineseCity(dist)
                    val finalName = if (nm == pp && dd.isNotBlank()) dd else nm
                    return@withContext CityInfo(name = finalName, country = "中国", admin1 = pp, district = dd, timezone = "Asia/Shanghai", lat = lat, lon = lon)
                }
            }
        }
        // Geocoder 兜底
        runCatching {
            @Suppress("DEPRECATION")
            val addrs = android.location.Geocoder(context, java.util.Locale.SIMPLIFIED_CHINESE).getFromLocation(lat, lon, 1)
            val a = addrs?.firstOrNull()
            if (a != null) {
                val prov = a.adminArea.orEmpty()
                val city = a.locality.orEmpty().ifBlank { prov }
                val dist = a.subLocality.orEmpty()
                if (prov.isNotBlank() || city.isNotBlank()) {
                    return@withContext CityInfo(name = normalizeChineseCity(city.ifBlank { dist }), country = "中国", admin1 = normalizeChineseProvince(prov), district = normalizeChineseCity(dist), timezone = "Asia/Shanghai", lat = lat, lon = lon)
                }
            }
        }
        null
    }

    /** 最佳定位：有定位权限且系统有近期 GPS/网络坐标时优先反解省市区，否则用高德/IP 定位。 */
    suspend fun locateBest(context: android.content.Context): CityInfo? {
        val fine = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val coarse = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            val loc = runCatching {
                val lm = context.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
                val providers = lm.getProviders(true)
                val now = System.currentTimeMillis()
                providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
                    .filter { now - it.time < 30 * 60_000L }
                    .maxByOrNull { it.time }
            }.getOrNull()
            if (loc != null) {
                val r = reverseGeocode(context, loc.latitude, loc.longitude)
                if (r != null) return r
            }
        }
        return locateByIp(context)
    }

    fun saveCity(context: android.content.Context, city: String) {
        val name = city.trim()
        val coords = CITIES[name] ?: return
        markManualCity(context, true)
        saveCityInfo(context, CityInfo(name = name, country = "中国", timezone = "Asia/Shanghai", lat = coords.first, lon = coords.second), manual = true)
    }

    fun cityNames(): List<String> = CITIES.keys.toList()

    /** v2.7：常用国内外城市（点一下即切，按当地时区取天气）。 */
    fun presetCities(): List<CityInfo> = listOf(
        CityInfo("纽约", "美国", "纽约州", "America/New_York", 40.7128, -74.0060),
        CityInfo("伦敦", "英国", "英格兰", "Europe/London", 51.5074, -0.1278),
        CityInfo("东京", "日本", "东京都", "Asia/Tokyo", 35.6762, 139.6503),
        CityInfo("巴黎", "法国", "法兰西岛", "Europe/Paris", 48.8566, 2.3522),
        CityInfo("新加坡", "新加坡", "", "Asia/Singapore", 1.3521, 103.8198),
        CityInfo("悉尼", "澳大利亚", "新南威尔士", "Australia/Sydney", -33.8688, 151.2093),
        CityInfo("洛杉矶", "美国", "加利福尼亚", "America/Los_Angeles", 34.0522, -118.2437),
        CityInfo("柏林", "德国", "柏林", "Europe/Berlin", 52.52, 13.4050),
        CityInfo("莫斯科", "俄罗斯", "莫斯科", "Europe/Moscow", 55.7558, 37.6173),
        CityInfo("首尔", "韩国", "首尔", "Asia/Seoul", 37.5665, 126.9780),
        CityInfo("多伦多", "加拿大", "安大略", "America/Toronto", 43.6532, -79.3832),
        CityInfo("迪拜", "阿联酋", "迪拜", "Asia/Dubai", 25.2048, 55.2708),
        CityInfo("北京", "中国", "北京", "Asia/Shanghai", 39.9042, 116.4074),
        CityInfo("上海", "中国", "上海", "Asia/Shanghai", 31.2304, 121.4737),
        CityInfo("广州", "中国", "广东", "Asia/Shanghai", 23.1291, 113.2644),
        CityInfo("南京", "中国", "江苏", "Asia/Shanghai", 32.0603, 118.7969),
        CityInfo("杭州", "中国", "浙江", "Asia/Shanghai", 30.2741, 120.1551),
        CityInfo("成都", "中国", "四川", "Asia/Shanghai", 30.5728, 104.0668),
        CityInfo("武汉", "中国", "湖北", "Asia/Shanghai", 30.5928, 114.3055),
        CityInfo("西安", "中国", "陕西", "Asia/Shanghai", 34.3416, 108.9398)
    )

    private fun cityFromCloudJson(o: JSONObject?, fallbackLat: Double = 0.0, fallbackLon: Double = 0.0): CityInfo? {
        if (o == null) return null
        val n = o.optString("name", "").trim()
        if (n.isBlank()) return null
        return CityInfo(
            name = n,
            country = o.optString("country", "中国"),
            admin1 = o.optString("admin1", ""),
            timezone = o.optString("timezone", "Asia/Shanghai").ifBlank { "Asia/Shanghai" },
            lat = if (o.has("lat")) o.optDouble("lat") else fallbackLat,
            lon = if (o.has("lon")) o.optDouble("lon") else fallbackLon,
            district = o.optString("district", ""),
            adcode = o.optString("adcode", ""),
            subName = o.optString("subName", "")
        )
    }

    /** 行政区划下级列表（省→市→区县逐级浏览，云端高德 config/district）。 */
    suspend fun districtItems(keywords: String, subdistrict: Int = 1): List<DistItem> = withContext(Dispatchers.IO) {
        val kw = java.net.URLEncoder.encode(keywords.trim().ifBlank { "中国" }, "UTF-8")
        val raw = cloudGet("/api/weather/district?keywords=$kw&subdistrict=$subdistrict", 8000) ?: return@withContext emptyList()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return@withContext emptyList()
        if (!root.optBoolean("ok", false)) return@withContext emptyList()
        val top = root.optJSONArray("districts") ?: return@withContext emptyList()
        // 中国返回时顶层是国家节点，取其 districts；省/市查询顶层是省/市节点，返回其 districts
        val listArr: org.json.JSONArray = if (top.length() == 1 && top.optJSONObject(0)?.optString("level") == "country") {
            top.optJSONObject(0)!!.optJSONArray("districts") ?: return@withContext emptyList()
        } else {
            // 按省/市编码查下级时顶层是目标省/市节点
            top.optJSONObject(0)?.optJSONArray("districts") ?: top
        }
        val out = mutableListOf<DistItem>()
        for (i in 0 until listArr.length()) {
            val d = listArr.optJSONObject(i) ?: continue
            val nm = d.optString("name", "").trim()
            if (nm.isBlank()) continue
            val center = d.optString("center", "").split(',')
            val lon = center.getOrNull(0)?.toDoubleOrNull() ?: 0.0
            val lat = center.getOrNull(1)?.toDoubleOrNull() ?: 0.0
            out.add(DistItem(nm, d.optString("adcode", ""), d.optString("level", ""), lat, lon))
        }
        out
    }

    /** 搜索城市：国内走云端高德（覆盖全部地级市/区/县/乡镇街道/POI/拼音），国外自动并查 Open-Meteo，永不暴露高德 Key。 */
    suspend fun searchCity(query: String, context: android.content.Context? = null): List<CityInfo> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext emptyList()
        val out = mutableListOf<CityInfo>()
        // 1) 云端高德全国行政地名 + POI 搜索（支持汉字、拼音、区县、街道、学校等）
        cloudGet("/api/weather/city-search?keywords=" + java.net.URLEncoder.encode(q, "UTF-8"), 8000)?.let { raw ->
            val root = runCatching { JSONObject(raw) }.getOrNull()
            if (root?.optBoolean("ok", false) == true) {
                val arr = root.optJSONArray("cities")
                if (arr != null) for (i in 0 until arr.length()) {
                    cityFromCloudJson(arr.optJSONObject(i))?.let { ci -> if (out.none { it.adcode == ci.adcode && it.lat == ci.lat && it.subName == ci.subName }) out.add(ci) }
                }
            }
        }
        // 2) 纯英文/拉丁字母输入或高德结果过少时，补充 Open-Meteo（保证国外城市如 London / Paris 也能搜到）
        val asciiQuery = q.all { it.code < 128 }
        if (asciiQuery || out.size < 3) {
            runCatching {
                val url = URL("https://geocoding-api.open-meteo.com/v1/search?name=" + java.net.URLEncoder.encode(q, "UTF-8") + "&count=6&language=zh&format=json")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"; connectTimeout = 3500; readTimeout = 4500
                    setRequestProperty("Accept", "application/json")
                }
                val text = try { conn.inputStream.bufferedReader().use { it.readText() } } finally { conn.disconnect() }
                val arr = JSONObject(text).optJSONArray("results") ?: return@runCatching
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val n = o.optString("name", "")
                    val country = o.optString("country", "")
                    if (n.isBlank()) return@mapNotNull null
                    // 高德已命中的中国城市不重复添加 Open-Meteo 的国外同名点；纯英文查询时国外结果优先排前面
                    if (!asciiQuery && country != "中国" && country != "China" && out.isNotEmpty()) return@mapNotNull null
                    CityInfo(
                        name = n, country = if (country == "China") "中国" else country, admin1 = o.optString("admin1", ""),
                        timezone = o.optString("timezone", ""), lat = o.optDouble("latitude", 0.0), lon = o.optDouble("longitude", 0.0)
                    )
                }.forEach { ci ->
                    if (out.none { it.name == ci.name && it.country == ci.country && kotlin.math.abs(it.lat - ci.lat) < 0.05 }) {
                        if (asciiQuery) out.add(0, ci) else out.add(ci)
                    }
                }
            }
        }
        out.distinctBy { "${it.name}|${it.district}|${it.subName}|${it.lat}|${it.lon}" }.take(20)
    }

    @Volatile private var memoryBundle: WeatherBundle? = null
    private val fetchMutex = kotlinx.coroutines.sync.Mutex()

    /** 读缓存（未过期直接返回；过期也优先返回内存中刚拉到的同一份天气，避免切页闪空）。 */
    fun cached(context: android.content.Context): WeatherBundle? {
        val p = context.getSharedPreferences(CACHE_PREFS, android.content.Context.MODE_PRIVATE)
        val ts = p.getLong(CACHE_TS, 0L)
        val raw = p.getString(CACHE_KEY, null)
        val disk = raw?.let { r -> runCatching { decode(r) }.getOrNull() }
        if (memoryBundle != null && (ts == 0L || System.currentTimeMillis() - ts <= CACHE_TTL_MIN * 60_000L || disk == null)) return memoryBundle
        if (System.currentTimeMillis() - ts > CACHE_TTL_MIN * 60_000L && disk == null) return null
        return disk ?: memoryBundle
    }

    /** 忽略 TTL 读取最近一份可用天气，进页面先秒显旧值再后台刷新。 */
    fun cachedAny(context: android.content.Context): WeatherBundle? {
        val p = context.getSharedPreferences(CACHE_PREFS, android.content.Context.MODE_PRIVATE)
        val raw = p.getString(CACHE_KEY, null) ?: return memoryBundle
        return memoryBundle ?: runCatching { decode(raw) }.getOrNull()?.also { memoryBundle = it }
    }

    fun lastUpdatedTs(context: android.content.Context): Long =
        context.getSharedPreferences(CACHE_PREFS, android.content.Context.MODE_PRIVATE).getLong(CACHE_TS, 0L)

    fun citySource(context: android.content.Context): String =
        context.getSharedPreferences(CACHE_PREFS, android.content.Context.MODE_PRIVATE).getString("city_source", "") ?: ""

    private fun save(context: android.content.Context, bundle: WeatherBundle) {
        memoryBundle = bundle
        context.getSharedPreferences(CACHE_PREFS, android.content.Context.MODE_PRIVATE).edit()
            .putString(CACHE_KEY, encode(bundle))
            .putLong(CACHE_TS, System.currentTimeMillis())
            .apply()
    }

    /**
     * 拉取天气。city 为空时用保存的城市；再不行用 IP 兜底。
     * 任何失败都返回 Result.failure，由界面显示「暂不可用」而不是崩溃。
     */
    suspend fun fetch(context: android.content.Context, info: CityInfo? = null): Result<WeatherBundle> =
        fetchMutex.withLock { withContext(Dispatchers.IO) {
            runCatching {
                val cityInfo = info ?: savedCityInfo(context)
                val name = cityInfo.name
                val lat = cityInfo.lat
                val lon = cityInfo.lon

                val url = URL(
                    "https://api.open-meteo.com/v1/forecast" +
                        "?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                        "&hourly=temperature_2m,precipitation_probability,relative_humidity_2m,precipitation,dew_point_2m,snowfall,cloud_cover,wind_speed_10m,weather_code" +
                        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,uv_index_max,snowfall_sum" +
                        "&timezone=auto&forecast_days=3"
                )
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6_500
                    readTimeout = 10_000
                    setRequestProperty("Accept", "application/json")
                }
                val text = try {
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    stream?.bufferedReader()?.use { it.readText() }.orEmpty().also {
                        if (code !in 200..299) error("天气服务返回 HTTP $code")
                    }
                } finally {
                    conn.disconnect()
                }

                val root = JSONObject(text)
                val cur = root.getJSONObject("current")
                val nowCode = cur.optInt("weather_code", 0)
                var now = WeatherNow(
                    temp = cur.optDouble("temperature_2m", 0.0).roundToInt(),
                    feels = cur.optDouble("apparent_temperature", 0.0).roundToInt(),
                    humidity = cur.optInt("relative_humidity_2m", 0),
                    wind = cur.optDouble("wind_speed_10m", 0.0).roundToInt(),
                    code = nowCode,
                    text = codeText(nowCode),
                    icon = codeIcon(nowCode)
                )

                val daily = root.getJSONObject("daily")
                val dates = daily.getJSONArray("time")
                val maxs = daily.getJSONArray("temperature_2m_max")
                val mins = daily.getJSONArray("temperature_2m_min")
                val codes = daily.getJSONArray("weather_code")
                val probs = daily.getJSONArray("precipitation_probability_max")
                val uvs = daily.getJSONArray("uv_index_max")

                fun day(i: Int): WeatherDay {
                    val c = codes.optInt(i, 0)
                    return WeatherDay(
                        date = LocalDate.parse(dates.getString(i)),
                        max = maxs.optDouble(i, 0.0).roundToInt(),
                        min = mins.optDouble(i, 0.0).roundToInt(),
                        code = c,
                        text = codeText(c),
                        rainProb = probs.optInt(i, 0),
                        uv = uvs.optDouble(i, 0.0).roundToInt()
                    )
                }

                var today = day(0)
                var tomorrow = if (dates.length() > 1) day(1) else null

                // 逐小时：从当前小时起每 2 小时取一点，最多 8 点
                val hourly = root.getJSONObject("hourly")
                val hTimes = hourly.getJSONArray("time")
                val hTemps = hourly.getJSONArray("temperature_2m")
                val hProbs = hourly.getJSONArray("precipitation_probability")
                // 用接口返回的 current.time（城市当地时间）定位当前小时，国外城市不会错位
                val nowHour = runCatching {
                    val ct = cur.optString("time", "")
                    if (ct.length >= 13) ct.substring(0, 13) + ":00" else null
                }.getOrNull()
                    ?: LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:00"))
                val startIdx = (0 until hTimes.length()).firstOrNull { hTimes.getString(it) >= nowHour } ?: 0
                // 逐小时：从当前小时起每 2 小时取一点，固定凑满 8 个点（跨过午夜继续取），
                // 否则傍晚打开时只剩 2 个点，天气条空荡荡的。
                val hours = mutableListOf<Pair<String, Int>>()
                var i = startIdx
                while (i < hTimes.length() && hours.size < 8) {
                    val t = hTimes.getString(i)
                    hours.add(t.substring(11, 16) to hTemps.optDouble(i, 0.0).roundToInt())
                    i += 2
                }

                // 降水窗口：连续 ≥55% 的时段
                var winStart = -1
                var winEnd = -1
                var runStart = -1
                for (j in startIdx until minOf(hTimes.length(), startIdx + 24)) {
                    val p = hProbs.optInt(j, 0)
                    if (p >= 55) {
                        if (runStart < 0) runStart = j
                        winEnd = j
                    } else if (runStart >= 0) {
                        if (winStart < 0) winStart = runStart
                        runStart = -1
                    }
                }
                if (runStart >= 0 && winStart < 0) winStart = runStart
                val rainWindow = if (winStart >= 0 && winEnd >= winStart) {
                    val a = hTimes.getString(winStart).substring(11, 13).toInt()
                    val b = hTimes.getString(winEnd).substring(11, 13).toInt() + 1
                    if (a == b) "${a} 点前后" else "$a–${b} 点"
                } else null

                // 坐垫返潮用的湿料：今天逐小时最大湿度 + 当日累计降水
                val hHumidity = hourly.optJSONArray("relative_humidity_2m")
                val hPrecip = hourly.optJSONArray("precipitation")
                var maxHum = now.humidity
                var precipSum = 0.0
                for (j in 0 until hTimes.length()) {
                    if (!hTimes.getString(j).startsWith(today.date.toString())) continue
                    hHumidity?.optInt(j, 0)?.let { if (it > maxHum) maxHum = it }
                    hPrecip?.optDouble(j, 0.0)?.let { if (it > 0) precipSum += it }
                }
                if (precipSum == 0.0 && (now.code in 51..67 || now.code in 80..99)) precipSum = 0.3

                // 连续逐小时物理序列（未来 36 小时，含露点/云量/降雪/风速/天气码）供坐垫露水/结霜/残雪模型使用
                val hDew = hourly.optJSONArray("dew_point_2m")
                val hSnow = hourly.optJSONArray("snowfall")
                val hCloud = hourly.optJSONArray("cloud_cover")
                val hWind = hourly.optJSONArray("wind_speed_10m")
                val hCode = hourly.optJSONArray("weather_code")
                val hList = mutableListOf<HourlyPoint>()
                for (j in startIdx until minOf(hTimes.length(), startIdx + 36)) {
                    val tempJ = hTemps.optDouble(j, now.temp.toDouble())
                    val humJ = hHumidity?.optInt(j, now.humidity) ?: now.humidity
                    val dewJ = if (hDew != null && !hDew.isNull(j)) hDew.optDouble(j) else CushionModel.dewPointExact(tempJ, humJ.toDouble())
                    hList.add(HourlyPoint(
                        time = hTimes.getString(j), temp = tempJ, hum = humJ, dew = dewJ,
                        precip = hPrecip?.optDouble(j, 0.0) ?: 0.0, snow = hSnow?.optDouble(j, 0.0) ?: 0.0,
                        cloud = hCloud?.optInt(j, 50) ?: 50, windKmh = hWind?.optDouble(j, now.wind.toDouble()) ?: now.wind.toDouble(),
                        code = hCode?.optInt(j, today.code) ?: today.code
                    ))
                }

                // 国内城市：叠加高德官方实况（气温/湿度/天气文字）与未来昼夜预报（今晚小雪/霜冻等官方文字）
                var amapLiveText = ""
                var amapNightText = ""
                val isChinaCity = cityInfo.country.isBlank() || cityInfo.country == "中国" || cityInfo.country == "China"
                if (isChinaCity) {
                    val amapPath = if (cityInfo.adcode.matches(Regex("""\d{6}"""))) "/api/weather/amap?adcode=" + cityInfo.adcode
                        else "/api/weather/amap?city=" + java.net.URLEncoder.encode(cityInfo.name.ifBlank { cityInfo.district }, "UTF-8")
                    cloudGet(amapPath, 7000)?.let { aj ->
                        val o = runCatching { JSONObject(aj) }.getOrNull()
                        if (o != null && o.optBoolean("ok", false)) {
                            val live = o.optJSONObject("live")
                            if (live != null) {
                                val wTxt = live.optString("weather", "").trim()
                                if (wTxt.isNotEmpty()) {
                                    val mapped = amapTextToWmo(wTxt)
                                    amapLiveText = wTxt
                                    val amapT = live.optDouble("temperature", now.temp.toDouble()).roundToInt()
                                    val feelDelta = amapT - now.temp
                                    now = now.copy(
                                        temp = amapT,
                                        feels = (now.feels + feelDelta).coerceIn(-45, 55),
                                        humidity = live.optInt("humidity", now.humidity).coerceIn(0, 100),
                                        code = if (mapped != null) mapped else now.code,
                                        text = if (mapped != null) wTxt else now.text,
                                        icon = if (mapped != null) codeIcon(mapped) else now.icon
                                    )
                                    maxHum = maxOf(maxHum, now.humidity)
                                }
                            }
                            val casts = o.optJSONArray("casts")
                            if (casts != null && casts.length() > 0) {
                                val c0 = casts.optJSONObject(0)
                                val nightW = c0?.optString("nightweather", "").orEmpty()
                                val todayIso = today.date.toString()
                                amapNightText = if (c0 != null && c0.optString("date", "") == todayIso) nightW else nightW
                                fun castToDay(idx: Int, fallback: WeatherDay?): WeatherDay? {
                                    val c = casts.optJSONObject(idx) ?: return fallback
                                    val dw = c.optString("dayweather", "")
                                    val code = amapTextToWmo(dw) ?: fallback?.code ?: 0
                                    return WeatherDay(
                                        date = runCatching { LocalDate.parse(c.optString("date")) }.getOrDefault(fallback?.date ?: today.date),
                                        max = c.optInt("daytemp", fallback?.max ?: today.max),
                                        min = c.optInt("nighttemp", fallback?.min ?: today.min),
                                        code = code, text = dw.ifBlank { fallback?.text ?: codeText(code) },
                                        rainProb = fallback?.rainProb ?: 0, uv = fallback?.uv ?: 0
                                    )
                                }
                                today = castToDay(0, today) ?: today
                                tomorrow = castToDay(1, tomorrow)
                            }
                        }
                    }
                }

                val bundle = WeatherBundle(
                    city = cityInfo.label, now = now, today = today, tomorrow = tomorrow,
                    hours = hours, rainWindow = rainWindow,
                    todayMaxHumidity = maxHum,
                    todayPrecipMm = precipSum,
                    dewPoint = dewPointOf(now.temp, now.humidity),
                    hourly = hList,
                    amapLiveText = amapLiveText, amapNightText = amapNightText,
                    adcode = cityInfo.adcode
                )
                save(context, bundle)
                bundle
            }
        } }

    /**
     * v2.9.0：自动定位（IP 定位城市 → Open-Meteo 补坐标）。不申请定位权限，不采集 GPS。
     * 先试国内 IP 库，再试国际 IP 库；得到城市名后用地理编码查到坐标，覆盖全国地级市 / 县。
     */
    suspend fun locateByIp(context: android.content.Context): CityInfo? = withContext(Dispatchers.IO) {
        // 1) 云端高德 IP 定位（服务端用反代拿到的真实公网 IP 调高德，Key 不下发；返回精确城市中心坐标与 adcode）
        cloudGet("/api/weather/ip", 4500)?.let { raw ->
            val o = runCatching { JSONObject(raw) }.getOrNull()
            if (o?.optBoolean("ok", false) == true) {
                cityFromCloudJson(o.optJSONObject("city"))?.let { return@withContext it }
            }
        }

        // 2) ipip.net（国内运营商级省市中文名，实测 <200ms 返回「中国/江苏/淮安」）+ 坐标查 Open-Meteo 地理编码
        var prov = ""; var city = ""; var dist = ""
        httpGet("https://myip.ipip.net/json", 3500)?.let { t ->
            val loc = runCatching { JSONObject(t).optJSONObject("data")?.optJSONArray("location") }.getOrNull()
            if (loc != null) {
                prov = loc.optString(1, "").trim()
                city = loc.optString(2, "").trim()
                dist = loc.optString(3, "").trim() // ipip location: [国家,省,市,区/县,运营商]，第4位是运营商不能当区名
            }
        }
        // 3) ipinfo.io 提供经纬度与省市英文名兜底（约 700ms 返回 loc "lat,lon"）
        var locLat = Double.NaN; var locLon = Double.NaN
        if (city.isBlank()) {
            httpGet("https://ipinfo.io/json", 3500)?.let { t ->
                val o = runCatching { JSONObject(t) }.getOrNull()
                if (o != null) {
                    val locS = o.optString("loc", "")
                    val parts = locS.split(",")
                    if (parts.size == 2) {
                        locLat = parts[0].toDoubleOrNull() ?: Double.NaN
                        locLon = parts[1].toDoubleOrNull() ?: Double.NaN
                    }
                    if (city.isBlank()) city = o.optString("city", "")
                    if (prov.isBlank()) prov = o.optString("region", "")
                }
            }
        }

        if (city.isNotBlank()) {
            val nm = city.removeSuffix("市")
            val co = cityCoords(nm) ?: if (!locLat.isNaN()) locLat to locLon else null
            if (co != null) {
                val provShort = normalizeChineseProvince(prov)
                return@withContext CityInfo(
                    name = normalizeChineseCity(nm), country = "中国", admin1 = provShort,
                    district = normalizeChineseCity(dist),
                    timezone = "Asia/Shanghai", lat = co.first, lon = co.second
                )
            }
        }
        if (!locLat.isNaN()) {
            return@withContext CityInfo(name = normalizeChineseCity(city.ifBlank { "当前位置" }), country = "中国", admin1 = normalizeChineseProvince(prov), timezone = "Asia/Shanghai", lat = locLat, lon = locLon)
        }
        null
    }

    private suspend fun cityCoords(city: String): Pair<Double, Double>? {
        val nm = city.removeSuffix("市").trim()
        CITIES[nm]?.let { return it }
        return searchCity(nm).firstOrNull()?.let { it.lat to it.lon }
    }

    /** 仅 GPS/网络定位（不回退 IP），用于优先拿到精确坐标，避免基站/IP 漂到邻市。 */
    suspend fun locateGpsOnly(context: android.content.Context): CityInfo? {
        val fine = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val coarse = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return null
        val loc = runCatching {
            val lm = context.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
            val now = System.currentTimeMillis()
            lm.getProviders(true).mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
                .filter { now - it.time < 60 * 60_000L }
                .maxByOrNull { it.time }
        }.getOrNull() ?: return null
        return reverseGeocode(context, loc.latitude, loc.longitude)
    }

    /**
     * 自动定位并拉取天气（稳定优先，避免乱跳）：
     * - 手动城市：永远用手动坐标刷新温度，绝不自动改城市；
     * - 非手动：优先 GPS 反解坐标；无 GPS 时若已有定位城市直接复用（6 小时内不重复 IP 改坐标，IP 漂移到邻市也不覆盖同名城市坐标）。
     * - 所有温度拉取都强制走网络最新数据（进软件即刷新）。
     */
    suspend fun fetchAuto(context: android.content.Context, forceLocate: Boolean = false): Result<WeatherBundle> {
        val prefs = context.getSharedPreferences(CACHE_PREFS, android.content.Context.MODE_PRIVATE)
        val manual = isManualCity(context)
        var target: CityInfo = savedCityInfo(context)
        if (!manual || forceLocate) {
            val gps = kotlinx.coroutines.withTimeoutOrNull(3500L) { runCatching { locateGpsOnly(context) }.getOrNull() }
            if (gps != null) {
                saveCityInfo(context, gps, manual = false, source = "gps")
                prefs.edit().putLong("last_locate_ts", System.currentTimeMillis()).apply()
                target = gps
            } else {
                val lastLoc = prefs.getLong("last_locate_ts", 0L)
                val needIp = forceLocate || target.name.isBlank() || (citySource(context) != "gps" && System.currentTimeMillis() - lastLoc > 6 * 3600_000L)
                if (needIp) {
                    val ipLoc = kotlinx.coroutines.withTimeoutOrNull(5500L) { runCatching { locateByIp(context) }.getOrNull() }
                    if (ipLoc != null && (target.name.isBlank() || ipLoc.name == target.name || citySource(context) != "gps")) {
                        saveCityInfo(context, ipLoc, manual = false, source = "ip")
                        prefs.edit().putLong("last_locate_ts", System.currentTimeMillis()).apply()
                        target = ipLoc
                    } else if (target.name.isBlank() && ipLoc != null) {
                        saveCityInfo(context, ipLoc, manual = false, source = "ip")
                        target = ipLoc
                    }
                    prefs.edit().putLong("last_locate_ts", System.currentTimeMillis()).apply()
                }
                if (target.name.isBlank()) target = target.copy(name = "本地")
            }
        }
        val first = fetch(context, target)
        if (first.isSuccess) return first
        // 首次网络抖动自动重试一次，减少偶发失败导致界面停留在旧温度
        return fetch(context, target)
    }

    private val PROVINCE_PINYIN = mapOf(
        "beijing" to "北京", "tianjin" to "天津", "shanghai" to "上海", "chongqing" to "重庆",
        "hebei" to "河北", "shanxi" to "山西", "shaanxi" to "陕西", "shandong" to "山东", "henan" to "河南",
        "hubei" to "湖北", "hunan" to "湖南", "jiangsu" to "江苏", "zhejiang" to "浙江", "anhui" to "安徽",
        "jiangxi" to "江西", "fujian" to "福建", "taiwan" to "台湾", "guangdong" to "广东", "hainan" to "海南",
        "sichuan" to "四川", "guizhou" to "贵州", "yunnan" to "云南", "shaxi" to "陕西", "gansu" to "甘肃",
        "qinghai" to "青海", "liaoning" to "辽宁", "jilin" to "吉林", "heilongjiang" to "黑龙江",
        "guangxi" to "广西", "neimenggu" to "内蒙古", "inner mongolia" to "内蒙古", "xinjiang" to "新疆",
        "xizang" to "西藏", "tibet" to "西藏", "ningxia" to "宁夏", "hong kong" to "中国香港", "macao" to "中国澳门", "macau" to "中国澳门"
    )

    private val CITY_PINYIN = mapOf(
        "nanjing" to "南京", "suzhou" to "苏州", "wuxi" to "无锡", "xuzhou" to "徐州", "changzhou" to "常州",
        "nantong" to "南通", "yangzhou" to "扬州", "zhenjiang" to "镇江", "yancheng" to "盐城", "taizhou" to "泰州",
        "suqian" to "宿迁", "lianyungang" to "连云港", "huaian" to "淮安", "huai'an" to "淮安", "beijing" to "北京",
        "shanghai" to "上海", "tianjin" to "天津", "chongqing" to "重庆", "hangzhou" to "杭州", "ningbo" to "宁波",
        "guangzhou" to "广州", "shenzhen" to "深圳", "wuhan" to "武汉", "chengdu" to "成都", "xian" to "西安", "xi'an" to "西安"
    )

    private fun hasHanText(t: String): Boolean = t.any { it in '\u4e00'..'\u9fa5' }

    fun normalizeChineseProvince(raw: String): String {
        val s = raw.trim()
        if (s.isBlank()) return s
        if (hasHanText(s)) return s.removeSuffix("省").let { if (s.endsWith("市") && s.length <= 3) s else it }.let { raw.trim() }
        val key = s.lowercase(java.util.Locale.US)
            .replace(Regex("\\s+(sheng|shi|province|municipality|autonomous region)$"), "")
            .replace(Regex("^(jiangsu|zhejiang).*"), "$1")
        if (key == "shanxi") return "山西"
        if (key == "shaanxi") return "陕西"
        return PROVINCE_PINYIN[key] ?: PROVINCE_PINYIN.entries.firstOrNull { key.startsWith(it.key) }?.value ?: s
    }

    fun normalizeChineseCity(raw: String): String {
        val s = raw.trim()
        if (s.isBlank() || hasHanText(s)) return s
        val key = s.lowercase(java.util.Locale.US)
            .replace(Regex("\\s+(shi|city)$"), "").trim()
        return CITY_PINYIN[key] ?: s.removeSuffix(" City")
    }

    // ---------------------------------------------------------- 穿搭建议

    fun advise(bundle: WeatherBundle): OutfitAdvice {
        val t = bundle.now.feels
        val max = bundle.today.max
        val min = bundle.today.min
        val diff = max - min
        val rainy = bundle.now.code in 51..67 || bundle.now.code in 80..82 || bundle.now.code in 95..99
        val umbrellaNeeded = rainy || bundle.today.rainProb >= 45 || bundle.rainWindow != null

        val headline = when {
            t >= 30 -> "短袖短裤，尽量待在阴凉处"
            t >= 26 -> "短袖 + 薄长裤，透气为主"
            t >= 22 -> "长袖 T 恤或薄衬衫"
            t >= 18 -> "薄外套 + 长袖，早晚加一件"
            t >= 14 -> "夹克或针织衫，里面配长袖"
            t >= 10 -> "厚外套 + 毛衣，注意脖子保暖"
            t >= 5 -> "棉服或大衣，加围巾"
            t >= 0 -> "羽绒服 + 保暖内衣"
            else -> "厚羽绒 + 帽子手套，减少户外停留"
        }

        val layers = mutableListOf<String>()
        layers.add(
            when {
                t >= 26 -> "上装：短袖 / 薄衬衫"
                t >= 20 -> "上装：长袖 T 恤"
                t >= 14 -> "上装：薄外套 + 长袖"
                t >= 6 -> "上装：厚外套 / 毛衣"
                else -> "上装：羽绒服 + 保暖内衣"
            }
        )
        layers.add(
            when {
                t >= 26 -> "下装：短裤 / 薄长裤"
                t >= 14 -> "下装：长裤"
                else -> "下装：加绒长裤"
            }
        )
        if (bundle.now.wind >= 20) layers.add("配件：风大，带件防风外套")
        if (bundle.today.uv >= 6) layers.add("防晒：紫外线强，帽子或防晒霜")
        if (rainy) layers.add("鞋子：选防滑的，别穿帆布")

        val umbrella = when {
            rainy -> "正在下雨，出门带伞"
            bundle.rainWindow != null -> "${bundle.rainWindow} 有雨，带伞"
            bundle.today.rainProb >= 45 -> "降水概率 ${bundle.today.rainProb}%，建议带伞"
            bundle.today.rainProb >= 25 -> "降水概率 ${bundle.today.rainProb}%，可以不带"
            else -> "今天基本不会下雨"
        }

        val tips = mutableListOf<String>()
        if (diff >= 8) tips.add("昼夜温差 $diff°，早晚各加一件，别只穿一层")
        else if (diff >= 5) tips.add("温差 $diff°，备一件薄外套")
        if (bundle.now.wind >= 20) tips.add("风速 ${bundle.now.wind} km/h，体感会比温度更冷")
        if (bundle.now.humidity >= 80) tips.add("湿度 ${bundle.now.humidity}%，衣服选速干材质更舒服")
        if (bundle.today.uv >= 6) tips.add("紫外线指数 ${bundle.today.uv}，中午尽量避开直晒")
        bundle.tomorrow?.let { tm ->
            val delta = tm.max - bundle.today.max
            when {
                delta <= -4 -> tips.add("明天最高 ${tm.max}°，比今天低 ${abs(delta)}°，提前把厚衣服拿出来")
                delta >= 4 -> tips.add("明天最高 ${tm.max}°，比今天高 ${delta}°，可以换薄一点")
            }
        }
        if (tips.isEmpty()) tips.add("温度和湿度都比较平稳，按平时穿就好")

        return OutfitAdvice(headline, layers, umbrella, umbrellaNeeded, tips)
    }

    // ---------------------------------------------------------- 坐垫返潮判断

    /** Magnus 公式：由气温与相对湿度求露点（℃）。 */
    fun dewPointOf(tempC: Int, humidityPct: Int): Int {
        val rh = humidityPct.coerceIn(1, 100)
        val a = 17.62; val b = 243.12
        val gamma = kotlin.math.ln(rh / 100.0) + (a * tempC) / (b + tempC)
        val td = (b * gamma) / (a - gamma)
        return td.roundToInt()
    }

    /**
     * 坐垫会不会潮湿：把「湿度、露点差、降水概率、降水量、当前天气」加成打分。
     *
     * 逻辑依据（回南天/阴雨天的物理常识）：
     *  - 空气相对湿度越高，纤维越难蒸发水分；
     *  - 气温与露点越接近（差 ≤2℃），水汽越容易在低温物体表面凝结；
     *  - 有雨或刚下过雨，室内带入的水汽会明显增加。
     */
    fun cushion(bundle: WeatherBundle, now: java.time.LocalDateTime = java.time.LocalDateTime.now()): CushionAdvice =
        CushionModel.evaluate(bundle, now)

    /** 高德天气文字（晴、多云、阴、小雪、中雪、大雪、雨夹雪、冻雨、雾、霾、雷阵雨等）映射到 WMO 天气码。 */
    fun amapTextToWmo(text: String): Int? {
        val t = text.trim()
        if (t.isBlank()) return null
        return when {
            t.contains("雷") && (t.contains("冰雹") || t.contains("冰")) -> 99
            t.contains("雷") -> 95
            t.contains("冻雨") -> 66
            t.contains("雨夹雪") || t.contains("雨夹") -> 68
            t.contains("暴雪") || t.contains("特大") && t.contains("雪") -> 75
            t.contains("大雪") -> 75
            t.contains("中雪") -> 73
            t.contains("阵雪") || t.contains("小雪") || t.contains("雪") -> 71
            t.contains("暴雨") || t.contains("大暴雨") -> 82
            t.contains("大雨") -> 65
            t.contains("中雨") -> 63
            t.contains("毛毛雨") || t.contains("细雨") -> 51
            t.contains("小雨") || t.contains("阵雨") || t.contains("雨") -> if (t.contains("阵")) 80 else 61
            t.contains("雾") || t.contains("霾") || t.contains("沙尘") || t.contains("浮尘") -> 45
            t == "晴" -> 0
            t.contains("少云") -> 1
            t.contains("多云") -> 2
            t.contains("阴") -> 3
            else -> null
        }
    }

    // ---------------------------------------------------------- 天气代码

    fun codeText(code: Int): String = when (code) {
        0 -> "晴"
        1 -> "少云"
        2 -> "多云"
        3 -> "阴"
        45, 48 -> "雾"
        51, 53, 55 -> "毛毛雨"
        56, 57 -> "冻雨"
        61 -> "小雨"
        63 -> "中雨"
        65 -> "大雨"
        66, 67 -> "冻雨"
        68 -> "雨夹雪"
        71 -> "小雪"
        73 -> "中雪"
        75 -> "大雪"
        77 -> "雪粒"
        80 -> "阵雨"
        81 -> "强阵雨"
        82 -> "暴雨"
        85, 86 -> "阵雪"
        95 -> "雷阵雨"
        96, 99 -> "雷暴冰雹"
        else -> "未知"
    }

    fun codeIcon(code: Int): String = when (code) {
        0 -> "☀️"
        1, 2 -> "⛅"
        3 -> "☁️"
        45, 48 -> "🌫️"
        in 51..67 -> "🌦️"
        in 71..77 -> "🌨️"
        in 80..82 -> "🌧️"
        in 85..86 -> "❄️"
        in 95..99 -> "⛈️"
        else -> "🌤️"
    }

    // ---------------------------------------------------------- 缓存编解码

    private fun encode(b: WeatherBundle): String = JSONObject().apply {
        put("v", 3)
        put("city", b.city)
        put("now", JSONObject().apply {
            put("temp", b.now.temp); put("feels", b.now.feels); put("humidity", b.now.humidity)
            put("wind", b.now.wind); put("code", b.now.code); put("text", b.now.text); put("icon", b.now.icon)
        })
        fun dayJson(d: WeatherDay) = JSONObject().apply {
            put("date", d.date.toString()); put("max", d.max); put("min", d.min)
            put("code", d.code); put("text", d.text); put("rain", d.rainProb); put("uv", d.uv)
        }
        put("today", dayJson(b.today))
        b.tomorrow?.let { put("tomorrow", dayJson(it)) }
        put("hours", org.json.JSONArray().apply {
            b.hours.forEach { (t, v) -> put(JSONObject().apply { put("t", t); put("v", v) }) }
        })
        b.rainWindow?.let { put("rainWindow", it) }
        put("maxHum", b.todayMaxHumidity)
        put("precipMm", b.todayPrecipMm)
        put("dew", b.dewPoint)
        put("amapLiveText", b.amapLiveText); put("amapNightText", b.amapNightText); put("adcode", b.adcode)
        put("hourly", org.json.JSONArray().apply {
            b.hourly.forEach { h ->
                put(JSONObject().apply {
                    put("t", h.time); put("tp", h.temp); put("hm", h.hum); put("dw", h.dew)
                    put("pr", h.precip); put("sn", h.snow); put("cl", h.cloud); put("wd", h.windKmh); put("cd", h.code)
                })
            }
        })
    }.toString()

    private fun decode(raw: String): WeatherBundle {
        val o = JSONObject(raw)
        // 旧版缓存（v1）缺少湿度/降水/露点，直接丢弃重新拉取
        require(o.optInt("v", 1) >= 2) { "old weather cache" }
        fun dayOf(o: JSONObject) = WeatherDay(
            date = LocalDate.parse(o.getString("date")),
            max = o.getInt("max"), min = o.getInt("min"),
            code = o.getInt("code"), text = o.getString("text"),
            rainProb = o.getInt("rain"), uv = o.getInt("uv")
        )
        val n = o.getJSONObject("now")
        val hours = mutableListOf<Pair<String, Int>>()
        o.optJSONArray("hours")?.let { arr ->
            for (i in 0 until arr.length()) {
                val h = arr.getJSONObject(i)
                hours.add(h.getString("t") to h.getInt("v"))
            }
        }
        return WeatherBundle(
            city = o.getString("city"),
            now = WeatherNow(
                temp = n.getInt("temp"), feels = n.getInt("feels"), humidity = n.getInt("humidity"),
                wind = n.getInt("wind"), code = n.getInt("code"), text = n.getString("text"), icon = n.getString("icon")
            ),
            today = dayOf(o.getJSONObject("today")),
            tomorrow = o.optJSONObject("tomorrow")?.let { dayOf(it) },
            hours = hours,
            rainWindow = if (o.has("rainWindow")) o.getString("rainWindow") else null,
            todayMaxHumidity = o.optInt("maxHum", 0),
            todayPrecipMm = o.optDouble("precipMm", 0.0),
            dewPoint = o.optInt("dew", 0),
            hourly = o.optJSONArray("hourly")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    val h = arr.optJSONObject(i) ?: return@mapNotNull null
                    HourlyPoint(h.optString("t"), h.optDouble("tp"), h.optInt("hm"), h.optDouble("dw", 999.0), h.optDouble("pr"), h.optDouble("sn"), h.optInt("cl", 50), h.optDouble("wd", 8.0), h.optInt("cd", 0))
                }
            } ?: emptyList(),
            amapLiveText = o.optString("amapLiveText", ""),
            amapNightText = o.optString("amapNightText", ""),
            adcode = o.optString("adcode", "")
        )
    }
}
