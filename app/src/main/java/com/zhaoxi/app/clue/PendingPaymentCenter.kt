package com.zhaoxi.app.clue

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONArray
import org.json.JSONObject

/**
 * 待确认支付弹窗持久化中心（单数据源）：
 * - 未消去的当前弹窗 active、待依次展示的队列 queue、近期已处理去重记录 recent 全部写 SharedPreferences；
 * - Activity 旋转重建或后台被杀重进时自动恢复未消去的弹窗与队列，绝不重复叠加、也不静默丢单；
 * - 用户确认或关闭当前弹窗后 completeActive() 将其移入 recent 并推进队列下一项。
 */
object PendingPaymentCenter {
    private const val PREFS = "zhaoxi_pending_payment_center_v1"
    private const val K_ACTIVE = "active_json"
    private const val K_QUEUE = "queue_json"
    private const val K_RECENT = "recent_json"

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Compose 观察版本号：任何队列/当前项变化在主线程递增。 */
    val version = mutableIntStateOf(0)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun draftToJson(d: ExpenseClueParser.ExpenseDraft): JSONObject = JSONObject().apply {
        put("amount", d.amount)
        put("merchant", d.merchant)
        put("category", d.category)
        put("sourceLabel", d.sourceLabel)
        put("rawSummary", d.rawSummary)
        put("direction", d.direction)
        put("isWeekendPayout", d.isWeekendPayout)
        put("isMonthlyPattern", d.isMonthlyPattern)
        put("monthlyDay", d.monthlyDay ?: -1)
        put("bankName", d.bankName)
    }

    private fun draftFromJson(o: JSONObject): ExpenseClueParser.ExpenseDraft = ExpenseClueParser.ExpenseDraft(
        amount = o.optDouble("amount", 0.0),
        merchant = o.optString("merchant", ""),
        category = o.optString("category", "其他"),
        sourceLabel = o.optString("sourceLabel", ""),
        rawSummary = o.optString("rawSummary", ""),
        direction = o.optString("direction", "expense").ifBlank { "expense" },
        isWeekendPayout = o.optBoolean("isWeekendPayout", false),
        isMonthlyPattern = o.optBoolean("isMonthlyPattern", false),
        monthlyDay = o.optInt("monthlyDay", -1).takeIf { it in 1..31 },
        bankName = o.optString("bankName", "")
    )

    private fun itemToJson(it: PaymentDialogDedup.Item): JSONObject = JSONObject().apply {
        put("id", it.id)
        put("draft", draftToJson(it.draft))
        put("notifKey", it.notifKey)
        put("postTimeMs", it.postTimeMs)
        put("serial", it.serial)
        put("isSimulation", it.isSimulation)
    }

    private fun itemFromJson(o: JSONObject): PaymentDialogDedup.Item = PaymentDialogDedup.Item(
        id = o.optString("id", ""),
        draft = draftFromJson(o.optJSONObject("draft") ?: JSONObject()),
        notifKey = o.optString("notifKey", ""),
        postTimeMs = o.optLong("postTimeMs", 0L),
        serial = o.optString("serial", ""),
        isSimulation = o.optBoolean("isSimulation", false)
    )

    private fun parseList(arrStr: String?): MutableList<PaymentDialogDedup.Item> {
        val out = mutableListOf<PaymentDialogDedup.Item>()
        if (arrStr.isNullOrBlank()) return out
        runCatching {
            val arr = JSONArray(arrStr)
            for (i in 0 until arr.length()) {
                val it = itemFromJson(arr.optJSONObject(i) ?: continue)
                if (it.id.isNotBlank() && it.draft.amount > 0.0) out.add(it)
            }
        }
        return out
    }

    private fun readActive(p: android.content.SharedPreferences): PaymentDialogDedup.Item? {
        val s = p.getString(K_ACTIVE, null) ?: return null
        return runCatching { itemFromJson(JSONObject(s)) }.getOrNull()
    }

    private fun saveAll(ctx: Context, active: PaymentDialogDedup.Item?, queue: List<PaymentDialogDedup.Item>, recent: List<PaymentDialogDedup.Item>) {
        val qArr = JSONArray(); queue.forEach { qArr.put(itemToJson(it)) }
        val rArr = JSONArray(); recent.takeLast(60).forEach { rArr.put(itemToJson(it)) }
        val e = prefs(ctx).edit()
            .putString(K_QUEUE, qArr.toString())
            .putString(K_RECENT, rArr.toString())
        if (active != null) e.putString(K_ACTIVE, itemToJson(active).toString()) else e.remove(K_ACTIVE)
        e.commit()
    }

    private fun bumpVersion() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            version.intValue++
        } else {
            mainHandler.post { version.intValue++ }
        }
    }

    /** 提交一笔支付事件：自动判重（同通知/同流水号/45s 窗口），新事件直接显示或入队，持久化保存。 */
    fun submit(
        ctx: Context,
        draft: ExpenseClueParser.ExpenseDraft,
        notifKey: String,
        postTimeMs: Long,
        serial: String,
        isSimulation: Boolean = false,
        forceEventId: String? = null
    ): Pair<PaymentDialogDedup.Decision, String> {
        synchronized(lock) {
            val p = prefs(ctx)
            val active = readActive(p)
            val queue = parseList(p.getString(K_QUEUE, null))
            val recent = parseList(p.getString(K_RECENT, null)).filter { System.currentTimeMillis() - it.postTimeMs < 24 * 3600_000L }
            val id = forceEventId ?: ("pay_" + postTimeMs + "_" + Math.abs((notifKey + serial).hashCode()) % 100_000 + "_" + (1000..9999).random())
            val candidate = PaymentDialogDedup.Item(id, draft, notifKey, postTimeMs, serial.trim().uppercase(), isSimulation)
            val decision = PaymentDialogDedup.decide(candidate, active, queue, recent)
            if (decision == PaymentDialogDedup.Decision.DROP_DUPLICATE) {
                return decision to ""
            }
            val newQueue = ArrayList(queue)
            if (decision == PaymentDialogDedup.Decision.SHOW_NOW) {
                saveAll(ctx, candidate, newQueue, recent)
            } else {
                newQueue.add(candidate)
                saveAll(ctx, active, newQueue, recent)
            }
            bumpVersion()
            return decision to id
        }
    }

    fun activeRecord(ctx: Context): PaymentDialogDedup.Item? = synchronized(lock) { readActive(prefs(ctx)) }

    fun queuedCount(ctx: Context): Int = synchronized(lock) { parseList(prefs(ctx).getString(K_QUEUE, null)).size }

    /** 后台通知被点击时：若记录还在队列中则提前置顶为当前 active；若已是 active 保持原弹窗不叠加。 */
    fun promote(ctx: Context, recordId: String) {
        if (recordId.isBlank()) { bumpVersion(); return }
        synchronized(lock) {
            val p = prefs(ctx)
            val active = readActive(p)
            if (active?.id == recordId) { bumpVersion(); return }
            val queue = parseList(p.getString(K_QUEUE, null))
            val idx = queue.indexOfFirst { it.id == recordId }
            if (idx >= 0) {
                val target = queue.removeAt(idx)
                val newQueue = ArrayList<PaymentDialogDedup.Item>()
                if (active != null) newQueue.add(active)
                newQueue.addAll(queue)
                val recent = parseList(p.getString(K_RECENT, null))
                saveAll(ctx, target, newQueue, recent)
            }
        }
        bumpVersion()
    }

    /** 用户确认入账或关闭当前弹窗：写入 recent 防同通知回弹，推进队列下一项并持久化。 */
    fun completeActive(ctx: Context) {
        synchronized(lock) {
            val p = prefs(ctx)
            val active = readActive(p) ?: return
            val queue = parseList(p.getString(K_QUEUE, null))
            val recent = ArrayList(parseList(p.getString(K_RECENT, null))).apply { add(active) }
            val next = queue.firstOrNull()
            val rest = if (queue.size > 1) queue.drop(1) else emptyList()
            saveAll(ctx, next, rest, recent)
        }
        bumpVersion()
    }

    fun refreshFromDisk() { bumpVersion() }
}
