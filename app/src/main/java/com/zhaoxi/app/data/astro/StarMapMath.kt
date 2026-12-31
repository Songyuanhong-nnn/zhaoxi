package com.zhaoxi.app.data.astro

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 星图与地球轨道几何纯函数（球面正射投影、晨昏线直射点、圆轨道地面轨迹，JVM 可单测验证）。 */
object StarMapMath {
    private fun d2r(d: Double) = d * PI / 180.0

    /**
     * 球面正射投影：把纬度 lat、经度 lon（度）投到观察中心 (centerLat, centerLon) 的单位球圆盘。
     * 返回 (x, y, visible)：x 向右，y 向下（屏幕坐标惯例）；visible=false 表示位于背面不可见半球。
     */
    fun orthographicProject(latDeg: Double, lonDeg: Double, centerLatDeg: Double, centerLonDeg: Double): Triple<Double, Double, Boolean> {
        val lat = d2r(latDeg); val lon = d2r(lonDeg)
        val lat0 = d2r(centerLatDeg); val lon0 = d2r(centerLonDeg)
        val dl = lon - lon0
        val x = cos(lat) * sin(dl)
        val yUp = cos(lat0) * sin(lat) - sin(lat0) * cos(lat) * cos(dl)
        val cosC = sin(lat0) * sin(lat) + cos(lat0) * cos(lat) * cos(dl)
        return Triple(x, -yUp, cosC >= 0.0)
    }

    /** 一年第 N 天太阳直射点赤纬（度，Cooper 近似公式 ±1° 内精度）。 */
    fun solarDeclinationDeg(dayOfYear: Int): Double = solarDeclinationDegExact(dayOfYear)

    /** 更直接的弧度版赤纬，避免多余换算。 */
    fun solarDeclinationDegExact(dayOfYear: Int): Double = 23.45 * sin(2 * PI * (284.0 + dayOfYear) / 365.0)

    /** 指定 UTC 小时与日期得到太阳直射点经纬度（经度随地球自转约每小时西移 15°，12:00 UTC 过本初子午线附近）。 */
    fun solarSubPoint(dayOfYear: Int, utcHour: Double): Pair<Double, Double> {
        val lat = solarDeclinationDegExact(dayOfYear)
        val lon = (180.0 - utcHour * 15.0)
        var wrapped = ((lon + 540.0) % 360.0) - 180.0
        if (wrapped < -180.0) wrapped += 360.0
        return Pair(lat, wrapped)
    }

    /** 圆轨道卫星在倾角 incDeg 下，相位角 u（弧度）对应的地面轨迹 (纬度, 经度)：经典球面轨道方程。 */
    fun circularGroundPoint(incDeg: Double, uRad: Double, ascendingNodeLonDeg: Double): Pair<Double, Double> {
        val i = d2r(incDeg)
        val lat = kotlin.math.asin((sin(i) * sin(uRad)).coerceIn(-1.0, 1.0))
        val lonOrbit = kotlin.math.atan2(sin(uRad) * cos(i), cos(uRad))
        val lonDeg = ((Math.toDegrees(lonOrbit) + ascendingNodeLonDeg + 540.0) % 360.0) - 180.0
        return Pair(Math.toDegrees(lat), lonDeg)
    }

    /** 银河系对数螺旋旋臂某条臂的极坐标点列：r = r0 * exp(b * theta)，返回 (xLy, yLy)（相对银心，光年）。 */
    fun logarithmicArmPoint(armIndex: Int, thetaRad: Double, b: Double = 0.24): Pair<Double, Double> {
        // 四条主旋臂相差约 π/2 相位；r0 取银核外缘约 3,000 光年
        val phase = armIndex * (PI / 2.0) + 0.35
        val r = 3_200.0 * kotlin.math.exp(b * thetaRad.coerceIn(-0.2, 3.3))
        val ang = thetaRad + phase
        return Pair(r * cos(ang), r * sin(ang))
    }
}
