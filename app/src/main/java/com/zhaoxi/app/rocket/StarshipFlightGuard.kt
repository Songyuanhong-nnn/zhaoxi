package com.zhaoxi.app.rocket

import android.content.Context
import org.json.JSONObject

/**
 * 星舰航程「后台被删除即作废」守卫（纯判定 + SharedPreferences 快照持久化）：
 * - 点火起飞时写入 active 快照并启动 StarshipGuardService 监听任务卡片被划掉（onTaskRemoved）；
 * - 若 App 后台被划掉（onTaskRemoved 标记 taskRemoved=true）或进程被直接杀掉（重进时 FocusEngine.running=false 但快照仍 active）：
 *   本次航程直接作废，抵押全部消除（不退本金、不发阶梯抵押回报），freeTrial silent 体验仍保持 0 影响。
 * - 正常息屏/切其他 App（未划掉任务卡片且进程仍存活 FocusEngine.running=true）不作废，回来继续航行。
 */
object StarshipFlightGuard {
    private const val PREFS = "zhaoxi_starship_flight_guard_v1"
    private const val KEY_JSON = "snapshot_json"
    private const val KEY_REMOVED = "task_removed_flag"

    @Volatile
    var volatileTaskRemoved: Boolean = false
        private set

    data class Snapshot(
        val active: Boolean,
        val taskRemoved: Boolean,
        val startMs: Long,
        val expectedEndMs: Long,
        val depositPaid: Int,
        val isSilent: Boolean,
        val destId: String,
        val destName: String,
        val seatCode: String,
        val durationMin: Int,
        val ticketNo: String,
        val rocketShortName: String,
        val seatClassZh: String
    )

    /** 纯判定：快照处于 active 且（被标记划掉任务 或 引擎已不在运行=进程被杀重启）即判定作废。 */
    fun isFlightVoid(snapActive: Boolean, taskRemoved: Boolean, focusEngineRunning: Boolean): Boolean =
        snapActive && (taskRemoved || !focusEngineRunning)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun start(
        ctx: Context, depositPaid: Int, isSilent: Boolean, destId: String, destName: String,
        seatCode: String, durationMin: Int, ticketNo: String, rocketShortName: String, seatClassZh: String
    ) {
        val now = System.currentTimeMillis()
        val o = JSONObject().apply {
            put("active", true)
            put("taskRemoved", false)
            put("startMs", now)
            put("expectedEndMs", now + durationMin.coerceAtLeast(1) * 60_000L)
            put("depositPaid", depositPaid)
            put("isSilent", isSilent)
            put("destId", destId)
            put("destName", destName)
            put("seatCode", seatCode)
            put("durationMin", durationMin)
            put("ticketNo", ticketNo)
            put("rocketShortName", rocketShortName)
            put("seatClassZh", seatClassZh)
        }
        volatileTaskRemoved = false
        prefs(ctx).edit().putString(KEY_JSON, o.toString()).putBoolean(KEY_REMOVED, false).commit()
        runCatching {
            ctx.applicationContext.startService(android.content.Intent(ctx.applicationContext, StarshipGuardService::class.java))
        }
    }

    fun markTaskRemoved(ctx: Context) {
        volatileTaskRemoved = true
        prefs(ctx).edit().putBoolean(KEY_REMOVED, true).commit()
        val cur = readSnapshot(ctx)
        if (cur != null && cur.active) {
            val o = JSONObject(prefs(ctx).getString(KEY_JSON, "{}") ?: "{}").put("taskRemoved", true)
            prefs(ctx).edit().putString(KEY_JSON, o.toString()).commit()
        }
    }

    fun isTaskRemovedNow(ctx: Context): Boolean = volatileTaskRemoved || prefs(ctx).getBoolean(KEY_REMOVED, false)

    fun readSnapshot(ctx: Context): Snapshot? {
        val s = prefs(ctx).getString(KEY_JSON, null) ?: return null
        return runCatching {
            val o = JSONObject(s)
            if (!o.optBoolean("active", false)) return null
            Snapshot(
                active = true,
                taskRemoved = o.optBoolean("taskRemoved", false) || isTaskRemovedNow(ctx),
                startMs = o.optLong("startMs", 0L),
                expectedEndMs = o.optLong("expectedEndMs", 0L),
                depositPaid = o.optInt("depositPaid", 0),
                isSilent = o.optBoolean("isSilent", false),
                destId = o.optString("destId", "tianhe"),
                destName = o.optString("destName", "目的地"),
                seatCode = o.optString("seatCode", "01A"),
                durationMin = o.optInt("durationMin", 1),
                ticketNo = o.optString("ticketNo", ""),
                rocketShortName = o.optString("rocketShortName", "星舰"),
                seatClassZh = o.optString("seatClassZh", "经济舱")
            )
        }.getOrNull()
    }

    fun clear(ctx: Context) {
        volatileTaskRemoved = false
        prefs(ctx).edit().remove(KEY_JSON).putBoolean(KEY_REMOVED, false).commit()
        runCatching { ctx.applicationContext.stopService(android.content.Intent(ctx.applicationContext, StarshipGuardService::class.java)) }
    }
}
