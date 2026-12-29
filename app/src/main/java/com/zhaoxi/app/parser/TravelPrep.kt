package com.zhaoxi.app.parser

import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.TaskStore
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs

/**
 * 智能排期中的「旅行行前准备」：
 * 旅行当天本身属于生活体验/出行，绝不塞进傍晚作业时段；改为在出发前自动生成行前准备事项。
 * 通过 source = "travel_prep:<tripId>" 与 note 内 [prep:stage] 标记做幂等去重，重复点智能排期不会生成重复项。
 */
object TravelPrep {
    private val TRAVEL_WORDS = listOf(
        "旅行", "旅游", "出游", "周边游", "自驾游", "度假", "露营", "去玩", "自由行", "跟团", "背包游", "citywalk",
        "vacation", "road trip", "trip to"
    )

    fun isTravelActivity(title: String, type: TaskType? = null): Boolean {
        if (type == TaskType.TRIP) return true
        val t = title.lowercase()
        return TRAVEL_WORDS.any { t.contains(it.lowercase()) }
    }

    private data class Stage(val stage: Int, val daysBefore: Int, val time: String?, val label: String)

    private val STAGES = listOf(
        Stage(0, 10, "10:30", "预订往返车票/机票"),
        Stage(1, 6, "16:00", "预订住宿与查路线攻略"),
        Stage(2, 3, "19:30", "整理行李清单（衣物/洗漱/常备药）"),
        Stage(3, 1, "20:00", "核对证件、天气与随身充电设备")
    )

    fun plan(tasks: List<TaskItem>, today: LocalDate, now: LocalTime = LocalTime.now()): List<TaskItem> {
        val trips = tasks.filter {
            !it.done && !it.source.startsWith("travel_prep:") && isTravelActivity(it.title, it.type) &&
                !it.localDate().isBefore(today) && !it.localDate().isAfter(today.plusDays(21))
        }.sortedBy { it.date }

        val out = ArrayList<TaskItem>()
        val busy = tasks.filter { !it.done && it.time != null }.groupBy { it.date }.mapValues { e -> e.value.map { it.time!! } }.toMutableMap()

        fun clash(dateIso: String, time: String?): Boolean {
            if (time == null) return false
            val m = toMin(time)
            return busy[dateIso].orEmpty().any { b -> b.length >= 4 && abs(toMin(b) - m) < 45 }
        }

        for (trip in trips) {
            val tripDate = trip.localDate()
            val daysLeft = (tripDate.toEpochDay() - today.toEpochDay()).toInt()
            val chosen = ArrayList<Pair<Stage, LocalDate>>()

            if (daysLeft <= 0) {
                // 今天就要出发：补一条立即核对的清单（不挤占夜间睡觉时段）
                val hm = if (now.hour < 21) String.format("%02d:00", (now.hour + 1).coerceAtMost(21)) else null
                out.add(makePrep(trip, Stage(3, 0, hm, "出发前核对证件、充电与随身行李"), today))
            } else {
                for (st in STAGES) {
                    val idealOffset = daysLeft - st.daysBefore
                    if (idealOffset < 0) continue // 出发前窗口已过则不再补订过早的项目
                    val d = today.plusDays(idealOffset.toLong())
                    if (d.isAfter(tripDate.minusDays(1)) && daysLeft > 1 && st.daysBefore > 0) continue
                    chosen.add(st to d)
                }
                if (chosen.isEmpty()) {
                    chosen.add(STAGES.last() to today)
                }
                // 若日期全部撞在已有定时任务上，为每个准备项找同天邻近空档
                for ((st, baseDate) in chosen) {
                    val tag = "[prep:${st.stage}]"
                    val src = "travel_prep:${trip.id}"
                    val dup = (tasks + out).any { t -> t.source == src && t.note.contains(tag) && !t.done }
                    if (dup) continue
                    var timeStr: String? = st.time
                    val hmMin = timeStr?.let { toMin(it) }
                    if (baseDate == today && hmMin != null && hmMin <= now.hour * 60 + now.minute + 15) {
                        timeStr = if (now.hour < 20) String.format("%02d:%02d", now.hour + 1, now.minute) else null
                    }
                    if (clash(baseDate.toString(), timeStr)) {
                        val alts = listOf("10:00", "11:30", "14:30", "17:00", "19:00", "21:00")
                        timeStr = alts.firstOrNull { !clash(baseDate.toString(), it) } ?: timeStr
                    }
                    val item = makePrep(trip, st, baseDate, timeStr)
                    if (item.time != null) busy[baseDate.toString()] = busy[baseDate.toString()].orEmpty() + item.time!!
                    out.add(item)
                }
            }
        }
        fun tagOf(t: TaskItem): String = t.note.substringAfter("[prep:", "").substringBefore("]")
        return out.distinctBy { it.source + "|" + tagOf(it) }.filter { item ->
            val tg = tagOf(item)
            tasks.none { t -> !t.done && t.source == item.source && t.note.contains("[prep:$tg]") }
        }
    }

    private fun makePrep(trip: TaskItem, st: Stage, date: LocalDate, overrideTime: String? = null): TaskItem {
        val time = overrideTime ?: st.time
        val title = "${st.label} · ${trip.title.take(18)}"
        return TaskItem(
            id = TaskStore.newId("prep"),
            title = title,
            type = TaskType.TASK,
            date = date.toString(),
            time = time,
            note = "行前准备 [prep:${st.stage}] · 关联旅行「${trip.title}」（${trip.date}）",
            source = "travel_prep:${trip.id}",
            explicitDate = true
        )
    }

    private fun toMin(t: String): Int {
        val p = t.take(5).split(":")
        return (p.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0)
    }
}
