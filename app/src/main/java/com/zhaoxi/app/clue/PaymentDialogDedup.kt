package com.zhaoxi.app.clue

/**
 * 支付确认弹窗去重与「两笔同金额同一收款人」区分纯逻辑（JVM 可单测）：
 * 1. 弹窗未消去前持久化保存（active + queue），同一通知重复回调绝不叠第二个弹窗；
 * 2. 区分「同一笔支付的重复推送」与「同金额同一收款人的两笔真实支付」：
 *    - 有交易流水号：按流水号精确判同（两笔真实支付流水号必不同 → 判为两笔）；
 *    - 无流水号：优先比系统通知 key + postTime 时间差；同来源同方向同金额同收款人时，间隔 < 45 秒视为同一笔重复推送，
 *      间隔 ≥ 45 秒视为另一笔独立真实支付（可排队依次确认，绝不误吞第二笔钱）。
 */
object PaymentDialogDedup {

    const val RAPID_WINDOW_MS = 45_000L              // 无流水号时 45 秒内同额同商户判同笔重复推送
    const val NOTIF_DUP_WINDOW_MS = 30 * 60_000L     // 同一通知 key 30 分钟内的刷新回调判重复
    const val SERIAL_DUP_WINDOW_MS = 12 * 3600_000L  // 同交易流水号 12 小时内不重复弹窗

    enum class Decision { SHOW_NOW, ENQUEUE, DROP_DUPLICATE }

    data class Item(
        val id: String,
        val draft: ExpenseClueParser.ExpenseDraft,
        val notifKey: String,
        val postTimeMs: Long,
        val serial: String = "",
        val isSimulation: Boolean = false
    )

    private val SERIAL_REGEX = Regex("(?:交易流水号|交易单号|商户单号|支付订单号|订单号|参考号|凭证号|流水号)\\s*[:：#]?\\s*([A-Za-z0-9\\-]{6,40})")

    fun extractSerial(text: String): String {
        val m = SERIAL_REGEX.find(text) ?: return ""
        return m.groupValues[1].trim().uppercase()
    }

    fun cleanMerchant(m: String): String = m.trim().replace(Regex("\\s+"), "")

    /** 判断 candidate 与 existing 是否同一笔支付事件（nowMs 仅作时间回拨保护，核心比较 postTime 间隔）。 */
    fun isSamePaymentEvent(candidate: Item, existing: Item): Boolean {
        if (candidate.id == existing.id) return true
        val delta = kotlin.math.abs(candidate.postTimeMs - existing.postTimeMs)

        if (candidate.isSimulation && existing.isSimulation) {
            // 模拟测试按钮：每次点击代表一笔独立的模拟支付（除非同 id）
            return false
        }

        // 1) 同一系统通知 key（用户尚未消去通知/弹窗，通知被原样刷新）：30 分钟内判重复
        if (candidate.notifKey.isNotBlank() && candidate.notifKey == existing.notifKey) {
            return delta < NOTIF_DUP_WINDOW_MS
        }

        // 2) 交易流水号 / 订单号一致：12 小时内必为同一笔交易（不同流水号直接跳过此规则，不会误杀同额两笔）
        val s1 = candidate.serial
        val s2 = existing.serial
        if (s1.isNotBlank() && s2.isNotBlank()) {
            if (s1 == s2) return delta < SERIAL_DUP_WINDOW_MS
            // 双方均带明确流水号且不同：确定为两笔不同真实交易，绝不落入 45 秒同额兜底误吞
            return false
        }

        // 3) 无相同流水号兜底：同来源 + 同方向 + 同金额 + 同收款人，短窗口（45s）判同笔跨通道重推，超窗判两笔真实支付
        val sameCounterparty = cleanMerchant(candidate.draft.merchant) == cleanMerchant(existing.draft.merchant)
        val sameAmount = kotlin.math.abs(candidate.draft.amount - existing.draft.amount) < 0.005
        val sameDir = candidate.draft.direction == existing.draft.direction
        val sameSource = candidate.draft.bankName.isNotBlank() && candidate.draft.bankName == existing.draft.bankName ||
            candidate.draft.sourceLabel == existing.draft.sourceLabel
        if (sameCounterparty && sameAmount && sameDir && sameSource) {
            return delta < RAPID_WINDOW_MS
        }
        return false
    }

    fun decide(candidate: Item, active: Item?, queued: List<Item>, recent: List<Item>): Decision {
        val allKnown = ArrayList<Item>().apply {
            if (active != null) add(active)
            addAll(queued)
            addAll(recent)
        }
        if (allKnown.any { isSamePaymentEvent(candidate, it) }) return Decision.DROP_DUPLICATE
        return if (active == null) Decision.SHOW_NOW else Decision.ENQUEUE
    }
}
