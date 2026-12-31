package com.zhaoxi.app.data

import java.time.LocalDate
import kotlin.random.Random

/**
 * 英语阅读「完成情况由系统自己判断」纯逻辑（JVM 可单测，不依赖 Android）。
 *
 * 判定依据（三项同时满足才算读完，绝不靠手动点「我读完了一次」）：
 * 1. 有效前台阅读时长 >= requiredSeconds（只累计前台可见时间，切后台/锁屏暂停，不能挂机刷时长）；
 * 2. 阅读覆盖进度 >= 85%（取本轮最大滚动比例，回看上文不丢进度；一屏可放下的短文记为 100%）；
 * 3. 理解核验通过：答对 1 道本篇重点生词自测选择题，或精读查阅 >= 3 个生词释义（二选一）。
 */
object EnglishReadingJudge {
    data class JudgeInput(
        val activeSeconds: Int,
        val maxScrollFraction: Float,
        val lookedWordsCount: Int,
        val quizPassed: Boolean
    )

    data class JudgeResult(
        val durationOk: Boolean,
        val progressOk: Boolean,
        val understandingOk: Boolean,
        val requiredSeconds: Int,
        val completed: Boolean
    )

    data class Quiz(val word: String, val correctCn: String, val options: List<String>)

    /** 按 180 词/分钟常规阅读速度约 55% 折算有效阅读下限，限制在 40–120 秒之间。 */
    fun requiredSeconds(totalWords: Int): Int =
        (totalWords.coerceAtLeast(60) / 180f * 60f * 0.55f).toInt().coerceIn(40, 120)

    fun evaluate(input: JudgeInput, totalWords: Int): JudgeResult {
        val req = requiredSeconds(totalWords)
        val durationOk = input.activeSeconds >= req
        val progressOk = input.maxScrollFraction >= 0.85f
        val understandingOk = input.quizPassed || input.lookedWordsCount >= 3
        return JudgeResult(durationOk, progressOk, understandingOk, req, durationOk && progressOk && understandingOk)
    }

    /** 今日可绑定的英语阅读任务：只匹配明确英语/英文/单词/背单词事项，绝不误伤「语文阅读笔记」等泛阅读任务。 */
    fun matchEnglishTask(tasks: List<TaskItem>, today: LocalDate): TaskItem? {
        val iso = today.toString()
        val words = listOf("英语", "英文", "背单词", "单词", "CET", "四级", "六级")
        return tasks
            .filter { !it.done && !it.isProcessItem && it.date == iso }
            .filter { t -> words.any { k -> t.title.contains(k, ignoreCase = true) } || (t.title.contains("阅读") && (t.title.contains("英") || t.title.contains("English", true))) }
            .sortedWith(compareBy({ it.time ?: "99:99" }, { it.createdAt }))
            .firstOrNull()
    }

    /** 由本篇生词表确定性生成 1 道四选一理解题（vocab: 单词 to 中文释义）。 */
    fun buildQuiz(vocab: List<Pair<String, String>>, seed: Int): Quiz? {
        val clean = vocab.filter { it.first.isNotBlank() && it.second.isNotBlank() }.distinctBy { it.first.lowercase() }
        if (clean.isEmpty()) return null
        val rng = Random(seed * 31 + 17)
        val target = clean[((seed % clean.size) + clean.size) % clean.size]
        val others = clean.filter { it.first.lowercase() != target.first.lowercase() }.map { it.second }.distinct()
        val pool = if (others.size >= 3) others else (others + listOf("明亮的", "缓慢的", "坚定的", "弯曲的", "安静的", "宽阔的", "潮湿的", "清脆的")).distinct()
        val distractors = pool.filter { it != target.second }.shuffled(rng).take(3)
        val opts = (distractors + target.second).shuffled(rng).take(4).let { chosen ->
            if (target.second in chosen) chosen else (chosen.dropLast(1) + target.second).shuffled(rng)
        }
        return Quiz(target.first, target.second, opts.distinct().let { d -> if (d.size == opts.size) d else opts })
    }

    fun isQuizAnswerCorrect(q: Quiz, selected: String): Boolean = selected == q.correctCn
}
