package com.zhaoxi.app.town

import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import java.time.LocalDate

/**
 * 小镇「实景沉浸动画」规格（纯逻辑，可 JVM 单测）：
 * 让真实任务在小镇里对应「看得见的生活场景」，不只满足于出发站纸飞机：
 * - 旅行细分：高铁/火车车厢内景、飞机舷窗云海、大巴公路前窗（支持智能识别 + 用户手动一键切换）；
 * - 观影：电影院观众席巨幕与放映光束；
 * - 以此类推：演唱会舞台荧光海、会议室组会、医院候诊、餐桌美食、自习室读书等。
 */
object ImmersiveSceneSpec {

    enum class Kind(
        val code: String,
        val sceneTitle: String,
        val badge: String,
        val durationMs: Long,
        val firstDailyCoins: Int
    ) {
        TRAIN("TRAIN", "高铁车厢 · 窗外山野飞驰", "🚄", 16_000L, 6),
        FLIGHT("FLIGHT", "飞机舷窗 · 云海与机翼", "✈️", 18_000L, 6),
        COACH("COACH", "旅行大巴 · 公路与远山", "🚌", 14_000L, 5),
        CINEMA("CINEMA", "影院观众席 · 巨幕放映中", "🎬", 16_000L, 5),
        STAGE("STAGE", "演出现场 · 舞台灯光与荧光海", "🎤", 15_000L, 5),
        MEETING("MEETING", "会议室 · 投影与白板讨论", "📊", 12_000L, 3),
        MEDICAL("MEDICAL", "医院候诊 · 叫号屏与明亮大厅", "🏥", 12_000L, 3),
        MEAL("MEAL", "餐桌时间 · 热气腾腾的一餐", "🍲", 12_000L, 3),
        STUDY("STUDY", "自习室 · 台灯与翻书声", "📖", 12_000L, 3)
    }

    data class ImmersiveEntry(
        val id: String,
        val kind: Kind,
        val taskTitle: String,
        val time: String?,
        val place: String,
        val hotspotX: Float,
        val hotspotY: Float,
        val allowTransportSwitch: Boolean = false
    )

    private val TRAIN_CODE = Regex("\\b(?:G|D|C|K|T|Z|S)\\d{1,5}\\b", RegexOption.IGNORE_CASE)
    private val FLIGHT_CODE = Regex("\\b(?:CA|MU|CZ|ZH|HU|MF|SC|GS|MF|9C|HO|KN|TV|JD|NS|AQ|DZ|UQ|RY)\\d{3,4}\\b", RegexOption.IGNORE_CASE)

    fun isTrainHint(text: String): Boolean {
        val s = text.trim()
        return TRAIN_CODE.containsMatchIn(s) || listOf("火车", "高铁", "动车", "列车", "火车站", "车票", "卧铺", "二等座", "12306").any { s.contains(it, ignoreCase = true) }
    }

    fun isFlightHint(text: String): Boolean {
        val s = text.trim()
        return FLIGHT_CODE.containsMatchIn(s) || listOf("飞机", "航班", "机场", "登机", "机票", "舷窗", "值机", "起飞").any { s.contains(it, ignoreCase = true) }
    }

    fun transportKindOf(task: TaskItem?): Kind {
        val text = task?.let { "${it.title} ${it.place} ${it.note} ${it.raw}" } ?: return Kind.TRAIN
        return when {
            isFlightHint(text) -> Kind.FLIGHT
            isTrainHint(text) -> Kind.TRAIN
            text.contains("大巴") || text.contains("巴士") || text.contains("客车") || text.contains("自驾") -> Kind.COACH
            else -> Kind.TRAIN // 默认高铁体验最佳，弹窗内可一键切换飞机/大巴
        }
    }

    fun isStageTask(t: TaskItem): Boolean {
        if (t.type == TaskType.HOMEWORK || t.type == TaskType.EXAM) return false
        val s = "${t.title} ${t.place} ${t.note}".lowercase()
        return listOf("演唱会", "演出", "话剧", "音乐剧", "音乐会", "livehouse", "音乐节", "舞剧", "舞台剧").any { s.contains(it) }
    }

    /** 由任务类型与文本推导适合的沉浸场景（兼容 Cinema/Travel 之外的「以此类推」任务）。 */
    fun kindForTask(t: TaskItem): Kind = when {
        t.type == TaskType.TRIP || TownLifeConnect.isTravelTask(t) -> transportKindOf(t)
        TownLifeConnect.isMovieTask(t) -> Kind.CINEMA
        isStageTask(t) -> Kind.STAGE
        t.type == TaskType.MEETING -> Kind.MEETING
        t.type == TaskType.MEDICAL -> Kind.MEDICAL
        t.type == TaskType.MEAL -> Kind.MEAL
        t.type == TaskType.EXAM || t.type == TaskType.HOMEWORK -> Kind.STUDY
        else -> Kind.STUDY
    }

    /**
     * 汇总今天所有值得在小镇/专注页触发实景体验的任务入口。
     * 不与 TownLifeConnect 的地图热点硬绑定死数量：返回完整列表供「今日行程实景」面板与小镇热点使用。
     */
    fun entriesForToday(tasks: List<TaskItem>, today: LocalDate): List<ImmersiveEntry> {
        val iso = today.toString()
        val sorted = tasks.filter { it.date == iso && !it.source.startsWith("travel_prep:") }
            .sortedWith(compareBy({ it.done }, { it.time ?: "99:99" }, { it.createdAt }))
        val usedIds = mutableSetOf<String>()
        val out = ArrayList<ImmersiveEntry>()
        var slot = 0

        fun push(kind: Kind, t: TaskItem, x: Float, y: Float, allowSwitch: Boolean = false) {
            if (!usedIds.add(t.id)) return
            out.add(ImmersiveEntry("imm_${t.id}", kind, t.title.ifBlank { kind.sceneTitle }, t.time, t.place, x, y, allowSwitch))
        }

        // 第一位优先放旅行与电影（保证地图原有旅行站台/露天影院位置衔接），其它类型依次排在广场东侧体验长廊
        val travel = sorted.firstOrNull { TownLifeConnect.isTravelTask(it) }
        if (travel != null) push(transportKindOf(travel), travel, TownLifeConnect.travelHotspot().x, TownLifeConnect.travelHotspot().y, allowSwitch = true)

        val movie = sorted.firstOrNull { TownLifeConnect.isMovieTask(it) && it.id !in usedIds }
        if (movie != null) push(Kind.CINEMA, movie, TownLifeConnect.cinemaHotspot().x, TownLifeConnect.cinemaHotspot().y)

        for (t in sorted) {
            if (t.id in usedIds) continue
            if (t.done) continue
            // 其余类型进入广场「生活体验长廊」位置序列（不压在道路主热区上）
            val kind = kindForTask(t)
            val (lx, ly) = when (slot % 4) {
                0 -> 1128f to 286f
                1 -> 1182f to 286f
                2 -> 1128f to 322f
                else -> 1182f to 322f
            }
            push(kind, t, lx, ly)
            slot++
        }
        return out.take(7)
    }

    /** 现实时间相位（用于高铁车厢 / 飞机舷窗 / 大巴窗外匹配现实昼夜）。 */
    enum class SceneDayPhase(val label: String) { DAWN("清晨"), DAY("白天"), DUSK("黄昏傍晚"), NIGHT("夜晚") }

    fun dayPhaseOf(minuteOfDay: Int): SceneDayPhase {
        val m = ((minuteOfDay % 1440) + 1440) % 1440
        return when {
            m in 300..419 -> SceneDayPhase.DAWN
            m in 420..1019 -> SceneDayPhase.DAY
            m in 1020..1139 -> SceneDayPhase.DUSK
            else -> SceneDayPhase.NIGHT
        }
    }

    /** 手动切换交通方式。 */
    fun switchTransport(kind: Kind, target: Kind): Kind =
        if (target in listOf(Kind.TRAIN, Kind.FLIGHT, Kind.COACH)) target else kind
}
