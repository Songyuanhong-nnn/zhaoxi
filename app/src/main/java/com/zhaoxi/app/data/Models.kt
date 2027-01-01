package com.zhaoxi.app.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

enum class TaskType(val label: String, val english: String) {
    HOMEWORK("作业", "HOMEWORK"),
    EXAM("考试", "EXAM"),
    MEETING("会议", "MEETING"),
    TRIP("旅游", "TRIP"),
    MEAL("聚餐", "MEAL"),
    MOVIE("电影", "MOVIE"),
    FITNESS("健身", "FITNESS"),
    SHOPPING("购物", "SHOPPING"),
    MEDICAL("看病", "MEDICAL"),
    ANNIVERSARY("纪念日", "ANNIVERSARY"),
    MOVE("搬家维修", "MOVE"),
    COOK("做饭烘焙", "COOK"),
    PET("宠物", "PET"),
    DATE("约会社交", "DATE"),
    COMMUTE("通勤接送", "COMMUTE"),
    TASK("任务", "TASK"),
    REMIND("提醒", "REMIND");

    companion object {
        fun fromName(name: String?): TaskType = entries.firstOrNull { it.name == name } ?: TASK
    }
}

data class TaskItem(
    val id: String,
    val title: String,
    val type: TaskType,
    val date: String,
    val time: String? = null,
    val isDeadline: Boolean = false,
    /** v2.9.0：重要日程标记（今日页优先卡、日历星标与排序用；截止日期类不参与优先卡）。 */
    val important: Boolean = false,
    val objectName: String? = null,
    val raw: String = "",
    val rawSegment: String = "",
    val timePhrase: String? = null,
    val datePhrase: String? = null,
    val typePhrase: String? = null,
    val typeReason: String? = null,
    val confidence: Int = 100,
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val remindMinutes: Int = 30,
    val note: String = "",
    val source: String = "manual",
    val explicitDate: Boolean = true,
    /** v2.5.3：最后修改时间（毫秒），MCP / 跨端同步时按它取新的一方；0 表示旧数据。 */
    val updatedAt: Long = 0L,
    /** v2.7：作业附件本地路径（图片 / 文件复制到应用私有目录）。 */
    val attachments: List<String> = emptyList(),
    /** v2.12：线下参与地点（会议室 / 场馆 / 城市或具体地址）；线上会议把会议号写入 note。 */
    val place: String = "",
    /** v2.14：额外提前提醒（分钟数，如 30、60、1440 表示提前 30 分钟、1 小时、1 天各再提醒一次）。 */
    val advanceRemindMins: List<Int> = emptyList(),
    /** v2.14：任务留念照片文件名（PhotoStore），保存后自动写入回忆录。 */
    val memoryPhoto: String = "",
    /** v2.20.1："task"=做完手动勾选的任务；"process"=到结束时间自动结束的进程；空串按旧数据兼容判定。 */
    val itemKind: String = "",
    /** v2.20.1：结束时间 HH:mm（进程用；旧数据也可从备注「时段 HH:mm–HH:mm」读取）。 */
    val endTime: String? = null
) {
    val isProcessItem: Boolean get() = ProcessSchedule.isProcess(this)
    fun localDate(): LocalDate = runCatching { LocalDate.parse(date) }.getOrDefault(LocalDate.now())

    fun localTime(): LocalTime? = time?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

    /** 提醒时间：有具体时刻提前 N 分钟；全天事项在当天 09:00 提醒。 */
    fun remindDateTime(): LocalDateTime {
        val d = localDate()
        val t = localTime()
        return if (t == null) LocalDateTime.of(d, LocalTime.of(9, 0))
        else LocalDateTime.of(d, t).minusMinutes(remindMinutes.toLong())
    }

    fun timeLabel(): String = when {
        time == null -> "全天"
        isDeadline -> "$time 截止"
        else -> ProcessSchedule.timeRangeLabelOrNull(this) ?: time
    }

    fun reminderLabel(): String {
        if (time == null) return "当天 09:00 提醒"
        return "提前 $remindMinutes 分钟提醒"
    }

    /** 会议 / 考试没写具体时刻：不要臆造时间，界面提示用户补充。 */
    val needsTime: Boolean get() = time == null && !isDeadline && (type == TaskType.MEETING || type == TaskType.EXAM)
}

/** 习惯 / 自律项目：用标签栏切换，每天在日历上打卡。 */
data class Habit(
    val id: String,
    val name: String,
    val iconKey: String = "study",
    val colorHex: String = "#0E9B82",
    val records: Set<String> = emptySet(),
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    /** 习惯提醒时间 HH:mm；空串表示不提醒。 */
    val remindTime: String = "",
    /** 提醒依据：每天 / 工作日 / 周末。 */
    val remindBasis: String = "每天"
)

/**
 * 课程：一周内固定重复的课。weeks 用「1-16」或「1,3,5,7-9」这类教学周表达，
 * 空字符串表示每周都上。startPeriod/endPeriod 是节次（1 起），配合作息表换算成时间。
 */
data class Course(
    val id: String,
    val name: String,
    val weekday: Int,              // 1 = 周一 … 7 = 周日
    val startPeriod: Int,
    val endPeriod: Int,
    val weeks: String = "",
    val place: String = "",
    val teacher: String = "",
    val kind: String = "讲课",      // 讲课 / 实验 / 实践
    val createdAt: Long = System.currentTimeMillis()
)

/** 准考证 / 考试：由拍照 OCR 或手填录入，自动提取考试时间与科目。 */
data class ExamTicket(
    val id: String,
    val subject: String,
    val date: String,              // ISO 日期，可能为空串（待补）
    val startTime: String = "",    // HH:mm，可能为空
    val endTime: String = "",
    val place: String = "",
    val seatNo: String = "",
    val ticketNo: String = "",
    val note: String = "",
    val rawText: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/** 身份画像：用于按学历/年龄/专业推荐可接入的项目。 */
data class Profile(
    val stage: String = "",        // 大一 / 大二 / 大三 / 大四 / 研究生 / 其他
    val age: Int = 0,
    val gender: String = "",       // 男 / 女 / 不便透露
    val major: String = "",
    val interests: Set<String> = emptySet()
) {
    val filled: Boolean get() = stage.isNotBlank()
}

/** 专注会话与像素游戏成长：经验值、等级、累计专注分钟、连胜。 */
data class FocusProgress(
    val exp: Int = 0,
    val minutes: Int = 0,
    val sessions: Int = 0,
    val abandoned: Int = 0,
    val bestStreakDays: Int = 0,
    val dayMinutes: Map<String, Int> = emptyMap(),
    val enforced: Boolean = false,
    /** 作坊工分：专注时长兑换，不充值、不联网交易。 */
    val coins: Int = 0,
    /** v2.9.0：累计获得的工分（只增不减，排行榜「工分榜」用；与余额 coins 分开）。 */
    val earned: Int = 0,
    /** 已兑换的作坊器物 id。 */
    val owned: Set<String> = emptySet(),
    /** 已领取的每日订单：key = "yyyy-MM-dd|q1"。 */
    val questClaims: Set<String> = emptySet(),
    /** 心流光谱晶片编码列表（JSON 字符串，最新在前，最多 80 枚，老数据缺省为空）。 */
    val shards: List<String> = emptyList()
) {
    /** 每 100 点经验升一级，等级从 1 开始。 */
    val level: Int get() = exp / 100 + 1
    val expInLevel: Int get() = exp % 100
    val levelTitle: String
        get() = when {
            level >= 30 -> "晨昏行者"
            level >= 20 -> "深耕者"
            level >= 12 -> "长跑者"
            level >= 6 -> "上路的人"
            else -> "初学者"
        }
}

/** 英语背诵词卡：内置词表从 assets/vocab_seed.json 读入；AI 新增的存进本机。 */
data class WordCard(
    val u: Int = 0,              // 内置单元号 1–5；0 表示自定义/AI 关卡
    val deck: String = "",       // 自定义关卡名（如「AI · 酶学 15 词」）
    val w: String,
    val ipa: String = "",
    val pos: String = "",
    val cn: String
)

/**
 * 记账：只记流水，不接支付、不联网。
 * amount 单位「元」，保留两位；category 为预设分类之一。
 */
data class LedgerEntry(
    val id: String,
    val date: String,            // yyyy-MM-dd
    val amount: Double,
    val category: String,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    /** v2.25.1：expense=支出（默认，兼容旧数据），income=银行打款/收入入账（不计入支出总额）。 */
    val direction: String = "expense"
) {
    val isIncome: Boolean get() = direction == "income"
}

/** v2.4：健康与饮水 —— 手表/手环体征 + 每日饮水记录与提醒（全部只存本机）。 */
data class HealthData(
    val watch: String = "",
    val steps: Int = 0,
    val sleepH: Double = 0.0,
    val hr: Int = 0,
    val weight: Double = 0.0,
    val water: Int = 0,
    val waterDate: String = "",
    val remindWater: Boolean = false,
    val waterEvery: Int = 60,
    val lastWaterAt: Long = 0L,
    val lastSync: String = ""
) {
    /** 每日建议：睡眠不足 / 步数偏少 / 静息心率偏高时给出不同提示；无体征时给通用建议。 */
    fun tip(): String {
        if (sleepH > 0 && sleepH < 6.5) return "昨晚只睡了 ${sleepH} 小时：今天先排轻任务，午后别硬撑。"
        if (hr >= 100) return "静息心率 ${hr} bpm 偏高：今天少喝咖啡，专注中间多起身。"
        if (steps > 0 && steps < 3000) return "今天步数 ${steps}，傍晚去操场或小镇广场走一圈。"
        if (water < 1000) return "今天只喝了 ${water} ml，先补一杯（+250 ml）。"
        return "体征平稳：按今天的安排稳步推进，记得每小时起身活动一下。"
    }
}

/** v2.6：日记一页（一天一条）。v2.10 增加标签、照片、小确幸与天气。 */
data class DiaryEntry(
    val date: String,
    val text: String = "",
    val mood: String = "",
    val updatedAt: Long = 0L,
    val tags: List<String> = emptyList(),
    val photos: List<String> = emptyList(),
    val gratitude: String = "",
    val weather: String = ""
)

/** v2.10：回忆录 —— 电影 / 旅行 / 聚餐等值得记住的事件，带标签、照片与随想。 */
data class MemoryItem(
    val id: String,
    val title: String,
    val tag: String = "日常",
    val date: String,
    val text: String = "",
    val mood: String = "",
    val photos: List<String> = emptyList(),
    val createdAt: Long = 0L
)

data class AppData(
    val tasks: List<TaskItem> = emptyList(),
    val checkins: Set<String> = emptySet(),
    val name: String = "",
    val dailyReminderEnabled: Boolean = true,
    val dailyReminderTime: String = "21:00",
    val habits: List<Habit> = emptyList(),
    val activeHabitId: String? = null,
    val courses: List<Course> = emptyList(),
    val exams: List<ExamTicket> = emptyList(),
    val profile: Profile = Profile(),
    val focus: FocusProgress = FocusProgress(),
    /** 学期开始日（周一），用于换算教学周；空串表示未设置。 */
    val termStart: String = "",
    /** 作息表：11 节的开始时间，格式 HH:mm。 */
    val periodTimes: List<String> = defaultPeriodTimes(),
    /** 自定义 / AI 生成的英语词卡（内置 247 词在 assets，不进备份）。 */
    val wordCards: List<WordCard> = emptyList(),
    /** 背面：已掌握 / 仍不熟的英文词。 */
    val wordKnown: Set<String> = emptySet(),
    val wordWrong: Set<String> = emptySet(),
    /** 记账流水。 */
    val ledger: List<LedgerEntry> = emptyList(),
    /** 强制模式白名单：允许在专注期间使用、不弹全屏拦截的应用包名。 */
    val focusWhitelist: Set<String> = emptySet(),
    /** 英语背诵记录：每行 "yyyy-MM-dd|关卡|模式|正确/总数"。 */
    val wordHistory: List<String> = emptyList(),
    /** v2.3：小朝形象只在首次设置时选一次，选定后锁定（老数据默认已锁定）。 */
    val petLocked: Boolean = false,
    /** v2.5：是否由用户亲自选过形象；老数据为 false → 允许一次性补选。 */
    val petChosen: Boolean = false,
    /** v2.4：健康与饮水。 */
    val health: HealthData = HealthData(),
    /** 跳端世界状态：小镇皮肤 / 小朝资料与成长 / 互动记录（与网页 world.js 同格式）。 */
    val worldJson: String = "",
    /** v2.6：日记本，一天一条。 */
    val diary: List<DiaryEntry> = emptyList(),
    /** v2.10：回忆录（与日记分开存储，可带多张照片）。 */
    val memories: List<MemoryItem> = emptyList(),
    /** v2.7：交互提示音开关。 */
    val sfx: Boolean = true
) {
    fun periodStart(period: Int): String? = periodTimes.getOrNull(period - 1)

    fun periodEnd(period: Int): String? {
        val start = periodStart(period) ?: return null
        val parts = start.split(":")
        val total = parts[0].toInt() * 60 + parts[1].toInt() + 45
        return "%02d:%02d".format(total / 60 % 24, total % 60)
    }
}

/** 常见高校作息（每节 45 分钟），可在设置里改。 */
fun defaultPeriodTimes(): List<String> = listOf(
    "08:30", "09:20", "10:25", "11:15",
    "14:00", "14:50", "15:55", "16:45",
    "19:00", "19:50", "20:40"
)

fun LocalDate.iso(): String = format(DateTimeFormatter.ISO_LOCAL_DATE)

fun LocalDate.zhShort(): String = "${monthValue}月${dayOfMonth}日"

fun LocalDate.zhWeek(): String = when (dayOfWeek.value) {
    1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"; 5 -> "周五"; 6 -> "周六"; else -> "周日"
}
