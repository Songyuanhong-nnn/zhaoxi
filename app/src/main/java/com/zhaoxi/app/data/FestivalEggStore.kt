package com.zhaoxi.app.data

import android.content.Context

/** 节日彩蛋解锁与 +10 工分奖励领取持久化（synchronized + commit 原子写，防重组/重进重复发工分）。 */
object FestivalEggStore {
    private const val PREFS = "zhaoxi_festival_egg_prefs_v1"

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun foundItems(ctx: Context, groupKey: String): Set<String> =
        HashSet(prefs(ctx).getStringSet("found_$groupKey", emptySet()) ?: emptySet())

    fun isBonusClaimed(ctx: Context, groupKey: String): Boolean =
        prefs(ctx).getBoolean("bonus_$groupKey", false)

    @Synchronized
    fun revealItem(ctx: Context, groupKey: String, itemLabel: String, totalItems: Int): FestivalEggLogic.RevealOutcome {
        val p = prefs(ctx)
        val found = HashSet(p.getStringSet("found_$groupKey", emptySet()) ?: emptySet())
        val isNew = found.add(itemLabel)
        val allFound = FestivalEggLogic.isAllFound(totalItems, found.size)
        var bonusAwarded = false
        var claimed = p.getBoolean("bonus_$groupKey", false)
        if (allFound && !claimed) {
            claimed = true
            bonusAwarded = true
        }
        p.edit()
            .putStringSet("found_$groupKey", found)
            .putBoolean("bonus_$groupKey", claimed)
            .commit()
        return FestivalEggLogic.RevealOutcome(
            isNewlyFound = isNew,
            foundCount = found.size,
            totalItems = totalItems,
            bonusJustAwarded = bonusAwarded,
            allFound = allFound
        )
    }
}
