package com.zhaoxi.app.town

/**
 * 小镇互动幂等与防连点门控（纯逻辑，JVM 可单测）。
 *
 * 解决的问题（用户实机反馈）：
 * 1. 旅行出发 / 露天影院 / 路上场景每次点都重开一次动画、弹彩带，没有「演出进行中」锁；
 * 2. 点地面走到热区会自动触发一次 interact，路上用户再点右下角「互动」又触发一次；
 * 3. 非 gather 类互动（音乐长椅刷工分、彩花球、摸猫、看窑火等）连点无限触发特效甚至无限刷工分；
 * 4. gather 冷却中仍然重复弹粒子特效和音效，看起来像「还能互动好多次」。
 */
object TownInteractGate {

    /** 任意两次 interact 的最小间隔（防双击与同帧多点同时触发）。 */
    const val GLOBAL_TAP_DEBOUNCE_MS = 650L

    /** 同一热区普通触发的最小间隔。 */
    const val SAME_SPOT_DEBOUNCE_MS = 1_400L

    /** 演出类（旅行出发、影院放映）一次完整播放时长；播放期间禁止重复触发。 */
    const val SHOW_DURATION_MS = 16_000L

    /** 非采集类特殊热区的业务冷却（毫秒）。 */
    fun businessCooldownMs(hotspotId: String): Long = when {
        hotspotId == "boat" -> 0L // 由 gather 持久冷却提供温和剩余分钟提示
        hotspotId == "music_bench" -> 0L // 由 gather 持久冷却防刷（10 分钟 +2 工分）
        hotspotId == "party_ball" -> 3 * 60_000L
        hotspotId == "fountain" -> 5 * 60_000L
        hotspotId == "cat" -> 20_000L
        hotspotId == "bench" -> 2 * 60_000L
        hotspotId == "veggie" -> 5 * 60_000L
        hotspotId == "windmill" -> 2 * 60_000L
        hotspotId == "shrine" || hotspotId == "jiao_cup" -> 2_000L
        else -> 0L
    }

    /** 演出进行中判断（纯函数）。 */
    fun isShowPlaying(sessionKind: String, sessionStartMs: Long, nowMs: Long, durationMs: Long = SHOW_DURATION_MS): Boolean {
        if (sessionKind.isBlank() || sessionStartMs <= 0L) return false
        val elapsed = nowMs - sessionStartMs
        return elapsed in 0 until durationMs
    }

    /**
     * 全局判定一次 interact 是否允许执行（不持久化到磁盘，纯内存时间戳由调用方保存传入或内部持有）。
     * @return Pair(是否放行, 拒绝原因分类)
     */
    fun evaluate(
        hotspotId: String,
        nowMs: Long,
        lastAnyTapMs: Long,
        lastSameSpotTapMs: Long,
        lastBusinessTriggerMs: Long,
        businessCdMs: Long,
        sessionKind: String,
        sessionStartMs: Long,
        explicit: Boolean = false
    ): GateDecision {
        // 用户显式点击「互动」按钮（explicit=true）跳过纯防抖间隔，避免刚点过别处导致互动弹窗被吞/被取消；
        // 但演出播放中与业务冷却仍保留拦截，防止重开动画或连刷奖励。
        if (!explicit && nowMs - lastAnyTapMs < GLOBAL_TAP_DEBOUNCE_MS) return GateDecision(false, "debounce_global")
        // 演出热区在播放期间一律拦截；其他普通热区在全局锁基础上再按同点节流
        if (isShowPlaying(sessionKind, sessionStartMs, nowMs)) {
            if (hotspotId == com.zhaoxi.app.town.TownLifeConnect.CINEMA_HOTSPOT_ID ||
                hotspotId == com.zhaoxi.app.town.TownLifeConnect.TRAVEL_HOTSPOT_ID ||
                hotspotId == "station") {
                return GateDecision(false, "show_in_progress")
            }
        }
        if (!explicit && nowMs - lastSameSpotTapMs < SAME_SPOT_DEBOUNCE_MS) return GateDecision(false, "debounce_spot")
        if (businessCdMs > 0L && nowMs - lastBusinessTriggerMs < businessCdMs) {
            return GateDecision(false, "business_cooldown")
        }
        return GateDecision(true, "ok")
    }

    data class GateDecision(val allow: Boolean, val reason: String)
}
