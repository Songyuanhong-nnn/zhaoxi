package com.zhaoxi.app.rocket

import android.content.Context
import java.security.MessageDigest

/**
 * 星舰邀请码核销纯逻辑（不依赖 Android API，JVM 可测）：
 * - App 内只内置 20 个邀请码的规范化 SHA-256 哈希，不存明文，避免反编译直接抄走整批邀请码；
 * - 规范化忽略横杠与空格并统一大写；一个邀请码核销一次后即进入已用集合，不可重复使用。
 */
object StarshipInviteLogic {
    enum class RedeemStatus { SUCCESS, ALREADY_USED, INVALID }

    data class RedeemOutcome(val status: RedeemStatus, val messageZh: String)

    fun normalize(raw: String): String = raw.uppercase(java.util.Locale.US).filter { it.isLetterOrDigit() }

    fun sha256Hex(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    /** 纯函数核销判定：给定有效哈希池、历史已用哈希池与输入串，返回结果与新的已用哈希集合（不自动加次数，由存储层原子累加）。 */
    fun checkRedeem(raw: String, validHashes: Set<String>, usedHashes: Set<String>): Pair<RedeemOutcome, Set<String>> {
        val h = sha256Hex(normalize(raw))
        if (raw.isBlank() || h !in validHashes) {
            return Pair(RedeemOutcome(RedeemStatus.INVALID, "邀请码无效，请核对后重试（注意区分字母与数字）"), usedHashes)
        }
        if (h in usedHashes) {
            return Pair(RedeemOutcome(RedeemStatus.ALREADY_USED, "该邀请码已经被使用过 1 次了，一个邀请码只能免费使用一次"), usedHashes)
        }
        return Pair(
            RedeemOutcome(RedeemStatus.SUCCESS, "邀请码核销成功！已获得 1 次免费正式星舰航程（出票免押金、免 60 分钟门槛）"),
            usedHashes + h
        )
    }
}

/** 本机持久化邀请码已用集合与剩余免费次数（纯本地 SharedPreferences，零云数据库消耗；出票扣次数、未起飞退票返还）。 */
object StarshipInviteStore {
    private const val PREFS = "zhaoxi_starship_invite_v1"
    private const val KEY_USED = "used_hashes"
    private const val KEY_CREDITS = "invite_credits"

    val VALID_CODE_HASHES: Set<String> = setOf(
        "08b6dd2a8184dd5f75ae988ef26e9d7f0bfd551e81f05e05cdaa676d8bb06731",
        "159351a5a7a2bfbc0e0a1565607fe1e38a73622c52d9865529687ae62cabee4c",
        "1750f134063ae31a9f55c80fe76e63a64741a4b6300b48b2b9bc25b20b8088ea",
        "1fcce9008c3589cd503da04b18e36f5af99dcd13fe65c9c4ffaa53bdb07b0d9f",
        "323b8329204d5ffeb5dffd2e984eca095386feab7b9b3eeed5c41cb8b42b0a93",
        "38223b73304dc7d6897c276bbb72034f4e6d22511b616e823f6579cc5bc1c590",
        "41dde357b6aaca10aa3a8112a11f69f81b01997b8e86184355edd352db54191b",
        "5ad5ee14243dd5ccd516c26587f0524def139653ef5e6602e0ac74782b8d0e76",
        "5c815bffcc3dac7e3b2fb9940a2a2719b98a707a1e7a7a082f26911a5d523294",
        "60e1747e8d2b41369ba99bd477fa94762d9e11d248551d9d457b1c9aa3347f01",
        "8217d0f857dd62f825fc355447ad8a06ca37ef33c5e890092bc56037ba25e857",
        "8d943edbf108dd4e1b37b53391226e897dfcd2205e6e7e6ccb240c1fb427a239",
        "93c9881937e6f384ef32b92eb084d3e8a9c0a4b09eba313d99515406e4a599d3",
        "9a72de4707a59ca055beabf570abfbabdbc6d53e36e7d2f894c06dbb2205ef3c",
        "9dbe2d6560905abc178ecfe8c99d8412e19ab447c5f8a74d2fb65065a62dde2b",
        "a08425e28c2ff2618871a80a0529ac33c7cbe4d4a7b96cec5100cc07d098a95f",
        "a76f12acf6cfe3a67c7106d203352cc74fbb71f8732451755c3134b352659978",
        "e4f27159a9222adbcd86daf3984ed18f336fc4f3ae2094e02389b8e04e579f2a",
        "e6746e520059622c8f20de86a21c19fd7d065c92ed0c823a7c99f4a91687a757",
        "fbfb9bc84d3905a9c979a56f799f346b1cdc0c8579b44b58f60cb1d2c03f8dbc"
    )

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun credits(ctx: Context): Int = prefs(ctx).getInt(KEY_CREDITS, 0).coerceAtLeast(0)

    @Synchronized
    fun usedCount(ctx: Context): Int = prefs(ctx).getStringSet(KEY_USED, emptySet())?.size ?: 0

    @Synchronized
    fun redeem(ctx: Context, raw: String): StarshipInviteLogic.RedeemOutcome {
        val p = prefs(ctx)
        val used = p.getStringSet(KEY_USED, emptySet()) ?: emptySet()
        val (outcome, nextUsed) = StarshipInviteLogic.checkRedeem(raw, VALID_CODE_HASHES, used)
        if (outcome.status == StarshipInviteLogic.RedeemStatus.SUCCESS) {
            val nextCredits = p.getInt(KEY_CREDITS, 0).coerceAtLeast(0) + 1
            // 用同步 commit 保证同一邀请码并发/连续点击不会被重复核销
            val ok = p.edit().putStringSet(KEY_USED, nextUsed).putInt(KEY_CREDITS, nextCredits).commit()
            if (!ok) return StarshipInviteLogic.RedeemOutcome(StarshipInviteLogic.RedeemStatus.INVALID, "本机存储写入失败，请稍后再试")
        }
        return outcome
    }

    /** 出票消费 1 次邀请码免费额度（有则扣 1 并返回 true）。 */
    @Synchronized
    fun consumeCredit(ctx: Context): Boolean {
        val p = prefs(ctx)
        val cur = p.getInt(KEY_CREDITS, 0)
        if (cur <= 0) return false
        return p.edit().putInt(KEY_CREDITS, cur - 1).commit()
    }

    /** 未起飞退票返还 1 次邀请额度。 */
    @Synchronized
    fun refundCredit(ctx: Context) {
        val p = prefs(ctx)
        p.edit().putInt(KEY_CREDITS, p.getInt(KEY_CREDITS, 0).coerceAtLeast(0) + 1).commit()
    }
}
