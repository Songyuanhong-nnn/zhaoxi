package com.zhaoxi.app.focus

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 一次专注结束后的结算事件，由 MainActivity 统一落库，避免界面重建丢失。 */
data class FocusResult(val minutes: Int, val enforced: Boolean, val abandoned: Boolean)

/**
 * 全局专注引擎：把计时从页面里拿出来，切 Tab、退到后台、悬浮窗提示时计时都不会断。
 * 纯内存单例；进程被杀则本次不结算（不夸大收益）。
 */
object FocusEngine {

    var running by mutableStateOf(false); private set
    var paused by mutableStateOf(false); private set
    var totalSec by mutableIntStateOf(25 * 60); private set
    var remainSec by mutableIntStateOf(25 * 60); private set
    var enforced by mutableStateOf(false); private set
    var taskTitle by mutableStateOf("")
    var result by mutableStateOf<FocusResult?>(null)

    @Volatile private var ticker: Thread? = null

    val progress: Float get() = if (totalSec <= 0) 0f else 1f - remainSec.toFloat() / totalSec

    fun clock(sec: Int = remainSec): String = "%02d:%02d".format(sec / 60, sec % 60)

    fun start(minutes: Int, enforcedMode: Boolean, title: String) {
        if (running) return
        totalSec = minutes.coerceIn(1, 180) * 60
        remainSec = totalSec
        enforced = enforcedMode
        taskTitle = title
        paused = false
        running = true
        result = null
        ticker = Thread {
            while (running) {
                runCatching { Thread.sleep(1000) }
                if (!running) break
                if (paused) continue
                remainSec -= 1
                if (remainSec <= 0) {
                    remainSec = 0
                    running = false
                    paused = false
                    result = FocusResult(totalSec / 60, enforced, abandoned = false)
                    break
                }
            }
        }.apply { isDaemon = true; name = "zhaoxi-focus"; start() }
    }

    fun pause() { if (running) paused = true }
    fun resume() { if (running) paused = false }

    /** 主动放弃：本次不计工分、不计经验，记录一次中断。 */
    fun abandon() {
        if (!running) return
        running = false
        paused = false
        result = FocusResult(totalSec / 60, enforced, abandoned = true)
    }

    /** 页面关闭但不算中断（例如从未开始）。 */
    fun reset() {
        running = false
        paused = false
        remainSec = totalSec
    }

    fun consumeResult(): FocusResult? {
        val r = result
        result = null
        return r
    }
}
