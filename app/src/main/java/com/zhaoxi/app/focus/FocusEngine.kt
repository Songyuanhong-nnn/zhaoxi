package com.zhaoxi.app.focus

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 一次专注结束后的结算事件，由 MainActivity 统一落库，避免界面重建丢失。 */
data class FocusResult(val minutes: Int, val enforced: Boolean, val abandoned: Boolean, val silent: Boolean = false)

/** 会话结束摘要：保留给心流晶谱结算卡读取（不被 consumeResult 消费掉）。 */
data class FocusSessionSummary(
    val sessionId: Long,
    val endedAtMs: Long,
    val minutes: Int,
    val plannedMinutes: Int,
    val enforced: Boolean,
    val abandoned: Boolean,
    val selfReturns: Int,
    val distractions: List<String>,
    val anchor: String,
    val silent: Boolean = false
)

/**
 * 全局专注引擎：把计时从页面里拿出来，切 Tab、退到后台、悬浮窗提示时计时都不会断。
 * 纯内存单例；进程被杀则本次不结算（不夸大收益）。
 * v2.19.0 扩展：锚点目标、走神自察回神计数、杂念记录与「提前收尾结算」（完成目标提前结束按有效时长结算，不判放弃）。
 */
object FocusEngine {

    var running by mutableStateOf(false); private set
    var paused by mutableStateOf(false); private set
    var totalSec by mutableIntStateOf(25 * 60); private set
    var remainSec by mutableIntStateOf(25 * 60); private set
    var enforced by mutableStateOf(false); private set
    var taskTitle by mutableStateOf("")
    var result by mutableStateOf<FocusResult?>(null)

    /** 本段唯一锚点目标（比 taskTitle 更具体的成果描述）。 */
    var anchor by mutableStateOf(""); private set
    /** 走神后主动觉察并拉回的次数。 */
    var selfReturns by mutableIntStateOf(0); private set
    /** 本次会话记录下的杂念条目。 */
    var distractions by mutableStateOf<List<String>>(emptyList()); private set
    /** 最近一次结束会话的完整摘要（供生成晶片）。 */
    var lastSession by mutableStateOf<FocusSessionSummary?>(null); private set

    @Volatile private var sessionStartMs: Long = 0L

    @Volatile private var sessionSilent: Boolean = false

    @Volatile private var ticker: Thread? = null

    val progress: Float get() = if (totalSec <= 0) 0f else 1f - remainSec.toFloat() / totalSec

    fun clock(sec: Int = remainSec): String = "%02d:%02d".format(sec / 60, sec % 60)

    fun start(minutes: Int, enforcedMode: Boolean, title: String, anchorText: String = "", silent: Boolean = false) {
        if (running) return
        sessionSilent = silent
        totalSec = minutes.coerceIn(1, 180) * 60
        remainSec = totalSec
        enforced = enforcedMode
        taskTitle = title
        anchor = anchorText.trim().ifBlank { title }
        selfReturns = 0
        distractions = emptyList()
        lastSession = null
        sessionStartMs = System.currentTimeMillis()
        paused = false
        running = true
        result = null
        ticker = Thread {
            while (running) {
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {
                    break
                }
                if (!running) break
                if (paused) continue
                remainSec -= 1
                if (remainSec <= 0) {
                    remainSec = 0
                    running = false
                    paused = false
                    val plannedMin = totalSec / 60
                    synchronized(this@FocusEngine) {
                        result = FocusResult(plannedMin, enforced, abandoned = false, silent = sessionSilent)
                        lastSession = FocusSessionSummary(
                            sessionId = sessionStartMs,
                            endedAtMs = System.currentTimeMillis(),
                            minutes = plannedMin,
                            plannedMinutes = plannedMin,
                            enforced = enforced,
                            abandoned = false,
                            selfReturns = selfReturns,
                            distractions = distractions,
                            anchor = anchor.ifBlank { taskTitle },
                            silent = sessionSilent
                        )
                    }
                    break
                }
            }
        }.apply { isDaemon = true; name = "zhaoxi-focus"; start() }
    }

    fun pause() { if (running) paused = true }
    fun resume() { if (running) paused = false }

    /** 走神自察并拉回：不暂停计时、不扣分，记录一次注意力回归。 */
    @Synchronized
    fun markSelfReturn() {
        if (!running) return
        selfReturns += 1
    }

    /** 记下脑中杂念并回到当前锚点：保存杂念条目，同时记一次自察回归。 */
    @Synchronized
    fun recordDistraction(note: String) {
        if (!running) return
        val clean = note.trim().take(120)
        if (clean.isNotEmpty() && distractions.size < 60) {
            distractions = (distractions + clean)
        }
        selfReturns += 1
    }

    /**
     * 提前收尾结算：已经做完了手头的事但计时还没到点——按实际专注分钟正常结算发工分，不算「放弃」。
     * 至少专注满 1 分钟才可提前收尾。
     */
    @Synchronized
    fun finishEarly(): Boolean {
        if (!running) return false
        val focusedSec = (totalSec - remainSec).coerceAtLeast(0)
        val focusedMin = focusedSec / 60
        if (focusedMin < 1) return false
        running = false
        paused = false
        val plannedMin = totalSec / 60
        result = FocusResult(focusedMin, enforced, abandoned = false, silent = sessionSilent)
        lastSession = FocusSessionSummary(
            sessionId = sessionStartMs,
            endedAtMs = System.currentTimeMillis(),
            minutes = focusedMin,
            plannedMinutes = plannedMin,
            enforced = enforced,
            abandoned = false,
            selfReturns = selfReturns,
            distractions = distractions,
            anchor = anchor.ifBlank { taskTitle },
            silent = sessionSilent
        )
        return true
    }

    /** 主动放弃：本次不计工分、不计经验，记录一次中断。 */
    @Synchronized
    fun abandon() {
        if (!running) return
        val focusedMin = ((totalSec - remainSec) / 60).coerceAtLeast(0)
        val plannedMin = totalSec / 60
        running = false
        paused = false
        result = FocusResult(plannedMin, enforced, abandoned = true, silent = sessionSilent)
        lastSession = FocusSessionSummary(
            sessionId = sessionStartMs,
            endedAtMs = System.currentTimeMillis(),
            minutes = focusedMin,
            plannedMinutes = plannedMin,
            enforced = enforced,
            abandoned = true,
            selfReturns = selfReturns,
            distractions = distractions,
            anchor = anchor.ifBlank { taskTitle },
            silent = sessionSilent
        )
    }

    /** 页面关闭但不算中断（例如从未开始）。 */
    fun reset() {
        running = false
        paused = false
        remainSec = totalSec
    }

    fun clearLastSession() {
        lastSession = null
    }

    fun consumeResult(): FocusResult? {
        val r = result
        result = null
        return r
    }
}
