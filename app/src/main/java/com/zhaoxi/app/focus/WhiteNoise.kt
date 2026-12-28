package com.zhaoxi.app.focus

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.min
import kotlin.random.Random

/** v2.12：专注白噪音（纯本地合成：白噪 / 粉噪雨声 / 棕色低频，不用下载音频文件）。 */
object WhiteNoise {
    private var track: AudioTrack? = null
    @Volatile private var playing = false
    private var thread: Thread? = null
    @Volatile var mode: String = "rain" // white / rain / brown
        private set

    val playingNow: Boolean get() = playing

    fun toggle(target: String = mode): Boolean {
        if (playing && mode == target) { stop(); return false }
        mode = target; start(); return true
    }

    fun start(modeName: String) { mode = modeName; startInternal(modeName) }
    fun start() { startInternal(mode) }

    private fun startInternal(targetMode: String) {
        stop()
        playing = true
        mode = targetMode
        val rate = 22050
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
        val t = AudioTrack.Builder().setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        ).setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(minBuf * 2).setTransferMode(AudioTrack.MODE_STREAM).build()
        track = t
        t.play()
        thread = Thread {
            var b0 = 0.0; var b1 = 0.0; var b2 = 0.0; var brown = 0.0
            val buf = ShortArray(2048)
            while (playing) {
                for (i in buf.indices) {
                    val r = Random.nextDouble(-1.0, 1.0)
                    val s = when (mode) {
                        "white" -> r * 0.22
                        "brown" -> { brown = (brown + r * 0.06).coerceIn(-0.9, 0.9); brown * 0.3 }
                        else -> { // rain = 简易粉噪（Paul Kellet 近似）
                            b0 = 0.99765 * b0 + r * 0.099046
                            b1 = 0.963 * b1 + r * 0.2965164
                            b2 = 0.57 * b2 + r * 1.0526913
                            (b0 + b1 + b2 + r * 0.1848) * 0.075
                        }
                    }
                    buf[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.55).toInt().toShort()
                }
                runCatching { track?.write(buf, 0, min(buf.size, 2048)) }
            }
        }.also { it.start() }
    }

    fun stop() {
        playing = false
        runCatching { thread?.interrupt() }; thread = null
        runCatching { track?.stop() }; runCatching { track?.release() }; track = null
    }
}
