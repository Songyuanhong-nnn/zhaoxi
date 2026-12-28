package com.zhaoxi.app.focus

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * 多音色可选 + 自由混音白噪音：
 * - 12 种本地合成音色，可同时勾选多种叠加（无需下载音频文件）；
 * - 切换勾选与音量不重启 AudioTrack，声音平滑变化；
 * - 支持 15/25/45/60 分钟自动关闭定时。
 */
object WhiteNoise {
    private var track: AudioTrack? = null
    @Volatile private var playing = false
    private var thread: Thread? = null
    private val lock = Any()

    @Volatile var selected: Set<String> = setOf("rain")
        private set
    @Volatile var volume: Float = 0.55f
        private set
    @Volatile private var stopAtMs: Long = 0L

    val mode: String get() = selected.firstOrNull() ?: "rain"
    val playingNow: Boolean get() = playing

    fun remainingMs(): Long = if (!playing || stopAtMs <= 0L) 0L else (stopAtMs - System.currentTimeMillis()).coerceAtLeast(0L)

    fun restorePrefs(ctx: Context) {
        val p = ctx.applicationContext.getSharedPreferences("zhaoxi_noise", Context.MODE_PRIVATE)
        val saved = p.getString("selected", "rain").orEmpty().split(',').filter { s -> NOISE_PRESETS.any { it.id == s } }.toSet()
        selected = saved
        volume = p.getFloat("volume", 0.55f).coerceIn(0.05f, 1f)
    }

    fun savePrefs(ctx: Context) {
        ctx.applicationContext.getSharedPreferences("zhaoxi_noise", Context.MODE_PRIVATE).edit()
            .putString("selected", selected.sorted().joinToString(","))
            .putFloat("volume", volume).apply()
    }

    fun setSelected(ids: Set<String>) {
        val clean = ids.filter { id -> NOISE_PRESETS.any { it.id == id } }.toSet()
        selected = clean
        if (clean.isEmpty() && playing) stop()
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

    fun start() = startInternal()

    private fun startInternal() = synchronized(lock) {
        if (playing) return@synchronized
        stopLocked()
        stopAtMs = 0L
        playing = true
        val rate = 22050
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
        val t = AudioTrack.Builder().setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        ).setAudioFormat(
            AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        ).setBufferSizeInBytes(minBuf * 2).setTransferMode(AudioTrack.MODE_STREAM).build()
        track = t
        t.play()
        thread = Thread {
            val dsp = NoiseDsp(rate)
            val buf = ShortArray(512)
            var tickCount = 0
            try {
                while (playing && !Thread.currentThread().isInterrupted) {
                    if (stopAtMs > 0L && System.currentTimeMillis() >= stopAtMs) {
                        playing = false
                        break
                    }
                    val curSel = selected
                    val curVol = if (selected.isEmpty()) 0f else volume
                    for (i in buf.indices) {
                        buf[i] = (dsp.nextSample(curSel, curVol) * Short.MAX_VALUE).toInt().toShort()
                    }
                    if (playing) runCatching { t.write(buf, 0, buf.size) }
                    if (++tickCount % 4 == 0) Thread.sleep(2)
                }
            } catch (_: InterruptedException) {
                // stopLocked() interrupt 用于正常停止：安静退出线程，绝不向上抛导致整 App 崩溃
                Thread.currentThread().interrupt()
            } catch (_: Exception) {
                // AudioTrack 在并发停止时的状态异常同样由 finally 安全回收
            } finally {
                synchronized(lock) {
                    if (track === t) track = null
                    playing = false
                }
                // AudioTrack 只由本播放线程负责释放，避免其他线程 write 途中被 release
                runCatching { t.stop() }
                runCatching { t.release() }
            }
        }.also { it.name = "zhaoxi-whitenoise"; it.isDaemon = true; it.start() }
    }

    fun stop() = synchronized(lock) { stopLocked() }

    private fun stopLocked() {
        playing = false
        stopAtMs = 0L
        val oldThread = thread
        if (oldThread != Thread.currentThread()) runCatching { oldThread?.interrupt() }
        thread = null
        val old = track
        track = null
        // 先把音量瞬间拉 0 达到立刻静音，再中断播放线程；AudioTrack 生命周期交给播放线程 finally 回收
        runCatching { old?.setVolume(0f) }
        runCatching { old?.pause() }
    }
}
