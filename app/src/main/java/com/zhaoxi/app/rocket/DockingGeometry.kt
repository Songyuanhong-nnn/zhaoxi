package com.zhaoxi.app.rocket

/**
 * 星舰对接 / 外部跟拍构图纯几何（零 Android 依赖，JVM 可直接单测）：
 * 所有归一化坐标均由 assets/textures/starship/ 对应 PNG 的 alpha>128 实测像素统计得出，
 * 火箭鼻尖与尾喷口按实体像素边界计算（不按含大量透明留白的整张画布边缘计算）。
 */
object DockingGeometry {
    data class StationProfile(
        val cropTop: Float,
        val cropHeight: Float,
        val portXFull: Float,
        val portYFull: Float,
        val ringRadiusOverDrawW: Float
    ) {
        val cropBottom: Float get() = (cropTop + cropHeight).coerceAtMost(1f)
        val portYInCrop: Float get() = ((portYFull - cropTop) / cropHeight).coerceIn(0f, 1f)
    }

    /** 仅 tianhe / iss 是实体空间站贴图；其余 SPACE_STATION 目的地图像是轨道环、拉格朗日点或望远镜，不做硬撞式气闸对接。 */
    fun isPhysicalStation(destId: String): Boolean = destId == "tianhe" || destId == "iss"

    fun stationProfile(destId: String): StationProfile = when (destId) {
        "tianhe" -> StationProfile(cropTop = 0.24f, cropHeight = 0.50f, portXFull = 0.5000f, portYFull = 0.6758f, ringRadiusOverDrawW = 0.088f)
        "iss" -> StationProfile(cropTop = 0.18f, cropHeight = 0.60f, portXFull = 0.5000f, portYFull = 0.6367f, ringRadiusOverDrawW = 0.052f)
        else -> StationProfile(cropTop = 0.20f, cropHeight = 0.60f, portXFull = 0.5000f, portYFull = 0.6800f, ringRadiusOverDrawW = 0.080f)
    }

    data class RocketCropMetrics(
        val topFrac: Float,
        val bottomFrac: Float,
        val solidWidthFrac: Float
    ) {
        /** 可见实体高度占整张画布绘制高度的比例。 */
        val solidHeightFrac: Float get() = bottomFrac - topFrac
    }

    /** 各火箭 PNG 的 alpha>128 实体像素范围（256×680）。 */
    fun rocketMetrics(rocketId: String): RocketCropMetrics = when (rocketId) {
        "liuying" -> RocketCropMetrics(topFrac = 34f / 680f, bottomFrac = 625f / 680f, solidWidthFrac = (182f - 75f) / 256f)
        "chixiao", "qingluan", "yaoguang" -> RocketCropMetrics(topFrac = 24f / 680f, bottomFrac = 620f / 680f, solidWidthFrac = (188f - 69f) / 256f)
        else -> RocketCropMetrics(topFrac = 24f / 680f, bottomFrac = 620f / 680f, solidWidthFrac = (188f - 69f) / 256f)
    }

    /** 给定整张贴图绘制宽高 (drawW, drawH) 与中心 (cx, cy)：返回实体鼻尖 Y 与喷口底 Y。 */
    fun noseTipY(centerY: Float, drawH: Float, metrics: RocketCropMetrics): Float =
        centerY - drawH * 0.5f + drawH * metrics.topFrac

    fun nozzleBottomY(centerY: Float, drawH: Float, metrics: RocketCropMetrics): Float =
        centerY - drawH * 0.5f + drawH * metrics.bottomFrac

    /** 反解：想让鼻尖落在 noseTargetY，火箭贴图中心 cy 应放在哪里。 */
    fun centerYForNoseTarget(noseTargetY: Float, drawH: Float, metrics: RocketCropMetrics): Float =
        noseTargetY + drawH * (0.5f - metrics.topFrac)

    /** 给定希望的「实体可见箭身长度」px，返回整张 PNG 应绘制的宽高。 */
    fun drawSizeForVisibleLength(visibleBodyLenPx: Float, metrics: RocketCropMetrics): Pair<Float, Float> {
        val drawH = visibleBodyLenPx / metrics.solidHeightFrac.coerceAtLeast(0.1f)
        val drawW = drawH * (256f / 680f)
        return drawW to drawH
    }

    private fun smooth01(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    // ---------------- StarshipVoyageView 舱外跟拍后段构图：目标居中偏上、飞船居中对齐下方，不重叠 ----------------
    fun voyageExternalDestCenterYFrac(p: Float): Float = 0.30f - 0.02f * smooth01(0.5f, 1f, p)
    fun voyageExternalDestBoxFrac(p: Float): Float = 0.48f - 0.10f * smooth01(0.6f, 1f, p)
    fun voyageExternalRocketXFrac(p: Float): Float = 0.56f - 0.06f * smooth01(0.55f, 0.88f, p)
    fun voyageExternalRocketYFrac(p: Float): Float = 0.48f + 0.22f * smooth01(0.45f, 0.85f, p)
    fun voyageExternalBodyHFrac(p: Float): Float = 0.56f - 0.22f * smooth01(0.55f, 0.95f, p)
}
