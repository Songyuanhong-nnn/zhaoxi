package com.zhaoxi.app.focus

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.HandlerThread
import com.zhaoxi.app.R
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 多片段真实录音白噪音混音引擎（本地内置离线 OGG）：
 * - 除「电视雪花白噪」为 CC0 单曲无缝循环外，其余音色均由 3 段用户自备真实片段组成（来源见 assets/noise_sources.json）；
 * - 每个音色采用双播放器交叉淡化：当前片段播放到约 24.5s 时，从洗牌袋随机取下一段（跨袋不连续重复），
 *   用等功率曲线（sqrt 淡入 / 淡出）在 3 秒内平滑过渡，避免硬切爆音与旋律感断层；
 * - 所有片段经 ffmpeg 统一响度（-25 LUFS、真峰 -3.5 dBTP、3.5:1 压缩限幅）处理，多音色叠加时按 1/sqrt(n) 自动缩放总音量；
 * - 全部 MediaPlayer 只在单一 HandlerThread 串行操作，切换勾选只淡入新增音色、淡出取消音色，所有调用幂等。
 */
object WhiteNoise {
    private val RES_MAP: Map<String, List<Int>> = mapOf(
        "rain" to listOf(R.raw.noise_rain_1, R.raw.noise_rain_2, R.raw.noise_rain_3),
        "storm" to listOf(R.raw.noise_storm_1, R.raw.noise_storm_2, R.raw.noise_storm_3),
        "ocean" to listOf(R.raw.noise_ocean_1, R.raw.noise_ocean_2, R.raw.noise_ocean_3),
        "stream" to listOf(R.raw.noise_stream_1, R.raw.noise_stream_2, R.raw.noise_stream_3),
        "wind" to listOf(R.raw.noise_wind_1, R.raw.noise_wind_2, R.raw.noise_wind_3),
        "fire" to listOf(R.raw.noise_fire_1, R.raw.noise_fire_2, R.raw.noise_fire_3),
        "cafe" to listOf(R.raw.noise_cafe_1, R.raw.noise_cafe_2, R.raw.noise_cafe_3),
        "train" to listOf(R.raw.noise_train_1, R.raw.noise_train_2, R.raw.noise_train_3),
        "night" to listOf(R.raw.noise_night_1, R.raw.noise_night_2, R.raw.noise_night_3),
        "white" to listOf(R.raw.noise_white),
        "pink" to listOf(R.raw.noise_pink_1, R.raw.noise_pink_2, R.raw.noise_pink_3),
        "brown" to listOf(R.raw.noise_brown_1, R.raw.noise_brown_2, R.raw.noise_brown_3),
        "asmr" to listOf(R.raw.noise_asmr_1, R.raw.noise_asmr_2, R.raw.noise_asmr_3)
    )

    /** 部分音色主观偏亮/偏密，在统一响度基础上做小幅听感微调（不超过 1.0）。 */
    private val SCENE_TRIM: Map<String, Float> = mapOf(
        "asmr" to 0.85f, "cafe" to 0.92f, "storm" to 0.95f, "white" to 0.85f
    )

    private const val CROSSFADE_MS = 3000L
    private const val SWITCH_AFTER_MS = 24500L
    private const val CROSSFADE_START_AFTER_MS = 2500L

    private class Deck(val mp: MediaPlayer, val partIdx: Int, var vol: Float = 0f)

    private class Channel(val id: String, val parts: List<Int>, initialPart: Int) {
        val picker = NoisePartPicker(parts.size, Random.Default, initialPart)
        var current: Deck? = null
        var fadingOut: Deck? = null
        var crossStartMs: Long = 0L
        var nextSwitchAtMs: Long = 0L
        var loopSingle: Boolean = parts.size == 1
        var gain: Float = 0f

        fun closeAll() {
            runCatching { current?.mp?.let { if (it.isPlaying) it.stop(); it.release() } }
            runCatching { fadingOut?.mp?.let { if (it.isPlaying) it.stop(); it.release() } }
            current = null
            fadingOut = null
        }
    }

    private val lock = Any()
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private val channels = HashMap<String, Channel>()
    private var tickerScheduled = false
    private var appContext: Context? = null

    @Volatile var selected: Set<String> = setOf("rain")
        private set
    @Volatile var volume: Float = 0.55f
        private set
    @Volatile private var playing = false
    @Volatile private var stopAtMs: Long = 0L

    val mode: String get() = selected.firstOrNull() ?: "rain"
    val playingNow: Boolean get() = playing

    fun remainingMs(): Long = if (!playing || stopAtMs <= 0L) 0L else (stopAtMs - System.currentTimeMillis()).coerceAtLeast(0L)

    fun restorePrefs(ctx: Context) {
        appContext = ctx.applicationContext
        val p = ctx.applicationContext.getSharedPreferences("zhaoxi_noise", Context.MODE_PRIVATE)
        val saved = p.getString("selected", "rain").orEmpty().split(',').filter { RES_MAP.containsKey(it) }.toSet()
        selected = saved
        volume = p.getFloat("volume", 0.55f).coerceIn(0.05f, 1f)
    }

    fun savePrefs(ctx: Context) {
        ctx.applicationContext.getSharedPreferences("zhaoxi_noise", Context.MODE_PRIVATE).edit()
            .putString("selected", selected.sorted().joinToString(","))
            .putFloat("volume", volume).apply()
    }

    fun setSelected(ids: Set<String>) {
        val clean = ids.filter { RES_MAP.containsKey(it) }.toSet()
        synchronized(lock) {
            selected = clean
            if (clean.isEmpty() && playing) {
                stopLocked()
            } else if (playing) {
                ensureHandlerLocked()
                handler?.post { syncAndTick() }
            }
        }
    }

    fun toggleSound(id: String): Set<String> {
        val next = if (id in selected) selected - id else selected + id
        setSelected(next)
        return selected
    }

    fun setVolume(v: Float) { volume = v.coerceIn(0.02f, 1f) }

    /** 0 表示关闭定时；正在播放时立即生效。 */
    fun setTimerMinutes(minutes: Int) {
        stopAtMs = if (minutes <= 0) 0L else System.currentTimeMillis() + minutes * 60_000L
    }

    fun startPreset(presetId: String) {
        setSelected(setOf(presetId))
        start()
    }

    fun toggle(target: String = mode): Boolean {
        if (playing && selected == setOf(target)) { stop(); return false }
        setSelected(setOf(target)); start(); return true
    }

    fun start(modeName: String) { setSelected(setOf(modeName)); start() }

    fun start() = synchronized(lock) {
        if (selected.isEmpty()) return@synchronized
        val wasPlaying = playing
        playing = true
        if (!wasPlaying && stopAtMs <= System.currentTimeMillis()) stopAtMs = 0L
        ensureHandlerLocked()
        handler?.post { syncAndTick() }
    }

    fun stop() = synchronized(lock) { stopLocked() }

    private fun stopLocked() {
        playing = false
        stopAtMs = 0L
        val h = handler ?: return
        h.post { synchronized(lock) { scheduleTickerLocked() } }
    }

    private fun ensureHandlerLocked() {
        if (thread != null && handler != null) return
        val t = HandlerThread("zhaoxi-whitenoise-crossfade").apply { isDaemon = true; start() }
        thread = t
        handler = Handler(t.looper)
    }

    private val attrs: AudioAttributes by lazy {
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    }

    private fun createDeck(ctx: Context, resId: Int, partIdx: Int, looping: Boolean): Deck? {
        return runCatching {
            val mp = MediaPlayer()
            try {
                val afd = ctx.resources.openRawResourceFd(resId)
                afd.use { mp.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                mp.setAudioAttributes(attrs)
                mp.isLooping = looping
                mp.setVolume(0f, 0f)
                mp.prepare()
                mp.start()
                Deck(mp, partIdx, 0f)
            } catch (e: Exception) {
                runCatching { mp.release() }
                null
            }
        }.getOrNull()
    }

    private fun syncAndTick() = synchronized(lock) {
        tickerScheduled = false
        val ctx = appContext
        val now = System.currentTimeMillis()
        if (playing && stopAtMs > 0L && now >= stopAtMs) stopLocked()

        if (playing && ctx != null) {
            for (id in selected) {
                val ch = channels[id] ?: Channel(id, RES_MAP[id] ?: continue, initialPart = -1).also { channels[id] = it }
                if (ch.current == null) {
                    val part = ch.picker.next()
                    val deck = createDeck(ctx, ch.parts[part], part, looping = ch.loopSingle)
                    if (deck != null) {
                        ch.current = deck
                        ch.crossStartMs = now
                        ch.nextSwitchAtMs = now + SWITCH_AFTER_MS + (Math.random() * 1800 - 900).toLong()
                    }
                } else if (!ch.loopSingle && ch.fadingOut == null && now >= ch.nextSwitchAtMs) {
                    // 交叉淡化换 part：新片段从 0s 淡入，旧片段同时淡出并在播完前释放
                    val old = ch.current
                    val pos = old?.mp?.let { runCatching { it.currentPosition }.getOrDefault(0) } ?: 0
                    if (old != null && pos >= CROSSFADE_START_AFTER_MS) {
                        val part = ch.picker.next()
                        val nextDeck = createDeck(ctx, ch.parts[part], part, looping = false)
                        if (nextDeck != null) {
                            ch.fadingOut = old
                            ch.current = nextDeck
                            ch.crossStartMs = now
                            ch.nextSwitchAtMs = now + SWITCH_AFTER_MS + (Math.random() * 1800 - 900).toLong()
                        }
                    } else {
                        ch.nextSwitchAtMs = now + 1000L
                    }
                }
            }
        }

        // 清理被取消勾选或停止播放的声道
        for ((id, ch) in channels.toList()) {
            val active = playing && id in selected
            val targetGain = if (active) (volume * (SCENE_TRIM[id] ?: 1f)) else 0f
            val step = if (active) 0.045f else 0.12f
            ch.gain = if (ch.gain < targetGain) (ch.gain + step).coerceAtMost(targetGain) else (ch.gain - step).coerceAtLeast(targetGain)
            applyChannelVolumes(ch, now)
            if (!active && ch.gain <= 0.002f && ch.fadingOut == null) {
                ch.closeAll()
                channels.remove(id)
            }
        }

        if (playing || channels.isNotEmpty()) scheduleTickerLocked() else stoppingCleanUp()
    }

    private fun applyChannelVolumes(ch: Channel, now: Long) {
        val count = selected.size.coerceAtLeast(1)
        val mixScale = if (count > 1) (1.12f / sqrt(count.toFloat())).coerceIn(0.45f, 1f) else 1f
        val timerScale = if (playing && stopAtMs > now && stopAtMs - now < 1800L) ((stopAtMs - now) / 1800f).coerceIn(0f, 1f) else 1f
        val base = (ch.gain * mixScale * timerScale).coerceIn(0f, 1f)

        val old = ch.fadingOut
        if (old != null) {
            val p = ((now - ch.crossStartMs).toFloat() / CROSSFADE_MS).coerceIn(0f, 1f)
            val oldVol = base * sqrt(1f - p)
            val newVol = base * sqrt(p)
            ch.current?.vol = newVol
            runCatching { ch.current?.mp?.setVolume(newVol, newVol) }
            old.vol = oldVol
            runCatching { old.mp.setVolume(oldVol, oldVol) }
            if (p >= 1f || !playing || ch.gain <= 0.002f) {
                runCatching { if (old.mp.isPlaying) old.mp.stop(); old.mp.release() }
                ch.fadingOut = null
            }
        } else {
            val cur = ch.current
            if (cur != null) {
                cur.vol = base
                runCatching { cur.mp.setVolume(base, base) }
            }
        }
    }

    private fun stoppingCleanUp() {
        for (ch in channels.values) ch.closeAll()
        channels.clear()
    }

    private fun scheduleTickerLocked() {
        if (tickerScheduled) return
        tickerScheduled = true
        handler?.postDelayed({ synchronized(lock) { syncAndTick() } }, 50L)
    }
}
