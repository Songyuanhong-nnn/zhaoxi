package com.zhaoxi.app.focus

import kotlin.random.Random

/**
 * 多片段（part）随机无重复队列：采用洗牌袋算法——每轮把所有 part 洗牌依次取出，袋内不重复；
 * 换袋时若新袋首元素与上一袋末元素相同，交换到袋内其它位置，保证「跨袋也不连续重复同一个 part」。
 * 纯 Kotlin 可 JVM 单测；线程安全由外部播放器 HandlerThread 串行保证。
 */
class NoisePartPicker(
    private val partCount: Int,
    private val random: Random = Random.Default,
    initialPart: Int = -1
) {
    private val bag = ArrayList<Int>()
    private var last: Int = initialPart

    init {
        require(partCount >= 1) { "partCount must be >= 1" }
    }

    /** 返回下一个要播放的 part 索引（0 until partCount）。 */
    fun next(): Int {
        if (bag.isEmpty()) refillAvoidingLast()
        val nextIdx = bag.removeAt(bag.size - 1)
        last = nextIdx
        return nextIdx
    }

    private fun refillAvoidingLast() {
        bag.clear()
        bag.addAll((0 until partCount).shuffled(random))
        if (partCount > 1 && bag.last() == last) {
            // 避免新袋末尾（下一个被弹出的元素）等于刚播完的 last
            val swapIdx = (0 until bag.size - 1).random(random)
            val tmp = bag[bag.size - 1]
            bag[bag.size - 1] = bag[swapIdx]
            bag[swapIdx] = tmp
        }
    }
}
