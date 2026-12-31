package com.zhaoxi.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zhaoxi.app.ui.theme.UiFontScale

/** 使用人群标识常量（纯常量，无 Android 依赖）。 */
object AudienceMode {
    const val STANDARD = "standard"
    const val ELDERLY = "elderly"
    const val STUDENT = "student"
    const val WORKER = "worker"
    const val TEEN = "teen"
}

data class AudienceSpec(
    val id: String,
    val title: String,
    val emoji: String,
    val subtitle: String,
    val fontFactor: Float,
    val homeModules: List<String>,
    val highlights: String
)

/** 人群目录与推荐界面配置（纯逻辑，JVM 单测可直接校验）。 */
object AudienceCatalog {
    val all: List<AudienceSpec> = listOf(
        AudienceSpec(
            id = AudienceMode.STANDARD,
            title = "通用大众",
            emoji = "✨",
            subtitle = "均衡的默认界面与标准字号",
            fontFactor = 1f,
            homeModules = listOf("weather", "week", "checkin", "agenda", "lifeEnglish", "dailyFeed"),
            highlights = "完整首页模块、标准字号 100%"
        ),
        AudienceSpec(
            id = AudienceMode.ELDERLY,
            title = "长辈关怀（老年人）",
            emoji = "👵",
            subtitle = "专为老年人设计：特大字、高对比、少而精的大按钮界面",
            fontFactor = 1.35f,
            homeModules = listOf("weather", "agenda"),
            highlights = "字号 135%、墨色高对比、首页精简为天气进度与今日事项、任务卡与底栏加大触控区"
        ),
        AudienceSpec(
            id = AudienceMode.STUDENT,
            title = "学生备考",
            emoji = "🎓",
            subtitle = "课表考试、习惯与英语专注放在一屏",
            fontFactor = 1f,
            homeModules = listOf("weather", "week", "agenda", "coursesCard", "habitsCard", "englishCard", "townCard"),
            highlights = "周历、今日课程考试、习惯打卡、英语阅读与专注小镇"
        ),
        AudienceSpec(
            id = AudienceMode.WORKER,
            title = "职场办公",
            emoji = "💼",
            subtitle = "突出今日行程、会议与办公工具快捷",
            fontFactor = 1f,
            homeModules = listOf("weather", "week", "agenda", "toolsQuick", "clueCard"),
            highlights = "今日安排优先、小工具宫格与行程线索扫描直达（配合课表「作息」排班）"
        ),
        AudienceSpec(
            id = AudienceMode.TEEN,
            title = "青少年简明",
            emoji = "🌱",
            subtitle = "更大图标、更轻信息量与适度放大字号",
            fontFactor = 1.12f,
            homeModules = listOf("weather", "week", "agenda", "townCard", "habitsCard"),
            highlights = "字号 112%、精简推荐与折叠模块、突出打卡与专注小镇"
        )
    )

    fun normalize(id: String?): String {
        val clean = id?.trim().orEmpty()
        return if (all.any { it.id == clean }) clean else AudienceMode.STANDARD
    }

    fun find(id: String?): AudienceSpec = all.first { it.id == normalize(id) }

    fun isElderly(id: String?): Boolean = normalize(id) == AudienceMode.ELDERLY
}

/** 人群模式持久化与全局 Compose 状态；切换时联动字号、首页推荐模块与全局高对比配色。 */
object AudienceStore {
    private const val PREFS = "zhaoxi_settings"
    private const val KEY = "audience_mode"

    var current by mutableStateOf(AudienceMode.STANDARD)
        private set

    val isElderly: Boolean get() = current == AudienceMode.ELDERLY

    fun load(ctx: Context) {
        val saved = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        current = AudienceCatalog.normalize(saved)
    }

    fun apply(ctx: Context, id: String): AudienceSpec {
        val spec = AudienceCatalog.find(id)
        current = spec.id
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, spec.id).apply()
        UiFontScale.set(ctx, spec.fontFactor)
        HomeLayoutStore.save(ctx, spec.homeModules)
        return spec
    }
}
