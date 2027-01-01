package com.zhaoxi.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.zhaoxi.app.data.TaskStore
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * v2.7.2 轻量提示音（设置里可关）。
 *
 * 旧版用 ToneGenerator 走 STREAM_NOTIFICATION：通知音量常被单独调到很低/静音，且「完成事项」
 * 没接音效，所以经常听不到。现在用 AudioTrack 直接合成一小段 PCM 双音，走媒体音量，
 * 不依赖音频资源文件。
 */
object Sfx {
    @Volatile private var lastPlay = 0L

    private fun notes(kind: String): List<Pair<Double, Int>> = when (kind) {
        "ok" -> listOf(660.0 to 85, 880.0 to 130)
        "coin" -> listOf(880.0 to 75, 1180.0 to 150)
        "water" -> listOf(420.0 to 95, 540.0 to 130)
        "eat" -> listOf(330.0 to 85, 300.0 to 85, 360.0 to 130)
        "fish" -> listOf(440.0 to 75, 660.0 to 85, 880.0 to 150)
        "fail" -> listOf(260.0 to 130, 200.0 to 170)
        "tick" -> listOf(980.0 to 85)
        "ignite" -> listOf(150.0 to 180, 210.0 to 160, 340.0 to 420)
        "ratchet" -> listOf(720.0 to 28)
        "work" -> listOf(360.0 to 65, 420.0 to 65, 500.0 to 100)
        else -> listOf(600.0 to 70)
    }

    fun play(ctx: Context, kind: String = "click") {
        if (!TaskStore.load(ctx).sfx) return
        val now = System.currentTimeMillis()
        if (now - lastPlay < 45) return
        lastPlay = now
        runCatching {
            val sr = 44100
            val seq = notes(kind)
            val total = seq.sumOf { it.second } * sr / 1000 + sr / 50
            val buf = ShortArray(total)
            var pos = 0
            for ((freq, ms) in seq) {
                val n = ms * sr / 1000
                for (i in 0 until n) {
                    if (pos + i >= total) break
                    val t = i.toDouble() / sr
                    val attack = (i / 180.0).coerceAtMost(1.0)
                    val decay = exp(-3.2 * i / n)
                    val s = sin(2 * PI * freq * t) + 0.22 * sin(4 * PI * freq * t)
                    buf[pos + i] = (s * attack * decay * 0.32 * Short.MAX_VALUE).toInt().toShort()
                }
                pos += n
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(buf.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(buf, 0, buf.size)
            track.play()
            Handler(Looper.getMainLooper()).postDelayed({
                runCatching { track.stop(); track.release() }
            }, (total * 1000L / sr) + 320)
        }
    }
}
