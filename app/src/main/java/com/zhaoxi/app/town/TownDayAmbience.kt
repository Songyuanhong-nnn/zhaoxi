package com.zhaoxi.app.town

import com.zhaoxi.app.data.ProcessSchedule
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import java.time.LocalDate

/**
 * 小镇「今日行程氛围物件」纯逻辑（类似节日展台道具，随真实日程自动出现在小镇周围）：
 * - 派对/聚餐/聚会 -> 广场摆上餐桌与食物气球；露营/野营 -> 摆上帐篷与篝火；出差/旅行/车次航班 -> 摆出旅行箱与路牌；
 * - 看电影 -> 露天幕布灯串；考试/备考 -> 书卷文具桌；会议/办公 -> 折叠办公桌与公文包。
 * 取代原来挂在小镇专注底下的一排「高铁车厢旅行」文字按钮：物件本身长在地图里，点物件才看详情或自选进不进实景。
 */
enum class DayPropKind { PARTY_TABLE, CAMP_TENT, LUGGAGE_TRIP, CINEMA_SCREEN, STUDY_DESK, WORK_DESK }

data class TownDayAmbienceProp(
    val key: String,
    val kind: DayPropKind,
    val label: String,
    val taskTitle: String,
    val timeLabel: String,
    val x: Float,
    val y: Float,
    val taskId: String,
    val immersiveKind: ImmersiveSceneSpec.Kind? = null,
    val hint: String,
    val isProcess: Boolean = true
)

object TownDayAmbience {
    /** 预验证的三个地图空位槽（远离现有固定热区与水面障碍，仅作为氛围物件摆放位，不新增碰撞体）。 */
    val SLOTS: List<Pair<Float, Float>> = listOf(
        Pair(672f, 224f),
        Pair(532f, 264f),
        Pair(864f, 264f)
    )

    fun kindOf(t: TaskItem): DayPropKind? {
        val s = "${t.title} ${t.place} ${t.note} ${t.rawSegment}"
        return when {
            Regex("露营|野营|帐篷|野炊|营地").containsMatchIn(s) -> DayPropKind.CAMP_TENT
            Regex("派对|聚会|聚餐|生日宴|庆生|宴会|轰趴|团建吃饭").containsMatchIn(s) || (t.type == TaskType.MEAL && t.time != null) -> DayPropKind.PARTY_TABLE
            t.type == TaskType.MOVIE || Regex("看电影|影院|观影").containsMatchIn(s) -> DayPropKind.CINEMA_SCREEN
            t.type == TaskType.EXAM -> DayPropKind.STUDY_DESK
            t.type == TaskType.MEETING -> DayPropKind.WORK_DESK
            t.type == TaskType.TRIP || t.type == TaskType.COMMUTE || Regex("出差|差旅|高铁|动车|火车|航班|飞机|机票|车票").containsMatchIn(s) -> DayPropKind.LUGGAGE_TRIP
            t.type == TaskType.HOMEWORK || Regex("备考|复习|考研").containsMatchIn(s) -> DayPropKind.STUDY_DESK
            Regex("上班|办公|工作汇报|客户拜访").containsMatchIn(s) -> DayPropKind.WORK_DESK
            else -> null
        }
    }

    /** 已手动完成/取消(done=true)、或进程已到显式结束时刻的事项不再触发小镇氛围物件（如旅行结束后撤掉行李箱）。 */
    fun isStillActiveToday(t: TaskItem, now: java.time.LocalDateTime = java.time.LocalDateTime.now()): Boolean {
        if (t.done) return false
        val explicitEnd = ProcessSchedule.normalizeHm(t.endTime) ?: ProcessSchedule.noteEndTime(t.note)
        if (explicitEnd != null) {
            val endAt = ProcessSchedule.endDateTime(t)
            if (endAt != null && !endAt.isAfter(now)) return false
        }
        return true
    }

    fun detectToday(tasks: List<TaskItem>, today: LocalDate, now: java.time.LocalDateTime = java.time.LocalDateTime.now()): List<TownDayAmbienceProp> {
        val iso = today.toString()
        val candidates = tasks.filter { it.date == iso && !it.source.startsWith("travel_prep:") && isStillActiveToday(it, now) }
            .sortedWith(compareBy({ it.time ?: "99:99" }, { it.createdAt }))
        val seenKinds = LinkedHashSet<DayPropKind>()
        val out = ArrayList<TownDayAmbienceProp>()
        for (t in candidates) {
            val k = kindOf(t) ?: continue
            if (!seenKinds.add(k)) continue
            val (x, y) = SLOTS.getOrNull(out.size) ?: break
            val (label, hint) = when (k) {
                DayPropKind.PARTY_TABLE -> "派对餐桌" to "今天的聚餐/派对安排在小镇里摆了一桌好吃的。去赴约前先把手上任务收个尾吧。"
                DayPropKind.CAMP_TENT -> "露营帐篷" to "今天有露营计划，镇上草坪搭起了帐篷与营灯，提醒你看清出发时间、别忘带外套。"
                DayPropKind.LUGGAGE_TRIP -> "出发行装角" to "今天有出行/差旅行程，行李箱与路牌已经就位。点下面可看从几点到几点与行前准备。"
                DayPropKind.CINEMA_SCREEN -> "露天幕布角" to "今天安排了观影，小镇立起了幕布与灯串。开场前记得预留路上通勤时间。"
                DayPropKind.STUDY_DESK -> "考前书卷台" to "今天有考试/备考安排，书卷与文具桌已经摆好。按「从几点到几点」的时段从容应考。"
                DayPropKind.WORK_DESK -> "移动办公桌" to "今天有会议/工作行程，折叠办公位已摆好，到点自动开始与结束。"
            }
            out.add(
                TownDayAmbienceProp(
                    key = "day_prop_${k.name}_${t.id}",
                    kind = k,
                    label = label,
                    taskTitle = t.title,
                    timeLabel = t.timeLabel(),
                    x = x, y = y,
                    taskId = t.id,
                    immersiveKind = if (k == DayPropKind.LUGGAGE_TRIP || k == DayPropKind.CINEMA_SCREEN) ImmersiveSceneSpec.kindForTask(t) else null,
                    hint = hint,
                    isProcess = ProcessSchedule.isProcess(t)
                )
            )
        }
        return out
    }
}
