package com.zhaoxi.app.audio

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import com.zhaoxi.app.data.TaskStore

/** v2.7：轻量提示音（设置里可关）。用系统 ToneGenerator，不打包音频资源。 */
object Sfx {
    @Volatile private var lastPlay = 0L
    fun play(ctx: Context, kind: String = "click") {
        if (!TaskStore.load(ctx).sfx) return
        val now = System.currentTimeMillis()
        if (now - lastPlay < 90) return
        lastPlay = now
        runCatching {
            val t = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
            val tone = when (kind) {
                "ok", "coin" -> ToneGenerator.TONE_PROP_ACK
                "water", "eat" -> ToneGenerator.TONE_PROP_BEEP2
                else -> ToneGenerator.TONE_PROP_BEEP
            }
            t.startTone(tone, 110)
            Handler(Looper.getMainLooper()).postDelayed({ runCatching { t.release() } }, 260)
        }
    }
}
