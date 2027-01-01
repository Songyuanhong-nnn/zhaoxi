package com.zhaoxi.app.rocket

/**
 * 点火喊号倒计时反悔期结算策略（纯函数，JVM 可单测）。
 *
 * 规则：自检通过后进入的喊号 + 10..1 倒计时 + 语音播报阶段（stage == "ignition"）属于正式起飞前的反悔期。
 * 在该阶段点击反悔取消、按系统返回键、或切出 App 退到后台（ON_STOP）：
 * - 尚未调用 FocusEngine.start，不启动强制专注、不记录任何失败/中断、不扣任何工分；
 * - 已扣押的船票押金本金 100% 全额退回（refundCoins == depositPaid），邀请免费码额度一并退回；
 * - 幂等：一旦取消结算过或已正式 liftoff，再次触发（如同时收到返回键与 ON_STOP）绝不二次退款或重复回滚。
 */
object IgnitionRegretPolicy {
    const val IGNITION_STAGE = "ignition"
    const val AFTER_CANCEL_STAGE = "ticket" // 押金已退回，回到船票步可重新出票（杜绝押金已退却 0 押点火的漏洞）

    data class Decision(
        val shouldCancel: Boolean,
        val refundCoins: Int,
        val refundInvite: Boolean,
        val nextStage: String,
        val bannerZh: String
    )

    fun settle(currentStage: String, depositPaid: Int, inviteUsed: Boolean, alreadySettled: Boolean): Decision {
        if (currentStage != IGNITION_STAGE || alreadySettled) {
            return Decision(false, 0, false, currentStage, "")
        }
        val coins = depositPaid.coerceAtLeast(0)
        val msg = if (coins > 0) {
            "已取消点火并全额退还押金 $coins 工分，工分零扣除（倒计时未结束尚未正式起飞）"
        } else {
            "已取消点火退出反悔期，未扣任何工分、押金全额退还（倒计时未结束尚未正式起飞）"
        }
        return Decision(true, coins, inviteUsed, AFTER_CANCEL_STAGE, msg)
    }
}
