package com.zhaoxi.app.town

import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.parser.TravelPrep
import com.zhaoxi.app.ui.screens.Hotspot
import java.time.LocalDate

enum class LifeSceneKind { MOVIE, TRAVEL }

data class TownLifeScene(
    val kind: LifeSceneKind,
    val taskId: String,
    val title: String,
    val time: String?,
    val place: String,
    val completed: Boolean,
    val hotspot: Hotspot
)

/**
 * 专注小镇 × 真实行程联动（纯逻辑，JVM 可测）：
 * 仅把「当天」且非行前准备、非普通作业/考试的「看电影 / 去旅行」真实活动映射进小镇；
 * 写代码、开会、做作业等普通任务不会触发，避免小镇被日常琐事塞满。
 */
object TownLifeConnect {
    const val CINEMA_HOTSPOT_ID = "life_cinema"
    const val TRAVEL_HOTSPOT_ID = "life_travel"

    private val CINEMA_WORDS = listOf("电影", "观影", "影院", "cinema", "movie", "film night")
    private val TRAVEL_PLACE_WORDS = listOf("机场", "高铁", "车站", "火车站", "景区", "度假区")

    fun cinemaHotspot(): Hotspot = Hotspot(CINEMA_HOTSPOT_ID, 1030f, 238f, 26f, "今日露天影院 · 坐下来观影", "Open-air cinema")

    fun travelHotspot(): Hotspot = Hotspot(TRAVEL_HOTSPOT_ID, 832f, 196f, 23f, "旅行出发站台 · 点我出发", "Trip departure point")

    fun isMovieTask(t: TaskItem): Boolean {
        if (t.type == TaskType.HOMEWORK || t.type == TaskType.EXAM) return false
        if (t.type == TaskType.MOVIE) return true
        val text = (t.title + " " + t.place + " " + t.note).lowercase()
        return CINEMA_WORDS.any { text.contains(it.lowercase()) }
    }

    fun isTravelTask(t: TaskItem): Boolean {
        if (t.type == TaskType.HOMEWORK || t.type == TaskType.EXAM) return false
        if (TravelPrep.isTravelActivity(t.title, t.type)) return true
        val text = (t.title + " " + t.place).lowercase()
        return TRAVEL_PLACE_WORDS.any { t.title.contains("去") && text.contains(it.lowercase()) }
    }

    fun detectToday(tasks: List<TaskItem>, date: LocalDate, now: java.time.LocalDateTime = java.time.LocalDateTime.now()): List<TownLifeScene> {
        val iso = date.toString()
        val candidates = tasks.asSequence()
            .filter { it.date == iso && com.zhaoxi.app.town.TownDayAmbience.isStillActiveToday(it, now) }
            .filter { !it.source.startsWith("travel_prep:") }
            .filter { it.type != TaskType.HOMEWORK && it.type != TaskType.EXAM }
            .toList()
        val sortComparator = compareBy<TaskItem> { it.time ?: "99:99" }.thenBy { it.createdAt }

        val travelTask = candidates.filter { isTravelTask(it) }.sortedWith(sortComparator).firstOrNull()
        val movieTask = candidates.filter { isMovieTask(it) && (travelTask == null || it.id != travelTask.id) }.sortedWith(sortComparator).firstOrNull()

        val out = ArrayList<TownLifeScene>(2)
        if (travelTask != null) {
            out.add(
                TownLifeScene(
                    kind = LifeSceneKind.TRAVEL,
                    taskId = travelTask.id,
                    title = travelTask.title.ifBlank { "今日旅行" },
                    time = travelTask.time,
                    place = travelTask.place,
                    completed = travelTask.done,
                    hotspot = travelHotspot()
                )
            )
        }
        if (movieTask != null) {
            out.add(
                TownLifeScene(
                    kind = LifeSceneKind.MOVIE,
                    taskId = movieTask.id,
                    title = movieTask.title.ifBlank { "今日观影" },
                    time = movieTask.time,
                    place = movieTask.place,
                    completed = movieTask.done,
                    hotspot = cinemaHotspot()
                )
            )
        }
        return out
    }
}
