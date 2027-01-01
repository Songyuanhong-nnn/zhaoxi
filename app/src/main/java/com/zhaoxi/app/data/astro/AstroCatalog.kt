package com.zhaoxi.app.data.astro

import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 星舰航程真实天文数据与轨道计算（纯 Kotlin，无 Android 依赖，JVM 单测可验证数学与物理量级）。
 * 数据来源（公开权威天文数据，非第三方 App 提取）：
 * - 行星轨道六根数（J2000 + 世纪变率，1800–2050 AD）：NASA JPL Solar System Dynamics 近似位置表
 *   https://ssd.jpl.nasa.gov/planets/approx_pos.html
 * - 恒星/星团 RA、Dec（J2000）与视差距离：SIMBAD / Gaia 公开测距量级（https://simbad.u-strasbg.fr/）
 * - 太阳距银心约 26,670 光年（8.178 kpc）：GRAVITY Collaboration（A&A 2022, 637 L3）
 * - 空间站轨道高度与倾角：中国载人航天工程网（https://www.cmse.gov.cn/）与 NASA ISS 公开轨道参数
 */

data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun times(s: Double) = Vec3(x * s, y * s, z * s)
    fun norm(): Double = sqrt(x * x + y * y + z * z)
    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
}

object AstroCatalog {
    const val AU_KM = 149_597_870.7
    const val LY_AU = 63_241.077
    const val LY_KM = AU_KM * LY_AU
    const val SOLAR_GALACTIC_R0_LY = 26_670.0

    // ------------------------------------------------------------ 行星开普勒轨道

    data class OrbitElements(
        val a0: Double, val aDot: Double,
        val e0: Double, val eDot: Double,
        val i0: Double, val iDot: Double,
        val l0: Double, val lDot: Double,       // 平均黄经 L 与每儒略世纪速率（度）
        val peri0: Double, val periDot: Double, // 近日点黄经 ϖ
        val node0: Double, val nodeDot: Double  // 升交点黄经 Ω
    )

    val planetElements: Map<String, OrbitElements> = linkedMapOf(
        "mercury" to OrbitElements(0.38709927, 0.00000037, 0.20563593, 0.00001906, 7.00497902, -0.00594749, 252.25032350, 149472.67411175, 77.45779628, 0.16047689, 48.33076593, -0.12534081),
        "venus" to OrbitElements(0.72333566, 0.00000390, 0.00677672, -0.00004107, 3.39467605, -0.00078890, 181.97909950, 58517.81538729, 131.60246718, 0.00268329, 76.67984255, -0.27769418),
        "earth" to OrbitElements(1.00000261, 0.00000562, 0.01671123, -0.00004392, -0.00001531, -0.01294668, 100.46457166, 35999.37244981, 102.93768193, 0.32327364, 0.0, 0.0),
        "mars" to OrbitElements(1.52371034, 0.00184739, 0.09339410, 0.00007882, 1.84969142, -0.00813131, -4.55343205, 19140.30268499, -23.94362959, 0.44441088, 49.55953891, -0.29257343),
        "jupiter" to OrbitElements(5.20288700, -0.00011607, 0.04838624, -0.00013253, 1.30439695, -0.00183714, 34.39644051, 3034.74612775, 14.72847983, 0.21252668, 100.47390909, 0.20469106),
        "saturn" to OrbitElements(9.53667594, -0.00125060, 0.05386179, -0.00050991, 2.48599187, 0.00193609, 49.95424423, 1222.49362201, 92.59887831, -0.41897216, 113.66242448, -0.28867794),
        "uranus" to OrbitElements(19.18916464, -0.00196176, 0.04725744, -0.00004397, 0.77263783, -0.00242939, 313.23810451, 428.48202785, 170.95427630, 0.40805281, 74.01692503, 0.04240589),
        "neptune" to OrbitElements(30.06992276, 0.00026291, 0.00859048, 0.00005105, 1.77004347, 0.00035372, -55.12002969, 218.45945325, 44.96476227, -0.32241464, 131.78422574, -0.00508664),
        "pluto" to OrbitElements(39.48211675, -0.00031596, 0.24882730, 0.00005170, 17.14001206, 0.00004818, 238.92903833, 145.20780515, 224.06891629, -0.04062942, 110.30393684, -0.01183482)
    )

    private fun deg2rad(d: Double) = d * PI / 180.0

    /** 牛顿迭代解开普勒方程 M = E - e*sinE（弧度），返回偏近点角 E。 */
    fun eccentricAnomaly(mRad: Double, e: Double): Double {
        var m = mRad % (2 * PI)
        if (m < 0) m += 2 * PI
        if (m > PI) m -= 2 * PI
        var eAnom = if (abs(e) < 0.8) m else PI
        repeat(12) {
            val f = eAnom - e * sin(eAnom) - m
            val fp = 1.0 - e * cos(eAnom)
            eAnom -= f / fp
        }
        return eAnom
    }

    /** 指定日期行星相对太阳的黄道 J2000 直角坐标（单位 AU）。 */
    fun planetHeliocentricAu(planetKey: String, date: LocalDate): Vec3 {
        val el = planetElements[planetKey] ?: error("unknown planet $planetKey")
        val jd = date.toEpochDay() + 2440587.5
        val t = (jd - 2451545.0) / 36525.0
        val a = el.a0 + el.aDot * t
        val e = el.e0 + el.eDot * t
        val inc = deg2rad(el.i0 + el.iDot * t)
        val l = el.l0 + el.lDot * t
        val peri = el.peri0 + el.periDot * t
        val node = el.node0 + el.nodeDot * t
        val w = deg2rad(peri - node)       // 近日点幅角 ω = ϖ - Ω
        val mDeg = l - peri               // 平近点角 M = L - ϖ
        val ea = eccentricAnomaly(deg2rad(mDeg), e)
        val xp = a * (cos(ea) - e)
        val yp = a * sqrt(1.0 - e * e) * sin(ea)
        // 轨道面 → 黄道 J2000 坐标旋转
        val cw = cos(w); val sw = sin(w)
        val co = cos(deg2rad(node)); val so = sin(deg2rad(node))
        val ci = cos(inc); val si = sin(inc)
        val x = (cw * co - sw * so * ci) * xp + (-sw * co - cw * so * ci) * yp
        val y = (cw * so + sw * co * ci) * xp + (-sw * so + cw * co * ci) * yp
        val z = (sw * si) * xp + (cw * si) * yp
        return Vec3(x, y, z)
    }

    fun distanceAu(a: Vec3, b: Vec3): Double = (a - b).norm()
    fun auToKm(au: Double): Double = au * AU_KM

    // ------------------------------------------------------------ 恒星与深空坐标（银道三维）

    data class CelestialStar(
        val id: String, val nameZh: String, val nameEn: String,
        val raHours: Double, val decDeg: Double, val distLy: Double,
        val spectralType: String, val featureZh: String
    )

    val nearbyStars: List<CelestialStar> = listOf(
        CelestialStar("proxima", "比邻星", "Proxima Centauri", 14.4954, -62.6795, 4.2465, "M5.5V 红矮星", "距太阳最近的恒星，属半人马座 α 三星系统，伴有一颗宜居带行星比邻星 b"),
        CelestialStar("barnard", "巴纳德星", "Barnard's Star", 17.9636, 4.6934, 5.958, "M4V 红矮星", "自行最大的恒星，天球每年移动约 10.3 角秒"),
        CelestialStar("sirius", "天狼星", "Sirius A", 6.7525, -16.7161, 8.60, "A1V 蓝白主序星", "地球夜空中视星等最亮的恒星（视星等 -1.46），有一颗白矮星伴星"),
        CelestialStar("epsilon_eridani", "天苑四", "Epsilon Eridani", 3.5487, -9.4583, 10.52, "K2V 橙矮星", "距太阳较近的类太阳年轻恒星，周围有尘埃盘"),
        CelestialStar("procyon", "南河三", "Procyon A", 7.6550, 5.2250, 11.46, "F5IV-V 黄白星", "小犬座 α，距地球约 11.46 光年"),
        CelestialStar("altair", "牛郎星（河鼓二）", "Altair", 19.8464, 8.8683, 16.73, "A7V 白色主序星", "天鹰座 α，夏季大三角顶点之一，自转极快呈扁球状"),
        CelestialStar("vega", "织女星", "Vega", 18.6156, 38.7837, 25.04, "A0V 蓝白主序星", "天琴座 α，约公元前 12000 年曾为北极星，有尘埃碎片盘"),
        CelestialStar("fomalhaut", "北落师门", "Fomalhaut", 22.9608, -29.6222, 25.13, "A3V 主序星", "南鱼座 α，秋夜南天醒目孤星"),
        CelestialStar("trappist1", "TRAPPIST-1", "TRAPPIST-1", 23.1138, -5.0419, 40.66, "M8V 超冷红矮星", "已知拥有 7 颗类地尺寸行星环绕的小型红矮星系统，其中 e 位于宜居带"),
        CelestialStar("polaris", "北极星（勾陈一）", "Polaris", 2.5303, 89.2641, 433.0, "F7Ib 造父变星超巨星", "北天极附近指针星，经典造父变星距离标尺"),
        CelestialStar("pleiades", "昴宿星团（七姊妹）", "Pleiades M45", 3.7903, 24.1050, 444.0, "疏散星团", "金牛座著名年轻蓝色疏散星团，含亮蓝巨星与反射星云"),
        CelestialStar("orion_nebula", "猎户座大星云", "Orion Nebula M42", 5.5880, -5.3911, 1344.0, "弥漫发射星云", "距地球最近的大质量恒星诞生区之一，裸眼可见光斑"),
        CelestialStar("sgr_a", "银心（人马座 A*）", "Sagittarius A*", 17.7611, -29.0078, 26670.0, "超大质量黑洞", "银河系中心引力核心，质量约为太阳的 415 万倍，事件视界望远镜已成像")
    )

    // IAU J2000 赤道直角坐标 → 银道直角坐标标准旋转矩阵（赤道北银极方向验证单测覆盖）
    private val eqToGal = arrayOf(
        doubleArrayOf(-0.0548755604, -0.8734370902, -0.4838350155),
        doubleArrayOf(0.4941094279, -0.4448296300, 0.7469822445),
        doubleArrayOf(-0.8676661490, -0.1980763734, 0.4559837762)
    )

    /** 天球赤道球坐标 (RA 小时, Dec 度, 距离光年) → 相对太阳的银道直角坐标（光年）。 */
    fun equatorialToGalacticFromSun(raHours: Double, decDeg: Double, distLy: Double): Vec3 {
        val ra = deg2rad(raHours * 15.0)
        val dec = deg2rad(decDeg)
        val ex = cos(dec) * cos(ra)
        val ey = cos(dec) * sin(ra)
        val ez = sin(dec)
        val gx = eqToGal[0][0] * ex + eqToGal[0][1] * ey + eqToGal[0][2] * ez
        val gy = eqToGal[1][0] * ex + eqToGal[1][1] * ey + eqToGal[1][2] * ez
        val gz = eqToGal[2][0] * ex + eqToGal[2][1] * ey + eqToGal[2][2] * ez
        return Vec3(gx * distLy, gy * distLy, gz * distLy)
    }

    /** 相对银心的银道平面坐标（光年，X/Y 为俯视投影）：太阳位于 X = -R0，银心位于原点。 */
    fun galacticCenterPlane(star: CelestialStar): Pair<Double, Double> {
        val rel = equatorialToGalacticFromSun(star.raHours, star.decDeg, star.distLy)
        // 太阳在银道坐标系中的位置约为 (R0, 0, ~16 ly)；X_gal 指向银心
        return Pair(rel.x - SOLAR_GALACTIC_R0_LY, rel.y)
    }

    // ------------------------------------------------------------ 目的地、舱位与发射场

    enum class DestKind { SPACE_STATION, MOON, PLANET, STAR_SYSTEM, GALACTIC_CORE }

    data class Destination(
        val id: String,
        val nameZh: String,
        val subtitleZh: String,
        val kind: DestKind,
        val baseDistKm: Double,       // 空间站的近地高度/行星基准距离，动态行星用 planetKey 计算今日距离
        val distLy: Double,           // 恒星/星系用光年，太阳系/近地用 0 表示由 baseDistKm 折算
        val planetKey: String? = null, // 行星/卫星对应轨道计算的行星键（动态今日距离）
        val starRaHours: Double? = null,
        val starDecDeg: Double? = null,
        val colorArgb: Long,
        val ticketDeposit: Int,
        val minMinutes: Int,
        val defaultMinutes: Int,
        val orbitalHeightOrPeriodZh: String,
        val descriptionZh: String,
        val sourceUrl: String
    ) {
        /** 指定出发日期对应的真实航程距离（km）：行星类按今日真实开普勒位置计算与地球的实时距离。 */
        fun distanceKmOn(date: LocalDate): Double {
            if (planetKey != null && planetKey != "moon") {
                val d = distanceAu(planetHeliocentricAu("earth", date), planetHeliocentricAu(planetKey, date))
                return auToKm(d)
            }
            return baseDistKm
        }

        fun distanceLabelOn(date: LocalDate): String {
            val km = distanceKmOn(date)
            return formatDistanceKm(km)
        }

        /** 随真实距离增长的建议专注时长（距离越远用时越长，绝非统一 25 分钟）。 */
        fun recommendedMinutesOn(date: LocalDate): Int = suggestedMinutesForDistanceKm(distanceKmOn(date))

        /** 当前日期所处的均匀对数距离档编号（1..12，即 D1..D12）。 */
        fun rangeBandOn(date: LocalDate): Int = rangeBandOf(distanceKmOn(date))
    }

    fun formatDistanceKm(km: Double): String = when {
        km >= LY_KM * 0.5 -> String.format(java.util.Locale.US, "%.2f 光年", km / LY_KM)
        km >= AU_KM * 2.5 -> {
            val au = km / AU_KM
            String.format(java.util.Locale.US, "%.2f AU（约 %.1f 亿 km）", au, km / 1e8)
        }
        km >= AU_KM * 0.15 -> {
            val au = km / AU_KM
            if (au >= 10) String.format(java.util.Locale.US, "%.2f AU（约 %.1f 亿 km）", au, km / 1e8)
            else String.format(java.util.Locale.US, "%.3f AU（约 %.2f 亿 km）", au, km / 1e8)
        }
        km >= 100_000_000 -> String.format(java.util.Locale.US, "%.2f 亿 km", km / 1e8)
        km < 1000 -> String.format(java.util.Locale.US, "%.0f km", km)
        else -> String.format(java.util.Locale.US, "%,.0f km", km)
    }

    private val rawDestinations: List<Destination> = listOf(
        Destination(
            "tianhe", "中国空间站 · 天宫", "近地轨道 · 轨道高度约 390 km", DestKind.SPACE_STATION,
            390.0, 0.0, colorArgb = 0xFF4FC3F7L, ticketDeposit = 10, minMinutes = 15, defaultMinutes = 15,
            orbitalHeightOrPeriodZh = "轨道高度约 390 km · 轨道周期约 92 分钟 · 倾角约 41.5°",
            descriptionZh = "天和核心舱与问天、梦天实验舱构成 T 字基本构型；近地轨道标称参考距离按轨道高度计。",
            sourceUrl = "https://www.cmse.gov.cn/"
        ),
        Destination(
            "iss", "国际空间站 ISS", "近地轨道 · 轨道高度约 420 km", DestKind.SPACE_STATION,
            420.0, 0.0, colorArgb = 0xFF90CAF9L, ticketDeposit = 12, minMinutes = 15, defaultMinutes = 15,
            orbitalHeightOrPeriodZh = "轨道高度约 420 km · 轨道周期约 93 分钟 · 倾角 51.6°",
            descriptionZh = "桁架式大型在轨实验室，帆板展开跨度约 109 m；交会逼近末段速度降至约 0.2 m/s。",
            sourceUrl = "https://www.nasa.gov/mission/iss/"
        ),
        Destination(
            "sun_sync_orbit", "太阳同步遥感轨道泊位", "近地太阳同步轨道 · 高度约 705 km", DestKind.SPACE_STATION,
            705.0, 0.0, colorArgb = 0xFF64B5F6L, ticketDeposit = 14, minMinutes = 15, defaultMinutes = 20,
            orbitalHeightOrPeriodZh = "轨道高度约 705 km · 倾角约 98.2° · 同一地方时过境",
            descriptionZh = "太阳同步轨道倾角略大于 90°，轨道面进动与地球公转同步，常用于光学与气象遥感卫星编队。",
            sourceUrl = "https://www.cnsa.gov.cn/"
        ),
        Destination(
            "beidou_meo", "北斗中轨导航星座 · MEO 站位", "中圆地球轨道 · 高度约 21,528 km", DestKind.SPACE_STATION,
            21_528.0, 0.0, colorArgb = 0xFF4DB6ACL, ticketDeposit = 16, minMinutes = 30, defaultMinutes = 35,
            orbitalHeightOrPeriodZh = "轨道高度约 21,528 km · 周期约 12 小时 50 分 · 倾角约 55°",
            descriptionZh = "北斗三号中圆轨道导航卫星运行高度约 2.15 万 km，三轨面均匀分布为全球授时定位提供支撑。",
            sourceUrl = "https://www.cnsa.gov.cn/"
        ),
        Destination(
            "geo_station", "地球静止轨道 · 高轨气象观测站", "地球同步轨道 · 高度约 35,786 km", DestKind.SPACE_STATION,
            35_786.0, 0.0, colorArgb = 0xFF4DD0E1L, ticketDeposit = 18, minMinutes = 35, defaultMinutes = 40,
            orbitalHeightOrPeriodZh = "轨道高度约 35,786 km · 公转周期 23 小时 56 分 4 秒 · 倾角 0°",
            descriptionZh = "赤道上空同步轨道上的航天器相对地面保持近似静止，是通信广播与气象卫星的黄金轨道。",
            sourceUrl = "https://www.nasa.gov/general/orbits-and-satellites/"
        ),
        Destination(
            "moon_mare", "月球 · 静海着陆区", "地月转移 · 距地球平均 384,400 km", DestKind.MOON,
            384_400.0, 0.0, planetKey = "moon", colorArgb = 0xFFD6D9E0L, ticketDeposit = 20, minMinutes = 45, defaultMinutes = 50,
            orbitalHeightOrPeriodZh = "平均距离 384,400 km（近地点约 363,300 / 远地点约 405,500 km）",
            descriptionZh = "静海（Mare Tranquillitatis）位于月球正面东侧月海，是人类首次登月着陆区所在地。",
            sourceUrl = "https://nssdc.gsfc.nasa.gov/planetary/factsheet/moonfact.html"
        ),
        Destination(
            "moon_south", "月球南极 · 永昼峰极地站", "地月转移 · 极地永久阴影区勘测", DestKind.MOON,
            384_500.0, 0.0, planetKey = "moon", colorArgb = 0xFFB0BEC5L, ticketDeposit = 21, minMinutes = 45, defaultMinutes = 50,
            orbitalHeightOrPeriodZh = "距地约 38.45 万 km · 月球南极存在水冰资源与长时间光照峰脊",
            descriptionZh = "月球南极附近部分山脊全年光照比例极高，邻近永久阴影坑可能存在水冰，是国际深空探测热点区域。",
            sourceUrl = "https://nssdc.gsfc.nasa.gov/planetary/factsheet/moonfact.html"
        ),
        Destination(
            "em_l1", "地月 L1 拉格朗日门户", "地月平动点 · 距地球约 44.89 万 km", DestKind.SPACE_STATION,
            448_900.0, 0.0, colorArgb = 0xFFB2DFDBL, ticketDeposit = 24, minMinutes = 45, defaultMinutes = 50,
            orbitalHeightOrPeriodZh = "距地球约 448,900 km · 位于地球与月球之间的引力平衡走廊",
            descriptionZh = "地月 L1 点位于地球与月球连线之间，适合作为地月中继通信与深空转移停靠节点。",
            sourceUrl = "https://science.nasa.gov/solar-system/moon/lagrange-points/"
        ),
        Destination(
            "em_l2_sun", "日地 L2 深空望远镜泊位", "日地平动点 · 距地球约 150 万 km", DestKind.SPACE_STATION,
            1_500_000.0, 0.0, colorArgb = 0xFF80CBC4L, ticketDeposit = 28, minMinutes = 55, defaultMinutes = 60,
            orbitalHeightOrPeriodZh = "距地球约 150 万 km · 背向太阳的深空低温观测走廊",
            descriptionZh = "日地拉格朗日 L2 点远离地球热辐射与强光干扰，詹姆斯·韦伯空间望远镜即在日地 L2 晕轨道运行。",
            sourceUrl = "https://science.nasa.gov/mission/webb/"
        ),
        Destination(
            "parker_helio", "帕克太阳探测器 · 近日轨道段", "内日球层深空航段 · 近日参考 610 万 km", DestKind.PLANET,
            6_100_000.0, 0.0, colorArgb = 0xFFFFB74DL, ticketDeposit = 30, minMinutes = 60, defaultMinutes = 65,
            orbitalHeightOrPeriodZh = "近日点距太阳表面约 610 万 km · 人类迄今最近太阳飞掠纪录量级",
            descriptionZh = "帕克太阳探测器多次飞掠日冕外缘，借助金星引力弹弓不断压低近日点，其轨道段是检验太阳风模型的天然实验场。",
            sourceUrl = "https://science.nasa.gov/mission/parker-solar-probe/"
        ),
        Destination(
            "mercury_orbit", "水星 · 水星盆地观测轨道", "内行星 · 今日距离实时计算", DestKind.PLANET,
            0.0, 0.0, planetKey = "mercury", colorArgb = 0xFFBCAAA4L, ticketDeposit = 28, minMinutes = 65, defaultMinutes = 75,
            orbitalHeightOrPeriodZh = "轨道半长轴 0.387 AU · 偏心率 0.2056 · 公转周期 87.97 天",
            descriptionZh = "太阳系最小且最靠近太阳的行星；距离按今日真实开普勒行星位置与地球实时距离计算。",
            sourceUrl = "https://ssd.jpl.nasa.gov/planets/approx_pos.html"
        ),
        Destination(
            "venus_orbit", "金星 · 云层观测轨道", "内行星 · 今日距离实时计算", DestKind.PLANET,
            0.0, 0.0, planetKey = "venus", colorArgb = 0xFFE8C97AL, ticketDeposit = 30, minMinutes = 70, defaultMinutes = 80,
            orbitalHeightOrPeriodZh = "轨道半长轴 0.723 AU · 公转周期 224.7 天 · 浓硫酸云遮盖表面",
            descriptionZh = "距离按今日真实开普勒行星位置与地球实时距离计算，航线按当前窗口相位绘制。",
            sourceUrl = "https://ssd.jpl.nasa.gov/planets/approx_pos.html"
        ),
        Destination(
            "mars_utyopia", "火星 · 乌托邦平原", "行星际转移 · 今日距离实时计算", DestKind.PLANET,
            0.0, 0.0, planetKey = "mars", colorArgb = 0xFFE06A47L, ticketDeposit = 32, minMinutes = 75, defaultMinutes = 85,
            orbitalHeightOrPeriodZh = "轨道半长轴 1.524 AU · 偏心率 0.0934 · 公转周期 686.98 天",
            descriptionZh = "乌托邦平原是火星北半球巨大撞击平原；实时距离随日期变化，推荐航行时长随之联动。",
            sourceUrl = "https://ssd.jpl.nasa.gov/planets/approx_pos.html"
        ),
        Destination(
            "ceres_belt", "谷神星 · 小行星带主枢纽", "主小行星带 · 平均轨道半径约 2.77 AU", DestKind.PLANET,
            2.766 * AU_KM, 0.0, colorArgb = 0xFFA1887FL, ticketDeposit = 38, minMinutes = 80, defaultMinutes = 85,
            orbitalHeightOrPeriodZh = "平均轨道半径约 2.766 AU（约 4.14 亿 km）· 直径约 940 km",
            descriptionZh = "谷神星是主小行星带中体积最大的天体，曾被黎明号探测器环绕探测；此处按平均日心轨道半径作参考距离。",
            sourceUrl = "https://science.nasa.gov/solar-system/dwarf-planets/ceres/"
        ),
        Destination(
            "europa", "木卫二 · 冰壳轨道站", "外行星系统 · 今日距离实时计算", DestKind.PLANET,
            0.0, 0.0, planetKey = "jupiter", colorArgb = 0xFFC7A882L, ticketDeposit = 44, minMinutes = 85, defaultMinutes = 90,
            orbitalHeightOrPeriodZh = "木星轨道半长轴 5.203 AU · 木卫二绕木星公转周期 3.55 天",
            descriptionZh = "木卫二冰壳下被认为存在全球性液态海洋，目的地为木星系统外围停泊轨道。",
            sourceUrl = "https://science.nasa.gov/jupiter/moons/europa/"
        ),
        Destination(
            "ganymede", "木卫三 · 木星深空中继港", "外行星卫星系统 · 今日距离实时计算", DestKind.MOON,
            0.0, 0.0, planetKey = "jupiter", colorArgb = 0xFFD7CCC8L, ticketDeposit = 45, minMinutes = 85, defaultMinutes = 90,
            orbitalHeightOrPeriodZh = "太阳系最大卫星（直径约 5262 km）· 木星半长轴 5.203 AU",
            descriptionZh = "木卫三比水星还大，拥有自身磁场；航线抵达木星系统外的深空中继轨道。",
            sourceUrl = "https://science.nasa.gov/jupiter/moons/ganymede/"
        ),
        Destination(
            "saturn_ring", "土星环 · 卡西尼环缝观景站", "外行星 · 冰粒环带观测", DestKind.PLANET,
            0.0, 0.0, planetKey = "saturn", colorArgb = 0xFFE3C888L, ticketDeposit = 50, minMinutes = 85, defaultMinutes = 90,
            orbitalHeightOrPeriodZh = "轨道半长轴 9.537 AU · 公转周期 29.46 年 · 主环宽约 7 万 km",
            descriptionZh = "土星主环主要由水冰颗粒组成，环平面与赤道平行；航线抵达土星环外侧安全观测轨道。",
            sourceUrl = "https://ssd.jpl.nasa.gov/planets/approx_pos.html"
        ),
        Destination(
            "enceladus", "土卫二 · 冰羽喷泉观测点", "土星卫星 · 今日距离实时计算", DestKind.MOON,
            0.0, 0.0, planetKey = "saturn", colorArgb = 0xFFE0F7FAL, ticketDeposit = 52, minMinutes = 85, defaultMinutes = 90,
            orbitalHeightOrPeriodZh = "土星半长轴 9.537 AU · 南极冰裂隙喷射水汽羽流",
            descriptionZh = "土卫二南极虎纹裂缝持续喷出冰晶与水汽羽流，是研究冰卫星地下海洋的重要窗口。",
            sourceUrl = "https://science.nasa.gov/saturn/moons/enceladus/"
        ),
        Destination(
            "uranus_orbit", "天王星 · 冰巨星极轨站", "冰巨星轨道 · 今日距离实时计算", DestKind.PLANET,
            0.0, 0.0, planetKey = "uranus", colorArgb = 0xFF80DEEAL, ticketDeposit = 56, minMinutes = 90, defaultMinutes = 95,
            orbitalHeightOrPeriodZh = "轨道半长轴 19.19 AU · 自转轴倾角约 97.77° 近乎躺着公转",
            descriptionZh = "天王星自转轴几乎倒在轨道平面上，独特的季节与青蓝色大气层构成冰巨星典型景观。",
            sourceUrl = "https://ssd.jpl.nasa.gov/planets/approx_pos.html"
        ),
        Destination(
            "neptune_orbit", "海王星 · 海卫一外轨站", "远日冰巨星 · 今日距离实时计算", DestKind.PLANET,
            0.0, 0.0, planetKey = "neptune", colorArgb = 0xFF5C6BC0L, ticketDeposit = 60, minMinutes = 90, defaultMinutes = 95,
            orbitalHeightOrPeriodZh = "轨道半长轴 30.07 AU · 公转周期约 164.8 年 · 太阳系最快超音速风暴带",
            descriptionZh = "海王星是最外侧的冰巨星，凭借深蓝色云顶风暴与海卫一逆行轨道成为外太阳系航标。",
            sourceUrl = "https://ssd.jpl.nasa.gov/planets/approx_pos.html"
        ),
        Destination(
            "sedna_orbit", "塞德娜 · 内奥尔特云轨道段", "外日球层远日天体 · 近日参考约 76 AU", DestKind.PLANET,
            76.0 * AU_KM, 0.0, colorArgb = 0xFFEF9A9AL, ticketDeposit = 66, minMinutes = 100, defaultMinutes = 105,
            orbitalHeightOrPeriodZh = "近日点约 76 AU · 公转周期约 11,400 年 · 极椭圆轨道",
            descriptionZh = "塞德娜是轨道周期超万年的内奥尔特云候选天体，此处按近日点参考距离 76 AU 折算航程。",
            sourceUrl = "https://ssd.jpl.nasa.gov/"
        ),
        Destination(
            "heliopause", "日球层顶 · 太阳风边界航标", "太阳风与外星际空间交界 · 约 120 AU", DestKind.PLANET,
            120.0 * AU_KM, 0.0, colorArgb = 0xFF90A4AEL, ticketDeposit = 72, minMinutes = 105, defaultMinutes = 105,
            orbitalHeightOrPeriodZh = "参考距离约 120 AU（约 179 亿 km）· 太阳风粒子密度在此骤降",
            descriptionZh = "日球层顶是太阳风顶托起的磁层泡外边界，旅行者探测器先后越过此处进入星际空间。",
            sourceUrl = "https://science.nasa.gov/mission/voyager/"
        ),
        Destination(
            "oort_cloud_inner", "奥尔特云内缘 · 彗星源航道标", "太阳系引力边缘内侧 · 约 2,000 AU", DestKind.PLANET,
            2_000.0 * AU_KM, 0.0, colorArgb = 0xFFB0BEC5L, ticketDeposit = 80, minMinutes = 110, defaultMinutes = 115,
            orbitalHeightOrPeriodZh = "参考距离 2,000 AU（约 3.0×10¹¹ km）· 冰质彗星储库内缘",
            descriptionZh = "奥尔特云被认为是长周期彗星的发源地；本航线取 2,000 AU 作为内缘均匀距离参考锚点。",
            sourceUrl = "https://science.nasa.gov/solar-system/oort-cloud/"
        ),
        Destination(
            "oort_mid", "奥尔特云中段 · 深寒引力航道", "太阳系最外缘彗星云 · 约 8,000 AU", DestKind.PLANET,
            8_000.0 * AU_KM, 0.0, colorArgb = 0xFFB3E5FCL, ticketDeposit = 86, minMinutes = 115, defaultMinutes = 120,
            orbitalHeightOrPeriodZh = "参考距离 8,000 AU（约 1.2×10¹² km）· 阳光仅为地球处的百万分之一",
            descriptionZh = "奥尔特云中段距太阳数千天文单位，引力束缚微弱，属于真正需要深空远航耐心才能走到的边界。",
            sourceUrl = "https://science.nasa.gov/solar-system/oort-cloud/"
        ),
        Destination(
            "proxima_b", "比邻星 b · 半人马座星系", "星际跃迁航程 · 4.25 光年", DestKind.STAR_SYSTEM,
            4.2465 * LY_KM, 4.2465, starRaHours = 14.4954, starDecDeg = -62.6795, colorArgb = 0xFFFF7A59L, ticketDeposit = 96, minMinutes = 135, defaultMinutes = 140,
            orbitalHeightOrPeriodZh = "距太阳 4.2465 光年 · 宿主为 M5.5V 红矮星 · 行星公转周期约 11.2 天",
            descriptionZh = "距离、赤经纬坐标均为真实恒星参数；几十分钟专注对应的是星舰时间尺度映射的星际航程模拟。",
            sourceUrl = "https://simbad.u-strasbg.fr/simbad/sim-basic?Ident=Proxima+Centauri"
        ),
        Destination(
            "barnard_star", "巴纳德星 · 高速自行星港", "近邻红矮星航程 · 5.96 光年", DestKind.STAR_SYSTEM,
            5.958 * LY_KM, 5.958, starRaHours = 17.9636, starDecDeg = 4.6934, colorArgb = 0xFFFF8A65L, ticketDeposit = 102, minMinutes = 140, defaultMinutes = 140,
            orbitalHeightOrPeriodZh = "距太阳 5.958 光年 · M4V 红矮星 · 自行最大的恒星",
            descriptionZh = "巴纳德星是天球上自行最大的恒星，每年相对背景恒星移动约 10.3 角秒，位于蛇夫座方向。",
            sourceUrl = "https://simbad.u-strasbg.fr/simbad/sim-basic?Ident=Barnard%27s+star"
        ),
        Destination(
            "sirius_orbital", "天狼星 A · 双星伴飞轨道", "星际航程 · 8.60 光年", DestKind.STAR_SYSTEM,
            8.6 * LY_KM, 8.6, starRaHours = 6.7525, starDecDeg = -16.7161, colorArgb = 0xFFB3E5FCL, ticketDeposit = 108, minMinutes = 140, defaultMinutes = 145,
            orbitalHeightOrPeriodZh = "距太阳 8.60 光年 · 视星等 -1.46 · 白矮星伴星天狼 B 轨道周期约 50 年",
            descriptionZh = "夜空中最亮恒星，蓝白色强光与大质量伴星双星轨道交汇是深空航线的重要航标。",
            sourceUrl = "https://simbad.u-strasbg.fr/simbad/sim-basic?Ident=Sirius"
        ),
        Destination(
            "eps_eridani", "天苑四 · 尘埃盘外缘站", "类太阳恒星航程 · 10.52 光年", DestKind.STAR_SYSTEM,
            10.52 * LY_KM, 10.52, starRaHours = 3.5487, starDecDeg = -9.4583, colorArgb = 0xFFFFD54FL, ticketDeposit = 112, minMinutes = 140, defaultMinutes = 145,
            orbitalHeightOrPeriodZh = "距太阳 10.52 光年 · K2V 橙矮星 · 年龄约 4–8 亿年的年轻恒星",
            descriptionZh = "天苑四是一颗比太阳更年轻活跃的橙矮星，周围尘埃盘与行星系统结构是行星形成研究的天然实验室。",
            sourceUrl = "https://simbad.u-strasbg.fr/simbad/sim-basic?Ident=Epsilon+Eridani"
        ),
        Destination(
            "procyon_orb", "南河三 · 黄白双星航线", "小犬座 α 航程 · 11.46 光年", DestKind.STAR_SYSTEM,
            11.46 * LY_KM, 11.46, starRaHours = 7.6550, starDecDeg = 5.2250, colorArgb = 0xFFFFF59DL, ticketDeposit = 114, minMinutes = 140, defaultMinutes = 145,
            orbitalHeightOrPeriodZh = "距太阳 11.46 光年 · F5IV-V 黄白主序亚巨星 · 伴星为白矮星",
            descriptionZh = "南河三与参宿四、天狼星在冬夜星空中构成冬季大三角的明亮顶点，拥有约 41 年周期的白矮星伴星。",
            sourceUrl = "https://simbad.u-strasbg.fr/simbad/sim-basic?Ident=Procyon"
        ),
        Destination(
            "altair_port", "牛郎星（河鼓二）· 夏季大三角航标", "天鹰座 α 航程 · 16.73 光年", DestKind.STAR_SYSTEM,
            16.73 * LY_KM, 16.73, starRaHours = 19.8464, starDecDeg = 8.8683, colorArgb = 0xFFE1BEE7L, ticketDeposit = 120, minMinutes = 140, defaultMinutes = 145,
            orbitalHeightOrPeriodZh = "距太阳 16.73 光年 · A7V 白色主序星 · 自转快呈扁球状",
            descriptionZh = "天鹰座最亮星，与织女星隔银河相望；高速自转使其赤道温度明显低于两极。",
            sourceUrl = "https://simbad.u-strasbg.fr/simbad/sim-basic?Ident=Altair"
        ),
        Destination(
            "vega_ring", "织女星 · 北天航标环", "星际航程 · 25.04 光年", DestKind.STAR_SYSTEM,
            25.04 * LY_KM, 25.04, starRaHours = 18.6156, starDecDeg = 38.7837, colorArgb = 0xFF9FA8DAL, ticketDeposit = 130, minMinutes = 145, defaultMinutes = 150,
            orbitalHeightOrPeriodZh = "距太阳 25.04 光年 · 光谱型 A0V · 夏季大三角顶点之一",
            descriptionZh = "夏夜星空著名蓝白亮星，距离与赤经纬取自真实星表；适合长时段深度专注航行。",
            sourceUrl = "https://simbad.u-strasbg.fr/simbad/sim-basic?Ident=Vega"
        ),
        Destination(
            "trappist_e", "TRAPPIST-1e · 宜居带红矮星系", "星际航程 · 40.66 光年", DestKind.STAR_SYSTEM,
            40.66 * LY_KM, 40.66, starRaHours = 23.1138, starDecDeg = -5.0419, colorArgb = 0xFFFF8A65L, ticketDeposit = 142, minMinutes = 150, defaultMinutes = 150,
            orbitalHeightOrPeriodZh = "距太阳 40.66 光年 · 7 颗岩质行星 · e 星公转周期约 6.1 天",
            descriptionZh = "宝瓶座方向的超冷红矮星多行星系统；星图在本地恒星罗盘内标注其相对太阳的真实方位。",
            sourceUrl = "https://exoplanetarchive.ipac.caltech.edu/"
        ),
        Destination(
            "polaris_beacon", "北极星（勾陈一）· 北天极灯塔", "深空导航航程 · 433 光年", DestKind.STAR_SYSTEM,
            433.0 * LY_KM, 433.0, starRaHours = 2.5303, starDecDeg = 89.2641, colorArgb = 0xFFFFF59DL, ticketDeposit = 160, minMinutes = 160, defaultMinutes = 160,
            orbitalHeightOrPeriodZh = "距太阳约 433 光年 · F7Ib 经典造父变星 · 自转轴指向北天极",
            descriptionZh = "北极星位于小熊座 α，因靠近北天极成为北半球天然指北航标；距离取自 Gaia 视差量级。",
            sourceUrl = "https://simbad.u-strasbg.fr/simbad/sim-basic?Ident=Polaris"
        ),
        Destination(
            "pleiades_gate", "昴宿星团（七姊妹）· 星团之门", "疏散星团航程 · 444 光年", DestKind.STAR_SYSTEM,
            444.0 * LY_KM, 444.0, starRaHours = 3.7903, starDecDeg = 24.1050, colorArgb = 0xFF90CAF9L, ticketDeposit = 164, minMinutes = 160, defaultMinutes = 160,
            orbitalHeightOrPeriodZh = "距太阳约 444 光年 · M45 疏散星团 · 含炽热蓝色 B 型恒星",
            descriptionZh = "金牛座昴宿星团是裸眼最容易分辨的年轻疏散星团之一，周围包裹着蓝色反射星云。",
            sourceUrl = "https://simbad.u-strasbg.fr/simbad/sim-basic?Ident=M45"
        ),
        Destination(
            "orion_nebula_port", "猎户座大星云 · 恒星摇篮站", "星际分子云航程 · 约 1,344 光年", DestKind.STAR_SYSTEM,
            1_344.0 * LY_KM, 1_344.0, starRaHours = 5.5880, starDecDeg = -5.3911, colorArgb = 0xFFCE93D8L, ticketDeposit = 176, minMinutes = 165, defaultMinutes = 165,
            orbitalHeightOrPeriodZh = "距太阳约 1,344 光年 · M42 电离氢区 · 四边形聚星照亮气体",
            descriptionZh = "猎户座大星云是距离地球最近的大质量恒星形成区之一，内部年轻恒星紫外辐射使氢气电离发光。",
            sourceUrl = "https://simbad.u-strasbg.fr/simbad/sim-basic?Ident=M42"
        ),
        Destination(
            "galactic_center", "银河系中心 · 人马座 A* 外围站", "跨银河航程 · 约 26,670 光年", DestKind.GALACTIC_CORE,
            26_670.0 * LY_KM, 26_670.0, starRaHours = 17.7611, starDecDeg = -29.0078, colorArgb = 0xFFFFD54FL, ticketDeposit = 220, minMinutes = 180, defaultMinutes = 180,
            orbitalHeightOrPeriodZh = "太阳距银心约 26,670 光年（8.178 kpc）· 黑洞质量约 415 万 M☉",
            descriptionZh = "沿银道面穿过猎户支臂、人马臂直达银核方向的史诗级航线，建议 3 小时连续深度专注才能走完全程。",
            sourceUrl = "https://ui.adsabs.harvard.edu/abs/2022A%26A...657L...3G"
        )
    )

    /** 全量真实天文目的地（36 个，覆盖均匀距离档 D1–D12）；min/default 字段与今日距离公式对齐。 */
    val destinations: List<Destination> = rawDestinations.map { d ->
        val m = suggestedMinutesForDistanceKm(d.distanceKmOn(LocalDate.now()))
        d.copy(minMinutes = m, defaultMinutes = m)
    }

    // ------------------------------------------------------------ 均匀对数距离分档与距离正比时长

    /** 均匀对数距离分档参数：每档固定 1.3 个 log10(km) 宽度（相邻档等比约 19.95 倍），从 100 km 均匀覆盖至约 4.2 万光年。 */
    const val BAND_LOG_START = 2.0
    const val BAND_LOG_STEP = 1.3
    const val RANGE_BAND_COUNT = 12

    fun rangeBandOf(km: Double): Int {
        if (km.isNaN() || km <= 0.0) return 1
        val idx = ((kotlin.math.log10(km) - BAND_LOG_START) / BAND_LOG_STEP).toInt()
        return idx.coerceIn(0, RANGE_BAND_COUNT - 1) + 1
    }

    fun rangeBandLowerKm(band: Int): Double = Math.pow(10.0, BAND_LOG_START + (band.coerceIn(1, RANGE_BAND_COUNT) - 1) * BAND_LOG_STEP)
    fun rangeBandUpperKm(band: Int): Double = Math.pow(10.0, BAND_LOG_START + band.coerceIn(1, RANGE_BAND_COUNT) * BAND_LOG_STEP)

    fun rangeBandLabel(band: Int): String {
        val b = band.coerceIn(1, RANGE_BAND_COUNT)
        return "D$b（" + formatDistanceKm(rangeBandLowerKm(b)) + " ~ " + formatDistanceKm(rangeBandUpperKm(b)) + "）"
    }

    /** 距离正比航行专注时长公式：按 log10(距离) 从 390 km→30 分钟平滑映射到银心 26,670 光年→180 分钟，5 分钟取整（星舰最低 30 分钟）。 */
    fun suggestedMinutesForDistanceKm(km: Double): Int {
        val safeKm = if (km.isNaN() || km <= 0.0) 390.0 else km
        val logMin = kotlin.math.log10(390.0)
        val logSpan = kotlin.math.log10(26_670.0 * LY_KM) - logMin
        val u = ((kotlin.math.log10(safeKm) - logMin) / logSpan).coerceIn(0.0, 1.0)
        val raw = 30.0 + 150.0 * Math.pow(u, 0.94)
        return (kotlin.math.round(raw / 5.0).toInt() * 5).coerceIn(30, 180)
    }

    fun destination(id: String): Destination = destinations.firstOrNull { it.id == id } ?: destinations.first()

    /** 舱位等级：商务舱（前排独立宽座）与经济舱（后舱全景舷窗四联座）。 */
    enum class SeatClass(val labelZh: String) { BUSINESS("商务舱"), ECONOMY("经济舱") }

    data class CabinSeat(
        val id: String, val code: String, val nameZh: String, val descZh: String,
        val viewKind: ViewKind,
        val seatClass: SeatClass = SeatClass.ECONOMY,
        val priceCoins: Int = 100,       // 该座位标价押金（工分）：不同位置价格不同，经济基础座 100 工分
        val gridRow: Int = 0,            // 所属舱段内排号（0 起）
        val gridCol: Int = 0             // 列号：商务舱 0..1（左右独立宽座），经济舱 0..3（A C 过道 D F）
    )
    enum class ViewKind { COMMAND_DECK, PORT_WINDOW, STARBOARD_WINDOW, QUIET_POD, ENGINE_AFT }

    /** 共 18 席：商务舱 3 排×2 座（01–03 排）+ 经济舱 3 排×4 座（05–07 排），供舱位俯视图点选。 */
    val cabinSeats: List<CabinSeat> = listOf(
        // 商务舱（独立宽座）
        CabinSeat("command", "01A", "舰长领航商务舱 · 01A", "前舱宽幅前视舷窗与全息仪表台，商务宽座带腿托与按摩支撑", ViewKind.COMMAND_DECK, SeatClass.BUSINESS, 180, 0, 0),
        CabinSeat("biz_01f", "01F", "舰长领航商务舱 · 01F", "前舱右侧独立宽座，正对航线全息投影，头等视角看点火升空", ViewKind.COMMAND_DECK, SeatClass.BUSINESS, 180, 0, 1),
        CabinSeat("quiet_c", "02A", "静音商务舱 · 柔光静滞 02A", "遮光弧顶与椭圆天窗、独立降噪静滞区，适合长时深度阅读", ViewKind.QUIET_POD, SeatClass.BUSINESS, 168, 1, 0),
        CabinSeat("biz_02f", "02F", "静音商务舱 · 星幕静卧 02F", "商务宽座配星幕顶灯与头枕侧翼，微重力巡航最放松", ViewKind.QUIET_POD, SeatClass.BUSINESS, 168, 1, 1),
        CabinSeat("biz_03a", "03A", "左舷观景商务舱 · 03A", "商务舱独享大圆舷窗，近距离看地球弧线与助推分离", ViewKind.PORT_WINDOW, SeatClass.BUSINESS, 160, 2, 0),
        CabinSeat("biz_03f", "03F", "右舷观景商务舱 · 03F", "商务舱大圆舷窗面向深空恒星方向，商务级静音腿托", ViewKind.STARBOARD_WINDOW, SeatClass.BUSINESS, 160, 2, 1),
        // 经济舱（四联座：0=A 左窗 1=C 左中 2=D 右中 3=F 右窗）
        CabinSeat("port_a", "05A", "经济舱左舷观景座 · 05A", "经济舱靠窗位，大圆舷窗看蓝色大气层与地球弧线", ViewKind.PORT_WINDOW, SeatClass.ECONOMY, 110, 0, 0),
        CabinSeat("e_05c", "05C", "经济舱标准座 · 05C", "经济舱标准航座（基础押金 100 工分），视野均衡适合专注", ViewKind.QUIET_POD, SeatClass.ECONOMY, 100, 0, 1),
        CabinSeat("e_05d", "05D", "经济舱中道宽座 · 05D", "经济舱中排座（押金 100 工分），前视航电信息屏视角", ViewKind.COMMAND_DECK, SeatClass.ECONOMY, 100, 0, 2),
        CabinSeat("starboard_a", "05F", "经济舱右舷观景座 · 05F", "经济舱靠窗位，巡航时面向深空恒星与行星接近方向", ViewKind.STARBOARD_WINDOW, SeatClass.ECONOMY, 110, 0, 3),
        CabinSeat("e_06a", "06A", "经济舱左舷观景座 · 06A", "靠窗看左舷发射塔架与海面航迹，押金 110 工分", ViewKind.PORT_WINDOW, SeatClass.ECONOMY, 110, 1, 0),
        CabinSeat("e_06c", "06C", "经济舱标准座 · 06C", "经济舱标准航座（押金 100 工分），安静居中不受打扰", ViewKind.QUIET_POD, SeatClass.ECONOMY, 100, 1, 1),
        CabinSeat("e_06d", "06D", "经济舱中道座 · 06D", "经济舱标准航座（押金 100 工分），带个人航迹小屏", ViewKind.COMMAND_DECK, SeatClass.ECONOMY, 100, 1, 2),
        CabinSeat("e_06f", "06F", "经济舱右舷观景座 · 06F", "靠窗看右舷星空与月球轨道方向，押金 110 工分", ViewKind.STARBOARD_WINDOW, SeatClass.ECONOMY, 110, 1, 3),
        CabinSeat("e_07a", "07A", "经济舱左舷观景座 · 07A", "尾段左舷窗位，后段可看分离助推器远去（押金 110 工分）", ViewKind.PORT_WINDOW, SeatClass.ECONOMY, 110, 2, 0),
        CabinSeat("e_07c", "07C", "经济舱静音座 · 07C", "经济舱标准航座（押金 100 工分），近静音舱段", ViewKind.QUIET_POD, SeatClass.ECONOMY, 100, 2, 1),
        CabinSeat("engine_d", "07D", "尾舱动力观察座 · 07D", "面向尾部发动机组视角，点火段看马赫环与尾焰喷射最震撼", ViewKind.ENGINE_AFT, SeatClass.ECONOMY, 120, 2, 2),
        CabinSeat("e_07f", "07F", "经济舱右舷观景座 · 07F", "尾段右舷窗位，视角开阔（押金 110 工分）", ViewKind.STARBOARD_WINDOW, SeatClass.ECONOMY, 110, 2, 3)
    )

    /**
     * 自研原创火箭型号（v2.25.0 明确 Rank 分级）：
     * Rank 越高（助推器越多/运力越强）可抵达的目的地射程 tier 越高（能去更远的地方），同时座位押金基准也越高。
     * isTrialRocket=true 的小型体验箭（流萤）对所有用户（含新注册用户与专注时长不足者）免费开放试用（0 押金）。
     */
    data class RocketModel(
        val id: String, val nameZh: String, val shortName: String, val taglineZh: String,
        val bodyColorArgb: Long, val accentColorArgb: Long, val plumeColorArgb: Long,
        val boosterCount: Int, val engineCount: Int, val lengthRatio: Float, val gridFins: Boolean,
        val rank: Int = 1,
        val maxRangeTier: Int = 1,
        val rangeLabelZh: String = "近地轨道",
        val isTrialRocket: Boolean = false,
        val ecoColumns: Int = 4,
        val depositFactor: Double = 1.0,
        val maxRangeBand: Int = 2,
        val thrustValue: Double = 60.0
    )

    /** 列表按 Rank 1 → Rank 4 升序排列，便于用户一眼看出由小到大、由近及远的等级梯度。 */
    val rocketModels: List<RocketModel> = listOf(
        RocketModel(
            "liuying", "流萤 · 小型近轨灵巧舰", "流萤", "灵巧小型箭体 · 低押入场 · 近地轨道主力", 0xFFFFFFFFL, 0xFF10B981L, 0xFFFFCA28L, 0, 1, 0.86f, false,
            rank = 1, maxRangeTier = 1, rangeLabelZh = "D1–D2 近地轨道（天宫/ISS/太阳同步）", isTrialRocket = false, ecoColumns = 3,
            depositFactor = 0.4, maxRangeBand = 1, thrustValue = 60.0
        ),
        RocketModel(
            "qingluan", "青鸾 · 银翼单芯星舰", "青鸾", "银灰金属流线箭体 · 地月与平动点航线", 0xFFCFD8DCL, 0xFF37474FL, 0xFF4FC3F7L, 0, 3, 1.14f, true,
            rank = 2, maxRangeTier = 2, rangeLabelZh = "D1–D4 近地轨道、月球与拉格朗日门户", isTrialRocket = false, ecoColumns = 4,
            depositFactor = 0.8, maxRangeBand = 3, thrustValue = 98.0
        ),
        RocketModel(
            "chixiao", "赤霄 · 双助推行星际火箭", "赤霄", "白身朱纹重推 · 五机并联行星际主力", 0xFFF8FAFCL, 0xFFE53935L, 0xFFFF7043L, 2, 5, 1.0f, true,
            rank = 3, maxRangeTier = 3, rangeLabelZh = "D1–D6 地月系、内行星与木土外行星", isTrialRocket = false, ecoColumns = 4,
            depositFactor = 1.0, maxRangeBand = 5, thrustValue = 140.0
        ),
        RocketModel(
            "yaoguang", "瑶光 · 四助推深空巡天舰", "瑶光", "靛蓝金环四助推 · 高推重比跨星际旗舰构型", 0xFFF1F5F9L, 0xFF2563EBL, 0xFF818CF8L, 4, 7, 1.08f, false,
            rank = 4, maxRangeTier = 6, rangeLabelZh = "D1–D12 全射程 · 外行星、恒星际至银心", isTrialRocket = false, ecoColumns = 4,
            depositFactor = 1.2, maxRangeBand = 12, thrustValue = 210.0
        )
    )

    // ------------------------------------------------------------ 四种可独立选择的助推构型

    data class BoosterOption(
        val id: String,
        val nameZh: String,
        val shortName: String,
        val boosterCount: Int,
        val rangeBandBonus: Int,
        val thrustValue: Double,
        val depositFactor: Double,
        val profitRateBonus: Double,
        val plumeColorArgb: Long,
        val taglineZh: String
    ) {
        /** 把所选助推构型映射到火箭外观与组合推力射程参数（射程由「火箭推力+助推推力」组合决定，非固定绑定）。 */
        fun applyTo(rocket: RocketModel): RocketModel {
            val maxKm = maxReachableKmFor(rocket, this)
            val effBand = rangeBandOf(maxKm)
            return rocket.copy(
                boosterCount = boosterCount,
                plumeColorArgb = plumeColorArgb,
                maxRangeBand = effBand,
                maxRangeTier = (effBand + 1) / 2,
                taglineZh = rocket.taglineZh.substringBefore(" ·") + " · 组合推力 ${combinedThrust(rocket, this).toInt()}"
            )
        }
    }

    val boosterOptions: List<BoosterOption> = listOf(
        BoosterOption("b_solo", "单芯轻装助推组", "单芯直推", 0, 0, 0.0, 1.00, 0.00, 0xFF4FC3F7, "附加推力 0 · 0 台外挂 · 干净流线尾焰"),
        BoosterOption("b_dual", "双翼并联助推组", "双助推", 2, 0, 15.0, 1.15, 0.05, 0xFFFFCA28, "附加推力 +15 · 2 台对称助推 · 回报利率 +5%"),
        BoosterOption("b_quad", "四束深空助推组", "四助推", 4, 1, 55.0, 1.35, 0.10, 0xFFFF7043, "附加推力 +55 · 4 台深空助推 · 回报利率 +10%"),
        BoosterOption("b_heavy", "六联远航助推组", "六助推", 6, 2, 130.0, 1.60, 0.16, 0xFF818CF8, "附加推力 +130 · 6 台重型助推 · 回报利率 +16%")
    )

    fun boosterOption(id: String): BoosterOption = boosterOptions.firstOrNull { it.id == id } ?: boosterOptions.first()

    fun defaultBoosterIdForRocket(rocketId: String): String = when (rocketId) {
        "liuying" -> "b_solo"
        "qingluan" -> "b_solo"
        "chixiao" -> "b_dual"
        else -> "b_quad"
    }

    fun rocketModel(id: String): RocketModel = rocketModels.firstOrNull { it.id == id } ?: rocketModels.first()

    /** 目的地射程等级 tier（1..6）：由均匀对数距离档 D1–D12 两档合并一级导出，保持与旧契约口径一致。 */
    fun rangeTierOf(dest: Destination, date: LocalDate = LocalDate.now()): Int = (rangeBandOf(dest.distanceKmOn(date)) + 1) / 2

    fun canReach(rocket: RocketModel, dest: Destination, date: LocalDate = LocalDate.now()): Boolean =
        rangeBandOf(dest.distanceKmOn(date)) <= rocket.maxRangeBand

    // ------------------------------------------------------------ 组合推力射程模型（推力数值组合决定可达距离，非按火箭固定排序）

    /** 组合总推力：火箭本征推力数值 + 助推附加推力数值（两者自由搭配，可交叉组合）。 */
    fun combinedThrust(rocket: RocketModel, booster: BoosterOption): Double = rocket.thrustValue + booster.thrustValue

    /**
     * 由组合推力连续映射的最大可达距离（km）：总推力 60 → 450 km（近地天宫/ISS），总推力 340 → 1e18 km（超越银心）。
     * 不是「R1 固定配 4 个距离、R2 再配一套」的查表，而是推力数值组合经同一物理映射曲线得出距离上限。
     */
    fun maxReachableKmFor(rocket: RocketModel, booster: BoosterOption): Double {
        val t = combinedThrust(rocket, booster)
        val u = ((t - 60.0) / (340.0 - 60.0)).coerceIn(0.0, 1.0)
        val logMin = kotlin.math.log10(450.0)
        val logMax = 18.0
        return Math.pow(10.0, logMin + u * (logMax - logMin))
    }

    fun maxReachableLabelFor(rocket: RocketModel, booster: BoosterOption): String =
        "组合推力 ${combinedThrust(rocket, booster).toInt()} · 射程上限 " + formatDistanceKm(maxReachableKmFor(rocket, booster)) + "（D" + rangeBandOf(maxReachableKmFor(rocket, booster)) + " 档）"

    fun canReachWithBooster(rocket: RocketModel, booster: BoosterOption, dest: Destination, date: LocalDate = LocalDate.now()): Boolean =
        maxReachableKmFor(rocket, booster) >= dest.distanceKmOn(date)

    fun recommendedDestIdForRocket(rocket: RocketModel): String = when (rocket.id) {
        "liuying" -> "tianhe"
        "qingluan" -> "moon_mare"
        "chixiao" -> "mars_utyopia"
        else -> "proxima_b"
    }

    /** 当前火箭+助推射程内距离最远的目的地（切小火箭射程不足或切远射程火箭时自动匹配）。 */
    fun furthestReachableDestId(rocket: RocketModel, booster: BoosterOption, date: LocalDate = LocalDate.now()): String {
        val reachable = destinations.filter { canReachWithBooster(rocket, booster, it, date) }
        return (reachable.maxByOrNull { it.distanceKmOn(date) } ?: destinations.first()).id
    }

    fun minSeatDepositForRocket(rocket: RocketModel): Int =
        cabinSeatsForRocket(rocket.id).minOfOrNull { kotlin.math.round(it.priceCoins * rocket.depositFactor).toInt() }?.coerceAtLeast(10) ?: 40

    /** 流萤小型试用火箭专属紧凑小舱：2 排 × 3 座（A B C 布局）共 6 席（标价为原价 100 工分，免费试用时减免至 0）。 */
    private val liuyingSeats: List<CabinSeat> = listOf(
        CabinSeat("l_01a", "01A", "流萤小舱左舷体验座 · 01A", "小型体验舱靠窗位，看点火离台与蓝色大气弧线", ViewKind.PORT_WINDOW, SeatClass.ECONOMY, 100, 0, 0),
        CabinSeat("l_01b", "01B", "流萤小舱标准体验座 · 01B", "小型体验舱中央标准航座，免费试用首选", ViewKind.QUIET_POD, SeatClass.ECONOMY, 100, 0, 1),
        CabinSeat("l_01c", "01C", "流萤小舱右舷体验座 · 01C", "小型体验舱右舷窗位，看助推分离视角开阔", ViewKind.STARBOARD_WINDOW, SeatClass.ECONOMY, 100, 0, 2),
        CabinSeat("l_02a", "02A", "流萤小舱后左体验座 · 02A", "后排左窗位，看海面发射场远去", ViewKind.PORT_WINDOW, SeatClass.ECONOMY, 100, 1, 0),
        CabinSeat("l_02b", "02B", "流萤小舱后中体验座 · 02B", "后排中座位，平稳安静适合短程专注", ViewKind.QUIET_POD, SeatClass.ECONOMY, 100, 1, 1),
        CabinSeat("l_02c", "02C", "流萤小舱后右体验座 · 02C", "后排右窗位，尾舱级发动机尾焰视角", ViewKind.ENGINE_AFT, SeatClass.ECONOMY, 100, 1, 2)
    )

    /** 青鸾银翼中型舱：商务 1 排×2 席 + 经济 2 排×4 座（A C D F）共 10 席，经济标准 100 工分、商务 160 工分。 */
    private val qingluanSeats: List<CabinSeat> = listOf(
        CabinSeat("q_biz01a", "01A", "青鸾商务领航座 · 01A", "银翼前舱独立宽座，前视航线全息屏", ViewKind.COMMAND_DECK, SeatClass.BUSINESS, 160, 0, 0),
        CabinSeat("q_biz01f", "01F", "青鸾商务领航座 · 01F", "银翼前舱右侧独立宽座，大圆观景舷窗", ViewKind.STARBOARD_WINDOW, SeatClass.BUSINESS, 160, 0, 1),
        CabinSeat("q_e05a", "05A", "青鸾经济左舷座 · 05A", "经济舱靠窗位，看地月转移航迹", ViewKind.PORT_WINDOW, SeatClass.ECONOMY, 110, 0, 0),
        CabinSeat("q_e05c", "05C", "青鸾经济标准座 · 05C", "经济舱标准航座（押金 100 工分），均衡安静", ViewKind.QUIET_POD, SeatClass.ECONOMY, 100, 0, 1),
        CabinSeat("q_e05d", "05D", "青鸾经济中道座 · 05D", "经济舱标准航座（押金 100 工分），前视信息屏", ViewKind.COMMAND_DECK, SeatClass.ECONOMY, 100, 0, 2),
        CabinSeat("q_e05f", "05F", "青鸾经济右舷座 · 05F", "经济舱靠窗位，面向月面静海方向", ViewKind.STARBOARD_WINDOW, SeatClass.ECONOMY, 110, 0, 3),
        CabinSeat("q_e06a", "06A", "青鸾经济后排左窗 · 06A", "后排靠窗观景位（押金 110 工分）", ViewKind.PORT_WINDOW, SeatClass.ECONOMY, 110, 1, 0),
        CabinSeat("q_e06c", "06C", "青鸾经济后排标准 · 06C", "后排标准航座（押金 100 工分）", ViewKind.QUIET_POD, SeatClass.ECONOMY, 100, 1, 1),
        CabinSeat("q_e06d", "06D", "青鸾经济后排中道 · 06D", "后排标准航座（押金 100 工分）", ViewKind.QUIET_POD, SeatClass.ECONOMY, 100, 1, 2),
        CabinSeat("q_e06f", "06F", "青鸾经济后排右窗 · 06F", "后排靠窗观景位（押金 110 工分）", ViewKind.STARBOARD_WINDOW, SeatClass.ECONOMY, 110, 1, 3)
    )

    /** 瑶光四助推旗舰宽体舱：商务 2 排×2 大宽座 + 经济 5 排×4 座（A C D F）共 24 席，押金档位最高（经济 120–140、商务 240–260）。 */
    private val yaoguangSeats: List<CabinSeat> = listOf(
        CabinSeat("y_biz01a", "01A", "瑶光旗舰商务舱 · 01A", "深空旗舰前舱超宽独立座，智能腿托与星幕天窗", ViewKind.COMMAND_DECK, SeatClass.BUSINESS, 260, 0, 0),
        CabinSeat("y_biz01f", "01F", "瑶光旗舰商务舱 · 01F", "深空旗舰前舱超宽独立座，右舷恒星观测大窗", ViewKind.STARBOARD_WINDOW, SeatClass.BUSINESS, 260, 0, 1),
        CabinSeat("y_biz02a", "02A", "瑶光旗舰观景舱 · 02A", "左舷环形观景商务大座，适合超长深空航行", ViewKind.PORT_WINDOW, SeatClass.BUSINESS, 240, 1, 0),
        CabinSeat("y_biz02f", "02F", "瑶光旗舰观景舱 · 02F", "右舷环形观景商务大座，静音微重力舱段", ViewKind.QUIET_POD, SeatClass.BUSINESS, 240, 1, 1)
    ) + listOf(0, 1, 2, 3, 4).flatMap { r ->
        val rowCode = 5 + r
        listOf(
            CabinSeat("y_e${rowCode}a", "${rowCode}A", "瑶光经济左舷观景座 · ${rowCode}A", "旗舰经济靠窗位，深空视野开阔", ViewKind.PORT_WINDOW, SeatClass.ECONOMY, 130, r, 0),
            CabinSeat("y_e${rowCode}c", "${rowCode}C", "瑶光经济标准座 · ${rowCode}C", "旗舰经济标准航座（押金 120 工分）", ViewKind.QUIET_POD, SeatClass.ECONOMY, 120, r, 1),
            CabinSeat("y_e${rowCode}d", "${rowCode}D", "瑶光经济动力观察座 · ${rowCode}D", "近尾舱航电视角（押金 120 工分）" + (if (r == 4) "，末排直面尾焰马赫环" else ""), if (r == 4) ViewKind.ENGINE_AFT else ViewKind.COMMAND_DECK, SeatClass.ECONOMY, 120, r, 2),
            CabinSeat("y_e${rowCode}f", "${rowCode}F", "瑶光经济右舷观景座 · ${rowCode}F", "旗舰经济靠窗位，深空星野随行", ViewKind.STARBOARD_WINDOW, SeatClass.ECONOMY, 130, r, 3)
        )
    }.let { list ->
        // 把前排第一把椅子改为 140 元「前舱经济优选」以体现同舱不同位置价格差异，其余保持 120/130
        list.mapIndexed { idx, s -> if (idx == 0) s.copy(priceCoins = 140, descZh = "前舱第一排左舷优选位，上下舱最便捷（押金 140 工分）") else s }
    }

    /** 不同火箭对应不同座位舱布局与数量：流萤 6 席、青鸾 10 席、赤霄 18 席、瑶光 24 席。 */
    fun cabinSeatsForRocket(rocketId: String): List<CabinSeat> = when (rocketId) {
        "liuying" -> liuyingSeats
        "qingluan" -> qingluanSeats
        "yaoguang" -> yaoguangSeats
        else -> cabinSeats
    }

    fun defaultSeatForRocket(rocketId: String): CabinSeat {
        val list = cabinSeatsForRocket(rocketId)
        val defId = when (rocketId) {
            "liuying" -> "l_01b"
            "qingluan" -> "q_e05c"
            "yaoguang" -> "y_e05c"
            else -> "e_05c"
        }
        return list.firstOrNull { it.id == defId } ?: list.first()
    }

    data class LaunchSite(val id: String, val nameZh: String, val latDeg: Double, val lonDeg: Double, val noteZh: String)

    val launchSites: List<LaunchSite> = listOf(
        LaunchSite("wenchang", "文昌航天发射场", 19.614, 110.951, "海南滨海低纬度发射场，借助地球自转线速度，射向东南跨海"),
        LaunchSite("jiuquan", "酒泉卫星发射中心", 40.960, 100.298, "戈壁发射场，中国载人航天飞船发射母港"),
        LaunchSite("xichang", "西昌卫星发射中心", 28.246, 102.027, "四川山区发射场，多发高轨地球同步轨道任务"),
        LaunchSite("taiyuan", "太原卫星发射中心", 38.849, 111.608, "晋西北高原发射场，太阳同步轨道发射常用")
    )

    /** 船票编号：ZXS-日期紧凑串-6位确定性校验串（纯函数，同输入同输出）。 */
    fun ticketSerial(destId: String, seatCode: String, date: LocalDate, saltMs: Long): String {
        val compact = date.toString().replace("-", "")
        val h = ((destId + "|" + seatCode + "|" + saltMs).hashCode() and 0xFFFFFF)
        return "ZXS-$compact-" + h.toString(16).uppercase(java.util.Locale.US).padStart(6, '0')
    }

    // ------------------------------------------------------------ 旋臂模型参数（自绘银河俯视几何）

    /** 银河系俯视对数螺旋旋臂近似：四条主旋臂起始相位角与标注名（按公开银河结构模型量级）。 */
    val majorArms: List<Triple<String, Double, Int>> = listOf(
        Triple("英仙臂", 0.15, 0),
        Triple("人马—船底臂", 1.72, 1),
        Triple("盾牌—半人马臂", 3.05, 2),
        Triple("矩尺—外臂", 4.42, 3)
    )
}
